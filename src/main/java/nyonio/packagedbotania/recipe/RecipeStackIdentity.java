package nyonio.packagedbotania.recipe;

import java.util.List;
import java.util.Objects;

import net.minecraft.item.ItemStack;

final class RecipeStackIdentity {

    private RecipeStackIdentity() {}

    static boolean sameStacks(List<ItemStack> first, List<ItemStack> second) {
        if(first.size() != second.size()) {
            return false;
        }
        for(int i = 0; i < first.size(); i++) {
            if(!ItemStack.areItemStacksEqual(first.get(i), second.get(i))) {
                return false;
            }
        }
        return true;
    }

    static int hashStacks(List<ItemStack> stacks) {
        int hash = 1;
        for(ItemStack stack : stacks) {
            hash = 31 * hash + hashStack(stack);
        }
        return hash;
    }

    static int hashStack(ItemStack stack) {
        if(stack.isEmpty()) {
            return 0;
        }
        // Equality checks raw damage and caps; damage accessors can be overridden by items.
        // Hash only fields guaranteed equal by ItemStack.areItemStacksEqual.
        int hash = 31 * System.identityHashCode(stack.getItem()) + stack.getCount();
        return 31 * hash + Objects.hashCode(stack.getTagCompound());
    }
}
