package net.fodoth.skina.goldenparadigm.api.novel.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fodoth.skina.goldenparadigm.api.novel.GPNovelBook;
import net.fodoth.skina.goldenparadigm.api.novel.GPNovelLink;
import net.fodoth.skina.goldenparadigm.api.novel.GPNovelPage;
import net.fodoth.skina.goldenparadigm.impl.client.novel.GPNovelProgress;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * 对开本小说书阅读界面。
 *
 * <p>左右两页直接使用原版手册的狗书贴图：左页从 {@code bookleftdog.png} 的 u=50 开始取
 * 206×200，右页取 {@code bookrightdog.png} 的 0..205。整个书本和文字按窗口大小等比缩放：
 * 以 640×360 的逻辑窗口为参考，此时书本占 556×270；其它尺寸按较小的一边同比缩放，
 * 因此不论 Minecraft 的全局 GUI 缩放是多少，书在物理屏幕上的占屏比例一致且始终完整显示。</p>
 *
 * <p>翻页按钮使用预生成的 {@code novel_arrows.png}（左/右、普通/悬停四格），章节按钮使用
 * {@code npcbook.png} 的精灵；不绘制原版按钮底板。不能使用的按钮直接隐藏。</p>
 */
public class GPNovelScreen extends Screen {

    /** 参考窗口（逻辑像素）。2560×1440、GUI 缩放 4 时正好是 640×360。 */
    private static final float REFERENCE_WIDTH = 640.0F;
    private static final float REFERENCE_HEIGHT = 360.0F;
    /** 在参考窗口上，书本相对原始 206×200 两页的放大倍数。 */
    private static final float GEOMETRY_SCALE = 1.35F;
    private static final float MIN_FIT = 0.01F;

    private static final ResourceLocation BOOK_LEFT = ResourceLocation.fromNamespaceAndPath(
            "goldenparadigm", "textures/gui/bookleftdog.png");
    private static final ResourceLocation BOOK_RIGHT = ResourceLocation.fromNamespaceAndPath(
            "goldenparadigm", "textures/gui/bookrightdog.png");
    private static final ResourceLocation BOOK_LEFT_TINT = ResourceLocation.fromNamespaceAndPath(
            "goldenparadigm", "textures/gui/bookleftdog_tint.png");
    private static final ResourceLocation BOOK_RIGHT_TINT = ResourceLocation.fromNamespaceAndPath(
            "goldenparadigm", "textures/gui/bookrightdog_tint.png");
    private static final ResourceLocation BUTTONS = ResourceLocation.fromNamespaceAndPath(
            "goldenparadigm", "textures/gui/npcbook.png");
    private static final ResourceLocation BUTTONS_TINT = ResourceLocation.fromNamespaceAndPath(
            "goldenparadigm", "textures/gui/npcbook_tint.png");
    private static final ResourceLocation ARROWS = ResourceLocation.fromNamespaceAndPath(
            "goldenparadigm", "textures/gui/novel_arrows.png");
    private static final ResourceLocation ARROWS_TINT = ResourceLocation.fromNamespaceAndPath(
            "goldenparadigm", "textures/gui/novel_arrows_tint.png");

    private static final int BASE_BOOK_HEIGHT = 200;
    private static final int BASE_PAGE_WIDTH = 206;
    private static final int BASE_LEFT_TEXT_INSET = 16;
    private static final int BASE_RIGHT_TEXT_INSET = 14;
    private static final int BASE_PAGE_TOP = 12;
    private static final int BASE_TEXT_WIDTH = 174;
    private static final int BASE_CONTENT_HEIGHT = 158;
    private static final int BASE_BODY_TOP = 14;
    private static final int BASE_PAGE_NUMBER_Y = 174;
    private static final int BASE_RULE_Y = 11;
    private static final int BASE_BUTTON_Y = 172;
    private static final int BASE_PAGE_BUTTON_MARGIN = 24;
    private static final int BASE_CHAPTER_GAP = 24;
    private static final int BASE_ROW_HEIGHT = 9;
    private static final int BASE_INDENT = 8;
    private static final int BASE_BULLET = 3;
    private static final int BASE_LINK_GAP = 4;
    private static final int BASE_PAGE_NUMBER_GAP = 4;
    private static final int BASE_PAGE_ARROW_W = 18;
    private static final int BASE_PAGE_ARROW_H = 12;
    private static final int BASE_CHAPTER_W = 11;
    private static final int BASE_CHAPTER_H = 12;
    private static final int BASE_IMAGE_SIZE = 96;
    private static final int BASE_DEDICATE_TEXT_Y = 40;
    private static final int BASE_DEDICATE_IMAGE_OFFSET = 3;
    private static final int BASE_DEDICATE_GAP = 8;
    private static final int BASE_DEDICATE_TITLE_GAP = 14;

