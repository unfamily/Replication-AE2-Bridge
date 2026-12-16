package net.unfamily.repae2bridge.compat.rei;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.display.Display;
import me.shedaniel.rei.api.common.display.DisplaySerializer;
import me.shedaniel.rei.api.common.entry.EntryIngredient;
import me.shedaniel.rei.api.common.util.EntryIngredients;

import com.buuz135.replication.ReplicationRegistry;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import com.buuz135.replication.api.IMatterType;

import net.unfamily.repae2bridge.Config;
import net.unfamily.repae2bridge.RepAE2Bridge;
import net.unfamily.repae2bridge.recipe.ModRecipes;
import net.unfamily.repae2bridge.recipe.MatterFoundryRecipe;
import net.unfamily.repae2bridge.util.MatterTypeUtil;

/**
 * REI display for Matter Foundry recipes that is safe to serialize and sync
 * server -&gt; client via REI's DisplaySyncPacket (REI 26.x Server Display Sync).
 * <p>
 * The payload carries sync-safe data only (recipe id, output, counted inputs,
 * matter costs, energy). The live {@link MatterFoundryRecipe} reference is resolved
 * lazily on the client from {@code ClientRecipeSync} (full recipes delivered through
 * NeoForge's RecipeContentPayload), so the transfer handler keeps working on
 * dedicated servers; while the live recipe is unavailable, the synced payload itself
 * provides the input entries.
 */
public final class MatterFoundrySyncedReiDisplay implements Display, MatterFoundryReiView {

    /** Serializer registry id. */
    public static final Identifier SERIALIZER_ID = Identifier.fromNamespaceAndPath(
            RepAE2Bridge.MOD_ID, "matter_foundry_synced");

    /** Entry count cap per ingredient to keep the sync packet bounded. */
    private static final int MAX_PREVIEW_STACKS = 8;

    /** Sync-safe snapshot of one counted item input. */
    public record SyncedInput(List<ItemStack> stacks, int count) {
    }

    private final Identifier recipeId;
    private final ItemStack output;
    private final List<SyncedInput> inputs;
    private final List<Identifier> matterIds;
    private final List<Integer> matterAmounts;
    private final int energy;
    /** Lazily resolved live recipe (client only; null on the server side). */
    private volatile MatterFoundryRecipe resolvedRecipe;

    public MatterFoundrySyncedReiDisplay(Identifier recipeId, ItemStack output,
            List<SyncedInput> inputs, List<Identifier> matterIds,
            List<Integer> matterAmounts, int energy) {
        this.recipeId = recipeId;
        this.output = output;
        this.inputs = List.copyOf(inputs);
        this.matterIds = List.copyOf(matterIds);
        this.matterAmounts = List.copyOf(matterAmounts);
        this.energy = energy;
    }

    /**
     * Builds the synced display from a live recipe holder (server side or single player).
     */
    public static MatterFoundrySyncedReiDisplay of(RecipeHolder<MatterFoundryRecipe> holder) {
        MatterFoundryRecipe recipe = holder.value();
        List<SyncedInput> inputs = new ArrayList<>();
        for (MatterFoundryRecipe.CountedIngredient input : recipe.getInputs()) {
            List<ItemStack> stacks = new ArrayList<>();
            for (var itemHolder : input.ingredient().items().toList()) {
                ItemStack stack = new ItemStack(itemHolder.value());
                if (!stack.isEmpty() && stacks.size() < MAX_PREVIEW_STACKS) {
                    stacks.add(stack.copyWithCount(Math.max(1, input.count())));
                }
                if (stacks.size() >= MAX_PREVIEW_STACKS) {
                    break;
                }
            }
            inputs.add(new SyncedInput(stacks, input.count()));
        }
        List<Identifier> matterIds = new ArrayList<>();
        List<Integer> matterAmounts = new ArrayList<>();
        for (MatterFoundryRecipe.MatterCost cost : recipe.getMatter()) {
            matterIds.add(cost.matterId());
            matterAmounts.add(cost.amount());
        }
        return new MatterFoundrySyncedReiDisplay(holder.id().identifier(), recipe.getResultItem(),
                inputs, matterIds, matterAmounts, recipe.getEnergy());
    }

    /**
     * Lazily resolves the live recipe on the client from the NeoForge full-recipe sync.
     */
    public MatterFoundryRecipe recipe() {
        MatterFoundryRecipe live = resolvedRecipe;
        if (live == null) {
            live = findLiveRecipe();
            resolvedRecipe = live;
        }
        return live;
    }

    private MatterFoundryRecipe findLiveRecipe() {
        for (RecipeHolder<MatterFoundryRecipe> holder : net.unfamily.repae2bridge.client.ClientRecipeSync
                .byType(ModRecipes.MATTER_FOUNDRY_TYPE.get())) {
            if (holder.id().identifier().equals(recipeId)) {
                return holder.value();
            }
        }
        return null;
    }

    @Override
    public int getEnergy() {
        return energy;
    }

    @Override
    public int getTicks() {
        return Math.max(1, energy / Math.max(1, Config.matterFoundryEnergyPerTick));
    }

    @Override
    public Identifier getRecipeId() {
        return recipeId;
    }

    @Override
    public List<EntryIngredient> getItemInputs() {
        List<EntryIngredient> all = new ArrayList<>();
        for (SyncedInput input : inputs) {
            if (!input.stacks().isEmpty()) {
                all.add(EntryIngredients.ofItemStacks(input.stacks()));
            }
        }
        return all;
    }

