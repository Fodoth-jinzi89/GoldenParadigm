# libs —— 本地编译依赖（不随仓库分发）

本目录存放编译期需要的第三方模组 jar，由根目录 `build.gradle` 通过 `fileTree` 与 `flatDir` 引入：

| 子目录 | Gradle 配置 | 说明 |
|---|---|---|
| `compileOnly/` | `compileOnly fileTree(...)` | 仅编译期可见，不会进运行期 classpath |
| `implementation/` | `implementation fileTree(...)` | 编译期与运行期都可见 |
| `runtimeOnly/` | `runtimeOnly fileTree(...)` | 仅运行期可见（客户端 run 共用）；`fileTree` 不递归，`emi/`、`jei/` 子目录按 run 单独挂载 |
| `runtimeOnly/emi/` | `clientEMIRuntimeRuntimeOnly` | 只给 `runClient` / `runClientEMI` |
| `runtimeOnly/jei/` | `clientJEIRuntimeRuntimeOnly` | 只给 `runClientJEI` |
| `reference/` | 无 | 仅供人工查阅的反编译参考 jar，不参与编译 |

这些 jar 的版权归各自模组作者所有，因此 **不随本仓库分发**，仓库里该目录只保留本说明文件。

约定：

- `fileTree` 收集整个目录，**文件名不重要，版本才重要**。缺失的类会在 `compileJava`
  阶段以 `cannot find symbol` 报错，按报错补对应模组即可。
- 不要把同一模组的多个版本放进同一个子目录，否则会出现重复类冲突。同一模组同时出现在
  `compileOnly/` 与 `implementation/` 时只保留 `implementation/` 那份（它已包含编译期可见性）。
- 模组版本以整合包实例的 `mods/` 目录为准，更新模组时把新 jar 换进来、`build.gradle` 不用动。
- 需要源码级阅读但不参与编译的 jar 放 `reference/`。

## 当前依赖

`compileOnly/`（仅编译期可见，运行时由整合包提供）：

| 模组 | 版本 | 文件 | 用途 |
|---|---|---|---|
| AE2 | `19.2.18` | `[核心]appliedenergistics2-19.2.18.jar` | 配方栈里 AE 键的解析/展示 |
| EMI | `1.1.24+1.21.1` | `emi-1.1.24+1.21.1+neoforge.jar` | 配方页、端口/产物栏的悬浮图标与配方跳转 |
| JEI | `19.76.1.484` | 直接取 `runtimeOnly/jei/jei-1.21.1-neoforge-19.76.1.484.jar` | 无 EMI 时的配方页 |
| Jade | `15.10.6` | `Jade-1.21.1-NeoForge-15.10.6.jar` | 主机/端口悬浮面板 |
| FTB Library | `2101.1.40` | `ftblibrary-2101.1.40-neoforge-1.21.1.jar` | 把小说书界面加入 FTB 侧边栏黑名单 |

JEI 不进 `compileOnly/`：它的编译版本必须和 `runClientJEI` 实际加载的版本相同（见下表），
因此 `build.gradle` 用 `compileOnly fileTree('libs/runtimeOnly/jei')` 直接引用那一份。
该行必须排在 `libs/compileOnly/` 前面——TMRV 的 jar 里也带了一套旧 JEI API 存根。

`reference/`：`jei-1.21.1-neoforge-19.27.0.340.jar`，只用于对照旧版 API，不参与构建。

这些可选模组的具名类型全部放在嵌套桥类里，外层先 `ModList.isLoaded`，
没有对应模组时相关类不会被解析。

`implementation/`（编译期与运行期都可见）：

