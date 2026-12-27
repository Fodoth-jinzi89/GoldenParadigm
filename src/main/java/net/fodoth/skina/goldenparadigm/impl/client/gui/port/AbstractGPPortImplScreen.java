package net.fodoth.skina.goldenparadigm.impl.client.gui.port;

import net.fodoth.skina.goldenparadigm.api.multiblock.gui.AbstractGPPortScreen;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.IGPPortScreenBridge;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPPortToggleTarget;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortMenu;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortField;
import net.fodoth.skina.goldenparadigm.compat.emi.GPEmiPortBridge;
import net.fodoth.skina.goldenparadigm.impl.client.gui.GPEmiStackBinding;
import net.fodoth.skina.goldenparadigm.network.packet.C2SPortItemPacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SPortTextPacket;
import net.fodoth.skina.goldenparadigm.network.packet.C2SPortTogglePacket;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 端口窗口的实现侧接线：把 API 模板留出的两个发送钩子接到本模组自己的数据包上。
 *
 * <p>{@link AbstractGPPortScreen} 不点名网络包，只描述「发哪个字段」与「翻哪个开关」；
 * 这里把 {@link GPPortToggleTarget} 对应到 {@link C2SPortTogglePacket.Target}，两者的取值与顺序
 * 一一对应。</p>
 */
public abstract class AbstractGPPortImplScreen extends AbstractGPPortScreen {

    protected AbstractGPPortImplScreen(AbstractGPPortMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        // 端口的存储网格走 GPStackCell，因此同样确保 EMI 钩子已注册。
        GPEmiStackBinding.install();
    }

    @Override
    protected void sendPortText(@NotNull BlockPos pos, @NotNull GPPortField field,
                                @NotNull String value) {
        PacketDistributor.sendToServer(new C2SPortTextPacket(pos, field, value));
    }

    @Override
    protected void sendPortToggle(@NotNull BlockPos pos, @NotNull GPPortToggleTarget target) {
        PacketDistributor.sendToServer(new C2SPortTogglePacket(pos, switch (target) {
            case ENABLED -> C2SPortTogglePacket.Target.ENABLED;
            case STACK_MODE -> C2SPortTogglePacket.Target.STACK_MODE;
            case ACTIVE -> C2SPortTogglePacket.Target.ACTIVE;
            case ENERGY_CHANNEL -> C2SPortTogglePacket.Target.ENERGY_CHANNEL;
        }));
    }

    @Override
    protected void sendPortItemClick(@NotNull BlockPos pos, int slot,
                                     int button, boolean quick) {
        PacketDistributor.sendToServer(new C2SPortItemPacket(pos, slot, button, quick));
    }

    /**
     * 查看器接缝：EMI 在场时返回它的适配器，否则返回 {@code null}。
     *
     * <p>本类只在这里点名兼容层。EMI 缺席——或兼容层自身因依赖缺席而无法加载——都按
     * 「查看器缺席」处理，与 API 模板的默认实现完全一致。</p>
     */
    @Override
    @Nullable
    protected IGPPortScreenBridge emiBridge() {
        try {
            return GPEmiPortBridge.instance();
        } catch (LinkageError | RuntimeException unavailable) {
            return null;
        }
    }
}
