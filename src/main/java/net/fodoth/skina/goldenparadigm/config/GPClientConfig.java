package net.fodoth.skina.goldenparadigm.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 客户端配置。 */
public final class GPClientConfig {

    public static final int DEFAULT_EXTENSION_LIMIT = 16;
    public static final int MIN_EXTENSION_LIMIT = 1;
    public static final int MAX_EXTENSION_LIMIT = 4096;

    public static final int DEFAULT_JIZHI_STAFF_HISTORY_LIMIT = 16;
    public static final int MIN_JIZHI_STAFF_HISTORY_LIMIT = 0;
    public static final int MAX_JIZHI_STAFF_HISTORY_LIMIT = 256;

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue JIZHI_STAFF_EXTENSION_LIMIT;
    public static final ModConfigSpec.IntValue JIZHI_STAFF_HISTORY_LIMIT;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.translation("config.goldenparadigm.category.jizhi_staff");
        builder.push("jizhi_staff");
        JIZHI_STAFF_EXTENSION_LIMIT = builder
                .translation("config.goldenparadigm.jizhi_staff.extension_limit")
                .comment("config.goldenparadigm.jizhi_staff.extension_limit.comment")
                .defineInRange("extensionLimit", DEFAULT_EXTENSION_LIMIT,
                        MIN_EXTENSION_LIMIT, MAX_EXTENSION_LIMIT);
        JIZHI_STAFF_HISTORY_LIMIT = builder
                .translation("config.goldenparadigm.jizhi_staff.history_limit")
                .comment("config.goldenparadigm.jizhi_staff.history_limit.comment")
                .defineInRange("historyLimit", DEFAULT_JIZHI_STAFF_HISTORY_LIMIT,
                        MIN_JIZHI_STAFF_HISTORY_LIMIT, MAX_JIZHI_STAFF_HISTORY_LIMIT);
        builder.pop();
        SPEC = builder.build();
    }

    private GPClientConfig() {
    }

    /** 配置未就绪或客户端配置不存在时退回默认值 16。 */
    public static int jizhiStaffExtensionLimit() {
        if (!GPConfigState.isReady()) {
            return DEFAULT_EXTENSION_LIMIT;
        }
        try {
            return JIZHI_STAFF_EXTENSION_LIMIT.get();
        } catch (Throwable unavailable) {
            return DEFAULT_EXTENSION_LIMIT;
        }
    }

    /** 配置未就绪或客户端配置不存在时退回默认值 16。 */
    public static int jizhiStaffHistoryLimit() {
        if (!GPConfigState.isReady()) {
            return DEFAULT_JIZHI_STAFF_HISTORY_LIMIT;
        }
        try {
            return JIZHI_STAFF_HISTORY_LIMIT.get();
        } catch (Throwable unavailable) {
            return DEFAULT_JIZHI_STAFF_HISTORY_LIMIT;
        }
    }
}
