package net.fodoth.skina.goldenparadigm.impl.common.host.inventory;

import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostMenu;
import net.fodoth.skina.goldenparadigm.registry.GPMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import org.jetbrains.annotations.Nullable;

/**
 * 三台主机共用的窗口：{@code GPMenus} 把基础釜、进阶釜与真空冷冻机的菜单类型都指向这里。
 *
 * <p>布局、按钮与同步全部在 {@link AbstractGPHostMenu}；这里只提供菜单类型与名称回退，
 * 单参数构造器给出的默认值是基础釜的那一套。</p>
 */
public class GPMultiblockMenu extends AbstractGPHostMenu {

    /** 客户端构造器：方块实体由服务器发来的位置解析。 */
    public GPMultiblockMenu(int containerId, Inventory inventory, BlockPos pos) {
        this(GPMenus.BASIC_REACTOR.get(), containerId, inventory,
                resolveContainer(inventory, pos), resolveTile(inventory, pos));
    }

    /** 服务器端构造器：已经持有方块实体时直接用它，省掉按位置再查一次。 */
    public GPMultiblockMenu(int containerId, Inventory inventory, AbstractGPHostBE tile) {
        this(GPMenus.BASIC_REACTOR.get(), containerId, inventory, tile, tile);
    }

    private GPMultiblockMenu(MenuType<?> type, int containerId, Inventory inventory,
                             Container container, @Nullable AbstractGPHostBE tile) {
        super(type, containerId, inventory, container, tile);
    }

    /** 按位置解析客户端/服务端实体，供其他机器复用。 */
    public static GPMultiblockMenu create(MenuType<?> type, int containerId,
                                          Inventory inventory, BlockPos pos) {
        return new GPMultiblockMenu(type, containerId, inventory,
                resolveContainer(inventory, pos), resolveTile(inventory, pos));
    }

    /** 已经持有方块实体时使用，避免再次按位置查区块。 */
    public static GPMultiblockMenu create(MenuType<?> type, int containerId,
                                          Inventory inventory, AbstractGPHostBE tile) {
        return new GPMultiblockMenu(type, containerId, inventory, tile, tile);
    }

    @Override
    protected String nameKey() {
        return "block.goldenparadigm.chemical_plant_controller";
    }
}
