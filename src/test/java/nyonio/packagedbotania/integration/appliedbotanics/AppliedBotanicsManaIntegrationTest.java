package nyonio.packagedbotania.integration.appliedbotanics;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import java.lang.reflect.Proxy;

import ae2.api.config.Actionable;
import ae2.api.networking.IManagedGridNode;
import ae2.api.networking.security.IActionSource;
import ae2.api.stacks.AEKey;
import ae2.api.storage.MEStorageMonitor;
import appbot.ae2.AEManaKey;
import github.formlessdragon.appcompat.bridge.packagedauto.PackagedAutoActionSourceBridge;
import github.formlessdragon.appcompat.bridge.packagedauto.PackagedAutoNodeAccess;
import org.junit.Test;

public class AppliedBotanicsManaIntegrationTest {

    private final appeng.api.networking.security.IActionSource oldSource =
            (appeng.api.networking.security.IActionSource)Proxy.newProxyInstance(
                    getClass().getClassLoader(),
                    new Class<?>[] {appeng.api.networking.security.IActionSource.class},
                    (proxy, method, arguments) -> null);

    @Test
    public void simulatesAndExtractsOnlyAvailableMana() {
        TestStorage storage = new TestStorage(75);
        TestTile tile = new TestTile(() -> () -> () -> storage);

        assertEquals(50, AppliedBotanicsManaIntegration.extractMana(tile, oldSource, 50, true));
        assertEquals(75, storage.mana);
        assertEquals(50, AppliedBotanicsManaIntegration.extractMana(tile, oldSource, 50, false));
        assertEquals(25, storage.mana);
        assertEquals(25, AppliedBotanicsManaIntegration.extractMana(tile, oldSource, 50, false));
        assertEquals(0, storage.mana);
        assertEquals(0, AppliedBotanicsManaIntegration.extractMana(tile, oldSource, 50, false));
        assertEquals(4, storage.calls);
        assertSame(oldSource, PackagedAutoActionSourceBridge.lastSource);
    }

    @Test
    public void ignoresInvalidRequestsAndMissingNetworkParts() {
        TestStorage storage = new TestStorage(100);
        TestTile connected = new TestTile(() -> () -> () -> storage);

        assertEquals(0, AppliedBotanicsManaIntegration.extractMana(null, oldSource, 50, false));
        assertEquals(0, AppliedBotanicsManaIntegration.extractMana(connected, null, 50, false));
        assertEquals(0, AppliedBotanicsManaIntegration.extractMana(connected, oldSource, 0, false));
        assertEquals(0, AppliedBotanicsManaIntegration.extractMana(connected, oldSource, -1, false));
        assertEquals(0, AppliedBotanicsManaIntegration.extractMana(new TestTile(null), oldSource, 50, false));
        assertEquals(0, AppliedBotanicsManaIntegration.extractMana(new TestTile(() -> null), oldSource, 50, false));
        assertEquals(0, AppliedBotanicsManaIntegration.extractMana(new TestTile(() -> () -> null), oldSource, 50, false));
        assertEquals(0, AppliedBotanicsManaIntegration.extractMana(new TestTile(() -> () -> () -> null), oldSource, 50, false));
        assertEquals(0, storage.calls);
        assertEquals(100, storage.mana);
    }

    @Test
    public void boundsUnexpectedStorageResults() {
        TestTile negative = tileWithResult(-1);
        TestTile excessive = tileWithResult((long)Integer.MAX_VALUE + 1L);

        assertEquals(0, AppliedBotanicsManaIntegration.extractMana(negative, oldSource, 42, false));
        assertEquals(42, AppliedBotanicsManaIntegration.extractMana(excessive, oldSource, 42, false));
    }

    private static TestTile tileWithResult(long result) {
        MEStorageMonitor storage = (key, amount, mode, source) -> result;
        return new TestTile(() -> () -> () -> storage);
    }

    private static final class TestTile implements PackagedAutoNodeAccess {
        private final IManagedGridNode node;

        private TestTile(IManagedGridNode node) {
            this.node = node;
        }

        @Override
        public IManagedGridNode appcompat$mainNode() {
            return node;
        }
    }

    private static final class TestStorage implements MEStorageMonitor {
        private long mana;
        private int calls;

        private TestStorage(long mana) {
            this.mana = mana;
        }

        @Override
        public long extract(AEKey key, long amount, Actionable mode, IActionSource source) {
            assertSame(AEManaKey.KEY, key);
            assertSame(PackagedAutoActionSourceBridge.CONVERTED_SOURCE, source);
            calls++;
            long result = Math.min(mana, amount);
            if(mode == Actionable.MODULATE) {
                mana -= result;
            }
            return result;
        }
    }
}
