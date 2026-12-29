# EMI 与 JEI 配方查看器页面

> 本文只讲**查看器页面**（`compat/emi`、`compat/jei`）：现有页面有哪几种、分别由谁渲染、
> 新增一台多方块机器时要不要新建页面、要动哪些类与注册。配方 JSON 的写法、匹配与并行/批次语义
> 见 [化学反应配方](多方块配方.md)；机器本身的方块 / 实体 / 菜单 / 屏幕清单见
> [添加新多方块机器](添加新机器流程.md)。

包根：`src/main/java/net/fodoth/skina/goldenparadigm/`。下文路径都相对它。

---

## 0. 一句话结论

**EMI 是主路径，JEI 在「classpath 上存在 `dev.emi.emi.api.EmiPlugin`」时整体不注册。**

页面一共四类：

| 页面 | 实现类 | 类别 id | 一台机器一条？ |
|---|---|---|---|
| 化学反应页 | `GPReactionEmiRecipe` | `goldenparadigm:chemical_reaction` / `advanced_chemical_reaction` / `vacuum_cooling` | 否，**每个 `RecipeType` 一条类别、每份配方一页** |
| 多方块结构/材料页 | `compat/emi/structure/GPStructureEmiRecipe` | `goldenparadigm:structure` | 否，**本模组三台机器 + 虚空采矿机 8 级 + 月亮能阵列 6 级各一页，共用一个类别**；分类图标是投影仪 |
| 多方块说明页 | `GPMultiblockInfoEmiRecipe` | `goldenparadigm:multiblock_info` | 是，**每台机器一条** |
| 燃煤发电页（物品燃料） | `GPCoalGeneratorEmiRecipe` | `goldenparadigm:coal_generator` | 否，**按 `GPCoalGeneratorFuel.fuelRecipes(recipeManager)` 枚举物品燃料；数据包配方优先，自动生成兜底** |
| 燃煤发电页（流体燃料） | `GPCoalGeneratorEmiRecipe` | `goldenparadigm:coal_generator_fluid` | 否，**按 `GPCoalGeneratorFuel.fluidFuelRecipes(recipeManager)` 枚举流体燃料（桶兜底 + 所有 `createaddition:liquid_burning` 配方），输入格为 1 mB 流体栈，文字为 `热值：xxx FE / 1 mB`** |
| 端口窗口的查看器桥 | `GPEmiPortBridge` | 无（不是配方页） | 不适用 |

JEI 侧对应这些页面：`GPJeiCategory`（化学反应页）、`GPStructureJeiCategory`（结构页）、
两页 `GPCoalGeneratorJeiCategory`（燃煤发电物品/流体页，与 EMI 共用 `GPCoalGeneratorFuel`
的动态燃料列表；流体页使用独立的 `goldenparadigm:coal_generator_fluid` RecipeType）与
`GPMultiblockInfoJeiCategory`（说明页，一台机器一个分类）。

两页燃煤发电页的排版一致，只有输入格和文案不同：物品页显示燃料物品、余料输出与
`燃料热值：xxx FE`；流体页输入格用 EMI/JEI 自己的流体栈渲染 1 mB 流体，无默认产物槽，
文案为 `热值：xxx FE / 1 mB`。流体列表除桶燃料兜底外，还通过 `GPLiquidBurningFuel` 读取
配方管理器里全部 `createaddition:liquid_burning` 配方（含 CCA 自带与其它模组追加的烈焰人
燃烧室流体燃料），熔岩按 1000 mB = 256000 FE、16 min 基准折算，超级加热热值 ×4。
数据包里同输入键（物品 id 或流体 id）的 `goldenparadigm:coal_generator` 配方会覆盖两者
自动生成页；`fuel_value: 0` 或 `disabled: true` 的条目视为禁用，页面与自动兜底都不会显示。

---

## 1. 代码分层与入口

### 1.1 两个插件都是注解式入口，构造器里没有它们

| 类 | 入口机制 | 方法 | 是否在 `GoldenParadigm` 构造器里实例化 |
|---|---|---|---|
| `compat/emi/GPEmiPlugin` | `@EmiEntrypoint`（`dev.emi.emi.api.EmiEntrypoint`），实现 `EmiPlugin` | `register(EmiRegistry)` | **否** |
| `compat/jei/GPJeiPlugin` | `@JeiPlugin`，实现 `IModPlugin` | `getPluginUid()` + 五个注册/运行时回调 | **否** |

`GoldenParadigm`（`src/main/java/net/fodoth/skina/goldenparadigm/GoldenParadigm.java`）的构造器只做：
装端口存储后端与数量格式化器、注册配置、挂 `GPBlocks` / `GPItems` / `GPBlockEntities` /
`GPCreativeTabs` / `GPMenus` / `GPRecipeSerializers` / `GPRecipeTypes`、挂端口能力与结构重载监听。
它**完全没有提到** `GPEmiPlugin` / `GPJeiPlugin`——两个页面插件由 EMI / JEI 自己按注解扫描加载。

推论（改代码时的实际影响）：

- 想在「模组构造期」给查看器传参数，没有地方可传；一切都得在插件回调里从注册表/配方管理器现取。
- 想在客户端关掉 EMI 页面，只能靠 `ModList` / classpath 判断，不能靠改 `GoldenParadigm`。

### 1.2 唯一的「条件」在 JEI 侧

```java
// compat/jei/GPJeiPlugin
private static boolean shouldLoad() { return !hasEmi(); }

private static boolean hasEmi() {
    try {
        Class.forName("dev.emi.emi.api.EmiPlugin", false, GPJeiPlugin.class.getClassLoader());
        return true;
    } catch (ClassNotFoundException absent) {
        return false;
    }
}
```

`shouldLoad()` 出现在 `registerIngredients` / `registerCategories` / `registerRecipes` /
`registerRecipeCatalysts` / `onRuntimeAvailable` 的开头，为假时全部直接 `return`。
只有 `onRuntimeUnavailable()` 不判断，它无条件 `GPStructureJeiLookup.install(null)`（清掉 runtime 引用）。

**为什么这么写**：`GPJeiPlugin` 的类注释写明——EMI 侧已有原生页面，而 TMRV 会把 JEI 分类再转一份
（TMRV 的目标就是「在 EMI 里跑 JEI 插件」），两边都注册会让同一条配方出现两页。

> 由此推出的一个后果，改 JEI 侧时务必记住：**EMI 在场的整合包里，本模组一条 JEI 页面都产不出来**
> （`shouldLoad()` 直接挡掉），TMRV 也就没有可转的东西。所以 EMI 侧必须自带完整的原生页，
> JEI 侧只是给「纯 JEI 整合包」用的备份实现——但必须写全，否则纯 JEI 环境没有配方。

### 1.3 客户端装配：格子绘制钩子与滚轮混入

