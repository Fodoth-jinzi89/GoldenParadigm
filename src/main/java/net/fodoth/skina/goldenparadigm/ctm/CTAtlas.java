package net.fodoth.skina.goldenparadigm.ctm;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;

/**
 * Resolves the connected sheets once the block atlas is complete.
 *
 * <p>Doing it here rather than on first use is what keeps a resource reload honest: the atlas is the
 * only thing that can turn a texture id into a sprite, and an entry built against the previous pack
 * would keep that pack's sprites for the rest of the session.</p>
 */
@EventBusSubscriber(modid = GoldenParadigm.MODID, value = Dist.CLIENT)
public final class CTAtlas {

    private CTAtlas() {
    }

    @SubscribeEvent
    public static void onStitched(TextureAtlasStitchedEvent event) {
        if (event.getAtlas().location() != InventoryMenu.BLOCK_ATLAS) {
            return;
        }
        CTCasingRegistry.rebuild(event.getAtlas());
    }
}