    @Override
    public List<EntryIngredient> getMatterInputs() {
        List<EntryIngredient> all = new ArrayList<>();
        for (Identifier matterId : matterIds) {
            Item item = displayItemForMatter(matterId);
            if (item != null) {
                all.add(EntryIngredients.of(new ItemStack(item)));
            }
        }
        return all;
    }

    @Override
    public List<Long> getMatterAmounts() {
        List<Long> all = new ArrayList<>();
        for (Integer amount : matterAmounts) {
            all.add(amount == null ? 0L : (long) amount);
        }
        return all;
    }

    /** Direct accessor for the stream codec (avoids wrapper copies). */
    private List<SyncedInput> inputs() {
        return inputs;
    }

    @Override
    public List<EntryIngredient> getInputEntries() {
        List<EntryIngredient> all = new ArrayList<>(getItemInputs());
        all.addAll(getMatterInputs());
        return all;
    }

    /**
     * Resolves the display item for a matter registry id via the live registry.
     */
    @org.jetbrains.annotations.Nullable
    private Item displayItemForMatter(Identifier matterId) {
        var registry = ReplicationRegistry.MATTER_TYPES_REGISTRY;
        if (registry == null) {
            return null;
        }
        IMatterType type = registry.getValue(matterId);
        if (type == null) {
            return null;
        }
        Item item = MatterTypeUtil.getDisplayItemForMatterType(type);
        return item != null ? item : net.unfamily.repae2bridge.util.DynamicMatterRegistry.getMatterItem(type);
    }

    @Override
    public List<EntryIngredient> getOutputEntries() {
        List<EntryIngredient> all = new ArrayList<>();
        if (output != null && !output.isEmpty()) {
            all.add(EntryIngredients.of(output));
        }
        return all;
    }

    @Override
    public CategoryIdentifier<?> getCategoryIdentifier() {
        return MatterFoundryReiCategory.CATEGORY_ID;
    }

    @Override
    public Optional<Identifier> getDisplayLocation() {
        return Optional.of(recipeId);
    }

    /**
     * Registered in {@code RepAE2BridgeReiCommonPlugin#registerDisplaySerializer};
     * required by REI 26.x server display sync.
     */
    @Override
    public DisplaySerializer<? extends Display> getSerializer() {
        return Serializer.INSTANCE;
    }

    /** Codec/stream serializer registered with REI's DisplaySerializerRegistry. */
    public static final class Serializer implements DisplaySerializer<MatterFoundrySyncedReiDisplay> {
        public static final Serializer INSTANCE = new Serializer();

        private static final Codec<MatterFoundrySyncedReiDisplay> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Identifier.CODEC.fieldOf("recipe_id").forGetter(d -> d.recipeId),
                ItemStack.CODEC.fieldOf("output").forGetter(d -> d.output),
                Serializer.SyncedInputAccess.codec().listOf().fieldOf("inputs").forGetter(d -> d.inputs),
                Identifier.CODEC.listOf().fieldOf("matter_ids").forGetter(d -> d.matterIds),
                Codec.INT.listOf().fieldOf("matter_amounts").forGetter(d -> d.matterAmounts),
                Codec.INT.fieldOf("energy").forGetter(d -> d.energy)
        ).apply(instance, MatterFoundrySyncedReiDisplay::new));

        private static final StreamCodec<RegistryFriendlyByteBuf, MatterFoundrySyncedReiDisplay> STREAM_CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, d -> d.recipeId,
                ItemStack.STREAM_CODEC, d -> d.output,
                Serializer.SyncedInputAccess.streamCodec().apply(ByteBufCodecs.list()), MatterFoundrySyncedReiDisplay::inputs,
                Identifier.STREAM_CODEC.apply(ByteBufCodecs.list()), d -> d.matterIds,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list()), d -> d.matterAmounts,
                ByteBufCodecs.VAR_INT, d -> d.energy,
                MatterFoundrySyncedReiDisplay::new);

        @Override
        public MapCodec<MatterFoundrySyncedReiDisplay> codec() {
            return MapCodec.assumeMapUnsafe(CODEC);
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, MatterFoundrySyncedReiDisplay> streamCodec() {
            return STREAM_CODEC;
        }

        private record SyncedInputCodec() {
            private static final Codec<SyncedInput> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    ItemStack.CODEC.listOf().fieldOf("stacks").forGetter(SyncedInput::stacks),
                    Codec.INT.fieldOf("count").forGetter(SyncedInput::count)
            ).apply(instance, SyncedInput::new));

            private static final StreamCodec<RegistryFriendlyByteBuf, SyncedInput> STREAM_CODEC = StreamCodec.composite(
                    ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()), SyncedInput::stacks,
                    ByteBufCodecs.VAR_INT, SyncedInput::count,
                    SyncedInput::new);
        }

        /** Codec accessor used by the outer codec (record accessors must be method refs). */
        private static final class SyncedInputAccess {
            private SyncedInputAccess() {
            }

            static Codec<SyncedInput> codec() {
                return SyncedInputCodec.CODEC;
            }

            static StreamCodec<RegistryFriendlyByteBuf, SyncedInput> streamCodec() {
                return SyncedInputCodec.STREAM_CODEC;
            }
        }
    }
}
