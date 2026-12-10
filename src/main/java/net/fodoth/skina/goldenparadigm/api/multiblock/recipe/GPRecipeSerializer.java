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
 * 数据包结构：{@code inputs}、{@code outputs}、{@code processing_time}、{@code energy_per_tick}、{@code mode}。
 *
 * <p>每个配方类型一个实例：解析时拿不到上下文，类型只能来自实例。两个注册表各用自己的类型构造。</p>
 *
 * <p>不再标 {@code final}：序列化器是下游最自然的扩展点（比如给某一类反应额外认一个字段），
 * 子类只要带上自己的 {@link RecipeType} 就能复用这里的编解码器。</p>
 */
public class GPRecipeSerializer implements RecipeSerializer<GPRecipe> {

    private final RecipeType<?> type;

    private final MapCodec<GPRecipe> codec;

    private final StreamCodec<RegistryFriendlyByteBuf, GPRecipe> streamCodec;

    public GPRecipeSerializer(RecipeType<?> type) {
        this.type = type;

        this.codec = RecordCodecBuilder.mapCodec(instance -> instance.group(
                GPRecipeStack.CODEC.listOf()
                        .fieldOf("inputs").forGetter(GPRecipe::inputs),
                GPRecipeStack.CODEC.listOf()
                        .optionalFieldOf("outputs", List.of())
                        .forGetter(GPRecipe::outputs),
                Codec.INT.optionalFieldOf("processing_time", 40)
                        .forGetter(GPRecipe::getProcessingTime),
                Codec.INT.optionalFieldOf("energy_per_tick", 0)
                        .forGetter(GPRecipe::getEnergyPerTick),
                Codec.INT.optionalFieldOf("mode", GPRecipe.ANY_MODE)
                        .forGetter(GPRecipe::mode)
        ).apply(instance, (inputs, outputs, time, energy, mode) ->
                new GPRecipe(inputs, outputs, time, energy, mode, type, this)));

        // 线路上不携带类型：配方只会发往已经注册了同一类型的客户端，编码它的实例知道是哪个。
        this.streamCodec = new StreamCodec<>() {
            @Override
            public @NotNull GPRecipe decode(@NotNull RegistryFriendlyByteBuf buffer) {
                List<GPRecipeStack> inputs = buffer.readList(GPRecipeStack.STREAM_CODEC);
                List<GPRecipeStack> outputs = buffer.readList(GPRecipeStack.STREAM_CODEC);
                return new GPRecipe(inputs, outputs,
                        buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt(),
                        type, GPRecipeSerializer.this);
            }

            @Override
            public void encode(@NotNull RegistryFriendlyByteBuf buffer, @NotNull GPRecipe recipe) {
                buffer.writeCollection(recipe.inputs(), GPRecipeStack.STREAM_CODEC);
                buffer.writeCollection(recipe.outputs(), GPRecipeStack.STREAM_CODEC);
                buffer.writeVarInt(recipe.getProcessingTime());
                buffer.writeVarInt(recipe.getEnergyPerTick());
                buffer.writeVarInt(recipe.mode());
            }
        };
    }

    @Override
    public @NotNull MapCodec<GPRecipe> codec() {
        return this.codec;
    }

    @Override
    public @NotNull StreamCodec<RegistryFriendlyByteBuf, GPRecipe> streamCodec() {
        return this.streamCodec;
    }

    public RecipeType<?> getType() {
        return type;
    }
}