    private static final float BASE_BODY_SCALE = 1.0F;
    private static final float BASE_TITLE_SCALE = 1.2F;

    /** 预先做好的箭头图集：左普通、左悬停、右普通、右悬停，各 18×12。 */
    private static final int PAGE_ARROW_PREV_U = 0;
    private static final int PAGE_ARROW_PREV_HOVER_U = 20;
    private static final int PAGE_ARROW_NEXT_U = 40;
    private static final int PAGE_ARROW_NEXT_HOVER_U = 60;
    private static final int PAGE_ARROW_SRC_W = 18;
    private static final int PAGE_ARROW_SRC_H = 12;
    private static final int ARROW_TEXTURE_W = 80;
    private static final int ARROW_TEXTURE_H = 12;

    private static final int CHAPTER_U = 0;
    private static final int CHAPTER_HOVER_U = 11;
    private static final int CHAPTER_V_PREVIOUS = 0;
    private static final int CHAPTER_V_CONTENTS = 12;
    private static final int CHAPTER_V_NEXT = 24;
    private static final int CHAPTER_SRC_W = 11;
    private static final int CHAPTER_SRC_H = 12;

    private static final int INK = 0xFF2B1B10;
    private static final int PAGE_NUMBER_INK = 0xFF5A4632;
    private static final int RULE = 0xFF000000;
    private static final int DEFAULT_LINK_HOVER = 0x30FFAA00;

    private final GPNovelBook book;
    private int page;

    private Button previousPage;
    private Button nextPage;
    private Button contents;
    private Button previousChapter;
    private Button nextChapter;

    public GPNovelScreen(@NotNull GPNovelBook book) {
        super(book.title());
        this.book = book;
        this.page = GPNovelProgress.load(book);
    }

    public static void open(@NotNull GPNovelBook book) {
        Minecraft.getInstance().setScreen(new GPNovelScreen(book));
    }

    /* ---- 窗口自适应尺寸 ---- */

    /** 相对 640×360 参考窗口的缩放；与全局 GUI 缩放无关，因为 width/height 已经是逻辑像素。 */
    private float fit() {
        return Math.max(MIN_FIT,
                Math.min(this.width / REFERENCE_WIDTH, this.height / REFERENCE_HEIGHT));
    }

    private float geometry() {
        return fit() * GEOMETRY_SCALE;
    }

    private float bodyTextScale() {
        return fit() * BASE_BODY_SCALE;
    }

    private float titleTextScale() {
        return fit() * BASE_TITLE_SCALE;
    }

    private int scaled(int base) {
        return Math.round(base * geometry());
    }

    private int minimum(int base) {
        return Math.max(1, scaled(base));
    }

    private int bookWidth() {
        return pageWidth() * 2;
    }

    private int bookHeight() {
        return minimum(BASE_BOOK_HEIGHT);
    }

    private int pageWidth() {
        return minimum(BASE_PAGE_WIDTH);
    }

    private int pageTop() {
        return scaled(BASE_PAGE_TOP);
    }

    private int leftTextInset() {
        return minimum(BASE_LEFT_TEXT_INSET);
    }

    private int rightTextInset() {
        return minimum(BASE_RIGHT_TEXT_INSET);
    }

    private int textWidth() {
        return minimum(BASE_TEXT_WIDTH);
    }

    private int contentHeight() {
        return minimum(BASE_CONTENT_HEIGHT);
    }

    private int bodyTop() {
        return scaled(BASE_BODY_TOP);
    }

    private int pageNumberY() {
        return scaled(BASE_PAGE_NUMBER_Y);
    }

    private int ruleY() {
        return scaled(BASE_RULE_Y);
    }

    private int hanziWidth() {
        return Math.max(1, Math.round(8.0F * bodyTextScale()));
    }

    private int halfHanziWidth() {
        return Math.max(1, Math.round(4.0F * bodyTextScale()));
    }

    private int titleRuleInset() {
        return hanziWidth();
    }

    private int leftPageShift() {
        return hanziWidth();
    }

