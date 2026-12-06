package nyonio.packagedbotania.recipe;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import java.awt.Color;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import mezz.jei.api.gui.IGuiIngredient;
import net.minecraft.client.Minecraft;
import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import nyonio.packagedbotania.config.PackagedBotaniaConfig;
import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import thelm.packagedauto.api.IPackagePattern;
import vazkii.botania.api.recipe.RecipeRuneAltar;

public class RecipeTypeRuneAltarTest {

    private final int[] encoderSlots = RecipeTypeRuneAltar.SLOTS.toIntArray();
    private List<ItemStack> previousCatalysts;
    private ItemStack configuredCatalyst;

    @BeforeClass
    public static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @Before
    public void setUp() {
        previousCatalysts = PackagedBotaniaConfig.runeAltarCatalysts;
        configuredCatalyst = new ItemStack(Items.FLINT);
        PackagedBotaniaConfig.runeAltarCatalysts = Collections.singletonList(configuredCatalyst);
    }

    @After
    public void tearDown() {
        PackagedBotaniaConfig.runeAltarCatalysts = previousCatalysts;
    }

    @Test
    public void importsFirstMaterialWhenThereAreNoDisplayCatalysts() {
        assertFalse(BotaniaCEuHelper.showsRuneAltarCatalystsInJEI()); // Original Botania is on the test classpath.
        ItemStack material = new ItemStack(Items.BLAZE_ROD);
        Int2ObjectMap<ItemStack> imported = RecipeTypeRuneAltar.getRecipeTransferMap(makeLayout(false, material), false);

        assertEquals(2, imported.size());
        assertStack(configuredCatalyst, imported.get(encoderSlots[0]));
        assertStack(material, imported.get(encoderSlots[1]));
        assertNotSame(material, imported.get(encoderSlots[1]));
    }

    @Test
    public void importsNineMaterialsAndOneConfiguredCatalystAsTwoPackages() {
        ItemStack[] materials = new ItemStack[9];
        for(int i = 0; i < materials.length; i++) {
            materials[i] = new ItemStack(Items.PAPER);
        }
        Int2ObjectMap<ItemStack> imported = RecipeTypeRuneAltar.getRecipeTransferMap(makeLayout(true, materials), true);

        assertEquals(10, imported.size());
        assertStack(configuredCatalyst, imported.get(encoderSlots[0]));
        List<IPackagePattern> patterns = encode(imported, materials).getPatterns();
        assertEquals(2, patterns.size());
        assertEquals(9, patterns.get(0).getInputs().size());
        assertEquals(1, patterns.get(1).getInputs().size());
        assertStack(configuredCatalyst, patterns.get(0).getInputs().get(0));
    }

    @Test
    public void importsAllSixteenMaterialsIncludingItemsAlsoUsedAsCatalysts() {
        ItemStack[] materials = new ItemStack[16];
        materials[0] = configuredCatalyst.copy();
        materials[1] = new ItemStack(Items.STICK); // Same item as the displayed wand.
        for(int i = 2; i < materials.length; i++) {
            materials[i] = new ItemStack(Items.DYE, 1, i - 2);
        }
        Int2ObjectMap<ItemStack> imported = RecipeTypeRuneAltar.getRecipeTransferMap(makeLayout(true, materials), true);

        assertEquals(17, imported.size());
        for(int i = 0; i < materials.length; i++) {
            assertStack(materials[i], imported.get(encoderSlots[i + 1]));
        }
        assertEquals(16, encode(imported, materials).getInputs().size());
    }

    private static Map<Integer, IGuiIngredient<ItemStack>> makeLayout(boolean showsCatalysts, ItemStack... materials) {
        Map<Integer, IGuiIngredient<ItemStack>> layout = new TreeMap<>(Collections.reverseOrder());
        layout.put(0, new Ingredient(true, new ItemStack(Items.CAULDRON)));
        int index = 1;
        if(showsCatalysts) {
            layout.put(index++, new Ingredient(true, new ItemStack(Items.STICK)));
            layout.put(index++, new Ingredient(true, new ItemStack(Items.BRICK)));
        }
        for(ItemStack material : materials) {
            layout.put(index++, new Ingredient(true, material));
        }
        layout.put(index, new Ingredient(false, new ItemStack(Items.EMERALD)));
        return layout;
    }

    private static RecipeInfoRuneAltar encode(Int2ObjectMap<ItemStack> imported, ItemStack[] materials) {
        NonNullList<ItemStack> slots = NonNullList.withSize(81, ItemStack.EMPTY);
        imported.forEach(slots::set);
        RecipeRuneAltar botaniaRecipe = new RecipeRuneAltar(new ItemStack(Items.EMERALD), 1000, (Object[])materials);
        RecipeInfoRuneAltar encoded = new RecipeInfoRuneAltar();
        encoded.generateFromStacks(slots, Collections.singletonList(botaniaRecipe));
        assertTrue(encoded.isValid());
        return encoded;
    }

    private static void assertStack(ItemStack expected, ItemStack actual) {
        assertTrue(ItemStack.areItemStacksEqual(expected, actual));
    }

    private static final class Ingredient implements IGuiIngredient<ItemStack> {
        private final boolean input;
        private final ItemStack stack;

        private Ingredient(boolean input, ItemStack stack) {
            this.input = input;
            this.stack = stack;
        }

        @Override public boolean isInput() { return input; }
        @Override public ItemStack getDisplayedIngredient() { return stack; }
        @Override public List<ItemStack> getAllIngredients() { return Collections.singletonList(stack); }
        @Override public void drawHighlight(Minecraft minecraft, Color color, int x, int y) { }
    }
}
