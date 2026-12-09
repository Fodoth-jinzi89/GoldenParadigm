"""一套机壳连接纹理美术的全部流程，集中在这里。

机壳的美术由两张 32×32 手绘图派生——一张底纹、一张边框——之后每一步都是机械操作：边框变成十六种
连通状态，变成角块，变成八方向总表，再变成其余七种布局。把顺序和规则都摆对就是全部工作量，所以它们
放在一起，而不是散在十几个脚本里、只靠一次对话记录先后顺序。

命令：

    pipeline <base> <frame> <prefix>      底纹 + 边框 -> 全部派生图纸
    casing   <base> <frame> <id>          底纹 + 边框 -> 直接产出模组要的两张图
    corners  <frame> <out>                只做角块
    omni     <ctm> <corners> <out>        4×4 状态表 -> 八方向总表
    layout   <omni> <layout> <out>        八方向总表 -> 其余七种布局之一
    verify   <sheet> [layout]             按连通状态逐格校验图纸
    seams    <omni> [w] [h]               报告内部接缝上的描边像素
    show     <sheet> <index> [grid]       逐像素打印某一格
    preview  <sheet> <w> <h> [out]        按游戏的取图规则铺一片方块网格
    layouts                               列出八种布局及其图纸尺寸

规则，以及它们为什么是这样：

  * 边框按 6 / 20 / 6 的九宫格切分。一格只保留它「开口」那一侧的边框片段，其余部分用中间块平铺。
    正因如此，一张边框才能服务全部十六种状态。

  * 角块不是另画的一张图：它就是边框的四个角片，原样留下、再首尾翻转。翻转的意义是把每个角标放到
    它要闭合的那个角上。

  * 八方向索引是 Create 自己那张表的转写。那里错一个项，整列格子都会移位，看起来像美术出了错；
    `verify` 就是用来抓这个的。

  * 从八方向总表派生更简单的布局是有损的，而且只在一个方向上可逆。八方向总表区分 47 种状态；更简单的
    布局读的邻居更少，于是它的好几格会塌缩成对方的一格。选图时假设「表面绕着拐角继续延伸」，
    这一步不可逆。
"""
import io
import itertools
import json
import os
import sys

from PIL import Image

# ------------------------------------------------------------------ 常量

SIDES = ("up", "down", "left", "right")
CORNERS = ("topLeft", "topRight", "bottomLeft", "bottomRight")
ALL = SIDES + CORNERS

CELL = 32
RECT_GRID = 4
OMNI_GRID = 8

# 32 = 6 + 20 + 6：边框厚 6px，内部 20px。实际切分点由 border_thickness() 测量，这里只是约定值。
NINE_CUTS = (0, 6, 26, 32)

# Create 的八种布局，值是每种布局每个轴向的格子数。
LAYOUTS = {
    "HORIZONTAL": 2,
    "HORIZONTAL_KRYPPERS": 2,
    "VERTICAL": 2,
    "OMNIDIRECTIONAL": 8,
    "ROOF": 4,
    "ROOF_STAIR": 4,
    "CROSS": 4,
    "RECTANGLE": 4,
}


def luminance(pixel):
    return (pixel[0] * 299 + pixel[1] * 587 + pixel[2] * 114) // 1000


# -------------------------------------------------------------- 索引公式
# 全部转写自 Create 的 AllCTTypes，每个布局单独一个函数，方便与原表对照阅读。
# 只有 OMNIDIRECTIONAL 读对角线。


def idx_horizontal(ctx):
    return (1 if ctx["right"] else 0) + (2 if ctx["left"] else 0)


def idx_horizontal_kryppers(ctx):
    if not ctx["right"] and not ctx["left"]:
        return 0
    return 3 if not ctx["right"] else (2 if not ctx["left"] else 1)


def idx_vertical(ctx):
    return (1 if ctx["up"] else 0) + (2 if ctx["down"] else 0)


def idx_omni(ctx):
    tile_x = 0
    tile_y = 0
    borders = ((0 if ctx["up"] else 1) + (0 if ctx["down"] else 1)
               + (0 if ctx["left"] else 1) + (0 if ctx["right"] else 1))
    if ctx["up"]:
        tile_x += 1
    if ctx["down"]:
        tile_x += 2
    if ctx["left"]:
        tile_y += 1
    if ctx["right"]:
        tile_y += 2

    if borders == 0:
        if ctx["topRight"]:
            tile_x += 1
        if ctx["topLeft"]:
            tile_x += 2
        if ctx["bottomRight"]:
            tile_y += 2
        if ctx["bottomLeft"]:
            tile_y += 1

    if borders == 1:
        if not ctx["right"] and (ctx["topLeft"] or ctx["bottomLeft"]):
            tile_y = 4
            tile_x = -1 + (1 if ctx["bottomLeft"] else 0) + (1 if ctx["topLeft"] else 0) * 2
        if not ctx["left"] and (ctx["topRight"] or ctx["bottomRight"]):
            tile_y = 5
            tile_x = -1 + (1 if ctx["bottomRight"] else 0) + (1 if ctx["topRight"] else 0) * 2
        if not ctx["down"] and (ctx["topLeft"] or ctx["topRight"]):
            tile_y = 6
            tile_x = -1 + (1 if ctx["topLeft"] else 0) + (1 if ctx["topRight"] else 0) * 2
        if not ctx["up"] and (ctx["bottomLeft"] or ctx["bottomRight"]):
            tile_y = 7
            tile_x = -1 + (1 if ctx["bottomLeft"] else 0) + (1 if ctx["bottomRight"] else 0) * 2

    if borders == 2 and (
            (ctx["up"] and ctx["left"] and ctx["topLeft"])
            or (ctx["down"] and ctx["left"] and ctx["bottomLeft"])
            or (ctx["up"] and ctx["right"] and ctx["topRight"])
            or (ctx["down"] and ctx["right"] and ctx["bottomRight"])):
        tile_x += 3

    return tile_x + 8 * tile_y


