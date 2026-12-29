package net.fodoth.skina.goldenparadigm.mixin.client;

import com.ibm.icu.text.BreakIterator;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 按语义边界换行，而不是逐字符硬切。
 *
 * <p>用 ICU 的 {@link BreakIterator#getLineInstance()} 在标点、单词等自然边界处断行，
 * 并用 {@link StringSplitter} 量宽以避开 AcceleratedRendering 的字符串宽度缓存。</p>
 */
@Mixin(Font.class)
public abstract class SemanticFontWrapMixin {

    @Shadow
    @Final
    private StringSplitter splitter;

    @Inject(method = "split", at = @At("HEAD"), cancellable = true)
    private void gp$semanticWrap(FormattedText text, int maxWidth,
                                 CallbackInfoReturnable<List<FormattedCharSequence>> callback) {
        if (maxWidth <= 0) {
            return;
        }

        // 先拆成纯文本和逐字符样式，保证按语义断行后组件样式和 § 颜色码不会丢失。
        StringBuilder plain = new StringBuilder();
        List<Style> styles = new ArrayList<>();
        StringDecomposer.iterateFormatted(text, Style.EMPTY, (index, style, codePoint) -> {
            plain.appendCodePoint(codePoint);
            for (int i = Character.charCount(codePoint); i > 0; i--) {
                styles.add(style);
            }
            return true;
        });

        String value = plain.toString();
        if (value.isEmpty()) {
            return;
        }

        List<FormattedText> lines = new ArrayList<>();
        BreakIterator breaker = BreakIterator.getLineInstance();

        int paragraphStart = 0;
        for (int i = 0; i <= value.length(); i++) {
            if (i == value.length() || value.charAt(i) == '\n') {
                if (i == paragraphStart) {
                    lines.add(FormattedText.EMPTY);
                } else {
                    this.gp$wrapParagraph(value, styles, paragraphStart, i, maxWidth, breaker, lines);
                }
                paragraphStart = i + 1;
            }
        }

        callback.setReturnValue(Language.getInstance().getVisualOrder(lines));
    }

    @Unique
    private void gp$wrapParagraph(String value, List<Style> styles, int start, int end,
                                  int maxWidth, BreakIterator breaker, List<FormattedText> lines) {
        String paragraph = value.substring(start, end);
        breaker.setText(paragraph);
        int lineStart = 0;
        int lastBreak = breaker.first();
        int boundary;
        while ((boundary = breaker.next()) != BreakIterator.DONE) {
            if (this.splitter.stringWidth(paragraph.substring(lineStart, boundary)) > maxWidth
                    && lastBreak > lineStart) {
                lines.add(gp$slice(value, styles, start + lineStart, start + lastBreak));
                lineStart = lastBreak;
            }
            lastBreak = boundary;
        }
        if (lineStart < paragraph.length()) {
            lines.add(gp$slice(value, styles, start + lineStart, end));
        }
    }

    @Unique
    private static FormattedText gp$slice(String value, List<Style> styles, int from, int to) {
        if (from >= to) {
            return FormattedText.EMPTY;
        }
        return new FormattedText() {
            @Override
            public <T> @NotNull Optional<T> visit(@NotNull ContentConsumer<T> acceptor) {
                return acceptor.accept(value.substring(from, to));
            }

            @Override
            public <T> @NotNull Optional<T> visit(@NotNull StyledContentConsumer<T> acceptor, @NotNull Style style) {
                int index = from;
                while (index < to) {
                    Style runStyle = styles.get(index);
                    int runEnd = index + 1;
                    while (runEnd < to && styles.get(runEnd).equals(runStyle)) {
                        runEnd++;
                    }
                    Optional<T> result = acceptor.accept(
                            runStyle.applyTo(style), value.substring(index, runEnd));
                    if (result.isPresent()) {
                        return result;
                    }
                    index = runEnd;
                }
                return Optional.empty();
            }
        };
    }
}
