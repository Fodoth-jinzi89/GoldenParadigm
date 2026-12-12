"""从 .txt / .docx / .doc 生成小说书 JSON 草稿。

输入格式：

    第一行：书名
    第二行：作者
    第三行起：正文

    （1）第一章标题
    第一章正文……
    第一章正文……

    （2）第二章标题
    第二章正文……

章节标题识别为行首的 ``（数字）`` 或 ``(数字)``。没有章节标题时，整段正文会作为
一章「正文」；第一个章节标题之前如果还有文字，会自动作为「前言」一章。

如果文档使用「故事X / 章节Y」两级标题，加 ``--story-chapters``；生成器会把
「故事一 / 章节一」合并成 ``1-1 …``，例如 ``1-1 不相关的-末日``。

分页按 `GPNovelScreen` 在 640×360 参考窗口下的排版估算：正文宽度 227 像素、行高 10
像素；按 8px 汉字宽度估算，行尾标点最多额外占一个汉字，实际最长 235 像素。默认正文页
21 行、章节首页 19 行，生成的是草稿，进游戏后仍可手工调整。

用法：

    python script/novel_book.py input.txt -o output.json
    python script/novel_book.py input.docx -o output.json --no-title-page
    python script/novel_book.py input.doc -o output.json

`.docx` 使用标准库直接解压读取，并保留段落与粗体/斜体/下划线/删除线/字体颜色；
和正文默认中文字体不同的 run 会转成 `§8` 灰色。`.doc` 会依次尝试 antiword、
LibreOffice 和 Windows 上的 Word COM，三者都没有时需要先另存为 `.docx` 或 `.txt`。
"""
from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import sys
import tempfile
import unicodedata
import zipfile
from collections import Counter
from dataclasses import dataclass
from pathlib import Path
from xml.etree import ElementTree

# 正文换行宽度；按 8px 汉字宽度估算，给行尾标点预留一个汉字，实际最长 235 像素。
DEFAULT_WRAP_WIDTH = 227.0
DEFAULT_TEXT_LINES = 21
DEFAULT_CHAPTER_LINES = 19
DEFAULT_CONTENTS_LINKS = 16
# 章节标题在 1.2 倍字号下不换行；超过这个宽度的“(数字)…”更像正文列表。
CHAPTER_TITLE_WIDTH = 173.0

# 行尾禁则：标点留在当前行，最多额外占一个汉字宽度（见 DEFAULT_WRAP_WIDTH）。
FORBIDDEN_LINE_START = set("，。！？；：、）】》」』…%,.!?;:)")

CHAPTER_RE = re.compile(r"^\s*[（(]\s*(\d+)\s*[）)]\s*(.*?)\s*$")
STORY_RE = re.compile(r"^故事\s*([零〇一二两三四五六七八九十百]+)\s*(.*?)\s*$")
STORY_CHAPTER_RE = re.compile(r"^章节\s*([零〇一二两三四五六七八九十百]+)\s*(.*?)\s*$")
WORD_NS = "{http://schemas.openxmlformats.org/wordprocessingml/2006/main}"

CN_DIGITS = {
    "零": 0, "〇": 0, "一": 1, "二": 2, "两": 2, "三": 3, "四": 4,
    "五": 5, "六": 6, "七": 7, "八": 8, "九": 9,
}


@dataclass
class Chapter:
    title: str
    body: str
    drop_empty_wrap_lines: bool = False


def decode_bytes(data: bytes) -> str:
    if data.startswith(b"\xff\xfe") or data.startswith(b"\xfe\xff"):
        return data.decode("utf-16")
    for encoding in ("utf-8-sig", "gb18030", "big5"):
        try:
            return data.decode(encoding)
        except UnicodeError:
            continue
    return data.decode("utf-8", errors="replace")


def read_text_file(path: Path) -> list[str]:
    return decode_bytes(path.read_bytes()).splitlines()


