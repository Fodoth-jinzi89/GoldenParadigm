package net.fodoth.skina.goldenparadigm.multiblock.api;

import java.math.BigInteger;

/**
 * 能量端口按等级划分的容量与吞吐。
 *
 * <p>等级沿用 GT 原实现自己的划分——{@code I} 到 {@code IX}——这样机器结构匹配时按等级统计端口
 * 的做法保持不变。只有数值是我们自己的。</p>
 *
 * <p>GT 原实现的表是线性的：100、400、800、1200 … 300。这让低价等级无法应付每 tick 几百 FE 的
 * 配方，而更高等级也没有实质余量，所以这里改用等比曲线：I 级为 64 FE/t，其上的每一级都乘以四。
 * 容量始终按该速率存够 {@value #CAPACITY_IN_TICKS} tick，于是端口凭自身存储就能跑完这么长的配方。</p>
 */
public final class PortEnergyTiers {

    /** 第一级之上每一级所乘的倍数。 */
    private static final BigInteger STEP = BigInteger.valueOf(4);

    /** 端口能存下的满速率输入对应的 tick 数。 */
    private static final int CAPACITY_IN_TICKS = 20;

    /** 最低等级的吞吐，单位 FE/t。 */
    private static final BigInteger BASE_TRANSFER = BigInteger.valueOf(64);

    private static final BigInteger INT_MAX = BigInteger.valueOf(Integer.MAX_VALUE);

    private PortEnergyTiers() {
    }

    /** 该等级的端口收发 FE/t 数，已按能量 API 的要求截断。 */
    public static int transfer(PortTier tier) {
        return clamp(transferExact(level(tier)));
    }

    /**
     * 同一个数值，但没有上限。
     *
     * <p>用 {@code BigInteger} 而不是 {@code long}：阶梯是等比的，没有天然的尽头，而宽度耗尽正是
     * 这张表想要避免的平台期。唯一该设限的地方是能量 API 的 {@code int}，需要时由调用方显式请求。</p>
     */
    public static BigInteger transferExact(int level) {
        return BASE_TRANSFER.multiply(STEP.pow(Math.max(0, level - 1)));
    }

    /** 按等级编号取值；UV 之上的每个端口不会被截到 IX。 */
    public static int transfer(int level) {
        return clamp(transferExact(level));
    }

    /** 该等级的端口能存的 FE。 */
    public static int capacity(PortTier tier) {
        return capacity(level(tier));
    }

    public static int capacity(int level) {
        return clamp(capacityExact(level));
    }

    /** 同一个数值，没有上限。 */
    public static BigInteger capacityExact(int level) {
        return transferExact(level).multiply(BigInteger.valueOf(CAPACITY_IN_TICKS));
    }

    /**
     * 发电机舱室的同一组数值：一半的速率与一半的存储。
     *
     * <p>发电舱室刻意比耗电舱室更轻量：它是向机器供电而不是为配方供能，因此同等级下提供得更少、
     * 缓冲也更小。减半对每个等级都适用，所以舱室与发电机之间的比例始终不变。</p>
     */
    public static int outputTransfer(PortTier tier) {
        return clamp(outputTransferExact(level(tier)));
    }

    public static int outputTransfer(int level) {
        return clamp(outputTransferExact(level));
    }

    public static BigInteger outputTransferExact(int level) {
        return halve(transferExact(level));
    }

    public static int outputCapacity(PortTier tier) {
        return clamp(outputCapacityExact(level(tier)));
    }

    public static int outputCapacity(int level) {
        return clamp(outputCapacityExact(level));
    }

    public static BigInteger outputCapacityExact(int level) {
        return halve(capacityExact(level));
    }

    /** 减半，但不会低于一。 */
    private static BigInteger halve(BigInteger value) {
        BigInteger half = value.shiftRight(1);
        return half.signum() <= 0 ? BigInteger.ONE : half;
    }

    /** 把数值转成能量 API 使用的 {@code int}，饱和而非回绕。 */
    private static int clamp(BigInteger value) {
        return value.min(INT_MAX).max(BigInteger.ZERO).intValue();
    }

    /** 等级的下标，从零开始：{@code I} 是 0，{@code IX} 是 8。 */
    private static int level(PortTier tier) {
        return tier.ordinal();
    }
}
