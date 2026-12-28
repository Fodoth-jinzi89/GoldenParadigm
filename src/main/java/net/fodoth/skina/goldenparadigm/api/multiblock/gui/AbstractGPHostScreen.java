package net.fodoth.skina.goldenparadigm.api.multiblock.gui;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeProductLine;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPButtonSprite;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPEchoFieldKind;

import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPMarquee;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPScrollRail;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPSidePane;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPStackCell;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPButton;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPEchoField;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.GPEnergyTrough;

import net.fodoth.skina.goldenparadigm.api.multiblock.host.AbstractGPHostMenu;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.GPHostStructureProblem;
import net.fodoth.skina.goldenparadigm.api.util.GPEnergyFormat;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeLocks;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeProduct;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.api.multiblock.host.GPHostStatus;
import net.fodoth.skina.goldenparadigm.api.util.GPDurationFormat;
import net.fodoth.skina.goldenparadigm.api.util.GPNumberInputFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * 多方块主机窗口的通用模板。
 *
 * <p>主体控件都从 {@code gt_multiblock_machine} 图集绘制：面板占据
 * {@code (0, 0)..(210, 178)}，贴图位于其下；右侧栏另用 {@code cc_1.png}。
 * 贴图保留透明内边距，使它们的格与所属控件对齐，因此图标总是按完整格尺寸绘制，
 * 而不是按可见像素边界。</p>
 *
 * <p>按钮的外观由两份互相独立的状态驱动。格背景跟随鼠标是否按下，
 * 其上的图标跟随按钮所切换的机器状态（对刷新与拆除按钮则是它们自身的瞬时或待确认状态）。</p>
 *
 * <p>具体机器只替换面板图、侧栏图标与上限文案；布局与交互全部留在这里。</p>
 *
 * <p>本类位于 API 层，不点名任何实现包：物品图标、网络数据包与要素名称这三处外部依赖
 * 都改成可覆写的方法，由实现侧的窗口提供。因此新增一台机器只需继承并覆写所需的那几处，
 * 而不必修改这里。</p>
 */
public abstract class AbstractGPHostScreen extends AbstractContainerScreen<AbstractGPHostMenu> {

    /** 本模组的命名空间；写成常量，使本类不必依赖入口类。 */
    private static final String NAMESPACE = "goldenparadigm";

    /**
     * 本窗口绘制所用的面板图集。
     *
     * <p>做成方法而不是常量，使第二种机器可以替换自己的美术资源，而不必复制下面那上千行布局：
     * 每个坐标都相同，只有像素不同。</p>
     */
    protected ResourceLocation texture() {
        return ResourceLocation.fromNamespaceAndPath(
                NAMESPACE, "textures/gui/gt_multiblock_machine.png");
    }

    // ---- 外部依赖的钩子 ----
    //
    // 下面这一组方法是本类与实现层之间唯一的接缝：物品图标、网络数据包与要素名称都不在
    // API 层能点名，因此都做成可覆写的方法，由实现侧的窗口按自己的机器回答。
    // 默认实现要么是空栈、要么什么都不发，使一个什么都不覆写的窗口仍然能正常显示与关闭。

    /** 机器名的最大长度，与原版铁砧自身的上限一致。 */
    protected int nameLimit() {
        return 50;
    }

    /**
     * 把新名称发给服务端。
     *
     * <p>默认什么都不做。实现侧在这里发送自己的改名数据包。</p>
     *
     * @param pos  机器位置，本侧没有方块实体时为 {@code null}
     * @param name 玩家输入的完整名称
     */
    protected void sendMachineName(@Nullable BlockPos pos, @NotNull String name) {
    }

    /**
     * 把新的超频上限发给服务端。
     *
     * @param pos   机器位置，本侧没有方块实体时为 {@code null}
     * @param value 已钳制过的上限，{@code -1} 表示自动
     */
    protected void sendMachineOverclock(@Nullable BlockPos pos, int value) {
    }

    /**
     * 把新的并行上限发给服务端。
     *
     * @param pos   机器位置，本侧没有方块实体时为 {@code null}
     * @param value 已钳制过的上限，{@code 0} 表示无上限
     */
    protected void sendMachineParallel(@Nullable BlockPos pos, int value) {
    }

    /**
     * 在世界中高亮一个方块位置。
     *
     * <p>默认什么都不做，由实现侧接入客户端渲染；api 层不点名任何实现包。</p>
     *
     * @param pos 要突出的方块绝对坐标
     */
    protected void highlightStructureBlock(@NotNull BlockPos pos) {
    }

    /**
     * 要素条目的显示名。
     *
     * <p>默认返回 {@code null}，此时调用方退回原始要素标签——这在没有安装提供要素的模组时
     * 至少不含歧义。要素的类名不在 API 层，因此由实现侧覆写。</p>
     *
     * @param tag 要素标签
     * @return 翻译后的名称，无法解析时为 {@code null}
     */
    @Nullable
    protected Component essentiaDisplayName(@NotNull String tag) {
        return null;
    }


    private static final int PANEL_WIDTH = 210;
    private static final int PANEL_HEIGHT = 178;

    private static final int TITLE_X = 15;
    private static final int TITLE_Y = 16;
    private static final int TITLE_WIDTH = 179;

    /** 状态行紧贴标题下方，左边距相同。 */
    private static final int STATUS_Y = 27;
    private static final int STATUS_HEIGHT = 9;

    /**
     * 输出列表占据状态行与玩家背包之间的空档带。
     *
     * <p>其宽度在能量槽之前截止，因此两者从不重叠。</p>
     */
    private static final int LIST_X = 15;
    private static final int LIST_Y = 38;
    /**
     * 输出带又宽又矮：宽度为旧宽度的 140%，高度为其三分之二。
     *
     * <p>多出的宽度伸过了能量槽的起始位置，这没关系，因为能量槽远在它下方——
     * 输出带这么浅之后两者已不再共用一行。</p>
     */
    private static final int LIST_WIDTH = 178;
    private static final int LIST_HEIGHT = 32;
    private static final int ROW_HEIGHT = 16;
    private static final int SLOT_SIZE = 16;

    /** 输出列表的滚动轨：一条与列表右缘齐平的裸轨道。 */
    private static final int LIST_RAIL_WIDTH = 2;
    private static final int LIST_RAIL_MIN_MARKER = 8;
    private static final GPScrollRail LIST_RAIL = GPScrollRail.plain(
            LIST_X + LIST_WIDTH - 3, LIST_Y, LIST_RAIL_WIDTH, LIST_HEIGHT,
            0xFF373737, 0xFFC6C6C6, LIST_RAIL_MIN_MARKER);
    /** 次要行画得更小，使两行能并排放在 16 px 的槽旁。 */
    private static final float ROW_TEXT_SCALE = 0.7F;
    private static final int NAME_COLOUR = 0xFFAA00;
    private static final int RATE_COLOUR = 0xAAAAAA;

    private static final int ENERGY_X = 141;
    private static final int ENERGY_Y = 80;
    /** 能量槽的完整宽度，按图集布局：4 + 19 个 3 px 的格。 */
    private static final int ENERGY_WIDTH = 61;
    private static final int ENERGY_HEIGHT = GPEnergyTrough.HEIGHT;
    private static final int ENERGY_SPRITE_U = 80;
    private static final int ENERGY_SPRITE_V = 178;

    private static final int ADDON_X = 8;
    private static final int ADDON_Y = 79;
    private static final int ADDON_WIDTH = 18;
    private static final int ADDON_HEIGHT = 13;
    private static final int ADDON_STEP = 18;
    private static final int ADDON_COUNT = 4;
    private static final int ADDON_SPRITE_U = 44;
    private static final int ADDON_SPRITE_PRESSED_U = 62;
    private static final int ADDON_SPRITE_V = 178;
    private static final int ADDON_ICON_V_LOCK = 191;
    private static final int ADDON_ICON_V_DESTROY = 204;
    private static final int ADDON_ICON_V_BATCH = 217;
    /**
     * 隔离图标位于批次那一对图标正下方的贴图行。
     *
     * <p>每个图标是 13 px 高的格，各行相距 13（191、204、217、230），
     * 因此下一个格从 230 开始，即使它的图案只占据该格的中部。
     * 若改用图案自身的首行，图标会紧贴按钮上缘，而其他每个图标都是居中的。</p>
     */
    private static final int ADDON_ICON_V_ISOLATE = 230;
    /** 两种状态复用与其他按钮相同的两列贴图。 */
    private static final int ADDON_ICON_U_ISOLATE_OFF = ADDON_SPRITE_U;
    private static final int ADDON_ICON_U_ISOLATE_ON = ADDON_SPRITE_PRESSED_U;

