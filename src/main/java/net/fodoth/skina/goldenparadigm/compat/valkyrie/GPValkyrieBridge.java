package net.fodoth.skina.goldenparadigm.compat.valkyrie;

import com.valoryk.vlib.multiblock.obj.tile.IController;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructurePageSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.List;

/**
 * ValkyrieLib 多方块的桥。
 *
 * <p>没有装 ValkyrieLib 时这个类可以被安全加载；真正引用模组类型的部分是嵌套的
 * {@link Holder}，只在 {@link #isLoaded()} 为真时才会被解析。</p>
 */
public final class GPValkyrieBridge {

    public record GPGhostCell(BlockPos pos, BlockState state) {
    }

    private GPValkyrieBridge() {
    }

    public static boolean isLoaded() {
        return ModList.get().isLoaded("valkyrielib");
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

    public static List<GPStructurePageSource> pageSources() {
        return isLoaded() ? Holder.pageSources() : List.of();
    }

    private static final class Holder {

        private Holder() {
        }

        private static boolean isController(Level level, BlockPos pos) {
            return level.getBlockEntity(pos) instanceof IController;
        }

        private static List<GPGhostCell> ghostCells(Level level, BlockPos pos) {
            if (!(level.getBlockEntity(pos) instanceof IController controller)) {
                return List.of();
            }
            List<GPGhostCell> ghosts = new ArrayList<>();
            for (GPValkyrieCompat.Cell cell : GPValkyrieCompat.cells(level, controller)) {
                if (!GPValkyrieCompat.satisfied(level, cell)) {
                    ghosts.add(new GPGhostCell(cell.pos(), cell.state()));
                }
            }
            return ghosts;
        }

        private static boolean build(Level level, Player player, BlockPos pos) {
            return level.getBlockEntity(pos) instanceof IController controller
                    && GPValkyrieCompat.build(level, player, controller);
        }

        private static List<GPStructurePageSource> pageSources() {
            return GPValkyrieCompat.pageSources();
        }
    }
}
