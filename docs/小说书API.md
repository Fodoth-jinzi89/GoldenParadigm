# 小说书 API

这是一套用 JSON 描述小说书、并在客户端用对开书本界面阅读的 API。它取代了旧版
CustomNPC+ 依赖 mantle 的 XML 手册：页面类型、目录跳转和正文排版都保留，但数据不再经过
`BookPage` / `GuiManual`。

当前仓库自带一本示例书《午夜大狗好奇故事》，由旧版
`assets/customnpcs/manuals/zh_CN/curious_incident.xml` 转换而来，路径是
`assets/goldenparadigm/novels/midnight_dog.json`。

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
  "pages": [
    {
      "type": "dedicate",
      "image": "goldenparadigm:textures/novel/big_bone.png",
      "dedication": "献给 草坪组",
      "text": "特别感谢 Mark Haddon 的原作……"
    },
    {
      "type": "contents",
      "title": "§r§1§l目录§r",
      "links": [
        { "text": "(4) 大骨头，午夜好奇", "jump": 5 },
        { "text": "(6) 钱净，负负得正", "jump": 8 }
      ]
    },
    {
      "type": "chapter",
      "title": "§r§1§l(4) 大骨头，午夜好奇§r",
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
解析时会检查目标是否越界；指向非章节页是允许的（比如跳到后记），但示例转换出来的
53 条目录都指向章节页。

### 2.3 正文

`text` 是普通字符串，支持：

- 换行 `\n`；
- 原版格式码，例如 `§l` 加粗、`§r` 重置、`§1` 深蓝。字体仍会解析这些字符；
- 字体自动换行。每页正文按 0.8 倍缩放绘制，约能容纳 20 行、每行约 20 个汉字。超过页面的
  部分会被裁掉，所以一本书的分页仍由 JSON 的页面划分决定，不会自动续页。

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

在 JSON 里，示例书的目录页有 1 张献词 + 4 张目录，共 5 页前置页，所以第一张章节页是
`pages[5]`，显示页码 1。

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
| `id()` / `title()` | 书的 id 与书名。 |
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

界面本身是 `api.novel.gui.GPNovelScreen`，位于 API 层，只依赖书本模型，不依赖本模组的
物品或注册表。左右页使用 `bookleftdog.png` / `bookrightdog.png`（各 206×200）；书本以
640×360 逻辑窗口为参考等比缩放，在其它窗口尺寸下始终完整显示，物理占屏比例不随全局
GUI 缩放变化。翻页按钮使用 `novel_arrows.png` 预生成的左右箭头，章节按钮使用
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

### 5.3 注册一本书物品

```java
public static final DeferredItem<Item> MY_BOOK =
        GPItems.ITEMS.register("my_book", () -> new GPNovelBookItem(
                ResourceLocation.fromNamespaceAndPath("mymod", "my_novel"),
                new Item.Properties().stacksTo(1)));
```

`GPNovelBookItem` 只保存小说 id；右键由客户端的 `GPNovelClient` 接手，查书库并开窗。
不必注册菜单，也不需要发数据包。一个物品指向一本书；要多本书就注册多个物品，或按
自己的规则生成不同 id 的物品。

物品模型沿用普通物品：

```json
{
  "parent": "minecraft:item/generated",
  "textures": { "layer0": "goldenparadigm:item/novel_book" }
}
```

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
- 每页不会自动续页。正文过长会被裁剪，分页仍需在 JSON 里手工划分。
- 献词页插画按 128×128 读取；换成其它尺寸会按 128×128 的 UV 采样，显示会错位。
- 书的 id 只取 `novels/` 下的一层文件名；嵌套子目录会被忽略并打警告。
