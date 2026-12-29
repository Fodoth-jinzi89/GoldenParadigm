package net.fodoth.skina.goldenparadigm.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 多方块机器配置。 */
public final class GPMultiblockConfig {

    public static final ModConfigSpec SPEC;

    /** 短配方被批次放大到至少这么多 tick。 */
    public static final ModConfigSpec.IntValue CHEMICAL_REACTOR_BATCH_MIN_TICKS;

    /** 批量运行份数超过该值时，概率条目改按期望值结算。 */
    public static final ModConfigSpec.IntValue BATCH_EXPECTATION_THRESHOLD;

    /** 结构自检间隔（tick）。 */
    public static final ModConfigSpec.IntValue STRUCTURE_SCAN_INTERVAL_TICKS;

    /** 机器找配方的间隔（tick）。 */
    public static final ModConfigSpec.IntValue RECIPE_SEARCH_INTERVAL_TICKS;

    /** 投影仪虚影的存活时间（毫秒，0 表示不过期）。 */
    public static final ModConfigSpec.IntValue PROJECTION_DURATION_MS;

    /** 无主机器发生事故时是否发送通知。 */
    public static final ModConfigSpec.BooleanValue OWNERLESS_ACCIDENT_MESSAGES;
    /** 无主机器事故通知重试间隔（秒）。 */
    public static final ModConfigSpec.IntValue OWNERLESS_ACCIDENT_RETRY_SECONDS;
    /** 无主机器事故通知寻找最近玩家的半径（格）。 */
    public static final ModConfigSpec.IntValue OWNERLESS_ACCIDENT_RADIUS;

    public static final int DEFAULT_OWNERLESS_ACCIDENT_RETRY_SECONDS = 10;
    public static final int MIN_OWNERLESS_ACCIDENT_RETRY_SECONDS = 1;
    public static final int MAX_OWNERLESS_ACCIDENT_RETRY_SECONDS = 3600;
    public static final int DEFAULT_OWNERLESS_ACCIDENT_RADIUS = 64;
    public static final int MIN_OWNERLESS_ACCIDENT_RADIUS = 1;
    public static final int MAX_OWNERLESS_ACCIDENT_RADIUS = 4096;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("multiblock");

        CHEMICAL_REACTOR_BATCH_MIN_TICKS = builder
                .comment("短配方被批次放大到至少这么多 tick")
                .defineInRange("batch_min_ticks", 128, 1, Integer.MAX_VALUE);
        BATCH_EXPECTATION_THRESHOLD = builder
                .comment("批量运行份数超过该值时，概率条目改按期望值结算")
                .defineInRange("batch_expectation_threshold", 100, 1, Integer.MAX_VALUE);
        STRUCTURE_SCAN_INTERVAL_TICKS = builder
                .comment("多方块结构自检间隔（tick）；越小越灵敏，越大越省性能")
                .defineInRange("structure_scan_interval_ticks", 200, 20, 2400);
        RECIPE_SEARCH_INTERVAL_TICKS = builder
                .comment("空闲机器寻找配方的间隔（tick）")
                .defineInRange("recipe_search_interval_ticks", 20, 1, 200);
        PROJECTION_DURATION_MS = builder
                .comment("多方块投影仪的虚影存活时间（毫秒，0 表示一直保留）")
                .defineInRange("projection_duration_ms", 10000, 0, 600000);
        OWNERLESS_ACCIDENT_MESSAGES = builder
                .comment("无主机器发生跳电事故时是否向范围内最近玩家发送通知")
                .define("ownerless_accident_messages", true);
        OWNERLESS_ACCIDENT_RETRY_SECONDS = builder
                .comment("无主机器事故通知未找到玩家时的重试间隔（秒）")
                .defineInRange("ownerless_accident_retry_seconds",
                        DEFAULT_OWNERLESS_ACCIDENT_RETRY_SECONDS,
                        MIN_OWNERLESS_ACCIDENT_RETRY_SECONDS,
                        MAX_OWNERLESS_ACCIDENT_RETRY_SECONDS);
        OWNERLESS_ACCIDENT_RADIUS = builder
                .comment("无主机器事故通知寻找最近玩家的半径（格）")
                .defineInRange("ownerless_accident_radius",
                        DEFAULT_OWNERLESS_ACCIDENT_RADIUS,
                        MIN_OWNERLESS_ACCIDENT_RADIUS,
                        MAX_OWNERLESS_ACCIDENT_RADIUS);

        builder.pop();
        SPEC = builder.build();
    }

    private GPMultiblockConfig() {
    }

    /** 配置就绪前的安全值：结构自检 200 tick。 */
    public static int structureScanIntervalTicks() {
        return GPConfigState.isReady() ? STRUCTURE_SCAN_INTERVAL_TICKS.get() : 200;
    }

    /** 配置就绪前的安全值：20 tick 找一次配方。 */
    public static int recipeSearchIntervalTicks() {
        return GPConfigState.isReady() ? RECIPE_SEARCH_INTERVAL_TICKS.get() : 20;
    }

    /** 配置就绪前的安全值：批次最短 128 tick。 */
    public static int batchMinTicks() {
        return GPConfigState.isReady() ? CHEMICAL_REACTOR_BATCH_MIN_TICKS.get() : 128;
    }

    /** 配置就绪前的安全值：期望结算阈值 100。 */
    public static int batchExpectationThreshold() {
        return GPConfigState.isReady() ? BATCH_EXPECTATION_THRESHOLD.get() : 100;
    }

    /** 配置就绪前的安全值：投影保留 10 秒。 */
    public static int projectionDurationMs() {
        return GPConfigState.isReady() ? PROJECTION_DURATION_MS.get() : 10000;
    }

    /** 配置就绪前的安全值：无主机器事故通知开启。 */
    public static boolean ownerlessAccidentMessages() {
        return !GPConfigState.isReady() || OWNERLESS_ACCIDENT_MESSAGES.get();
    }

    /** 配置就绪前的安全值：10 秒。 */
    public static int ownerlessAccidentRetrySeconds() {
        return GPConfigState.isReady()
                ? OWNERLESS_ACCIDENT_RETRY_SECONDS.get()
                : DEFAULT_OWNERLESS_ACCIDENT_RETRY_SECONDS;
    }

    /** 把重试秒数换算成 tick（每秒 20 tick）。 */
    public static long ownerlessAccidentRetryTicks() {
        return (long) ownerlessAccidentRetrySeconds() * 20L;
    }

    /** 配置就绪前的安全值：64 格。 */
    public static int ownerlessAccidentRadius() {
        return GPConfigState.isReady()
                ? OWNERLESS_ACCIDENT_RADIUS.get()
                : DEFAULT_OWNERLESS_ACCIDENT_RADIUS;
    }
}