    private static final int SIDE_X = 177;
    private static final int SIDE_WIDTH = 22;
    private static final int SIDE_HEIGHT = 11;
    private static final int SIDE_REFRESH_Y = 95;
    private static final int SIDE_RUNNING_Y = 109;
    private static final int SIDE_DISMANTLE_Y = 123;
    private static final int SIDE_SPRITE_U = 0;
    private static final int SIDE_SPRITE_PRESSED_U = 22;
    private static final int SIDE_SPRITE_V = 178;
    private static final int SIDE_ICON_V_REFRESH = 189;
    private static final int SIDE_ICON_V_RUNNING = 200;
    private static final int SIDE_ICON_V_DISMANTLE = 211;

    /**
     * 侧栏，画在机器面板之外、其右上角处。
     *
     * <p>一张贴图包含两种状态：折叠标签是左上 22 x 26 的部分，展开面板是紧随其下的
     * 62 x 41 区块。因此展开是逐步露出同一张图的更多部分，而不是换图，
     * 参考面板的行为也是如此——折叠标签与展开面板的角完全对齐。</p>
     */
    private static final ResourceLocation SIDEBAR_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(NAMESPACE, "textures/gui/cc_1.png");
    /** 原点：与面板右缘、顶部齐平。绝不与面板本身重叠。 */
    private static final int SIDEBAR_X = PANEL_WIDTH;
    private static final int SIDEBAR_Y = 0;
    /** 展开图案在图集中的位置。 */
    private static final int SIDEBAR_EXPANDED_V = 26;
    /**
     * 控制电路图标在侧栏内的位置。
     *
     * <p>当前图案没有画出自己的槽，因此这些是边框为它留出的位置：折叠标签把图标放在小方块的
     * 上半部，展开面板放在标题条上方那条宽带上。两种状态各有偏移，
     * 因为它们到侧栏角的距离不同，而侧栏是自该角逐步现出的。</p>
     */
    private static final int SIDEBAR_SLOT_COLLAPSED_X = 1;
    private static final int SIDEBAR_SLOT_COLLAPSED_Y = 5;
    private static final int SIDEBAR_SLOT_EXPANDED_X = 4;
    private static final int SIDEBAR_SLOT_EXPANDED_Y = 6;
    private static final int SIDEBAR_SLOT_SIZE = 16;

    /**
     * 图标旁的读数，右对齐其左侧并左对齐排布。
     *
     * <p>文本从图标右缘外两像素处开始，使两者不相碰；首行略微下移，
     * 与图标的上半部齐平，而不是贴着它的顶端。</p>
     */
    private static final int SIDEBAR_TEXT_X = SIDEBAR_SLOT_EXPANDED_X + SIDEBAR_SLOT_SIZE + 2;
    private static final int SIDEBAR_TEXT_Y = SIDEBAR_SLOT_EXPANDED_Y + 1;
    /* 两行止于图案的输入带之上，该带从 {@link #SIDEBAR_FIELD_Y} 开始。 */
    /** {@link #SIDEBAR_TEXT_SCALE} 下的行距：字体高九个单位，因此十个刚好让开。 */
    private static final int SIDEBAR_TEXT_LINE_HEIGHT = 10;
    /** 比列表行更小：侧栏只是旁注，而这里要挤在图标旁。 */
    private static final float SIDEBAR_TEXT_SCALE = 0.65F;
    /** 深灰色，与面板自己的说明文字一致。 */
    private static final int SIDEBAR_TEXT_COLOUR = 0x404040;
    /** 本侧栏描述的电路，与物品上的写法一致。 */
    private static final String SIDEBAR_OVERCLOCK_RATIO = "4/2";

    /** 两个侧栏折叠标签之间的垂直间距。 */
    private static final int SIDEBAR_STACK_STEP = GPSidePane.SIDEBAR_MIN_HEIGHT + 2;
    /** 并行侧栏上移这么多，使两个标签读作同一列。 */
    private static final int PARALLEL_PANE_OFFSET_Y = -2;

    /**
     * 上限输入框，由图案的第三条带绘制。
     *
     * <p>贴图中的黑条就是输入框本身，因此这里不画边框：框被放在其中且不带边框，
     * 与端口窗口自己的输入框完全一致。</p>
     */
    private static final int SIDEBAR_FIELD_X = 5;
    private static final int SIDEBAR_FIELD_Y = 25;
    /** 恰为图案的黑条：展开区块的 x 5..54、y 51..59。 */
    private static final int SIDEBAR_FIELD_WIDTH = 50;
    private static final int SIDEBAR_FIELD_HEIGHT = 9;
    private static final int SIDEBAR_FIELD_TEXT_COLOUR = 0xFFFFFF;
    /** 与端口窗口一致：不是正在编辑的那个框时更暗。 */
    private static final int SIDEBAR_FIELD_INACTIVE_COLOUR = 0x8A8A8A;
    /** 允许的最长文本；足够容纳带分组分隔符的完整 {@code int}。 */
    private static final int SIDEBAR_FIELD_LIMIT = 15;

    private static final int SIDE_REFRESH = 0;
    private static final int SIDE_RUNNING = 1;
    private static final int SIDE_DISMANTLE = 2;
    private static final int SIDE_COUNT = 3;

    /** 四个附加开关，排成一行。 */
    private static final GPButtonSprite ADDON_PLATE =
            new GPButtonSprite(ADDON_SPRITE_U, ADDON_SPRITE_V,
                    ADDON_WIDTH, ADDON_HEIGHT, ADDON_SPRITE_PRESSED_U);
    /** 三个侧面开关，形状与附加开关不同。 */
    private static final GPButtonSprite SIDE_PLATE =
            new GPButtonSprite(SIDE_SPRITE_U, SIDE_SPRITE_V,
                    SIDE_WIDTH, SIDE_HEIGHT, SIDE_SPRITE_PRESSED_U);

    /** 本窗口实际拥有的附加按钮；按模块在 {@link #modules()} 中的顺序自动向左收拢排列。 */
    private final Map<GPHostModule, GPButton> addonButtons = new LinkedHashMap<>();
    private final boolean[] addonHeld = new boolean[GPHostModule.values().length];
    /** 固定的三个侧面开关：刷新、运行、拆除。 */
    private final GPButton[] sideButtons = new GPButton[SIDE_COUNT];
    private final boolean[] sideHeld = new boolean[SIDE_COUNT];

    /** 重命名输入框，画在标题条上。 */
    private EditBox nameField;

    /** 拆除按钮需要点击两次；第一次只是让图标进入待确认。 */
    private boolean dismantleArmed;

    /** 超频侧栏在上，并行侧栏在下。 */
    private final GPSidePane overclockPane = new GPSidePane();
    private final GPSidePane parallelPane = new GPSidePane();
    /** 本窗口实际显示的侧栏；固定并行 / 无法超频的机器两个都不显示。 */
    private List<GPSidePane> activePanes = List.of();

    /**
     * 本窗口拥有哪些控制模块。
     *
     * <p>默认拥有全部：四个附加按钮与两个侧栏。机器窗口按需覆写，缺少的模块不会绘制也不会占位。</p>
     */
    protected List<GPHostModule> modules() {
        return List.of(GPHostModule.values());
    }

    /** 产物列表的滚动目标与其缓动值，均以行为单位。 */
    private double scrollTarget;
    private double scrollCurrent;

    protected AbstractGPHostScreen(AbstractGPHostMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = PANEL_WIDTH;
        this.imageHeight = PANEL_HEIGHT;
        buildSwitches();
    }

    /**
     * 为每个开关挂上措辞。
     *
     * <p>每个窗口构建一次：语句读的是本窗口的菜单，而供应器让它们在机器状态变化时保持最新，
     * 无需重建任何东西。</p>
     */
    private void buildSwitches() {
        int addonIndex = 0;
        for (GPHostModule module : modules()) {
            if (!module.isAddonButton()) {
                continue;
            }
            GPButton button = new GPButton(ADDON_PLATE, ADDON_PLATE,
                    ADDON_X + addonIndex * ADDON_STEP, ADDON_Y);
            this.addonButtons.put(module,
                    button.withTooltip(() -> List.of(addonTooltip(module))));
            addonIndex++;
        }

        this.sideButtons[SIDE_REFRESH] =
                new GPButton(SIDE_PLATE, SIDE_PLATE, SIDE_X, SIDE_REFRESH_Y)
                        .withTooltip(() -> List.of(Component.translatable(
                                "gui.goldenparadigm.chemical_reactor.refresh")));
        this.sideButtons[SIDE_RUNNING] =
                new GPButton(SIDE_PLATE, SIDE_PLATE, SIDE_X, SIDE_RUNNING_Y)
                        .withTooltip(() -> List.of(Component.translatable(this.menu.isRunning()
                                ? "gui.goldenparadigm.chemical_reactor.running.on"
                                : "gui.goldenparadigm.chemical_reactor.running.off")));
        this.sideButtons[SIDE_DISMANTLE] =
                new GPButton(SIDE_PLATE, SIDE_PLATE, SIDE_X, SIDE_DISMANTLE_Y)
                        .withTooltip(() -> List.of(Component.translatable(this.dismantleArmed
                                ? "gui.goldenparadigm.chemical_reactor.dismantle.confirm"
                                : "gui.goldenparadigm.chemical_reactor.dismantle")));
    }