MC_COLORS = {
    "0": (0x00, 0x00, 0x00), "1": (0x00, 0x00, 0xAA),
    "2": (0x00, 0xAA, 0x00), "3": (0x00, 0xAA, 0xAA),
    "4": (0xAA, 0x00, 0x00), "5": (0xAA, 0x00, 0xAA),
    "6": (0xFF, 0xAA, 0x00), "7": (0xAA, 0xAA, 0xAA),
    "8": (0x55, 0x55, 0x55), "9": (0x55, 0x55, 0xFF),
    "a": (0x55, 0xFF, 0x55), "b": (0x55, 0xFF, 0xFF),
    "c": (0xFF, 0x55, 0x55), "d": (0xFF, 0x55, 0xFF),
    "e": (0xFF, 0xFF, 0x55), "f": (0xFF, 0xFF, 0xFF),
}


def minecraft_color(hex_value: str) -> str:
    text = hex_value.strip().lstrip("#")
    if len(text) != 6:
        return ""
    try:
        red, green, blue = (int(text[index:index + 2], 16) for index in (0, 2, 4))
    except ValueError:
        return ""
    code = min(MC_COLORS, key=lambda key: (
        (MC_COLORS[key][0] - red) ** 2
        + (MC_COLORS[key][1] - green) ** 2
        + (MC_COLORS[key][2] - blue) ** 2))
    return "§" + code


def flag_enabled(run_properties, tag: str) -> bool:
    if run_properties is None:
        return False
    node = run_properties.find(WORD_NS + tag)
    if node is None:
        return False
    value = node.get(WORD_NS + "val")
    return value is None or value.lower() not in ("0", "false", "off", "none")


def run_text(run) -> str:
    parts: list[str] = []
    for node in run.iter():
        if node.tag == WORD_NS + "t":
            parts.append(node.text or "")
        elif node.tag == WORD_NS + "tab":
            parts.append("\t")
        elif node.tag in (WORD_NS + "br", WORD_NS + "cr"):
            parts.append("\n")
    return "".join(parts)


def font_value(properties, name: str) -> str:
    if properties is None:
        return ""
    fonts = properties.find(WORD_NS + "rFonts")
    if fonts is None:
        return ""
    return fonts.get(WORD_NS + name, "") or ""


def raw_fonts(paragraph, run) -> tuple[str, str]:
    paragraph_properties = paragraph.find(WORD_NS + "pPr")
    if paragraph_properties is not None:
        paragraph_properties = paragraph_properties.find(WORD_NS + "rPr")
    run_properties = run.find(WORD_NS + "rPr")
    east_asian = (font_value(run_properties, "eastAsia")
                  or font_value(paragraph_properties, "eastAsia"))
    latin = (font_value(run_properties, "ascii")
             or font_value(paragraph_properties, "ascii"))
    return east_asian, latin


def effective_fonts(paragraph, run, fallback_cjk: str) -> tuple[str, str]:
    east_asian, latin = raw_fonts(paragraph, run)
    return east_asian or fallback_cjk, latin


def is_wide_character(character: str) -> bool:
    return unicodedata.east_asian_width(character) in ("W", "F")


def is_latin_character(character: str) -> bool:
    return character.isascii() and character.isalnum()


