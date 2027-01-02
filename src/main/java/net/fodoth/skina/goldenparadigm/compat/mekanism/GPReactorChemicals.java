package net.fodoth.skina.goldenparadigm.compat.mekanism;

import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalBuilder;
import mekanism.common.registration.impl.ChemicalDeferredRegister;
import mekanism.common.registration.impl.DeferredChemical;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.registry.GPReactorMaterial;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;

import java.util.EnumMap;
import java.util.Map;

/** 化学反应釜材料的 Mekanism 化学品注册；只在装了 Mekanism 时调用。 */
public final class GPReactorChemicals {

    private static final ResourceLocation OXYGEN_TEXTURE =
            ResourceLocation.fromNamespaceAndPath("mekanism", "liquid/liquid");

    public static final ChemicalDeferredRegister CHEMICALS =
            new ChemicalDeferredRegister(GoldenParadigm.MODID);

    private static final Map<GPReactorMaterial, DeferredChemical<Chemical>> CHEMICAL_BY_MATERIAL =
            new EnumMap<>(GPReactorMaterial.class);

    static {
        for (GPReactorMaterial material : GPReactorMaterial.values()) {
            if (!material.hasChemical()) {
                continue;
            }
            ResourceLocation texture = material.chemicalTexture() == null
                    ? OXYGEN_TEXTURE
                    : ResourceLocation.parse(material.chemicalTexture());
            CHEMICAL_BY_MATERIAL.put(material, CHEMICALS.register(material.id(),
                    () -> new Chemical(ChemicalBuilder.builder(texture).tint(material.color()))));
        }
    }

    private GPReactorChemicals() {
    }

    public static void register(IEventBus eventBus) {
        CHEMICALS.register(eventBus);
    }
}