    private Component addonTooltip(GPHostModule module) {
        return switch (module) {
            case LOCK_RECIPE -> this.lockTooltip();
            case VOID_OUTPUT -> Component.translatable(this.menu.isVoidOutput()
                    ? "gui.goldenparadigm.chemical_reactor.void.on"
                    : "gui.goldenparadigm.chemical_reactor.void.off");
            case BATCH_MODE -> Component.translatable(this.menu.isBatchMode()
                    ? "gui.goldenparadigm.chemical_reactor.batch.on"
                    : "gui.goldenparadigm.chemical_reactor.batch.off");
            case ISOLATE_INPUT -> Component.translatable(this.menu.isIsolateInput()
                    ? "gui.goldenparadigm.chemical_reactor.isolate.on"
                    : "gui.goldenparadigm.chemical_reactor.isolate.off");
            default -> Component.empty();
        };
    }

    @Override
    protected void init() {
        super.init();
        this.nameField = new EditBox(this.font, this.leftPos + TITLE_X, this.topPos + TITLE_Y,
                TITLE_WIDTH, this.font.lineHeight, Component.translatable("gui.goldenparadigm.chemical_reactor.name"));
        this.nameField.setMaxLength(nameLimit());
        this.nameField.setBordered(false);
        this.nameField.setTextColor(0xFFFFFF);
        this.nameField.setTextColorUneditable(0x8A8A8A);
        this.nameField.setValue(this.menu.getDisplayName().getString());
        addRenderableWidget(this.nameField);

        List<GPSidePane> visiblePanes = new ArrayList<>(2);
        for (GPHostModule module : modules()) {
            if (module == GPHostModule.OVERCLOCK) {
                this.overclockPane.field = makePaneField(
                        "gui.goldenparadigm.chemical_reactor.sidebar.max",
                        this.menu.getOverclockLimit());
                this.overclockPane.echo = new GPEchoField(this.overclockPane.field,
                        GPEchoFieldKind.NUMBER_CAPPED);
                visiblePanes.add(this.overclockPane);
            } else if (module == GPHostModule.PARALLEL) {
                this.parallelPane.field = makePaneField(
                        "gui.goldenparadigm.chemical_reactor.sidebar.parallel.max",
                        this.menu.getParallelLimit());
                this.parallelPane.echo = new GPEchoField(this.parallelPane.field,
                        GPEchoFieldKind.NUMBER_CAPPED);
                visiblePanes.add(this.parallelPane);
            }
        }
        this.activePanes = List.copyOf(visiblePanes);
    }

    /**
     * 让上限输入框始终显示机器最终会保存的值。
     *
     * <p>值仍在途中时输入框保留已发送的文本，因为机器在若干 tick 内仍报告上一个值，
     * 把它回显回去正是输入框闪烁的原因。一旦机器认可，待定标志清除，正常回显恢复。</p>
     */
    private void syncOverclockEcho() {
        echoPane(this.overclockPane, this.menu.getOverclockLimit(),
                this.menu.getOverclockCeiling());
        echoPane(this.parallelPane, this.menu.getParallelLimit(),
                this.menu.getMachineParallelCeiling());
    }

    /** 把侧栏保存的数字写进它的输入框，仍在途中的值保持不变。 */
    private void echoPane(GPSidePane pane, int stored, int ceiling) {
        if (pane.echo == null) {
            return;
        }
        // 超出范围的保存值按范围显示，而不是按它自身：拆掉一个能源仓会降低上限，
        // 输入框不得继续提供机器会拒绝的数字。
        // 对并行框而言零作为上限表示"无上限"，组件知道这一点。
        pane.echo.echoNumber(stored, ceiling);
    }

    /**
     * 构建侧栏的输入框。
     *
     * <p>无边框：图案已画好框所在的黑条。两种文本颜色，与端口窗口一致——
     * 编辑时为白色，其他时候为更暗的灰色。</p>
     */
    private EditBox makePaneField(String labelKey, int initial) {
        EditBox box = new EditBox(this.font, 0, 0,
                SIDEBAR_FIELD_WIDTH, SIDEBAR_FIELD_HEIGHT,
                Component.translatable(labelKey));
        box.setMaxLength(SIDEBAR_FIELD_LIMIT);
        box.setBordered(false);
        box.setTextColor(SIDEBAR_FIELD_TEXT_COLOUR);
        box.setTextColorUneditable(SIDEBAR_FIELD_INACTIVE_COLOUR);
        box.setValue(GPNumberInputFormat.group(initial));
        // 输入只更新输入框；服务器在提交时才得知。
        box.setResponder(value -> {
        });
        box.setVisible(false);
        addRenderableWidget(box);
        return box;
    }

    /** 若输入的名字与机器报告的不同则发送。 */
    private void commitName() {
        if (this.nameField == null) {
            return;
        }
        String typed = this.nameField.getValue();
        String shown = this.menu.getDisplayName().getString();
        if (!typed.equals(shown)) {
            // 位置可能为空（本侧没有方块实体），交给钩子判断，与上限那两处保持一致。
            sendMachineName(this.menu.getMachinePos(), typed);
        }
    }

    /**
     * 若输入的上限与机器报告的不同则发送。
     *
     * <p>无法解析为整数的内容按 {@code -1} 发送，即不限制的值。那是输入框自己的默认值，
     * 因此乱填的内容会让机器保持原样，而不是带上一个没人想要的上限。</p>
     */
    private void commitOverclock() {
        commitPane(this.overclockPane, -1, this.menu.getOverclockCeiling());
        commitPane(this.parallelPane, 0, this.menu.getMachineParallelCeiling());
    }

    /**
     * 读取一个侧栏的输入框并发送。
     *
     * <p>{@code fallback} 是乱填内容所变成的值，同时也是下限：低于它的值会被钳制而不是被拒，
     * 因此输入框总是显示实际会被保存的值。输入框与机器意见不一致，正是让控件看起来失灵的原因。</p>
     */
    @SuppressWarnings("unused")
    private void commitPane(GPSidePane pane, int fallback, int ceiling) {
        if (pane.echo == null) {
            return;
        }
        // 钳制到该侧栏显示的范围，使输入框绝不会保有机器反正会悄悄削减的数字。
        // 超频侧栏的 -1 表示"自动"且低于任何真实上限，因此负值原样通过不钳制。
        int typed = pane.echo.value(fallback, ceiling);
        if (typed < 0) {
            typed = pane.echo.value(fallback, 0);
        }

        String normalised = pane.echo.displayText(typed);
        if (pane.field != null && !normalised.equals(pane.field.getValue())) {
            pane.field.setValue(normalised);
        }

        // 总是发送、总是记录：仅与保存值比较会漏掉真正要紧的情况，
        // 也就是文本被钳制成机器已有的值，或修正发生在某个仍在途中的值之后。
        pane.echo.sentValue(typed);
        BlockPos pos = this.menu.getMachinePos();
        if (pane == this.overclockPane) {
            sendMachineOverclock(pos, typed);
        } else {
            sendMachineParallel(pos, typed);
        }
    }

    @Override
    public void onClose() {
        commitName();
        commitOverclock();
        super.onClose();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(texture(), this.leftPos, this.topPos, 0, 0, this.imageWidth, this.imageHeight);

        renderEnergyTrough(graphics);
        renderAddonButtons(graphics, mouseX, mouseY);
        renderSideButtons(graphics, mouseX, mouseY);
        renderSidebar(graphics);
    }

    /** 让每个侧栏的展开推进一帧。 */
    private void updateSidebarSize() {
        for (GPSidePane pane : this.activePanes) {
            pane.step();
        }
    }

    /**
     * 每帧在任何人读取其尺寸之前推进侧栏一次。
     *
     * <p>不放在 {@code renderBg} 里：EMI 在自己的背景过程中查询本界面的边界，
     * 而那早于 {@code renderBg}。若在绘制时推进尺寸，就会每次都把上一帧的尺寸交给 EMI，
     * 动画期间面板会落后于图案。</p>
     */
    @Override
    public void containerTick() {
        super.containerTick();
        updateSidebarSize();
    }

