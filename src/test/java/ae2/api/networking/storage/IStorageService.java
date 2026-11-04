package ae2.api.networking.storage;

import ae2.api.storage.MEStorageMonitor;

public interface IStorageService {
    MEStorageMonitor getInventory();
}
