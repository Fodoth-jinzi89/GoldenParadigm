package net.fodoth.skina.goldenparadigm.api.multiblock.port;

import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.energy.IEnergyStorage;

import java.math.BigInteger;

/**
 * 能量端口背后的能量存储。
 *
 * <p>两个上限刻意并不对称。{@link #receiveEnergy} 按端口的传输速率封顶，这样外部线缆给端口供能的
 * 速率由端口等级决定。{@link #extractEnergy} 完全没有速率上限，这种不对称正是关键：
 * 多方块会在一次调用里取走整 tick 的能量开销，并把不足全额的任何情况当作“没有能量”而自我停机。
 * 若两个方向都按 {@code transfer} 封顶（I 级端口是 100 FE），那么任何开销超过该值的配方即使端口已
 * 满也会显得没电。</p>
 *
 * <p>保留插入侧的速率上限，是因为端口的容量表正是据此标定的——端口的作用是限制能量进来的快慢，
 * 而不是限制主人消耗已经到货的那部分有多快。</p>
 */
public class GPPortEnergyStorage implements IEnergyStorage {

    private static final String TAG_ENERGY = "Energy";

    /**
     * 即便 API 只讲 {@code int}，这里也以 {@code BigInteger} 保存。
     *
     * <p>高等级端口远超一个 {@code int}，再往上还超过一个 {@code long}，所以两种宽度都不是安全的
     * 容器：写入时截断会把 MAX 舱室封顶在二十亿 FE，而用 long 也只是把这个同样的问题往后拖三十级。
     * 与 API 的换算在边界处饱和，存储本身则没有天花板。</p>
     */
    private final BigInteger capacity;
    private final BigInteger transfer;
    private Runnable changedHook = () -> {
    };
    private BigInteger energy = BigInteger.ZERO;

    public GPPortEnergyStorage(BigInteger capacity, BigInteger transfer) {
        this.capacity = capacity;
        this.transfer = transfer;
    }

    /**
     * 端口正面暴露的能力视图。
     *
     * <p>端口存储本身始终双向可读写，因为机器与主动模式直接调用它；但对其他模组暴露的
     * {@link IEnergyStorage} 在正面按方向单向开放：输入仓正面只允许送入，输出仓正面只允许取走。
     * 否则线缆（例如 Mekanism 的通用线缆）会把动力仓当成受能端，把网络里的能量分流回来。</p>
     */
    public IEnergyStorage external(boolean output) {
        return new ExternalStorage(!output, output);
    }

    public void setChangedHook(Runnable hook) {
        this.changedHook = hook;
    }

    @Override
    public int receiveEnergy(int toReceive, boolean simulate) {
        if (toReceive <= 0) {
            return 0;
        }
        BigInteger room = this.capacity.subtract(this.energy);
        BigInteger accepted = BigInteger.valueOf(toReceive).min(this.transfer).min(room);
        if (accepted.signum() <= 0) {
            return 0;
        }
        if (!simulate) {
            this.energy = this.energy.add(accepted);
            this.changedHook.run();
        }
        return accepted.intValueExact();
    }

    @Override
    public int extractEnergy(int toExtract, boolean simulate) {
        if (toExtract <= 0) {
            return 0;
        }
        BigInteger taken = BigInteger.valueOf(toExtract).min(this.energy);
        if (taken.signum() <= 0) {
            return 0;
        }
        if (!simulate) {
            this.energy = this.energy.subtract(taken);
            this.changedHook.run();
        }
        return taken.intValue();
    }

    @Override
    public int getEnergyStored() {
        return saturated(this.energy);
    }

    @Override
    public int getMaxEnergyStored() {
        return saturated(this.capacity);
    }

    /** 精确的存储量，供端口自身的显示使用。 */
    public BigInteger storedExact() {
        return this.energy;
    }

    /** 精确的容量，供端口自身的显示使用。 */
    public BigInteger capacityExact() {
        return this.capacity;
    }

    private static int saturated(BigInteger value) {
        return value.min(INT_MAX).max(BigInteger.ZERO).intValue();
    }

    private static final BigInteger INT_MAX = BigInteger.valueOf(Integer.MAX_VALUE);

    @Override
    public boolean canExtract() {
        return true;
    }

    @Override
    public boolean canReceive() {
        return true;
    }

    /** 按方向裁剪过的正面能力视图；内部存储本身不受这些开关限制。 */
    private final class ExternalStorage implements IEnergyStorage {

        private final boolean canReceive;
        private final boolean canExtract;

        private ExternalStorage(boolean canReceive, boolean canExtract) {
            this.canReceive = canReceive;
            this.canExtract = canExtract;
        }

        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            return this.canReceive
                    ? GPPortEnergyStorage.this.receiveEnergy(toReceive, simulate)
                    : 0;
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            return this.canExtract
                    ? GPPortEnergyStorage.this.extractEnergy(toExtract, simulate)
                    : 0;
        }

        @Override
        public int getEnergyStored() {
            return GPPortEnergyStorage.this.getEnergyStored();
        }

        @Override
        public int getMaxEnergyStored() {
            return GPPortEnergyStorage.this.getMaxEnergyStored();
        }

        @Override
        public boolean canExtract() {
            return this.canExtract;
        }

        @Override
        public boolean canReceive() {
            return this.canReceive;
        }
    }

    public void save(CompoundTag tag) {
        // 写成字符串：NBT 最大的整数类型是 long，而这个存储的全部意义就在于内容可能超过它。
        tag.putString(TAG_ENERGY, this.energy.toString());
    }

    public void load(CompoundTag tag) {
        // 截断而不信任：等级可能在两次会话之间变小，比新容量更大的陈旧数值会让进度条显示出
        // 它装不下的量。
        // 现存的三种形态：最初的 int、短暂出现过的 long，以及现在写入的字符串。按这个顺序都接受，
        // 而不是假定存档一定是新的。
        BigInteger stored;
        int type = tag.contains(TAG_ENERGY) ? tag.getTagType(TAG_ENERGY) : 0;
        if (type == 8) {
            try {
                stored = new BigInteger(tag.getString(TAG_ENERGY));
            } catch (NumberFormatException malformed) {
                stored = BigInteger.ZERO;
            }
        } else if (type == 3 || type == 4) {
            stored = BigInteger.valueOf(tag.getLong(TAG_ENERGY));
        } else {
            stored = BigInteger.ZERO;
        }
        this.energy = stored.max(BigInteger.ZERO).min(this.capacity);
    }
}