    private void renderSidebar(GuiGraphics graphics) {
        for (int index = 0; index < this.activePanes.size(); index++) {
            renderPane(graphics, this.activePanes.get(index), index);
        }
    }

    /**
     * 侧栏的上边缘，以面板坐标计。
     *
     * <p>第二个侧栏并不只是简单叠在第一个下方：它被下推了第一个已展开的距离。
     * 否则展开中的侧栏会盖住邻居，两者会在整个动画期间重叠。</p>
     */
    private int paneTop(int index) {
        int top = SIDEBAR_Y + index * SIDEBAR_STACK_STEP;
        if (index > 0) {
            top += PARALLEL_PANE_OFFSET_Y;
            // 上方侧栏超出其折叠高度增长了多少，就把这个下推多少。
            for (int above = 0; above < index; above++) {
                top += this.activePanes.get(above).height - GPSidePane.SIDEBAR_MIN_HEIGHT;
            }
        }
        return top;
    }

    private void renderPane(GuiGraphics graphics, GPSidePane pane, int index) {
        int x = this.leftPos + SIDEBAR_X;
        int y = this.topPos + paneTop(index);

        // 输入框位于图案的第三条带上，因此只有侧栏展开到露出那条带时它才出现。
        // 更早的话它会压在折叠标签上。
        boolean bandVisible = pane.width >= SIDEBAR_FIELD_X + SIDEBAR_FIELD_WIDTH
                && pane.height >= SIDEBAR_FIELD_Y + SIDEBAR_FIELD_HEIGHT;
        if (pane.field != null) {
            pane.field.setVisible(bandVisible);
            if (bandVisible) {
                pane.field.setX(x + SIDEBAR_FIELD_X);
                pane.field.setY(y + SIDEBAR_FIELD_Y);
            }
        }

        if (pane.collapsed()) {
            // 完全收起：从图集自己的角落绘制折叠标签，使它看起来与参考完全一致，
            // 而不是展开图的一截。
            graphics.blit(SIDEBAR_TEXTURE, x, y, 0, 0,
                    GPSidePane.SIDEBAR_MIN_WIDTH, GPSidePane.SIDEBAR_MIN_HEIGHT);
            renderPaneIcon(graphics, pane, x + SIDEBAR_SLOT_COLLAPSED_X,
                    y + SIDEBAR_SLOT_COLLAPSED_Y);
            return;
        }
        // 中间任何状态，按动画尺寸露出展开图案。
        graphics.blit(SIDEBAR_TEXTURE, x, y, 0, SIDEBAR_EXPANDED_V, pane.width, pane.height);
        // 展开槽只有在图案长出它的角之后才存在；更早绘制会把图标放到折叠标签自己的槽上。
        if (pane.width >= SIDEBAR_SLOT_EXPANDED_X + SIDEBAR_SLOT_SIZE
                && pane.height >= SIDEBAR_SLOT_EXPANDED_Y + SIDEBAR_SLOT_SIZE) {
            renderPaneIcon(graphics, pane, x + SIDEBAR_SLOT_EXPANDED_X,
                    y + SIDEBAR_SLOT_EXPANDED_Y);
            renderPaneReadout(graphics, pane, x, y);
        }
    }

    /** 侧栏自己的图标：超频电路或并行电路，由子类给出。 */
    private void renderPaneIcon(GuiGraphics graphics, GPSidePane pane, int x, int y) {
        ItemStack icon = pane == this.overclockPane ? overclockIcon() : parallelIcon();
        // 空栈表示该侧栏没有图标；直接交给渲染器只会拿到一个空格的绘制。
        if (!icon.isEmpty()) {
            graphics.renderItem(icon, x, y);
        }
    }

    /**
     * 图标旁的两个数字：先是电路的比值，然后是它的上限。
     *
     * <p>只在侧栏打开后绘制。折叠标签宽 22 px 而图标已占 16，那里根本没有文字空间——
     * 文字会溢出边框。</p>
     *
     * <p>两行都用与列表相同的 0.7 缩放而不是完整字号：按 1.0 计算，
     * 一行中文就比图标与边框之间的空间更宽，而侧栏只是旁注，不是大声宣告的地方。</p>
     */
    private void renderPaneReadout(GuiGraphics graphics, GPSidePane pane, int originX, int originY) {
        int textX = originX + SIDEBAR_TEXT_X;
        int textY = originY + SIDEBAR_TEXT_Y;

        // 两个侧栏都是固定的两行：标题，然后是说明输入框编辑什么的副标题。
        // 两者都不显示保存的数字——下面的输入框已经显示了。
        boolean overclock = pane == this.overclockPane;
        Component first = Component.translatable(overclock
                ? "gui.goldenparadigm.chemical_reactor.sidebar.ratio"
                : "gui.goldenparadigm.chemical_reactor.sidebar.parallel.title",
                overclock ? ratioLabel() : Component.empty());
        // 超频侧栏报告其仓库实际支付得起的级数；并行侧栏给出本机硬件提供的上限。
        Component second = overclock
                ? Component.translatable("gui.goldenparadigm.chemical_reactor.sidebar.max",
                        String.valueOf(this.menu.getReachableOverclock()))
                : parallelCeilingLabel();

        graphics.pose().pushPose();
        graphics.pose().translate(textX, textY, 0.0F);
        graphics.pose().scale(SIDEBAR_TEXT_SCALE, SIDEBAR_TEXT_SCALE, 1.0F);
        graphics.drawString(this.font, first, 0, 0, SIDEBAR_TEXT_COLOUR, false);
        // 首行下方空出完整一行：这个缩放下字体高九个单位，
        // 再少就会重叠。
        graphics.drawString(this.font, second,
                0, SIDEBAR_TEXT_LINE_HEIGHT, SIDEBAR_TEXT_COLOUR, false);
        graphics.pose().popPose();
    }

    /**
     * 本机超频所用的比值，恒为 {@code 4/2}。
     *
     * <p>固定标记，不是实时数字。每一级超频把电费翻四倍并把时间减半，
     * 因此无论运行处于哪一级，比值都是 4/2——旁边的级数已经数了它被施加了多少次。
     * 让这个标签随级数变化，会声称机器以与事实不同的速率超频。</p>
     */
    private Component ratioLabel() {
        return Component.literal(SIDEBAR_OVERCLOCK_RATIO);
    }

    /**
     * 并行侧栏标题下方的副标题，给出份数上限。
     *
     * <p>可覆写，因为上限并非每台机器相同：基础反应釜只有一个并行部件，
     * 而高级反应釜每达到一个电压等级给四份，因此它的数字随仓库变化。</p>
     */
    protected Component parallelCeilingLabel() {
        return Component.translatable("gui.goldenparadigm.chemical_reactor.sidebar.parallel.max");
    }

    /**
     * 超频侧栏的图标，通常是 4/2 超频控制电路的替身栈，因此不需要真实物品。
     *
     * <p>可覆写，因为表示超频的部件并非每台机器相同。默认返回空栈、即不画图标：本类位于
     * API 层，不能点名具体物品注册表，由实现侧的窗口给出自己的栈。</p>
     */
    protected ItemStack overclockIcon() {
        return ItemStack.EMPTY;
    }

    /**
     * 并行侧栏的图标。
     *
     * <p>可覆写，因为授予并行的部件并非每台机器相同：基础反应釜配单个并行的电路，
     * 而高级反应釜配四倍的电路，并按电压等级限制并行。默认无图标，理由同
     * {@link #overclockIcon()}。</p>
     */
    protected ItemStack parallelIcon() {
        return ItemStack.EMPTY;
    }

    /** 光标下的图标所属的侧栏，或 {@code null}。 */
    @Nullable
    private GPSidePane paneIconAt(double mouseX, double mouseY) {
        double x = mouseX - this.leftPos;
        double y = mouseY - this.topPos;
        for (int index = 0; index < this.activePanes.size(); index++) {
            GPSidePane pane = this.activePanes.get(index);
            boolean collapsed = pane.collapsed();
            int slotX = collapsed ? SIDEBAR_SLOT_COLLAPSED_X : SIDEBAR_SLOT_EXPANDED_X;
            int slotY = collapsed ? SIDEBAR_SLOT_COLLAPSED_Y : SIDEBAR_SLOT_EXPANDED_Y;
            if (!collapsed
                    && (pane.width < slotX + SIDEBAR_SLOT_SIZE
                    || pane.height < slotY + SIDEBAR_SLOT_SIZE)) {
                continue;
            }
            if (inside(x, y, SIDEBAR_X + slotX, paneTop(index) + slotY,
                    SIDEBAR_SLOT_SIZE, SIDEBAR_SLOT_SIZE)) {
                return pane;
            }
        }
        return null;
    }

