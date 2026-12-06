package nyonio.packagedbotania.tile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import ae2.api.networking.IManagedGridNode;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergyGrid;
import appeng.me.helpers.AENetworkProxy;
import github.formlessdragon.appcompat.bridge.packagedauto.PackagedAutoNodeAccess;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.profiler.Profiler;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldProviderSurface;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraftforge.fml.common.DummyModContainer;
import net.minecraftforge.fml.common.LoadController;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ModMetadata;
import nyonio.packagedbotania.recipe.RecipeInfoAlfheimPortal;
import nyonio.packagedbotania.recipe.RecipeInfoPureDaisy;
import nyonio.packagedbotania.recipe.RecipeInfoRuneAltar;
import nyonio.packagedbotania.recipe.RecipeTypeAlfheimPortal;
import nyonio.packagedbotania.recipe.RecipeTypePureDaisy;
import nyonio.packagedbotania.recipe.RecipeTypeRuneAltar;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import thelm.packagedauto.api.RecipeTypeRegistry;

public class CrafterReloadTest {

    private static Field namedMods;
    private static Object originalMods;
    private static Field modController;
    private static Object originalController;

    @BeforeClass
    public static void bootstrapMinecraft() throws Exception {
        Bootstrap.register();
        namedMods = Loader.class.getDeclaredField("namedMods");
        namedMods.setAccessible(true);
        originalMods = namedMods.get(Loader.instance());
        namedMods.set(Loader.instance(), Collections.emptyMap());
        modController = Loader.class.getDeclaredField("modController");
        modController.setAccessible(true);
        originalController = modController.get(Loader.instance());
        LoadController controller = new LoadController(Loader.instance());
        modController.set(Loader.instance(), controller);
        Field activeContainer = LoadController.class.getDeclaredField("activeContainer");
        activeContainer.setAccessible(true);
        ModMetadata botania = new ModMetadata();
        botania.modId = "botania";
        activeContainer.set(controller, new DummyModContainer(botania));
        TileEntity.register("packaged_botania_test:network", NetworkTestTile.class);
        TileEntity.register("packaged_botania_test:managed_network", ManagedNetworkTestTile.class);
        TileEntity.register("packaged_botania_test:rune_altar", RuneAltar.class);
        TileEntity.register("packaged_botania_test:alfheim_portal", AlfheimPortal.class);
        RecipeTypeRegistry.registerRecipeType(RecipeTypeRuneAltar.INSTANCE);
        RecipeTypeRegistry.registerRecipeType(RecipeTypeAlfheimPortal.INSTANCE);
        RecipeTypeRegistry.registerRecipeType(RecipeTypePureDaisy.INSTANCE);
    }

    @AfterClass
    public static void restoreLoader() throws Exception {
        if(namedMods != null) {
            namedMods.set(Loader.instance(), originalMods);
        }
        if(modController != null) {
            modController.set(Loader.instance(), originalController);
        }
    }

    @Test
    public void preservesNetworkDataWhenResavedBeforeFirstTick() throws IOException {
        NetworkTestTile original = attach(new NetworkTestTile());
        NBTTagCompound saved = save(original);
        NBTTagCompound node = nodeData();
        saved.setTag("proxy", node);

        NetworkTestTile reloaded = reload(NetworkTestTile.class, saved);
        NBTTagCompound resaved = save(reloaded);
        assertEquals(node, resaved.getCompoundTag("proxy"));

        NetworkTestTile ready = reload(NetworkTestTile.class, resaved);
        ready.update();
        assertEquals(node, ready.proxy.state);
    }

    @Test
    public void preservesNetworkDataWhenSavedAfterNodeDetaches() throws IOException {
        NetworkTestTile tile = attach(new NetworkTestTile());
        tile.proxy.state = nodeData();
        tile.proxy.ready = true;
        tile.onChunkUnload();

        assertFalse(tile.proxy.ready);
        assertEquals(nodeData(), save(tile).getCompoundTag("proxy"));
    }