    private int buttonY() {
        return scaled(BASE_BUTTON_Y);
    }

    private int pageButtonMargin() {
        return scaled(BASE_PAGE_BUTTON_MARGIN);
    }

    private int chapterGap() {
        return scaled(BASE_CHAPTER_GAP);
    }

    private int rowHeight() {
        return Math.max(1, (int) (BASE_ROW_HEIGHT * geometry()));
    }

    private int indent() {
        return scaled(BASE_INDENT);
    }

    private int bullet() {
        return minimum(BASE_BULLET);
    }

    private int linkGap() {
        return scaled(BASE_LINK_GAP);
    }

    private int pageNumberGap() {
        return scaled(BASE_PAGE_NUMBER_GAP);
    }

    private int pageArrowWidth() {
        return minimum(BASE_PAGE_ARROW_W);
    }

    private int pageArrowHeight() {
        return minimum(BASE_PAGE_ARROW_H);
    }

    private int chapterWidth() {
        return minimum(BASE_CHAPTER_W);
    }

    private int chapterHeight() {
        return minimum(BASE_CHAPTER_H);
    }

    private int imageSize() {
        return minimum(BASE_IMAGE_SIZE);
    }

    private int bookLeft() {
        return (this.width - bookWidth()) / 2;
    }

    private int bookTop() {
        return (this.height - bookHeight()) / 2;
    }

    @Override
    protected void init() {
        int left = bookLeft();
        int top = bookTop();
        int center = left + bookWidth() / 2;
        int buttonY = top + buttonY() + halfHanziWidth();
        int arrowW = pageArrowWidth();
        int arrowH = pageArrowHeight();
        int chapterW = chapterWidth();
        int chapterH = chapterHeight();
        int margin = pageButtonMargin();
        int gap = chapterGap();

        this.previousPage = this.addRenderableWidget(new NovelButton(
                left + margin, buttonY, arrowW, arrowH,
                ARROWS, PAGE_ARROW_PREV_U, 0, PAGE_ARROW_PREV_HOVER_U,
                PAGE_ARROW_SRC_W, PAGE_ARROW_SRC_H, ARROW_TEXTURE_W, ARROW_TEXTURE_H,
                ARROWS_TINT, this.book.accent(),
                Component.translatable("gui.goldenparadigm.novel.previous_page"),
                button -> turn(-1)));
        this.nextPage = this.addRenderableWidget(new NovelButton(
                left + bookWidth() - margin - arrowW, buttonY, arrowW, arrowH,
                ARROWS, PAGE_ARROW_NEXT_U, 0, PAGE_ARROW_NEXT_HOVER_U,
                PAGE_ARROW_SRC_W, PAGE_ARROW_SRC_H, ARROW_TEXTURE_W, ARROW_TEXTURE_H,
                ARROWS_TINT, this.book.accent(),
                Component.translatable("gui.goldenparadigm.novel.next_page"),
                button -> turn(1)));
        this.previousChapter = this.addRenderableWidget(new NovelButton(
                center - gap - chapterW / 2, buttonY, chapterW, chapterH,
                BUTTONS, CHAPTER_U, CHAPTER_V_PREVIOUS, CHAPTER_HOVER_U,
                CHAPTER_SRC_W, CHAPTER_SRC_H, 256, 256,
                BUTTONS_TINT, this.book.accent(),
                Component.translatable("gui.goldenparadigm.novel.previous_chapter"),
                button -> jumpChapter(false)));
        this.contents = this.addRenderableWidget(new NovelButton(
                center - chapterW / 2, buttonY, chapterW, chapterH,
                BUTTONS, CHAPTER_U, CHAPTER_V_CONTENTS, CHAPTER_HOVER_U,
                CHAPTER_SRC_W, CHAPTER_SRC_H, 256, 256,
                BUTTONS_TINT, this.book.accent(),
                Component.translatable("gui.goldenparadigm.novel.contents"),
                button -> jumpContents()));
        this.nextChapter = this.addRenderableWidget(new NovelButton(
                center + gap - chapterW / 2, buttonY, chapterW, chapterH,
                BUTTONS, CHAPTER_U, CHAPTER_V_NEXT, CHAPTER_HOVER_U,
                CHAPTER_SRC_W, CHAPTER_SRC_H, 256, 256,
                BUTTONS_TINT, this.book.accent(),
                Component.translatable("gui.goldenparadigm.novel.next_chapter"),
                button -> jumpChapter(true)));

        setPage(this.page);
    }

