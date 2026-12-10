package net.fodoth.skina.goldenparadigm.impl.client.ctm;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.ctm.ICTConnectedBlock;
import net.fodoth.skina.goldenparadigm.api.ctm.ICTType;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 唯一知道「哪些方块带连接美术、该怎么解析」的地方。
 *
 * <p><b>没有任何东西是手工登记的。</b> 每个实现了 {@link ICTConnectedBlock} 的方块都是靠扫描方块
 * 注册表找到的，包装模型时如此，解析精灵时也如此。以前的系统维护着一份手写清单，正是它让一种机壳
 * 明明带着正确的 {@code _ctm} 图纸却永远不连接、而且哪儿都不报错——图纸在、名字也对，只是清单没
 * 提到它。把集合改成从方块本身推导，这类失败就不可能再发生。</p>
 *
 * <p>解析只发生在 {@code TextureAtlasStitchedEvent}，别处一律不做：贴图 id 只有在贴图集拼合完成
 * 之后才能变成精灵，提前建条目会把「缺失贴图」缓存整个会话。</p>
 */
public final class CTCasingRegistry {

    private record SheetPair(ResourceLocation original, ResourceLocation target) {
    }

    private static volatile Map<ResourceLocation, Block> sheets = Map.of();
    private static volatile Map<Block, ICTType> types = Map.of();
    private static volatile Map<SheetPair, CTSpriteShift> shifts = Map.of();

    private CTCasingRegistry() {
    }

    /** 所有绘制连接美术的方块，按注册顺序。 */
    public static List<Block> casings() {
        List<Block> found = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof ICTConnectedBlock) {
                found.add(block);
            }
        }
        return found;
    }

    /** 这些方块的 id，供模型包装使用。 */
    public static Set<ResourceLocation> casingBlockIds() {
        Set<ResourceLocation> ids = new HashSet<>();
        for (Block block : casings()) {
            ids.add(BuiltInRegistries.BLOCK.getKey(block));
        }
        return ids;
    }

    /** 真正以自己的贴图作为底板的方块；端口/主机只是借用某个机壳的底板。 */
    private static List<Block> ownSheetCasings() {
        List<Block> found = new ArrayList<>();
        for (Block block : casings()) {
            if (block instanceof ICTConnectedBlock connected
                    && connected.casing(block.defaultBlockState()) == block) {
                found.add(block);
            }
        }
        return found;
    }

    /** 某张精灵是否为机壳的普通贴图，也就是「可以重绘的底板」。 */
    public static boolean isCasingSheet(ResourceLocation sprite) {
        return sheets.containsKey(sprite);
    }

    public static CTSpriteShift shift(ResourceLocation original, ResourceLocation target) {
        return shifts.get(new SheetPair(original, target));
    }

    public static ICTType typeOf(Block block) {
        return block == null ? null : types.get(block);
    }

    /** 机壳绘制的贴图，由 id 推导，而不是从模型里读。 */
    public static ResourceLocation sheetOf(Block block) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "block/" + id.getPath());
    }

    /** 机壳的连接图纸：同一个 id 后面加 {@code _ctm}。 */
    public static ResourceLocation connectedSheetOf(Block block) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        return ResourceLocation.fromNamespaceAndPath(id.getNamespace(),
                "block/" + id.getPath() + "_ctm");
    }

    /**
     * 在完整贴图集上解析所有图纸配对。
     *
     * <p>配对是一个笛卡尔积，不是一对一映射：机器模型可能无论被放成哪种机壳都画着默认机壳，
     * 所以「四边形上的图纸」和「状态想要的图纸」互相独立。把全部组合都解析出来，这种用法才不会掉。</p>
     */
    public static void rebuild(TextureAtlas atlas) {
        List<Block> casings = ownSheetCasings();
        Map<ResourceLocation, Block> builtSheets = new HashMap<>();
        Map<Block, ICTType> builtTypes = new HashMap<>();
        Map<SheetPair, CTSpriteShift> builtShifts = new HashMap<>();

        for (Block casing : casings) {
            builtSheets.put(sheetOf(casing), casing);
            builtTypes.put(casing, layoutOf(casing));
        }

        ResourceLocation missing = MissingTextureAtlasSprite.getLocation();
        for (Block drawn : casings) {
            ResourceLocation drawnSheet = sheetOf(drawn);
            TextureAtlasSprite drawnSprite = atlas.getSprite(drawnSheet);
            if (drawnSprite.contents().name().equals(missing)) {
                GoldenParadigm.LOGGER.warn("[GP-CTM] {} declares connected art but {} is not in the atlas",
                        BuiltInRegistries.BLOCK.getKey(drawn), drawnSheet);
                continue;
            }
            for (Block target : casings) {
                ResourceLocation targetSheet = connectedSheetOf(target);
                TextureAtlasSprite targetSprite = atlas.getSprite(targetSheet);
                if (targetSprite.contents().name().equals(missing)) {
                    continue;
                }
                builtShifts.put(new SheetPair(drawnSheet, targetSheet),
                        new CTSpriteShift(drawnSprite, targetSprite, builtTypes.get(target)));
            }
        }

        sheets = Map.copyOf(builtSheets);
        types = Map.copyOf(builtTypes);
        shifts = Map.copyOf(builtShifts);

        // 逐个机壳报告：图纸尺寸不对照样能解析，只是会采到错的格子，而这种问题光看图几乎查不出来。
        for (Block casing : casings) {
            ResourceLocation sheet = connectedSheetOf(casing);
            int width = atlas.getSprite(sheet).contents().width();
            GoldenParadigm.LOGGER.info("[GP-CTM] {} sheet={} width={} layout={}",
                    BuiltInRegistries.BLOCK.getKey(casing), sheet, width,
                    builtTypes.get(casing).id().getPath().toUpperCase(Locale.ROOT));
        }
        GoldenParadigm.LOGGER.info("[GP-CTM] resolved {} casing(s), {} shift(s)", casings.size(), builtShifts.size());
    }

    private static ICTType layoutOf(Block block) {
        // 只对 casings() 返回的方块调用，它们必然实现了 ICTConnectedBlock。
        return ((ICTConnectedBlock) block).layout();
    }
}