def idx_cross(ctx):
    return ((1 if ctx["up"] else 0) + (2 if ctx["down"] else 0)
            + (4 if ctx["left"] else 0) + (8 if ctx["right"] else 0))


def idx_rectangle(ctx):
    x = 2 if (ctx["left"] and ctx["right"]) else (3 if ctx["left"] else (1 if ctx["right"] else 0))
    y = 1 if (ctx["up"] and ctx["down"]) else (2 if ctx["up"] else (0 if ctx["down"] else 3))
    return x + y * 4


ROOF_STAIR_MAP = [[1, 6, 9, 4], [14, 12, 13, 15], [2, 10, 8, 0], [5, 5, 5, 5]]


def idx_roof_stair(ctx):
    kind = (2 if ctx["up"] else 0) + (1 if ctx["right"] else 0)
    rot = (2 if ctx["left"] else 0) + (1 if ctx["down"] else 0)
    return ROOF_STAIR_MAP[kind][rot]


def idx_roof(ctx):
    up_drops = ctx["down"] and not ctx["up"] and (ctx["left"] or ctx["right"])
    down_drops = not ctx["down"] and ctx["up"] and (ctx["left"] or ctx["right"])
    left_drops = not ctx["left"] and ctx["right"] and (ctx["up"] or ctx["down"])
    right_drops = ctx["left"] and not ctx["right"] and (ctx["up"] or ctx["down"])

    if up_drops:
        if left_drops:
            return 0 if ctx["bottomRight"] else 5
        if right_drops:
            return 2 if ctx["bottomLeft"] else 5
        return 1
    if down_drops:
        if left_drops:
            return 8 if ctx["topRight"] else 5
        if right_drops:
            return 10 if ctx["topLeft"] else 5
        return 9
    if left_drops:
        return 4
    if right_drops:
        return 6
    if ctx["up"] and ctx["down"] and ctx["left"] and ctx["right"]:
        if ctx["bottomLeft"] and ctx["topRight"]:
            if ctx["topLeft"] and not ctx["bottomRight"]:
                return 12
            if ctx["bottomRight"] and not ctx["topLeft"]:
                return 15
            if not ctx["bottomRight"] and not ctx["topLeft"]:
                return 7
        if ctx["bottomRight"] and ctx["topLeft"]:
            if ctx["topRight"] and not ctx["bottomLeft"]:
                return 13
            if ctx["bottomLeft"] and not ctx["topRight"]:
                return 14
            if not ctx["bottomLeft"] and not ctx["topRight"]:
                return 11
        return 5
    return 5


INDEX_OF = {
    "HORIZONTAL": idx_horizontal,
    "HORIZONTAL_KRYPPERS": idx_horizontal_kryppers,
    "VERTICAL": idx_vertical,
    "OMNIDIRECTIONAL": idx_omni,
    "ROOF": idx_roof,
    "ROOF_STAIR": idx_roof_stair,
    "CROSS": idx_cross,
    "RECTANGLE": idx_rectangle,
}


def contexts():
    return [dict(zip(ALL, bits)) for bits in itertools.product((False, True), repeat=8)]


def cell_states(layout):
    """某种布局的每一格代表哪个连通状态；多个状态落到同一格时取先到的那个。"""
    table = {}
    index_of = INDEX_OF[layout]
    for ctx in contexts():
        table.setdefault(index_of(ctx), ctx)
    return table


# ------------------------------------------------------------------- 美术步骤


def rectangle_states():
    """RECTANGLE 的每个格号代表哪个连通状态。"""
    return cell_states("RECTANGLE")


# 十六种连通状态，排成 8×8 的 4px 方格阵。每个字母指边框的一块，遵循画图时依据的公式：
#
#     A B A G G G G B        A B    边框左上 / 右上象限
#     E F E 0 0 0 0 F        C D    边框左下 / 右下象限
#     E F E 0 0 0 0 F        E F    横带：E 是它的左端，F 是穿过它的一行
#     E F E 0 0 0 0 F        G H    竖带：G 是它的上半，H 是穿过它的一行
#     E F E 0 0 0 0 F        0      中心，平铺
#     C D C H H H H D
#     A B A G G G G B
#     C D C H H H H D
#
# 一格在「开口」的那一侧保留边框，在「连通」的那一侧续进底纹，八行正好把这件事写清楚。
# 把它读成像素窗口，一张 32×32 的图才能产出全部十六种状态。

# 每项是边框上 16×16 窗口的 (源 x, 源 y)。边框为 32×32，所以这些窗口就是四个象限与两条中带。
CT_PIECES = {
    "A": (0, 0),
    "B": (16, 0),
    "C": (8, 0),
    "D": (0, 8),
    "E": (16, 8),
    "F": (0, 16),
    "G": (16, 16),
    "H": (8, 16),
}