    @Override
    public void removed() {
        GPNovelProgress.save(book, this.page);
        super.removed();
    }

    @Override
    public void render(@NotNull GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, this.width, this.height, 0xB0101010);

        int left = bookLeft();
        int top = bookTop();
        int pageWidth = pageWidth();
        int bookHeight = bookHeight();
        graphics.blit(BOOK_LEFT, left, top, pageWidth, bookHeight,
                50, 0, 206, 200, 256, 256);
        graphics.blit(BOOK_RIGHT, left + pageWidth, top, pageWidth, bookHeight,
                0, 0, 206, 200, 256, 256);

        int accent = this.book.accent();
        if (accent != GPNovelBook.NO_ACCENT) {
            applyAccent(accent);
            graphics.blit(BOOK_LEFT_TINT, left, top, pageWidth, bookHeight,
                    50, 0, 206, 200, 256, 256);
            graphics.blit(BOOK_RIGHT_TINT, left + pageWidth, top, pageWidth, bookHeight,
                    0, 0, 206, 200, 256, 256);
            clearAccent();
        }

        int contentY = top + pageTop() + hanziWidth();
        int numberY = top + pageNumberY() + halfHanziWidth();
        int leftShift = leftPageShift();
        renderPage(graphics, this.page, left + leftShift, left + leftShift + leftTextInset(),
                contentY, numberY, mouseX, mouseY);
        renderPage(graphics, this.page + 1, left + pageWidth,
                left + pageWidth + rightTextInset(), contentY, numberY, mouseX, mouseY);

