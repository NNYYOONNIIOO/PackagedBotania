package nyonio.packagedbotania.integration.appliedbotanics;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;

import appeng.api.networking.security.IActionSource;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class AppliedBotanicsManaIntegration {

    private static final Logger LOGGER = LogManager.getLogger("PackagedBotania");
    private static final AtomicBoolean LOGGED_FAILURE = new AtomicBoolean();

    private AppliedBotanicsManaIntegration() {
    }

    public static int extractMana(Object tile, IActionSource source, int amount, boolean simulate) {
        if(tile == null || source == null || amount <= 0) {
            return 0;
        }

        Api api = ApiHolder.INSTANCE;
        if(api == null) {
            return 0;
        }

        try {
            if(!api.nodeAccess.isInstance(tile)) {
                warnOnce("Applied Compatibility did not attach a managed node to this device", null);
                return 0;
            }

            Object node = api.mainNode.invoke(tile);
            if(node == null) {
                return 0;
            }
            Object grid = api.getGrid.invoke(node);
            if(grid == null) {
                return 0;
            }
            Object storage = api.getStorageService.invoke(grid);
            if(storage == null) {
                return 0;
            }
            Object inventory = api.getInventory.invoke(storage);
            if(inventory == null) {
                return 0;
            }

            Object actionSource = api.toNewActionSource.invoke(null, source);
            if(actionSource == null) {
                return 0;
            }
            long extracted = (Long)api.extract.invoke(inventory, api.manaKey, (long)amount,
                    simulate ? api.simulate : api.modulate, actionSource);
            return (int)Math.max(0L, Math.min((long)amount, extracted));
        } catch(ReflectiveOperationException | LinkageError | RuntimeException e) {
            warnOnce("Failed to extract mana from the Applied Botanics network", e);
            return 0;
        }
    }

    private static void warnOnce(String message, Throwable error) {
        if(LOGGED_FAILURE.compareAndSet(false, true)) {
            if(error == null) {
                LOGGER.warn(message);
            } else {
                LOGGER.warn(message, error);
            }
        }
    }

    private static final class ApiHolder {
        private static final Api INSTANCE = load();

        private static Api load() {
            try {
                return new Api();
            } catch(ReflectiveOperationException | LinkageError | RuntimeException e) {
                warnOnce("Could not initialize the Applied Botanics integration", e);
                return null;
            }
        }
    }

    // AE2 Supergiant and Applied Botanics target Java 25; resolve their API only when installed.
    private static final class Api {
        private final Class<?> nodeAccess;
        private final Method mainNode;
        private final Method getGrid;
        private final Method getStorageService;
        private final Method getInventory;
        private final Method toNewActionSource;
        private final Method extract;
        private final Object manaKey;
        private final Object simulate;
        private final Object modulate;

        private Api() throws ReflectiveOperationException {
            nodeAccess = Class.forName("github.formlessdragon.appcompat.bridge.packagedauto.PackagedAutoNodeAccess");
            Class<?> managedNode = Class.forName("ae2.api.networking.IManagedGridNode");
            Class<?> grid = Class.forName("ae2.api.networking.IGrid");
            Class<?> storageService = Class.forName("ae2.api.networking.storage.IStorageService");
            Class<?> storage = Class.forName("ae2.api.storage.MEStorage");
            Class<?> key = Class.forName("ae2.api.stacks.AEKey");
            Class<?> actionable = Class.forName("ae2.api.config.Actionable");
            Class<?> actionSource = Class.forName("ae2.api.networking.security.IActionSource");
            Class<?> sourceBridge = Class.forName("github.formlessdragon.appcompat.bridge.packagedauto.PackagedAutoActionSourceBridge");
            Class<?> manaKeyClass = Class.forName("appbot.ae2.AEManaKey");

            mainNode = nodeAccess.getMethod("appcompat$mainNode");
            getGrid = managedNode.getMethod("getGrid");
            getStorageService = grid.getMethod("getStorageService");
            getInventory = storageService.getMethod("getInventory");
            toNewActionSource = sourceBridge.getMethod("toNew", IActionSource.class);
            extract = storage.getMethod("extract", key, long.class, actionable, actionSource);
            Field keyField = manaKeyClass.getField("KEY");
            manaKey = keyField.get(null);
            simulate = actionable.getField("SIMULATE").get(null);
            modulate = actionable.getField("MODULATE").get(null);
        }
    }
}