    /** 光标下的输入框所属的侧栏，或 {@code null}。 */
    @Nullable
    private GPSidePane paneFieldAt(double mouseX, double mouseY) {
        for (GPSidePane pane : this.activePanes) {
            if (pane.field != null && pane.field.isVisible()
                    && pane.field.isMouseOver(mouseX, mouseY)) {
                return pane;
            }
        }
        return null;
    }

    /**
     * 本界面占据的区域，含侧栏。
     *
     * <p>EMI 围绕界面报告的空间来排布自己的面板，因此侧栏必须计入，
     * 否则配方列表会直接画在它上面。动画尺寸与面板本身都要报告，使用界面坐标。</p>
     */
    public int sidebarRight() {
        if (this.activePanes.isEmpty()) {
            return this.leftPos + this.imageWidth;
        }
        int widest = GPSidePane.SIDEBAR_MIN_WIDTH;
        for (GPSidePane pane : this.activePanes) {
            widest = Math.max(widest, pane.width);
        }
        return this.leftPos + SIDEBAR_X + widest;
    }

    public int sidebarBottom() {
        if (this.activePanes.isEmpty()) {
            return this.topPos + this.imageHeight;
        }
        int lowest = this.imageHeight;
        for (int index = 0; index < this.activePanes.size(); index++) {
            lowest = Math.max(lowest, paneTop(index) + this.activePanes.get(index).height);
        }
        return this.topPos + lowest;
    }

    public int panelLeft() {
        return this.leftPos;
    }

    public int panelTop() {
        return this.topPos;
    }

    private void renderEnergyTrough(GuiGraphics graphics) {
        GPEnergyTrough.draw(graphics, texture(), this.leftPos + ENERGY_X, this.topPos + ENERGY_Y,
                ENERGY_SPRITE_U, ENERGY_SPRITE_V,
                this.menu.getEnergyStored(), this.menu.getEnergyCapacity());
    }

    /**
     * 四个附加开关。
     *
     * <p>底图表现的是按下，而不是设置：光标在其上按住时点亮，
     * 上面的图标说明开关处于哪一侧。按住时把光标拖开会松开底图，与按钮的行为一致。</p>
     */
    private void renderAddonButtons(GuiGraphics graphics, int mouseX, int mouseY) {
        for (Map.Entry<GPHostModule, GPButton> entry : this.addonButtons.entrySet()) {
            GPHostModule module = entry.getKey();
            GPButton button = entry.getValue();
            boolean pressed = this.addonHeld[module.ordinal()]
                    && button.hits(mouseX, mouseY, this.leftPos, this.topPos);
            if (module == GPHostModule.ISOLATE_INPUT) {
                // 它的两个图标位于自己的贴图行，按列区分，
                // 而不是其他三个使用的按下/静止那一对。
                int iconU = this.menu.isIsolateInput()
                        ? ADDON_ICON_U_ISOLATE_ON : ADDON_ICON_U_ISOLATE_OFF;
                button.draw(graphics, texture(), pressed, iconU, ADDON_ICON_V_ISOLATE,
                        this.leftPos, this.topPos);
                continue;
            }

            boolean alternate = switch (module) {
                case LOCK_RECIPE -> this.menu.isLockRecipe();
                case VOID_OUTPUT -> this.menu.isVoidOutput();
                case BATCH_MODE -> !this.menu.isBatchMode();
                default -> false;
            };
            int iconV = switch (module) {
                case VOID_OUTPUT -> ADDON_ICON_V_DESTROY;
                case BATCH_MODE -> ADDON_ICON_V_BATCH;
                default -> ADDON_ICON_V_LOCK;
            };
            int iconU = alternate ? ADDON_SPRITE_PRESSED_U : ADDON_SPRITE_U;
            button.draw(graphics, texture(), pressed, iconU, iconV, this.leftPos, this.topPos);
        }
    }

    private void renderSideButtons(GuiGraphics graphics, int mouseX, int mouseY) {
        // 刷新开关兼作转动指示：它的按住标志也驱动图标列，
        // 因此图标由外部传入而不是在此推导。
        renderSideButton(graphics, SIDE_REFRESH,
                this.sideHeld[SIDE_REFRESH] ? 1 : 0, SIDE_ICON_V_REFRESH, mouseX, mouseY);
        // 贴图第 0 列是绿色箭头，第 1 列是黄色暂停标记，
        // 因此运行中的机器显示箭头，停止的显示暂停标记。
        renderSideButton(graphics, SIDE_RUNNING,
                this.menu.isRunning() ? 0 : 1, SIDE_ICON_V_RUNNING, mouseX, mouseY);
        renderSideButton(graphics, SIDE_DISMANTLE,
                this.dismantleArmed ? 1 : 0, SIDE_ICON_V_DISMANTLE, mouseX, mouseY);
    }

    private void renderSideButton(GuiGraphics graphics, int side, int iconColumn,
                                  int iconV, int mouseX, int mouseY) {
        GPButton button = this.sideButtons[side];
        boolean pressed = this.sideHeld[side]
                && button.hits(mouseX, mouseY, this.leftPos, this.topPos);
        button.draw(graphics, texture(), pressed, iconColumn * SIDE_WIDTH, iconV,
                this.leftPos, this.topPos);
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
        // 名称现在是可编辑输入框，因此由控件过程绘制而不是在这里绘制。
        // 若在此也画一次，正在输入的框下面会露出旧名字。
        renderStatusLine(graphics);
    }

    /**
     * 在 {@code availableWidth} 内绘制文本，超宽时滚动。
     *
     * <p>所有可能溢出的地方共用：机器名、状态行——其 {@code 已用 / 总长} 一对数字会随配方增长——
     * 以及产物行。滚动而不是裁剪，使信息保持可读，而不是悄悄丢掉尾部。</p>
     *
     * <p>偏移取自墙上时钟，因此速度不依赖帧率，而晚一个周期绘制的那一份让循环无缝衔接。
     * 坐标就是当前姿态所用的坐标，因此缩放后的产物行可以原样调用这里。</p>
     */
    private void drawMarquee(GuiGraphics graphics, Component text, int x, int y,
                            int availableWidth, int colour) {
        GPMarquee.draw(graphics, this.font, text, x, y, availableWidth, colour, false);
    }

    /**
     * "运行中"那一行，已知频道时附上频道。
     *
     * <p>一台机器可以服务多个频道组，因此指出当前生效的那个才能告诉玩家进度属于哪条产线。
     * 在任何频道存在之前开始的合成没有频道，那一行的读法与加入该功能之前完全一致。</p>
     */
    protected Component processingLine() {
        Component progress = GPDurationFormat.format(this.menu.getRecipeProgress());
        Component length = GPDurationFormat.format(this.menu.getRecipeLength());
        Integer channel = this.menu.getActiveChannel();
        return channel == null
                ? Component.translatable("gui.goldenparadigm.chemical_reactor.status.processing",
                        progress, length)
                : Component.translatable("gui.goldenparadigm.chemical_reactor.status.processing_channel",
                        progress, length, channel);
    }

    /**
     * 在标题正下方绘制机器状态。
     *
     * <p>颜色与文字同样承载含义：红色需要玩家注意，黄色是正在进行的工作，绿色与白色是正常。
     * 反应运行期间该行还会走动，使玩家能分辨配方慢还是卡住。</p>
     */
    private void renderStatusLine(GuiGraphics graphics) {
        GPHostStatus status = this.menu.getStatus();
        Component text = switch (status) {
            case IDLE -> Component.translatable("gui.goldenparadigm.chemical_reactor.status.idle");
            case PROCESSING -> processingLine();
            case PAUSED -> Component.translatable("gui.goldenparadigm.chemical_reactor.status.paused");
            case OFF -> Component.translatable("gui.goldenparadigm.chemical_reactor.status.off");
            case NO_ENERGY -> Component.translatable("gui.goldenparadigm.chemical_reactor.status.no_energy");
            case BROKEN_STRUCTURE -> structureProblemLine();
            // STARTING 留给以后；在有人设置它之前，它按空闲情形显示。
            case STARTING, OTHER ->
                    Component.translatable("gui.goldenparadigm.chemical_reactor.status.other");
            // 消息会给出最便宜的被拒配方所要求的数字，
            // 使玩家知道自己该再装多少电，而不只是知道少了点什么。
            case INSUFFICIENT_ENERGY_HATCH -> Component.translatable(
                    "gui.goldenparadigm.chemical_reactor.status.insufficient_energy_hatch",
                    GPEnergyFormat.formatExpandedWithUnit(this.menu.getRefusedCost(), "FE/t"));
        };

        int colour = switch (status) {
            // 黄色是静息状态：机器正常但没有做事。
            case IDLE -> 0xFFFF55;
            // 绿色是唯一真正有工作在进行的状态。
            case PROCESSING -> 0x55FF55;
            case PAUSED -> 0xFFFF55;
            case STARTING -> 0xFFFFFF;
            // 其余都是需要玩家处理的停机。
            case OFF, NO_ENERGY, BROKEN_STRUCTURE, OTHER, INSUFFICIENT_ENERGY_HATCH -> 0xFF5555;
        };

        graphics.enableScissor(this.leftPos + TITLE_X, this.topPos + STATUS_Y,
                this.leftPos + TITLE_X + TITLE_WIDTH, this.topPos + STATUS_Y + STATUS_HEIGHT);
        // 滚动而不是裁剪：运行中的那一行带两个时长，可能超出面板，
        // 而截断的时间比没有更糟。
        drawMarquee(graphics, text, TITLE_X, STATUS_Y, TITLE_WIDTH, colour);
        graphics.disableScissor();

        if (status == GPHostStatus.PROCESSING) {
            renderProducts(graphics);
        }
    }

