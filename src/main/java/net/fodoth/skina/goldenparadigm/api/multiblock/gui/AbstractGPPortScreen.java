package net.fodoth.skina.goldenparadigm.api.multiblock.gui;
import net.fodoth.skina.goldenparadigm.api.multiblock.gui.widget.*;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortField;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortChannels;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortMenu;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortKind;
import net.fodoth.skina.goldenparadigm.api.multiblock.port.GPPortMode;

import net.fodoth.skina.goldenparadigm.api.multiblock.port.AbstractGPPortBE;

import net.fodoth.skina.goldenparadigm.api.util.GPNumberInputFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import net.fodoth.skina.goldenparadigm.api.util.GPEnergyFormat;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStack;
import net.fodoth.skina.goldenparadigm.api.multiblock.recipe.GPRecipeStackKind;

/**
 * 所有端口窗口共用的框架。
 *
 * <p>一共有三张图，各自有对应的子类：{@code gt_port_io} 用于物品与流体端口（3×3 存储网格），
 * {@code gt_port_energy} 用于能量端口（在网格的位置换成竖直槽体），{@code gt_port_io_general}
 * 用于通用总成，它同时画出这两半，并多一块开关面板。</p>
 *
 * <p>只有中部和开关不同。名称条、三个文本框、运行开关、玩家槽位、滚动与 EMI 悬停各处相同，
 * 都住在这里；子类只需提供自己的图集、中部、开关和说明文字。</p>
 *
 * <p>坐标取自美术素材而不是计算得出，所以每张图保留自己的数值。某块面板坐在哪里，是本类提问、
 * 由子类回答的问题，而绘制、点击处理与提示框都走同一个答案——这正是避免面板画在一处、却对另一处
 * 的光标作出反应的原因。</p>
 *
 * <p>内容按 EMI 画配方槽位的方式绘制：一个图标，角上带数量。网格只是固定 3×3 的视口，用来观察端口
 * 持有的若干条目，因此它随滚轮滚动、点击时导轨跳转，与配方页面提供的交互一致。</p>
 */
public abstract class AbstractGPPortScreen extends AbstractContainerScreen<AbstractGPPortMenu> {

    // ---- 面板尺寸，全部以图集像素为单位 ----

    /** 三个自由输入框。 */
    protected static final int FIELD_X = 9;
    protected static final int FIELD_WIDTH = 61;
    protected static final int FIELD_HEIGHT = 9;
    protected static final int FIELD_MODE_Y = 33;
    protected static final int FIELD_CHANNEL_Y = 55;
    protected static final int FIELD_PRIORITY_Y = 77;
    protected static final int LABEL_GAP = 2;

    /** 端口名称，位于顶部中央的黑色条带里。 */
    protected static final int NAME_X = 70;
    protected static final int NAME_Y = 11;
    protected static final int NAME_WIDTH = 70;

    /** 容量读数，位于名称右侧。 */
    protected static final int CAPTION_X = 146;
    protected static final int CAPTION_Y = 9;

    /** 次级说明文字画得更小，好让两条都塞在各自标题下面。 */
    protected static final float CAPTION_SCALE = 0.75F;

    /**
     * 存储网格的滚动导轨，以面板坐标计。
     *
     * <p>导轨自己拥有几何与命中测试，所以这一行之外没有任何地方需要那些原始数字：绘制、点击和
     * 滚动到某一行都向该组件询问。</p>
     */
    private static final GPScrollRail RAIL = GPScrollRail.bordered(
            140, 28, 8, 58,
            0xFF8B8B8B, 0xFF373737, 0xFFC6C6C6, 10);

    /** 右上角开关区域的排布：每行两个，按模块顺序从左到右、从上到下。 */
    private static final int SWITCH_X = 154;
    private static final int SWITCH_Y = 27;
    private static final int SWITCH_COLUMNS = 2;
    private static final int SWITCH_STEP_X = 25;
    private static final int SWITCH_STEP_Y = 21;
    private static final int SWITCH_WIDTH = 21;
    private static final int SWITCH_HEIGHT = 17;
    private static final int SWITCH_SPRITE_U = 44;
    private static final int SWITCH_SPRITE_PRESSED_U = 65;

    private record PortSwitch(GPPortControl control, GPButton button) {
    }

    private final List<PortSwitch> switchButtons = new ArrayList<>();

    /**
     * 水平的能量槽体。
     *
     * <p>它坐在哪里按图集而定；格子的算法与机器窗口共用，因为两种槽体形状相同。</p>
     */
    protected static final int TROUGH_HEIGHT = GPEnergyTrough.HEIGHT;
    protected static final int TROUGH_SPRITE_U = 86;
    protected static final int TROUGH_SPRITE_WIDTH = 61;

    // ---- 运行开关 ----

    protected static final int RUN_X = 178;
    protected static final int RUN_WIDTH = 20;
    protected static final int RUN_HEIGHT = 9;
    protected static final int RUN_SPRITE_U = 0;
    protected static final int RUN_SPRITE_PRESSED_U = 22;
    /** 底板精灵为 22×11，20×9 的格子四周有一圈透明边距。 */
    protected static final int RUN_SPRITE_WIDTH = 22;
    protected static final int RUN_SPRITE_HEIGHT = 11;
    protected static final int RUN_SPRITE_DX = -1;
    protected static final int RUN_SPRITE_DY = -1;

    /**
     * 覆盖在图标层，与底板共用同一块 22×11 的足迹。
     *
     * <p>图标按底板尺寸绘制，四周带透明留白，所以可以直接以相同偏移叠在底板上，不必手工定位。
     * 端口参与时是绿色三箭头，不参与时是黄色暂停条。</p>
     */
    protected static final int RUN_ICON_U_RUN = 0;
    protected static final int RUN_ICON_U_STOP = 22;
    protected static final int RUN_ICON_WIDTH = 22;
    protected static final int RUN_ICON_HEIGHT = 11;

    // ---- 颜色 ----

