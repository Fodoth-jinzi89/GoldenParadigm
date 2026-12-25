package net.fodoth.skina.goldenparadigm.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** 服务端配置。 */
public final class GPServerConfig {

    public static final int DEFAULT_EXTENSION_LIMIT = GPClientConfig.DEFAULT_EXTENSION_LIMIT;
    public static final int MIN_EXTENSION_LIMIT = GPClientConfig.MIN_EXTENSION_LIMIT;
    public static final int MAX_EXTENSION_LIMIT = GPClientConfig.MAX_EXTENSION_LIMIT;

    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue JIZHI_STAFF_EXTENSION_LIMIT;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.translation("config.goldenparadigm.category.jizhi_staff");
        builder.push("jizhi_staff");
        JIZHI_STAFF_EXTENSION_LIMIT = builder
                .translation("config.goldenparadigm.jizhi_staff.server_extension_limit")
                .comment("config.goldenparadigm.jizhi_staff.server_extension_limit.comment")
                .defineInRange("extensionLimit", DEFAULT_EXTENSION_LIMIT,
                        MIN_EXTENSION_LIMIT, MAX_EXTENSION_LIMIT);
        builder.pop();
        SPEC = builder.build();
    }

    private GPServerConfig() {
    }

    /** 配置未就绪或服务端配置不存在时退回默认值 16。 */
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
}
