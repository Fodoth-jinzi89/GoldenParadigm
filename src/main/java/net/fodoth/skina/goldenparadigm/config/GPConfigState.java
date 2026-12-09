package net.fodoth.skina.goldenparadigm.config;

/** 配置在 CommonSetup 之后才算可读；之前一律返回安全默认值。 */
public final class GPConfigState {

    private static volatile boolean ready;

    private GPConfigState() {
    }

    public static void setReady() {
        ready = true;
    }

    public static boolean isReady() {
        return ready;
    }
}