    /** 直接画在浅色面板上的文字，需要更深的墨色才读得清。 */
    protected static final int INK_COLOUR = 0xFF404040;
    /** 白色，用于画在深色凹槽内的文字。 */
    protected static final int TEXT_COLOUR = 0xFFFFFFFF;
    /** 输入框的静止状态：暗灰，与编辑时的白色明显区分。 */
    protected static final int INACTIVE_TEXT_COLOUR = 0xFF8A8A8A;
    protected static final int LABEL_COLOUR = INK_COLOUR;
    protected static final int CAPTION_COLOUR = INK_COLOUR;

    // ---- 状态 ----

    /**
     * 四个可编辑输入框，各自记录它已发出但还没看到回音的值。
     *
     * <p>在 {@code init()} 里构建，因为输入框要拿本屏幕的字体，而字体只在屏幕初始化时才会赋值。
     * 回音记账跟着输入框走，因此不需要第二张表来保持同步。</p>
     */
    @Nullable
    private GPEchoField nameField;
    @Nullable
    private GPEchoField modeField;
    @Nullable
    private GPEchoField channelField;
    @Nullable
    private GPEchoField priorityField;
    private List<GPEchoField> fields = List.of();

    /** 存储网格的首个可见行。 */
    protected final GPStackGrid grid =
            new GPStackGrid(AbstractGPPortMenu.STORAGE_COLUMNS, AbstractGPPortMenu.STORAGE_ROWS);

    /**
     * 上一帧的光标位置，以面板坐标计。
     *
     * <p>记在这里是因为按键回调不携带坐标，而悬停代码在按下配方键时需要知道玩家正指着哪一堆。</p>
     */
    private double lastMouseX = -1;
    private double lastMouseY = -1;

    /**
     * 光标当前按住的是哪个键，没有时为 {@code -1}。
     *
     * <p>记在这里是因为屏幕没有别的办法询问：每个开关在被点击时都会画出按下态的面板，而渲染回调
     * 和控件类都不携带鼠标的按键状态。仅仅悬停并不是按下——曾经悬停就显示按下态，结果每个开关
     * 看起来都像被一直按住。</p>
     */
    private int heldButton = -1;

    protected AbstractGPPortScreen(AbstractGPPortMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = AbstractGPPortMenu.IMAGE_WIDTH;
        this.imageHeight = sheetHeight();
        buildSwitches();
        // 文本框在 init() 里构建，而不是这里：它们要拿本屏幕的字体，而字体只在屏幕初始化时才会
        // 赋值。此刻构建会传入 null，并在第一次渲染时崩溃。
    }

    /** 本窗口拥有哪些开关模块；按顺序自动排布，缺少的模块不占位。 */
    protected List<GPPortControl> controls() {
        return List.of(GPPortControl.values());
    }

    /** 本图集上开关底板所在的行。 */
    protected int switchPlateV() {
        return 178;
    }

    /** 本图集上某个开关图标所在的行。 */
    protected int switchIconV(GPPortControl control) {
        return switch (control) {
            case STACK_MODE -> 195;
            case ACTIVE -> 212;
            case ENERGY_CHANNEL -> 206;
        };
    }

    private void buildSwitches() {
        int index = 0;
        for (GPPortControl control : controls()) {
            int column = index % SWITCH_COLUMNS;
            int row = index / SWITCH_COLUMNS;
            GPButtonSprite plate = new GPButtonSprite(SWITCH_SPRITE_U, switchPlateV(),
                    SWITCH_WIDTH, SWITCH_HEIGHT, SWITCH_SPRITE_PRESSED_U);
            GPButtonSprite icon = new GPButtonSprite(SWITCH_SPRITE_U, switchIconV(control),
                    SWITCH_WIDTH, SWITCH_HEIGHT, SWITCH_SPRITE_PRESSED_U);
            GPButton button = new GPButton(plate, icon,
                    SWITCH_X + column * SWITCH_STEP_X, SWITCH_Y + row * SWITCH_STEP_Y,
                    () -> List.of(switchTooltip(control)));
            this.switchButtons.add(new PortSwitch(control, button));
            index++;
        }
    }

    private Component switchTooltip(GPPortControl control) {
        return switch (control) {
            case STACK_MODE -> this.menu.kind() == GPPortKind.GENERAL
                    ? Component.translatable(this.menu.isSingleCellMode()
                            ? "gui.goldenparadigm.port.split.on"
                            : "gui.goldenparadigm.port.split.off")
                    : Component.translatable(this.menu.isSingleCellMode()
                            ? "gui.goldenparadigm.port.stack.single"
                            : "gui.goldenparadigm.port.stack.multi");
            case ACTIVE -> Component.translatable(this.menu.isActivePort()
                    ? "gui.goldenparadigm.port.active.on"
                    : "gui.goldenparadigm.port.active.off");
            case ENERGY_CHANNEL -> this.channelTooltip();
        };
    }

    private Component channelTooltip() {
        boolean output = this.menu.mode() == GPPortMode.OUTPUT;
        boolean joins = this.menu.joinsEnergyChannel();
        String key;
        if (output) {
            key = joins ? "gui.goldenparadigm.port.channel.joins.dynamo"
                    : "gui.goldenparadigm.port.channel.isolated.dynamo";
        } else {
            key = joins ? "gui.goldenparadigm.port.channel.joins.hatch"
                    : "gui.goldenparadigm.port.channel.isolated.hatch";
        }
        return Component.translatable(key);
    }

    private int switchIconU(GPPortControl control) {
        return switch (control) {
            case STACK_MODE -> this.menu.isSingleCellMode() ? 44 : 65;
            case ACTIVE -> this.menu.isActivePort() ? 65 : 44;
            case ENERGY_CHANNEL -> this.menu.joinsEnergyChannel() ? 86 : 107;
        };
    }

    // ---- 由子类回答的部分 ----

    /**
     * 把某个文本字段的新值发给服务端。
     *
     * <p>默认什么都不做。实现侧在这里发送自己的文本数据包。</p>
     *
     * @param pos   端口位置
     * @param field 被编辑的字段
     * @param value 规范化之后的文本
     */
    protected void sendPortText(@NotNull BlockPos pos,
                                @NotNull GPPortField field,
                                @NotNull String value) {
    }