def read_docx(path: Path) -> list[str]:
    try:
        with zipfile.ZipFile(path) as archive:
            document = archive.read("word/document.xml")
    except (KeyError, zipfile.BadZipFile) as error:
        raise SystemExit(f"无法读取 docx：{path}（{error}）") from error

    root = ElementTree.fromstring(document)
    paragraphs = list(root.iter(WORD_NS + "p"))

    # eastAsia 为空时继承文档默认中文字体；用未显式指定中文字体的正文里最常见的
    # ascii 字体作为这个默认值，避免把 Calibri 之类的拉丁字体误当成中文字体。
    fallback_counts: Counter[str] = Counter()
    for paragraph in paragraphs:
        for run in paragraph.iter(WORD_NS + "r"):
            text = run_text(run)
            if not text:
                continue
            east_asian, latin = raw_fonts(paragraph, run)
            if not east_asian and latin:
                fallback_counts[latin] += len(text)
    fallback_cjk = fallback_counts.most_common(1)[0][0] if fallback_counts else ""

    cjk_counts: Counter[str] = Counter()
    latin_counts: Counter[str] = Counter()
    for paragraph in paragraphs:
        for run in paragraph.iter(WORD_NS + "r"):
            text = run_text(run)
            if not text:
                continue
            east_asian, latin = effective_fonts(paragraph, run, fallback_cjk)
            for character in text:
                if is_wide_character(character):
                    cjk_counts[east_asian] += 1
                elif is_latin_character(character):
                    latin_counts[latin] += 1
    base_cjk = cjk_counts.most_common(1)[0][0] if cjk_counts else ""
    base_latin = latin_counts.most_common(1)[0][0] if latin_counts else ""

    lines: list[str] = []
    for paragraph in paragraphs:
        parts: list[str] = []
        for run in paragraph.iter(WORD_NS + "r"):
            text = run_text(run)
            if not text:
                continue
            properties = run.find(WORD_NS + "rPr")
            east_asian, latin = effective_fonts(paragraph, run, fallback_cjk)
            has_wide = any(is_wide_character(character) for character in text)
            has_latin = any(is_latin_character(character) for character in text)
            if has_wide:
                different_font = bool(east_asian and base_cjk
                                      and east_asian != base_cjk)
            elif has_latin:
                different_font = bool(
                    (latin and base_latin and latin != base_latin)
                    or (east_asian and base_cjk and east_asian != base_cjk))
            else:
                different_font = bool(east_asian and base_cjk
                                      and east_asian != base_cjk)

            codes = "§8" if different_font else ""
            if properties is not None:
                color = properties.find(WORD_NS + "color")
                if color is not None:
                    value = color.get(WORD_NS + "val", "auto")
                    if value != "auto":
                        codes += minecraft_color(value)
            if flag_enabled(properties, "b"):
                codes += "§l"
            if flag_enabled(properties, "i"):
                codes += "§o"
            if flag_enabled(properties, "u"):
                codes += "§n"
            if flag_enabled(properties, "strike"):
                codes += "§m"
            parts.append(codes + text + "§r" if codes else text)
        if not parts:
            for node in paragraph.iter():
                if node.tag == WORD_NS + "t":
                    parts.append(node.text or "")
        lines.append("".join(parts))
    return lines


def find_soffice() -> str | None:
    for name in ("soffice", "libreoffice"):
        found = shutil.which(name)
        if found:
            return found
    candidates = [
        Path(r"C:\Program Files\LibreOffice\program\soffice.exe"),
        Path(r"C:\Program Files (x86)\LibreOffice\program\soffice.exe"),
    ]
    for candidate in candidates:
        if candidate.exists():
            return str(candidate)
    return None


def read_with_word(path: Path) -> list[str] | None:
    if sys.platform != "win32":
        return None

    def quote(value: str) -> str:
        return value.replace("'", "''")

    with tempfile.TemporaryDirectory() as directory:
        output = Path(directory) / "converted.txt"
        script = f"""
$ErrorActionPreference = 'Stop'
$word = New-Object -ComObject Word.Application
$word.Visible = $false
$word.DisplayAlerts = 0
try {{
    $doc = $word.Documents.Open('{quote(str(path))}')
    $doc.SaveAs([ref]'{quote(str(output))}', [ref]7)
    $doc.Close()
}} finally {{
    $word.Quit()
}}
"""
        try:
            result = subprocess.run(
                ["powershell", "-NoProfile", "-NonInteractive", "-Command", script],
                capture_output=True,
                text=True,
                timeout=120,
            )
            if result.returncode != 0 or not output.exists():
                return None
            return decode_bytes(output.read_bytes()).splitlines()
        except (OSError, subprocess.TimeoutExpired):
            return None


