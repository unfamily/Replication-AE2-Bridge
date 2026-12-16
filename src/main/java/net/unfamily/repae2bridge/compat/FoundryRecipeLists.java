package net.unfamily.repae2bridge.compat;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;

import net.unfamily.repae2bridge.client.ClientRecipeSync;
import net.unfamily.repae2bridge.recipe.ModRecipes;
import net.unfamily.repae2bridge.recipe.MatterFoundryRecipe;

/**
 * Shared helpers for JEI / REI Matter Foundry categories on 26.x.
 * <p>
 * On 26.x the vanilla client never receives full recipe objects: the recipe-update
 * packet only carries property sets, and recipe-book displays skip
 * {@code isSpecial()} recipes (which includes every Matter Foundry recipe). Full
 * recipes reach the client only through NeoForge's RecipeContentPayload for recipe
 * types the server opted into via {@code OnDatapackSyncEvent#sendRecipes}
 * (handled by {@link ClientRecipeSync}). In single player the integrated server's
 * RecipeManager remains the authoritative source.
 */
public final class FoundryRecipeLists {

    private FoundryRecipeLists() {
    }

    public static List<RecipeHolder<MatterFoundryRecipe>> collect() {
        List<RecipeHolder<MatterFoundryRecipe>> list = new ArrayList<>();

        // Dedicated/multiplayer: full recipes arrive via RecipeContentPayload
        // (RecipesReceivedEvent). This is the authoritative client source.
        var synced = ClientRecipeSync.byType(ModRecipes.MATTER_FOUNDRY_TYPE.get());
        if (!synced.isEmpty()) {
            for (RecipeHolder<MatterFoundryRecipe> holder : synced) {
                list.add(holder);
            }
            return list;
        }

        // Single player fallback: integrated server manager (also covers the window
        // before the first payload arrives after joining an integrated world).
        RecipeManager manager = integratedServerRecipeManager();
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
     * Integrated-server manager for offline/single-player use; null on dedicated
     * clients where the synced payload is the only source.
     */
    private static RecipeManager integratedServerRecipeManager() {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        return server != null ? server.getRecipeManager() : null;
    }

    /**
     * Recipes from the authoritative server-side RecipeManager (dedicated server or
     * integrated server). Used by the REI common plugin for Server Display Sync.
     * Empty on a pure client with no integrated server — callers must not use this
     * client-side for viewer registration on dedicated servers.
     */
    public static List<RecipeHolder<MatterFoundryRecipe>> collectServer() {
        List<RecipeHolder<MatterFoundryRecipe>> list = new ArrayList<>();
        RecipeManager manager;
        var server = dev.architectury.utils.GameInstance.getServer();
        if (server != null) {
            manager = server.getRecipeManager();
        } else {
            Minecraft mc = Minecraft.getInstance();
            var integrated = mc.getSingleplayerServer();
            manager = integrated != null ? integrated.getRecipeManager() : null;
        }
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

    public static List<ItemStack> expandIngredient(Ingredient ingredient, int count) {
        List<ItemStack> stacks = new ArrayList<>();
        int safe = Math.max(1, count);
        ingredient.items().forEach(holder -> stacks.add(new ItemStack(holder.value(), safe)));
        return stacks;
    }
}