    /**
     * 把某个开关的翻转请求发给服务端。
     *
     * <p>默认什么都不做。实现侧在这里发送自己的开关数据包。</p>
     *
     * @param pos    端口位置
     * @param target 要翻转的开关
     */
    protected void sendPortToggle(@NotNull BlockPos pos, @NotNull GPPortToggleTarget target) {
    }

    /**
     * 把一次端口物品点击发给服务端。
     *
     * @param pos    端口位置
     * @param slot   真实物品槽位；{@code -1} 表示点击空网格
     * @param button 0 左键 / 1 右键
     * @param quick  shift 快速转移
     */
    protected void sendPortItemClick(@NotNull BlockPos pos, int slot,
                                     int button, boolean quick) {
    }

    /**
     * 查看器接缝的实现；默认 {@code null}，即「查看器缺席」。
     *
     * <p>由实现侧的端口窗口覆写并返回自己的适配器。返回 {@code null} 时本类不会去碰任何
     * 查看器类型，因此一个不带查看器的整合包也能打开端口窗口。</p>
     */
    @Nullable
    protected IGPPortScreenBridge emiBridge() {
        return null;
    }

    /** 本窗口绘制自身所用的图集。 */
    protected abstract ResourceLocation sheet();

    /** 该图集的面板有多高。 */
    protected abstract int sheetHeight();

    /** 窗口的中部：存储网格，或能量槽体。 */
    protected abstract void drawMiddle(GuiGraphics graphics);

    /** 按模块列表绘制本窗口的开关。 */
    protected void drawSwitches(GuiGraphics graphics, int mouseX, int mouseY) {
        for (PortSwitch entry : this.switchButtons) {
            GPButton button = entry.button();
            boolean held = isPressed(this.leftPos + button.x(), this.topPos + button.y(),
                    button.width(), button.height(), mouseX, mouseY);
            button.draw(graphics, sheet(), held, switchIconU(entry.control()),
                    switchIconV(entry.control()), this.leftPos, this.topPos);
        }
    }

    /**
     * 本窗口携带的开关，供提示框遍历使用。
     *
     * <p>每个按钮自带措辞，所以窗口只需要把它们列出来；运行开关由本类追加。</p>
     */
    protected List<GPButton> switches() {
        List<GPButton> buttons = new ArrayList<>(this.switchButtons.size());
        for (PortSwitch entry : this.switchButtons) {
            buttons.add(entry.button());
        }
        return buttons;
    }

