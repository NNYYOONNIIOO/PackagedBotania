package github.formlessdragon.appcompat.bridge.packagedauto;

public final class PackagedAutoActionSourceBridge {
    public static appeng.api.networking.security.IActionSource lastSource;
    public static final ae2.api.networking.security.IActionSource CONVERTED_SOURCE =
            new ae2.api.networking.security.IActionSource() { };

    private PackagedAutoActionSourceBridge() {
    }

    public static ae2.api.networking.security.IActionSource toNew(appeng.api.networking.security.IActionSource source) {
        lastSource = source;
        return CONVERTED_SOURCE;
    }
}
