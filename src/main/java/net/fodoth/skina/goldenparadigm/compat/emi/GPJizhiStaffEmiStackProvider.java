package net.fodoth.skina.goldenparadigm.compat.emi;

import dev.emi.emi.api.EmiStackProvider;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;
import net.fodoth.skina.goldenparadigm.impl.client.gui.tool.GPJizhiStaffScreen;
import net.minecraft.world.item.ItemStack;

/** 让 EMI 在建筑手杖界面的物品上正确响应 R/U 配方跳转。 */
public final class GPJizhiStaffEmiStackProvider
        implements EmiStackProvider<GPJizhiStaffScreen> {

    @Override
    public EmiStackInteraction getStackAt(GPJizhiStaffScreen screen, int mouseX, int mouseY) {
        GPJizhiStaffScreen.SlotHit hit = screen.hoveredItemAt(mouseX, mouseY);
        if (hit == null) {
            return EmiStackInteraction.EMPTY;
        }
        ItemStack stack = hit.stack();
        return stack.isEmpty()
                ? EmiStackInteraction.EMPTY
                : new EmiStackInteraction(EmiStack.of(stack));
    }
}
