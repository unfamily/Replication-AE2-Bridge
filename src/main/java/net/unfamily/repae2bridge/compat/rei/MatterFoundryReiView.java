package net.unfamily.repae2bridge.compat.rei;

import java.util.List;

import me.shedaniel.rei.api.common.entry.EntryIngredient;

import net.minecraft.resources.Identifier;

/**
 * Client-side view shared by the locally-registered {@link MatterFoundryReiDisplay}
 * and the server-synced {@link MatterFoundrySyncedReiDisplay}, so the category and
 * transfer handler can render/move items without caring where the display came from.
 */
public interface MatterFoundryReiView {

    /** Item input ingredients (already expanded, without matter rows). */
    List<EntryIngredient> getItemInputs();

    /** Matter ingredient rows in recipe order. */
    List<EntryIngredient> getMatterInputs();

    /** Matter amounts aligned with {@link #getMatterInputs()}. */
    List<Long> getMatterAmounts();

    /** Craft energy cost in FE. */
    int getEnergy();

    /** Ticks derived from energy and configured FE/t. */
    int getTicks();

    /** Registry id of the source recipe. */
    Identifier getRecipeId();
}