| 装配点 | 作用 |
|---|---|
| `GPEmiPlugin.register` 第一行 `GPEmiStackBinding.install()` | 配方页可能早于任何机器窗口渲染，所以在插件注册期就装 |
| `impl/client/gui/port/AbstractGPPortImplScreen` 构造器同样调用 `GPEmiStackBinding.install()` | 端口窗口的存储网格也走 `GPStackCell` |
| `impl/client/gui/GPEmiStackBinding` | `ModList` 判断 `emi` → `GPStackCell.setIngredientResolver((stack, registries) -> EmiIngredientView.of(GPEmiStacks.toEmiIngredient(stack, registries)))`；幂等，失败（`LinkageError` / `RuntimeException`）时静默退回「只画物品」 |
| `api/multiblock/gui/widget/GPStackCell` | API 层持有 `IGPStackIngredientResolver` 钩子，自己不 import `dev.emi` |
| `mixin/emi/GPReactionScrollMixin`（`src/main/resources/goldenparadigm.mixins.json` 的 `client` 段） | EMI 只向组件转发 `mouseClicked` / `keyPressed`，没有滚轮与拖动钩子；这里把 `RecipeScreen.mouseScrolled` / `mouseClicked` / `mouseDragged` 转发给本模组的网格、场景、候选栏、滑条与小按钮（重设 / 拷贝至投影仪） |

### 1.4 开发期的两个互斥 run

`build.gradle` 里有两个空 source set，把 EMI 与 JEI 的 jar 分到不同 `runtimeClasspath`：

| run | source set | 内容 |
|---|---|---|
| `client` / `clientEMI` | `clientEMIRuntime` | EMI + TMRV |
| `clientJEI` | `clientJEIRuntime` | JEI（+ MezzConfig） |

jar 分别在 `libs/runtimeOnly/emi/` 与 `libs/runtimeOnly/jei/`。**测 JEI 页必须用 `clientJEI`**，
默认 `client` run 里 JEI 插件一定不注册。

---

## 2. EMI 页面（一）：化学反应页

### 2.1 三角分工

| 类 | 职责 |
|---|---|
| `compat/emi/GPEmiPlugin` | 声明类别、登记工作台、把某个 `RecipeType` 的全部配方包成页面 |
| `compat/emi/GPReactionEmiRecipe` | 一页配方：两个 3×3 分页网格 + 箭头 + 四行数字 |
| `compat/emi/GPReactionLayout` | 几何常量（EMI 与 JEI 共用）：`WIDTH=180`、`HEIGHT=115`、`COLUMNS=ROWS=3`、`SLOT=18`、`GRID_Y=6`、`INPUT_X=6`、`OUTPUT_X=104`、`TEXT_Y=70`、`LINE_HEIGHT=11` |
| `compat/emi/GPReactionPagedGrid` | 3×3 自翻页网格；自己画滚动条；槽位本体是 EMI 的 `SlotWidget` |

### 2.2 类别与工作台

```java
// GPEmiPlugin 字段：图标就是各自主机物品
public static final EmiRecipeCategory CATEGORY =
        category("chemical_reaction", GPItems.BASIC_REACTOR_ITEM.get());
public static final EmiRecipeCategory ADVANCED_CATEGORY =
        category("advanced_chemical_reaction", GPItems.ADVANCED_REACTOR_ITEM.get());
public static final EmiRecipeCategory VACUUM_CATEGORY =
        category("vacuum_cooling", GPItems.VACUUM_COOLER_ITEM.get());
```

`category(path, icon)` 用 `ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, path)` 做 id，
语言键因此是 `emi.category.goldenparadigm.<path>`。

登记只有三步，`addPage` 内部完成：

```java
addPage(registry, CATEGORY, GPRecipeTypes.CHEMICAL_REACTION.get(), registries,
        GPItems.BASIC_REACTOR_ITEM.get(),
        GPItems.ADVANCED_REACTOR_ITEM.get());   // 进阶釜也跑基础配方集 → 也是这一页的工作台
addPage(registry, ADVANCED_CATEGORY, GPRecipeTypes.ADVANCED_REACTION.get(), registries,
        GPItems.ADVANCED_REACTOR_ITEM.get());
addPage(registry, VACUUM_CATEGORY, GPRecipeTypes.VACUUM_COOLING.get(), registries,
        GPItems.VACUUM_COOLER_ITEM.get());
```

`addPage` 的三件事（顺序固定）：`registry.addCategory(category)` → 对每个 `workstations` 参数
`registry.addWorkstation(category, EmiStack.of(new ItemStack(item)))` →
`registry.getRecipeManager().getAllRecipesFor(type).forEach(h -> registry.addRecipe(new GPReactionEmiRecipe(h, category, registries)))`。

**页面 id 直接取 `RecipeHolder.id()`**（`GPReactionEmiRecipe` 构造器里 `this.id = holder.id()`），
所以配方文件 id 会原样出现在 EMI 的收藏与历史里，不能重复。

`registries` 参数来自 `GPReactionEmiRecipe.registries()`——`Minecraft.getInstance().level.registryAccess()`，
为 `null` 时 AE 键无法还原（其它种类不受影响）。

### 2.3 一页里发生了什么

- `convert(...)`：逐条 `GPEmiStacks.toEmiIngredient(stack, registries)`；为 `null` 或 `EmiStack.EMPTY` 时
  **仍占一格 `EmiStack.EMPTY`**（否则格子会静默重排，与数据包顺序对不上）。
- `chance() < 1.0` 的条目调用 `ingredient.setChance((float) chance())`，概率由 EMI 自己画与写 tooltip。
- `addWidgets`：先 `widgets.add(new GPReactionPagedGrid(...))`（输入，`chanceContext = null`），
  再输出网格（`chanceContext = this`），然后 `widgets.addFillingArrow(ARROW_X, ARROW_Y, arrowMillis())`。
  `arrowMillis()` = `max(500, processingTime * 50)`。
- 四行文字：总能量、每 tick 能量（`GPEnergyFormat.formatExpandedWithUnit`）、时长
  (`GPDurationFormat.format`)、模式（`String.valueOf(recipe.mode())`，0 也照写）。
- `supportsRecipeTree()` 返回 `false`：输入一长串备选时 EMI 会为每次悬停建整棵材料树。

### 2.4 `GPReactionPagedGrid` 的三条约束

1. **不许手画槽位**：手画的 `SlotWidget` 看起来一样但没有悬停、tooltip 与 R/U。所以固定注册
   `pageSize()` = 9 个 `PagedSlot`，翻页只改内容（`setContent`），组件列表不变。
2. **框必须先注册**：构造器先 `holder.add(new GridFrame())`，再 add 九个槽；EMI 按插入顺序渲染，
   后加的框会盖在物品上。
3. **只注册 9 个槽，不注册 `large`/`output` 标记**：那会把槽位画成 26px。产物侧的「概率」文案靠
   `slot.recipeContext(chanceContext)` 决定（有上下文=产物概率，没有=损失概率）。

对外方法：`setContents(stacks, entries)`、`scrollRows(delta)`、`scrollTo(localX, localY)`、`fits()`、
`scrollbarBounds()`、`visibleRows()`、`maxScrollRow()`。滚轮与拖动**不由 EMI 调用**，见 §1.3 的混入。

