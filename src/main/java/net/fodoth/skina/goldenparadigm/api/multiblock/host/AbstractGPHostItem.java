package net.fodoth.skina.goldenparadigm.api.multiblock.host;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 多方块主机的物品，携带方块本身显示不了的结构摘要。
 *
 * <p>首行说明这是什么、内置哪些控件；结构清单藏在 Shift 后面，避免随手一悬停就糊一屏字。
 * 清单是固定文本，不读取结构文件：图纸只描述一次，而 tooltip 在数据包还没加载时也要能显示。</p>
 */
public abstract class AbstractGPHostItem extends BlockItem {

    protected static final String KIND_LABEL = "tooltip.goldenparadigm.chemical_reactor.kind.label";
    protected static final String KIND_VALUE = "tooltip.goldenparadigm.chemical_reactor.kind.value";

    protected static final String CONTROLS_HEADER = "tooltip.goldenparadigm.chemical_reactor.controls";
    protected static final String CONTROLS_LIST = "tooltip.goldenparadigm.chemical_reactor.controls.list";

    protected static final String CIRCUITS_OVERCLOCK = "tooltip.goldenparadigm.chemical_reactor.circuit.overclock";
    protected static final String CIRCUITS_PARALLEL = "tooltip.goldenparadigm.chemical_reactor.circuit.parallel";

    protected static final String SHIFT_PROMPT = "tooltip.goldenparadigm.chemical_reactor.shift";
    protected static final String SHIFT_KEY = "tooltip.goldenparadigm.chemical_reactor.shift.key";
    protected static final String SHIFT_SUFFIX = "tooltip.goldenparadigm.chemical_reactor.shift.suffix";

    protected static final String SIZE_LABEL = "tooltip.goldenparadigm.chemical_reactor.size.label";
    protected static final String SIZE_AXIS = "tooltip.goldenparadigm.chemical_reactor.size.axis";
    protected static final String STRUCT_HEADER = "tooltip.goldenparadigm.chemical_reactor.structure";
    protected static final String TIER_LABEL = "tooltip.goldenparadigm.chemical_reactor.tier.label";
    protected static final String TIER_VALUE = "tooltip.goldenparadigm.chemical_reactor.tier.value";
    protected static final String CONTROLLER_LABEL = "tooltip.goldenparadigm.chemical_reactor.controller.label";
    protected static final String CONTROLLER_VALUE = "tooltip.goldenparadigm.chemical_reactor.controller.value";
    protected static final String COIL_NAME = "block.goldenparadigm.coil_copper";
    protected static final String COIL_VALUE = "tooltip.goldenparadigm.chemical_reactor.coil.value";
    /** 附加方块：高等级形状外面那层装饰外壳。 */
    protected static final String EXTRA_NAME = "tooltip.goldenparadigm.chemical_reactor.extra.value";
    /** 多等级机器的轮播提示。 */
    protected static final String TIER_SCROLL_HINT = "tooltip.goldenparadigm.chemical_reactor.tier.cycle";
    /** {@code ：任意%s}，空格处填本机使用的机壳名。 */
    protected static final String FREE_NOTE = "tooltip.goldenparadigm.chemical_reactor.structure.any";

    protected static final String BOOST = "tooltip.goldenparadigm.chemical_reactor.boost";
    protected static final String HINT = "tooltip.goldenparadigm.chemical_reactor.hint";

    /** 形状的方块尺寸，第一个数是宽，第二个数是深，第三个数是高。 */
    protected int sizeX() {
        return 3;
    }

    protected int sizeY() {
        return 3;
    }

    protected int sizeZ() {
        return 3;
    }

    /** 主机在第几层，按玩家口头说法从下往上数。 */
    protected int controllerLayer() {
        return 2;
    }

    /** 形状校验要求的最少机壳数，与结构扫描保持一致。 */
    protected static final int MIN_SHELLS = 8;

    /** 结构文件需要的线圈数。 */
    protected int coilCount() {
        return 1;
    }

    /** 缩进，让结构块读起来是从属于上一行的。 */
    private static final String INDENT = "    ";

    /** 某个等级的清单；默认由各钩子拼出，单等级机器无需覆写。 */
    protected GPHostItemShape shapeOf(int tier) {
        return new GPHostItemShape(tier, sizeX(), sizeY(), sizeZ(), controllerLayer(),
                coilCount(), MIN_SHELLS, 0, parts());
    }

    /** 这台机器描述的最高等级。 */
    public int tierCount() {
        return 1;
    }

    /** 本机使用的机壳语言键，由构造参数给出。 */
    private final String casingKey;

    /** 供子类组装自己的部件清单时引用同一个机壳名。 */
    protected String casingKey() {
        return this.casingKey;
    }

