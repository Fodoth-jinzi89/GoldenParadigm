package net.fodoth.skina.goldenparadigm.api.multiblock.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * 燃料配方的 JSON 与线路格式：{@code inputs}、{@code outputs}、{@code fuel_value}、{@code mode}。
 */
public class GPCoalGeneratorRecipeSerializer implements RecipeSerializer<GPCoalGeneratorRecipe> {

    private final RecipeType<?> type;
    private final MapCodec<GPCoalGeneratorRecipe> codec;
    private final StreamCodec<RegistryFriendlyByteBuf, GPCoalGeneratorRecipe> streamCodec;

    public GPCoalGeneratorRecipeSerializer(RecipeType<?> type) {
        this.type = type;
        this.codec = RecordCodecBuilder.mapCodec(instance -> instance.group(
                GPRecipeStack.CODEC.listOf()
                        .fieldOf("inputs").forGetter(GPCoalGeneratorRecipe::inputs),
                GPRecipeStack.CODEC.listOf()
                        .optionalFieldOf("outputs", List.of())
                        .forGetter(GPCoalGeneratorRecipe::outputs),
                Codec.LONG.fieldOf("fuel_value")
                        .forGetter(GPCoalGeneratorRecipe::fuelValue),
                Codec.INT.optionalFieldOf("mode", GPRecipe.ANY_MODE)
                        .forGetter(GPCoalGeneratorRecipe::mode)
        ).apply(instance, (inputs, outputs, fuelValue, mode) ->
                new GPCoalGeneratorRecipe(inputs, outputs, fuelValue, mode, type, this)));

        this.streamCodec = new StreamCodec<>() {
            @Override
            public @NotNull GPCoalGeneratorRecipe decode(@NotNull RegistryFriendlyByteBuf buffer) {
                List<GPRecipeStack> inputs = buffer.readList(GPRecipeStack.STREAM_CODEC);
                List<GPRecipeStack> outputs = buffer.readList(GPRecipeStack.STREAM_CODEC);
                long fuelValue = buffer.readVarLong();
                int mode = buffer.readVarInt();
                return new GPCoalGeneratorRecipe(inputs, outputs, fuelValue, mode, type,
                        GPCoalGeneratorRecipeSerializer.this);
            }

            @Override
            public void encode(@NotNull RegistryFriendlyByteBuf buffer,
                               @NotNull GPCoalGeneratorRecipe recipe) {
                buffer.writeCollection(recipe.inputs(), GPRecipeStack.STREAM_CODEC);
                buffer.writeCollection(recipe.outputs(), GPRecipeStack.STREAM_CODEC);
                buffer.writeVarLong(recipe.fuelValue());
                buffer.writeVarInt(recipe.mode());
            }
        };
    }

    @Override
    public @NotNull MapCodec<GPCoalGeneratorRecipe> codec() {
        return this.codec;
    }

    @Override
    public @NotNull StreamCodec<RegistryFriendlyByteBuf, GPCoalGeneratorRecipe> streamCodec() {
        return this.streamCodec;
    }

    public RecipeType<?> getType() {
        return this.type;
    }
}
