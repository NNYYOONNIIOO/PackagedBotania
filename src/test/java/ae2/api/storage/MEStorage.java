package ae2.api.storage;

import ae2.api.config.Actionable;
import ae2.api.networking.security.IActionSource;
import ae2.api.stacks.AEKey;

public interface MEStorage {
    long extract(AEKey key, long amount, Actionable mode, IActionSource source);
}
