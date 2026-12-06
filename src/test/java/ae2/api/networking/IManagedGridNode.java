package ae2.api.networking;

public interface IManagedGridNode {
    IGrid getGrid();

    default boolean isReady() {
        return getGrid() != null;
    }
}