    private static final String DEFAULT_CASING = "block.goldenparadigm.shell_pe";

    /** 结构清单里按阅读顺序列出的部件。 */
    protected List<GPHostItemPart> parts() {
        return List.of(
                // 方块自己的名字恰好就是结构行要说的内容，不必再写一份“PE 机壳”。
                new GPHostItemPart(MIN_SHELLS, this.casingKey),
                // 按角色列一行，而不是每种方块一行：同一面墙接受该方向的任意端口。
                new GPHostItemPart(0, "tooltip.goldenparadigm.chemical_reactor.part.input_any"),
                new GPHostItemPart(0, "tooltip.goldenparadigm.chemical_reactor.part.output_any"),
                new GPHostItemPart(0, "tooltip.goldenparadigm.chemical_reactor.part.energy_input"));
    }

    protected String kindKey() {
        return KIND_VALUE;
    }

    /** 提示框里「内置控件」那一行；没有批量模式的机器可以换一份不含它的清单。 */
    protected String controlsListKey() {
        return CONTROLS_LIST;
    }

    protected String overclockCircuitKey() {
        return CIRCUITS_OVERCLOCK;
    }

    protected String parallelCircuitKey() {
        return CIRCUITS_PARALLEL;
    }

    /** 是否在提示框里列出超频 / 并行控件；无法超频或固定并行的机器可以关掉这一行。 */
    protected boolean showsCircuitLine() {
        return true;
    }

    /** 是否在提示框里列出双仓升压说明；不接受能源仓的机器可以关掉这一行。 */
    protected boolean showsBoostLine() {
        return true;
    }

    protected AbstractGPHostItem(Block block, Item.Properties properties, String casingKey) {
        super(block, properties);
        this.casingKey = casingKey;
    }