    @Test
    public void preservesSupergiantNodeDataBeforeTheManagedNodeStarts() throws Exception {
        useSupergiant();
        try {
            NBTTagCompound managedNode = new NBTTagCompound();
            managedNode.setTag("appcompat_packagedauto", nodeData());
            ManagedNetworkTestTile original = attach(new ManagedNetworkTestTile());
            original.managedState = managedNode;
            original.managedReady = true;
            NBTTagCompound saved = save(original);
            assertEquals(managedNode, saved.getCompoundTag("Node"));

            NBTTagCompound resaved = save(reload(ManagedNetworkTestTile.class, saved));
            assertEquals(managedNode, resaved.getCompoundTag("Node"));
            assertFalse(resaved.hasKey("proxy"));

            ManagedNetworkTestTile loaded = reload(ManagedNetworkTestTile.class, resaved);
            loaded.ensureProxyReady();
            assertEquals(managedNode, loaded.stateWhenRequested);
            assertFalse(loaded.proxyReady);
        } finally {
            namedMods.set(Loader.instance(), Collections.emptyMap());
        }
    }

    @Test
    public void retriesADroppedSupergiantInitializationAndStopsWhenTheNodeExists() throws Exception {
        useSupergiant();
        try {
            ManagedNetworkTestTile tile = attach(new ManagedNetworkTestTile());
            tile.ensureProxyReady();
            assertEquals(1, tile.initializationRequests);
            assertFalse(tile.proxyReady);

            for(int i = 0; i < 19; i++) {
                tile.ensureProxyReady();
            }
            assertEquals(1, tile.initializationRequests);
            tile.ensureProxyReady();
            assertEquals(2, tile.initializationRequests);

            tile.managedReady = true; // The node exists even though the grid is not powered.
            tile.ensureProxyReady();
            assertTrue(tile.proxyReady);
            for(int i = 0; i < 20; i++) {
                tile.ensureProxyReady();
            }
            assertEquals(2, tile.initializationRequests);
        } finally {
            namedMods.set(Loader.instance(), Collections.emptyMap());
        }
    }

    private static void useSupergiant() throws IllegalAccessException {
        ModMetadata ae2 = new ModMetadata();
        ae2.modId = "ae2";
        namedMods.set(Loader.instance(), Collections.singletonMap(ae2.modId, new DummyModContainer(ae2)));
    }

    @Test
    public void resumesWorkingDaisyWhenItsNetworkComesBack() throws IOException {
        NetworkTestTile original = attach(new NetworkTestTile());
        ItemStack input = new ItemStack(Blocks.LOG, 1, 2);
        ItemStack output = new ItemStack(Blocks.STONE);
        RecipeInfoPureDaisy recipe = new RecipeInfoPureDaisy();
        NBTTagCompound recipeNbt = recipeData(input, output);
        recipeNbt.setTag("Input", input.writeToNBT(new NBTTagCompound()));
        recipe.readFromNBT(recipeNbt);
        assertTrue(original.acceptPackage(recipe, Collections.singletonList(input), null));
        original.remainingTicks = 2;
        original.proxy.state = nodeData();
        original.proxy.ready = true;

        NetworkTestTile loaded = reload(NetworkTestTile.class, save(original));
        loaded.update();
        assertEquals(2, loaded.remainingTicks);
        assertTrue(ItemStack.areItemStacksEqual(input, loaded.getInventory().stacks.get(0)));

        assertEquals(nodeData(), loaded.proxy.state);
        loaded.proxy.node = poweredNode();
        loaded.update();
        assertEquals(1, loaded.remainingTicks);
        loaded.update();
        assertFalse(loaded.isWorking);
        assertTrue(ItemStack.areItemStacksEqual(output, loaded.getInventory().stacks.get(0)));
    }

    @Test
    public void restoresRuneAltarAndRetriesPartiallyReturnedCatalyst() throws IOException {
        RuneAltar tile = attach(new RuneAltar());
        ItemStack catalyst = new ItemStack(Items.FLINT, 3);
        RecipeInfoRuneAltar recipe = new RecipeInfoRuneAltar();
        recipe.readFromNBT(recipeData(catalyst, new ItemStack(Items.EMERALD)));
        assertTrue(tile.acceptPackage(recipe, Collections.singletonList(catalyst), null));
        tile.recieveMana(40);

        RuneAltar working = reload(RuneAltar.class, save(tile));
        assertEquals(40, working.getCurrentMana());
        working.recieveMana(60);
        working.update(); // Finishes with the network unavailable.

        RuneAltar waiting = reload(RuneAltar.class, save(working));
        waiting.sink.accept(1);
        waiting.update();
        assertEquals(1, waiting.sink.count(Items.EMERALD));
        assertEquals(1, waiting.sink.count(Items.FLINT));
        assertTrue(waiting.isBusy());

        RuneAltar resumed = reload(RuneAltar.class, save(waiting));
        resumed.sink.accept(64);
        resumed.update();
        assertEquals(0, resumed.sink.count(Items.EMERALD));
        assertEquals(2, resumed.sink.count(Items.FLINT));
        assertFalse(resumed.isBusy());
    }

