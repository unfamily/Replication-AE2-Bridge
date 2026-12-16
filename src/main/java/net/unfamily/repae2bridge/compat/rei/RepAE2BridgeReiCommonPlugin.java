package net.unfamily.repae2bridge.compat.rei;

import me.shedaniel.rei.api.common.display.DisplaySerializerRegistry;
import me.shedaniel.rei.api.common.plugins.REICommonPlugin;
import me.shedaniel.rei.api.common.registry.display.ServerDisplayRegistry;
import me.shedaniel.rei.forge.REIPluginCommon;

import net.minecraft.world.item.crafting.RecipeHolder;

import net.unfamily.repae2bridge.compat.FoundryRecipeLists;
import net.unfamily.repae2bridge.recipe.MatterFoundryRecipe;

/**
 * REI common (server + client) plugin for 26.x Server Display Sync.
 * <p>
 * On dedicated servers the client never receives full {@code Recipe} objects from
 * vanilla, and REI's own reload fires before NeoForge's RecipeContentPayload, so the
 * client-side plugin cannot see Matter Foundry recipes on its own. Registering the
 * displays here — from the server's real RecipeManager — lets REI deliver them to
 * every client through its built-in DisplaySyncPacket, with no timing assumptions.
 */
@REIPluginCommon
public class RepAE2BridgeReiCommonPlugin implements REICommonPlugin {

    @Override
    public void registerDisplaySerializer(DisplaySerializerRegistry registry) {
        registry.register(MatterFoundrySyncedReiDisplay.SERIALIZER_ID, MatterFoundrySyncedReiDisplay.Serializer.INSTANCE);
    }

    @Override
    public void registerDisplays(ServerDisplayRegistry registry) {
        for (RecipeHolder<MatterFoundryRecipe> holder : FoundryRecipeLists.collectServer()) {
            registry.add(MatterFoundrySyncedReiDisplay.of(holder));
        }
    }
}