数量角标：`PagedSlot.drawOverlay` 里对非 `ITEM` 且 `amount > 1` 的条目调用
`GPStackCell.drawAmount(...)`——EMI 只给物品画数量，流体/化学品/AE/要素都要自己补。

### 2.5 条目转换：`GPEmiStacks`

`toEmiIngredient(GPRecipeStack, HolderLookup.Provider)` 是对 `GPRecipeStackKind` 的**穷尽 switch**：

| kind | 转换 | 备注 |
|---|---|---|
| `ITEM` | `EmiStack.of(stack.toItemStack())` | 空栈 → `null` |
| `FLUID` | `NeoForgeEmiStack.of(fluidStack)` | 空栈 → `null` |
| `CHEMICAL` | 先 `MekanismEmiHelper.INSTANCE.createEmiStack(holder, amount)`，失败退 `new ChemicalEmiStack(holder, amount)` | `MekanismAPI.CHEMICAL_REGISTRY.getHolder(id)` 找不到时写 warn 日志 |
| `ESSENTIA` | 先 `GPEssentiaEmiStack.registered(tag, amount)`（走 `GPAspectEmiStacks` → `compat/thaumcraft/GPAspectBridge`），拿不到再用 `new GPEssentiaEmiStack(tag, amount)` 手绘 | 见下 |
| `AE` | `AEKey.fromTagGeneric(registries, tag)` + `EmiStackHelper.toEmiStack(new GenericStack(key, 1L))`，再 `setAmount` | 需要 AE2 在载入且 `registries != null` |

`GPEssentiaEmiStack` 是要素的兜底 `EmiStack` 子类：`render` 用 `AspectGuiRenderer.draw`（`NoClassDefFoundError`
时留空）、`getName` 用 `GPAspectName.of(tag)`、`getId` 是 `thaumcraft:<tag>`、`getKey` 是
`"thaumcraft:essentia/" + tag`、`getAmount` 按整数计（所以徽章不写 mB）。

`GPTextureEmiStack` 是「贴图当分类图标」的 `EmiStack` 子类，只有 `GPMultiblockInfoEmiRecipe.category()` 在用
（`textures/gui/multiblock_info.png`，32×32 缩进 16×16 的格子）。

---

## 3. EMI 页面（二）：多方块说明页

`compat/emi/GPMultiblockInfoEmiRecipe` 继承 `BasicEmiRecipe`，是「一台机器一页」的纯文字说明。

- 类别：`category()` 懒加载一个静态单例，id `goldenparadigm:multiblock_info`，
  图标是 `GPTextureEmiStack`，语言键 `emi.category.goldenparadigm.multiblock_info`。
- 构造参数：`(ResourceLocation id, ItemStack machine, String nameKey, String bodyKey)`，
  `id` 形如 `goldenparadigm:multiblock_info/<结构名>`。
- **只把机器本身当催化剂与产物**：`catalysts = List.of(icon)`、`outputs = List.of(icon)`、`inputs = List.of()`。
  类注释说明原因——EMI 的 “uses” 会索引输入，把建材写进输入的话，对着任意机壳按 U 会翻出所有机器的页。
- 正文自动换行：`Minecraft.getInstance().font.split(text, WIDTH - PADDING * 2)`，逐段按 `\n` 切；
  高度由行数算出（`HEADER + PADDING + lines * LINE + PADDING`）。
- 布局：左上 `(2,2)` 一格机器图标，`(24,7)` 机器名（白色带阴影），正文从 `y = 28` 起每行 10px。

`GPEmiPlugin` 侧的登记：

```java
registry.addCategory(GPMultiblockInfoEmiRecipe.category());

addInfoPage(registry, "chemical_reactor",
        GPItems.BASIC_REACTOR_ITEM.get(), "block.goldenparadigm.chemical_plant_controller");
addInfoPage(registry, "advanced_chemical_reactor",
        GPItems.ADVANCED_REACTOR_ITEM.get(), "block.goldenparadigm.advanced_chemical_plant_controller");
addInfoPage(registry, "vacuum_cooler",
        GPItems.VACUUM_COOLER_ITEM.get(), "block.goldenparadigm.vacuum_cooler_controller");
```

`addInfoPage(registry, structure, machine, nameKey)` 内部拼两个键：
`id = goldenparadigm:multiblock_info/<structure>`、`bodyKey = "gui.goldenparadigm.multiblock_info." + structure`。
**催化剂按页登记**，所以对某一台主机按 U 只会翻出它自己那一页。

---

## 4. EMI 页面（三）：多方块结构 / 材料页

### 4.1 组件一览

| 类 | 作用 |
|---|---|
| `compat/emi/structure/GPStructureEmiRecipe` | 整页：标题 + 场景 + 材料网格 + 候选栏 + 层数/等级滑条 + 重设/拷贝按钮 |
| `compat/emi/structure/GPStructureScene` | 场景组件：相机、悬停/选中、点击拾取；绘制与拾取委托给渲染器 |
| `compat/emi/structure/GPStructureSceneRenderer` | 正交相机 + 离屏 framebuffer 的体素绘制（EMI 与 JEI **共用**） |
| `compat/emi/structure/GPStructureModel` | 结构在世界坐标里的方块表 + 材料统计（两侧共用） |
| `compat/emi/structure/GPStructureCandidateColumn` | 右侧两级候选栏（机壳 / 端口家族 → 具体端口） |
| `compat/emi/structure/GPStructureSlider` | 底部滑条（`gui.goldenparadigm.structure.layer` 层数与 `gui.goldenparadigm.structure.tier` 等级共用） |
| `compat/emi/structure/GPStructureSmallButton` | 右下角 12×12 小按钮：「R」重设（`gui.goldenparadigm.structure.reset`）与左侧间隔 4px 的「C」拷贝至投影仪（`gui.goldenparadigm.structure.copy_to_projector`） |

页面几何（与 JEI 结构页**逐项相同**）：`WIDTH=180`、`TITLE_HEIGHT=12`、`SCENE_WIDTH=160`、
`SCENE_HEIGHT=128`、`GAP=2`、`GRID_HEIGHT=54`、`GRID_Y=142`、`HEIGHT=196`。

滑条布局：

- 第一行是“层数”（每个多方块都有；最左档为「全部」，往右依次为从下往上的第 1、2、3… 层，
  显示一个水平切片，左侧材料表随之只统计这一层）。
- 第二行是“等级”（仅 `tierCount() > 1` 时出现）。
- 两行都是左侧标签、右侧轨道占满剩余宽度；当前值（`1/2`、`1/5` 或「全部」）居中画在轨道上。

### 4.2 数据从哪来

`GPStructureModel.of(structureId)`：

- 结构来自 `GPStructurePatterns.layout(id)`（资源重载时扫 `multiblock/structures`）；
- 标签格（`#...`）解析成标签里第一个非端口成员（真空冷冻机是 `shell_aluminum`，进阶釜是
  `shell_pp`）；
