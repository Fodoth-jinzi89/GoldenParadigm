package net.fodoth.skina.goldenparadigm.impl.client.keybind;

import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** 全部按键绑定。 */
public final class GPKeyMappings {

    public static final KeyMapping TOGGLE_TOOL_MODE = new KeyMapping(
            "key.goldenparadigm.toggle_tool_mode",
            GLFW.GLFW_KEY_V,
            "key.categories.goldenparadigm");

    private GPKeyMappings() {
    }
}
