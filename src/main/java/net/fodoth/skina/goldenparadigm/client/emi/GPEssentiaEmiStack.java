package net.fodoth.skina.goldenparadigm.client.emi;

import dev.emi.emi.api.stack.EmiStack;
import net.fodoth.skina.goldenparadigm.multiblock.port.compat.GPAspectNames;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import thaumcraft.api.aspects.Aspect;
import thaumcraft.client.gui.AspectGuiRenderer;

import java.util.List;

/**
 * 一个 Thaumcraft 要素，按端口窗口的画法绘制。
 *
 * <p>要素不是注册表条目也没有物品，EMI 没有它的栈，配方页会留一个空格。
 * 这个子类补上 EMI 需要栈回答的两件事：画什么、悬停写什么。</p>
 */
public class GPEssentiaEmiStack extends EmiStack {

    private static final Component UNKNOWN = Component.literal("?");

    private final String tag;
    private final long amount;

    public GPEssentiaEmiStack(String tag, long amount) {
        this.tag = tag;
        this.amount = amount;
    }

    /**
     * 要素作为查看器自己的条目，或 {@code null}（scex/TMRV 不可用）。
     *
     * <p>注册过的条目才支持悬停、搜索与配方跳转，所以优先用它；手画的栈只是兜底。</p>
     */
    @Nullable
    public static EmiStack registered(String tag, long amount) {
        EmiStack stack = GPAspectEmiStacks.of(tag);
        return stack == null ? null : stack.setAmount(amount);
    }

    @Override
    public EmiStack copy() {
        GPEssentiaEmiStack copy = new GPEssentiaEmiStack(this.tag, this.amount);
        copy.setChance(this.getChance());
        return copy;
    }

    @Override
    public boolean isEmpty() {
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int x, int y, float delta, int flags) {
        try {
            Aspect aspect = Aspect.getAspect(this.tag);
            if (aspect != null) {
                AspectGuiRenderer.draw(graphics, aspect, x, y, 16, 1.0F);
            }
        } catch (NoClassDefFoundError absent) {
            // 没有 Thaumcraft 的渲染器就留空，不影响配方页其余部分。
        }
    }

    @Override
    public Component getName() {
        Component name = GPAspectNames.of(this.tag);
        return name != null ? name : UNKNOWN;
    }

    @Override
    public List<Component> getTooltipText() {
        return List.of(getName());
    }

    /** 要素按整数计，和物品一样，所以徽章不写 mB。 */
    @Override
    public long getAmount() {
        return this.amount;
    }

    @Override
    public ResourceLocation getId() {
        return ResourceLocation.fromNamespaceAndPath("thaumcraft", this.tag);
    }

    /** 同一个要素就是同一个键，与数量无关。 */
    @Override
    public Object getKey() {
        return "thaumcraft:essentia/" + this.tag;
    }

    @Override
    public DataComponentPatch getComponentChanges() {
        return DataComponentPatch.EMPTY;
    }
}
