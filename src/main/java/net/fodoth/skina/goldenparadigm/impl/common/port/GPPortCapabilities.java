package net.fodoth.skina.goldenparadigm.impl.common.port;

import com.mojang.logging.LogUtils;
import mekanism.api.chemical.IChemicalHandler;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBE;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import thaumcraft.api.aspects.EssentiaCapabilities;
import thaumcraft.api.aspects.IEssentiaTransport;

import java.util.function.Supplier;

import static mekanism.common.capabilities.Capabilities.CHEMICAL;

/**
 * 把本模组的端口存储同时暴露给标准能力键与可选 mod 的能力键。
 *
 * <p>每种端口需要两套注册，二者并不重复。物品、流体与能量走标准 NeoForge 键，这样普通管道、漏斗
 * 和线缆可以像访问任何容器那样访问端口；化学品与源质则只能经 Mekanism 与 Thaumcraft 各自的能力键
 * 访问，标准键里没有它们的位置。</p>
 *
 * <p>能力注册不按面过滤：六面都允许被动 I/O，管道、漏斗与线缆可以从任一面访问。
 * 端口自己的主动 I/O 只走正面（{@link AbstractGPPortBE#front()}），因为端口通常嵌在机壳里，
 * 朝向那一侧才是它面对的世界。</p>
 *
 * <p>注册要按方块实体类型进行，而类型属于注册表、不在 api 包里：实现方通过
 * {@link #installPortType(Supplier)} 交进来一个来源，这里在注册时才求值。</p>
 *
 * <p>这个类放在实现包（{@code impl/common/port}）里：化学品与源质那两套注册要点名 Mekanism 与
 * Thaumcraft 的能力类，而 api 包必须对可选 mod 一无所知，否则未装这些 mod 的整合包会在链接端口
 * 实体时失败。</p>
 */
public final class GPPortCapabilities {

    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * 端口方块实体类型的来源，由实现方安装。
     *
     * <p>是供给器而不是类型本身：安装发生在方块注册的时候，而那时方块实体类型可能还没绑定，
     * 真正取值要等到注册能力，那时注册表已经填好。</p>
     */
    private static Supplier<BlockEntityType<AbstractGPPortBE>> portType;

    private GPPortCapabilities() {
    }

    /**
     * 安装端口方块实体类型的来源，由实现方在注册端口方块时调用一次。
     *
     * <p>实现方手里是 {@code BlockEntityType<自己的端口实体>}。泛型在运行期被抹除，注册进去的
     * provider 只会收到 {@link AbstractGPPortBE} 的实例，所以这里的收窄是安全的。</p>
     *
     * @param supplier 延迟求值的端口方块实体类型
     */
    @SuppressWarnings("unchecked")
    public static void installPortType(Supplier<BlockEntityType<? extends AbstractGPPortBE>> supplier) {
        portType = () -> (BlockEntityType<AbstractGPPortBE>) supplier.get();
    }

    /** 安装进来的端口方块实体类型；还没安装时为 {@code null}。 */
    @Nullable
    private static BlockEntityType<AbstractGPPortBE> portType() {
        return portType == null ? null : portType.get();
    }

    public static void register(RegisterCapabilitiesEvent event) {
        BlockEntityType<AbstractGPPortBE> type = portType();
        if (type == null) {
            // 没有类型就注册不了：交出空 provider 比什么都不注册更糟，那会让能力看起来存在而永远为空。
            LOGGER.warn("[GT] port block entity type is not installed; port capabilities are not registered");
            return;
        }

        // 总成端口对每种能力都应答，因为它持有全部内容。这正是让一个部件顶替一排专用端口的原因：
        // 机器向每个绑定索取各自的能力，总成逐一回应。

        // 标准键，让其他模组的物流也能使用这些端口。
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, (port, side) ->
                port.kind() == GPPortKind.ITEM || port.kind() == GPPortKind.GENERAL
                        ? port.itemHandler() : null);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, type, (port, side) ->
                port.kind() == GPPortKind.FLUID || port.kind() == GPPortKind.GENERAL
                        ? port.fluidHandler() : null);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type, (port, side) -> {
            if (port.kind() != GPPortKind.ENERGY && port.kind() != GPPortKind.GENERAL) {
                return null;
            }
            IEnergyStorage storage = port.energyStorage();
            if (storage == null) {
                return null;
            }
            // 只约束正面：输入仓正面不接受外部抽取，输出仓正面不接受外部送入。
            // 其余面仍保持双向被动 I/O，不改变既有的多面接线习惯。
            return side != null && side == port.front() ? port.energyAccess() : storage;
        });

        // 化学品与源质通过各自 mod 的能力应答，并且只在那些 mod 存在时才应答。
        if (ModList.get().isLoaded("mekanism")) {
            MekanismChemicals.register(event, type);
        }
        if (ModList.get().isLoaded("thaumcraft")) {
            ThaumcraftEssentia.register(event, type);
        }

        LOGGER.debug("[GT] registered port capabilities for {} kinds", GPPortKind.values().length);
    }

    /**
     * 化学品能力，在独立的类里解析。
     *
     * <p>{@code Capabilities.CHEMICAL} 位于 Mekanism，所以该引用必须落在上面的 mod 检查之后。
     * 嵌套类是延迟解析的，这正是无需反射查找也能做到这一点的原因。</p>
     */
    private static final class MekanismChemicals {
        private static void register(RegisterCapabilitiesEvent event, BlockEntityType<AbstractGPPortBE> type) {
            event.registerBlockEntity(
                    CHEMICAL.block(),
                    type,
                    (port, side) -> port.kind() == GPPortKind.CHEMICAL
                            || port.kind() == GPPortKind.GENERAL
                            ? (IChemicalHandler) port.chemicalStorage() : null);
        }
    }

    /** 源质能力，出于同样的原因也放在独立的类里。 */
    private static final class ThaumcraftEssentia {
        private static void register(RegisterCapabilitiesEvent event, BlockEntityType<AbstractGPPortBE> type) {
            event.registerBlockEntity(
                    EssentiaCapabilities.TRANSPORT,
                    type,
                    (port, side) -> port.kind() == GPPortKind.ESSENTIA
                            || port.kind() == GPPortKind.GENERAL
                            ? (IEssentiaTransport) port.essentiaTransportObject()
                            : null);
        }
    }
}
