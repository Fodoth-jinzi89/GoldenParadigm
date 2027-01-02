"""为每一种机壳生成 blockstate、方块模型、物品模型、掉落表与语言文件。

机壳只在这一份清单里列一次，顺序就是创造栏里的顺序：先是通用仓，然后是十五级电压机壳，
最后是三种旧材质。其余内容全部由 id 推导——叫 ``shell_ulv`` 的机壳绘制
``block/shell_ulv``，连接图纸查找 ``block/shell_ulv_ctm``。

用法：
    python script/gen_casings.py
"""

import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "src/main/resources/assets/goldenparadigm"
LOOT_TABLES = ROOT / "src/main/resources/data/goldenparadigm/loot_table/blocks"
MODID = "goldenparadigm"

# (方块 id, 中文名, 英文名)
GENERIC_HATCHES = [
    ("port_placeholder_any_input", "任意输入仓", "Any Input Hatch"),
    ("port_placeholder_any_output", "任意输出仓", "Any Output Hatch"),
    ("port_placeholder_item_input", "输入总线", "Input Bus"),
    ("port_placeholder_item_output", "输出总线", "Output Bus"),
    ("port_placeholder_fluid_input", "输入仓", "Input Hatch"),
    ("port_placeholder_fluid_output", "输出仓", "Output Hatch"),
    ("port_placeholder_energy_input", "能源仓", "Energy Hatch"),
    ("port_placeholder_energy_output", "动力仓", "Dynamo Hatch"),
    ("port_placeholder_chemical_input", "输入料斗", "Input Hopper"),
    ("port_placeholder_chemical_output", "输出料斗", "Output Hopper"),
    ("port_placeholder_essentia_input", "输入罐", "Input Jar"),
    ("port_placeholder_essentia_output", "输出罐", "Output Jar"),
    ("port_placeholder_general_input", "输入总成", "Input Assembly"),
    ("port_placeholder_general_output", "输出总成", "Output Assembly"),
]

TIERED = [
    ("shell_ulv", "铜质机壳", "Copper Casing"),
    ("shell_lv", "铁质机壳", "Iron Casing"),
    ("shell_mv", "金质机壳", "Gold Casing"),
    ("shell_hv", "钻石机壳", "Diamond Casing"),
    ("shell_ev", "下界机壳", "Nether Casing"),
    ("shell_iv", "蔚蓝机壳", "Azure Casing"),
    ("shell_luv", "幻紫机壳", "Violet Casing"),
    ("shell_zpm", "苍穹机壳", "Firmament Casing"),
    ("shell_uv", "生命机壳", "Living Casing"),
    ("shell_uhv", "炽骨机壳", "Emberbone Casing"),
    ("shell_uev", "矩阵机壳", "Matrix Casing"),
    ("shell_uiv", "中子机壳", "Neutron Casing"),
    ("shell_umv", "夸克机壳", "Quark Casing"),
    ("shell_uxv", "无尽机壳", "Infinity Casing"),
    ("shell_max", "寰宇机壳", "Cosmic Casing"),
]

LEGACY = [
    ("shell_pe", "聚乙烯机壳", "PE Casing"),
    ("shell_pp", "聚丙烯机壳", "PP Casing"),
    ("shell_aluminum", "铝制机壳", "Aluminium Casing"),
]

CASINGS = GENERIC_HATCHES + TIERED + LEGACY


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n",
                    encoding="utf-8", newline="\n")


def main():
    for casing_id, _, _ in CASINGS:
        write_json(ASSETS / "blockstates" / f"{casing_id}.json", {
            "variants": {"": {"model": f"{MODID}:block/{casing_id}"}}
        })
        write_json(ASSETS / "models/block" / f"{casing_id}.json", {
            "parent": "minecraft:block/cube_all",
            "textures": {"all": f"{MODID}:block/{casing_id}"},
        })
        write_json(ASSETS / "models/item" / f"{casing_id}.json", {
            "parent": f"{MODID}:block/{casing_id}"
        })
        write_json(LOOT_TABLES / f"{casing_id}.json", {
            "type": "minecraft:block",
            "pools": [{
                "rolls": 1,
                "bonus_rolls": 0,
                "entries": [{
                    "type": "minecraft:item",
                    "name": f"{MODID}:{casing_id}",
                }],
                "conditions": [{
                    "condition": "minecraft:survives_explosion",
                }],
            }],
        })

    write_json(ASSETS / "lang/zh_cn.json", dict(
        [("itemGroup.goldenparadigm", "黄金法则")]
        + [(f"block.{MODID}.{cid}", zh) for cid, zh, _ in CASINGS]))
    write_json(ASSETS / "lang/en_us.json", dict(
        [("itemGroup.goldenparadigm", "GoldenParadigm")]
        + [(f"block.{MODID}.{cid}", en) for cid, _, en in CASINGS]))

    print(f"已生成 {len(CASINGS)} 种机壳：{len(CASINGS) * 3} 个模型、"
          f"{len(CASINGS)} 份掉落表与 2 个语言文件")


if __name__ == "__main__":
    main()