def read_doc(path: Path) -> list[str]:
    antiword = shutil.which("antiword")
    if antiword:
        try:
            result = subprocess.run([antiword, str(path)], capture_output=True, timeout=120)
            if result.returncode == 0 and result.stdout.strip():
                return decode_bytes(result.stdout).splitlines()
        except (OSError, subprocess.TimeoutExpired):
            pass

    soffice = find_soffice()
    if soffice:
        with tempfile.TemporaryDirectory() as directory:
            try:
                subprocess.run(
                    [soffice, "--headless", "--convert-to", "txt:Text",
                     "--outdir", directory, str(path)],
                    capture_output=True,
                    timeout=120,
                )
            except (OSError, subprocess.TimeoutExpired):
                pass
            converted = Path(directory) / (path.stem + ".txt")
            if converted.exists():
                return read_text_file(converted)

    lines = read_with_word(path)
    if lines is not None:
        return lines

    raise SystemExit(
        ".doc 是旧版二进制格式，当前环境没有 antiword / LibreOffice / Word。"
        "请先用 Word 或 LibreOffice 另存为 .docx，或直接导出 .txt。"
    )


def read_lines(path: Path) -> list[str]:
    suffix = path.suffix.lower()
    if suffix == ".docx":
        return read_docx(path)
    if suffix == ".doc":
        return read_doc(path)
    if suffix in (".txt", ".md", ".text"):
        return read_text_file(path)
    raise SystemExit(f"不支持的输入格式：{path.suffix}（可用 .txt/.docx/.doc）")


def normalize_body(lines: list[str]) -> str:
    text = "\n".join(line.rstrip() for line in lines)
    text = re.sub(r"\n{3,}", "\n\n", text)
    return text.strip("\n")


def chinese_number(text: str) -> int:
    text = text.strip()
    if not text:
        return 0
    if "十" in text:
        left, _, right = text.partition("十")
        tens = CN_DIGITS.get(left, 1) if left else 1
        ones = CN_DIGITS.get(right, 0) if right else 0
        return tens * 10 + ones
    return CN_DIGITS.get(text, 0)


def strip_label(value: str, labels: tuple[str, ...]) -> str:
    value = value.strip()
    for label in labels:
        if value.startswith(label):
            return value[len(label):].strip()
    return value


def is_separator_line(line: str) -> bool:
    text = line.strip()
    if not text:
        return False
    marks = 0
    for character in text:
        if character in " \t":
            continue
        if character in "*＊·•":
            marks += 1
            continue
        return False
    return marks >= 3


def parse_story_document(lines: list[str]) -> tuple[str, str, list[Chapter]]:
    entries = [(index, line.strip()) for index, line in enumerate(lines) if line.strip()]
    if not entries:
        raise SystemExit("输入文档是空的")

    title = strip_label(entries[0][1], ("标题：", "标题:", "题目：", "题目:", "书名：", "书名:"))
    if len(entries) >= 2:
        author = strip_label(entries[1][1], ("作者：", "作者:"))
        content_start = entries[1][0] + 1
    else:
        author = ""
        content_start = entries[0][0] + 1

    story_number = 1
    story_title = ""
    story_intro: list[str] = []
    chapter_number = 0
    current_title: str | None = None
    paragraphs: list[str] = []
    chapters: list[Chapter] = []
    preface: list[str] = []
    seen_story = False

    def flush_chapter() -> None:
        nonlocal current_title
        if current_title is not None:
            chapters.append(Chapter(current_title, "\n\n".join(paragraphs).strip()))
            paragraphs.clear()
            current_title = None

    def flush_story_intro() -> None:
        if not story_intro:
            return
        intro_title = f"{story_number}-0"
        if story_title:
            intro_title += " " + story_title
        chapters.append(Chapter(intro_title, "\n\n".join(story_intro).strip()))
        story_intro.clear()

    for line in lines[content_start:]:
        stripped = line.strip()
        if not stripped:
            continue

        story_match = STORY_RE.match(line)
        if story_match:
            flush_chapter()
            flush_story_intro()
            story_number = chinese_number(story_match.group(1)) or story_number
            story_title = story_match.group(2).strip()
            seen_story = True
            continue

        chapter_match = STORY_CHAPTER_RE.match(line)
        if chapter_match:
            flush_chapter()
            flush_story_intro()
            chapter_number = (chinese_number(chapter_match.group(1))
                              or chapter_number + 1)
            chapter_title = chapter_match.group(2).strip()
            name = "-".join(part for part in (story_title, chapter_title) if part)
            current_title = f"{story_number}-{chapter_number}"
            if name:
                current_title += " " + name
            continue

        if current_title is None:
            if seen_story:
                story_intro.append(stripped)
            else:
                preface.append(stripped)
        elif is_separator_line(line):
            paragraphs.append("* * *")
        elif line and not line[0].isspace():
            # 原文档用 4 个空格缩进正文；无缩进行是章内小节标题。
            paragraphs.append("# " + stripped)
        else:
            paragraphs.append(stripped)

    flush_chapter()
    flush_story_intro()

    if preface:
        chapters.insert(0, Chapter("前言", "\n\n".join(preface)))
    if not chapters:
        raise SystemExit("没有找到“故事X / 章节Y”形式的章节")
    return title, author, chapters


