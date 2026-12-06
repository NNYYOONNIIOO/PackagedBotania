package nyonio.packagedbotania.tile;

import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.ListIterator;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import appeng.api.AEApi;
import appeng.api.config.Actionable;
import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridHost;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.channels.IItemStorageChannel;
import appeng.api.storage.data.IAEItemStack;
import appeng.api.util.AECableType;
import appeng.api.util.AEPartLocation;
import appeng.api.util.DimensionalCoord;
import appeng.me.helpers.AENetworkProxy;
import appeng.me.helpers.IGridProxyable;
import appeng.me.helpers.MachineSource;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Optional;
import nyonio.packagedbotania.integration.appliedbotanics.AppliedBotanicsManaIntegration;
import nyonio.packagedbotania.integration.appliedcompatibility.AppliedCompatibilityNodes;
import nyonio.packagedbotania.integration.botaniaapplie.BotaniaApplieManaIntegration;
import thelm.packagedauto.integration.appeng.networking.GridBlockTileBase;
import thelm.packagedauto.tile.TileBase;

@Optional.InterfaceList({
    @Optional.Interface(iface = "appeng.api.networking.IGridHost", modid = "appliedenergistics2"),
    @Optional.Interface(iface = "appeng.me.helpers.IGridProxyable", modid = "appliedenergistics2"),
    @Optional.Interface(iface = "appeng.api.networking.security.IActionHost", modid = "appliedenergistics2")
})
public abstract class TileAE2Base extends TileBase implements IGridHost, IGridProxyable, IActionHost {

    private static final String LEGACY_NODE_TAG = "proxy";
    private static final String MANAGED_NODE_TAG = "Node";
    private static final String PENDING_OUTPUTS_TAG = "PendingOutputs";
    private static final int MANAGED_NODE_RETRY_TICKS = 20;

    protected AENetworkProxy gridProxy;
    protected IGridNode compatibilityNode;
    protected IActionSource actionSource;
    protected boolean proxyValidated = false;
    protected boolean proxyReady = false;
    private int managedNodeRetryDelay;
    private NBTTagCompound savedNodeData;
    private final List<ItemStack> pendingOutputs = new ArrayList<>();

    protected abstract ItemStack getStackRepresentation();

    @Optional.Method(modid = "appliedenergistics2")
    protected void ensureProxyReady() {
        if(world == null || world.isRemote) return;
        if(proxyReady) return;

        if(!proxyValidated) {
            validateProxyIfSupported();
            proxyValidated = true;
        }
        if(Loader.isModLoaded("ae2")) {
            if(!ensureManagedNodeReady()) {
                return;
            }
        } else {
            onReady();
        }
        proxyReady = true;
        world.notifyNeighborsOfStateChange(pos, getBlockType(), true);
    }

    @Optional.Method(modid = "appliedenergistics2")
    private boolean ensureManagedNodeReady() {
        IGridNode node = getNetworkNode();
        Boolean ready = AppliedCompatibilityNodes.isReady(this);
        if(ready == null) {
            // Older bridges do not expose the readiness check; keep their original lifecycle.
            node.updateState();
            return true;
        }
        if(ready) {
            return true;
        }
        if(managedNodeRetryDelay > 0 && --managedNodeRetryDelay > 0) {
            return false;
        }
        if(savedNodeData != null) {
            NBTTagCompound nodeTag = new NBTTagCompound();
            nodeTag.setTag(MANAGED_NODE_TAG, savedNodeData.copy());
            node.loadFromNBT(MANAGED_NODE_TAG, nodeTag);
        }
        // AppliedCompatibility queues creation. Chunk unload can discard that callback.
        // Wait for the native node, not for power or a channel, and retry at a bounded rate.
        node.updateState();
        managedNodeRetryDelay = MANAGED_NODE_RETRY_TICKS;
        return false;
    }

    @Optional.Method(modid = "appliedenergistics2")
    protected ItemStack ejectItemToNetwork(ItemStack stack) {
        if(stack.isEmpty() || !isNetworkConnected()) {
            return stack;
        }
        try {
            IGridNode node = getNetworkNode();
            IGrid grid = node.getGrid();
            IItemStorageChannel storageChannel = AEApi.instance().storage().getStorageChannel(IItemStorageChannel.class);
            IStorageGrid storageGrid = grid.getCache(IStorageGrid.class);
            IMEMonitor<IAEItemStack> inventory = storageGrid.getInventory(storageChannel);
            IEnergyGrid energyGrid = grid.getCache(IEnergyGrid.class);
            IAEItemStack aeStack = storageChannel.createStack(stack);
            IAEItemStack rem = AEApi.instance().storage().poweredInsert(energyGrid, inventory, aeStack, actionSource, Actionable.MODULATE);
            if(rem == null || rem.getStackSize() == 0) {
                return ItemStack.EMPTY;
            }
            return rem.createItemStack();
        } catch(Exception e) {
            return stack;
        }
    }

