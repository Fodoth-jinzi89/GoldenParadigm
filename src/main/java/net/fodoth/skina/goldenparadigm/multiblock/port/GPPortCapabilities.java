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
 * Exposes this mod's port storage to both 原实现 and the rest of the world.
 *
 * <p>Two registrations per kind are needed, and they are not redundant. 原实现的 multiblock machinery
 * never looks at the standard NeoForge capabilities: {@code MultiblockPortType.capability(level,
 * pos)} resolves through 原实现的 own {@code MultiTypeCapability} keys, so a port that only registered
 * the standard keys would look empty to the machine it belongs to. The standard keys are registered
 * as well so ordinary pipes, hoppers and cables can reach the port like any other inventory.</p>
 *
 * <p>Every port answers on its front face only. A port is embedded in the shell, so the other five
 * sides are inside the wall; offering a capability there would let a pipe plugged into the back of
 * the machine feed it.</p>
 */
public final class GPPortCapabilities {

    private GPPortCapabilities() {
    }

    public static void register(RegisterCapabilitiesEvent event) {
        // A general assembly answers on every kind's capability, since it holds all of them. That
        // is what lets one part stand in for a row of dedicated ports: the machine asks each
        // binding for its own capability, and the assembly replies to each.
        assert GPMultiblockBlocks.PORT_ENTITY != null;

        // Standard keys, so other mods' transport can use the ports too.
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

        // Chemicals and essentia are answered through their own mods' capabilities, and only when
        // those mods are present.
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
     * The chemical capability, resolved in its own class.
     *
     * <p>{@code Capabilities.CHEMICAL} lives in Mekanism, so the reference has to sit behind the
     * mod check above. A nested class is resolved lazily, which is what makes that possible
     * without a reflective lookup.</p>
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

    /** The essentia capability, resolved in its own class for the same reason. */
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