def parse_document(lines: list[str]) -> tuple[str, str, list[Chapter]]:
    lines = [line.rstrip("\r") for line in lines]
    entries = [(index, line.strip()) for index, line in enumerate(lines) if line.strip()]
    if not entries:
        raise SystemExit("输入文档是空的")

    title = entries[0][1]
    if len(entries) >= 2 and not CHAPTER_RE.match(entries[1][1]):
        author = entries[1][1]
        content_start = entries[1][0] + 1
    else:
        # 没有作者行时，第二行可能已经是章节标题。
        author = ""
        content_start = entries[0][0] + 1

    content = lines[content_start:]
    chapters: list[Chapter] = []
    preface: list[str] = []
    current_title: str | None = None
    current_body: list[str] = []

    def flush() -> None:
        if current_title is not None:
            chapters.append(Chapter(current_title, normalize_body(current_body)))
            current_body.clear()

    for line in content:
        match = CHAPTER_RE.match(line)
        if match and display_width(match.group(2)) <= CHAPTER_TITLE_WIDTH:
            flush()
            current_title = line.strip()
        elif current_title is None:
            preface.append(line)
        else:
            current_body.append(line)
    flush()

    if any(line.strip() for line in preface):
        chapters.insert(0, Chapter("前言", normalize_body(preface)))

    if not chapters:
        body = normalize_body(content)
        if not body.strip():
            raise SystemExit("没有找到章节标题或正文")
        chapters.append(Chapter("正文", body))

    return title, author, chapters


def char_width(character: str) -> float:
    if character == "\t":
        return 12.0
    if character == " ":
        return 4.0
    if character == "\u00a7":
        return 0.0
    if unicodedata.combining(character) or unicodedata.category(character) in ("Mn", "Me", "Cf"):
        return 0.0
    if ord(character) < 128:
        return 6.0
    if unicodedata.east_asian_width(character) in ("W", "F"):
        return 8.0
    return 8.0


def display_width(text: str) -> float:
    width = 0.0
    index = 0
    while index < len(text):
        if text[index] == "\u00a7" and index + 1 < len(text):
            index += 2
            continue
        width += char_width(text[index])
        index += 1
    return width


def is_punctuation_only(text: str) -> bool:
    visible = re.sub(r"§.", "", text).strip()
    if not visible:
        return False
    return all(unicodedata.category(character).startswith("P")
               or character in "…—" for character in visible)


def detach_last_visible(text: str) -> tuple[str, str]:
    """拆下最后一个可见字符，行尾的 § 格式码留在前一行。"""
    index = len(text)
    suffix = ""
    while index >= 2 and text[index - 2] == "\u00a7":
        suffix = text[index - 2:index] + suffix
        index -= 2
    if index <= 0:
        return text, ""
    return text[:index - 1] + suffix, text[index - 1]


def avoid_punctuation_only_lines(lines: list[str]) -> list[str]:
    """标点不能独占一行；从上一行回退字符，直到本行有正文或上一行耗尽。"""
    for index in range(1, len(lines)):
        while is_punctuation_only(lines[index]):
            previous, character = detach_last_visible(lines[index - 1])
            if not character or character == "\u00a7" or not previous.strip():
                break
            lines[index - 1] = previous
            lines[index] = character + lines[index]
    return lines