    @Test
    public void returnsAllAlfheimOutputsAfterWorldReload() throws IOException {
        AlfheimPortal tile = attach(new AlfheimPortal());
        ItemStack input = new ItemStack(Items.FLINT);
        RecipeInfoAlfheimPortal recipe = new RecipeInfoAlfheimPortal();
        recipe.readFromNBT(recipeData(input, new ItemStack(Items.EMERALD), new ItemStack(Items.DIAMOND, 2)));
        assertTrue(tile.acceptPackage(recipe, Collections.singletonList(input), null));
        tile.recieveMana(100);

        AlfheimPortal working = reload(AlfheimPortal.class, save(tile));
        working.update(); // Completes before the ME network is ready.
        AlfheimPortal waiting = reload(AlfheimPortal.class, save(working));
        waiting.sink.accept(64);
        waiting.update();

        assertEquals(1, waiting.sink.count(Items.EMERALD));
        assertEquals(2, waiting.sink.count(Items.DIAMOND));
        assertFalse(waiting.isBusy());
    }

    private static NBTTagCompound nodeData() {
        NBTTagCompound node = new NBTTagCompound();
        node.setInteger("p", 5);
        node.setLong("g", 42);
        return node;
    }

    private static IGridNode poweredNode() {
        IEnergyGrid energy = IEnergyGrid.class.cast(Proxy.newProxyInstance(IEnergyGrid.class.getClassLoader(),
                new Class<?>[] {IEnergyGrid.class}, (proxy, method, args) -> {
                    if(method.getName().equals("extractAEPower")) return args[0];
                    throw new AssertionError(method);
                }));
        IGrid grid = IGrid.class.cast(Proxy.newProxyInstance(IGrid.class.getClassLoader(),
                new Class<?>[] {IGrid.class}, (proxy, method, args) -> {
                    if(method.getName().equals("getCache")) return energy;
                    throw new AssertionError(method);
                }));
        return IGridNode.class.cast(Proxy.newProxyInstance(IGridNode.class.getClassLoader(),
                new Class<?>[] {IGridNode.class}, (proxy, method, args) -> {
                    if(method.getName().equals("getGrid")) return grid;
                    if(method.getName().equals("isActive")) return true;
                    throw new AssertionError(method);
                }));
    }

    private static NBTTagCompound recipeData(ItemStack input, ItemStack... outputs) {
        NBTTagCompound nbt = new NBTTagCompound();
        NBTTagList ingredients = new NBTTagList();
        ingredients.appendTag(input.writeToNBT(new NBTTagCompound()));
        NBTTagList products = new NBTTagList();
        for(ItemStack output : outputs) {
            products.appendTag(output.writeToNBT(new NBTTagCompound()));
        }
        nbt.setTag("Inputs", ingredients);
        nbt.setTag("Outputs", products);
        nbt.setTag("Output", products.getCompoundTagAt(0).copy());
        nbt.setInteger("Mana", 100);
        return nbt;
    }

