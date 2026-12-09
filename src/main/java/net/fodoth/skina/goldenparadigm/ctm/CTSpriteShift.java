package net.fodoth.skina.goldenparadigm.ctm;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * One resolved pairing: the sprite a model actually draws, the connected sheet it should show instead,
 * and the layout that sheet is packed in.
 *
 * <p>All four UV values of a quad are remapped together, so a face keeps its orientation and only the
 * cell it samples changes. The offsets are computed in the sprite's own 0..1 space, which makes them
 * independent of texture resolution: a 16px and a 32px pack both land on the right cell.</p>
 */
public record CTSpriteShift(TextureAtlasSprite original, TextureAtlasSprite target, CTType type) {

    /**
     * Maps a quad's U into the cell at {@code index}.
     */
    public float targetU(float u, int index) {
        int size = type.sheetSize();
        int column = index % size;
        return target.getU((original.getUOffset(u) + column) / (float) size);
    }

    /**
     * Maps a quad's V into the cell at {@code index}.
     */
    public float targetV(float v, int index) {
        int size = type.sheetSize();
        // Integer division on purpose: this is the row number, not a fraction of the sheet.
        int row = index / size;
        return target.getV((original.getVOffset(v) + row) / (float) size);
    }
}