def wrap_text(text: str, max_width: float,
              drop_empty_wrap_lines: bool = False) -> list[str]:
    lines: list[str] = []
    for paragraph in text.split("\n"):
        if paragraph == "":
            lines.append("")
            continue
        if paragraph.startswith("# "):
            # 小节标题不自动换行；交给阅读界面居中显示。
            lines.append(paragraph)
            continue

        paragraph_lines: list[str] = []
        current = ""
        width = 0.0
        index = 0
        while index < len(paragraph):
            character = paragraph[index]
            if character == "\u00a7" and index + 1 < len(paragraph):
                current += paragraph[index:index + 2]
                index += 2
                continue

            character_width = char_width(character)
            if current and width + character_width > max_width:
                if character in FORBIDDEN_LINE_START:
                    # 给行尾标点预留了一个汉字的宽度，这里不会超过最大行宽。
                    current += character
                    paragraph_lines.append(current.rstrip())
                    current = ""
                    width = 0.0
                    index += 1
                    continue
                paragraph_lines.append(current.rstrip())
                current = ""
                width = 0.0
                if character == " ":
                    index += 1
                    continue
            if not current and character == " ":
                index += 1
                continue

            current += character
            width += character_width
            index += 1

        if current:
            paragraph_lines.append(current.rstrip())
        elif not drop_empty_wrap_lines:
            paragraph_lines.append("")
        lines.extend(avoid_punctuation_only_lines(paragraph_lines))
    return lines


def paginate(chapter: Chapter, wrap_width: float,
             chapter_lines: int, text_lines: int) -> list[list[str]]:
    lines = wrap_text(chapter.body, wrap_width, chapter.drop_empty_wrap_lines)
    while lines and not lines[0].strip():
        lines.pop(0)
    while lines and not lines[-1].strip():
        lines.pop()

    pages: list[list[str]] = []
    index = 0
    first = True
    while index < len(lines) or first:
        capacity = chapter_lines if first else text_lines
        chunk = lines[index:index + capacity]
        index += capacity
        if not first:
            while chunk and not chunk[0].strip():
                chunk.pop(0)
        pages.append(chunk)
        first = False
        if index >= len(lines):
            break
    return pages


def build_book(title: str, author: str, chapters: list[Chapter],
               title_page: bool, contents_title: str, accent: str | None,
               wrap_width: float, text_lines: int, chapter_lines: int,
               contents_links: int) -> tuple[dict, dict]:
    paginated = [
        paginate(chapter, wrap_width, chapter_lines, text_lines)
        for chapter in chapters
    ]
    contents_page_count = (len(chapters) + contents_links - 1) // contents_links
    front_matter = contents_page_count + (1 if title_page else 0)

    starts: list[int] = []
    cursor = front_matter
    for chapter_pages in paginated:
        starts.append(cursor)
        cursor += len(chapter_pages)

    pages: list[dict] = []
    if title_page:
        pages.append({
            "type": "dedicate",
            "dedication": title,
            "text": f"作者：{author}" if author else "",
        })

    for page_index in range(contents_page_count):
        first_chapter = page_index * contents_links
        last_chapter = min(first_chapter + contents_links, len(chapters))
        links = [
            {
                "text": chapters[index].title,
                "jump": starts[index],
            }
            for index in range(first_chapter, last_chapter)
        ]
        pages.append({
            "type": "contents",
            "title": contents_title,
            "links": links,
        })

    for chapter, chapter_pages in zip(chapters, paginated):
        for page_index, lines in enumerate(chapter_pages):
            text = "\n".join(lines)
            if page_index == 0:
                pages.append({
                    "type": "chapter",
                    "title": chapter.title,
                    "text": text,
                })
            else:
                pages.append({
                    "type": "text",
                    "text": text,
                })

    body_pages = cursor - front_matter
    book: dict = {"title": title}
    if author:
        book["author"] = author
    if accent:
        book["accent"] = accent
    book["pages"] = pages

    return book, {
        "chapters": len(chapters),
        "pages": len(pages),
        "contents_pages": contents_page_count,
        "body_pages": body_pages,
        "front_matter": front_matter,
    }


