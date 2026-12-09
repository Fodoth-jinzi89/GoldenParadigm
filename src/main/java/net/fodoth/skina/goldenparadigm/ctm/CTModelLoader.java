package net.fodoth.skina.goldenparadigm.ctm;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Wraps the models of every connected block in {@link CTModel} once the models are baked.
 *
 * <p>The set of block ids comes from the registry, so a new casing is wrapped by being registered —
 * its id never appears here.</p>
 *
 * <p>A model key is a block id with its state appended ({@code goldenparadigm:polypropylene_casing#}),
 * and that block id is the whole test. The model's own name cannot be used: a blockstate may point at
 * a shared {@code cube_all} model that many unrelated blocks use.</p>
 *
 * <p>Models are not identified by asking them for a sprite: the atlas is not built yet at this point,
 * and a wrapped model from another mod throws when asked for its particle.</p>
 */
@EventBusSubscriber(modid = GoldenParadigm.MODID, value = Dist.CLIENT)
public final class CTModelLoader {

    private CTModelLoader() {
    }

    @SubscribeEvent
    public static void onModifyBakingResult(ModelEvent.ModifyBakingResult event) {
        Set<ResourceLocation> blocks = CTCasingRegistry.casingBlockIds();
        if (blocks.isEmpty()) {
            return;
        }

        Map<ModelResourceLocation, BakedModel> models = event.getModels();
        // One wrapper per distinct model instance. A block arrives once per state, and a port may have
        // dozens of states drawn by a single model; wrapping each entry would stack many identical
        // layers over one model for no benefit.
        Map<BakedModel, CTModel> wrappers = new IdentityHashMap<>();
        // Collected first: the map must not be modified while it is being iterated.
        Map<ModelResourceLocation, BakedModel> replacements = new HashMap<>();
        int wrapped = 0;
        int created = 0;
        for (Map.Entry<ModelResourceLocation, BakedModel> entry : models.entrySet()) {
            if (!blocks.contains(entry.getKey().id())) {
                continue;
            }
            if (entry.getValue() instanceof CTModel) {
                continue;
            }
            CTModel wrapper = wrappers.get(entry.getValue());
            if (wrapper == null) {
                wrapper = new CTModel(entry.getValue(), CTCasingBehaviour.INSTANCE);
                wrappers.put(entry.getValue(), wrapper);
                created++;
            }
            replacements.put(entry.getKey(), wrapper);
            wrapped++;
        }
        models.putAll(replacements);

        if (wrapped > 0) {
            GoldenParadigm.LOGGER.info("[GP-CTM] wrapped {} model entry/entries in {} wrapper(s)", wrapped, created);
        }
    }
}
