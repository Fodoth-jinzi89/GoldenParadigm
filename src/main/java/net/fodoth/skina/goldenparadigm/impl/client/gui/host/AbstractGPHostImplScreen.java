package net.fodoth.skina.goldenparadigm.impl.client.gui.host;

import net.fodoth.skina.goldenparadigm.api.multiblock.gui.AbstractGPHostScreen;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostMenu;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.compat.thaumcraft.GPAspectName;
import net.fodoth.skina.goldenparadigm.impl.client.gui.GPEmiStackBinding;
import net.fodoth.skina.goldenparadigm.network.packet.C2SMachineNamePacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SMachineOverclockPacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SMachineParallelPacket;
import net.fodoth.skina.goldenparadigm.registry.GPItems;
import mekanism.api.MekanismAPI;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 主机窗口的实现侧接线：把 API 模板留出的钩子接到本模组自己的数据包、物品与兼容层上。
 *
 * <p>{@link AbstractGPHostScreen} 不点名任何实现包，所以改名、超频、并行这三个数据包以及侧栏
 * 图标都在这里发送与提供。三台机器的窗口共用这一份实现：它们的差别只在面板图、并行图标与
 * 上限文案，那些仍由各自的窗口覆写。</p>
 *
 * <p>构造器收 {@link AbstractGPHostMenu} 而不是具体菜单类：注册处
 * （{@code RegisterMenuScreensEvent.register}）以「菜单基类型 + 窗口类」推断泛型，
 * 而窗口的泛型参数已是 {@link AbstractGPHostMenu}，因此构造器必须收同一类型才匹配得上。
 * 运行时拿到的仍是各机器的具体菜单实例。</p>
 */
public abstract class AbstractGPHostImplScreen extends AbstractGPHostScreen {

    protected AbstractGPHostImplScreen(AbstractGPHostMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        // 主机的产物列表与端口的存储网格共用同一套格子绘制，因此顺便确保 EMI 钩子已注册。
        GPEmiStackBinding.install();
    }

    /** 与菜单同一定义，避免在这里自行写字面量。 */
    @Override
    protected int nameLimit() {
        return C2SMachineNamePacket.NAME_LIMIT;
    }

    @Override
    protected void sendMachineName(@Nullable BlockPos pos, @NotNull String name) {
        if (pos != null) {
            PacketDistributor.sendToServer(new C2SMachineNamePacket(pos, name));
        }
    }

    @Override
    protected void sendMachineOverclock(@Nullable BlockPos pos, int value) {
        if (pos != null) {
            PacketDistributor.sendToServer(new C2SMachineOverclockPacket(pos, value));
        }
    }

    @Override
    protected void sendMachineParallel(@Nullable BlockPos pos, int value) {
        if (pos != null) {
            PacketDistributor.sendToServer(new C2SMachineParallelPacket(pos, value));
        }
    }

    @Override
    protected void highlightStructureBlock(@NotNull BlockPos pos) {
        GPStructureHighlight.highlight(pos);
    }

    /**
     * 超频侧栏的图标：4/2 超频控制电路。
     *
     * <p>三台机器共用同一个部件，因此放在这里而不是各自的窗口里。</p>
     */
    @Override
    protected ItemStack overclockIcon() {
        return new ItemStack(GPItems.CONTROL_CIRCUIT_OVERCLOCK_4_2.get());
    }

    /**
     * 并行侧栏的图标：默认是单个并行电路。
     *
     * <p>授予并行的部件并非每台机器相同——进阶釜配四倍的电路——所以这一点由具体窗口覆写。</p>
     */
    @Override
    protected ItemStack parallelIcon() {
        return new ItemStack(GPItems.CONTROL_CIRCUIT_PARALLEL_1.get());
    }

    /**
     * 要素的显示名，经神秘时代自己的要素表读取。
     *
     * <p>{@code GPAspectName} 已经处理了该模组缺席的情形，返回 {@code null} 时模板会退回原始标签。</p>
     */
    @Override
    @Nullable
    protected Component essentiaDisplayName(@NotNull String tag) {
        return GPAspectName.of(tag);
    }

    /**
     * 化学品的显示名，经通用机械自己的登记表读取。
     *
     * <p>holder 携带翻译键，因此走它能让标签可读，而不是一串原始 id——这与模组其他地方
     * 使用的名字一致。加了保护：只有装了通用机械时 {@code MekanismAPI} 才在类路径上，
     * 没有它、或该 id 指向本整合包未提供的化学品时，退回模板的 id 路径。</p>
     */
    @Override
    protected Component chemicalDisplayName(GPRecipeStack stack) {
        try {
            var holder = MekanismAPI.CHEMICAL_REGISTRY.getHolder(stack.id()).orElse(null);
            if (holder != null) {
                return holder.value().getTextComponent();
            }
        } catch (NoClassDefFoundError | RuntimeException absent) {
            // 通用机械缺席，或该 id 指向本整合包未提供的化学品。
        }
        return super.chemicalDisplayName(stack);
    }
}
