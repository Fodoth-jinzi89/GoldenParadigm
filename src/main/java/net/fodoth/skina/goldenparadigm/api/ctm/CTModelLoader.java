package net.fodoth.skina.goldenparadigm.api.ctm;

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
 * 模型烘焙完成后，把所有连接方块的模型包进 {@link CTModel}。
 *
 * <p>方块 id 集合来自注册表，所以新机壳只要注册就会被包装——它的 id 不会出现在这里。</p>
 *
 * <p>模型键是「方块 id + 状态」（{@code goldenparadigm:shell_pp#}），判断依据就是那个方块 id。
 * 不能用模型自己的名字：一个 blockstate 可能指向被许多无关方块共用的 {@code cube_all} 模型。</p>
 *
 * <p>也不要靠向模型索取贴图来辨认：此刻贴图集还没拼好，其它模组包装过的模型在被问到粒子贴图时
 * 会直接抛异常。</p>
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
        // 每个模型实例只包一层。同一个方块会按状态出现很多次，一个端口可能有几十个状态却共用同一个
        // 模型；逐条包装等于在同一个模型上叠几十层一模一样的壳，白花力气。
        Map<BakedModel, CTModel> wrappers = new IdentityHashMap<>();
        // 先收集再统一写回：遍历过程中不能修改这张表。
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