- NBT 直出结构（`nbt_direct`）的所有状态，包括没有显式 `state` 的方块，统一走
  `reorientForPreview`：预览把规范北向的整机转 180°，主机正面朝镜头；
- 旧手写蓝图结构里没有声明朝向的方块才用 `faceCamera` 统一 `facing = SOUTH`，免得读成一面
  空白墙；
- `candidatesAt(pos)` → `GPStructureCandidates.forKey(key)`，决定这一格能被换成什么；
- `replace(pos, block)` 只接受该格候选里的方块，成功才重算 `ingredients()`；
- `setVisibleLayer(layer)` 只过滤 `cells()` 与材料统计的输入，`width/height/depth` 保持不变，
  所以切层时相机取景不跳；外部 `allCells()` 仍供 CTM 邻居判定使用；
- `ingredients()` 排序：主机最前 → 玩家自选的仓室最后 → 其余按数量降序。

页面用 `GPReactionPagedGrid` 摆材料（`ingredientsNow()` + `entries()`，后者把每项包成
`GPRecipeStack.item(...)`），`setContents` 在换块/换层/换等级/重设时刷新。

### 4.3 候选栏的两级行为

`GPStructureCandidateColumn` 第一级第一行固定是机壳（不滚动），之后每个端口家族一个**占位方块**
（id 以 `port_placeholder_` 开头）；点开后第二级在场景上方列该家族的真实端口（3 列 × 17px 行距）。

- 家族顺序写死在 `FAMILY_KINDS` 数组：`ITEM, FLUID, ENERGY, CHEMICAL, ESSENTIA, GENERAL`；
- 占位块物品按名字查：`GPItems.CASING_ITEMS.get("port_placeholder_" + kind.name().toLowerCase() + "_" + mode.name().toLowerCase())`；
- 非端口、非占位块的候选（机壳 / 主机 / 线圈）直接作为一级条目。

### 4.4 结构页的图标与催化剂

结构页共用一个 `GPStructureEmiRecipe.category()`，分类图标是投影仪物品：

```java
public static ItemStack icon() { return new ItemStack(GPItems.PROJECTOR.get()); }
```

每个 `GPStructureEmiRecipe` 实例保存自己的 `baseStructure` / `t2Structure` / `titleKey` / `machine`，
`GPEmiPlugin.addStructurePage` 为基础釜、进阶釜、真空冷冻机各注册一条；`getCatalysts()` 返回
`this.machine`，所以对着哪台主机按 U 就翻出哪台机器的结构页。`getOutputs()` 返回一张改名成
标题的纸；`applyReset()` 用 `scene.setModel(model, TITLE)`。

结构页的数据来源抽象成 `GPStructurePageSource`：JSON 结构页用
`GPJsonStructurePageSource`，ValkyrieLib 的虚空采矿机与月亮能阵列用
`GPValkyrieBridge.pageSources()` 提供的运行时模型。外部页仍共用同一套场景与材料表；
虚空采矿机 8 级、月亮能阵列 6 级各自一页，页面标题使用本模组的
`gui.goldenparadigm.structure.void_miner_N` / `lunar_array_N` 汉化键，不再用等级滑条。
虚空采矿机页按控制器朝上摆放，结构向地下伸，预览里地板在下面。外部页的候选栏使用
`flatCandidates()` 平铺，每个位置通过遍历方块注册表并调用 `Component.isValid(ItemStack)`
列出该部件接受的全部可用方块，不再只显示默认摆放物。

---

## 5. 端口窗口的查看器桥

端口窗口不属于配方页，但它复用同一套条目转换与同一批查看器动作。

### 5.1 三层结构

| 层 | 类 | 只依赖 |
|---|---|---|
| API 声明 | `api/multiblock/gui/IGPPortScreenBridge` | 纯接口：`isFavoriteKey` / `isViewRecipesKey` / `isViewUsesKey` / `displayRecipes` / `displayUses` / `addFavorite` |
| API 模板调用点 | `api/multiblock/gui/AbstractGPPortScreen.emiBridge()`（默认返回 `null`） | 只认接口 |
| 实现侧接线 | `impl/client/gui/port/AbstractGPPortImplScreen.emiBridge()` | 唯一 import `compat.emi.GPEmiPortBridge` 的地方，外面再包一层 `try/catch (LinkageError | RuntimeException)` |
| EMI 适配器 | `compat/emi/GPEmiPortBridge.instance()` | `ModList` 判断 `emi`，再兜 `LinkageError`；用 `EmiConfig.favorite/viewRecipes/viewUses.matchesKey(...)` 判断键位，用 `EmiApi.displayRecipes/displayUses`、`EmiFavorites.addFavorite` 执行动作 |

`unwrap(IGPStackIngredientView)` 只接受 `EmiIngredientView`（`instanceof` 判断），其它视图（例如
`GPStackCell.ingredientOf` 返回的物品兜底视图）在查看器里给不出动作——那正是「查看器缺席」的情形。

### 5.2 条目怎么变成可查看的东西

`GPEmiStackBinding` 在客户端窗口构造时装好 `GPStackCell.setIngredientResolver`，于是
`GPStackCell.ingredient(stack, registries)` 拿到 `EmiIngredientView`：

- `EmiIngredientView.of(EmiIngredient)`：空或 `null` 返回 `null`（调用方跳过绘制，而不是画空图标）；
- `render` 直接转给 `EmiIngredient.render`，`tooltip()` 取第一份 `EmiStack` 的 `getTooltipText()`；
- `GPEmiPortBridge` 再用 `view.ingredient()` 拿回 `EmiIngredient` 去做查配方/查用途/收藏。

**没有 EMI 时**：resolver 未安装 → `GPStackCell` 只画物品与数量，端口窗口其余部分照常工作。

### 5.3 数量与提示

`GPStackCell.drawAmount` 用 `GPPortAmounts.number(amount, counted)` 写右下角数字（`counted` = 物品或要素，
其余不写 mB 后缀），`GPStackCell.tooltip` 在查看器给不出文本时退回 `GPStackCell.name(stack)`。
`GPReactionPagedGrid.PagedSlot.drawOverlay` 与 JEI 的 `GPJeiStacks.drawAmount` 都刻意与之对齐——
同一个数量在配方页、结构页、端口窗口里长得一样。

---

## 6. JEI 页面

### 6.1 `GPJeiPlugin` 的六个回调