    private static NBTTagCompound save(TileEntity tile) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        CompressedStreamTools.writeCompressed(tile.writeToNBT(new NBTTagCompound()), bytes);
        return CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes.toByteArray()));
    }

    private static <T extends TileEntity> T reload(Class<T> tileType, NBTTagCompound nbt) {
        TestWorld world = new TestWorld();
        T tile = tileType.cast(TileEntity.create(world, nbt));
        tile.setWorld(world);
        tile.validate();
        tile.onLoad();
        return tile;
    }

    private static <T extends TileEntity> T attach(T tile) {
        tile.setWorld(new TestWorld());
        tile.validate();
        tile.onLoad();
        return tile;
    }

    public static class NetworkTestTile extends TilePureDaisyCrafter {
        private final RecordingProxy proxy = new RecordingProxy(this);

        public NetworkTestTile() {
            gridProxy = proxy;
        }

        @Override
        protected ItemStack getStackRepresentation() { return ItemStack.EMPTY; }

        @Override
        public AENetworkProxy getProxy() { return proxy; }

        @Override
        protected ItemStack ejectItemToNetwork(ItemStack stack) { return stack; }
    }

    public static class ManagedNetworkTestTile extends NetworkTestTile implements PackagedAutoNodeAccess {
        private boolean managedReady;
        private int initializationRequests;
        private NBTTagCompound managedState = new NBTTagCompound();
        private NBTTagCompound stateWhenRequested;
        private final IManagedGridNode managedNode = new IManagedGridNode() {
            @Override public ae2.api.networking.IGrid getGrid() { return null; }
            @Override public boolean isReady() { return managedReady; }
        };

        public ManagedNetworkTestTile() {
            compatibilityNode = (IGridNode)Proxy.newProxyInstance(IGridNode.class.getClassLoader(),
                    new Class<?>[] {IGridNode.class}, (proxy, method, args) -> {
                        switch(method.getName()) {
                        case "saveToNBT":
                            if(managedReady) {
                                ((NBTTagCompound)args[1]).setTag((String)args[0], managedState.copy());
                            }
                            return null;
                        case "loadFromNBT":
                            assertFalse(managedReady);
                            managedState = ((NBTTagCompound)args[1]).getCompoundTag((String)args[0]);
                            return null;
                        case "updateState":
                            stateWhenRequested = managedState.copy();
                            initializationRequests++;
                            return null;
                        case "isActive":
                            return false;
                        default:
                            throw new AssertionError(method);
                        }
                    });
        }

        @Override public IManagedGridNode appcompat$mainNode() { return managedNode; }
    }

    public static class RecordingProxy extends AENetworkProxy {
        private NBTTagCompound state = new NBTTagCompound();
        private boolean ready;
        private IGridNode node;

        RecordingProxy(TileAE2Base tile) { super(tile, "proxy", ItemStack.EMPTY, true); }
        @Override public void readFromNBT(NBTTagCompound nbt) { state = nbt.getCompoundTag("proxy").copy(); }
        @Override public void writeToNBT(NBTTagCompound nbt) { if(ready) nbt.setTag("proxy", state.copy()); }
        @Override public void onReady() { ready = true; }
        @Override public boolean isReady() { return ready; }
        @Override public void onChunkUnload() { ready = false; state = new NBTTagCompound(); }
        @Override public IGridNode getNode() { return ready ? node : null; }
    }

    public static class RuneAltar extends TileRuneAltarCrafter {
        private final ItemSink sink = new ItemSink();

        @Override protected ItemStack getStackRepresentation() { return ItemStack.EMPTY; }
        @Override protected void ensureProxyReady() { }
        @Override protected IGridNode getNetworkNode() { return null; }
        @Override protected boolean shouldRetainItem(ItemStack stack) { return stack.getItem() == Items.FLINT; }
        @Override protected ItemStack ejectItemToNetwork(ItemStack stack) { return sink.insert(stack); }
    }

    public static class AlfheimPortal extends TileAlfheimPortalCrafter {
        private final ItemSink sink = new ItemSink();

        @Override protected ItemStack getStackRepresentation() { return ItemStack.EMPTY; }
        @Override protected void ensureProxyReady() { }
        @Override protected IGridNode getNetworkNode() { return null; }
        @Override protected ItemStack ejectItemToNetwork(ItemStack stack) { return sink.insert(stack); }
    }

    private static class ItemSink {
        private final Map<Item, Integer> received = new HashMap<>();
        private int limit;

        void accept(int limit) { this.limit = limit; }
        int count(Item item) { return received.getOrDefault(item, 0); }
        ItemStack insert(ItemStack stack) {
            int accepted = Math.min(stack.getCount(), limit);
            received.merge(stack.getItem(), accepted, Integer::sum);
            ItemStack remainder = stack.copy();
            remainder.shrink(accepted);
            return remainder;
        }
    }

    private static class TestWorld extends World {
        TestWorld() { super(null, null, new WorldProviderSurface(), new Profiler(), false); }

        @Override protected IChunkProvider createChunkProvider() { return null; }
        @Override protected boolean isChunkLoaded(int x, int z, boolean allowEmpty) { return false; }
        @Override public IBlockState getBlockState(BlockPos pos) { return Blocks.AIR.getDefaultState(); }
        @Override public void markChunkDirty(BlockPos pos, TileEntity tile) { }
        @Override public void notifyNeighborsOfStateChange(BlockPos pos, Block block, boolean notifyObservers) { }
        @Override public void updateComparatorOutputLevel(BlockPos pos, Block block) { }
        @Override public void playSound(EntityPlayer player, BlockPos pos, SoundEvent event, SoundCategory type, float volume, float pitch) { }
        @Override public long getTotalWorldTime() { return 8; }
    }
}
