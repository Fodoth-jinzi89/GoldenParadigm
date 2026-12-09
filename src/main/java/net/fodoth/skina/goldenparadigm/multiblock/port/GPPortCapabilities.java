package net.fodoth.skina.goldenparadigm.multiblock.port;

import net.fodoth.skina.goldenparadigm.multiblock.GPMultiblockBlocks;

import net.fodoth.skina.goldenparadigm.multiblock.api.PortKind;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import mekanism.api.chemical.IChemicalHandler;
import thaumcraft.api.aspects.EssentiaCapabilities;
import thaumcraft.api.aspects.IEssentiaTransport;
import static mekanism.common.capabilities.Capabilities.CHEMICAL;

/**
 * 把本模组的端口存储同时暴露给 GT 原实现和外界。
 *
 * <p>每种端口需要两套注册，二者并不重复。GT 原实现的多方块机制从不看标准 NeoForge 能力：
 * {@code MultiblockPortType.capability(level, pos)} 走的是 GT 自己的 {@code MultiTypeCapability}
 * 键，因此只注册了标准键的端口，在它所属的机器看来就是空的。标准键也一并注册，这样普通管道、漏斗
 * 和线缆可以像访问任何容器那样访问端口。</p>
 *
 * <p>所有端口都只在正面应答。端口嵌在机壳中，其余五面位于墙体内部；在那里提供能力，等于允许插在
 * 机器背面的管道向机器供料。</p>
 */
public final class GPPortCapabilities {

    private GPPortCapabilities() {
    }

    public static void register(RegisterCapabilitiesEvent event) {
        // 总成端口对每种能力都应答，因为它持有全部内容。这正是让一个部件顶替一排专用端口的原因：
        // 机器向每个绑定索取各自的能力，总成逐一回应。
        assert GPMultiblockBlocks.PORT_ENTITY != null;

        // 标准键，让其他模组的物流也能使用这些端口。
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,
                GPMultiblockBlocks.PORT_ENTITY.get(), (port, side) ->
                        port.kind() == PortKind.ITEM || port.kind() == PortKind.GENERAL
                                ? port.itemHandler() : null);
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK,
                GPMultiblockBlocks.PORT_ENTITY.get(), (port, side) ->
                        port.kind() == PortKind.FLUID || port.kind() == PortKind.GENERAL
                                ? port.fluidHandler() : null);
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK,
                GPMultiblockBlocks.PORT_ENTITY.get(), (port, side) ->
                        port.kind() == PortKind.ENERGY || port.kind() == PortKind.GENERAL
                                ? port.energyStorage() : null);

        // 化学品与源质通过各自 mod 的能力应答，并且只在那些 mod 存在时才应答。
        if (ModList.get().isLoaded("mekanism")) {
            MekanismChemicals.register(event);
        }
        if (ModList.get().isLoaded("thaumcraft")) {
            ThaumcraftEssentia.register(event);
        }

        GoldenParadigm.LOGGER.debug("[GT] registered port capabilities for {} kinds",
                PortKind.values().length);
    }

    /**
     * 化学品能力，在独立的类里解析。
     *
     * <p>{@code Capabilities.CHEMICAL} 位于 Mekanism，所以该引用必须落在上面的 mod 检查之后。
     * 嵌套类是延迟解析的，这正是无需反射查找也能做到这一点的原因。</p>
     */
    private static final class MekanismChemicals {
        private static void register(RegisterCapabilitiesEvent event) {
            if (GPMultiblockBlocks.PORT_ENTITY != null) {
                event.registerBlockEntity(
                        CHEMICAL.block(),
                        GPMultiblockBlocks.PORT_ENTITY.get(),
                        (port, side) -> port.kind() == PortKind.CHEMICAL
                                || port.kind() == PortKind.GENERAL
                                ? (IChemicalHandler) port.chemicalStorage() : null);
            }
        }
    }

    /** 源质能力，出于同样的原因也放在独立的类里。 */
    private static final class ThaumcraftEssentia {
        private static void register(RegisterCapabilitiesEvent event) {
            if (GPMultiblockBlocks.PORT_ENTITY != null) {
                event.registerBlockEntity(
                        EssentiaCapabilities.TRANSPORT,
                        GPMultiblockBlocks.PORT_ENTITY.get(),
                        (port, side) -> port.kind() == PortKind.ESSENTIA
                                || port.kind() == PortKind.GENERAL
                                ? (IEssentiaTransport) port.essentiaTransportObject()
                                : null);
            }
        }
    }
}