| 回调 | 内容 |
|---|---|
| `getPluginUid()` | `ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID + "_jei", "chemical_reaction")` |
| `registerIngredients` | `GPJeiStacks.register(registration)`——要素与 AE key 没有现成 JEI 类型，由本模组补 |
| `registerCategories` | 三个 `GPJeiCategory`（chemical_reaction / advanced_chemical_reaction / vacuum_cooling）+ 三个 `GPStructureJeiCategory`（structure / structure_advanced / structure_vacuum）+ 外部 ValkyrieLib 结构分类 + 每台机器一个 `GPMultiblockInfoJeiCategory` |
| `registerRecipes` | 三个 `RecipeType` 各自 `level.getRecipeManager().getAllRecipesFor(...)`；结构页 `structureRecipes()` 三页 + 外部 ValkyrieLib 页；每个 info recipe 一页 |
| `onRuntimeAvailable` / `onRuntimeUnavailable` | `GPStructureJeiLookup.install(runtime)` / `install(null)` |
| `registerRecipeCatalysts` | 基础釜→基础集、进阶釜→基础集+进阶集、真空冷冻机→真空集；基础釜、进阶釜、真空冷冻机分别→自己的结构页；外部页→各自等级的控制器；每台机器→自己的说明页 |

每个回调开头都是 `if (!shouldLoad()) return;`（`onRuntimeUnavailable` 除外）。

### 6.2 `GPJeiCategory` 的真实现状

`IRecipeCategory<RecipeHolder<GPRecipe>>`，`RecipeType` 由
`RecipeType.createFromVanilla(type)` 得到（`DeferredHolder` **必须在回调里** `get()`，
不能写在静态字段——JEI 插件在模组构造阶段就被实例化，那时 `DeferredHolder` 未绑定）。

- 尺寸直接用 `GPReactionLayout.WIDTH / HEIGHT`（与 EMI 页同一份几何）。
- `setRecipe`：对 `recipe.inputs()` / `recipe.outputs()` 逐条 `builder.addInputSlot()` / `addOutputSlot()`，
  内容交给 `GPJeiStacks.addTo(slot, stack, registries)`，概率说明交给 `GPJeiStacks.addChanceTooltip(...)`。
  **无法表示的条目也保留空格**，否则后面的条目会前移、与数据包顺序对不上。
- `createRecipeExtras`：两个 `builder.addScrollGridWidget(slots, COLUMNS, ROWS)`
  （`ScrollbarVisibility.ENABLED`，位置分别是 `INPUT_X` / `OUTPUT_X`、`GRID_Y`）、
  `addAnimatedRecipeArrow(max(10, processingTime))`、四行 `addText`（总能量/耗能/时长/模式）。
- 翻页、滚轮、拖拽都是 JEI 自己的控件行为，不需要本模组的混入。

> **JEI 页不是「只摆物品」**：`GPJeiStacks.addTo` 覆盖 `ITEM / FLUID / CHEMICAL / ESSENTIA / AE`
> 五种 kind，四种数字是页内文字而不是 tooltip。

`GPJeiStacks` 的要点：

- `ESSENTIA` 是自注册的 `IIngredientType<EssentiaStack>`（`record EssentiaStack(String tag, long amount)`），
  带 `IIngredientHelper` 与 `IIngredientRenderer`（`AspectGuiRenderer.draw` + 数量角标）；
  只有 `ModList.get().isLoaded("thaumcraft")` 才注册。
- AE2 的 key 同理自注册（AE2 19.2 没有 JEI 支持）。
- `addChanceTooltip` 用 `jei.goldenparadigm.chance.produce` / `...consume`，百分数格式 `0.##`。
- 三种可选模组的具名类型都放在嵌套类里（`Chemical` / `Thaumcraft` / `Ae`），外层只按 `ModList` 判断，
  缺席时那些类不会被加载。

### 6.3 JEI 结构页

| 类 | 作用 |
|---|---|
| `compat/jei/structure/GPStructureJeiCategory` | `IRecipeCategory<GPStructureJeiRecipe>`，`TYPE = RecipeType.create(GoldenParadigm.MODID, "structure", GPStructureJeiRecipe.class)` |
| `compat/jei/structure/GPStructureJeiRecipe` | 页面状态：层数、等级、`casingEdits`、选中格、相机；几何常量与 EMI 页逐项相同 |
| `compat/jei/structure/GPStructureJeiWidgets` | `Scene` / `Candidates` / `Materials` / `Slider`（层数与等级共用） / `SmallButton`（重设 / 拷贝至投影仪） / `Input`（页级 `IJeiGuiEventListener`） |
| `compat/jei/structure/GPStructureJeiLookup` | 自绘物品的 R/U 跳转：按 JEI 键位映射构造 `IFocus` 调 `getRecipesGui().show(...)` |

它与 EMI 结构页共用 `GPStructureModel` 与 `GPStructureSceneRenderer`，所以两边画出来的结构完全一致。
`GPJeiPlugin.structureRecipes()` 为三台机器各建一个 `GPStructureJeiRecipe`（等级、换块记录、
视角都挂在各自实例上），并且在注册回调里才创建（等级数要读结构文件，构造太早只能看到空表）。

三个结构分类（`structure` / `structure_advanced` / `structure_vacuum`）的图标统一使用投影仪
物品；催化剂仍按机器登记，对着哪台主机按 U 就打开哪台机器的结构页。装了 ValkyrieLib 时，
虚空采矿机 8 级、月亮能阵列 6 级各注册一个分类，催化剂是对应等级的控制器物品。

### 6.4 JEI 说明页

| 类 | 作用 |
|---|---|
| `compat/jei/info/GPMultiblockInfoJeiRecipe` | 一页说明：机器栈、名称键、正文键；正文按 180 宽折行，`height` 由行数算出 |
| `compat/jei/info/GPMultiblockInfoJeiCategory` | `IRecipeCategory<GPMultiblockInfoJeiRecipe>`；一台机器一个分类，标题为 `jei.goldenparadigm.multiblock_info - <机器名>`，图标是机器本身 |

- **一机一分类**：JEI 的工作站查找（U）按分类返回，三页塞进同一分类会让任意主机翻出全部说明。
- `GPJeiPlugin.infoRecipes()` 里当前三台机器各一条
  `new GPMultiblockInfoJeiRecipe(id, machineStack, nameKey, bodyKey)`；
  `registerCategories` / `registerRecipes` / `registerRecipeCatalysts` 各循环一遍。
- 正文与 EMI 的 `GPMultiblockInfoEmiRecipe` 共用同一份翻译键和折行规则
  （`WIDTH = 180`、`HEADER = 24`、`LINE = 10`、`PADDING = 4`）。
- 新机器加说明页：在 `infoRecipes()` 里加一条，准备机器物品、名称键与
  `gui.goldenparadigm.multiblock_info.<结构名>` 正文键；不需要新类。

### 6.5 为什么 EMI 在场时整体停用

1. EMI 侧已有功能等价的原生页（§2、§3、§4），不需要第二份；
2. TMRV 会把 JEI 分类转成 EMI 页面，两边都注册 → 每条配方出现两页；
3. `TmrvRecipeSetPluginMixin` 只修了「同一条结构页/分类被多个入口注册时 TMRV 抛裸
   `IllegalStateException` 导致配方被当 broken recipe 丢掉」这一种崩溃，不是通用解法。

---

## 7. 新增一台多方块机器时：查看器接入清单

### 7.1 先做判定

