package net.fodoth.skina.goldenparadigm.gametest;

import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePattern;
import net.fodoth.skina.goldenparadigm.api.multiblock.structure.GPStructurePatterns;
import net.fodoth.skina.goldenparadigm.compat.emi.structure.GPStructureModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** NBT 直出结构测试的共用读取与方向换算。 */
final class GPStructureTestSupport {

    record Source(int width, int height, int depth, Map<BlockPos, BlockState> blocks) {
    }

    private GPStructureTestSupport() {
    }

    static GPStructurePattern pattern(ResourceLocation id) {
        GPStructurePattern layout = GPStructurePatterns.layout(id);
        if (layout == null) {
            throw new GameTestAssertException("structure " + id + " is not loaded");
        }
        return layout;
    }

    static GPStructureModel model(ResourceLocation id) {
        GPStructureModel model = GPStructureModel.of(id);
        if (model == null) {
            throw new GameTestAssertException("structure " + id + " could not be modelled");
        }
        return model;
    }

    static Source source(GameTestHelper helper, ResourceLocation id,
                         Map<String, String> legacyBlocks) {
        Resource resource = helper.getLevel().getServer().getResourceManager()
                .getResource(id)
                .orElseThrow(() -> new GameTestAssertException("missing resource " + id));
        CompoundTag root;
        try (InputStream stream = resource.open()) {
            root = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
        } catch (IOException error) {
            throw new GameTestAssertException("cannot read " + id + ": " + error);
        }

        ListTag size = root.getList("size", Tag.TAG_INT);
        HolderGetter<Block> registry = helper.getLevel().holderLookup(Registries.BLOCK);
        ListTag paletteTag = root.getList("palette", Tag.TAG_COMPOUND);
        List<BlockState> palette = new ArrayList<>(paletteTag.size());
        for (int index = 0; index < paletteTag.size(); index++) {
            CompoundTag entry = paletteTag.getCompound(index).copy();
            String name = entry.getString("Name");
            String mapped = legacyBlocks.getOrDefault(name, name);
            if (!mapped.equals(name)) {
                entry.putString("Name", mapped);
            }
            palette.add(NbtUtils.readBlockState(registry, entry));
        }

        Map<BlockPos, BlockState> blocks = new HashMap<>();
        ListTag blocksTag = root.getList("blocks", Tag.TAG_COMPOUND);
        for (int index = 0; index < blocksTag.size(); index++) {
            CompoundTag entry = blocksTag.getCompound(index);
            ListTag pos = entry.getList("pos", Tag.TAG_INT);
            blocks.put(new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2)),
                    palette.get(entry.getInt("state")));
        }
        return new Source(size.getInt(0), size.getInt(1), size.getInt(2), blocks);
    }

    static BlockPos controller(Map<BlockPos, BlockState> blocks) {
        BlockPos found = null;
        for (Map.Entry<BlockPos, BlockState> entry : blocks.entrySet()) {
            if (!entry.getValue().getBlock().getDescriptionId().contains("controller")) {
                continue;
            }
            if (found != null) {
                throw new GameTestAssertException("source NBT has more than one controller");
            }
            found = entry.getKey();
        }
        if (found == null) {
            throw new GameTestAssertException("source NBT has no controller");
        }
        return found;
    }

    static Direction authoredFacing(Source source) {
        BlockState controller = source.blocks().get(controller(source.blocks()));
        DirectionProperty facing = facing(controller);
        if (facing == null) {
            throw new GameTestAssertException("source controller has no facing");
        }
        Direction direction = controller.getValue(facing);
        if (!direction.getAxis().isHorizontal()) {
            throw new GameTestAssertException("source controller faces " + direction);
        }
        return direction;
    }

    static DirectionProperty facing(BlockState state) {
        return state.getBlock().getStateDefinition().getProperty("facing")
                instanceof DirectionProperty direction ? direction : null;
    }

    static int steps(Direction from, Direction to) {
        Direction current = from;
        for (int step = 0; step < 4; step++) {
            if (current == to) {
                return step;
            }
            current = current.getClockWise();
        }
        throw new GameTestAssertException("cannot rotate " + from + " to " + to);
    }

    static Rotation rotationFor(int steps) {
        return switch (steps % 4) {
            case 0 -> Rotation.NONE;
            case 1 -> Rotation.CLOCKWISE_90;
            case 2 -> Rotation.CLOCKWISE_180;
            case 3 -> Rotation.COUNTERCLOCKWISE_90;
            default -> throw new IllegalStateException("steps=" + steps);
        };
    }

    static BlockPos rotateHorizontal(BlockPos pos, int steps, int centerX, int centerZ) {
        int x = pos.getX() - centerX;
        int z = pos.getZ() - centerZ;
        for (int step = 0; step < steps % 4; step++) {
            int previousX = x;
            x = -z;
            z = previousX;
        }
        return new BlockPos(centerX + x, pos.getY(), centerZ + z);
    }

    static BlockPos sourcePosition(Source source, Direction authored,
                                   int column, int layer, int row) {
        BlockPos north = new BlockPos(source.width() - 1 - column, layer,
                source.depth() - 1 - row);
        return rotateHorizontal(north, steps(Direction.NORTH, authored),
                (source.width() - 1) / 2, (source.depth() - 1) / 2);
    }
}
