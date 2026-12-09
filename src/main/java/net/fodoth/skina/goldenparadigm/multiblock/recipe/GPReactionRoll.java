package net.fodoth.skina.goldenparadigm.multiblock.recipe;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 掷一次反应的运气：每次运行掷一次，每个条目各一次。
 *
 * <p>掷点刻意放在这里，而不是放进匹配器或投放代码。一次运行消耗与产出的必须正好是它掷到的那些：
 * 合成开始时抽取输入，结束时交付产物，其间 GUI 还要预览产物。在任一环节重掷，都会让同一次合成
 * 扣掉一套原料却交出另一套。</p>
 *
 * <p><b>一次掷点覆盖所有份数。</b>一份十连的运行对每个条目只掷一次，然后消耗或产出该条目数量的
 * 十倍，或者什么都没有。改为每份各掷一次，对性能的消耗比较大。</p>
 *
 * <p><b>超大运行改用期望值结算。</b>超过 {@link #EXACT_ROLL_LIMIT} 份后，共用一次抛硬币会有
 * 可见的代价：{@code 1%} 的掉落要么一下子来一百次，要么一次都不来，来不来全凭运气。到了这个量级，
 * 玩家真正盯着的是每个条目的数量，所以运行改为按期望量结算——整数部分必定给出，剩余小数让它抽一次，
 * 这样均值成立，也没有任何东西变得不可企及。见 {@link #settledInputs} 与 {@link #settledOutputs}。</p>
 */
public final class GPReactionRoll {

    /**
     * 超过这个份数，运行就按期望值结算，而不是靠一次掷点。
     *
     * <p>取值是为了让两种行为不相冲突：低于它时，一次共用掷点的粒度仍有意义（64 份的批次保住还是
     * 丢掉一个稀有掉落，是个决定）；高于它时，数量远大于抛硬币的影响，玩家只会看到噪声。</p>
     */
    public static final int EXACT_ROLL_LIMIT = 100;

    private GPReactionRoll() {
    }

    /**
     * 一次运行实际消耗的输入。
     *
     * <p>只保留掷点通过的条目。没通过的条目仍是开局所需——匹配刻意对着完整列表做，所以
     * {@code 0} 概率的条目相当于必须存在但永远不会被消耗的催化剂。</p>
     *
     * @return 幸存的条目；一个都没幸存、因而无物可扣时返回 {@code null}
     */
    @Nullable
    public static List<GPReactionStack> consumed(List<GPReactionStack> inputs, RandomSource random) {
        List<GPReactionStack> kept = new ArrayList<>(inputs.size());
        for (GPReactionStack entry : inputs) {
            if (entry.joins(random.nextDouble())) {
                kept.add(entry);
            }
        }
        return kept.isEmpty() ? null : kept;
    }

    /**
     * 一次运行实际产出的输出，落空的条目已剔除。
     *
     * <p>以列表返回而不写回配方，是为了让调用方能在整个合成期间持有它：末尾的交付与中间的 GUI
     * 预览必须一致。</p>
     */
    public static List<GPReactionStack> produced(List<GPReactionStack> outputs, RandomSource random) {
        List<GPReactionStack> kept = new ArrayList<>(outputs.size());
        for (GPReactionStack entry : outputs) {
            if (entry.joins(random.nextDouble())) {
                kept.add(entry);
            }
        }
        return kept;
    }

    /**
     * 大规模运行消耗的输入，按期望量结算。
     *
     * <p>往返记账：{@code 数量 × 概率 × 份数} 的整数部分总是被扣走，剩余小数则抽一次。于是只参与
     * 百分之一时间的原料，在多数运行里仍要付出一点代价，而不是一直免费、直到某次倒霉被整份收费。</p>
     *
     * <p>返回的数量已经含了份数，因为结算必须在整个乘积上做——先定单份的小数再乘，会差出份数倍。
     * 因此调用方不得再次缩放结果；{@code GPMachineBlockEntity} 把这一点记在
     * {@code rolledByExpectation} 里。</p>
     *
     * @return 要消耗的条目；全部条目都结算为零时返回 {@code null}
     */
    @Nullable
    public static List<GPReactionStack> settledInputs(List<GPReactionStack> inputs, int copies,
                                                      RandomSource random) {
        List<GPReactionStack> kept = new ArrayList<>(inputs.size());
        for (GPReactionStack entry : inputs) {
            long amount = settledAmount(entry.amount(), entry.chance(), copies, random);
            if (amount > 0) {
                kept.add(withAmount(entry, amount));
            }
        }
        return kept.isEmpty() ? null : kept;
    }

    /**
     * 大规模运行产出的输出，按期望量结算。
     *
     * <p>{@code 数量 × 概率 × 份数} 的整数部分必定产出，剩余小数抽一次。这正是稀有产物仍可获得的
     * 原因：每次运行期望 {@code 0.3} 时，多数运行不出，十次里约三次出一份，于是持续开机的玩家拿到的
     * 就是配方标称的速率。若把小数部分四舍五入掉，这种产物无论机器开多久都不可能获得，那并不是低概率
     * 的含义。</p>
     */
    public static List<GPReactionStack> settledOutputs(List<GPReactionStack> outputs, int copies,
                                                       RandomSource random) {
        List<GPReactionStack> kept = new ArrayList<>(outputs.size());
        for (GPReactionStack entry : outputs) {
            long amount = settledAmount(entry.amount(), entry.chance(), copies, random);
            if (amount > 0) {
                kept.add(withAmount(entry, amount));
            }
        }
        return kept;
    }

    /**
     * 单个条目在一次大规模运行中的数量：整数部分必定给出，小数部分抽一次。
     *
     * <p>先算成一个乘积再拆分，长运行便不会累积逐份取整的误差。概率为一取普通乘积；概率为零取零，
     * 这正是让 {@code 0} 概率条目充当催化剂而不是免费原料的原因。</p>
     *
     * <p>刻意不做有状态的进位：抽点按次进行，所以任意次运行的均值都对，也没有什么要随机器存档。
     * 跨运行保留进位就得按配方与条目建键、熬过重载、还要在配方变化时清理——为一个人家抽点本来就能
     * 复现的数字，付出太多状态。</p>
     */
    private static long settledAmount(long amount, double chance, int copies, RandomSource random) {
        if (chance <= 0.0D) {
            return 0L;
        }
        if (chance >= 1.0D) {
            return amount * copies;
        }
        double expected = (double) amount * chance * copies;
        long whole = (long) Math.floor(expected);
        double fraction = expected - whole;
        // 小数部分是这次运行该得却付不出整份的部分，于是按概率支付。跳过它，正是让不足一份的期望
        // 永远无法获得的那个 bug。
        if (fraction > 0.0D && random.nextDouble() < fraction) {
            whole++;
        }
        return whole;
    }

    /** 同一类型、id、tag 与概率，只换数量的条目。 */
    private static GPReactionStack withAmount(GPReactionStack entry, long amount) {
        return new GPReactionStack(entry.kind(), entry.id(), amount, entry.tag(), entry.chance());
    }

    /**
     * 写出掷过点的列表，使存档后重载的合成仍交付它当初掷到的东西。
     *
     * <p>只写幸存条目，这正是把掷点结果带过存档的方式：读取方按原样重建列表，加载时不再重掷。</p>
     */
    public static void write(CompoundTag parent, String key, @Nullable List<GPReactionStack> stacks) {
        if (stacks == null) {
            return;
        }
        ListTag list = new ListTag();
        for (GPReactionStack stack : stacks) {
            list.add(writeOne(stack));
        }
        parent.put(key, list);
    }

    private static CompoundTag writeOne(GPReactionStack stack) {
        CompoundTag tag = new CompoundTag();
        tag.putString("kind", stack.kind().name());
        tag.putString("id", stack.id().toString());
        tag.putLong("amount", stack.amount());
        CompoundTag extra = stack.tag();
        if (extra != null) {
            tag.put("tag", extra);
        }
        return tag;
    }

    /**
     * 读回掷过点的列表；缺失或不可读时返回 {@code null}。
     *
     * <p>所有条目都落空时会写出一个空列表，所以“存在但为空”必须读成“什么都没幸存”，
     * 而不是“从未掷过”。</p>
     */
    @Nullable
    public static List<GPReactionStack> read(CompoundTag parent, String key) {
        if (!parent.contains(key, Tag.TAG_LIST)) {
            return null;
        }
        ListTag list = parent.getList(key, Tag.TAG_COMPOUND);
        List<GPReactionStack> stacks = new ArrayList<>(list.size());
        for (int index = 0; index < list.size(); index++) {
            CompoundTag tag = list.getCompound(index);
            GPReactionStack.Kind kind;
            try {
                kind = GPReactionStack.Kind.valueOf(tag.getString("kind"));
            } catch (IllegalArgumentException unknown) {
                continue;
            }
            ResourceLocation id = ResourceLocation.tryParse(tag.getString("id"));
            if (id == null) {
                continue;
            }
            CompoundTag extra = tag.contains("tag", Tag.TAG_COMPOUND) ? tag.getCompound("tag") : null;
            stacks.add(new GPReactionStack(kind, id, tag.getLong("amount"), extra));
        }
        return stacks;
    }
}