    /** 结构不完整时显示具体原因；没有诊断时退回通用文案。 */
    private Component structureProblemLine() {
        GPHostStructureProblem problem = this.menu.getStructureProblem();
        if (problem == null || !problem.present()) {
            return Component.translatable("gui.goldenparadigm.chemical_reactor.status.broken_structure");
        }
        return switch (problem.kind()) {
            case EXPECTED_BLOCK -> problem.block() == null || problem.pos() == null
                    ? Component.translatable(
                            "gui.goldenparadigm.chemical_reactor.status.broken_structure")
                    : Component.translatable(
                            "gui.goldenparadigm.chemical_reactor.status.expected_block",
                            problem.block().getName(),
                            problem.pos().getX(),
                            problem.pos().getY(),
                            problem.pos().getZ());
            case CASING_COUNT -> problem.block() == null
                    ? Component.translatable(
                            "gui.goldenparadigm.chemical_reactor.status.broken_structure")
                    : Component.translatable(
                            "gui.goldenparadigm.chemical_reactor.status.casing_count",
                            problem.count(),
                            problem.required(),
                            problem.block().getName());
            case DYNAMO_COUNT -> Component.translatable(
                    "gui.goldenparadigm.chemical_reactor.status.dynamo_count",
                    problem.count(),
                    problem.required());
            default -> Component.translatable(
                    "gui.goldenparadigm.chemical_reactor.status.broken_structure");
        };
    }

    /**
     * 光标下若是「预期方块」诊断，返回它；只有这一类诊断支持点击高亮。
     */
    @Nullable
    private GPHostStructureProblem hoveredExpectedBlock(double mouseX, double mouseY) {
        if (this.menu.getStatus() != GPHostStatus.BROKEN_STRUCTURE) {
            return null;
        }
        GPHostStructureProblem problem = this.menu.getStructureProblem();
        if (problem == null
                || problem.kind() != GPHostStructureProblem.Kind.EXPECTED_BLOCK
                || problem.pos() == null) {
            return null;
        }
        if (!inside(mouseX - this.leftPos, mouseY - this.topPos,
                TITLE_X, STATUS_Y, TITLE_WIDTH, STATUS_HEIGHT)) {
            return null;
        }
        return problem;
    }

    /** 高亮方块、转向它并发出可点击传送指令的聊天信息，然后关闭窗口。 */
    private void highlightAndClose(@NotNull BlockPos pos) {
        this.highlightStructureBlock(pos);
        Minecraft minecraft = this.minecraft;
        if (minecraft != null && minecraft.player != null) {
            LocalPlayer player = minecraft.player;
            lookAt(player, pos);
            sendHighlightMessage(minecraft, player, pos);
        }
        this.onClose();
    }

