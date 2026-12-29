package net.fodoth.skina.goldenparadigm.config;

import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 本模组的 Cloth Config 页面。
 *
 * <p>全部走反射：没有装 Cloth Config 时直接返回父页面，不会因为缺类而崩。</p>
 */
public final class GPConfigScreen {

    private GPConfigScreen() {
    }

    public static Screen create(Screen parent) {
        try {
            Class<?> builderClass = Class.forName("me.shedaniel.clothconfig2.api.ConfigBuilder");
            Object builder = builderClass.getMethod("create").invoke(null);
            builderClass.getMethod("setParentScreen", Screen.class).invoke(builder, parent);
            builderClass.getMethod("setTitle", Component.class)
                    .invoke(builder, Component.translatable("config.goldenparadigm.title"));
            Object entryBuilder = builderClass.getMethod("entryBuilder").invoke(builder);
            var categoryMethod = builderClass.getMethod("getOrCreateCategory", Component.class);

            Object multiblock = categoryMethod.invoke(builder,
                    Component.translatable("config.goldenparadigm.category.multiblock"));

            GPConfigScreenHelper.addInt(multiblock, entryBuilder,
                    "config.goldenparadigm.reaction.batch_min_ticks",
                    GPMultiblockConfig.CHEMICAL_REACTOR_BATCH_MIN_TICKS, 128, 1, Integer.MAX_VALUE);
            GPConfigScreenHelper.addInt(multiblock, entryBuilder,
                    "config.goldenparadigm.reaction.batch_expectation_threshold",
                    GPMultiblockConfig.BATCH_EXPECTATION_THRESHOLD, 100, 1, Integer.MAX_VALUE);
            GPConfigScreenHelper.addInt(multiblock, entryBuilder,
                    "config.goldenparadigm.structure.scan_interval_ticks",
                    GPMultiblockConfig.STRUCTURE_SCAN_INTERVAL_TICKS, 200, 20, 2400);
            GPConfigScreenHelper.addInt(multiblock, entryBuilder,
                    "config.goldenparadigm.machine.recipe_search_interval_ticks",
                    GPMultiblockConfig.RECIPE_SEARCH_INTERVAL_TICKS, 20, 1, 200);
            GPConfigScreenHelper.addInt(multiblock, entryBuilder,
                    "config.goldenparadigm.projection.duration_ms",
                    GPMultiblockConfig.PROJECTION_DURATION_MS, 10000, 0, 600000);

            Object jizhiStaff = categoryMethod.invoke(builder,
                    Component.translatable("config.goldenparadigm.category.jizhi_staff"));
            GPConfigScreenHelper.addInt(jizhiStaff, entryBuilder,
                    "config.goldenparadigm.jizhi_staff.extension_limit",
                    GPClientConfig.JIZHI_STAFF_EXTENSION_LIMIT,
                    GPClientConfig.DEFAULT_EXTENSION_LIMIT,
                    GPClientConfig.MIN_EXTENSION_LIMIT,
                    GPClientConfig.MAX_EXTENSION_LIMIT);
            GPConfigScreenHelper.addInt(jizhiStaff, entryBuilder,
                    "config.goldenparadigm.jizhi_staff.history_limit",
                    GPClientConfig.JIZHI_STAFF_HISTORY_LIMIT,
                    GPClientConfig.DEFAULT_JIZHI_STAFF_HISTORY_LIMIT,
                    GPClientConfig.MIN_JIZHI_STAFF_HISTORY_LIMIT,
                    GPClientConfig.MAX_JIZHI_STAFF_HISTORY_LIMIT);
            GPConfigScreenHelper.addInt(jizhiStaff, entryBuilder,
                    "config.goldenparadigm.jizhi_staff.server_extension_limit",
                    GPServerConfig.JIZHI_STAFF_EXTENSION_LIMIT,
                    GPServerConfig.DEFAULT_EXTENSION_LIMIT,
                    GPServerConfig.MIN_EXTENSION_LIMIT,
                    GPServerConfig.MAX_EXTENSION_LIMIT);

            Object machineAccidents = categoryMethod.invoke(builder,
                    Component.translatable("config.goldenparadigm.category.machine_accidents"));
            GPConfigScreenHelper.addBool(machineAccidents, entryBuilder,
                    "config.goldenparadigm.machine.ownerless_accident_messages",
                    GPMultiblockConfig.OWNERLESS_ACCIDENT_MESSAGES, true);
            GPConfigScreenHelper.addInt(machineAccidents, entryBuilder,
                    "config.goldenparadigm.machine.ownerless_accident_retry_seconds",
                    GPMultiblockConfig.OWNERLESS_ACCIDENT_RETRY_SECONDS,
                    GPMultiblockConfig.DEFAULT_OWNERLESS_ACCIDENT_RETRY_SECONDS,
                    GPMultiblockConfig.MIN_OWNERLESS_ACCIDENT_RETRY_SECONDS,
                    GPMultiblockConfig.MAX_OWNERLESS_ACCIDENT_RETRY_SECONDS);
            GPConfigScreenHelper.addInt(machineAccidents, entryBuilder,
                    "config.goldenparadigm.machine.ownerless_accident_radius",
                    GPMultiblockConfig.OWNERLESS_ACCIDENT_RADIUS,
                    GPMultiblockConfig.DEFAULT_OWNERLESS_ACCIDENT_RADIUS,
                    GPMultiblockConfig.MIN_OWNERLESS_ACCIDENT_RADIUS,
                    GPMultiblockConfig.MAX_OWNERLESS_ACCIDENT_RADIUS);
            GPConfigScreenHelper.addBool(machineAccidents, entryBuilder,
                    "config.goldenparadigm.machine.receive_machine_accident_messages",
                    GPClientConfig.RECEIVE_MACHINE_ACCIDENT_MESSAGES, true);

            builderClass.getMethod("setSavingRunnable", Runnable.class)
                    .invoke(builder, (Runnable) () -> {
                        GPMultiblockConfig.SPEC.save();
                        GPClientConfig.SPEC.save();
                        if (GPServerConfig.SPEC.isLoaded()) {
                            GPServerConfig.SPEC.save();
                        }
                    });

            return (Screen) builderClass.getMethod("build").invoke(builder);
        } catch (Exception exception) {
            GoldenParadigm.LOGGER.warn("Cloth Config is not installed; using the parent screen");
            return parent;
        }
    }
}
