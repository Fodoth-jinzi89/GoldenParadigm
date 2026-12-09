package net.fodoth.skina.goldenparadigm.ctm;

import net.minecraft.resources.ResourceLocation;

/**
 * How a connected sheet is laid out and which cell serves a given neighbour pattern.
 *
 * <p>A sheet is a square grid of {@link #sheetSize()} by {@link #sheetSize()} cells, each cell one
 * full texture of the block. {@link #textureIndex} answers with a flat cell index for a neighbour
 * pattern; the packing is arbitrary and differs per layout — {@code OMNIDIRECTIONAL} packs 47 useful
 * cells into an 8x8 sheet with arithmetic, not a plain grid.</p>
 */
public interface CTType {

    ResourceLocation id();

    int sheetSize();

    ContextRequirement requirement();

    int textureIndex(CTContext context);
}