    /** 把玩家视角直接转向目标方块中心。 */
    private static void lookAt(LocalPlayer player, BlockPos pos) {
        Vec3 eye = player.getEyePosition();
        Vec3 target = Vec3.atCenterOf(pos);
        double dx = target.x - eye.x;
        double dy = target.y - eye.y;
        double dz = target.z - eye.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0D);
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.setYHeadRot(yaw);
        player.yRotO = yaw;
        player.xRotO = pitch;
    }

    /**
     * 发送与 ExtendedAE 一致的可点击坐标聊天信息：点击坐标或维度会把传送指令填入聊天栏。
     */
    private static void sendHighlightMessage(Minecraft minecraft, LocalPlayer player, BlockPos pos) {
        String dimension = minecraft.level == null
                ? "" : minecraft.level.dimension().location().toString();
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        String coordinateCommand = "/tp @s " + x + " " + y + " " + z;
        Component coordinates = Component.literal("[" + x + ", " + y + ", " + z + "]")
                .withStyle(style -> style
                        .withColor(ChatFormatting.GREEN)
                        .withClickEvent(new ClickEvent(
                                ClickEvent.Action.SUGGEST_COMMAND, coordinateCommand))
                        .withHoverEvent(new HoverEvent(
                                HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("chat.coordinates.tooltip"))));
        String dimensionCommand = "/execute in " + dimension
                + " run tp @s " + x + " " + y + " " + z;
        Component dimensionLabel = Component.literal(dimension)
                .withStyle(style -> style
                        .withColor(ChatFormatting.AQUA)
                        .withClickEvent(new ClickEvent(
                                ClickEvent.Action.SUGGEST_COMMAND, dimensionCommand))
                        .withHoverEvent(new HoverEvent(
                                HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("chat.coordinates.tooltip"))));
        int distance = (int) Math.sqrt(player.blockPosition().distSqr(pos));
        player.displayClientMessage(
                Component.translatable(
                        "message.goldenparadigm.multiblock.structure_block_highlighted",
                        coordinates, dimensionLabel, distance),
                false);
    }

    /**
     * 列出正在进行的反应将产出的东西，每行一个条目。
     *
     * <p>数字由服务器解析好后送达，因此本方法只需排布：左边是物品，
     * 上面是名称与每份用量，下面是速率。行被裁剪到该带内并可用滚轮滚动，
     * 因为一次反应可能产出超过容量。
     */
    private void renderProducts(GuiGraphics graphics) {
        List<GPRecipeProductLine> lines = this.products();
        if (lines.isEmpty()) {
            return;
        }

        // 裁剪使用窗口坐标且忽略姿态；下面绘制的一切都使用面板坐标，
        // 因为 renderLabels 已把姿态平移到面板原点。
        graphics.enableScissor(this.leftPos + LIST_X, this.topPos + LIST_Y,
                this.leftPos + LIST_X + LIST_WIDTH, this.topPos + LIST_Y + LIST_HEIGHT);

        double offset = this.scroll() * ROW_HEIGHT;
        for (int index = 0; index < lines.size(); index++) {
            int rowY = (int) Math.round(LIST_Y + index * (double) ROW_HEIGHT - offset);
            // 跳过完全在带外的行；裁剪本来也会处理，但这样可省去排布无人可见的文字。
            if (rowY + ROW_HEIGHT <= LIST_Y || rowY >= LIST_Y + LIST_HEIGHT) {
                continue;
            }
            renderProductRow(graphics, lines.get(index), rowY);
        }

        graphics.disableScissor();
        renderListScrollbar(graphics, lines.size());
    }

    private void renderProductRow(GuiGraphics graphics, GPRecipeProductLine line, int rowY) {
        GPRecipeStack stack = line.stack();
        this.renderProductIcon(graphics, stack, LIST_X, rowY);

        int textX = LIST_X + SLOT_SIZE + 2;
        // 该行是缩放绘制的，因此可用宽度要换算回未缩放的单位；
        // 否则长名字会滚过可见边缘而不是在那里停住。
        int textWidth = (int) ((LIST_WIDTH - SLOT_SIZE - 4) / ROW_TEXT_SCALE);

        // 嵌在列表自己的裁剪之内，使滚动的行不压到图标上：
        // 否则文字在移动时会滑过槽。
        graphics.enableScissor(this.leftPos + textX, this.topPos + rowY,
                this.leftPos + LIST_X + LIST_WIDTH, this.topPos + rowY + ROW_HEIGHT);
        graphics.pose().pushPose();
        graphics.pose().translate(textX, rowY + 1, 0.0F);
        graphics.pose().scale(ROW_TEXT_SCALE, ROW_TEXT_SCALE, 1.0F);
        drawMarquee(graphics, productName(stack, line.amountPerCraft()), 0, 0,
                textWidth, NAME_COLOUR);
        // 第二行从第一行下方完整一行处开始：这个缩放下字体高九个单位，
        // 再少就会重叠。
        drawMarquee(graphics, rateText(line), 0, 9, textWidth, RATE_COLOUR);
        graphics.pose().popPose();
        graphics.disableScissor();
    }

    /**
     * 绘制一个产物栈。
     *
     * <p>物品直接绘制，不需要任何可选模组。要素出于同样的理由经由神秘时代自己的要素渲染器绘制：
     * 除非装了 scex，它并不是 EMI 材料，因此走 EMI 会让未装该模组的整合包中的格子一片空白。
     * 流体、化学品与 AE 键经由配方页所使用的 EMI 转换，因此渲染效果与那里完全一致；
     * EMI 缺席时该路径被跳过，而不是让整个界面失败。</p>
     */
    private void renderProductIcon(GuiGraphics graphics, GPRecipeStack stack, @SuppressWarnings("SameParameterValue") int x, int y) {
        // 数量以文本形式印在图标旁，因此格子只承载图像。
        GPStackCell.draw(graphics, this.font, stack, x, y, false);
    }

    /** 名称与每份用量，例如 {@code Coal × 8} 或 {@code Water 1000 mB}。 */
    private Component productName(GPRecipeStack stack, long amount) {
        Component name = switch (stack.kind()) {
            case ITEM -> stack.toItemStack().getHoverName();
            case FLUID -> stack.toFluidStack().getHoverName();
            // 要素自己的名字是神秘时代的字符串，而不是本构建拥有的翻译键，
            // 因此该模组在场时经要素读取，否则以标签兜底。
            case ESSENTIA -> essentiaName(stack);
            // 通用机械通过其 holder 命名化学品，holder 携带翻译键，
            // 因此由实现侧覆写的那一处命名，标签才可读，而不是一串原始 id。
            case CHEMICAL -> chemicalDisplayName(stack);
            // AE 键在此没有可移植的显示名，因此 id 是最诚实的兜底。
            case AE -> Component.literal(stack.id().getPath());
        };
        // 数量分组显示，理由与速率相同：大批次否则无法阅读。
        String size = GPEnergyFormat.formatExpanded(amount);
        return switch (stack.kind()) {
            case ITEM -> Component.literal("").append(name).append(" × " + size);
            // 只有流体与化学品以毫桶计；要素按完整的要素单位计，
            // 因此在那里追加 "mB" 是错的。
            case FLUID, CHEMICAL -> Component.literal("").append(name).append(" " + size + " mB");
            default -> Component.literal("").append(name).append(" " + size);
        };
    }

    /**
     * 化学品的显示名。
     *
     * <p>默认由 id 构建，这在没有安装提供化学品的模组时至少不含歧义。化学品的类名不在 API 层，
     * 因此由实现侧覆写成「经通用机械的 holder 读取」，使标签与模组其他地方使用的翻译名一致——
     * holder 携带翻译键，所以那条路径能给出可读的名字而不是一串原始 id。</p>
     *
     * @param stack 产物栈
     * @return 化学品的显示名，恒不为 {@code null}
     */
    protected Component chemicalDisplayName(GPRecipeStack stack) {
        return Component.literal(stack.id().getPath());
    }

    /**
     * 要素条目的显示名。
     *
     * <p>名字由子类经 {@link #essentiaDisplayName} 提供：要素的类是可选模组的，
     * 因此本类不能点名它。没有该模组时子类返回 {@code null}，这里退回原始标签，
     * 那至少不含歧义。</p>
     */
    private Component essentiaName(GPRecipeStack stack) {
        String tag = stack.essentiaTag();
        if (tag == null) {
            return Component.literal(stack.id().getPath());
        }
        try {
            Component aspect = essentiaDisplayName(tag);
            return aspect == null ? Component.literal(tag) : aspect;
        } catch (NoClassDefFoundError absent) {
            return Component.literal(tag);
        }
    }

    /**
     * 用机器自己已经在用的单位表示产率：每秒。
     *
     * <p>只有流体与化学品以毫桶计。物品按整个物品计，要素按完整的要素单位计，
     * 因此为它们打印 "mB" 是错的。</p>
     */
    private static Component rateText(GPRecipeProductLine line) {
        String rate = formatRate(line.perSecond());
        String unit = switch (line.stack().kind()) {
            case FLUID, CHEMICAL -> " mB / 秒";
            default -> " / 秒";
        };
        return Component.literal(rate + unit);
    }

    /**
     * 按数值量级给出合适精度的速率格式。
     *
     * <p>一位整数保留两位小数，两位整数保留一位，三位及以上取整：{@code 1.25}、{@code 12.5}、{@code 125}。
     * 再多精度在这个尺寸下只是噪声，更少的位数会让慢反应读作零。</p>
     *
     * <p>较大的速率按玩家语言的分组方式显示，因此 {@code 100000000} 读作 {@code 100,000,000}，
     * 而不是一串不断的数字。</p>
     */
    private static String formatRate(double rate) {
        // 先按最细精度取整：小数位数取决于该值最终有几位整数，
        // 而取整可能改变这一点（9.999 变成 10，即两位整数的速率）。
        double rounded = Math.round(rate * 100.0D) / 100.0D;
        double magnitude = Math.abs(rounded);
        int integerDigits = magnitude < 1.0D ? 1 : (int) Math.floor(Math.log10(magnitude)) + 1;
        int decimals = integerDigits <= 1 ? 2 : integerDigits == 2 ? 1 : 0;

        if (decimals == 0) {
            return GPEnergyFormat.formatExpanded(Math.round(rounded));
        }

        String text = BigDecimal.valueOf(rounded)
                .setScale(decimals, RoundingMode.HALF_UP)
                .toPlainString();
        int dot = text.indexOf('.');
        if (dot < 0) {
            return GPEnergyFormat.formatExpanded(Math.round(rounded));
        }
        long whole = Long.parseLong(text.substring(0, dot));
        // 分组只作用于整数部分；小数部分原样保留。
        return GPEnergyFormat.formatExpanded(whole) + text.substring(dot);
    }

    /** 输出列表的滚动条，只在行数不能全部显示时绘制。 */
    private void renderListScrollbar(GuiGraphics graphics, int rowCount) {
        int visibleRows = Math.max(1, LIST_HEIGHT / ROW_HEIGHT);
        if (rowCount <= visibleRows) {
            return;
        }
        // 由 renderLabels 绘制，其姿态已平移到面板原点，
        // 因此轨道自身的面板坐标无需再偏移。
        LIST_RAIL.draw(graphics, rowCount, visibleRows, (int) Math.round(this.scrollTarget), 0, 0);
    }

    /** 本机当前的产物列表，读自客户端缓存。 */
    private List<GPRecipeProductLine> products() {
        BlockPos pos = this.menu.getMachinePos();
        return pos == null ? List.of() : GPRecipeProduct.get(pos.asLong());
    }

    /**
     * 滚动位置，向目标缓动，使滚轮滑动而不是跳变。
     *
     * <p>可见行数按真实列表长度计算，因此短列表无法滚过末尾。</p>
     */
    private double scroll() {
        int rowCount = this.products().size();
        int visibleRows = Math.max(1, LIST_HEIGHT / ROW_HEIGHT);
        double max = Math.max(0, rowCount - visibleRows);
        this.scrollTarget = Math.clamp(this.scrollTarget, 0.0D, max);
        this.scrollCurrent += (this.scrollTarget - this.scrollCurrent) * 0.35D;
        return this.scrollCurrent;
    }

    /** 在列表区域滚动滚轮时滚动产物行。 */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (this.menu.getStatus() == GPHostStatus.PROCESSING
                && mouseX >= this.leftPos + LIST_X
                && mouseX < this.leftPos + LIST_X + LIST_WIDTH
                && mouseY >= this.topPos + LIST_Y
                && mouseY < this.topPos + LIST_Y + LIST_HEIGHT) {
            this.scrollTarget -= scrollY;
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /**
     * 绘制物品提示，容器界面在这里不会自己绘制它。
     *
     * <p>本构建的 {@code AbstractContainerScreen.render} 从不调用自己的 {@code renderTooltip}：
     * 延迟的提示只由 {@code Screen.renderWithTooltip} 冲刷，而容器界面不走那条路径。
     * 因此容器界面必须显式请求提示，否则槽上什么都不会显示。</p>
     */
    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (this.nameField != null && !this.nameField.isFocused()) {
            String shown = this.menu.getDisplayName().getString();
            if (!shown.equals(this.nameField.getValue())) {
                this.nameField.setValue(shown);
            }
        }
        syncOverclockEcho();
        super.render(graphics, mouseX, mouseY, partialTick);
        if (this.menu.getCarried().isEmpty()
                && this.hoveredSlot != null
                && this.hoveredSlot.hasItem()) {
            ItemStack stack = this.hoveredSlot.getItem();
            graphics.renderTooltip(this.font, this.getTooltipFromContainerItem(stack),
                    stack.getTooltipImage(), stack, mouseX, mouseY);
        }
        renderButtonTooltip(graphics, mouseX, mouseY);
    }

    /** 解释光标所在的按钮；单看图标并不自明。 */
    private void renderButtonTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        GPHostStructureProblem hoveredProblem = hoveredExpectedBlock(mouseX, mouseY);
        if (hoveredProblem != null) {
            graphics.renderTooltip(this.font,
                    Component.translatable(
                            "gui.goldenparadigm.chemical_reactor.status.highlight_hint"),
                    mouseX, mouseY);
            return;
        }

        // 开关自己解释自己；光标下的第一个生效。
        List<GPButton> tooltipped = new ArrayList<>(this.addonButtons.values());
        Collections.addAll(tooltipped, this.sideButtons);
        GPButton.renderTooltips(graphics, this.font, tooltipped,
                mouseX, mouseY, this.leftPos, this.topPos);

        // 只有图标本身解释自己；侧栏其余部分只是容器，
        // 因此完全不显示提示。
        GPSidePane iconPane = paneIconAt(mouseX, mouseY);
        if (iconPane != null) {
            graphics.renderTooltip(this.font, Component.translatable(iconPane == this.overclockPane
                            ? "gui.goldenparadigm.chemical_reactor.sidebar.overclock"
                            : "gui.goldenparadigm.chemical_reactor.sidebar.parallel"),
                    mouseX, mouseY);
            return;
        }

        // 每个输入框说明它编辑什么，使两个侧栏相同的布局仍能区分。
        GPSidePane fieldPane = paneFieldAt(mouseX, mouseY);
        if (fieldPane != null) {
            graphics.renderTooltip(this.font, Component.translatable(
                            fieldPane == this.overclockPane
                                    ? "gui.goldenparadigm.chemical_reactor.sidebar.overclock_limit"
                                    : "gui.goldenparadigm.chemical_reactor.sidebar.parallel_limit"),
                    mouseX, mouseY);
            return;
        }

        // 能量槽自己没有文字，因此它的数字只能在这里读到。
        if (inside(mouseX - this.leftPos, mouseY - this.topPos,
                ENERGY_X, ENERGY_Y, ENERGY_WIDTH, ENERGY_HEIGHT)) {
            graphics.renderTooltip(this.font,
                    energyTooltip().stream().map(Component::getVisualOrderText).toList(),
                    mouseX, mouseY);
        }
    }

    /** 存储与容量，加上输入端口每 tick 可接受的总量。 */
    private List<Component> energyTooltip() {
        return List.of(
                Component.translatable("gui.goldenparadigm.chemical_reactor.energy",
                        GPEnergyFormat.formatWithUnit(this.menu.getEnergyStored(), "FE"),
                        GPEnergyFormat.formatWithUnit(this.menu.getEnergyCapacity(), "FE")),
                Component.translatable("gui.goldenparadigm.chemical_reactor.energy_input",
                        GPEnergyFormat.formatWithUnit(this.menu.getInputEnergyRate(), "FE/t")));
    }

    /**
     * 锁定按钮的提示：它的状态，以及已有固定配方时的配方 id。
     *
     * <p>只有在确实固定了配方时才附加 id。提示"已锁定，尚未固定"只是噪声——
     * 状态行已经说明了，而合成一开始 id 就会出现。id 用灰色绘制，使它读作参考数据而不是标签。</p>
     */
    private Component lockTooltip() {
        Component state = Component.translatable(this.menu.isLockRecipe()
                ? "gui.goldenparadigm.chemical_reactor.lock.on"
                : "gui.goldenparadigm.chemical_reactor.lock.off");

        BlockPos machinePos = this.menu.getMachinePos();
        ResourceLocation pinned = null;
        if (machinePos != null) {
            pinned = GPRecipeLocks.get(machinePos.asLong());
        }
        if (pinned == null) {
            return state;
        }
        return Component.empty()
                .append(state)
                .append(Component.literal(": "))
                .append(Component.literal(pinned.toString())
                        .withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            GPHostStructureProblem problem = hoveredExpectedBlock(mouseX, mouseY);
            if (problem != null && problem.pos() != null) {
                highlightAndClose(problem.pos());
                return true;
            }
        }
        // 除名字框外的任何点击都会提交它，因此重命名不必关闭窗口就能生效。
        if (this.nameField != null && !this.nameField.isMouseOver(mouseX, mouseY)) {
            commitName();
        }
        // 点击任何侧栏输入框之外会提交全部，与名字框的行为相同。
        if (paneFieldAt(mouseX, mouseY) == null) {
            commitOverclock();
        }
        // 只有图标可切换侧栏。其余部分是一个容器，玩家可能想点击穿透过去——
        // 上限输入框就在里面，一次冲着它的点击不能同时把侧栏收起来。
        GPSidePane clicked = paneIconAt(mouseX, mouseY);
        if (button == 0 && clicked != null) {
            clicked.open = !clicked.open;
            return true;
        }
        if (button == 0) {
            for (Map.Entry<GPHostModule, GPButton> entry : this.addonButtons.entrySet()) {
                if (entry.getValue().hits(mouseX, mouseY, this.leftPos, this.topPos)) {
                    this.addonHeld[entry.getKey().ordinal()] = true;
                    return true;
                }
            }
            for (int side = 0; side < SIDE_COUNT; side++) {
                if (this.sideButtons[side].hits(mouseX, mouseY, this.leftPos, this.topPos)) {
                    this.sideHeld[side] = true;
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /**
     * 回车时提交名字，这是玩家对文本框的预期。
     *
     * <p>Esc 保留关闭窗口的通常含义，因此退出时名字仍会由 {@link #onClose} 提交。</p>
     */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == 257 || keyCode == 335)
                && this.nameField != null && this.nameField.isFocused()) {
            commitName();
            // 通过界面提交：焦点指针由它持有，只清除输入框会让指针仍指向这里，
            // 之后该框就无法点击了。
            this.setFocused(null);
            return true;
        }
        if (keyCode == 257 || keyCode == 335) {
            for (GPSidePane pane : this.activePanes) {
                if (pane.field != null && pane.field.isFocused()) {
                    commitOverclock();
                    this.setFocused(null);
                    return true;
                }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) {
            for (Map.Entry<GPHostModule, GPButton> entry : this.addonButtons.entrySet()) {
                GPHostModule module = entry.getKey();
                if (!this.addonHeld[module.ordinal()]) {
                    continue;
                }
                this.addonHeld[module.ordinal()] = false;
                if (entry.getValue().hits(mouseX, mouseY, this.leftPos, this.topPos)) {
                    onModuleButton(module);
                }
                return true;
            }
            for (int side = 0; side < SIDE_COUNT; side++) {
                if (!this.sideHeld[side]) {
                    continue;
                }
                this.sideHeld[side] = false;
                if (this.sideButtons[side].hits(mouseX, mouseY, this.leftPos, this.topPos)) {
                    onSideButton(side);
                }
                return true;
            }
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void onModuleButton(GPHostModule module) {
        switch (module) {
            case LOCK_RECIPE -> click(AbstractGPHostMenu.BUTTON_TOGGLE_LOCK);
            case VOID_OUTPUT -> click(AbstractGPHostMenu.BUTTON_TOGGLE_VOID);
            case BATCH_MODE -> click(AbstractGPHostMenu.BUTTON_TOGGLE_BATCH);
            case ISOLATE_INPUT -> click(AbstractGPHostMenu.BUTTON_TOGGLE_ISOLATE);
            default -> {
            }
        }
    }

    private void onSideButton(int side) {
        switch (side) {
            case SIDE_REFRESH -> click(AbstractGPHostMenu.BUTTON_REFRESH);
            case SIDE_RUNNING -> click(AbstractGPHostMenu.BUTTON_TOGGLE_RUNNING);
            case SIDE_DISMANTLE -> {
                if (this.dismantleArmed) {
                    this.dismantleArmed = false;
                    click(AbstractGPHostMenu.BUTTON_DISMANTLE);
                } else {
                    this.dismantleArmed = true;
                }
            }
            default -> {
            }
        }
    }

    private void click(int menuButton) {
        if (this.minecraft != null && this.minecraft.gameMode != null) {
            this.minecraft.gameMode.handleInventoryButtonClick(this.menu.containerId, menuButton);
        }
    }

    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }
}
