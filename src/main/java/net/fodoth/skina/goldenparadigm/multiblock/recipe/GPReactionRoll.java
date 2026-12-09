package net.fodoth.skina.goldenparadigm.multiblock.recipe;

import net.fodoth.skina.goldenparadigm.multiblock.machine.GPMachineBlockEntity;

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
 * Rolls a reaction's chances, once per run and once per entry.
 *
 * <p>The roll is deliberately made here rather than inside the matcher or the delivery code. A run
 * has to consume and produce exactly what was rolled for it: the inputs are drawn at the moment the
 * craft starts, the products are handed over when it finishes, and the GUI previews the products in
 * between. Rolling again at any of those points would let a craft take one set of ingredients and
 * deliver another.</p>
 *
 * <p><b>One roll covers every copy.</b> A run of ten copies rolls each entry once and then consumes
 * or produces ten times the entry's amount, or nothing at all. Rolling per copy instead would turn a
 * {@code 1%} output into "practically one in ten" at a batch of ten, which is the opposite of what a
 * rare drop should feel like.</p>
 *
 * <p><b>Very large runs are settled by expectation instead.</b> Past {@link #EXACT_ROLL_LIMIT}
 * copies, one shared coin flip has a visible cost: a {@code 1%} drop either arrives a hundred times
 * over or does not arrive at all, and which of the two is pure luck. At that size the per-entry
 * amount is what the player is really watching, so the run is settled at the expected quantity
 * instead — the whole units for certain, the leftover fraction on a draw, so the average holds and
 * nothing becomes unreachable. See {@link #settledInputs} and {@link #settledOutputs}.</p>
 */
public final class GPReactionRoll {

    /**
     * Above this many copies a run is settled by expectation rather than by one draw.
     *
     * <p>Chosen so the two behaviours do not fight: below it the granularity of one shared roll is
     * still meaningful (a batch of 64 keeping or losing a rare drop is a decision), above it the
     * quantity dwarfs the coin flip and the player would only see the noise.</p>
     */
    public static final int EXACT_ROLL_LIMIT = 100;

    private GPReactionRoll() {
    }

    /**
     * The inputs a run actually consumes.
     *
     * <p>Only entries that win their roll are kept. The entries that lose it are still required to
     * start the craft — matching is deliberately done against the full list, so a {@code 0} chance
     * entry acts as a catalyst that must be present but is never spent.</p>
     *
     * @return the surviving entries, or {@code null} when nothing survived and there is therefore
     *         nothing to consume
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
     * The outputs a run actually produces, with the losers dropped.
     *
     * <p>Returned as a list rather than filtered into the recipe so the callers can hold it for the
     * whole craft: the delivery at the end and the GUI preview in between must agree.</p>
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
     * The inputs a large run consumes, settled at the expected quantity.
     *
     * <p>Round-trip accounting: the whole units of {@code amount × chance × copies} are always
     * taken, and the leftover fraction is taken on a draw. An ingredient that participates a
     * hundredth of the time therefore still costs something most runs instead of being free until a
     * single unlucky one charges for a whole unit.</p>
     *
     * <p>The returned amounts already include the copies, because settling has to happen on the
     * whole product — deciding a single copy's fraction first and then multiplying would be off by
     * the number of copies. Callers must therefore not scale the result again;
     * {@code GPMachineBlockEntity} records that in {@code rolledByExpectation}.</p>
     *
     * @return the entries to consume, or {@code null} when every entry settles to nothing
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
     * The outputs a large run produces, settled at the expected quantity.
     *
     * <p>The whole units of {@code amount × chance × copies} always come out, and the leftover
     * fraction comes out on a draw. That is what keeps a rare product reachable: an expectation of
     * {@code 0.3} per run yields nothing most runs and one unit about three times in ten, so a
     * player who keeps the machine running is paid the rate the recipe advertises. Rounding the
     * fraction away instead would make such a product impossible no matter how long the machine
     * ran, which is not what a low chance means.</p>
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
     * One entry's quantity across a large run: the whole part for certain, the fraction on a draw.
     *
     * <p>Computed as a single product before it is split, so a long run does not accumulate the
     * error of rounding each copy separately. A probability of one takes the plain product; a
     * probability of zero takes nothing, which is what keeps a {@code 0} chance entry acting as a
     * catalyst rather than a free ingredient.</p>
     *
     * <p>This is deliberately not a stateful carry: the draw is made per run, so the average is
     * right over any number of runs and nothing has to be saved with the machine. A carry held
     * across runs would have to be keyed by recipe and entry, survive reloads, and be pruned when a
     * recipe changes — a great deal of state for a figure the draw already reproduces.</p>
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
        // The fraction is what the run is owed but cannot pay in whole units, so it is paid by
        // chance. Skipping this is exactly the bug that made a sub-unit expectation unreachable.
        if (fraction > 0.0D && random.nextDouble() < fraction) {
            whole++;
        }
        return whole;
    }

    /** The same entry with a different amount, keeping its kind, id, tag and chance. */
    private static GPReactionStack withAmount(GPReactionStack entry, long amount) {
        return new GPReactionStack(entry.kind(), entry.id(), amount, entry.tag(), entry.chance());
    }

    /**
     * Writes a rolled list so a craft that is saved and reloaded still hands over what it rolled.
     *
     * <p>Only the surviving entries are written, which is what carries the roll across the save: the
     * reader rebuilds the list exactly as it was, and nothing is re-rolled on load.</p>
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
        stack.tag().ifPresent(extra -> tag.put("tag", extra));
        return tag;
    }

    /**
     * Reads a rolled list back, or {@code null} for an absent or unreadable one.
     *
     * <p>An empty list is written when every entry lost its roll, so a present-but-empty list must
     * read back as "nothing survives" rather than as "nothing was ever rolled".</p>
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
            stacks.add(new GPReactionStack(kind, id, tag.getLong("amount"),
                    extra == null ? Optional.empty() : Optional.of(extra)));
        }
        return stacks;
    }
}
