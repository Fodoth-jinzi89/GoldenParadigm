package net.fodoth.skina.goldenparadigm.ctm;

/**
 * Which neighbours of one face continue its block.
 *
 * <p>The eight flags are in the face's own UV space, not in world directions: {@code up} is the top of
 * the texture as the player sees it. {@link ConnectedTextureBehaviour#buildContext} does that
 * conversion, so a layout formula never has to know which face it is drawing.</p>
 */
public final class CTContext {

    public static final CTContext EMPTY = new CTContext();

    public boolean up;
    public boolean down;
    public boolean left;
    public boolean right;

    public boolean topLeft;
    public boolean topRight;
    public boolean bottomLeft;
    public boolean bottomRight;
}
