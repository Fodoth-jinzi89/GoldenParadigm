package net.fodoth.skina.goldenparadigm.client.emi;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.integration.modules.emi.EmiStackHelper;
import dev.emi.emi.api.neoforge.NeoForgeEmiStack;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import mekanism.api.MekanismAPI;
import mekanism.client.recipe_viewer.emi.ChemicalEmiStack;
import mekanism.client.recipe_viewer.emi.MekanismEmiHelper;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.multiblock.recipe.GPReactionStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * 把一个反应栈转成 EMI 可绘制的东西。
 *
 * <p>五种 kind 最终都变成 {@code EmiStack}：Mekanism 的化学品与 AE2 的通用栈各自已经有
 * EMI 子类，所以配方页可以把每个槽都当同一种东西画。</p>
 */
public final class GPEmiStacks {

    private static final String MEKANISM = "mekanism";
    private static final String AE2 = "ae2";

    private GPEmiStacks() {
    }

    /** 任意条目转成 EMI 原料；无法表示时返回 {@code null}。 */
    @Nullable
    public static EmiIngredient toEmiIngredient(GPReactionStack stack,
                                                @Nullable HolderLookup.Provider registries) {
        return switch (stack.kind()) {
            case ITEM -> {
                ItemStack item = stack.toItemStack();
                yield item.isEmpty() ? null : EmiStack.of(item);
            }
            case FLUID -> {
                FluidStack fluid = stack.toFluidStack();
                yield fluid.isEmpty() ? null : NeoForgeEmiStack.of(fluid);
            }
            case CHEMICAL -> chemicalIngredient(stack);
            case ESSENTIA -> {
                // 优先用查看器注册过的要素条目：它才有正确的图标与悬停/搜索。
                EmiStack registered = GPEssentiaEmiStack.registered(stack.essentiaTag(),
                        stack.amount());
                yield registered != null
                        ? registered
                        : new GPEssentiaEmiStack(stack.essentiaTag(), stack.amount());
            }
            case AE -> aeIngredient(stack, registries);
        };
    }

    @Nullable
    private static EmiIngredient chemicalIngredient(GPReactionStack stack) {
        if (!ModList.get().isLoaded(MEKANISM)) {
            return null;
        }
        var holder = MekanismAPI.CHEMICAL_REGISTRY.getHolder(stack.id()).orElse(null);
        if (holder == null) {
            GoldenParadigm.LOGGER.warn(
                    "[GP] reaction names unknown chemical {}", stack.id());
            return null;
        }
        try {
            // 走 Mekanism 自己的 helper：它返回的就是它注册进 EMI 的那个栈。
            EmiStack converted = MekanismEmiHelper.INSTANCE
                    .createEmiStack(holder, stack.amount());
            if (converted != null && !converted.isEmpty()) {
                return converted;
            }
        } catch (LinkageError | RuntimeException problem) {
            GoldenParadigm.LOGGER.warn(
                    "[GP] Mekanism EMI helper failed for {}", stack.id(), problem);
        }
        try {
            return new ChemicalEmiStack(holder, stack.amount());
        } catch (LinkageError | RuntimeException problem) {
            GoldenParadigm.LOGGER.warn(
                    "[GP] could not build a chemical stack for {}", stack.id(), problem);
            return null;
        }
    }

    @Nullable
    private static EmiIngredient aeIngredient(GPReactionStack stack,
                                              @Nullable HolderLookup.Provider registries) {
        if (!ModList.get().isLoaded(AE2) || registries == null) {
            return null;
        }
        CompoundTag tag = stack.tag();
        if (tag == null) {
            return null;
        }
        AEKey key = AEKey.fromTagGeneric(registries, tag);
        if (key == null) {
            return null;
        }
        EmiStack converted = EmiStackHelper.toEmiStack(new GenericStack(key, 1L));
        if (converted != null && !converted.isEmpty()) {
            return converted.setAmount(stack.amount());
        }
        return null;
    }
}
