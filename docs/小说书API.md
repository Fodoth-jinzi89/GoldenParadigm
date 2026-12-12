# 小说书 API

这是一套用 JSON 描述小说书、并在客户端用对开书本界面阅读的 API。它取代了旧版
CustomNPC+ 依赖 mantle 的 XML 手册：页面类型、目录跳转和正文排版都保留，但数据不再经过
`BookPage` / `GuiManual`。

当前仓库自带两本示例书：《午夜大狗好奇故事》（由旧版
`assets/customnpcs/manuals/zh_CN/curious_incident.xml` 转换而来）和《天钟之国2》。
路径分别是 `assets/goldenparadigm/novels/midnight_dog.json` 与
`assets/goldenparadigm/novels/tianzhong_zhiguo_2.json`。

---

## 1. 文件位置

```
src/main/resources/assets/<namespace>/novels/<book>.json
```

书的 id 就是 `<namespace>:<book>`。例如
`assets/goldenparadigm/novels/midnight_dog.json` 的 id 是
`goldenparadigm:midnight_dog`。

只放在 `assets` 里即可：阅读界面是纯客户端内容，服务端不需要这本书。客户端资源重载时
`GPNovelBookReloadListener` 会重新读取全部 `novels/*.json`，不需要重启游戏。

---

## 2. JSON 结构

```json
{
  "title": "午夜大狗好奇故事",
  "author": "大骨头",
  "pages": [
    {
      "type": "dedicate",
      "image": "goldenparadigm:textures/novel/big_bone.png",
      "dedication": "献给 草坪组",
      "text": "特别感谢 Mark Haddon 的原作……"
    },
    {
      "type": "contents",
      "title": "目录",
      "links": [
        { "text": "(4) 大骨头，午夜好奇", "jump": 4 },
        { "text": "(6) 钱净，负负得正", "jump": 6 }
      ]
    },
    {
      "type": "chapter",
      "title": "(4) 大骨头，午夜好奇",
      "text": "现在是午夜过后七又八分之六分钟……"
    },
    {
      "type": "text",
      "text": "我驱动身上的法术卷轴……"
    }
  ]
}
```

根对象：

| 字段 | 必填 | 说明 |
|---|---|---|
| `title` | 否 | 书名，缺省为书的 id。支持第 3 节的文本写法。 |
| `author` | 否 | 作者；会显示在物品提示里，生成器也会把它放到首页。 |
| `accent` | 否 | 主题色 `#RRGGBB`；缺省保留原版蓝色。用于书页边框、按钮悬停和目录悬停的染色蒙版。 |
| `pages` | 是 | 页面数组，不能为空。顺序就是阅读顺序。 |

### 2.1 页面类型

每页的 `type` 决定其余字段。为了迁移旧稿，也接受 `novel_dedicate`、
`novel_contents`、`novel_chapter`、`novel_text` 这几个旧名字。

| `type` | 字段 | 说明 |
|---|---|---|
| `dedicate` | `image`、`dedication`、`text` | 献词页。`image` 可省略；给出时按 128×128 贴图读取，界面上缩到 96×96。`dedication` 加粗居中，`text` 斜体居中。 |
| `contents` | `title`、`links` | 目录页。`links` 可以嵌套。 |
| `chapter` | `title`、`text` | 章节页。标题加粗居中并带分隔线，正文从线下方开始。 |
| `text` | `text` | 普通正文页，从页面左上角开始。 |

### 2.2 目录跳转

每条 `links` 元素：

```json
{ "text": "(6) 钱净，负负得正", "jump": 8 }
```

| 字段 | 必填 | 说明 |
|---|---|---|
| `text` | 是 | 目录里显示的文字。 |
| `jump` | 是 | 目标页在 `pages` 数组里的下标，**从 0 开始**。 |
| `links` | 否 | 子条目，形成缩进层级。 |

`jump` 不是“正文第几页”。这样在书前增删献词页或目录页时，目录条目不用跟着改数字。
解析时会检查目标是否越界；指向非章节页是允许的（比如跳到后记），但生成器产出的
目录条目都指向章节页。

