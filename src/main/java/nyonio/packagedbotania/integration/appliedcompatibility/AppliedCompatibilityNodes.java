package nyonio.packagedbotania.integration.appliedcompatibility;

import java.lang.reflect.Method;

import javax.annotation.Nullable;

public final class AppliedCompatibilityNodes {

    private AppliedCompatibilityNodes() {}

    /** Returns null when the installed bridge does not expose managed node readiness. */
    @Nullable
    public static Boolean isReady(Object tile) {
        Access access = Access.INSTANCE;
        if(access == null || !access.owner.isInstance(tile)) {
            return null;
        }
        try {
            Object node = access.getNode.invoke(tile);
            return node != null && (Boolean)access.isReady.invoke(node);
        } catch(ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    // Only link to the optional Java 25 API when running with Supergiant.
    private static final class Access {
        private static final Access INSTANCE = load();

        private final Class<?> owner;
        private final Method getNode;
        private final Method isReady;

        private Access() throws ReflectiveOperationException {
            owner = Class.forName("github.formlessdragon.appcompat.bridge.packagedauto.PackagedAutoNodeAccess");
            getNode = owner.getMethod("appcompat$mainNode");
            isReady = getNode.getReturnType().getMethod("isReady");
        }

        private static Access load() {
            try {
                return new Access();
            } catch(ReflectiveOperationException | LinkageError e) {
                return null;
            }
        }
    }
}