    protected void ejectInventorySlot(int slot) {
        ItemStack stack = inventory.stacks.get(slot);
        if(stack.isEmpty()) {
            return;
        }
        int count = stack.getCount();
        ItemStack remainder = ejectItemToNetwork(stack);
        if(remainder.getCount() < count) {
            inventory.stacks.set(slot, remainder);
            // An output may drain after the craft and its last save, e.g. when ME comes back online.
            markDirty();
        }
    }

    protected void queueOutput(ItemStack stack) {
        if(!stack.isEmpty()) {
            pendingOutputs.add(stack.copy());
        }
    }

    protected boolean hasPendingOutputs() {
        return !pendingOutputs.isEmpty();
    }

    protected void ejectPendingOutputs() {
        boolean changed = false;
        for(ListIterator<ItemStack> it = pendingOutputs.listIterator(); it.hasNext();) {
            ItemStack stack = it.next();
            int count = stack.getCount();
            ItemStack remainder = ejectItemToNetwork(stack);
            if(remainder.getCount() < count) {
                if(remainder.isEmpty()) {
                    it.remove();
                } else {
                    it.set(remainder);
                }
                changed = true;
            }
        }
        if(changed) {
            markDirty();
        }
    }

    public void dropPendingOutputs() {
        if(world != null && !world.isRemote) {
            for(ItemStack stack : pendingOutputs) {
                InventoryHelper.spawnItemStack(world, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
            pendingOutputs.clear();
        }
    }

    @Optional.Method(modid = "appliedenergistics2")
    @Override
    public AENetworkProxy getProxy() {
        if(this.gridProxy == null) {
            this.gridProxy = new AENetworkProxy(this, LEGACY_NODE_TAG, getStackRepresentation(), true);
            this.gridProxy.setValidSides(EnumSet.allOf(EnumFacing.class));
            this.gridProxy.setFlags(GridFlags.REQUIRE_CHANNEL);
            this.actionSource = new MachineSource(this);
        }
        return this.gridProxy;
    }

    @Optional.Method(modid = "appliedenergistics2")
    protected void onReady() {
        AENetworkProxy proxy = getProxy();
        if(savedNodeData != null && !proxy.isReady()) {
            NBTTagCompound nodeTag = new NBTTagCompound();
            nodeTag.setTag(LEGACY_NODE_TAG, savedNodeData.copy());
            proxy.readFromNBT(nodeTag);
        }
        proxy.onReady();
    }

    @Optional.Method(modid = "appliedenergistics2")
    protected void validateProxyIfSupported() {
        if(Loader.isModLoaded("ae2")) {
            return;
        }

        AENetworkProxy proxy = getProxy();
        try {
            proxy.getClass().getMethod("validate").invoke(proxy);
        } catch(NoSuchMethodException ignored) {
            // Some legacy proxies only need their onReady() callback.
        } catch(IllegalAccessException | InvocationTargetException e) {
            throw new IllegalStateException("Failed to validate the AE2 network proxy", e);
        }
    }

    @Optional.Method(modid = "appliedenergistics2")
    protected IGridNode getNetworkNode() {
        if(Loader.isModLoaded("ae2")) {
            if(compatibilityNode == null) {
                // AppliedCompatibility connects this grid block to TileBase's managed node.
                compatibilityNode = AEApi.instance().grid().createGridNode(new GridBlockTileBase<>(this));
                actionSource = new MachineSource(this);
            }
            return compatibilityNode;
        }
        return getProxy().getNode();
    }

    @Optional.Method(modid = "appliedenergistics2")
    protected boolean isNetworkConnected() {
        IGridNode node = getNetworkNode();
        if(node == null) {
            return false;
        }
        return node.isActive() && node.getGrid() != null;
    }

    @Optional.Method(modid = "appliedenergistics2")
    protected int extractEnergyFromNetwork(int maxExtract, boolean simulate) {
        if(maxExtract <= 0 || !isNetworkConnected()) {
            return 0;
        }
        try {
            IGridNode node = getNetworkNode();
            IGrid grid = node.getGrid();
            IEnergyGrid energyGrid = grid.getCache(IEnergyGrid.class);
            Actionable mode = simulate ? Actionable.SIMULATE : Actionable.MODULATE;
            double extracted = energyGrid.extractAEPower(maxExtract, mode, appeng.api.config.PowerMultiplier.ONE);
            return (int) extracted;
        } catch(Exception e) {
            return 0;
        }
    }

    protected int extractManaFromNetwork(int maxExtract, boolean simulate) {
        boolean supergiant = Loader.isModLoaded("ae2");
        if(maxExtract <= 0 || !(supergiant ? Loader.isModLoaded("appbot") : Loader.isModLoaded("botania_applie"))
                || !isNetworkConnected()) {
            return 0;
        }
        try {
            if(supergiant) {
                return AppliedBotanicsManaIntegration.extractMana(this, actionSource, maxExtract, simulate);
            }
            IGrid grid = getNetworkNode().getGrid();
            return BotaniaApplieManaIntegration.extractMana(grid, actionSource, maxExtract, simulate);
        } catch(Throwable ignored) {
            return 0;
        }
    }

    protected int fillManaFromNetwork(int currentMana, int requiredMana) {
        if(requiredMana <= 0 || currentMana >= requiredMana) {
            return currentMana;
        }

        int extracted = extractManaFromNetwork(requiredMana - currentMana, false);
        if(extracted <= 0) {
            return currentMana;
        }

        markDirty();
        return currentMana + extracted;
    }

    @Optional.Method(modid = "appliedenergistics2")
    @Override
    public void validate() {
        super.validate();
        resetProxyInitialization();
        validateProxyIfSupported();
        proxyValidated = true;
    }

    @Optional.Method(modid = "appliedenergistics2")
    @Override
    public void invalidate() {
        super.invalidate();
        resetProxyInitialization();
        if(this.gridProxy != null) {
            this.gridProxy.invalidate();
        }
    }

    @Optional.Method(modid = "appliedenergistics2")
    @Override
    public void onChunkUnload() {
        if(world != null && !world.isRemote) {
            // Either node can be destroyed before a later tile save (or a dormant chunk reload).
            NBTTagCompound nodeTag = new NBTTagCompound();
            if(Loader.isModLoaded("ae2")) {
                if(compatibilityNode != null) {
                    compatibilityNode.saveToNBT(MANAGED_NODE_TAG, nodeTag);
                }
            } else if(gridProxy != null) {
                gridProxy.writeToNBT(nodeTag);
            }
            rememberNodeData(nodeTag.getCompoundTag(getNodeTagName()));
        }
        super.onChunkUnload();
        resetProxyInitialization();
        if(this.gridProxy != null) {
            this.gridProxy.onChunkUnload();
        }
    }

    @Nullable
    @Optional.Method(modid = "appliedenergistics2")
    @Override
    public IGridNode getGridNode(@Nonnull AEPartLocation dir) {
        return getNetworkNode();
    }

    @Nonnull
    @Optional.Method(modid = "appliedenergistics2")
    @Override
    public AECableType getCableConnectionType(@Nonnull AEPartLocation dir) {
        return AECableType.SMART;
    }

    @Optional.Method(modid = "appliedenergistics2")
    @Override
    public void gridChanged() {
    }

    @Nonnull
    @Optional.Method(modid = "appliedenergistics2")
    @Override
    public DimensionalCoord getLocation() {
        return new DimensionalCoord(this);
    }

    @Nonnull
    @Optional.Method(modid = "appliedenergistics2")
    @Override
    public IGridNode getActionableNode() {
        return getNetworkNode();
    }

    @Optional.Method(modid = "appliedenergistics2")
    @Override
    public void securityBreak() {
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        super.readFromNBT(nbt);
        resetProxyInitialization();
        savedNodeData = null;
        rememberNodeData(nbt.getCompoundTag(getNodeTagName()));
        pendingOutputs.clear();
        NBTTagList outputs = nbt.getTagList(PENDING_OUTPUTS_TAG, Constants.NBT.TAG_COMPOUND);
        for(int i = 0; i < outputs.tagCount(); i++) {
            ItemStack stack = new ItemStack(outputs.getCompoundTagAt(i));
            if(!stack.isEmpty()) {
                pendingOutputs.add(stack);
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        super.writeToNBT(nbt);
        if(Loader.isModLoaded("ae2")) {
            if(compatibilityNode != null && nbt.getCompoundTag(MANAGED_NODE_TAG).hasNoTags()) {
                compatibilityNode.saveToNBT(MANAGED_NODE_TAG, nbt);
            }
        } else if(gridProxy != null) {
            gridProxy.writeToNBT(nbt);
        }
        String nodeTagName = getNodeTagName();
        NBTTagCompound liveNodeData = nbt.getCompoundTag(nodeTagName);
        if(liveNodeData.hasNoTags() && savedNodeData != null) {
            // AE2 does not write node data before it is ready. Keep the previously saved data.
            nbt.setTag(nodeTagName, savedNodeData.copy());
        }
        if(pendingOutputs.isEmpty()) {
            nbt.removeTag(PENDING_OUTPUTS_TAG);
        } else {
            NBTTagList outputs = new NBTTagList();
            for(ItemStack stack : pendingOutputs) {
                outputs.appendTag(stack.writeToNBT(new NBTTagCompound()));
            }
            nbt.setTag(PENDING_OUTPUTS_TAG, outputs);
        }
        return nbt;
    }

    private static String getNodeTagName() {
        // Use the same managed node tag as AppliedCompatibility's TileBase.
        return Loader.isModLoaded("ae2") ? MANAGED_NODE_TAG : LEGACY_NODE_TAG;
    }

    private void resetProxyInitialization() {
        proxyValidated = false;
        proxyReady = false;
        managedNodeRetryDelay = 0;
    }

    private void rememberNodeData(NBTTagCompound data) {
        if(!data.hasNoTags()) {
            savedNodeData = data.copy();
        }
    }
}
