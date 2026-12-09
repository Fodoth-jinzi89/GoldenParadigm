package net.fodoth.skina.goldenparadigm.multiblock.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.fodoth.skina.goldenparadigm.multiblock.api.recipe.MultiblockRecipe;
import net.fodoth.skina.goldenparadigm.multiblock.api.recipe.MultiblockRecipeInput;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * One reaction performed by the chemical kettle.
 *
 * <p>原实现 ships recipe types for its own stations (compressor, roller press, …) but none for a
 * generic reaction, so the kettle declares its own. Everything that makes a recipe usable by an 原实现
 * multiblock — {@code matches}, {@code assemble}, {@code getResultItem} — already has a working
 * default on {@link MultiblockRecipe}; only the data and the timing are supplied here.</p>
 *
 * <p>Both sides are plain lists of {@link GPReactionStack}, so any number of items, fluids,
 * Mekanism chemicals and other AE keys can appear on either side. 原实现的 own interface only speaks
 * items and fluids — {@link #getItemInputs()} and friends therefore expose the matching subset,
 * and the machine's own tick path reads the full lists. See {@link GPReactionStacks} for the
 * conversions.</p>
 *
 * <p>Energy is charged per tick, not up front: {@code processingTime} is the number of ticks the
 * craft runs, and {@code energyPerTick} is taken from the input ports on each of them. The total
 * cost is therefore {@code processingTime * energyPerTick}.</p>
 */
public class GPChemicalReactionRecipe implements MultiblockRecipe {

    public static final String ID = "chemical_reaction";

    private final List<GPReactionStack> inputs;
    private final List<GPReactionStack> outputs;
    private final int processingTime;
    private final int energyPerTick;

    /** The mode this reaction belongs to; {@link #ANY_MODE} matches every port mode. */
    private final int mode;

    /**
     * The recipe type this instance belongs to.
     *
     * <p>Carried rather than assumed. The advanced kettle reuses this class, so a fixed type would
     * file every advanced recipe under the basic type — an empty advanced page, and a basic page
     * listing recipes its machine cannot run.</p>
     */
    private final RecipeType<?> type;

    /**
     * The serializer that built this instance.
     *
     * <p>Carried for the same reason as {@link #type}: the two registries each own a serializer
     * instance, and {@code getSerializer()} is what the game writes back into a recipe holder. A
     * fixed answer would claim the basic serializer for an advanced recipe.</p>
     */
    private final RecipeSerializer<?> serializer;

    /** The wildcard mode: a recipe carrying it runs under any port mode. */
    public static final int ANY_MODE = 0;

    @SuppressWarnings("unused")
    public GPChemicalReactionRecipe(List<GPReactionStack> inputs,
                                    List<GPReactionStack> outputs,
                                    int processingTime,
                                    int energyPerTick) {
        this(inputs, outputs, processingTime, energyPerTick, ANY_MODE,
                GPChemicalReactionRecipes.TYPE.get(), GPChemicalReactionRecipes.SERIALIZER.get());
    }

    public GPChemicalReactionRecipe(List<GPReactionStack> inputs,
                                    List<GPReactionStack> outputs,
                                    int processingTime,
                                    int energyPerTick,
                                    int mode) {
        this(inputs, outputs, processingTime, energyPerTick, mode,
                GPChemicalReactionRecipes.TYPE.get(), GPChemicalReactionRecipes.SERIALIZER.get());
    }

    public GPChemicalReactionRecipe(List<GPReactionStack> inputs,
                                    List<GPReactionStack> outputs,
                                    int processingTime,
                                    int energyPerTick,
                                    int mode,
                                    RecipeType<?> type,
                                    RecipeSerializer<?> serializer) {
        this.inputs = List.copyOf(inputs);
        this.outputs = List.copyOf(outputs);
        this.processingTime = processingTime;
        this.energyPerTick = energyPerTick;
        this.mode = mode;
        this.type = type;
        this.serializer = serializer;
    }

    /**
     * The mode this reaction belongs to.
     *
     * <p>Ports declare which modes they serve, and the machine works through those modes in the
     * order its ports are ranked. A recipe marked {@link #ANY_MODE} skips that ranking and is
     * eligible under every mode.</p>
     */
    public int mode() {
        return this.mode;
    }

    /** Every input, across all kinds. */
    public List<GPReactionStack> inputs() {
        return this.inputs;
    }

    /** Every output, across all kinds. */
    public List<GPReactionStack> outputs() {
        return this.outputs;
    }

    /** Total energy the reaction draws over its whole run. */
    public long totalEnergy() {
        return (long) this.processingTime * (long) this.energyPerTick;
    }

    // --- 原实现的 item/fluid-only view -------------------------------------------------------
    //
    // The base interface predates the extra kinds and is what 原实现的 own matcher and port code
    // reads. Only the matching subset is reported so nothing downstream sees a stack it cannot
    // handle; the machine's tick path uses inputs()/outputs() directly.

    @Override
    public List<ItemStack> getItemInputs() {
        return this.inputs.stream()
                .filter(stack -> stack.kind() == GPReactionStack.Kind.ITEM)
                .map(GPReactionStack::toItemStack)
                .toList();
    }

    @Override
    public List<FluidStack> getFluidInputs() {
        return this.inputs.stream()
                .filter(stack -> stack.kind() == GPReactionStack.Kind.FLUID)
                .map(GPReactionStack::toFluidStack)
                .toList();
    }

    @Override
    public List<ItemStack> getItemOutputs() {
        return this.outputs.stream()
                .filter(stack -> stack.kind() == GPReactionStack.Kind.ITEM)
                .map(GPReactionStack::toItemStack)
                .toList();
    }

    @Override
    public List<FluidStack> getFluidOutputs() {
        return this.outputs.stream()
                .filter(stack -> stack.kind() == GPReactionStack.Kind.FLUID)
                .map(GPReactionStack::toFluidStack)
                .toList();
    }

    @Override
    public int getProcessingTime() {
        return this.processingTime;
    }

    @Override
    public int getEnergyPerTick() {
        return this.energyPerTick;
    }

    /** Flattened ingredients, so JEI/EMI and 原实现的 own bookkeeping can enumerate the item inputs. */
    @Override
    public @NotNull NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> ingredients = NonNullList.create();
        for (GPReactionStack stack : this.inputs) {
            if (stack.kind() != GPReactionStack.Kind.ITEM) {
                continue;
            }
            ItemStack item = stack.toItemStack();
            if (!item.isEmpty()) {
                // A stack stands for itself; repeating it would inflate the ingredient count
                // without changing what the recipe accepts.
                ingredients.add(Ingredient.of(item.getItem()));
            }
        }
        return ingredients;
    }

    @Override
    public boolean matches(MultiblockRecipeInput input, Level level) {
        // Own matching rather than 原实现的: a reaction may name an item by id alone (a used coolant
        // cell), and an exact-component comparison would never find it. Counts, partially filled
        // ports and fluids are all handled by GPReactionMatcher.
        return GPReactionMatcher.plan(this.inputs, 1L, input.getItems()) != null
                && GPReactionMatcher.matchesFluids(this.inputs, 1L, input.getFluids());
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public @NotNull ItemStack assemble(MultiblockRecipeInput input, HolderLookup.Provider registries) {
        return this.outputs.stream()
                .filter(stack -> stack.kind() == GPReactionStack.Kind.ITEM)
                .map(GPReactionStack::toItemStack)
                .findFirst()
                .orElse(ItemStack.EMPTY);
    }

    @Override
    public @NotNull ItemStack getResultItem(HolderLookup.Provider registries) {
        return assemble(MultiblockRecipeInput.EMPTY, registries);
    }

    @Override
    public @NotNull RecipeSerializer<?> getSerializer() {
        return this.serializer;
    }

    @Override
    public @NotNull RecipeType<?> getType() {
        return this.type;
    }

    /**
     * Datapack shape: {@code inputs}, {@code outputs}, {@code processing_time}, {@code energy_per_tick}, {@code mode}.
     *
     * <p>One instance per recipe type: parsing gets no context, so the type has to come from the
     * instance. Both registries construct their own with their own type.</p>
     */
    public static final class Serializer implements RecipeSerializer<GPChemicalReactionRecipe> {

        private final RecipeType<?> type;

        private final MapCodec<GPChemicalReactionRecipe> codec;

        private final StreamCodec<RegistryFriendlyByteBuf, GPChemicalReactionRecipe> streamCodec;

        public Serializer(RecipeType<?> type) {
            this.type = type;

            this.codec = RecordCodecBuilder.mapCodec(instance -> instance.group(
                    GPReactionStack.CODEC.listOf()
                            .fieldOf("inputs").forGetter(GPChemicalReactionRecipe::inputs),
                    GPReactionStack.CODEC.listOf()
                            .optionalFieldOf("outputs", List.of())
                            .forGetter(GPChemicalReactionRecipe::outputs),
                    Codec.INT.optionalFieldOf("processing_time", 40)
                            .forGetter(GPChemicalReactionRecipe::getProcessingTime),
                    Codec.INT.optionalFieldOf("energy_per_tick", 0)
                            .forGetter(GPChemicalReactionRecipe::getEnergyPerTick),
                    Codec.INT.optionalFieldOf("mode", GPChemicalReactionRecipe.ANY_MODE)
                            .forGetter(GPChemicalReactionRecipe::mode)
            ).apply(instance, (inputs, outputs, time, energy, mode) ->
                    new GPChemicalReactionRecipe(inputs, outputs, time, energy, mode, type, this)));

            // The wire carries no type: a recipe only ever travels to a client that already has the
            // same type registered, and the instance that encoded it knows which one that is.
            this.streamCodec = new StreamCodec<>() {
                @Override
                public @NotNull GPChemicalReactionRecipe decode(RegistryFriendlyByteBuf buffer) {
                    List<GPReactionStack> inputs = buffer.readList(GPReactionStack.STREAM_CODEC);
                    List<GPReactionStack> outputs = buffer.readList(GPReactionStack.STREAM_CODEC);
                    return new GPChemicalReactionRecipe(inputs, outputs,
                            buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                            type, Serializer.this);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buffer, GPChemicalReactionRecipe recipe) {
                    buffer.writeCollection(recipe.inputs(), GPReactionStack.STREAM_CODEC);
                    buffer.writeCollection(recipe.outputs(), GPReactionStack.STREAM_CODEC);
                    buffer.writeVarInt(recipe.getProcessingTime());
                    buffer.writeVarInt(recipe.getEnergyPerTick());
                    buffer.writeVarInt(recipe.mode());
                }
            };
        }

        @Override
        public @NotNull MapCodec<GPChemicalReactionRecipe> codec() {
            return this.codec;
        }

        @Override
        public @NotNull StreamCodec<RegistryFriendlyByteBuf, GPChemicalReactionRecipe> streamCodec() {
            return this.streamCodec;
        }
    }
}