        super.render(graphics, mouseX, mouseY, partialTick);
    }

    /** 背景由 {@link #render} 自己画，避免默认菜单底图盖住书本。 */
    @Override
    public void renderBackground(@NotNull GuiGraphics graphics, int mouseX, int mouseY,
                                 float partialTick) {
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_PAGE_UP) {
            turn(-1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
            turn(1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_HOME) {
            jumpContents();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY > 0) {
            turn(-1);
        } else if (scrollY < 0) {
            turn(1);
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int left = bookLeft();
            int contentY = bookTop() + pageTop() + hanziWidth();
            if (clickContents(mouseX, mouseY, this.page,
                    left + leftPageShift() + leftTextInset(), contentY)
                    || clickContents(mouseX, mouseY, this.page + 1,
                    left + pageWidth() + rightTextInset(), contentY)) {
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void turn(int spreadDelta) {
        setPage(this.page + spreadDelta * 2);
    }

    private void jumpChapter(boolean forward) {
        int target = forward
                ? book.nextChapterPage(this.page + 1)
                : book.previousChapterPage(this.page);
        if (target >= 0) {
            setPage(target);
        }
    }

    private void jumpContents() {
        int target = book.firstContentsPage();
        if (target >= 0) {
            setPage(target);
        }
    }

    private void setPage(int requested) {
        int maxStart = book.pageCount() == 0 ? 0 : ((book.pageCount() - 1) / 2) * 2;
        int clamped = Math.max(0, Math.min(requested, maxStart));
        if ((clamped & 1) == 1) {
            clamped--;
        }
        this.page = clamped;
        updateButtons();
    }

    private void updateButtons() {
        setEnabled(this.previousPage, this.page > 0);
        setEnabled(this.nextPage, this.page + 2 < book.pageCount());
        setEnabled(this.contents, book.firstContentsPage() >= 0);
        setEnabled(this.previousChapter, book.previousChapterPage(this.page) >= 0);
        setEnabled(this.nextChapter, book.nextChapterPage(this.page + 1) >= 0);
    }

    private static void setEnabled(Button button, boolean enabled) {
        if (button != null) {
            button.active = enabled;
            button.visible = enabled;
        }
    }

    private int linkHoverColor() {
        int accent = this.book.accent();
        return accent == GPNovelBook.NO_ACCENT
                ? DEFAULT_LINK_HOVER : (accent & 0xFFFFFF) | 0x30000000;
    }

    private static void applyAccent(int color) {
        RenderSystem.setShaderColor(
                ((color >> 16) & 0xFF) / 255.0F,
                ((color >> 8) & 0xFF) / 255.0F,
                (color & 0xFF) / 255.0F,
                1.0F);
    }

    private static void clearAccent() {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void renderPage(GuiGraphics graphics, int index, int pageLeft, int contentX,
                            int contentY, int pageNumberY, int mouseX, int mouseY) {
        GPNovelPage page = book.page(index);
        switch (page) {
            case null -> {
                return;
            }
            case GPNovelPage.Dedicate dedicate -> renderDedicate(graphics, dedicate, contentX, contentY);
            case GPNovelPage.Contents content ->
                    renderContents(graphics, content, contentX, contentY, mouseX, mouseY);
            case GPNovelPage.Chapter chapter -> renderChapter(graphics, chapter, contentX, contentY);
            case GPNovelPage.Text text -> renderWrapped(graphics, text.text(), contentX, contentY, textWidth(),
                    contentHeight(), INK, bodyTextScale());
            default -> {
            }
        }

        int printed = book.printedPageNumber(index);
        if (printed > 0) {
            renderCenteredLine(graphics, Component.literal(Integer.toString(printed)),
                    pageLeft, pageNumberY, pageWidth(), PAGE_NUMBER_INK, bodyTextScale());
        }
    }

    private void renderDedicate(GuiGraphics graphics, GPNovelPage.Dedicate dedicate,
                                int x, int y) {
        int imageSize = imageSize();
        int textY = y + scaled(BASE_DEDICATE_TEXT_Y);
        if (dedicate.image() != null) {
            int imageY = y + scaled(BASE_DEDICATE_IMAGE_OFFSET);
            graphics.blit(dedicate.image(), x + (textWidth() - imageSize) / 2, imageY,
                    imageSize, imageSize, 0, 0, 128, 128, 128, 128);
            textY = imageY + imageSize + scaled(BASE_DEDICATE_GAP);
        }

        Component dedication = dedicate.dedication().copy().withStyle(ChatFormatting.BOLD);
        renderCenteredLine(graphics, dedication, x, textY, textWidth(), INK, titleTextScale());
        textY += scaled(BASE_DEDICATE_TITLE_GAP);

        Component note = dedicate.text().copy().withStyle(ChatFormatting.ITALIC);
        renderCenteredWrapped(graphics, note, x, textY, textWidth(),
                Math.max(0, y + contentHeight() - textY), INK, bodyTextScale());
    }

    private void renderChapter(GuiGraphics graphics, GPNovelPage.Chapter chapter,
                               int x, int y) {
        Component title = chapter.title().copy().withStyle(ChatFormatting.BOLD);
        renderCenteredLine(graphics, title, x, y, textWidth(), INK, titleTextScale());
        graphics.fill(x, y + ruleY(), x + textWidth() - titleRuleInset(),
                y + ruleY() + 1, RULE);
        renderWrapped(graphics, chapter.text(), x, y + bodyTop(), textWidth(),
                contentHeight() - bodyTop(), INK, bodyTextScale());
    }

    private void renderContents(GuiGraphics graphics, GPNovelPage.Contents contents,
                                int x, int y, int mouseX, int mouseY) {
        Component title = contents.title().copy().withStyle(ChatFormatting.BOLD);
        renderCenteredLine(graphics, title, x, y, textWidth(), INK, titleTextScale());
        graphics.fill(x, y + ruleY(), x + textWidth() - titleRuleInset(),
                y + ruleY() + 1, RULE);

        int rowHeight = rowHeight();
        int bullet = bullet();
        int indentUnit = indent();
        int gap = linkGap();
        int numberGap = pageNumberGap();
        int numberInset = hanziWidth();
        float textScale = bodyTextScale();
        int textOffset = Math.max(0,
                Math.round((rowHeight - this.font.lineHeight * textScale) / 2.0F));

        for (LinkHit hit : linkHits(contents, x, y)) {
            if (hit.y() + rowHeight > y + contentHeight()) {
                break;
            }
            boolean hover = mouseX >= hit.x() && mouseX < hit.x() + textWidth()
                    && mouseY >= hit.y() && mouseY < hit.y() + rowHeight;
            if (hover) {
                graphics.fill(hit.x(), hit.y(), hit.x() + textWidth(),
                        hit.y() + rowHeight, linkHoverColor());
            }

            int indent = hit.link().depth() * indentUnit;
            int bulletY = hit.y() + (rowHeight - bullet) / 2;
            graphics.fill(hit.x() + indent, bulletY,
                    hit.x() + indent + bullet, bulletY + bullet, INK);

            int labelX = hit.x() + indent + bullet + gap;
            int pageNumber = book.printedPageNumber(hit.link().targetPage());
            String number = pageNumber > 0 ? Integer.toString(pageNumber) : "";
            int numberWidth = number.isEmpty()
                    ? 0 : Math.round(this.font.width(number) * textScale) + numberGap;
            int maxWidth = Math.max(1,
                    textWidth() - indent - bullet - gap - numberWidth
                            - (number.isEmpty() ? 0 : numberInset));
            int maxUnscaled = Math.max(1, (int) (maxWidth / textScale));

            Component label = hit.link().text();
            if (this.font.width(label) > maxUnscaled) {
                label = Component.literal(
                        this.font.plainSubstrByWidth(label.getString(), maxUnscaled));
            }
            renderLeftLine(graphics, label, labelX, hit.y() + textOffset, INK, textScale);
            if (!number.isEmpty()) {
                int numberX = hit.x() + textWidth() - numberInset
                        - Math.round(this.font.width(number) * textScale);
                renderLeftLine(graphics, Component.literal(number), numberX,
                        hit.y() + textOffset, PAGE_NUMBER_INK, textScale);
            }
        }
    }

    private void renderCenteredLine(GuiGraphics graphics, Component text,
                                    int x, int y, int width, int color, float scale) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1);

        int scaledWidth = Math.max(1, (int) (width / scale));
        graphics.drawString(this.font, text,
                (scaledWidth - this.font.width(text)) / 2, 0, color, false);
        pose.popPose();
    }

    private void renderLeftLine(GuiGraphics graphics, Component text,
                                int x, int y, int color, float scale) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1);
        graphics.drawString(this.font, text, 0, 0, color, false);
        pose.popPose();
    }

    @SuppressWarnings("SameParameterValue")
    private void renderWrapped(GuiGraphics graphics, Component text, int x, int y,
                               int width, int height, int color, float scale) {
        if (height <= 0) {
            return;
        }
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1);

        int scaledWidth = Math.max(1, (int) (width / scale));
        List<FormattedCharSequence> lines = splitLines(text, scaledWidth);
        int lineHeight = this.font.lineHeight + 1;
        int maxLines = Math.max(1, (int) (height / (lineHeight * scale)));
        for (int index = 0; index < lines.size() && index < maxLines; index++) {
            FormattedCharSequence line = lines.get(index);
            String plain = plainText(line);
            if (isSectionSeparator(plain)) {
                int lineWidth = this.font.width(line);
                graphics.drawString(this.font, line,
                        (scaledWidth - lineWidth) / 2, index * lineHeight, color, false);
            } else if (plain.startsWith("# ")) {
                Component heading = Component.literal(plain.substring(2))
                        .withStyle(ChatFormatting.BOLD);
                int lineWidth = this.font.width(heading);
                graphics.drawString(this.font, heading,
                        (scaledWidth - lineWidth) / 2, index * lineHeight, color, false);
            } else {
                graphics.drawString(this.font, line, 0, index * lineHeight, color, false);
            }
        }
        pose.popPose();
    }

    private List<FormattedCharSequence> splitLines(Component text, int width) {
        String raw = text.getString();
        if (!raw.contains("# ")) {
            return this.font.split(text, width);
        }

        List<FormattedCharSequence> lines = new ArrayList<>();
        for (String paragraph : raw.split("\n", -1)) {
            if (paragraph.isEmpty()) {
                lines.add(FormattedCharSequence.EMPTY);
            } else if (paragraph.startsWith("# ")) {
                List<FormattedCharSequence> heading =
                        this.font.split(Component.literal(paragraph), Integer.MAX_VALUE);
                lines.add(heading.isEmpty()
                        ? FormattedCharSequence.EMPTY : heading.getFirst());
            } else {
                lines.addAll(this.font.split(Component.literal(paragraph), width));
            }
        }
        return lines;
    }

    private static String plainText(FormattedCharSequence sequence) {
        StringBuilder builder = new StringBuilder();
        sequence.accept((index, style, codePoint) -> {
            builder.appendCodePoint(codePoint);
            return true;
        });
        return builder.toString();
    }

    private static boolean isSectionSeparator(String text) {
        String trimmed = text.trim();
        if (trimmed.length() < 3) {
            return false;
        }
        int marks = 0;
        for (int index = 0; index < trimmed.length(); index++) {
            char character = trimmed.charAt(index);
            if (Character.isWhitespace(character)) {
                continue;
            }
            if (character == '*' || character == '＊'
                    || character == '·' || character == '•') {
                marks++;
                continue;
            }
            return false;
        }
        return marks >= 3;
    }

    @SuppressWarnings("SameParameterValue")
    private void renderCenteredWrapped(GuiGraphics graphics, Component text, int x, int y,
                                       int width, int height, int color, float scale) {
        if (height <= 0) {
            return;
        }
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        pose.scale(scale, scale, 1);

        int scaledWidth = Math.max(1, (int) (width / scale));
        List<FormattedCharSequence> lines = this.font.split(text, scaledWidth);
        int lineHeight = this.font.lineHeight + 1;
        int maxLines = Math.max(1, (int) (height / (lineHeight * scale)));
        for (int index = 0; index < lines.size() && index < maxLines; index++) {
            FormattedCharSequence line = lines.get(index);
            int lineWidth = this.font.width(line);
            graphics.drawString(this.font, line, (scaledWidth - lineWidth) / 2,
                    index * lineHeight, color, false);
        }
        pose.popPose();
    }

    private List<LinkHit> linkHits(GPNovelPage.Contents contents, int x, int y) {
        List<LinkHit> hits = new ArrayList<>();
        appendLinkHits(contents.links(), x, y + bodyTop(), rowHeight(), hits);
        return hits;
    }

    private void appendLinkHits(List<GPNovelLink> links, int x, int y, int rowHeight,
                                List<LinkHit> hits) {
        for (GPNovelLink link : links) {
            hits.add(new LinkHit(link, x, y + hits.size() * rowHeight));
            appendLinkHits(link.children(), x, y, rowHeight, hits);
        }
    }

    private boolean clickContents(double mouseX, double mouseY, int index,
                                  int contentX, int contentY) {
        if (!(book.page(index) instanceof GPNovelPage.Contents content)) {
            return false;
        }
        int rowHeight = rowHeight();
        for (LinkHit hit : linkHits(content, contentX, contentY)) {
            if (mouseX >= hit.x() && mouseX < hit.x() + textWidth()
                    && mouseY >= hit.y() && mouseY < hit.y() + rowHeight) {
                setPage(hit.link().targetPage());
                return true;
            }
        }
        return false;
    }

    private record LinkHit(GPNovelLink link, int x, int y) {
    }

    /** 直接绘制原版手册精灵的按钮；不画原版按钮底板。 */
    private static final class NovelButton extends Button {

        private final ResourceLocation texture;
        private final int spriteU;
        private final int spriteV;
        private final int hoverU;
        private final int sourceWidth;
        private final int sourceHeight;
        private final int textureWidth;
        private final int textureHeight;
        private final ResourceLocation tintTexture;
        private final int accent;

        private NovelButton(int x, int y, int width, int height,
                            ResourceLocation texture, int spriteU, int spriteV, int hoverU,
                            int sourceWidth, int sourceHeight,
                            int textureWidth, int textureHeight,
                            ResourceLocation tintTexture, int accent,
                            Component tooltip, OnPress onPress) {
            super(x, y, width, height, Component.empty(), onPress, DEFAULT_NARRATION);
            this.texture = texture;
            this.spriteU = spriteU;
            this.spriteV = spriteV;
            this.hoverU = hoverU;
            this.sourceWidth = sourceWidth;
            this.sourceHeight = sourceHeight;
            this.textureWidth = textureWidth;
            this.textureHeight = textureHeight;
            this.tintTexture = tintTexture;
            this.accent = accent;
            this.setTooltip(Tooltip.create(tooltip));
        }

        @Override
        protected void renderWidget(@NotNull GuiGraphics graphics, int mouseX, int mouseY,
                                    float partialTick) {
            int u = this.isHovered() ? this.hoverU : this.spriteU;
            graphics.blit(this.texture, this.getX(), this.getY(),
                    this.getWidth(), this.getHeight(),
                    u, this.spriteV, this.sourceWidth, this.sourceHeight,
                    this.textureWidth, this.textureHeight);
            if (this.accent != GPNovelBook.NO_ACCENT) {
                applyAccent(this.accent);
                graphics.blit(this.tintTexture, this.getX(), this.getY(),
                        this.getWidth(), this.getHeight(),
                        u, this.spriteV, this.sourceWidth, this.sourceHeight,
                        this.textureWidth, this.textureHeight);
                clearAccent();
            }
        }
    }
}
