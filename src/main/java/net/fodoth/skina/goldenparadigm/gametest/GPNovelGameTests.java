package net.fodoth.skina.goldenparadigm.gametest;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.fodoth.skina.goldenparadigm.GoldenParadigm;
import net.fodoth.skina.goldenparadigm.api.novel.GPNovelBook;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** 小说书 JSON 解析与导航逻辑的测试。 */
@GameTestHolder(GoldenParadigm.MODID)
@PrefixGameTestTemplate(false)
public final class GPNovelGameTests {

    private static final ResourceLocation ID =
            ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "test_book");

    private GPNovelGameTests() {
    }

    @GameTest(template = "empty")
    public static void parsesPagesAndNavigation(GameTestHelper helper) {
        GPNovelBook book = GPNovelBook.parse(JsonParser.parseString("""
                {
                  "title": "测试书",
                  "author": "测试作者",
                  "accent": "#F09C00",
                  "pages": [
                    { "type": "dedicate", "dedication": "献词", "text": "说明" },
                    {
                      "type": "contents",
                      "title": "目录",
                      "links": [
                        { "text": "第一章", "jump": 2 },
                        { "text": "第二章", "jump": 3, "links": [
                          { "text": "回第一章", "jump": 2 }
                        ] }
                      ]
                    },
                    { "type": "chapter", "title": "第一章", "text": "正文" },
                    { "type": "text", "text": "正文" }
                  ]
                }
                """), ID);

        helper.assertTrue(book.author().getString().equals("测试作者"), "expected author");
        helper.assertTrue(book.accent() == 0xF09C00, "expected accent color");
        helper.assertTrue(book.pageCount() == 4, "expected 4 pages");
        helper.assertTrue(book.bodyStart() == 2, "expected body to start at index 2");
        helper.assertTrue(book.chapterPages().equals(List.of(2)), "expected one chapter at index 2");
        helper.assertTrue(book.printedPageNumber(2) == 1, "chapter page should print page 1");
        helper.assertTrue(book.printedPageNumber(3) == 2, "text page should print page 2");
        helper.assertTrue(book.printedPageNumber(1) == 0, "contents page has no printed number");
        helper.assertTrue(book.firstContentsPage() == 1, "expected contents at index 1");
        helper.assertTrue(book.nextChapterPage(0) == 2, "expected next chapter at index 2");
        helper.assertTrue(book.previousChapterPage(3) == 2, "expected previous chapter at index 2");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rejectsOutOfRangeJump(GameTestHelper helper) {
        try {
            GPNovelBook.parse(JsonParser.parseString("""
                    {
                      "pages": [
                        { "type": "contents", "links": [{ "text": "bad", "jump": 9 }] },
                        { "type": "text", "text": "正文" }
                      ]
                    }
                    """), ID);
            helper.fail("an out-of-range jump must be rejected");
        } catch (JsonParseException expected) {
            helper.succeed();
        }
    }
}