| 你的新机器 | 新配方类型 | 新 EMI 类别 | 说明页 | 结构页 | JEI |
|---|---|---|---|---|---|
| 与现有三台跑**同一套配方集**，只换机壳/结构 | 不要 | 不要 | **要**（+2 个语言键） | 现在做不了，见 §7.5 | 说明页一行 + 催化剂 |
| 新工艺（自己的 `RecipeType` 与配方目录） | **要** | **要** | **要** | 现在做不了，见 §7.5 | 类别 + 配方 + 催化剂 + 说明页 |
| 还会跑现有某套配方（像进阶釜跑基础集） | 按需 | 不需要为它新开类别 | **要** | —— | 两套页面催化剂 + 说明页 |

判断「新类别」的唯一依据是**是否新 `RecipeType`**：EMI 类别 ↔ `RecipeType` 一一对应；
只换机器不换配方集就不要开新类别，否则同一批配方会出现两页。

### 7.2 必须做的四件事

**① 配方类型 + 序列化器（只有新工艺才要）**

```java
// registry/GPRecipeTypes
public static final DeferredHolder<RecipeType<?>, RecipeType<GPRecipe>> FOO_REACTION =
        TYPES.register("foo_reaction", () -> RecipeType.simple(
                ResourceLocation.fromNamespaceAndPath(GoldenParadigm.MODID, "foo_reaction")));

// registry/GPRecipeSerializers —— 构造器收自己的 RecipeType，两者必须配对
public static final DeferredHolder<RecipeSerializer<?>, GPRecipeSerializer> FOO_REACTION =
        SERIALIZERS.register("foo_reaction", () -> new GPRecipeSerializer(GPRecipeTypes.FOO_REACTION.get()));
```

再让机器的 `recipeTypes()` 列出它（`AbstractGPHostBE.recipeTypes()`，按优先级排列，前面的先匹配）。
两个 `DeferredRegister` 已在 `GoldenParadigm` 构造器里挂上 mod bus，不需要再挂。

**② EMI 类别 + 工作台 + 全部配方（只有新 `RecipeType` 才要）**

```java
// GPEmiPlugin 字段
public static final EmiRecipeCategory FOO_CATEGORY =
        category("foo_reaction", GPItems.FOO_ITEM.get());

// GPEmiPlugin.register 内（registries 沿用同一个）
addPage(registry, FOO_CATEGORY, GPRecipeTypes.FOO_REACTION.get(), registries,
        GPItems.FOO_ITEM.get());
```

- 语言键必须补：`emi.category.goldenparadigm.foo_reaction`（zh_cn / en_us 各一份），
  漏了只显示原始 key，不崩。
- 若另一台现有机器也能跑这套配方，把它的物品一并塞进 `workstations`（`addPage` 是可变参数），
  这就是「同一页多台工作台」的唯一写法。
- 配方页不需要新类：`GPReactionEmiRecipe` 对任何 `RecipeType` + `GPRecipe` 都通用。
  只有当布局要变（例如没有 mode、要多一行）时才考虑写新的 `EmiRecipe`。

**③ 说明页（每台机器都建议加）**

```java
// GPEmiPlugin.register 内，在 addCategory(GPMultiblockInfoEmiRecipe.category()) 之后
addInfoPage(registry, "foo_machine", GPItems.FOO_ITEM.get(),
        "block.goldenparadigm.foo_controller");
```

- 需要两个语言键：机器名 `block.goldenparadigm.foo_controller`（本来就有）与正文
  `gui.goldenparadigm.multiblock_info.foo_machine`（`\n` 分段，超宽自动折行）。
- 不需要改 `GPMultiblockInfoEmiRecipe`——它对任何机器都通用。
- JEI 侧也在 `GPJeiPlugin.infoRecipes()` 里加一条 `GPMultiblockInfoJeiRecipe`，用同一组语言键。

**④ 主机窗口的 EMI 面板范围（换了屏幕类就必须加）**

```java
registry.addScreenBoundsProvider(GPFooScreen.class, GPEmiPlugin::kettleBounds);
```

- EMI **按屏幕类精确匹配**，父类 `AbstractGPHostImplScreen` 那条不会被子类继承；
- 漏了的表现：窗口本身、贴图都正常，只有打开 EMI 时面板盖在侧栏上；
- `kettleBounds(AbstractGPHostScreen)` 用的是 `panelLeft()` / `panelTop()` /
  `sidebarRight()` / `sidebarBottom()` 四个 API 方法，所以屏幕类仍须继承 `AbstractGPHostScreen`。
- 现有登记：`GPBasicChemicalReactorScreen` / `GPAdvancedReactorScreen` / `GPVacuumCoolerScreen`
  三行，都在 `GPEmiPlugin.register` 末尾。

### 7.3 JEI 侧（纯 JEI 整合包才看得到，但仍建议写全）

| 位置 | 加什么 |
|---|---|
| `registerCategories` | `new GPJeiCategory(helper, GPRecipeTypes.FOO_REACTION.get(), GPItems.FOO_ITEM.get(), "jei.goldenparadigm.foo_reaction")` |
| `registerRecipes` | `registration.addRecipes(type(GPRecipeTypes.FOO_REACTION.get()), level.getRecipeManager().getAllRecipesFor(...))` |
| `registerRecipeCatalysts` | **只加给真能跑这套配方的机器**（进阶釜同时是基础页催化剂，是正确样板） |
| `infoRecipes` | 每台机器一条 `new GPMultiblockInfoJeiRecipe(id, machineStack, nameKey, bodyKey)`；类别/配方/催化剂都由插件循环注册，不需要再写三处 |

语言键 `jei.goldenparadigm.foo_reaction`。所有 `DeferredHolder.get()` 都在回调里取，别提到字段初始化。

### 7.4 端口新 kind 的接入点（只有真的新增存储种类时才相关）

新增 `GPPortKind` 常量后，查看器侧要动的地方：

| 位置 | 为什么 |
|---|---|
| `GPEmiStacks.toEmiIngredient` | 对 `GPRecipeStackKind` 是**无 `default` 的穷尽 switch**，新增 kind 直接编译失败——这正是想要的提醒。新分支按 §2.5 的写法给出 `EmiStack`/`EmiIngredient` |
| `GPJeiStacks.addTo` | 同样是穷尽 switch，必须同步加分支（纯 JEI 环境仍要能画） |
| `GPStructureCandidateColumn.FAMILY_KINDS` | 家族顺序是写死的数组；不加进去，结构页候选栏里永远没有这个家族的占位块 |
| `GPItems.CASING_ITEMS` 里的 `port_placeholder_<kind>_<mode>` | `placeholderFor` 按名字查；名字对不上就是空 `ItemStack`，该家族静默消失 |
| `GPPortKind.icon()`（`block/multiblock/port/input_<id>`） | 占位块与端口物品的图标来源 |

**不需要改**：`GPEmiPortBridge`、`EmiIngredientView`、`GPStackCell`——它们只处理
「`GPRecipeStack` → `EmiIngredient` → 中性视图」这条链，只要 `GPEmiStacks` 能返回非空结果，
端口窗口里的查配方/查用途/收藏就自动可用。

