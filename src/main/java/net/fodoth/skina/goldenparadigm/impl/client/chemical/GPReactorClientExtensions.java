package net.fodoth.skina.goldenparadigm.impl.client.chemical;

import net.fodoth.skina.goldenparadigm.registry.GPReactorFluids;
import net.fodoth.skina.goldenparadigm.registry.GPReactorItems;
import net.fodoth.skina.goldenparadigm.registry.GPReactorMaterial;
import net.fodoth.skina.goldenparadigm.registry.GPReactorSolid;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.model.DynamicFluidContainerModel;

public final class GPReactorClientExtensions {

    private GPReactorClientExtensions() {
    }

    public static void register(RegisterClientExtensionsEvent event) {
        for (GPReactorMaterial material : GPReactorMaterial.values()) {
            if (material.hasFluid()) {
                event.registerFluidType(new TintedFluidExtensions(material.color()), GPReactorFluids.fluidType(material).get());
            }
        }
    }

    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        for (GPReactorMaterial material : GPReactorMaterial.values()) {
            if (material.hasFluid()) {
                event.register(new DynamicFluidContainerModel.Colors(), GPReactorFluids.bucket(material).get());
            }
        }
        for (GPReactorSolid solid : GPReactorSolid.values()) {
            int tint = 0xFF000000 | solid.color();
            event.register((stack, tintIndex) -> tintIndex == 1 ? tint : 0xFFFFFFFF,
                    GPReactorItems.item(solid).get());
        }
    }

    private record TintedFluidExtensions(int color) implements IClientFluidTypeExtensions {

        private static final ResourceLocation STILL_TEXTURE =
                ResourceLocation.fromNamespaceAndPath("mekanism", "liquid/liquid");

        private static final ResourceLocation FLOWING_TEXTURE =
                ResourceLocation.fromNamespaceAndPath("mekanism", "liquid/liquid_flow");

        @Override
        public ResourceLocation getStillTexture() {
            return STILL_TEXTURE;
        }

        @Override
        public ResourceLocation getFlowingTexture() {
            return FLOWING_TEXTURE;
        }

        @Override
        public int getTintColor() {
            return 0xFF000000 | color;
        }
    }
}
