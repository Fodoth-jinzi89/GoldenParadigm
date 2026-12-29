package net.fodoth.skina.goldenparadigm.api.multiblock.host;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/**
 * 结构不完整时向界面提供的具体诊断。
 *
 * <p>同一份结果既用于界面状态行，也保留手动成型失败时给玩家的聊天消息：
 * 预期方块给出坐标与第一个匹配候选；机壳 / 动力仓数量不匹配给出现有值与要求值。</p>
 */
public record GPHostStructureProblem(Kind kind,
                                     @Nullable BlockPos pos,
                                     @Nullable Block block,
                                     int count,
                                     int required,
                                     @Nullable Component message) {

    public enum Kind {
        NONE,
        EXPECTED_BLOCK,
        CASING_COUNT,
        DYNAMO_COUNT
    }

    public static final GPHostStructureProblem NONE =
            new GPHostStructureProblem(Kind.NONE, null, null, 0, 0, null);

    public boolean present() {
        return this.kind != Kind.NONE;
    }

    /** 与主机界面状态行完全一致的结构不完整描述。 */
    public Component describe() {
        return switch (this.kind) {
            case EXPECTED_BLOCK -> this.block == null || this.pos == null
                    ? Component.translatable(
                            "gui.goldenparadigm.chemical_reactor.status.broken_structure")
                    : Component.translatable(
                            "gui.goldenparadigm.chemical_reactor.status.expected_block",
                            this.block.getName(),
                            this.pos.getX(),
                            this.pos.getY(),
                            this.pos.getZ());
            case CASING_COUNT -> this.block == null
                    ? Component.translatable(
                            "gui.goldenparadigm.chemical_reactor.status.broken_structure")
                    : Component.translatable(
                            "gui.goldenparadigm.chemical_reactor.status.casing_count",
                            this.count,
                            this.required,
                            this.block.getName());
            case DYNAMO_COUNT -> Component.translatable(
                    "gui.goldenparadigm.chemical_reactor.status.dynamo_count",
                    this.count,
                    this.required);
            default -> Component.translatable(
                    "gui.goldenparadigm.chemical_reactor.status.broken_structure");
        };
    }

    public static GPHostStructureProblem expectedBlock(@Nullable BlockPos pos,
                                                        @Nullable Block block) {
        return expectedBlock(pos, block, null);
    }

    public static GPHostStructureProblem expectedBlock(@Nullable BlockPos pos,
                                                        @Nullable Block block,
                                                        @Nullable Component message) {
        return new GPHostStructureProblem(Kind.EXPECTED_BLOCK, pos, block, 0, 0, message);
    }

    public static GPHostStructureProblem casingCount(int count, int required,
                                                     @Nullable Block casing,
                                                     @Nullable Component message) {
        return new GPHostStructureProblem(Kind.CASING_COUNT, null, casing,
                count, required, message);
    }

    public static GPHostStructureProblem dynamoCount(int count, int required,
                                                     @Nullable Component message) {
        return new GPHostStructureProblem(Kind.DYNAMO_COUNT, null, null,
                count, required, message);
    }
}