| 模组 | 版本 | 文件 | 用途 |
|---|---|---|---|
| Mekanism | `1.21.1-10.7.19.85` | `[核心]Mekanism-1.21.1-10.7.19.85.jar` | 化学品端口的 `IChemicalHandler`、配方页化学栈 |
| Thaumcraft | `0.6.1` | `[S]-thaumcraft-0.6.1-neoforge-1.21.1.jar` | 要素端口的 `IEssentiaTransport`、配方页要素栈 |
| ThaumicEnergistics | `2.6.10-scex.5` | `[S]-thaumicenergistics-2.6.10-scex.5-neoforge-1.21.1.jar` | 要素端点 `IEssentiaEndpointProvider` |
| Avaritia | `1.4.5-scex.perf.2` | `[S]-avaritia-1.4.5-scex.perf.2-neoforge-1.21.1.jar` | `avaritia_more_items` 前置 |
| Avaritia: More Items | `1.21.1-NeoForge-beta-1.0.9` | `[S]-avaritia_more_items-beta-1.0.9-neoforge-1.21.1.jar` | 1K 全存储元件等仓室组装机配方材料 |
| GoldenTweaks | `4.8.2` | `goldentweaks-4.8.2.jar` | 为 `avaritia_more_items` 提供 Thaumcraft 旧字段 `WandRod.rods`/`WandCap.caps` 兼容别名 |
| ValkyrieLib | `3.2.2` | `[S]-valkyrielib-3.2.2-neoforge-1.21.1.jar` | `IController`/`Structure`：投影与结构页的通用外部多方块接口 |
| Environmental Core | `3.2.2` | `[S]-envirocore-3.2.2-neoforge-1.21.1.jar` | 结构框架、面板、激光部件 |
| Environmental Tech | `3.3.2` | `[S]-envirotech-3.3.2-neoforge-1.21.1.jar` | 虚空采矿机 CCU |
| Environmental Materials | `2.2.1` | `[S]-enviromats-2.2.1-neoforge-1.21.1.jar` | 虚空采矿机材料与掉落 |
| Environmental Lunar Tech | `2.2.0` | `[S]-etlunar-2.2.0-neoforge-1.21.1.jar` | 月亮能数组控制器与电池 |
| Singularity Iteration | `0.1.11.362` | `mio_icif-0.1.11.362.jar` | 多方块结构的投影/建造与 EMI/JEI 结构页（高炉、发酵机除外） |
| FTB Teams | `2101.1.12` | `[S]-ftbteams-2101.1.12-neoforge-1.21.1.jar` | 有主机器事故通知同步相同队伍成员 |

`runtimeOnly/`：客户端 run 共用的模组，从整合包
`E:\机械动力魔法大冒险\.minecraft\versions\hkx\mods` 取，版本与实例一致：

| 模组 | 版本 | 文件名 |
|---|---|---|
| Sodium | `0.8.13` | `sodium-neoforge-0.8.13-merged.jar`（合并版，见根 README） |
| Iris | `1.8.14-beta.1` | `[C]-iris-1.8.14-beta.1-neoforge-1.21.1.jar` |
| ModernUI | `3.13.0.1` | `[C]-modernui-3.13.0.1-neoforge-1.21.1.jar` |
| Mouse Tweaks | `2.26.1` | `[C]-mousetweaks-2.26.1-neoforge-1.21.1.jar` |
| Pack2Reload | `1.0.1` | `[C]-opack2reload-1.0.1-neoforge-1.21.1.jar` |
| AE2 | `19.2.20` | `[S]-ae2-19.2.20-neoforge-1.21.1.jar` |
| GuideME | `21.1.22` | `[S]-guideme-21.1.22-neoforge-1.21.1.jar` |
| Carry On | `2.2.6` | `[S]-carryon-2.2.6-neoforge-1.21.1.jar` |
| Sinytra Connector | `2.0.0-beta.17` | `[S]-connector-2.0.0-beta.17-neoforge-1.21.1.jar` |
| Curios | `9.6.0` | `[S]-curios-9.6.0-neoforge-1.21.1.jar` |
| Enchantment Descriptions | `21.1.11` | `[S]-enchdesc-21.1.11-neoforge-1.21.1.jar` |
| FTB Library | `2101.1.40` | `[S]-ftblibrary-2101.1.40-neoforge-1.21.1.jar` |
| FTB Ultimine | `2101.1.15` | `[S]-ftbultimine-2101.1.15-neoforge-1.21.1.jar` |
| GeckoLib | `4.9.4` | `[S]-geckolib-4.9.4-neoforge-1.21.1.jar` |
| Jade | `15.10.6` | `[S]-jade-15.10.6-neoforge-1.21.1.jar` |
| Just Enough Characters | `4.5.29` | `[S]-jecharacters-4.5.29-neoforge-1.21.1.jar` |
| LibIPN | `6.6.3` | `[S]-libipn-6.6.3-neoforge-1.21.1.jar` |
| Inventory Profiles Next | `2.2.5` | `[C]-inventoryprofilesnext-2.2.5-neoforge-1.21.1.jar` |
| Modonomicon | `1.123.3` | `modonomicon-1.21.1-neoforge-1.123.3.jar` |
| Spark | `1.10.124` | `[S]-spark-1.10.124-neoforge-1.21.1.jar` |
| Observable | `5.4.4` | `[S]-observable-5.4.4-neoforge-1.21.1.jar` |
| Pipez | `1.2.31` | `[S]-pipez-1.2.31-neoforge-1.21.1.jar` |
| Ultramarine | `0.7` | `[S]-ultramarine-0.7-neoforge-1.21.1.jar`（真空冷冻机二级结构的雕花地毯） |
| Silent's Gems | `5.1.3` | `[S]-silentgems-5.1.3-neoforge-1.21.1.jar`（结构里的蓝宝石方块） |
| Silent Lib | `10.6.0` | `[S]-silentlib-10.6.0-neoforge-1.21.1.jar`（Silent's Gems 前置） |
| Create | `6.0.10` | `[S]-create-6.0.10-neoforge-1.21.1.jar`（基础反应釜二级结构的楼梯/栏杆/灯笼） |
| Create Crafts & Additions | `1.7.2` | `[S]-createaddition-1.7.2-neoforge-1.21.1.jar`（`createaddition:liquid_burning` 液体燃料配方验证） |
| Northstar | `0.6.6` | `[S]-northstar-0.6.6-neoforge-1.21.1.jar`（验证其它模组追加的 `createaddition:liquid_burning` 配方） |
| Create Framed | `1.8.2` | `[S]-createframed-1.8.2-neoforge-1.21.1.jar`（铜窗） |
| DnDecor | `2.2b` | `[S]-dndecor-2.2b-neoforge-1.21.1.jar`（铜/紫装饰方块、螺栓、走道） |
| Stoneworks | `21.1.0` | `[S]-stoneworks-21.1.0-neoforge-1.21.1.jar`（进阶釜的紫珀墙） |
| Puzzles Lib | `21.1.66` | `[S]-puzzleslib-21.1.66-neoforge-1.21.1.jar`（Stoneworks 前置） |
| Spectrum | `1.13.1` | `spectrum-1.13.1-1.21.1-neo.jar`（进阶釜的紫水晶柱） |
| Revelationary | `1.5.2` | `[S]-revelationary-1.5.2-neoforge-1.21.1.jar`（Spectrum 前置） |
| Ponderer | `1.12.1` | `[S]-ponderer-1.12.1-neoforge-1.21.1.jar` |
| PondererLib | `0.1.2` | `[S]-pondererlib-0.1.2-neoforge-1.21.1.jar` |
| Kotlin for Forge | `5.13.0` | `[S]-kotlinforforge-5.13.0-neoforge-1.21.1.jar` |