### 7.5 结构页要支持新机器：需要改哪些

结构页已经支持多台机器：EMI 共用 `structure` 类别，每台机器一份
`GPStructureEmiRecipe`（`baseStructure` / `t2Structure` / `titleKey` / 催化剂实例字段）；
JEI 每台机器一个 `GPStructureJeiCategory` 的 `RecipeType`，`GPJeiPlugin.structureRecipes()`
按机器构造页面。新增机器时照下表接入：

| # | 改哪里 | 具体内容 |
|---|---|---|
| 1 | `GPStructureEmiRecipe` 构造器 | `(id, baseStructure, t2Structure, titleKey, machineStack)` |
| 2 | `GPEmiPlugin.addStructurePage` | 为每台机器传结构名、标题键和主机物品；类别仍共用 `structure` |
| 3 | `GPStructureJeiRecipe` 构造器 | `(id, baseStructure, t2Structure, titleKey)` |
| 4 | `GPStructureJeiCategory` | 每台机器一个 `RecipeType`，在 `registerCategories` / `registerRecipes` / `registerRecipeCatalysts` 各补一条 |
| 5 | 语言键 | `gui.goldenparadigm.structure.<结构名>` 与 `jei.goldenparadigm.structure.<机器>` |
| 6 | 二级结构 | 文件名 `<结构名>_t2.json`；没有文件时页面只显示一级 |

**几何不能随便改**：`GPReactionScrollMixin.gp$toWidgetSpace` 把屏幕坐标换算到组件空间时，
除数是 `GPStructureEmiRecipe.WIDTH` / `HEIGHT`（180 / 196）。新页面若改尺寸，
滚轮/拖动/点击的坐标会整体错位，必须同步改混入。

### 7.6 最小与可自动复用的部分

| 分类 | 内容 |
|---|---|
| **必须新增** | 新 `RecipeType` + 序列化器（仅新工艺）、`GPEmiPlugin` 里的类别/工作台/说明页/bounds 各一行、`GPJeiPlugin.infoRecipes()` 里的说明页一行、语言键 |
| **可自动复用** | `GPReactionEmiRecipe`、`GPReactionLayout`、`GPReactionPagedGrid`、`GPEmiStacks`、`GPEssentiaEmiStack`、`GPMultiblockInfoEmiRecipe`、`GPMultiblockInfoJeiRecipe`、`GPMultiblockInfoJeiCategory`、`GPEmiPortBridge`、`EmiIngredientView`、`GPStackCell`、`GPJeiCategory`、`GPJeiStacks`、`GPStructureModel`、`GPStructureSceneRenderer` |
| **需要改类才支持** | 结构页（EMI 与 JEI 两侧）、结构页的候选栏家族（新增端口 kind 时） |

---

## 8. 常见错误与排查

| 现象 | 最可能原因 | 检查点 |
|---|---|---|
| 新机器在 EMI 里有类别但一页都没有 | 该 `RecipeType` 下没有配方，或 `data/goldenparadigm/recipe/<路径>/` 目录名与类型路径不一致 | `addPage` 里传的是不是新类型；日志搜配方解析错误 |
| 类别出现了，配方也有一页，但槽位全空 | 条目转换失败（模组缺席 / id 写错），只剩 `EmiStack.EMPTY` 占位 | `GPEmiStacks` 的 warn 日志（`reaction names unknown chemical`）；要素看 `GPAspectBridge` 是否可用 |
| 对着机器按 U 找不到它的说明页 | 该机器没加说明页 | EMI：`addInfoPage`（§7.2 ③）；JEI：`infoRecipes()` 加一条（§6.4） |
| 对着任意机壳按 U 就翻出所有机器说明页 | 把建材写进了说明页的 `inputs` | 说明页只允许机器本身做 catalyst / output（`GPMultiblockInfoEmiRecipe` 构造器已如此） |
| 对机器按 U 翻出的结构页不是这台机器的 | 催化剂登记错位 | EMI 的 `GPStructureEmiRecipe.machine` / JEI 的 `registerRecipeCatalysts` 要与该机器对应 |
| EMI 面板盖住主机窗口侧栏 | 屏幕子类没登记 `addScreenBoundsProvider`（EMI 按精确类匹配） | §7.2 ④ |
| EMI 配方页里滚轮变成「下一条配方」 | 网格不是 `GPReactionPagedGrid`，或混入没生效 | `goldenparadigm.mixins.json` 的 `client` 段是否含 `emi.GPReactionScrollMixin` |
| 结构页里滚轮/点击整体偏移一格 | 页面尺寸改了但混入仍用 `GPStructureEmiRecipe.WIDTH/HEIGHT` | §7.5 末段 |
| 结构页候选栏里没有某个端口家族 | `GPStructureCandidateColumn.FAMILY_KINDS` 没有它，或 `port_placeholder_<kind>_<mode>` 物品不存在 | §7.4 |
| 结构页材料数与实际不符 | 两份结构文件（`data/` 与 `assets/`）不一致；EMI 与 JEI 结构页都只读 `assets/` 那份的路径 | 见 [添加新多方块机器](添加新机器流程.md) §2.1 |
| 纯 JEI 环境完全没有本模组的页面 | `shouldLoad()` 因打开了 EMI run 而为假 | 用 `clientJEI` run 测试（§1.4） |
| JEI 一进游戏就崩「Trying to access unbound value」 | 在静态字段里取了 `DeferredHolder.get()` | 全部挪进回调（`registerCategories` / `registerRecipes` / `registerRecipeCatalysts`） |
| EMI + JEI 同装后每条配方两页 | 关闭判断被绕过（例如自定义了 `hasEmi()` / 换了判断方式） | `GPJeiPlugin.hasEmi()` 是 `Class.forName("dev.emi.emi.api.EmiPlugin")`；不要用 `ModList` 代替 |
| 装了 TMRV 后个别页面消失、日志说 broken recipe | 同一条结构页/分类被多个入口注册，TMRV 的 `setPlugin` 抛异常 | `mixin/tmrv/TmrvRecipeSetPluginMixin` 已把赋值改成幂等；新增页面仍要保证一份页面只注册一次 |
| 端口窗口里 R/U/收藏没反应 | EMI 缺席，或条目视图不是 `EmiIngredientView` | `GPEmiPortBridge.instance()` 是否非 `null`；`GPEmiStackBinding.install()` 是否被调用（`GPStackCell.hasIngredientResolver()`） |
| 端口窗口里流体/化学品只画成空白 | `GPEmiStacks` 对该 kind 返回了 `null`（模组缺席或 id 无效） | 与配方页一起看：配方页里也是空的，就说明是转换问题而不是端口问题 |

---

## 9. 参考实现索引（当前真实路径）

包根 `src/main/java/net/fodoth/skina/goldenparadigm/`。

### EMI

