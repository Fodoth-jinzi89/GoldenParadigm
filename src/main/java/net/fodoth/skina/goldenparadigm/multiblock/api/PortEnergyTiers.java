package net.fodoth.skina.goldenparadigm.multiblock.api;

import java.math.BigInteger;

/**
 * 端口能耗/吞吐表。
 *
 * <p>只在等级上做几何增长：I 级 64 FE/t，每升一级乘四；容量始终是速率的 20 tick。
 * 输出仓（动力仓）的速率与容量都是输入仓的一半。</p>
 */
public final class PortEnergyTiers {

    private static final BigInteger STEP = BigInteger.valueOf(4);
    private static final int CAPACITY_IN_TICKS = 20;
    private static final BigInteger BASE_TRANSFER = BigInteger.valueOf(64);
    private static final BigInteger INT_MAX = BigInteger.valueOf(Integer.MAX_VALUE);

    private PortEnergyTiers() {
    }

    public static int transfer(PortTier tier) {
        return clamp(transferExact(tier.level()));
    }

    public static BigInteger transferExact(int level) {
        return BASE_TRANSFER.multiply(STEP.pow(Math.max(0, level - 1)));
    }

    public static int capacity(PortTier tier) {
        return capacity(tier.level());
    }

    public static int capacity(int level) {
        return clamp(capacityExact(level));
    }

    public static BigInteger capacityExact(int level) {
        return transferExact(level).multiply(BigInteger.valueOf(CAPACITY_IN_TICKS));
    }

    public static int outputTransfer(PortTier tier) {
        return clamp(outputTransferExact(tier.level()));
    }

    public static BigInteger outputTransferExact(int level) {
        return halve(transferExact(level));
    }

    public static int outputCapacity(PortTier tier) {
        return clamp(outputCapacityExact(tier.level()));
    }

    public static BigInteger outputCapacityExact(int level) {
        return halve(capacityExact(level));
    }

    private static BigInteger halve(BigInteger value) {
        BigInteger half = value.shiftRight(1);
        return half.signum() <= 0 ? BigInteger.ONE : half;
    }

    private static int clamp(BigInteger value) {
        return value.min(INT_MAX).max(BigInteger.ZERO).intValue();
    }
}