以下是上面这些模组的**必需前置**（由各 jar 的 `neoforge.mods.toml` 递归解析得到）：

| 模组 | 版本 | 文件名 |
|---|---|---|
| Architectury | `13.0.12` | `[S]-architectury-13.0.12-neoforge-1.21.1.jar` |
| Bookshelf | `21.1.81` | `[S]-bookshelf-21.1.81-neoforge-1.21.1.jar` |
| Prickle | `21.1.11` | `[S]-prickle-21.1.11-neoforge-1.21.1.jar` |

> `pondererlib` 通过 jarJar 内嵌 `flywheel` 与 `ponder`，这两个不需要单独放。
> Sinytra Connector 没有 modId（它是 NeoForge 的加载器服务），只能按文件名识别。
> Sodium 是由薄壳 + 内嵌 jar 合成的，原因见根目录 README 的「运行时测试」一节。

`runtimeOnly/emi/`：只给 `runClientEMI`（`runClient` 行为相同）。EMI 与 JEI 互斥：

| 模组 | 版本 | 文件名 |
|---|---|---|
| EMI | `1.1.24` | `[S]-emi-1.1.24-neoforge-1.21.1.jar` |
| TooManyRecipeViewers | `0.9.0` | `[C]-toomanyrecipeviewers-0.9.0-mc.21.1-neoforge-1.21.1.jar` |

> TMRV 自带一个 `jei` 桩模组，EMI 侧靠它满足需要 JEI 的附属模组；它同时硬依赖 EMI，
> 所以不能出现在 `runClientJEI` 里。

`runtimeOnly/jei/`：只给 `runClientJEI`：

| 模组 | 版本 | 文件名 |
|---|---|---|
| JEI | `19.76.1.484` | `jei-1.21.1-neoforge-19.76.1.484.jar` |
| MezzConfig | `0.7.1` | `mezz_config-1.21.1-neoforge-0.7.1-standalone.jar` |

> 这两个不在整合包实例里（实例用 EMI），JEI 是从 `reference/` 挪来的。19.76 起 JEI 把
> 配置库拆成了独立的 `mezz_config` 模组，两个必须一起放，否则启动即报缺前置。

配置：以上模组的设置从实例的 `config/` 拷到了 `run/config/`（`run/` 不入库）。
