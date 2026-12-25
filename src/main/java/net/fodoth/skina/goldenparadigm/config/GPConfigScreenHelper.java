package net.fodoth.skina.goldenparadigm.config;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * 用反射把 ModConfigSpec 的条目挂到 Cloth Config 的页面上。
 *
 * <p>不用编译期 API：Cloth Config 没有装时屏幕直接退化回父页面，而不是让游戏崩在类加载上。</p>
 */
public final class GPConfigScreenHelper {

    private static Class<?> entryClass;

    static {
        try {
            entryClass = Class.forName("me.shedaniel.clothconfig2.api.AbstractConfigListEntry");
        } catch (ClassNotFoundException exception) {
            GoldenParadigm.LOGGER.warn("Cloth Config is not installed");
        }
    }

    private GPConfigScreenHelper() {
    }

    public static void addDouble(Object category, Object entryBuilder, String key,
                                 ModConfigSpec.DoubleValue config, double def,
                                 double min, double max) {
        try {
            Object builder = entryBuilder.getClass()
                    .getMethod("startDoubleField", Component.class, double.class)
                    .invoke(entryBuilder, Component.translatable(key), current(config, def));
            invokeConfig(category, builder, key, config, def, new Range(min, max));
        } catch (Exception ignored) {
        }
    }

    public static void addInt(Object category, Object entryBuilder, String key,
                              ModConfigSpec.IntValue config, int def, int min, int max) {
        try {
            Object builder = entryBuilder.getClass()
                    .getMethod("startIntField", Component.class, int.class)
                    .invoke(entryBuilder, Component.translatable(key), current(config, def));
            invokeConfig(category, builder, key, config, def, new Range(min, max));
        } catch (Exception ignored) {
        }
    }

    public static void addLong(Object category, Object entryBuilder, String key,
                               ModConfigSpec.LongValue config, long def, long min, long max) {
        try {
            Object builder = entryBuilder.getClass()
                    .getMethod("startLongField", Component.class, long.class)
                    .invoke(entryBuilder, Component.translatable(key), current(config, def));
            invokeConfig(category, builder, key, config, def, new Range(min, max));
        } catch (Exception ignored) {
        }
    }

    public static void addBool(Object category, Object entryBuilder, String key,
                               ModConfigSpec.BooleanValue config, boolean def) {
        try {
            Object builder = entryBuilder.getClass()
                    .getMethod("startBooleanToggle", Component.class, boolean.class)
                    .invoke(entryBuilder, Component.translatable(key), current(config, def));
            invokeConfig(category, builder, key, config, def);
        } catch (Exception ignored) {
        }
    }

    public static <T extends Enum<T>> void addEnum(Object category, Object entryBuilder, String key,
                                                   ModConfigSpec.EnumValue<T> config, T def,
                                                   T[] values) {
        try {
            Object builder = entryBuilder.getClass()
                    .getMethod("startSelector", Component.class, Object[].class, Object.class)
                    .invoke(entryBuilder, Component.translatable(key), values, current(config, def));
            invokeConfig(category, builder, key, config, def);
        } catch (Exception ignored) {
        }
    }

    private static <T> T current(ModConfigSpec.ConfigValue<T> config, T fallback) {
        try {
            return config.get();
        } catch (Throwable unavailable) {
            return fallback;
        }
    }

    private static <T> void invokeConfig(Object category, Object builder, String key,
                                         ModConfigSpec.ConfigValue<T> config, T def) {
        invokeConfig(category, builder, key, config, def, null);
    }

    private static <T> void invokeConfig(Object category, Object builder, String key,
                                         ModConfigSpec.ConfigValue<T> config, T def,
                                         @Nullable Range range) {
        try {
            invoke(builder, "setDefaultValue", def);
            if (range != null) {
                invoke(builder, "setMin", range.min());
                invoke(builder, "setMax", range.max());
            }
            comment(builder, key);
            save(builder, config::set);
            Object entry = invoke(builder, "build");
            bind(entry, config);
            addEntry(category, entry);
        } catch (Exception ignored) {
        }
    }

    private record Range(Number min, Number max) {
    }

    private static <T> void save(Object builder, Consumer<T> consumer) {
        try {
            invoke(builder, "setSaveConsumer", (Consumer<T>) value -> {
                try {
                    consumer.accept(value);
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }

    private static void bind(Object entry, Object config) {
        try {
            Method setValue = find(entry, "setValue");
            Object current = config.getClass().getMethod("get").invoke(config);
            setValue.invoke(entry, current);
        } catch (Exception ignored) {
        }
    }

    private static void addEntry(Object category, Object entry) throws Exception {
        if (entryClass == null || !entryClass.isInstance(entry)) {
            return;
        }
        for (Method method : category.getClass().getMethods()) {
            if (method.getName().equals("addEntry") && method.getParameterCount() == 1) {
                method.invoke(category, entry);
                return;
            }
        }
    }

    @SuppressWarnings("SameParameterValue")
    private static Method find(Object target, String name) throws Exception {
        for (Method method : target.getClass().getMethods()) {
            if (method.getName().equals(name)) {
                return method;
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static Object invoke(Object target, String name, Object... args) throws Exception {
        for (Method method : target.getClass().getMethods()) {
            if (!method.getName().equals(name) || method.getParameterCount() != args.length) {
                continue;
            }
            try {
                return method.invoke(target, args);
            } catch (IllegalArgumentException ignored) {
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static void comment(Object target, String key) {
        try {
            Component tooltip = Component.translatable(key + ".comment");
            for (Method method : target.getClass().getMethods()) {
                if (!method.getName().equals("setTooltip") || method.getParameterCount() != 1) {
                    continue;
                }
                Class<?> parameter = method.getParameterTypes()[0];
                if (parameter.isArray() && parameter.getComponentType() == Component.class) {
                    method.invoke(target, (Object) new Component[]{tooltip});
                    return;
                }
                if (Optional.class.isAssignableFrom(parameter)) {
                    method.invoke(target, Optional.of(new Component[]{tooltip}));
                    return;
                }
            }
        } catch (Exception ignored) {
        }
    }
}