### 2.3 正文

`text` 是普通字符串，支持：

- 换行 `\n`；
- 原版格式码，例如 `§l` 加粗、`§r` 重置、`§1` 深蓝。字体仍会解析这些字符；
- 字体自动换行。正文按窗口等比缩放，页面容量与参考排版一致；超过页面的部分会被裁掉，
  所以一本书的分页仍由 JSON 的页面划分决定，不会自动续页。
- 只由 `*` / `＊` / `·` / `•` 和空白组成、且至少有三个标记的行（例如 `* * *`）会作为
  小节分隔线居中绘制。
- 以 `# ` 开头的行会居中加粗，`# ` 标记本身不显示；生成器用它表示故事内的小节标题。

---

## 3. 文本组件

所有文本字段除了普通字符串，还接受原版风格的文本组件对象：

```json
{ "text": "纯文本" }
```

```json
{ "translate": "book.goldenparadigm.example.title", "with": ["额外参数"] }
```

也接受数组，按顺序拼接：

```json
["第一段", { "translate": "book.goldenparadigm.example.tail" }]
```

`GPNovelText.parse` 只处理 `text`、`translate`、`with` 与数组；点击事件、悬停事件、颜色等
完整样式字段不在这里展开。原版 `§` 格式码已经能覆盖现有书的排版需求。

---

## 4. 对开显示与页码

页面按数组顺序两张一组显示：

```
pages[0] | pages[1]
pages[2] | pages[3]
...
```

翻页、目录跳转、章节跳转都会把当前页对齐到偶数下标，所以一张对开页始终是
“偶数页在左、奇数页在右”。

正文页码从第一张非前置页开始算：

- 开头的 `dedicate` / `contents` 页不显示页码；
- 第一张 `chapter` / `text` 页显示页码 1，之后依次递增。

在 JSON 里，《午夜大狗好奇故事》当前是 1 张献词 + 3 张目录，共 4 页前置页，所以第一张
章节页是 `pages[4]`，显示页码 1。目录页数会随章节数和每页条目数变化。

正文换行使用 ICU 的语义断行（按标点、单词等自然边界断行）。GoldenTweaks 已安装时
由它的同名 `Font.split` mixin 处理，本模组会跳过，避免重复注入。

阅读进度按书的 id 保存在客户端 `config/goldenparadigm-novel-progress.json`：关闭阅读
界面时写入当前对开页，下次打开同一本书时自动恢复并校验页码范围。

---

## 5. Java 侧

### 5.1 查询

```java
GPNovelBook book = GPNovelBooks.get(
        ResourceLocation.fromNamespaceAndPath("goldenparadigm", "midnight_dog"));
```

`GPNovelBook` 提供：

| 方法 | 说明 |
|---|---|
| `id()` / `title()` / `author()` | 书的 id、书名与作者。 |
| `pages()` / `page(int)` / `pageCount()` | 页面模型。越界时 `page` 返回 `null`。 |
| `chapterPages()` | 所有章节页下标。 |
| `firstChapterPage()` / `firstContentsPage()` | 第一个章节 / 目录页，找不到为 -1。 |
| `nextChapterPage(int)` / `previousChapterPage(int)` | 章节导航。 |
| `bodyStart()` / `printedPageNumber(int)` | 正文起点与显示页码。 |
| `describe()` | 重载日志用的摘要。 |

`GPNovelBooks` 在客户端资源重载时由 `GPNovelBookReloadListener` 填充；`getVersion()` 可用于
判断书库有没有换过一代。

### 5.2 打开阅读界面

```java
GPNovelScreen.open(book);
```

