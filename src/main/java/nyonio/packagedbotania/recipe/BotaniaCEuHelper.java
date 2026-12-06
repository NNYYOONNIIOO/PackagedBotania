package nyonio.packagedbotania.recipe;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Set;

import net.minecraft.item.ItemStack;

public class BotaniaCEuHelper {

    private static final String CONFIG_HANDLER = "vazkii.botania.common.core.handler.ConfigHandler";
    private static Boolean loaded = null;
    private static Field retainedItemsSetField;
    private static Method stringifyStackMethod;

    public static boolean isLoaded() {
        if(loaded == null) {
            try {
                Class<?> configHandlerClass = Class.forName(CONFIG_HANDLER);
                retainedItemsSetField = configHandlerClass.getField("runicAltarRetainedItemsSet");
                Class<?> inventoryHelperClass = Class.forName("vazkii.botania.common.core.helper.InventoryHelper");
                stringifyStackMethod = inventoryHelperClass.getMethod("stringifyStack", ItemStack.class);
                loaded = true;
            } catch(Exception e) {
                loaded = false;
            }
        }
        return loaded;
    }

    public static boolean shouldRetainAfterCraft(ItemStack stack) {
        if(!isLoaded()) {
            return false;
        }
        try {
            Set<?> retainedSet = (Set<?>) retainedItemsSetField.get(null);
            String itemString = (String) stringifyStackMethod.invoke(null, stack);
            return retainedSet.contains(itemString);
        } catch(Exception e) {
            return false;
        }
    }

    static boolean showsRuneAltarCatalystsInJEI() {
        Field field = JEICatalystConfig.ADD_CATALYSTS;
        if(field == null) {
            return false;
        }
        try {
            return field.getBoolean(null);
        } catch(IllegalAccessException e) {
            return false;
        }
    }

    private static class JEICatalystConfig {
        private static final Field ADD_CATALYSTS = findField();

        private static Field findField() {
            try {
                return Class.forName(CONFIG_HANDLER).getField("addCatalystsToJEI");
            } catch(ClassNotFoundException | NoSuchFieldException e) {
                // Original Botania has no catalyst display option.
                return null;
            }
        }
    }
}
