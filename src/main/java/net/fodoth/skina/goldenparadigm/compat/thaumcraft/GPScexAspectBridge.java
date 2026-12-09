package net.fodoth.skina.goldenparadigm.compat.thaumcraft;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 通过反射拿查看器提供的要素 ingredient，以 {@code Object} 返回。
 *
 * <p>这里刻意全部无类型：该类必须在没有 EMI/TMRV 时也能加载，签名里不能出现任何查看器类型。
 * 由已经依赖 EMI 的调用方把结果转回栈。</p>
 *
 * <p>要素在查看器里是 JEI ingredient（{@code thaumcraft.integration.jei.JeiAspect}），
 * TMRV 再把 JEI ingredient 包成 EMI 栈。走这条路而不是手画图标，才能让悬停、搜索与配方跳转生效。</p>
 */
public final class GPScexAspectBridge {

    private static final String SCEX_INGREDIENT = "thaumcraft.integration.jei.JeiAspect";
    private static final String SCEX_HELPER = "thaumcraft.integration.jei.JeiAspectHelper";
    private static final String SCEX_RENDERER = "thaumcraft.integration.jei.JeiAspectRenderer";
    private static final String ASPECT = "thaumcraft.api.aspects.Aspect";
    private static final String TMRV_STACK =
            "dev.nolij.toomanyrecipeviewers.impl.ingredient.TMRVStack";

    private static boolean resolved;
    private static boolean usable;

    @Nullable
    private static Object ingredientType;
    @Nullable
    private static Object ingredientHelper;
    @Nullable
    private static Object ingredientRenderer;
    @Nullable
    private static Method stackFactory;
    @Nullable
    private static Method aspectLookup;
    @Nullable
    private static Constructor<?> ingredientConstructor;

    @Nullable
    private static Field stackField;
    @Nullable
    private static Class<?> stackClass;
    @Nullable
    private static Class<?> ingredientClass;
    @Nullable
    private static Method aspectOfMethod;
    @Nullable
    private static Method tagMethod;

    private GPScexAspectBridge() {
    }

    public static boolean available() {
        resolve();
        return usable;
    }

    /**
     * 把要素包成查看器自己的栈。
     *
     * @param tag 要素标签，例如 {@code aer}
     */
    @Nullable
    public static Object stackFor(String tag) {
        if (!available() || tag == null) {
            return null;
        }
        try {
            Object aspect = null;
            if (aspectLookup != null) {
                aspect = aspectLookup.invoke(null, tag);
            }
            if (aspect == null) {
                return null;
            }
            Object ingredient = null;
            if (ingredientConstructor != null) {
                ingredient = ingredientConstructor.newInstance(aspect);
            }
            if (stackFactory != null) {
                return stackFactory.invoke(null,
                        ingredientType, ingredientHelper, ingredientRenderer, ingredient);
            }
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return null;
        }
        return null;
    }

    /** 从一个查看器栈里读回要素标签；不是这种栈时返回 {@code null}。 */
    @Nullable
    public static String tagOf(Object stack) {
        if (stackClass != null && (!available() || !stackClass.isInstance(stack))) {
            return null;
        }
        try {
            Object ingredient = null;
            if (stackField != null) {
                ingredient = stackField.get(stack);
            }
            if (ingredientClass != null && (!ingredientClass.isInstance(ingredient))) {
                return null;
            }
            Object aspect = null;
            if (aspectOfMethod != null) {
                aspect = aspectOfMethod.invoke(ingredient);
            }
            if (tagMethod != null) {
                return aspect == null ? null : (String) tagMethod.invoke(aspect);
            }
        } catch (ReflectiveOperationException | LinkageError unavailable) {
            return null;
        }
        return "";
    }

    private static synchronized void resolve() {
        if (resolved) {
            return;
        }
        resolved = true;
        try {
            ClassLoader loader = GPScexAspectBridge.class.getClassLoader();

            Class<?> scexIngredient = Class.forName(SCEX_INGREDIENT, false, loader);
            Class<?> helperClass = Class.forName(SCEX_HELPER, false, loader);
            Class<?> aspectClass = Class.forName(ASPECT, false, loader);
            Class<?> tmrvClass = Class.forName(TMRV_STACK, false, loader);

            aspectLookup = aspectClass.getMethod("getAspect", String.class);
            ingredientConstructor = scexIngredient.getConstructor(aspectClass);
            ingredientType = scexIngredient.getField("TYPE").get(null);
            var helperConstructor = helperClass.getDeclaredConstructor();
            helperConstructor.setAccessible(true);
            ingredientHelper = helperConstructor.newInstance();
            ingredientRenderer = renderer(loader);

            stackFactory = tmrvClass.getMethod("create",
                    Class.forName("mezz.jei.api.ingredients.IIngredientType", false, loader),
                    Class.forName("mezz.jei.api.ingredients.IIngredientHelper", false, loader),
                    Class.forName("mezz.jei.api.ingredients.IIngredientRenderer", false, loader),
                    Object.class);

            stackField = tmrvClass.getField("ingredient");
            stackClass = tmrvClass;
            ingredientClass = scexIngredient;
            aspectOfMethod = scexIngredient.getMethod("aspect");
            tagMethod = aspectClass.getMethod("getTag");

            usable = true;
        } catch (ReflectiveOperationException | LinkageError | SecurityException unavailable) {
            GoldenParadigm.LOGGER.warn(
                    "[GP] Aspect viewer bridge unavailable; aspects cannot be looked up in EMI",
                    unavailable);
            usable = false;
        }
    }

    @Nullable
    private static Object renderer(ClassLoader loader) {
        try {
            Class<?> rendererClass = Class.forName(SCEX_RENDERER, false, loader);
            var constructor = rendererClass.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException | LinkageError | SecurityException absent) {
            return null;
        }
    }
}