    @Override
    public void appendHoverText(@NotNull ItemStack stack, Item.@NotNull TooltipContext context,
                                @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
        tooltip.add(row(KIND_LABEL, ChatFormatting.WHITE, kindKey(), ChatFormatting.YELLOW));

        tooltip.add(Component.translatable(CONTROLS_HEADER).withStyle(ChatFormatting.WHITE));
        tooltip.add(Component.translatable(controlsListKey()).withStyle(ChatFormatting.YELLOW));

        // 两个控件各用一种颜色：先超频，后并行。
        if (showsCircuitLine()) {
            tooltip.add(Component.translatable(overclockCircuitKey()).withStyle(ChatFormatting.AQUA)
                    .append(Component.literal(" "))
                    .append(Component.translatable(parallelCircuitKey()).withStyle(ChatFormatting.GREEN)));
        }

        if (shiftDown()) {
            addStructure(stack, tooltip);
        } else {
            tooltip.add(Component.translatable(SHIFT_PROMPT).withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.translatable(SHIFT_KEY).withStyle(ChatFormatting.WHITE))
                    .append(Component.translatable(SHIFT_SUFFIX).withStyle(ChatFormatting.DARK_GRAY)));
        }
    }

    /** Shift 只在客户端存在，tooltip 本身也是客户端概念，所以这里要判断一次。 */
    private static boolean shiftDown() {
        return FMLEnvironment.dist.isClient()
                && Screen.hasShiftDown();
    }

    private void addStructure(ItemStack stack, List<Component> tooltip) {
        GPHostItemShape shape = shapeOf(previewTier(stack, tierCount()));
        tooltip.add(sizeLine(shape));
        tooltip.add(Component.translatable(STRUCT_HEADER).withStyle(ChatFormatting.WHITE));
        // 等级紧挨着控制器行，两行读作一块：一行说是什么，一行说放哪里。
        tooltip.add(tierLine(shape));
        tooltip.add(controllerLine(shape));
        if (shape.coils() > 0) {
            tooltip.add(coilLine(shape));
        }
        if (shape.extra() > 0) {
            tooltip.add(extraLine(shape));
        }

        for (GPHostItemPart part : shape.parts()) {
            tooltip.add(partLine(part, this.casingKey));
        }
        if (showsBoostLine()) {
            tooltip.add(Component.translatable(BOOST).withStyle(ChatFormatting.BLUE));
        }
        tooltip.add(Component.translatable(HINT).withStyle(ChatFormatting.GREEN));

        if (tierCount() > 1) {
            tooltip.add(Component.translatable(TIER_SCROLL_HINT).withStyle(ChatFormatting.AQUA));
        }
    }

    /** {@code 204 附加方块}，配色与线圈行一致。 */
    private Component extraLine(GPHostItemShape shape) {
        return Component.literal(INDENT + shape.extra()).withStyle(ChatFormatting.GOLD)
                .append(Component.literal(" "))
                .append(Component.translatable(EXTRA_NAME).withStyle(ChatFormatting.WHITE));
    }

    /** {@code 等级 1}，浅蓝色。 */
    private Component tierLine(GPHostItemShape shape) {
        return Component.literal(INDENT)
                .append(Component.translatable(TIER_LABEL).withStyle(ChatFormatting.WHITE))
                .append(Component.literal(" "))
                .append(Component.translatable(TIER_VALUE, String.valueOf(shape.tier()))
                        .withStyle(ChatFormatting.AQUA));
    }

    /** {@code 1 铜线圈：顶层中央}。 */
    private Component coilLine(GPHostItemShape shape) {
        return Component.literal(INDENT + shape.coils()).withStyle(ChatFormatting.GOLD)
                .append(Component.literal(" "))
                .append(Component.translatable(COIL_NAME).withStyle(ChatFormatting.WHITE))
                .append(Component.translatable(COIL_VALUE).withStyle(ChatFormatting.DARK_GRAY));
    }

    /** {@code 大小：3×3×3（L×W×H）}。 */
    private Component sizeLine(GPHostItemShape shape) {
        ChatFormatting value = ChatFormatting.GOLD;
        ChatFormatting dim = ChatFormatting.DARK_GRAY;

        MutableComponent line = Component.translatable(SIZE_LABEL).withStyle(ChatFormatting.WHITE)
                .append(Component.literal(String.valueOf(shape.sizeX())).withStyle(value))
                .append(Component.translatable(SIZE_AXIS).withStyle(dim))
                .append(Component.literal(String.valueOf(shape.sizeY())).withStyle(value))
                .append(Component.translatable(SIZE_AXIS).withStyle(dim))
                .append(Component.literal(String.valueOf(shape.sizeZ())).withStyle(value))
                .append(Component.literal(" (").withStyle(dim));
        line.append(Component.literal("L").withStyle(value))
                .append(Component.translatable(SIZE_AXIS).withStyle(dim))
                .append(Component.literal("W").withStyle(value))
                .append(Component.translatable(SIZE_AXIS).withStyle(dim))
                .append(Component.literal("H").withStyle(value))
                .append(Component.literal(")").withStyle(dim));
        return line;
    }

    private Component controllerLine(GPHostItemShape shape) {
        return Component.literal(INDENT)
                .append(Component.translatable(CONTROLLER_LABEL).withStyle(ChatFormatting.WHITE))
                .append(Component.translatable(CONTROLLER_VALUE,
                                String.valueOf(shape.controller()))
                        .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component partLine(GPHostItemPart part, String casingKey) {
        Component line = Component.literal(INDENT + part.minimum() + "+").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(" "))
                .append(Component.translatable(part.nameKey()).withStyle(ChatFormatting.WHITE));
        if (part.minimum() == 0) {
            // 只有端口可以拿机壳顶替，机壳那行不加这个注。
            line = line.copy()
                    .append(Component.translatable(FREE_NOTE,
                                    Component.translatable(casingKey))
                            .withStyle(ChatFormatting.DARK_GRAY));
        }
        return line;
    }

    @SuppressWarnings("SameParameterValue")
    private static Component row(String labelKey, ChatFormatting labelStyle,
                                 String valueKey, ChatFormatting valueStyle) {
        return Component.translatable(labelKey).withStyle(labelStyle)
                .append(Component.translatable(valueKey).withStyle(valueStyle));
    }

    /** 每个等级在轮播中停留多久。 */
    private static final long CYCLE_MS = 2_000L;

    @Nullable
    private static ItemStack previewOwner;

    private static int previewTier = 1;

    private static long previewShownAt;

    /** 悬停中的 tooltip 当前该描述的等级；停留时间到了就推进一格。 */
    private static int previewTier(ItemStack stack, int tierCount) {
        if (tierCount <= 1) {
            return 1;
        }
        long now = System.currentTimeMillis();
        if (!samePreviewItem(previewOwner, stack)) {
            previewOwner = stack.copyWithCount(1);
            previewTier = 1;
            previewShownAt = now;
            return 1;
        }
        long elapsed = now - previewShownAt;
        if (elapsed >= CYCLE_MS) {
            long steps = elapsed / CYCLE_MS;
            previewShownAt += steps * CYCLE_MS;
            previewTier = (int) ((previewTier - 1 + steps) % tierCount) + 1;
        }
        return Math.clamp(tierCount, 1, previewTier);
    }

    private static boolean samePreviewItem(@Nullable ItemStack left, ItemStack right) {
        return left != null && !left.isEmpty() && ItemStack.isSameItem(left, right);
    }
}