def main() -> None:
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")

    parser = argparse.ArgumentParser(
        description="从 .txt/.docx/.doc 生成 GoldenParadigm 小说书 JSON 草稿")
    parser.add_argument("input", type=Path, help="输入文档")
    parser.add_argument("-o", "--output", type=Path, help="输出 JSON；默认与输入同名")
    parser.add_argument("--story-chapters", action="store_true",
                        help="输入使用“故事X / 章节Y”标题，自动合并为 a-b 章节名")
    parser.add_argument("--no-title-page", action="store_true",
                        help="不生成首页（默认会把书名和作者放在献词页）")
    parser.add_argument("--contents-title", default="目录", help="目录页标题")
    parser.add_argument("--accent", help="主题色，例如 #F09C00；缺省保留原版蓝色")
    parser.add_argument("--wrap-width", type=float, default=DEFAULT_WRAP_WIDTH,
                        help="正文换行宽度（Minecraft 像素），默认 235")
    parser.add_argument("--text-lines", type=int, default=DEFAULT_TEXT_LINES,
                        help="普通正文页行数，默认 20")
    parser.add_argument("--chapter-lines", type=int, default=DEFAULT_CHAPTER_LINES,
                        help="章节首页正文行数，默认 18")
    parser.add_argument("--contents-links", type=int, default=DEFAULT_CONTENTS_LINKS,
                        help="每张目录页的条目数，默认 15")
    args = parser.parse_args()

    if args.wrap_width <= 0 or args.text_lines <= 0 \
            or args.chapter_lines <= 0 or args.contents_links <= 0:
        parser.error("--wrap-width、--text-lines、--chapter-lines、--contents-links 必须为正数")
    if not args.input.is_file():
        parser.error(f"找不到输入文件：{args.input}")

    accent = args.accent.strip() if args.accent else None
    if accent:
        if not re.fullmatch(r"#?[0-9a-fA-F]{6}", accent):
            parser.error("--accent 必须是 #RRGGBB 形式的颜色")
        if not accent.startswith("#"):
            accent = "#" + accent

    output = args.output or args.input.with_suffix(".json")
    lines = read_lines(args.input)
    if args.story_chapters:
        title, author, chapters = parse_story_document(lines)
    else:
        title, author, chapters = parse_document(lines)

    if args.input.suffix.lower() == ".docx":
        # docx 的段落没有空行；去掉行尾标点恰好触发行首禁则时产生的空行。
        for chapter in chapters:
            chapter.drop_empty_wrap_lines = True

    # 标题按 1.2 倍绘制且不换行，所以安全宽度比正文更小。
    title_width = args.wrap_width / 1.2
    long_titles = [
        chapter.title for chapter in chapters
        if display_width(chapter.title) > title_width
    ]
    book, stats = build_book(
        title, author, chapters,
        title_page=not args.no_title_page,
        contents_title=args.contents_title,
        accent=args.accent,
        wrap_width=args.wrap_width,
        text_lines=args.text_lines,
        chapter_lines=args.chapter_lines,
        contents_links=args.contents_links,
    )

    output.parent.mkdir(parents=True, exist_ok=True)
    with output.open("w", encoding="utf-8", newline="\n") as handle:
        json.dump(book, handle, ensure_ascii=False, indent=2)
        handle.write("\n")

    print(f"书名：{title}")
    print(f"作者：{author or '（未填写）'}")
    print(f"章节：{stats['chapters']}，总页数：{stats['pages']}，"
          f"其中目录 {stats['contents_pages']} 页、正文 {stats['body_pages']} 页")
    if long_titles:
        print("警告：以下章节标题可能超出书页宽度：")
        for chapter_title in long_titles:
            print(f"  - {chapter_title}")
    print(f"已写出：{output}")
    print("把文件放进 assets/<命名空间>/novels/<书名>.json 即可被游戏读取。")


if __name__ == "__main__":
    main()