界面本身是 `api.novel.gui.GPNovelScreen`，位于 API 层，只依赖书本模型和客户端阅读进度
存储，不依赖本模组的物品或注册表。左右页使用 `bookleftdog.png` / `bookrightdog.png`
（各 206×200）；书本以 640×360 逻辑窗口为参考等比缩放，在其它窗口尺寸下始终完整显示，
物理占屏比例不随全局 GUI 缩放变化。翻页按钮使用 `novel_arrows.png` 预生成的左右箭头，章节按钮使用
`npcbook.png` 的 11×12 精灵；所有文字与点击区域都相对书本左上角计算。操作方式：

| 操作 | 行为 |
|---|---|
| 左右方向键 / PageUp / PageDown | 前后翻一张对开页 |
| 鼠标滚轮 | 同上 |
| Home | 跳到第一张目录页 |
| 目录条目 | 点击跳到 `jump` 指定的页 |
| 书页左右下角的弯箭头 | 前后翻页 |
| 书页底部的双箭头 | 上一章 / 下一章 |
| 书页底部的房子 | 回到目录 |
| Esc | 关闭 |

阅读界面会把自己登记为 EMI / JEI 的全屏排除区，并把屏幕类名加入 FTB Library 的侧边栏
黑名单，避免配方查看器或 FTB 按钮盖在书页上。三个模组缺失时对应兼容类不会被加载。

书页边框与按钮高光通过 `bookleftdog_tint.png` / `bookrightdog_tint.png` /
`npcbook_tint.png` / `novel_arrows_tint.png` 染色：JSON 的 `accent` 给出颜色时，
蒙版用该颜色覆盖原来的蓝色；缺省不绘制蒙版，保留原版蓝色。

### 5.3 单物品与书本数据

所有小说书共用同一个物品 id：`goldenparadigm:novel_book`。具体读哪一本由 stack 上的
`custom_data.NovelId` 决定，`custom_model_data` 只负责切换图标，做法与 modonomicon
用数据组件区分书本一致。

```java
ItemStack dog = GPItems.novelBook(GPItems.NOVEL_MIDNIGHT_DOG_ID, 1);
ItemStack skina = GPItems.novelBook(GPItems.NOVEL_TIANZHONG_ID, 2);
```

生成物品时写入的数据等价于：

```mcfunction
give @s goldenparadigm:novel_book[custom_data={NovelId:"goldenparadigm:midnight_dog"},custom_model_data=1]
```

右键由客户端的 `GPNovelClient` 接手，从 `custom_data` 读取 id、查书库并开窗；不必注册
菜单，也不需要发数据包。物品名称由书本标题动态生成，统一为 `《标题》`；没有合法
`NovelId` 时回退到普通物品名。

`novel_book.json` 里用 `custom_model_data` 的模型覆盖切换两套图标；没有专门图标的书
继续使用缺省的 `novel_book.png`：

```json
"overrides": [
  { "predicate": { "custom_model_data": 1 }, "model": "goldenparadigm:item/novel_book_dog" },
  { "predicate": { "custom_model_data": 2 }, "model": "goldenparadigm:item/novel_book_skina" }
]
```

`novel_book_dog` / `novel_book_skina` 现在只是模型文件名，不再注册成独立物品；新增书只要
写入 `NovelId`，再按需增加一个 `custom_model_data` 覆盖即可。

---

## 6. 旧 XML 迁移对照

| 旧 XML | 新 JSON |
|---|---|
| `<page type="novel_dedicate">` | `"type": "dedicate"` |
| `<dedication>` | `"dedication"` |
| `<location>` | `"image"`（写成资源位置） |
| `<page type="novel_contents">` | `"type": "contents"` |
| `<link><text>…</text><jump>n</jump></link>` | `{ "text": "…", "jump": n }` |
| `<page type="novel_chapter">` | `"type": "chapter"` |
| `<chapter>` | `"title"` |
| `<page type="novel_text">` | `"type": "text"` |
| `<text>` | `"text"` |

旧 XML 的 `jump` 是正文页码（第一张正文页为 1）；新 JSON 的 `jump` 是 `pages` 的绝对下标。
转换公式是：

```
新 jump = 前置页数（献词 + 目录） + 旧 jump - 1
```

