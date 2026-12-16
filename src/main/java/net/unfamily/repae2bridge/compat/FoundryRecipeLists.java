package net.unfamily.repae2bridge.compat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;

import net.unfamily.repae2bridge.recipe.MatterFoundryRecipe;

/**
 * Shared helpers for JEI / EMI / REI Matter Foundry categories on 26.x.
 */
public final class FoundryRecipeLists {

    private FoundryRecipeLists() {
    }

    public static List<RecipeHolder<MatterFoundryRecipe>> collect() {
        List<RecipeHolder<MatterFoundryRecipe>> list = new ArrayList<>();
        RecipeManager manager = clientOrServerRecipeManager();
        if (manager == null) {
            return list;
        }
        for (RecipeHolder<?> holder : manager.getRecipes()) {
            if (holder.value() instanceof MatterFoundryRecipe) {
                @SuppressWarnings("unchecked")
                RecipeHolder<MatterFoundryRecipe> typed = (RecipeHolder<MatterFoundryRecipe>) holder;
                list.add(typed);
            }
        }
        return list;
    }

    /**
     * Recipe manager for recipe viewer plugins. Prefers the client-side copy
     * ({@code mc.level.getRecipeManager()}), which is synced by the server on both
     * integrated and dedicated servers, so JEI/EMI/REI lists work in multiplayer too.
     * Falls back to the integrated server manager for robustness during reload windows
     * where the client level may briefly hold no recipes yet.
     */
    private static RecipeManager clientOrServerRecipeManager() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            return mc.level.getRecipeManager();
        }
        MinecraftServer server = mc.getSingleplayerServer();
        return server != null ? server.getRecipeManager() : null;
    }

    public static List<ItemStack> expandIngredient(Ingredient ingredient, int count) {
        List<ItemStack> stacks = new ArrayList<>();
        int safe = Math.max(1, count);
        for (ItemStack stack : ingredient.getItems()) {
            if (!stack.isEmpty()) {
                stacks.add(stack.copyWithCount(safe));
            }
        }
        return stacks;
    }
}