| 路径 | 内容 |
|---|---|
| `compat/emi/GPEmiPlugin.java` | `@EmiEntrypoint`；三个反应类别、结构页、三张说明页、三个 `addScreenBoundsProvider`、`GPEmiStackBinding.install()` |
| `compat/emi/GPReactionEmiRecipe.java` | 一页化学反应（输入/输出网格、箭头、四行数字、`supportsRecipeTree()=false`） |
| `compat/emi/GPReactionLayout.java` | EMI/JEI 共用几何（180×115、3×3、槽距 18、`pageSize()` / `pageCount(int)`） |
| `compat/emi/GPReactionPagedGrid.java` | 自翻页 3×3 网格 + 滚动条 + 数量角标（`PagedSlot.drawOverlay`） |
| `compat/emi/GPEmiStacks.java` | `GPRecipeStack` → `EmiIngredient`（五种 kind 的穷尽 switch） |
| `compat/emi/GPEssentiaEmiStack.java` | 要素手绘 `EmiStack` 兜底 |
| `compat/emi/GPAspectEmiStacks.java` | 走 `compat/thaumcraft/GPAspectBridge` 取查看器已注册的要素条目 |
| `compat/emi/GPTextureEmiStack.java` | 贴图当分类图标（只被说明页类别使用） |
| `compat/emi/GPMultiblockInfoEmiRecipe.java` | 每台机器一页说明（`multiblock_info` 类别） |
| `compat/emi/GPEmiPortBridge.java` | 端口窗口接缝的 EMI 实现（`EmiApi` / `EmiFavorites` / `EmiConfig`） |
| `compat/emi/EmiIngredientView.java` | `EmiIngredient` → `IGPStackIngredientView` 的唯一适配器 |
| `compat/emi/structure/GPStructureEmiRecipe.java` | 结构页（分类图标是投影仪，页面按机器参数化） |
| `compat/emi/structure/GPStructureScene.java` | 场景组件（相机、拾取、拖拽、滚轮） |
| `compat/emi/structure/GPStructureSceneRenderer.java` | 正交相机 + 体素绘制（两侧共用） |
| `compat/emi/structure/GPStructureModel.java` | 结构方块表与材料统计（`SHELL_ID = goldenparadigm:shell_pe`） |
| `compat/emi/structure/GPStructureCandidateColumn.java` | 两级候选栏（`FAMILY_KINDS` 写死家族顺序） |
| `compat/emi/structure/GPStructureSlider.java` | 层数与等级共用的滑条（标签在左、数值居中） |
| `compat/emi/structure/GPStructureSmallButton.java` | 重设 / 拷贝至投影仪小按钮 |

### JEI

| 路径 | 内容 |
|---|---|
| `compat/jei/GPJeiPlugin.java` | `@JeiPlugin`；`shouldLoad()` / `hasEmi()`；六个回调；`infoRecipes()`；`UID = goldenparadigm_jei:chemical_reaction` |
| `compat/jei/GPJeiCategory.java` | 一页化学反应（`addScrollGridWidget` + `addAnimatedRecipeArrow` + 四行 `addText`） |
| `compat/jei/GPJeiStacks.java` | `GPRecipeStack` → JEI 原料；自注册 `ESSENTIA` 与 AE `AeStack` 类型；概率 tooltip |
| `compat/jei/info/GPMultiblockInfoJeiRecipe.java` | 一台机器一页说明（正文折行、页高由此计算） |
| `compat/jei/info/GPMultiblockInfoJeiCategory.java` | 说明页类别（一机一分类，机器图标 + 名称 + 正文） |
| `compat/jei/structure/GPStructureJeiCategory.java` | 结构页类别（`TYPE = goldenparadigm:structure`） |
| `compat/jei/structure/GPStructureJeiRecipe.java` | 结构页状态（等级、`casingEdits`、选中、相机；几何与 EMI 页相同） |
| `compat/jei/structure/GPStructureJeiWidgets.java` | `Scene` / `Candidates` / `Materials` / `Slider` / `SmallButton` / `Input` |
| `compat/jei/structure/GPStructureJeiLookup.java` | 自绘物品的 R/U 跳转（`IJeiRuntime` + `IFocus`） |

### 注册、装配与混入

| 路径 | 内容 |
|---|---|
| `registry/GPRecipeTypes.java` / `registry/GPRecipeSerializers.java` | 三个配方类型与序列化器（新工艺要成对加） |
| `registry/GPItems.java` | `BASIC_REACTOR_ITEM` / `ADVANCED_REACTOR_ITEM` / `VACUUM_COOLER_ITEM` / `PROJECTOR`、`CASING_ITEMS`（含 `port_placeholder_*`） |
| `registry/GPBlocks.java` | `CASING_ORDER`、`SHELL_PE` / `SHELL_PP` / `SHELL_ALUMINUM`、三台主机、`PORT_BLOCKS` |
| `event/GPClientEvents.java` | `registerScreens`（新增屏幕必须在此登记） |
| `impl/client/gui/GPEmiStackBinding.java` | 安装 `GPStackCell` 的转换钩子（幂等） |
| `api/multiblock/gui/widget/GPStackCell.java` | 统一画法 + 钩子 + 数量格式化 |
| `api/multiblock/gui/IGPStackIngredientView.java` / `IGPStackIngredientResolver.java` | 中性视图与转换钩子 |
| `api/multiblock/gui/IGPPortScreenBridge.java` | 端口窗口的查看器接缝（六个方法） |
| `api/multiblock/gui/AbstractGPPortScreen.java` | 调用 `emiBridge()` 的地方（键位判断、查配方/用途、收藏） |
| `impl/client/gui/port/AbstractGPPortImplScreen.java` | `emiBridge()` 返回 `GPEmiPortBridge.instance()` |
| `mixin/emi/GPReactionScrollMixin.java` | 滚轮 / 拖动 / 点击转发到本模组组件 |
| `mixin/tmrv/TmrvRecipeSetPluginMixin.java` | TMRV `setPlugin` 幂等（防止页面被当 broken recipe 丢掉） |
| `src/main/resources/goldenparadigm.mixins.json` | `client` 段列出 `emi.GPReactionScrollMixin` |
| `assets/goldenparadigm/lang/zh_cn.json` / `en_us.json` | `emi.category.goldenparadigm.*`、`jei.goldenparadigm.*`、`gui.goldenparadigm.multiblock_info.*`、`gui.goldenparadigm.structure.*` |
| `build.gradle` | `clientEMIRuntime` / `clientJEIRuntime` 与 `clientEMI` / `clientJEI` run；jar 在 `libs/runtimeOnly/emi/` 与 `libs/runtimeOnly/jei/` |

### 相邻文档

- [化学反应配方](多方块配方.md) —— 配方 JSON、栈写法、匹配与消耗、模式、并行与批次。
- [添加新多方块机器](添加新机器流程.md) —— 结构文件、方块、实体、菜单、屏幕、资源与注册全清单。
- [多方块端口](多方块端口.md) —— 端口种类/模式/等级、能力与端口界面（含新增 kind 的完整步骤）。