示例书的转换脚本按这个公式计算，并校验每条跳转都落在章节页上。

---

## 7. 边界

- 书本数据只放客户端；服务端没有 `novels` 目录，`GPNovelBooks.get` 在服务端通常返回
  `null`。不要在服务端逻辑里依赖它。
- 游戏本身不会自动续页；请用第 8 节的生成器，或手工划分 `pages`。
- 献词页插画按 128×128 读取；换成其它尺寸会按 128×128 的 UV 采样，显示会错位。
- 书的 id 只取 `novels/` 下的一层文件名；嵌套子目录会被忽略并打警告。

---

## 8. 从 .txt / .docx / .doc 生成草稿

`script/novel_book.py` 会把一份按固定格式写的文档转换成可直接放进
`assets/<命名空间>/novels/` 的 JSON，并自动分页、生成目录和章节跳转。

### 8.1 输入格式

```text
书名
作者

（1）第一章标题
第一章正文……
第一章正文……

（2）第二章标题
第二章正文……
```

- 第一行非空行是书名，第二行非空行是作者。
- 章节标题以 `（1）` / `(1)` 之类开头；标题文字保留原样。
- 第一个章节标题之前的非空文字会作为「前言」一章；完全没有章节标题时整段作为「正文」。
- 段落换行会保留；空行会变成页面里的空行。
- `.docx` 的段落换行会保留；粗体、斜体、下划线、删除线和字体颜色会转换成
  `§l`、`§o`、`§n`、`§m` 和对应的 `§0`–`§f` 颜色代码（颜色取最接近的 Minecraft 颜色）。
  和正文默认中文字体不同的 run 会转成 `§8` 灰色，用来保留原文的引用/示例排版。
- 组合附加符号和 `Mn` / `Me` / `Cf` 字符按 0 宽度计算，颜文字、泰文附加符号等不会被
  误判超宽而拆成两行。
- `.doc` 经 antiword/LibreOffice/Word 转文本时没有样式信息，仍需手工补 `§` 代码。

### 8.2 用法

```bash
python script/novel_book.py input.txt -o output.json
python script/novel_book.py input.docx -o output.json
python script/novel_book.py input.doc -o output.json
```

- `.docx` 使用标准库直接解析，不需要安装 `python-docx`。
- `.doc` 会依次尝试 `antiword`、LibreOffice 和 Windows 上的 Word COM；三者都没有时，
  请先用 Word/LibreOffice 另存为 `.docx` 或导出 `.txt`。
- 默认会把书名/作者放在第一张献词页；`--no-title-page` 可跳过它。
- `--accent "#F09C00"` 可写入主题色；缺省保留原版蓝色。
- 默认换行宽度 227 像素（按 8px 汉字估算，行尾标点最多到 235）、正文页 21 行、章节首页
  19 行、每张目录 16 条；`--wrap-width`、`--text-lines`、`--chapter-lines`、
  `--contents-links` 可覆盖这些值。
- 如果输入使用 `标题：…` / `作者：…`，以及 `故事一` / `章节一` 两级标题，加
  `--story-chapters`：
  - 章节名会合并成 `故事号-章节号 故事名-章节名`，例如 `1-1 不相关的-末日`；
  - 故事标题和第一章之间的引言会单独生成 `<故事号>-0 <故事名>` 一章；
  - 原文档中无缩进的行会作为章内小节标题，写成 `# …`，阅读时居中加粗；
  - `＊ ＊ ＊`、`*   *   *` 等分隔线会统一成 `* * *`，阅读时居中。

### 8.3 分页说明

生成器按参考窗口的排版估算：正文宽度约 227 像素、行高 10 像素；按 8px 汉字宽度
估算，行尾标点最多额外占一个汉字，实际最长 235 像素。正文页 21 行、章节首页 19 行；
换行时会避免标点独占一行，必要时从上一行回退一个字符。生成的是草稿；
如果某页在游戏里仍然略长或略短，可以直接改 JSON 的页面划分，或调整上面的参数重新生成。
