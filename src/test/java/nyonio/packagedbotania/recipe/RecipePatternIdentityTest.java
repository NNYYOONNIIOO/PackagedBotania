package nyonio.packagedbotania.recipe;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import net.minecraft.init.Bootstrap;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.junit.BeforeClass;
import org.junit.Test;
import thelm.packagedauto.api.IRecipeInfo;

public class RecipePatternIdentityTest {

    @BeforeClass
    public static void bootstrapMinecraft() {
        Bootstrap.register();
    }

    @Test
    public void restoredCpuPatternFindsTheRegisteredProviderRecipe() {
        for(Supplier<IRecipeInfo> factory : Arrays.<Supplier<IRecipeInfo>>asList(
                RecipeInfoRuneAltar::new, RecipeInfoApothecary::new, RecipeInfoBrewery::new,
                RecipeInfoManaInfuser::new, RecipeInfoAlfheimPortal::new,
                RecipeInfoManaPool::new, RecipeInfoPureDaisy::new)) {
            IRecipeInfo providerRecipe = factory.get();
            providerRecipe.readFromNBT(recipeData(1, 3, "original"));
            IRecipeInfo cpuRecipe = factory.get();
            cpuRecipe.readFromNBT(providerRecipe.writeToNBT(new NBTTagCompound()).copy());

            String type = providerRecipe.getClass().getSimpleName();
            assertFalse(type, providerRecipe.getInputs().isEmpty());
            assertNotSame(type, providerRecipe.getInputs().get(0), cpuRecipe.getInputs().get(0));
            assertEquals(type, providerRecipe, cpuRecipe);
            assertEquals(type, cpuRecipe, providerRecipe);
            assertEquals(type, providerRecipe.hashCode(), cpuRecipe.hashCode());

            // Packaging Provider and PackagedAuto use recipe equality for their AE2 pattern keys.
            Map<IRecipeInfo, Object> providers = new HashMap<>();
            Object provider = new Object();
            providers.put(providerRecipe, provider);
            assertSame(type, provider, providers.get(cpuRecipe));
        }
    }

    @Test
    public void differentRuneAltarStackContentsRemainDifferentPatterns() {
        RecipeInfoRuneAltar original = runeAltar(recipeData(1, 3, "original"));
        assertNotEquals(original, runeAltar(recipeData(2, 3, "original")));
        assertNotEquals(original, runeAltar(recipeData(1, 4, "original")));
        assertNotEquals(original, runeAltar(recipeData(1, 3, "different")));
    }

    private static RecipeInfoRuneAltar runeAltar(NBTTagCompound nbt) {
        RecipeInfoRuneAltar recipe = new RecipeInfoRuneAltar();
        recipe.readFromNBT(nbt);
        return recipe;
    }

    private static NBTTagCompound recipeData(int count, int damage, String name) {
        ItemStack material = new ItemStack(Items.DYE, count, damage);
        material.setStackDisplayName(name);
        NBTTagCompound input = material.writeToNBT(new NBTTagCompound());
        NBTTagCompound output = new ItemStack(Items.EMERALD).writeToNBT(new NBTTagCompound());
        NBTTagList inputs = new NBTTagList();
        inputs.appendTag(input.copy());
        inputs.appendTag(new ItemStack(Items.PRISMARINE_CRYSTALS).writeToNBT(new NBTTagCompound()));
        NBTTagList outputs = new NBTTagList();
        outputs.appendTag(output.copy());

        NBTTagCompound nbt = new NBTTagCompound();
        nbt.setTag("Input", input);
        nbt.setTag("Inputs", inputs);
        nbt.setTag("Output", output);
        nbt.setTag("Outputs", outputs);
        nbt.setTag("BrewContainer", new ItemStack(Items.GLASS_BOTTLE).writeToNBT(new NBTTagCompound()));
        nbt.setInteger("Mana", 20000);
        nbt.setInteger("ManaCost", 20000);
        return nbt;
    }
}
