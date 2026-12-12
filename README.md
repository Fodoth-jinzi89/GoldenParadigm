# GoldenParadigm

NeoForge 1.21.1 的多方块结构、连接纹理（CTM）与 JSON 小说书实现，从 GoldenTweaks 拆分而来。

## 构建

需要 JDK 21，wrapper 已随仓库提供：

```
gradlew build
gradlew runGameTestServer
gradlew runClientEMI
gradlew runClientJEI
gradlew runServer
```

依赖解析走系统代理，配置在全局 `~/.gradle/gradle.properties`，项目内不再重复声明。

> **Gradle 本身必须跑在 JDK 21 上**，不是只把编译目标设成 21。`JAVA_HOME` 指向更高版本
> （如 27）时首次构建会报 `BUG! exception in phase 'semantic analysis' ... Unsupported class
> file major version 71`，因为 Gradle 9.2.1 的 Groovy 还不认那个 class 版本。此时先设：
>
> ```
> set JAVA_HOME=C:\Program Files\BellSoft\LibericaJDK-21
> ```


## 目录

```
src/main/java/net/fodoth/skina/goldenparadigm/
├── api/          纯契约层：ctm / multiblock / novel / util
├── impl/         实现层：common（host/port/shell/projector/novel）与 client（ctm/gui/projector/novel）
├── compat/       可选模组：EMI / JEI / Jade / Thaumcraft
├── event/        客户端与通用事件
├── network/      数据包
├── registry/     方块、物品、方块实体、菜单、配方类型/序列化器、创造栏
├── config/       配置
├── mixin/        Mixin 注入
├── util/         共享工具
└── gametest/     GameTest
```

## 文档

开发文档的入口是 [`docs/文档索引.md`](docs/文档索引.md)：

- `原生多方块与基础反应釜.md`：架构总览与分层
- `多方块主机界面.md`：主机界面与菜单
- `多方块端口.md`：端口方块、行为与界面
- `多方块配方.md`：化学反应配方
- `EMI与JEI页面.md` / `Jade页面.md`：配方查看器与提示面板
- `添加新机器流程.md` / `添加新机壳流程.md`：新增整机与机壳的清单
- `小说书API.md`：JSON 小说书的格式、加载器与对开阅读界面

## 测试

正式的机器逻辑验证走 NeoForge GameTest：

```
gradlew runGameTestServer
```

测试类在 `src/main/java/net/fodoth/skina/goldenparadigm/gametest/`，使用
`data/goldenparadigm/structure/empty.nbt` 模板。现有 `GPReactorGameTests` 会搭出
3×3×3 基础反应釜、注入铁/水/能量，并断言产出金锭与岩浆。

## 运行时测试（客户端 run）

客户端 run 只加载 `libs/runtimeOnly/` 里的模组（Sodium、Iris、Jade 等，清单见
`libs/README.md`），配置从整合包拷到 `run/config/`。`run/` 不入库。

配方查看器互斥，用任务切换：

| 任务 | 配方查看器 |
|---|---|
| `gradlew runClientEMI`（`runClient` 行为相同） | EMI + TooManyRecipeViewers |
| `gradlew runClientJEI` | JEI + MezzConfig |

其它模组两边共用；需要 JEI 的附属模组在 EMI 侧由 TMRV 自带的 `jei` 桩满足。

> **Sodium 用的是合并过的 jar，不要换成整合包里那个。**
>
> 整合包的 `[C]-sodium-0.8.13-neoforge-1.21.1.jar` 是个薄壳：外层只有加载器/服务类，真正的客户端
> 类在 `META-INF/jarjar/` 的内嵌 mod 里。NeoForge 的**开发环境不会展开 jarJar**，直接放这个薄壳
> 会缺类——先是 Iris 的 mixin 找不到 sodium 的渲染类，只放内嵌 jar 又会缺 `Workarounds`，
> 表现为 `ClassCastException: VertexFormat cannot be cast to VertexFormatExtensions`。
>
> 所以 `libs/runtimeOnly/sodium-neoforge-0.8.13-merged.jar` 是两者合成的：以内层 mod jar 为主
> （保留它的清单、access transformer 与 mixin 配置），补上外层独有的类。换版本时按同样方式重做，
> 或直接使用 Sodium 官方发布的完整 jar。
## 机壳美术生成器

`script/ctm.py`（整编自 GoldenCTM）把两张 32×32 的手绘贴图——底纹与外框——展开成连接纹理。
`arts/` 是本地美术工程，不随仓库分发；下面命令里的模板路径只适用于本地：

```bash
python script/ctm.py casing arts/ctm/templates/shell_pp_base.png arts/ctm/templates/shell_pp_frame.png shell_pp
```

会直接写出模组要的 `shell_pp.png`（底纹叠外框）与 `shell_pp_ctm.png`（八方向总表）。
`--out` 可以改输出目录。

不开游戏也能检查图纸：

```bash
python script/ctm.py verify  <sheet.png> [layout]
python script/ctm.py preview <omni.png> <宽> <高> [out.png]
python script/ctm.py seams   <omni.png> [宽] [高]
```

模板放在本地 `arts/ctm/templates/`（该目录不入库），加一套材质就是画两张图再跑上面那条命令。

## 小说书生成器

`script/novel_book.py` 把 `.txt` / `.docx` / `.doc` 按固定格式转成小说书 JSON 草稿，
自动分页并生成目录：

```bash
python script/novel_book.py input.txt -o output.json
```

输入格式与参数见 [`docs/小说书API.md`](docs/小说书API.md) 第 8 节。

## 依赖

第三方模组通过 `libs/` 下的本地 jar 引入，不使用远程模组仓库，详见 `libs/README.md`。

## 许可

PolyForm Noncommercial 1.0.0，见 `LICENSE`。