    /**
     * 任何带提示框但不是开关的东西——槽体、格子。
     *
     * <p>默认：什么都不做。只有普通网格的窗口没有别的东西需要解释。</p>
     */
    protected void renderExtraTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
    }

    /** 消费一次落在本窗口某个开关上的点击。 */
    protected boolean clickSwitch(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        for (PortSwitch entry : this.switchButtons) {
            if (entry.button().hits(mouseX, mouseY, this.leftPos, this.topPos)) {
                toggle(entry.control().target());
                return true;
            }
        }
        return false;
    }

    /** 名称旁的容量读数。 */
    protected abstract void drawCapacity(GuiGraphics graphics);

    /** 本窗口是否会对内容翻页。 */
    protected boolean scrolls() {
        return true;
    }

    /** 本图集上运行开关底板所在的行。 */
    protected int runSpriteV() {
        return 178;
    }

    /** 本图集上运行开关图标所在的行。 */
    protected int runIconV() {
        return 189;
    }

    /** 运行开关所在的纵坐标。 */
    protected int runY() {
        return 95;
    }

    // ---- 初始化 ----

    private GPEchoField makeField(GPPortField field, String initial,
                                  GPEchoFieldKind kind) {
        // 输入框有标签但不画边框：面板已经画出了它所在的凹槽，再加一个框会让轮廓重叠。
        EditBox box = new EditBox(this.font, 0, 0, FIELD_WIDTH, FIELD_HEIGHT,
                Component.translatable("gui.goldenparadigm.port.field." + field.name().toLowerCase()));
        box.setMaxLength(AbstractGPPortBE.TEXT_LIMIT);
        box.setBordered(false);
        // 两种颜色：正在编辑的那个框用白色，其余用更暗的灰。不可编辑色正是未获焦点的框所用之色，
        // 所以静止状态应当设成它。
        box.setTextColor(TEXT_COLOUR);
        box.setTextColorUneditable(INACTIVE_TEXT_COLOUR);
        box.setValue(initial);
        // 打字只更新输入框；提交时服务端才会知道。
        box.setResponder(value -> {
        });
        return new GPEchoField(box, kind);
    }

    @Override
    protected void init() {
        super.init();
        this.nameField = makeNameField();
        // 优先级是这里唯一真正的数字计数器；模式与频道只是碰巧在分隔符之间含有数字，
        // 给它们加分组分隔符是错的。
        this.modeField = makeField(GPPortField.MODE,
                this.menu.modeText(), GPEchoFieldKind.TEXT);
        this.channelField = makeField(GPPortField.CHANNEL,
                this.menu.channelText(), GPEchoFieldKind.TEXT);
        this.priorityField = makeField(GPPortField.PRIORITY,
                displayedPriority(this.menu.priorityText()), GPEchoFieldKind.NUMBER);
        this.fields = List.of(this.nameField, this.modeField, this.channelField, this.priorityField);

        placeNameField();
        place(this.modeField, FIELD_MODE_Y);
        place(this.channelField, FIELD_CHANNEL_Y);
        place(this.priorityField, FIELD_PRIORITY_Y);
        this.grid.reset();
    }

    /**
     * 合成进行期间把频道输入框置灰。
     *
     * <p>输入框仍显示其值，也仍会在关闭时提交，但它拒绝获得焦点并吞掉输入——服务端同样拒绝这次修改，
     * 所以改动过的客户端什么也得不到。另外两个框保持可用：它们对匹配器还没有意义。</p>
     */
    private void refreshChannelLock() {
        if (this.channelField == null) {
            return;
        }
        boolean locked = this.menu.isChannelLocked();
        this.channelField.box().setEditable(!locked);
        this.channelField.box().setTextColor(locked ? INACTIVE_TEXT_COLOUR : TEXT_COLOUR);
    }

    /**
     * 重命名框，覆盖在名称条带上。
     *
     * <p>样式与三个计数器相同，但足迹不同：它铺满原先画标题的那条带，所以重命名是取代标签，
     * 而不是坐在标签旁边。</p>
     */
    private GPEchoField makeNameField() {
        EditBox box = new EditBox(this.font, 0, 0, NAME_WIDTH, this.font.lineHeight,
                Component.translatable("gui.goldenparadigm.port.name"));
        box.setMaxLength(AbstractGPPortBE.TEXT_LIMIT);
        box.setBordered(false);
        box.setTextColor(TEXT_COLOUR);
        box.setTextColorUneditable(INACTIVE_TEXT_COLOUR);
        box.setValue(this.menu.port() == null ? "" : this.menu.port().getDisplayName().getString());
        box.setResponder(value -> {
        });
        return new GPEchoField(box, GPEchoFieldKind.TEXT);
    }

    private void placeNameField() {
        if (this.nameField == null) {
            return;
        }
        EditBox box = this.nameField.box();
        box.setX(this.leftPos + NAME_X);
        box.setY(this.topPos + NAME_Y);
        this.addRenderableWidget(box);
    }

    private void place(@Nullable GPEchoField field, int y) {
        if (field == null) {
            return;
        }
        EditBox box = field.box();
        box.setX(this.leftPos + FIELD_X);
        box.setY(this.topPos + y);
        this.addRenderableWidget(box);
    }

    // ---- 文本框管线 ----

    private void commit() {
        // 加守卫是因为输入框只在 init() 之后才存在：一个从未初始化就被关闭的屏幕，
        // 否则会在这里去够它们。
        if (this.modeField == null || this.channelField == null || this.priorityField == null) {
            return;
        }
        commitName();
        send(GPPortField.MODE, this.modeField.box().getValue());
        send(GPPortField.CHANNEL, this.channelField.box().getValue());
        send(GPPortField.PRIORITY,
                canonicalPriority(this.priorityField.box().getValue()));
    }

    /**
     * 已存优先级的带分组形式；不是数字时返回文本本身。
     *
     * <p>输入框按玩家阅读的方式显示数字——{@code 1,600}——而端口保存的是普通整数。</p>
     */
    private static String displayedPriority(String stored) {
        Integer value = GPNumberInputFormat.parseInt(stored);
        return value == null ? AbstractGPPortBE.DEFAULT_TEXT : GPNumberInputFormat.group(value);
    }

    /**
     * 输入的优先级所代表的普通整数。
     *
     * <p>接受后缀（{@code 1.6k}、{@code 16M}）与分组分隔符，因为输入框会把这些回显出来。
     * 无法解析的文本校准为默认值 {@code 0}。</p>
     */
    private static String canonicalPriority(String typed) {
        Integer value = GPNumberInputFormat.parseInt(typed);
        return value == null ? AbstractGPPortBE.DEFAULT_TEXT : String.valueOf(value);
    }

    /** 把某个输入框的文本校准为该字段实际会保存的规范形式。 */
    private static String canonicalField(GPPortField field, String typed) {
        return switch (field) {
            case MODE, CHANNEL -> GPPortChannels.normalise(typed);
            case PRIORITY -> canonicalPriority(typed);
            case NAME -> typed;
        };
    }

    /**
     * 当名称与端口当前报告的不同时发送它。
     *
     * <p>与实体的显示名称比较，而不是与某个已存字符串比较：空输入框意味着“没有自定义名称”，
     * 它会回读为默认措辞，因此比较必须针对同一措辞进行。</p>
     */
    private void commitName() {
        AbstractGPPortBE port = this.menu.port();
        if (port == null || this.nameField == null) {
            return;
        }
        String typed = this.nameField.box().getValue();
        String shown = port.getDisplayName().getString();
        boolean clearing = typed.isBlank() && port.getCustomName() != null;
        boolean renaming = !typed.isBlank() && !typed.equals(shown);
        if (clearing || renaming) {
            // 清空的名称会回读为默认措辞，而不是空文本。
            this.nameField.sent(clearing ? "" : typed);
            sendPortText(port.getBlockPos(), GPPortField.NAME,
                    clearing ? "" : typed);
        }
    }

    private void send(GPPortField field, String value) {
        AbstractGPPortBE port = this.menu.port();
        GPEchoField held = fieldOf(field);
        if (port == null || held == null) {
            return;
        }
        String canonical = canonicalField(field, value);
        String display = field == GPPortField.PRIORITY
                ? displayedPriority(canonical) : canonical;
        if (!display.equals(held.box().getValue())) {
            held.box().setValue(display);
        }
        String current = switch (field) {
            case NAME -> port.getDisplayName().getString();
            case MODE -> port.modeText();
            case CHANNEL -> port.channelText();
            case PRIORITY -> port.priorityText();
        };
        if (!current.equals(canonical)) {
            // 也要与在途值比较：某次输入被拒绝后，输入框与端口会不一致，
            // 只看端口会把这次修正当成“没有变化”而什么都不发。
            if (held.matches(display)) {
                return;
            }
            // 以输入框将要显示的形式记录，而不是以发出的形式：回音比较的是显示文本，
            // 裸整数永远匹配不上 “1,600” 这样的分组，会让这个框永久卡在待定值上。
            held.sent(display);
            sendPortText(port.getBlockPos(), field, canonical);
        }
    }

    /** 某个传输字段对应的输入框，{@code init()} 之前为 {@code null}。 */
    @Nullable
    private GPEchoField fieldOf(GPPortField field) {
        return switch (field) {
            case NAME -> this.nameField;
            case MODE -> this.modeField;
            case CHANNEL -> this.channelField;
            case PRIORITY -> this.priorityField;
        };
    }

    @Override
    public void onClose() {
        commit();
        super.onClose();
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        this.heldButton = -1;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /**
     * 某个开关此刻是否被按下。
     *
     * <p>要求按住而非悬停：面板是按钮对一次点击的反馈，仅仅悬停就点亮它会让每个开关看起来像卡住了。
     * 光标还必须仍在面板之内——拖出去在视觉上就松开，这正是按钮的行为。</p>
     */
    protected boolean isPressed(int x, int y, int width, int height, int mouseX, int mouseY) {
        return this.heldButton >= 0 && over(x, y, width, height, mouseX, mouseY);
    }

    /** 某个点是否落在矩形内。 */
    private static boolean over(int x, int y, int width, int height, int mouseX, int mouseY) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    /** 光标是否在某个开关上，供点击处理与其提示框使用。 */
    protected boolean hits(int x, int y, double mouseX, double mouseY) {
        return over(x, y, AbstractGPPortScreen.TROUGH_SPRITE_WIDTH, AbstractGPPortScreen.TROUGH_HEIGHT, (int) mouseX, (int) mouseY);
    }

    /** 把开关的翻转发给服务端，再让新状态回传。 */
    protected void toggle(GPPortToggleTarget target) {
        AbstractGPPortBE port = this.menu.port();
        if (port != null) {
            sendPortToggle(port.getBlockPos(), target);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        this.heldButton = button;
        boolean insideField = false;
        for (GPEchoField field : this.fields) {
            if (field.box().isMouseOver(mouseX, mouseY)) {
                insideField = true;
                break;
            }
        }
        if (!insideField) {
            commit();
            // 通过屏幕而不是输入框来清除：Screen 自己保存着指向焦点监听器的指针，
            // 只清空输入框会让它变成陈旧引用，之后再点同一个框会被忽略，因为屏幕以为它仍有焦点。
            this.setFocused(null);
        }

        // 物品端口上的左/右键与 shift 先按物品交互处理，再退回查看器的点击行为。
        if (clickPortItem(mouseX, mouseY, button)) {
            return true;
        }

        // 点在某堆上属于 EMI，这不是面板点击：左键查配方，右键查用途。
        if (clickStack(mouseX, mouseY, button)) {
            return true;
        }

        if (clickSwitch(mouseX, mouseY, button)) {
            return true;
        }

        // 点击导轨会跳到该位置，就像页面滚动条那样。
        if (button == 0 && scrolls()
                && RAIL.hits(mouseX, mouseY, this.leftPos, this.topPos)) {
            scrollTo(mouseY);
            return true;
        }

        // 运行开关翻转参与状态；服务端应用改动并回报。
        if (button == 0 && runButton().hits(mouseX, mouseY, this.leftPos, this.topPos)) {
            toggle(GPPortToggleTarget.ENABLED);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // R 与 U 只有在光标位于某堆之上、且没有文本框获得焦点时才有意义——
        // 否则在输入框里打一个 "r" 就会打开配方页面。
        if (!this.fields.isEmpty() && !anyFieldFocused() && keyOverStack(keyCode, scanCode)) {
            return true;
        }
        IGPPortScreenBridge bridge = emiBridge();
        if (this.getFocused() == null
                && bridge != null
                && bridge.isFavoriteKey(keyCode, scanCode)
                && favoriteHovered()) {
            return true;
        }
        if (keyCode == 257 || keyCode == 335) {
            for (GPEchoField field : this.fields) {
                if (field.box().isFocused()) {
                    commit();
                    this.setFocused(null);
                    return true;
                }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ---- 悬停与配方查找 ----

    /** 存储网格中某个可见格子（从左上角起算）的屏幕 X 坐标。 */
    private int gridSlotX(int cell) {
        int column = cell % AbstractGPPortMenu.STORAGE_COLUMNS;
        return this.leftPos + AbstractGPPortMenu.STORAGE_X
                + column * AbstractGPPortMenu.SLOT_STEP + 1;
    }

    /** 存储网格中某个可见格子（从左上角起算）的屏幕 Y 坐标。 */
    private int gridSlotY(int cell) {
        int row = cell / AbstractGPPortMenu.STORAGE_COLUMNS;
        return this.topPos + AbstractGPPortMenu.STORAGE_Y + row * AbstractGPPortMenu.SLOT_STEP;
    }

    /**
     * 光标落在存储网格的哪个条目上，没有则为 {@code -1}。
     *
     * <p>网格是按普通图标绘制的，而不是 EMI 控件，所以悬停必须在这里手工解析：只有真正画出来的条目
     * 才能被悬停，这就是下标以内容数量为界、而不是以格子数为界的原因。</p>
     */
    private int hoveredStack(double mouseX, double mouseY) {
        if (!scrolls()) {
            return -1;
        }
        List<GPRecipeStack> rows = contents();
        int[] cells = cellOfEntry(rows);
        for (int cell = 0; cell < AbstractGPPortMenu.STORAGE_CELLS; cell++) {
            int x = gridSlotX(cell);
            int y = gridSlotY(cell);
            if (mouseX >= x && mouseX < x + AbstractGPPortMenu.SLOT_SIZE
                    && mouseY >= y && mouseY < y + AbstractGPPortMenu.SLOT_SIZE) {
                int absolute = this.grid.windowStart() + cell;
                for (int index = 0; index < cells.length; index++) {
                    if (cells[index] == absolute) {
                        return index;
                    }
                }
                return -1;
            }
        }
        return -1;
    }

    /**
     * 每个条目起始的格子，使用与网格相同的遍历方式。
     *
     * <p>共用而不是各自计算：悬停曾经假设一个条目占一格，于是一旦某条目跨占多格，两者就不一致——
     * 画出来的网格与提示框指向不同条目，而最初几格之后的内容根本悬停不到。</p>
     */
    private int[] cellOfEntry(List<GPRecipeStack> rows) {
        int[] cells = new int[rows.size()];
        int perSlot = Math.max(1, this.menu.slotLimit());
        boolean single = this.menu.isSingleCellMode();
        int cursor = 0;
        for (int index = 0; index < rows.size(); index++) {
            cells[index] = cursor;
            cursor += spanOf(rows.get(index), perSlot, single);
        }
        return cells;
    }

    /** 一个条目占多少格。 */
    protected static int spanOf(GPRecipeStack stack, int perSlot, boolean single) {
        if (single) {
            return 1;
        }
        long span = (stack.amount() + perSlot - 1) / perSlot;
        return (int) Math.clamp(span, 1L, AbstractGPPortMenu.STORAGE_CELLS);
    }

    protected List<GPRecipeStack> contents() {
        return this.menu.contents();
    }

    /** 某个条目的中性视图；查看器缺失或无法构建时为 {@code null}。 */
    @Nullable
    private IGPStackIngredientView ingredientOf(GPRecipeStack stack) {
        IGPStackIngredientView converted = null;
        if (this.minecraft != null) {
            converted = GPStackCell.ingredient(stack,
                    this.minecraft.level == null ? null : this.minecraft.level.registryAccess());
        }
        return converted == null || converted.isEmpty()
                ? GPStackCell.ingredientOf(stack) : converted;
    }

    /**
     * 显示这一堆自身的提示框，与 EMI 在配方页面里显示的相同。
     *
     * <p>从 EMI 堆叠构建而不是从物品构建，这样流体或化学品得到的是它在那边会有的提示框，
     * 而不是一个光秃秃的名字。</p>
     */
    protected void renderStackTooltip(GuiGraphics graphics, int mouseX, int mouseY) {
        int index = hoveredStack(mouseX, mouseY);
        if (index < 0) {
            return;
        }
        GPRecipeStack stack = contents().get(index);
        if (this.minecraft != null) {
            graphics.renderComponentTooltip(this.font,
                    GPStackCell.tooltip(stack,
                            this.minecraft.level == null ? null : this.minecraft.level.registryAccess()),
                    mouseX, mouseY);
        }
    }

    /**
     * 运行开关。
     *
     * <p>光标应答的格子是可见的 20×9 按钮；精灵每边都大一个像素，因为美术自带透明边距，
     * 所以它们以同一原点绘制，边距挂在外侧。把命中框留在格子上，才能让点击、提示框和面板
     * 对按钮位置的判断保持一致。</p>
     */
    protected GPButton runButton() {
        return new GPButton(
                new GPButtonSprite(RUN_SPRITE_U, runSpriteV(),
                        RUN_SPRITE_WIDTH, RUN_SPRITE_HEIGHT, RUN_SPRITE_PRESSED_U),
                new GPButtonSprite(RUN_ICON_U_RUN, runIconV(),
                        RUN_ICON_WIDTH, RUN_ICON_HEIGHT, RUN_ICON_U_STOP),
                RUN_X, runY(),
                () -> List.of(Component.translatable(this.menu.port() != null
                        && this.menu.port().isEnabled()
                        ? "gui.goldenparadigm.port.running.on"
                        : "gui.goldenparadigm.port.running.off")));
    }

    /** 运行开关的面板与图标，取自本窗口自己的图集。 */
    protected void drawRunButton(GuiGraphics graphics, int mouseX, int mouseY) {
        GPButton button = runButton();
        boolean held = isPressed(this.leftPos + button.x(), this.topPos + button.y(),
                RUN_WIDTH, RUN_HEIGHT, mouseX, mouseY);
        // 精灵每边都大一个像素；边距挂在命中框之外。
        int x = this.leftPos + button.x() + RUN_SPRITE_DX;
        int y = this.topPos + button.y() + RUN_SPRITE_DY;
        boolean enabled = this.menu.port() != null && this.menu.port().isEnabled();
        graphics.blit(sheet(), x, y,
                held ? RUN_SPRITE_PRESSED_U : RUN_SPRITE_U, runSpriteV(),
                RUN_SPRITE_WIDTH, RUN_SPRITE_HEIGHT);
        graphics.blit(sheet(), x, y,
                enabled ? RUN_ICON_U_RUN : RUN_ICON_U_STOP, runIconV(),
                RUN_ICON_WIDTH, RUN_ICON_HEIGHT);
    }

    /** 当前是否有任一文本框获得焦点。 */
    private boolean anyFieldFocused() {
        for (GPEchoField field : this.fields) {
            if (field.box().isFocused()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 为光标下的堆叠打开配方或用途，前提是按下的正是查看器绑定的键。
     *
     * <p>经 {@code emiBridge()} 询问绑定，而不是硬比 R 与 U：它们只是默认值，改过键的玩家否则在这里
     * 什么也得不到。鼠标位置从屏幕读取而不是传入，因为按键不携带坐标。</p>
     *
     * @return 按键是否已被处理，以免它再传到后面的面板
     */
    private boolean keyOverStack(int keyCode, int scanCode) {
        IGPPortScreenBridge bridge = emiBridge();
        if (bridge == null) {
            return false;
        }
        int index = hoveredStack(this.lastMouseX, this.lastMouseY);
        if (index < 0) {
            return false;
        }
        IGPStackIngredientView ingredient = ingredientOf(contents().get(index));
        if (ingredient == null) {
            return false;
        }
        if (bridge.isViewRecipesKey(keyCode, scanCode)) {
            bridge.displayRecipes(ingredient);
            return true;
        }
        if (bridge.isViewUsesKey(keyCode, scanCode)) {
            bridge.displayUses(ingredient);
            return true;
        }
        return false;
    }

    /**
     * 物品端口上的点击：展示堆叠上的左/右键与 shift，以及空网格上的放置。
     *
     * <p>只处理物品堆叠；总成里的流体、化学品与要素仍沿用鼠标查看配方的行为。</p>
     */
    private boolean clickPortItem(double mouseX, double mouseY, int button) {
        if (button != 0 && button != 1) {
            return false;
        }
        AbstractGPPortBE port = this.menu.port();
        GPPortKind kind = this.menu.kind();
        if (port == null || (kind != GPPortKind.ITEM && kind != GPPortKind.GENERAL)) {
            return false;
        }
        boolean quick = hasShiftDown();
        int index = hoveredStack(mouseX, mouseY);
        if (index >= 0) {
            List<GPRecipeStack> rows = contents();
            if (index >= rows.size() || rows.get(index).kind() != GPRecipeStackKind.ITEM) {
                return false;
            }
            int slot = this.menu.itemSlotAtContent(index);
            if (slot < 0) {
                return false;
            }
            sendPortItemClick(port.getBlockPos(), slot, button, quick);
            return true;
        }
        if (quick || this.menu.getCarried().isEmpty()
                || !clickedEmptyGridCell(mouseX, mouseY)) {
            return false;
        }
        sendPortItemClick(port.getBlockPos(), -1, button, false);
        return true;
    }

    /** 光标是否落在 3×3 网格里没有被任何条目占据的格子上。 */
    private boolean clickedEmptyGridCell(double mouseX, double mouseY) {
        if (!scrolls()) {
            return false;
        }
        int cell = -1;
        for (int index = 0; index < AbstractGPPortMenu.STORAGE_CELLS; index++) {
            int x = gridSlotX(index);
            int y = gridSlotY(index);
            if (mouseX >= x && mouseX < x + AbstractGPPortMenu.SLOT_SIZE
                    && mouseY >= y && mouseY < y + AbstractGPPortMenu.SLOT_SIZE) {
                cell = index;
                break;
            }
        }
        if (cell < 0) {
            return false;
        }
        List<GPRecipeStack> rows = contents();
        int[] starts = cellOfEntry(rows);
        int perSlot = Math.max(1, this.menu.slotLimit());
        boolean single = this.menu.isSingleCellMode();
        int absolute = this.grid.windowStart() + cell;
        for (int index = 0; index < rows.size(); index++) {
            int span = spanOf(rows.get(index), perSlot, single);
            if (absolute >= starts[index] && absolute < starts[index] + span) {
                return false;
            }
        }
        return true;
    }

    /**
     * 按查看器的方式回应点击某堆：左键查配方，右键查用途。
     *
     * <p>返回点击是否已被消费，这样窗口就不会再把它当成对后面面板的点击。</p>
     */
    private boolean clickStack(double mouseX, double mouseY, int button) {
        if (button != 0 && button != 1) {
            return false;
        }
        IGPPortScreenBridge bridge = emiBridge();
        if (bridge == null) {
            return false;
        }
        int index = hoveredStack(mouseX, mouseY);
        if (index < 0) {
            return false;
        }
        IGPStackIngredientView ingredient = ingredientOf(contents().get(index));
        if (ingredient == null) {
            return false;
        }
        if (button == 0) {
            bridge.displayRecipes(ingredient);
        } else {
            bridge.displayUses(ingredient);
        }
        return true;
    }

    // ---- 滚动 ----

    /** 当前内容所需的行数。 */
    protected int totalRows() {
        return Math.max(1, this.grid.totalRows(contents().size()));
    }

    protected int maxScrollRow() {
        return this.grid.maxScrollRow(contents().size());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!scrolls() || scrollY == 0.0D) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        // 一档滚一行：短列表只需轻推，长列表因为滚轮会连发也依然走得快。
        this.grid.scrollBy(scrollY > 0 ? -1 : 1, contents().size());
        return true;
    }

    /** 跳到 {@code mouseY} 之下那一行，供点击导轨使用。 */
    protected void scrollTo(double mouseY) {
        if (maxScrollRow() <= 0) {
            this.grid.reset();
            return;
        }
        double progress = RAIL.fractionAt(mouseY, this.topPos);
        this.grid.scrollTo(progress, contents().size());
    }

    // ---- 绘制 ----

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.lastMouseX = mouseX;
        this.lastMouseY = mouseY;
        refreshChannelLock();
        syncChannelEcho();
        renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        renderStackTooltip(graphics, mouseX, mouseY);
        // 每个开关都自带说明；运行开关是本类自己拥有的，子类再把它们自己的加进同一次遍历。
        List<GPButton> buttons = new ArrayList<>(switches());
        buttons.add(runButton());
        GPButton.renderTooltips(graphics, this.font, buttons, mouseX, mouseY,
                this.leftPos, this.topPos);
        renderExtraTooltips(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(sheet(), this.leftPos, this.topPos, 0, 0,
                this.imageWidth, this.imageHeight);
        drawLabels(graphics);
        drawMiddle(graphics);
        drawRunButton(graphics, mouseX, mouseY);
        drawSwitches(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics graphics, int mouseX, int mouseY) {
        // 这里姿势已经平移到面板原点，所以这些使用面板坐标。
        drawCapacity(graphics);
    }

    /**
     * 服务端规范化之后，把已存的频道写回输入框。
     *
     * <p>打错的列表会在保存时被修正为 {@code 0}，没有这一步，输入框会一直显示那个错误，而端口实际
     * 按通配符工作。只在输入框没有被编辑时才重写，因此修正永远不会和光标打架。</p>
     */
    private void syncChannelEcho() {
        if (this.channelField == null || this.channelField.box().isFocused()) {
            return;
        }
        AbstractGPPortBE port = this.menu.port();
        if (port == null) {
            return;
        }
        echo(this.modeField, port.modeText());
        echo(this.channelField, port.channelText());
        echo(this.priorityField, displayedPriority(port.priorityText()));

        if (this.nameField != null && !this.nameField.box().isFocused()) {
            String shown = port.getDisplayName().getString();
            // 清空后的名称会回读为方块的默认措辞，所以这趟往返是以自定义名称消失来确认的，
            // 而不是靠文本相符。
            this.nameField.echo(shown, pending -> pending.isEmpty()
                    ? port.getCustomName() == null
                    : shown.equals(pending));
        }
    }

    /**
     * 把某个输入框的已存值写进它的框，除非还有值在途。
     *
     * <p>在途记账由共用的 {@link GPEchoField} 负责：输入框保留玩家打出的文本，直到端口回报为止，
     * 而到来的不同值意味着服务端做了规范化，于是它作为修正落地。</p>
     */
    private void echo(@Nullable GPEchoField field, String stored) {
        if (field == null) {
            return;
        }
        field.echo(stored);
    }

    private void drawLabels(GuiGraphics graphics) {
        // 比输入框自身顶边再低一个像素：图集从 y-1 开始画它的凹槽，
        // 让说明文字紧贴上去看起来像是碰到了。
        int nudge = 1;
        drawCentred(graphics, Component.translatable("gui.goldenparadigm.port.field.mode"),
                FIELD_MODE_Y - LABEL_GAP - this.font.lineHeight + nudge);
        drawCentred(graphics, Component.translatable("gui.goldenparadigm.port.field.channel"),
                FIELD_CHANNEL_Y - LABEL_GAP - this.font.lineHeight + nudge);
        drawCentred(graphics, Component.translatable("gui.goldenparadigm.port.field.priority"),
                FIELD_PRIORITY_Y - LABEL_GAP - this.font.lineHeight + nudge);
    }

    private void drawCentred(GuiGraphics graphics, Component text, int y) {
        int textWidth = this.font.width(text);
        graphics.drawString(this.font, text,
                this.leftPos + FIELD_X + (FIELD_WIDTH - textWidth) / 2, this.topPos + y,
                LABEL_COLOUR, false);
    }

    // ---- 共用绘制 ----

    /**
     * 存储网格的可见切片。
     *
     * <p>只画有内容的格子：图集画出的边框已经标明了网格，空框只会增加噪点。</p>
     *
     * <p>一个条目占多少格是堆叠模式的全部效果。单格模式下每个条目只占一格，网格就是普通的
     * 行优先列表。多格模式下条目占据所需的格数，按数量除以每格上限向上取整——每格 64 的总线里
     * 一堆 64 占一格，一堆 192 占三格。</p>
     */
    protected void drawStacks(GuiGraphics graphics) {
        List<GPRecipeStack> rows = contents();
        if (rows.isEmpty()) {
            return;
        }

        int perSlot = Math.max(1, this.menu.slotLimit());
        boolean single = this.menu.isSingleCellMode();
        int capacity = AbstractGPPortMenu.STORAGE_CELLS;

        // 遍历条目，为每个预留它声称的格数，并在可见窗口填满时停下。
        // `cursor` 是当前正在布局的条目的第一格。
        int cursor = 0;
        int drawn = 0;
        for (GPRecipeStack stack : rows) {
            if (drawn >= capacity) {
                break;
            }
            int span = spanOf(stack, perSlot, single);
            // 跳过可见窗口之上的条目，并裁剪从窗口内开始的那个。
            if (cursor + span <= this.grid.windowStart()) {
                cursor += span;
                continue;
            }
            // 图标放在条目第一个可见的格子里；它跨越的其余格子保留但留空。
            // 在每一格里都画它，会让同一个条目变成好几个相同的图标，看起来像是同种东西的几堆。
            int firstVisible = Math.max(cursor, this.grid.windowStart());
            int lastVisible = Math.min(cursor + span, this.grid.windowEnd());
            if (firstVisible < lastVisible) {
                int windowCell = firstVisible - this.grid.windowStart();
                drawStack(graphics, stack, gridSlotX(windowCell), gridSlotY(windowCell));
                drawn += lastVisible - firstVisible;
            }
            cursor += span;
        }
    }

    /** 一堆：通过 EMI 画的图标，然后角上带数量，与 EMI 画槽位的方式一致。 */
    protected void drawStack(GuiGraphics graphics, GPRecipeStack stack, int x, int y) {
        GPStackCell.draw(graphics, this.font, stack, x, y, true);
    }

    /** 把光标下的条目送进查看器的收藏夹；没有可收藏的栈时返回 false。 */
    private boolean favoriteHovered() {
        IGPPortScreenBridge bridge = emiBridge();
        if (bridge == null) {
            return false;
        }
        int index = hoveredStack(this.lastMouseX, this.lastMouseY);
        if (index < 0) {
            return false;
        }
        IGPStackIngredientView ingredient = ingredientOf(contents().get(index));
        if (ingredient == null || ingredient.isEmpty()) {
            return false;
        }
        bridge.addFavorite(ingredient);
        return true;
    }

    /** 网格旁的导轨：一条轨道加一个标记，标记长度表示能装下多少。 */
    protected void drawRail(GuiGraphics graphics) {
        RAIL.draw(graphics, totalRows(), AbstractGPPortMenu.STORAGE_ROWS, this.grid.scrollRow(),
                this.leftPos, this.topPos);
    }

    /**
     * 水平的能量槽体，按机器自身槽体所用的同一套步进点亮。
     *
     * <p>格子的算法与机器窗口共用，所以端口的条与机器的条同步推进，而不是一个平滑填充、
     * 另一个跳变。</p>
     */
    protected void drawTrough(GuiGraphics graphics, int x, int y, int spriteV) {
        GPEnergyTrough.draw(graphics, sheet(), x, y, TROUGH_SPRITE_U, spriteV,
                this.menu.energyStored(), this.menu.energyCapacity());
    }

    /**
     * 解释槽体：存了多少，以及该部件能装多少。
     *
     * <p>总成需要这个，因为它的窗口没有空间放专用能量舱室在槽体下方印的那几行说明——
     * 总成会在那些位置报出自己的字节与种类上限。</p>
     */
    protected void renderTroughTooltip(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        if (!hits(x, y, mouseX, mouseY)) {
            return;
        }
        graphics.renderTooltip(this.font,
                Component.translatable("gui.goldenparadigm.port.energy.stored_value",
                        GPEnergyFormat.formatWithUnit(this.menu.energyStored(), "FE"),
                        GPEnergyFormat.formatWithUnit(this.menu.energyCapacity(), "FE")),
                mouseX, mouseY);
    }
}
