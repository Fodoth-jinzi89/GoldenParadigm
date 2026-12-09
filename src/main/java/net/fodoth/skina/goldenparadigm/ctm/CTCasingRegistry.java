package net.fodoth.skina.goldenparadigm.ctm;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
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
 * The one place that knows which blocks carry connected art and how to resolve it.
 *
 * <p><b>Nothing is registered by hand.</b> Every block implementing {@link CTConnectedBlock} is found
 * by scanning the block registry, both when models are wrapped and when sprites are resolved. A
 * hand-kept list is what previously allowed a casing to ship a correct {@code _ctm} sheet and never
 * connect, with no error anywhere — the sheet existed, the name matched, and the list simply did not
 * mention it. Deriving the set from the blocks themselves makes that failure impossible.</p>
 *
 * <p>Resolution happens on {@code TextureAtlasStitchedEvent} and nowhere else: a sprite id can only be
 * turned into a sprite once the atlas is complete, and building entries earlier caches the missing
 * sprite for the rest of the session.</p>
 */
public final class CTCasingRegistry {

    private record SheetPair(ResourceLocation original, ResourceLocation target) {
    }

    private static volatile Map<ResourceLocation, Block> sheets = Map.of();
    private static volatile Map<Block, CTType> types = Map.of();
    private static volatile Map<SheetPair, CTSpriteShift> shifts = Map.of();

    private CTCasingRegistry() {
    }

    /** Every block that draws connected art, in registry order. */
    public static List<Block> casings() {
        List<Block> found = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof CTConnectedBlock) {
                found.add(block);
            }
        }
        return found;
    }

    /** The ids of those blocks, for the model wrapper. */
    public static Set<ResourceLocation> casingBlockIds() {
        Set<ResourceLocation> ids = new HashSet<>();
        for (Block block : casings()) {
            ids.add(BuiltInRegistries.BLOCK.getKey(block));
        }
        return ids;
    }

    /** Whether a sprite is a casing's plain sheet, and so a plate that may be re-skinned. */
    public static boolean isCasingSheet(ResourceLocation sprite) {
        return sheets.containsKey(sprite);
    }

    public static CTSpriteShift shift(ResourceLocation original, ResourceLocation target) {
        return shifts.get(new SheetPair(original, target));
    }

    public static CTType typeOf(Block block) {
        return block == null ? null : types.get(block);
    }

    /** The texture a casing draws, derived from its id rather than from its model. */
    public static ResourceLocation sheetOf(Block block) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "block/" + id.getPath());
    }

    /** The connected sheet for a casing: the same id with {@code _ctm} appended. */
    public static ResourceLocation connectedSheetOf(Block block) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        return ResourceLocation.fromNamespaceAndPath(id.getNamespace(),
                "block/" + id.getPath() + "_ctm");
    }

    /**
     * Resolves every sheet pairing against a complete atlas.
     *
     * <p>The pairing is a cross product, not a single mapping: a machine model may draw a default
     * casing whatever casing it is actually placed as, so the sheet on the quad and the sheet wanted by
     * the state are independent. Resolving all pairs keeps that working.</p>
     */
    public static void rebuild(TextureAtlas atlas) {
        List<Block> casings = casings();
        Map<ResourceLocation, Block> builtSheets = new HashMap<>();
        Map<Block, CTType> builtTypes = new HashMap<>();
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

        // Reported per casing: a sheet of the wrong size still resolves, it just samples the wrong
        // cells, and that is nearly impossible to attribute from the picture alone.
        for (Block casing : casings) {
            ResourceLocation sheet = connectedSheetOf(casing);
            int width = atlas.getSprite(sheet).contents().width();
            GoldenParadigm.LOGGER.info("[GP-CTM] {} sheet={} width={} layout={}",
                    BuiltInRegistries.BLOCK.getKey(casing), sheet, width,
                    builtTypes.get(casing).id().getPath().toUpperCase(Locale.ROOT));
        }
        GoldenParadigm.LOGGER.info("[GP-CTM] resolved {} casing(s), {} shift(s)", casings.size(), builtShifts.size());
    }

    private static CTType layoutOf(Block block) {
        CTTypes declared = block instanceof CTConnectedBlock casing ? casing.layout() : null;
        return declared == null ? CTTypes.RECTANGLE : declared;
    }
}
