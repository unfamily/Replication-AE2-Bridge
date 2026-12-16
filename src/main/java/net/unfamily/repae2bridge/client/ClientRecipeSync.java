package net.unfamily.repae2bridge.client;

import java.util.Collection;

import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.unfamily.repae2bridge.Config;
import net.unfamily.repae2bridge.RepAE2Bridge;

/**
 * Client-side holder for full recipe data synced by NeoForge's RecipeContentPayload.
 * <p>
 * On 26.x the vanilla client never receives complete {@link Recipe} objects: the
 * recipe-update packet only carries recipe property sets, and the recipe book only
 * carries display entries (skipping {@code isSpecial()} recipes entirely, which
 * includes every Matter Foundry recipe). Full recipes are delivered only for recipe
 * types the server opted into via {@code OnDatapackSyncEvent#sendRecipes}
 * (see {@code ServerLifecycleEventHandler#onDatapackSync}) and are handed to the
 * client through {@link RecipesReceivedEvent}.
 * <p>
 * Recipe viewer plugins (JEI / REI) and the Matter Foundry screen read recipes from
 * here when running against a dedicated server; in single player the integrated
 * server's RecipeManager is used instead.
 */
@EventBusSubscriber(modid = RepAE2Bridge.MOD_ID, value = Dist.CLIENT)
public final class ClientRecipeSync {

    private static final Logger LOGGER = LoggerFactory.getLogger(ClientRecipeSync.class);

    private static volatile RecipeMap syncedRecipeMap = RecipeMap.EMPTY;

    private ClientRecipeSync() {
    }

    @SubscribeEvent
    public static void onRecipesReceived(RecipesReceivedEvent event) {
        syncedRecipeMap = event.getRecipeMap();
        if (Config.matterFoundryLogging) {
            LOGGER.info("RepAE2Bridge: Received {} synced recipes from server across {} recipe type(s)",
                    syncedRecipeMap.values().size(), event.getRecipeTypes().size());
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        syncedRecipeMap = RecipeMap.EMPTY;
    }

    /**
     * True once at least one RecipeContentPayload has arrived for the current session.
     */
    public static boolean hasSyncedRecipes() {
        return !syncedRecipeMap.values().isEmpty();
    }

    /**
     * All synced recipes of the given type. Empty when nothing was synced (or offline).
     */
    public static <I extends net.minecraft.world.item.crafting.RecipeInput, T extends Recipe<I>> Collection<RecipeHolder<T>> byType(
            RecipeType<T> type) {
        RecipeMap map = syncedRecipeMap;
        return map.byType(type);
    }
}
