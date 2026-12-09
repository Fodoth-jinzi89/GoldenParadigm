package net.fodoth.skina.goldenparadigm.impl.common.port;

import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortMenu;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.minecraft.world.entity.player.Inventory;
import net.fodoth.skina.goldenparadigm.registry.GPBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Objects;

/** 端口的方块实体：只负责绑定注册类型，其余逻辑在 {@link AbstractGPPortBE}。 */
public class GPPortBlockEntity extends AbstractGPPortBE {

    public GPPortBlockEntity(BlockPos pos, BlockState state) {
        this(Objects.requireNonNull(GPBlockEntities.PORT).get(), pos, state);
    }

    public GPPortBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    protected AbstractGPPortMenu createPortMenu(int id, Inventory inventory, GPPortKind kind, int slots) {
        return new GPPortMenu(id, inventory, this.worldPosition, kind, slots);
    }
}
