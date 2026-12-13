package net.fodoth.skina.goldenparadigm.compat.mioicif;

import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructurePageSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;

import java.util.List;

/**
 * Singularity Iteration（{@code mio_icif}）多方块的桥。
 *
 * <p>没有装该模组时这个类可以被安全加载；真正引用模组类型的部分是嵌套的
 * {@link Holder}，只在 {@link #isLoaded()} 为真时才会被解析。</p>
 */
public final class GPMioIcifBridge {

    public record GPGhostCell(BlockPos pos, BlockState state) {
    }

    private GPMioIcifBridge() {
    }

    public static boolean isLoaded() {
        return ModList.get().isLoaded("mio_icif");
    }

    public static boolean isController(Level level, BlockPos pos) {
        return isLoaded() && Holder.isController(level, pos);
    }

    public static List<GPGhostCell> ghostCells(Level level, BlockPos pos) {
        return isLoaded() ? Holder.ghostCells(level, pos) : List.of();
    }

    public static boolean build(Level level, Player player, BlockPos pos) {
        return isLoaded() && Holder.build(level, player, pos);
    }

    public static boolean rotate(Level level, BlockPos pos, Direction clickedFace) {
        return isLoaded() && Holder.rotate(level, pos, clickedFace);
    }

    public static List<GPStructurePageSource> pageSources() {
        return isLoaded() ? Holder.pageSources() : List.of();
    }

    private static final class Holder {

        private Holder() {
        }

        private static boolean isController(Level level, BlockPos pos) {
            return GPMioIcifCompat.isController(level, pos);
        }

        private static List<GPGhostCell> ghostCells(Level level, BlockPos pos) {
            return GPMioIcifCompat.ghostCells(level, pos);
        }

        private static boolean build(Level level, Player player, BlockPos pos) {
            return GPMioIcifCompat.build(level, player, pos);
        }

        private static boolean rotate(Level level, BlockPos pos, Direction clickedFace) {
            return GPMioIcifCompat.rotate(level, pos, clickedFace);
        }

        private static List<GPStructurePageSource> pageSources() {
            return GPMioIcifCompat.pageSources();
        }
    }
}
