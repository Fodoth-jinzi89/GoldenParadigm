package net.fodoth.skina.goldenparadigm.api.ctm;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.TextureAtlasStitchedEvent;

/**
 * 方块贴图集拼合完成后，解析所有连接图纸。
 *
 * <p>选在这里而不是「第一次用到时」解析，是为了让资源重载如实生效：只有贴图集能把一个贴图 id 变成
 * 精灵，而按上一套材质包建好的条目会把那套精灵一直留到本次会话结束。</p>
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
