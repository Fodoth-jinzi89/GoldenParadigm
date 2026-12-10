package net.fodoth.skina.goldenparadigm.api.multiblock.structure;

import net.fodoth.skina.goldenparadigm.api.multiblock.port.IGPPort;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortBinding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 一次成功匹配出来的结构实例。
 *
 * <p>它只记录本次成型使用的朝向、锚点、格子与端口绑定。重载时用同一组参数逐格复查，
 * 不再做 24 朝向搜索：主机摆在哪个朝向，就只能形成那个朝向的形状。</p>
 *
 * <p>类本身不再标 {@code final}：这是一个有实例状态、向下游交出去的结果对象，机器若想要
 * “缓存过的结构”或“带额外端口规则的结构”，继承比复制一份字段更省事。构造函数仍是 {@code private}，
 * 因此现阶段唯一的构造路径还是 {@link #match}；要真正允许子类，只需把构造函数放宽为
 * {@code protected}，不影响任何现有调用点。</p>
 */
public class GPStructure {

    private final GPStructurePattern pattern;
    private final BlockPos masterPos;
    private final BlockPos anchor;
    private final Direction forwards;
    private final Direction up;
    private final boolean mirrored;
    private final List<BlockPos> cells;
    private final List<BlockPos> allCells;
    private List<GPPortBinding> ports;

    private GPStructure(GPStructurePattern pattern, BlockPos masterPos, BlockPos anchor,
                      Direction forwards, Direction up, boolean mirrored,
                      List<BlockPos> cells, List<BlockPos> allCells,
                      List<GPPortBinding> ports) {
        this.pattern = pattern;
        this.masterPos = masterPos;
        this.anchor = anchor;
        this.forwards = forwards;
        this.up = up;
        this.mirrored = mirrored;
        this.cells = cells;
        this.allCells = allCells;
        this.ports = ports;
    }

    /**
     * 按给定朝向匹配一次。
     *
     * @return 匹配成功时的结构实例，否则 {@code null}
     */
    @Nullable
    public static GPStructure match(Level level, BlockPos masterPos, GPStructurePattern pattern,
                                  Direction forwards, Direction up, boolean mirrored) {
        GPStructureMaster master = pattern.master();
        BlockPos anchor = GPStructureOrientation.frontTopLeft(
                masterPos, forwards, up, mirrored,
                master.column(), pattern.height() - 1 - master.layer(), pattern.depth() - 1 - master.row());

        List<BlockPos> cells = new ArrayList<>();
        List<BlockPos> allCells = new ArrayList<>();
        for (int layer = 0; layer < pattern.height(); layer++) {
            for (int row = 0; row < pattern.depth(); row++) {
                for (int column = 0; column < pattern.width(); column++) {
                    BlockPos pos = GPStructureOrientation.cell(anchor, forwards, up, mirrored,
                            pattern.height(), pattern.depth(), column, layer, row);
                    allCells.add(pos.immutable());
                    char symbol = pattern.symbolAt(column, layer, row);
                    BlockState state = level.getBlockState(pos);
                    if (!pattern.matches(symbol, state)) {
                        return null;
                    }
                    if (!pattern.isWildcard(symbol)) {
                        cells.add(pos.immutable());
                    }
                }
            }
        }

        return new GPStructure(pattern, masterPos, anchor, forwards, up, mirrored,
                List.copyOf(cells), List.copyOf(allCells), collectPorts(level, allCells));
    }

    private static List<GPPortBinding> collectPorts(Level level, List<BlockPos> positions) {
        List<GPPortBinding> found = new ArrayList<>();
        for (BlockPos pos : positions) {
            if (level.getBlockEntity(pos) instanceof IGPPort iPort) {
                found.add(new GPPortBinding(pos, iPort.portKind(), iPort.portMode(), iPort.portTier()));
            }
        }
        return found;
    }

    public boolean isFullyLoaded(Level level) {
        for (BlockPos pos : this.allCells) {
            if (!level.isLoaded(pos)) {
                return false;
            }
        }
        return true;
    }

    /** 逐格复查当前世界里的方块是否仍然满足结构。 */
    public boolean stillValid(Level level) {
        for (int layer = 0; layer < this.pattern.height(); layer++) {
            for (int row = 0; row < this.pattern.depth(); row++) {
                for (int column = 0; column < this.pattern.width(); column++) {
                    char symbol = this.pattern.symbolAt(column, layer, row);
                    BlockPos pos = GPStructureOrientation.cell(this.anchor, this.forwards, this.up, this.mirrored,
                            this.pattern.height(), this.pattern.depth(), column, layer, row);
                    BlockState state = level.getBlockState(pos);
                    if (!this.pattern.matches(symbol, state)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /** 重建端口绑定；形状已失效时返回 {@code null}。 */
    @Nullable
    public GPStructure refreshPorts(Level level) {
        if (!stillValid(level)) {
            return null;
        }
        this.ports = collectPorts(level, this.allCells);
        return this;
    }

    public List<GPPortBinding> getPorts() {
        return this.ports;
    }

    public List<BlockPos> getBlocksExcludingMaster() {
        List<BlockPos> blocks = new ArrayList<>(this.cells.size());
        for (BlockPos pos : this.cells) {
            if (!pos.equals(this.masterPos)) {
                blocks.add(pos);
            }
        }
        return blocks;
    }

    public List<BlockPos> allCells() {
        return this.allCells;
    }

    public List<BlockPos> structureCells() {
        return this.cells;
    }

    public GPStructurePattern pattern() {
        return this.pattern;
    }

    public BlockPos masterPos() {
        return this.masterPos;
    }

    public BlockPos anchor() {
        return this.anchor;
    }

    public Direction forwards() {
        return this.forwards;
    }

    public Direction up() {
        return this.up;
    }

    public boolean mirrored() {
        return this.mirrored;
    }
}