CT_LAYOUT = (
    "ABACCCCB",
    "DED....E",
    "DED....E",
    "DED....E",
    "DED....E",
    "FGFHHHHG",
    "ABACCCCB",
    "FGFHHHHG",
)


def border_thickness(frame):
    """角块的边长：九宫格该在哪里切。

    量法是从边缘向内数「整行铺满」的行数，但单靠它不够：一张角上有斜纹装饰的模板（PP）只在
    最外 2 行是满的，它的角块却延伸到 6px；而一张线条简洁的模板（PE）最外 4 行都满，角块就是
    4px。区分点是 4 —— 实心区不到 4 行说明角块比实心区更大，取模板的 6px 网格。
    """
    width, height = frame.size
    solid = 0
    for y in range(height // 2):
        row = [frame.getpixel((x, y))[3] for x in range(width)]
        if all(alpha > 16 for alpha in row):
            solid += 1
        else:
            break

    # 实心区够厚，就是角块本身；太薄说明角块被装饰包着，仍按 6px 网格切。
    return solid if solid >= 4 else 6


# 贴着图纸内部的那四块——C、H 在横向带上，D、E 在纵向带上——不是原样复制窗口。边框上取下的窗口
# 带着边框的渐变收边，整块贴上去会在接缝处读成一道缝。实际做法是取该窗口的中间带，向外镜像铺满
# 16px 方块，把渐变变成一道可以跨接缝延续的重复花纹。
#
# 带的宽度是窗口的四分之一，这样 6px 角与 4px 角的镜像都能对上：它跨越的渐变与所属的角成正比。
CT_MIRROR_X = {"C", "H"}
CT_MIRROR_Y = {"D", "E"}


def _mirror_axis(piece, axis):
    """沿一个轴向用「中间带向外镜像」填满整块。"""
    width, height = piece.size
    length = width if axis == "x" else height
    quarter = length // 4
    out = Image.new("RGBA", piece.size, (0, 0, 0, 0))

    for index in range(height if axis == "x" else width):
        if axis == "x":
            line = [piece.getpixel((x, index)) for x in range(width)]
        else:
            line = [piece.getpixel((index, y)) for y in range(height)]

        band = line[quarter:quarter + 2 * quarter]
        if len(band) < 2 * quarter:
            rebuilt = line
        else:
            lead = band[:quarter][::-1]
            tail = band[:quarter]
            built = lead + band + tail
            # 只有窗口本身比方块还窄时才会仍然不够长，重复这条带补足。
            while len(built) < length:
                built = built + band
            rebuilt = built[:length]

        for position in range(length):
            if axis == "x":
                out.putpixel((position, index), rebuilt[position])
            else:
                out.putpixel((index, position), rebuilt[position])
    return out


def _mirror_x(piece):
    return _mirror_axis(piece, "x")


def _mirror_y(piece):
    return _mirror_axis(piece, "y")


def build_rectangle_sheet(frame):
    """4×4 状态表：十六种状态，每格 32×32，由边框上的 16×16 窗口拼出。

    图纸中心保持透明，好让底纹透出来——这就是布局图里中间是点、而不是字母的原因。
    """
    sheet = Image.new("RGBA", (CELL * RECT_GRID, CELL * RECT_GRID), (0, 0, 0, 0))
    window = 16

    for row, line in enumerate(CT_LAYOUT):
        for column, letter in enumerate(line):
            if letter == ".":
                continue
            x, y = CT_PIECES[letter]
            piece = frame.crop((x, y, x + window, y + window))
            if letter in CT_MIRROR_X:
                piece = _mirror_x(piece)
            elif letter in CT_MIRROR_Y:
                piece = _mirror_y(piece)
            sheet.paste(piece, (column * window, row * window))
    return sheet


def build_rectangle_cell(frame, base, state, size=CELL):
    """4×4 表里的一格，给只需要单个状态、不想要整张表的调用方。

    与布局互为逆运算：一格在「开口」的边上有边框，所以四边都连通的一格是空的。
    """
    tile = Image.new("RGBA", (size, size), (0, 0, 0, 0))

    # 先算出这个状态在表里的格号，再从排好的表里裁出来。
    index = idx_rectangle(state)
    sheet = build_rectangle_sheet(frame)
    column, row = index % RECT_GRID, index // RECT_GRID
    return sheet.crop((column * size, row * size, (column + 1) * size, (row + 1) * size))


def build_corner_tile(frame):
    """角块：边框的四个角片，留在原位。

    切分点是量出来的，不是假设的：按 4px 边框画的模板，角就在前 4px 里，若按 6px 切，会把侧边
    的一截切进角里，角标形状就错了。

    这里不做任何旋转。早先的版本会把结果转 180°，这对「角标中心对称」的模板恰好是空操作（所以它
    通过了），但对不中心对称的模板会把角标挪到对面的角上，于是角标闭合的是错误的一侧。让角片留在
    它被画下的位置，角标才会落在它要闭合的那个角上。
    """
    width, height = frame.size
    border = border_thickness(frame)
    cuts = (0, border, width - border, width)

    corners = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    for slot_x, slot_y in ((0, 0), (2, 0), (0, 2), (2, 2)):
        piece = frame.crop((cuts[slot_x], cuts[slot_y], cuts[slot_x + 1], cuts[slot_y + 1]))
        corners.paste(piece, (cuts[slot_x], cuts[slot_y]))
    return corners


def corner_needs(ctx):
    """一种组合需要在哪几个角上贴角标。

    只要两条相邻边连通、而它们之间的对角不连通，就要贴角标——那是表面向内收的凹角。内部格也一样：
    早先的版本会跳过四边全连通的格子，结果那些格子明显缺角标。
    """
    up, down, left, right = (ctx[s] for s in SIDES)
    needs = set()
    if up and left and not ctx["topLeft"]:
        needs.add("topLeft")
    if up and right and not ctx["topRight"]:
        needs.add("topRight")
    if down and left and not ctx["bottomLeft"]:
        needs.add("bottomLeft")
    if down and right and not ctx["bottomRight"]:
        needs.add("bottomRight")
    return frozenset(needs)


def find_marks(corner_sheet, recolour=None):
    """四个角标，按象限取，并裁到只剩角标本身。

    角标是该象限里的不透明像素，而不是其中较暗的那些：模板常用任意颜色，颜色承载的是位置而非明暗，
    用亮度阈值会什么都找不到。

    某个象限没有不透明像素不算错误：整张透明的角块就是「不要角标」的写法，那一格于是保持纯 4×4 的
    样子。
    """
    width, height = corner_sheet.size
    half_w, half_h = width // 2, height // 2
    quadrants = {
        "topLeft": (0, 0, half_w, half_h),
        "topRight": (half_w, 0, width, half_h),
        "bottomLeft": (0, half_h, half_w, height),
        "bottomRight": (half_w, half_h, width, height),
    }

    pixels = corner_sheet.load()
    marks = {}
    for name, (x0, y0, x1, y1) in quadrants.items():
        found = [(x, y) for y in range(y0, y1) for x in range(x0, x1) if pixels[x, y][3] > 16]
        if not found:
            continue
        left = min(x for x, _ in found)
        top = min(y for _, y in found)
        right = max(x for x, _ in found) + 1
        bottom = max(y for _, y in found) + 1

        mark = corner_sheet.crop((left, top, right, bottom))
        if recolour is not None:
            flat = Image.new("RGBA", mark.size, (recolour[0], recolour[1], recolour[2], 255))
            flat.putalpha(mark.split()[3])
            mark = flat
        marks[name] = mark
    return marks


def build_omni_table():
    """八方向总表的每一格：源格号，以及它需要哪些角标。"""
    table = {}
    conflicts = {}
    for ctx in contexts():
        target = idx_omni(ctx)
        entry = (idx_rectangle(ctx), corner_needs(ctx))
        if target in table and table[target] != entry:
            conflicts.setdefault(target, {table[target]}).add(entry)
        else:
            table.setdefault(target, entry)
    return table, conflicts


# 每个角标贴在哪里、朝哪边。
#
# 位置是恒等映射：从边框左上角取下的角标，闭合的就是格子的左上角。这一点是固定的。
#
# 不固定的是角标的*朝向*。角片原本是画在边框角上的，描边朝外；贴进内凹角时它必须朝内，
# 也就是同一块角片绕自己的中心转 180°。所以每个角标在贴之前都会旋转 180°——锚点不动，
# 只有里面的像素翻转。
#
# `--no-flip-marks` 会让它保持原样贴上去。
ANCHOR = {"topLeft": (0, 0), "topRight": (1, 0),
          "bottomLeft": (0, 1), "bottomRight": (1, 1)}


def convert_to_omni(ct_sheet, corner_sheet, recolour=None, flip_marks=True):
    """4×4 状态表加一张角块，改写成八方向总表。"""
    width, height = ct_sheet.size
    if width % RECT_GRID or height % RECT_GRID:
        raise ValueError(f"{width}x{height} 不是 {RECT_GRID}x{RECT_GRID} 的图纸")
    cell = width // RECT_GRID
    if height // RECT_GRID != cell:
        raise ValueError("格子不是正方形")

    table, conflicts = build_omni_table()
    if conflicts:
        raise ValueError(f"存在歧义的格子：{sorted(conflicts)}")

    cells = [ct_sheet.crop((c * cell, r * cell, (c + 1) * cell, (r + 1) * cell))
             for r in range(RECT_GRID) for c in range(RECT_GRID)]

    marks = find_marks(corner_sheet, recolour)

    out = Image.new("RGBA", (cell * OMNI_GRID, cell * OMNI_GRID), (0, 0, 0, 0))
    placed = 0
    for index, (source, needs) in sorted(table.items()):
        tile = cells[source].copy()
        for quadrant in sorted(needs):
            if quadrant not in marks:
                continue
            mark = marks[quadrant]
            if flip_marks:
                # 让角标绕自己的中心翻转 180°，下面的锚点不动。
                mark = mark.transpose(Image.Transpose.ROTATE_180)
            column, row = ANCHOR[quadrant]
            x = 0 if column == 0 else cell - mark.width
            y = 0 if row == 0 else cell - mark.height
            # 用 alpha 合成而不是 paste：带半透明边缘的角标必须与底下的像素混合，
            # 而不是把那片像素（连同它的透明度）直接替换掉。
            overlay = Image.new("RGBA", tile.size, (0, 0, 0, 0))
            overlay.paste(mark, (x, y))
            tile = Image.alpha_composite(tile, overlay)
            placed += 1
        out.paste(tile, ((index % OMNI_GRID) * cell, (index // OMNI_GRID) * cell))
    return out, len(table), placed


def choose_omni_source(group, layout):
    """更简单的布局里，某一格该取八方向总表的哪一格。

    OMNIDIRECTIONAL 是恒等映射——它的每一格都恰好对应一种组合，本身就是对的。

    其余布局则把对角线按「表面绕着拐角继续延伸」补上。这是一个选择，不是查表：那些布局不读对角线，
    所以八方向总表里的好几格对它们的同一格来说同样合适。
    """
    if layout == "OMNIDIRECTIONAL":
        return idx_omni(group[0])

    votes = {}
    for ctx in group:
        filled = dict(ctx)
        for corner, (a, b) in (("topLeft", ("up", "left")), ("topRight", ("up", "right")),
                               ("bottomLeft", ("down", "left")), ("bottomRight", ("down", "right"))):
            filled[corner] = ctx[a] and ctx[b]
        index = idx_omni(filled)
        votes[index] = votes.get(index, 0) + 1
    return max(votes.items(), key=lambda kv: (kv[1], -kv[0]))[0]


def cut_layout(omni_sheet, layout):
    """从八方向总表里切出其余布局中的一种。"""
    grid = LAYOUTS[layout]
    cell = omni_sheet.size[0] // OMNI_GRID
    index_of = INDEX_OF[layout]

    groups = {}
    for ctx in contexts():
        groups.setdefault(index_of(ctx), []).append(ctx)

    out = Image.new("RGBA", (cell * grid, cell * grid), (0, 0, 0, 0))
    picked = {}
    for index in sorted(groups):
        source = choose_omni_source(groups[index], layout)
        picked[index] = source
        tile = omni_sheet.crop(((source % OMNI_GRID) * cell, (source // OMNI_GRID) * cell,
                                (source % OMNI_GRID + 1) * cell, (source // OMNI_GRID + 1) * cell))
        out.paste(tile, ((index % grid) * cell, (index // grid) * cell))
    return out, picked


# ------------------------------------------------------------------- 命令


def cmd_pipeline(argv):
    flip_marks = "--no-flip-marks" not in argv
    argv = [a for a in argv if a != "--no-flip-marks"]
    if len(argv) < 3:
        print("用法：pipeline <base.png> <frame.png> <输出前缀> [--no-flip-marks]")
        return 1
    base_path, frame_path, prefix = argv[0], argv[1], argv[2]

    base = Image.open(base_path).convert("RGBA")
    frame = Image.open(frame_path).convert("RGBA")
    for path, image in ((base_path, base), (frame_path, frame)):
        if image.size != (CELL, CELL):
            print(f"  {path}：期望 {CELL}x{CELL}，实际 {image.size[0]}x{image.size[1]}")
            return 1

    os.makedirs(os.path.dirname(os.path.abspath(prefix)) or ".", exist_ok=True)

    # 底纹重复铺开。直接复制，不做缩放：重采样会把格子之间的接缝糊掉。
    large = Image.new("RGBA", (CELL * RECT_GRID, CELL * RECT_GRID), (0, 0, 0, 0))
    for row in range(RECT_GRID):
        for column in range(RECT_GRID):
            large.paste(base, (column * CELL, row * CELL))
    large.save(f"{prefix}_base_large.png")

    # 4×4 的连通状态表，由边框上的 16px 窗口拼成。中间保持透明，叠加之后那里会露出底纹。
    ct = build_rectangle_sheet(frame)
    ct.save(f"{prefix}_ct.png")

    # 角块，同时单独存一份，方便复用与检查。
    corners = build_corner_tile(frame)
    corners.save(f"{prefix}_r.png")

    # 底纹叠上状态表：边框在上，底纹花纹从中间透出来。
    ctm = Image.alpha_composite(large, ct)
    ctm.save(f"{prefix}_ctm.png")

    # 以及八方向形式，游戏优先用它，因为它能画出内凹角。
    omni, filled, placed = convert_to_omni(ctm, corners, flip_marks=flip_marks)
    omni.save(f"{prefix}_omni.png")

    print(f"  {base_path} + {frame_path} -> {prefix}_*")
    for suffix in ("base_large", "ct", "r", "ctm", "omni"):
        path = f"{prefix}_{suffix}.png"
        with Image.open(path) as image:
            print(f"    {os.path.basename(path):28s} {image.size[0]:3d}x{image.size[1]:<3d} "
                  f"{os.path.getsize(path):6d} B")
    print(f"    八方向总表：填了 {filled} 格，贴了 {placed} 个角标")
    return 0


def cmd_casing(argv):
    """底纹 + 边框 -> 模组资源目录里那两张图。

    模组只消费两张：``<id>.png``（底纹与边框叠好的 32×32，方块与物品栏看到的）和
    ``<id>_ctm.png``（八方向总表）。pipeline 产出的是中间产物，把最后一步手工复制兼改名删掉，
    整套流程就只剩一条命令。

    ``--out`` 可以改输出目录，默认直接写进本仓库的 ``assets/goldenparadigm/textures/block``。
    """
    out_dir = None
    flip_marks = True
    positional = []
    index = 0
    while index < len(argv):
        if argv[index] == "--out" and index + 1 < len(argv):
            out_dir = argv[index + 1]
            index += 2
        elif argv[index] == "--no-flip-marks":
            flip_marks = False
            index += 1
        else:
            positional.append(argv[index])
            index += 1

    if len(positional) < 3:
        print("用法：casing <base.png> <frame.png> <id> [--out 目录] [--no-flip-marks]")
        return 1
    base_path, frame_path, casing_id = positional[0], positional[1], positional[2]

    base = Image.open(base_path).convert("RGBA")
    frame = Image.open(frame_path).convert("RGBA")
    for path, image in ((base_path, base), (frame_path, frame)):
        if image.size != (CELL, CELL):
            print(f"  {path}：期望 {CELL}x{CELL}，实际 {image.size[0]}x{image.size[1]}")
            return 1

    if out_dir is None:
        root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
        out_dir = os.path.join(root, "src", "main", "resources", "assets",
                               "goldenparadigm", "textures", "block")
    os.makedirs(out_dir, exist_ok=True)

    # 方块本身看到的：底纹上叠一层边框。中心透明的地方保留底纹，所以这一步就是普通的 alpha 叠加。
    flat = Image.alpha_composite(base, frame)

    # 连接纹理：边框切成十六种连通状态铺在重复的底纹上，再展开成八方向总表。
    ct = build_rectangle_sheet(frame)
    corners = build_corner_tile(frame)
    repeated = Image.new("RGBA", (CELL * RECT_GRID, CELL * RECT_GRID), (0, 0, 0, 0))
    for row in range(RECT_GRID):
        for column in range(RECT_GRID):
            repeated.paste(base, (column * CELL, row * CELL))
    omni, filled, placed = convert_to_omni(Image.alpha_composite(repeated, ct), corners,
                                           flip_marks=flip_marks)

    flat_path = os.path.join(out_dir, f"{casing_id}.png")
    ctm_path = os.path.join(out_dir, f"{casing_id}_ctm.png")
    flat.save(flat_path)
    omni.save(ctm_path)

    print(f"  {base_path} + {frame_path} -> {casing_id}")
    for path, image in ((flat_path, flat), (ctm_path, omni)):
        print(f"    {os.path.basename(path):32s} {image.size[0]:3d}x{image.size[1]:<3d} "
              f"{os.path.getsize(path):6d} B")
    print(f"    八方向总表：{filled} 格，贴了 {placed} 个角标")
    print(f"    记得把 \"{casing_id}\" 加进 GPBlocks.CASING_ORDER 与 script/gen_casings.py 的清单")
    return 0


def cmd_corners(argv):
    if len(argv) < 2:
        print("用法：corners <frame.png> <输出.png>")
        return 1
    frame = Image.open(argv[0]).convert("RGBA")
    if frame.size != (CELL, CELL):
        print(f"  {argv[0]}：期望 {CELL}x{CELL}")
        return 1
    out = build_corner_tile(frame)
    os.makedirs(os.path.dirname(os.path.abspath(argv[1])) or ".", exist_ok=True)
    out.save(argv[1])
    print(f"  {argv[0]} -> {argv[1]}（角块，四片各转 180°）")
    return 0


def cmd_omni(argv):
    recolour = None
    flip_marks = True
    positional = []
    index = 0
    while index < len(argv):
        if argv[index] == "--recolour" and index + 1 < len(argv):
            value = argv[index + 1].lstrip("#")
            recolour = tuple(int(value[i:i + 2], 16) for i in (0, 2, 4))
            index += 2
        elif argv[index] == "--no-flip-marks":
            flip_marks = False
            index += 1
        else:
            positional.append(argv[index])
            index += 1

    if len(positional) < 3:
        print("用法：omni <ctm.png> <corners.png> <输出.png> "
              "[--recolour RRGGBB] [--no-flip-marks]")
        return 1

    ct_sheet = Image.open(positional[0]).convert("RGBA")
    corner_sheet = Image.open(positional[1]).convert("RGBA")
    out, filled, placed = convert_to_omni(ct_sheet, corner_sheet, recolour, flip_marks)
    os.makedirs(os.path.dirname(os.path.abspath(positional[2])) or ".", exist_ok=True)
    out.save(positional[2])
    print(f"  {positional[0]} + {positional[1]} -> {positional[2]}")
    print(f"    {out.size[0]}x{out.size[1]}，填了 {filled} 格，贴了 {placed} 个角标"
          f"{'，角标已翻转' if flip_marks else ''}")
    return 0


def cmd_layout(argv):
    if len(argv) < 3:
        print("用法：layout <omni.png> <布局> <输出.png>")
        return 1
    name = argv[1].upper()
    if name not in LAYOUTS:
        print(f"  未知布局 '{argv[1]}'；可选：{', '.join(LAYOUTS)}")
        return 1
    sheet = Image.open(argv[0]).convert("RGBA")
    if sheet.size[0] % OMNI_GRID:
        print(f"  {argv[0]}：不是 {OMNI_GRID}x{OMNI_GRID} 的图纸")
        return 1
    out, picked = cut_layout(sheet, name)
    os.makedirs(os.path.dirname(os.path.abspath(argv[2])) or ".", exist_ok=True)
    out.save(argv[2])
    print(f"  {argv[0]} -> {argv[2]}（{name}，{out.size[0]}x{out.size[1]}，"
          f"{len(picked)} 格）")
    return 0


def cmd_verify(argv):
    if not argv:
        print("用法：verify <sheet.png> [布局]")
        return 1
    path = argv[0]
    sheet = Image.open(path).convert("RGBA")
    pixels = sheet.load()

    # 没指定布局就从尺寸猜。只有两种尺寸是明确的。
    if len(argv) > 1:
        layout = argv[1].upper()
    elif sheet.size[0] == CELL * OMNI_GRID:
        layout = "OMNIDIRECTIONAL"
    elif sheet.size[0] == CELL * RECT_GRID:
        layout = "RECTANGLE"
    else:
        print(f"  无法从 {sheet.size[0]}px 的图纸判断布局，请显式指定")
        return 1

    if layout not in LAYOUTS:
        print(f"  未知布局 '{layout}'")
        return 1
    grid = LAYOUTS[layout]
    cell = sheet.size[0] // grid

    tones = [luminance(pixels[x, y]) for y in range(sheet.size[1]) for x in range(sheet.size[0])
             if pixels[x, y][3] > 0]
    threshold = (min(tones) + max(tones)) // 2

    table = cell_states(layout)

    def edge_dark(index, side):
        column, row = index % grid, index // grid
        x0, y0 = column * cell, row * cell
        lo, hi = cell // 3, 2 * cell // 3
        if side == "up":
            points = [(x0 + x, y0) for x in range(lo, hi)]
        elif side == "down":
            points = [(x0 + x, y0 + cell - 1) for x in range(lo, hi)]
        elif side == "left":
            points = [(x0, y0 + y) for y in range(lo, hi)]
        else:
            points = [(x0 + cell - 1, y0 + y) for y in range(lo, hi)]
        dark = sum(1 for x, y in points
                   if pixels[x, y][3] > 0 and luminance(pixels[x, y]) < threshold)
        return dark / len(points)

    wrong = []
    for index in sorted(table):
        for side in SIDES:
            connected = table[index][side]
            ratio = edge_dark(index, side)
            bordered = ratio > 0.5
            if connected and bordered:
                wrong.append((index, side, "已连通却画了边框", ratio))
            elif not connected and not bordered:
                wrong.append((index, side, "开口却干净无边框", ratio))

    print(f"  {path}：{layout}，{grid}x{grid}，格 {cell}px，共 {len(table)} 格")
    if wrong:
        print(f"  边缘与连通状态矛盾的条目：{len(wrong)}")
        for index, side, why, ratio in wrong[:15]:
            edges = "".join("Y" if table[index][s] else "n" for s in SIDES)
            print(f"    第 {index:2d} 格（{edges}）：{side} {why}（{ratio:.0%}）")
        return 1
    print("  每个边缘都与连通状态一致")
    return 0


def cmd_show(argv):
    if len(argv) < 2:
        print("用法：show <sheet.png> <格号> [网格数]")
        return 1
    sheet = Image.open(argv[0]).convert("RGBA")
    index = int(argv[1])
    grid = int(argv[2]) if len(argv) > 2 else (OMNI_GRID if sheet.size[0] % OMNI_GRID == 0
                                               else RECT_GRID)
    cell = sheet.size[0] // grid
    column, row = index % grid, index // grid
    tile = sheet.crop((column * cell, row * cell, (column + 1) * cell, (row + 1) * cell))

    tones = [luminance(sheet.getpixel((x, y)))
             for y in range(sheet.size[1]) for x in range(sheet.size[0])
             if sheet.getpixel((x, y))[3] > 0]
    threshold = (min(tones) + max(tones)) // 2

    print(f"  {argv[0]} 第 {index} 格（{grid}x{grid}，{cell}px）")
    print("      " + "".join(str(x % 10) for x in range(cell)))
    for y in range(cell):
        chars = []
        for x in range(cell):
            r, g, b, a = tile.getpixel((x, y))
            if a < 32:
                chars.append(" ")
            elif luminance((r, g, b)) < threshold:
                chars.append("#")
            else:
                chars.append(".")
        print(f"  {y:3d} " + "".join(chars))
    return 0


def cmd_preview(argv):
    if len(argv) < 3:
        print("用法：preview <omni.png> <宽> <高> [输出.png]")
        return 1
    sheet = Image.open(argv[0]).convert("RGBA")
    width, height = int(argv[1]), int(argv[2])
    cell = sheet.size[0] // OMNI_GRID

    def context_of(x, y):
        def filled(xx, yy):
            return 0 <= xx < width and 0 <= yy < height
        return {"up": filled(x, y - 1), "down": filled(x, y + 1),
                "left": filled(x - 1, y), "right": filled(x + 1, y),
                "topLeft": filled(x - 1, y - 1), "topRight": filled(x + 1, y - 1),
                "bottomLeft": filled(x - 1, y + 1), "bottomRight": filled(x + 1, y + 1)}

    out = Image.new("RGBA", (width * cell, height * cell), (0, 0, 0, 0))
    indices = []
    for y in range(height):
        row = []
        for x in range(width):
            index = idx_omni(context_of(x, y))
            row.append(index)
            tile = sheet.crop(((index % OMNI_GRID) * cell, (index // OMNI_GRID) * cell,
                               (index % OMNI_GRID + 1) * cell, (index // OMNI_GRID + 1) * cell))
            out.paste(tile, (x * cell, y * cell))
        indices.append(row)

    print(f"  {argv[0]}：{width}x{height} 的布局")
    for row in indices:
        print("    " + " ".join(f"{i:3d}" for i in row))
    if len(argv) > 3:
        out.save(argv[3])
        print(f"  已写出 {argv[3]}（{out.size[0]}x{out.size[1]}）")
    return 0


def cmd_seams(argv):
    """拼出一片方块网格，报告落在方块相接处的描边像素。

    它要抓的失败：一格保留了不该保留的角标，而角标要等周围有邻居时才看得出来。2×2 是能暴露它的
    最小网格——四个内角在正中间汇合，画上去的任何东西都会读成一道缝。
    """
    if not argv:
        print("用法：seams <omni.png> [宽] [高]")
        return 1
    sheet = Image.open(argv[0]).convert("RGBA")
    width = int(argv[1]) if len(argv) > 1 else 2
    height = int(argv[2]) if len(argv) > 2 else width
    cell = sheet.size[0] // OMNI_GRID

    def context_of(x, y):
        def filled(xx, yy):
            return 0 <= xx < width and 0 <= yy < height
        return {"up": filled(x, y - 1), "down": filled(x, y + 1),
                "left": filled(x - 1, y), "right": filled(x + 1, y),
                "topLeft": filled(x - 1, y - 1), "topRight": filled(x + 1, y - 1),
                "bottomLeft": filled(x - 1, y + 1), "bottomRight": filled(x + 1, y + 1)}

    assembled = [[None] * (width * cell) for _ in range(height * cell)]
    states = [[None] * width for _ in range(height)]
    for by in range(height):
        for bx in range(width):
            ctx = context_of(bx, by)
            index = idx_omni(ctx)
            states[by][bx] = ctx
            for y in range(cell):
                for x in range(cell):
                    pixel = sheet.getpixel(((index % OMNI_GRID) * cell + x,
                                            (index // OMNI_GRID) * cell + y))
                    assembled[by * cell + y][bx * cell + x] = (pixel, index)

    # 只走内部接缝里「确实连通」的那一侧，而且只看它的中段：开口的一侧本来就该画自己的描边，
    # 连通的一侧两端则属于那一端的垂直边（如果它开口的话）。把两端也算进来会把这些本该有的描边
    # 报成问题。
    margin = 3
    inset = 12
    offenders = {}
    for by in range(height):
        for bx in range(width):
            x0, y0 = bx * cell, by * cell
            ctx = states[by][bx]
            zones = []
            if ctx["up"] and by > 0:
                zones.append(("up", x0 + inset, x0 + cell - inset, y0, y0 + margin))
            if ctx["down"] and by < height - 1:
                zones.append(("down", x0 + inset, x0 + cell - inset, y0 + cell - margin, y0 + cell))
            if ctx["left"] and bx > 0:
                zones.append(("left", x0, x0 + margin, y0 + inset, y0 + cell - inset))
            if ctx["right"] and bx < width - 1:
                zones.append(("right", x0 + cell - margin, x0 + cell, y0 + inset, y0 + cell - inset))
            for side, zx0, zx1, zy0, zy1 in zones:
                for y in range(zy0, zy1):
                    for x in range(zx0, zx1):
                        pixel, index = assembled[y][x]
                        if pixel[3] == 0 or luminance(pixel) >= 150:
                            continue
                        key = (bx, by, index, side)
                        offenders[key] = offenders.get(key, 0) + 1

    print(f"  {argv[0]}：拼接 {width}x{height}，格 {cell}px")
    if not offenders:
        print("  内部接缝干净：方块相接处没有描边像素")
        return 0
    total = sum(offenders.values())
    print(f"  连通内部边上出现的描边像素：{total}")
    for (bx, by, index, side), count in sorted(offenders.items(), key=lambda kv: -kv[1])[:12]:
        print(f"    方块 ({bx},{by}) 第 {index:2d} 格 {side:6s}：{count} px")
    return 1


def cmd_layouts(argv):
    print("  布局                   格子数  图纸尺寸")
    for name, grid in LAYOUTS.items():
        print(f"  {name:22s} {grid * grid:5d}  {CELL * grid}x{CELL * grid}")
    print()
    print("  只有 OMNIDIRECTIONAL 能从自身切出；其余布局读的邻居更少，")
    print("  会把它的好几格并成一格。")
    return 0


COMMANDS = {
    "pipeline": cmd_pipeline,
    "casing": cmd_casing,
    "corners": cmd_corners,
    "omni": cmd_omni,
    "layout": cmd_layout,
    "verify": cmd_verify,
    "seams": cmd_seams,
    "show": cmd_show,
    "preview": cmd_preview,
    "layouts": cmd_layouts,
}


def main(argv):
    if not argv or argv[0] in ("-h", "--help", "help"):
        # 打印「命令：」那一段，而不是第二段散文；按前缀找，文档结构变了也不会打错。
        for block in __doc__.strip().split("\n\n"):
            if block.startswith("命令："):
                print(block)
                break
        return 0
    command = COMMANDS.get(argv[0])
    if command is None:
        print(f"  未知命令 '{argv[0]}'；可选：{', '.join(COMMANDS)}")
        return 1
    try:
        return command(argv[1:])
    except (ValueError, FileNotFoundError) as error:
        print(f"  {error}")
        return 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
