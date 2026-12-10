# Jade 提示页面

> **一句话结论**：本仓库的 Jade 面板**按方块类注册**——主机方块（`AbstractGPHostBlock`）注册在
> `GPJadePlugin.register` / `registerClient` 里，端口方块（`AbstractGPPortBlock`）同样。
> 所以新加一台多方块机器，只要方块仍是 `AbstractGPHostBlock`、方块实体仍是 `AbstractGPHostBE` 子类，
> 面板**自动生效，一行 Jade 代码都不用改**；需要改 Jade 的情况只有三种：要显示基类不提供的新字段、
> 要新的 `GPHostStatus` 分支、要新增一种「多 kind 聚合」端口。

本文只讲 Jade 页面。主机界面（菜单/屏幕/同步）见 [多方块主机界面.md](多方块主机界面.md)，
端口种类/模式/等级与端口窗口见 [多方块端口.md](多方块端口.md)，
从零加一台机器的完整资源清单见 [添加新机器流程.md](添加新机器流程.md)（本文重点展开其中的 Jade 部分）。

包根：`src/main/java/net/fodoth/skina/goldenparadigm/`

---

## 1. 代码分层

| 文件 | 角色 | 半边 | 是否已注册 |
|---|---|---|---|
| `compat/jade/GPJadePlugin` | 插件入口，唯一的注册点 | 两半各一个回调 | 由 `@WailaPlugin` 注解发现 |
| `compat/jade/GPReactorJadeProvider` | 主机实时状态打包成 NBT 发到客户端 | **服务端**（`IServerDataProvider`） | 是，`AbstractGPHostBlock` |
| `compat/jade/GPReactorJadeComponent` | 主机面板的绘制 | **客户端**（`IBlockComponentProvider`） | 是，`AbstractGPHostBlock` |
| `compat/jade/GPGeneralJadeComponent` | 通用总成端口的面板 | **仅客户端**，直接读方块实体 | 是，`AbstractGPPortBlock` |
| `compat/jade/GPEmiJadeElement` | 在 tooltip 里画一个 EMI 原料（化学品 / 要素 / AE 键） | 客户端 | 不注册，被上面两个组件 new 出来 |
| `compat/jade/GPPortPanels` | 三个 mixin 共用的判断：「Jade 看着的方块是不是通用总成」 | 两半 | 不注册，被 mixin 调用 |
| `mixin/jade/GeneralPortMekanismDataMixin` | 阻止 Mekanism 为总成收集化学品数据 | 服务端侧 | 在 `goldenparadigm.mixins.json` 的 `mixins`（两半） |
| `mixin/jade/GeneralPortMekanismPanelMixin` | 阻止 Mekanism 自己的面板画到总成上 | 客户端侧 | 同上 |
| `mixin/jade/GeneralPortStoragePanelMixin` | 阻止 Jade 自带的物品/流体/能量面板画到总成上 | 两半 | 同上 |

### 1.1 注册入口只有一处

```java
// compat/jade/GPJadePlugin
@WailaPlugin("goldenparadigm")
public final class GPJadePlugin implements IWailaPlugin {

    @Override
    public void register(IWailaCommonRegistration registration) {        // 两半都要跑的那一半
        registration.registerBlockDataProvider(new GPReactorJadeProvider(), AbstractGPHostBlock.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {  // 仅客户端
        registration.registerBlockComponent(new GPReactorJadeComponent(), AbstractGPHostBlock.class);
        registration.registerBlockComponent(new GPGeneralJadeComponent(), AbstractGPPortBlock.class);
    }
}
```

三条要点：

1. **没有第二个入口**。`GoldenParadigm` 构造器里**没有**任何 Jade 相关的 `ModList.isLoaded("jade")` 判断、
   也没有 DeferredRegister 挂载；`event/GPClientEvents` 里也没有（它只管菜单屏幕、染色、CTM）。
   插件靠 Jade 的注解扫描发现，`@WailaPlugin` 的字符串参数只是插件配置 id。
   推论：**Jade 不在场时这个类根本不会被加载**（它的方法签名全是 Jade 的 API 类型）。
2. **注册键是方块类，不是机器、不是方块实例**。三台机器（基础釜 `chemical_plant_controller`、
   进阶釜 `advanced_chemical_plant_controller`、真空冷冻机 `vacuum_cooler_controller`）都是一句
   `new AbstractGPHostBlock(...)`，共享同一个类，因此共享同一份面板。
3. **继承关系能命中**。最硬的证据就是端口：`GPBlocks` 用 `kind × mode × tier` 三重循环注册了
   6 × 2 × 15 = 180 个端口方块，**全部**是 `impl/common/port/GPPortBlock`（`AbstractGPPortBlock` 的子类），
   而组件却注册在 `AbstractGPPortBlock.class` 上，面板正常工作。
   所以给主机或端口写子类不会让面板消失。

### 1.2 三个 UID

| 用途 | UID | 定义在哪 |
|---|---|---|
| 主机服务端数据 | `goldenparadigm:chemical_reactor` | `GPReactorJadeProvider#getUid` |
| 主机面板 | `goldenparadigm:chemical_reactor_body` | `GPReactorJadeComponent#getUid` |
| 通用总成面板 | `goldenparadigm:general_assembly` | `GPGeneralJadeComponent#getUid` |

两个 provider 都没有覆写优先级或默认开关，`IPluginConfig config` 参数在三个 `appendTooltip` 里
**都没有被读取**——本模组没有自己的 Jade 配置项。这三个 UID 只是 Jade 侧的识别符。

### 1.3 主机面板的一次完整往返

```
服务端                                  网络               客户端
────────────────────────────────────────────────────────────────────────
玩家准星对准主机
  ↓
Jade 调 GPReactorJadeProvider#appendServerData(tag, accessor)
  读 accessor.getBlockEntity() → AbstractGPHostBE
  写 tag["GoldenParadigmReactor"] = { Status, Progress, ... , Products[] }
  ↓
                                      ────────►  tag 随 tooltip 请求送到客户端
                                                       ↓
                                      GPReactorJadeComponent#appendTooltip
                                        root = accessor.getServerData().getCompound(ROOT)
                                        root 为空 → 直接 return（一块都不画）
                                        否则按下面的行序画
```

**客户端组件从不碰机器对象**，只读 NBT；这也是为什么服务端那个 provider 必不可少。

---

## 2. 主机面板：`GPReactorJadeProvider` + `GPReactorJadeComponent`

### 2.1 服务端半边：`GPReactorJadeProvider`

```java
public final class GPReactorJadeProvider implements IServerDataProvider<BlockAccessor> {
    static final String ROOT = "GoldenParadigmReactor";
    ...
    @Override public void appendServerData(CompoundTag tag, BlockAccessor accessor) {
        if (!(accessor.getBlockEntity() instanceof AbstractGPHostBE machine)) return;   // ← 唯一的类型门槛
        ...
        tag.put(ROOT, root);
    }
}
```

它是一个 `IServerDataProvider`，注册在 `AbstractGPHostBlock.class` 上，所以：

- 只要主机方块实体是 `AbstractGPHostBE` 的子孙，数据就会自动打包；
- 机器**是否成型、是否开机都不影响**——未成型的机器也会带上数据，面板因此能显示「结构不完整」；
- 反过来说，若新机器的方块实体**不继承** `AbstractGPHostBE`，这里第一行就直接返回，
  面板会**完全空白**（连空行都没有）。这是「面板不显示」最常见的原因，排查看 §6。

打包的字段（全部来自基类方法，所以新机器自动就有）：

| NBT 键（常量名） | 值 | 来源方法 | 客户端用途 |
|---|---|---|---|
| `Status` | 枚举名 | `getStatus()` | 状态行（不认识的名字读作 `OTHER`） |
| `Progress` | int tick | `getRecipeProgress()` | 进度条分子 + 文案 |
| `Length` | int tick | `getRecipeLength()` | 进度条分母 + 文案 |
| `Energy` | int FE | `storedEnergy()` | 能量条分子 + 文案 |
| `Capacity` | int FE | `energyCapacity()` | 能量条分母；为 0 时不画能量条 |
| `Rate` | int FE/t | `getInputEnergyRate()` | 「最大输入」行；为 0 时不画 |
| `Power` | long FE/t | `activePowerDraw()`（`BigInteger` 饱和到 `long`） | 「机器功率」行；空闲为 0，不画 |
| `EnergyTier` | int | `effectiveEnergyTier()` | 「能量等级」行；为 0（没有能源输入仓）时不画 |
| `StructureTier` | int | `structureTier()` | 「等级 N」行 |
| `Flags` | int 位掩码 | `getStateFlags()` | 开关摘要 |
| `RefusedCost` | int FE/t | `refusedCost()` | 「此配方需要更高的功率：N」里的 N |
| `HasChannel` / `Channel` | boolean / int | `activeChannel()` | 频道行 |
| `Products` | ListTag | `activeProducts()` | 预计产出列表 |

产物的每个条目是**四种键**的自描述结构（没有复用 `GPRecipeStack` 的序列化）：

| 键 | 取值 | 含义 |
|---|---|---|
| `Kind` | `item` / `fluid` / `named` | 用哪条渲染路径 |
| `RealKind` | `GPRecipeStackKind` 名 | 仅 `named` 有，客户端据此区分 `CHEMICAL` / `ESSENTIA` / `AE` |
| `Id` | 资源位置字符串 | 物品 id / 流体 id / 化学品 id / 要素 tag |
| `Count` | long | 物品为个数，流体与化学品为 mB，要素为点数 |

物品条目在 `stack.toItemStack()` 为空时**不写入**（`listed = false`），所以坏配方不会在 tooltip 里留下空行。

### 2.2 客户端半边：`GPReactorJadeComponent`

`appendTooltip` 的行序是固定的，且**每一行都有自己的出现条件**（这是「空闲机器只占两行」的原因）：

| 顺序 | 内容 | 出现条件 | 取值 |
|---|---|---|---|
| 1 | 「等级 N」 | `StructureTier > 0`（实际上恒成立，`DEFAULT_STRUCTURE_TIER = 1`） | 青色 |
| 2 | 状态行 | 恒出现（`root` 非空时） | 见下表 |
| 3 | 开关摘要 | 四个开关至少亮一个 | `Flags` 的位与 |
| 4 | 「频道：N」 | **正在运行**且 `HasChannel` | 灰 |
| 5 | 「能量等级：<code>」 | `EnergyTier > 0` | `GPPortTier.byLevel(level).code()` + 该等级颜色 |
| 6 | 「机器功率：N FE/t」 | `Power > 0`（只在跑合成时） | `GPEnergyFormat.formatWithUnit` |
| 7 | 「最大输入：N FE/t」 | `Rate > 0`（必须接了能源输入仓） | 同上 |
| 8 | 进度条 | 正在运行 | `Progress / Length` |
| 9 | 能量条 | `Capacity > 0` | `Energy / Capacity` |
| 10 | 「预计产出：」+ 最多 6 行 + 「……还有 N 项」 | 正在运行且 `Products` 非空 | 见 §2.3 |

「正在运行」= `Status == GPHostStatus.PROCESSING`，即 `GPHostStatus#getStatus()` 里
`activeRecipe != null` 的那一支——关机后仍在收尾的那一批也算。

**开关摘要**读的是 `AbstractGPHostMenu` 的四个位（组件里通过 `GPMultiblockMenu` 引用，两者继承关系上同一组常量）：

| 位 | 常量 | 文案键 |
|---|---|---|
| `1` | `FLAG_LOCK_RECIPE` | `gui.goldenparadigm.chemical_reactor.lock.short` |
| `1 << 1` | `FLAG_VOID_OUTPUT` | `...void.short` |
| `1 << 2` | `FLAG_BATCH_MODE` | `...batch.short` |
| `1 << 4` | `FLAG_ISOLATE_INPUT` | `...isolate.short` |

`FLAG_RUNNING`（`1 << 3`）由 `getStateFlags()` 一起发出，但**面板不显示它**——开机与否已经由状态行表达。

**状态行**：`GPHostStatus` 的每个值对应一个语言键。

| 枚举 | 语言键 | 颜色 |
|---|---|---|
| `IDLE` | `gui.goldenparadigm.chemical_reactor.status.idle` | 黄 |
| `PROCESSING` | `gui.goldenparadigm.jade.status.processing`（「运行中」，与其它机器共用） | 绿 |
| `OFF` | `...status.off` | 红 |
| `NO_ENERGY` | `...status.no_energy` | 红 |
| `BROKEN_STRUCTURE` | `...status.broken_structure` | 红 |
| `OTHER` | `...status.other` | 红 |
| `STARTING` | `...status.other` | 白（落在 `default` 分支） |
| `INSUFFICIENT_ENERGY_HATCH` | `...status.insufficient_energy_hatch`（带 `RefusedCost` 参数） | 红 |

字符串到枚举的解析在 `statusOf`，`valueOf` 抛 `IllegalArgumentException` 时读作 `OTHER`——
所以服务端加了新状态而客户端是旧版本时，面板显示「其它原因」而不是崩。

**状态键是反应釜前缀，但三台机器共用**：真空冷冻机用的也是
`gui.goldenparadigm.chemical_reactor.status.*` 这一套文案。这不是 bug，是当前实现的取舍；
要让某台机器有自己的状态措辞，见 §5.3。

### 2.3 绘制细节（改面板时要知道的几条）

- **进度条与能量条共用文字宽度**：两条同时存在时用更宽的那个做 `pad`，否则用
  `SOLO_BAR_TEXT_WIDTH = 96`。这样两根条不会长度不齐。
- **`BAR_TEXT = 0xFFFFFFFE` 不能写成 `0xFFFFFFFF`**：Jade 把 `-1` 当成「未设置」，
  会替换成主题的中灰色。代码里对此有注释，改面板时不要「顺手修正」成纯白。
- **产物最多 6 行**（`MAX_PRODUCTS = 6`），超出的折成 `gui.goldenparadigm.jade.more`「……还有 N 项」。
- **产物图标是「有才画」**：`iconOf` 返回 `null` 时**整行被跳过**（`continue`，不占 6 行配额）。
  物品走 `IElementHelper.item`、流体走 `IElementHelper.fluid`，
  `named`（化学品/要素/AE）走 `emiIconOf` → `GPEmiJadeElement`，**装了 EMI 才有**。
  所以没装 EMI 时，反应釜面板里化学与要素产物**不显示**（不是显示成路径文字）。
- **数量单位**：物品「× N」，流体「N mB」，`RealKind == CHEMICAL` 的具名产物「N mB」，
  其余具名产物（要素、AE）只写数字。
- **文案格式**来自 `api/util/GPEnergyFormat`（`format` / `formatWithUnit` / `formatExpanded`）
  与 `api/util/GPDurationFormat`（进度条两端的时间）。

### 2.4 客户端 / 服务端各做什么（一句话版）

- 服务端：**只有**把 `AbstractGPHostBE` 的公开读数搬进一个 `CompoundTag`，不做格式、不做取舍；
- 客户端：**只有**读 NBT、拼 `Component`、画 `IElement`，绝不查询世界或方块实体。

这条界线决定了排错方向：面板**完全不出现** → 服务端那一半没跑（类型不匹配 / 未注册）；
面板**出现但字段为空** → 服务端发了 0，或客户端条件不满足（§6）。

---

## 3. 端口面板

### 3.1 一个组件管所有端口

```java
// GPJadePlugin.registerClient
registration.registerBlockComponent(new GPGeneralJadeComponent(), AbstractGPPortBlock.class);
```

注册在**端口方块基类**上，而不是只给总成；组件自己第一行就过滤：

```java
if (!(accessor.getBlockEntity() instanceof AbstractGPPortBE port)
        || port.kind() != GPPortKind.GENERAL) {
    return;
}
GPPortGeneralStorage assembly = port.generalStorage();
if (assembly == null) return;   // 总成存储还没建好（或 kind 不是 GENERAL）时的第二道闸
```

好处是注册表里永远只有一条端口组件——不必在新增 kind 时想着「要不要再注册一次」。

### 3.2 通用总成（`GPPortKind.GENERAL`）显示什么

| 顺序 | 内容 | 出现条件 |
|---|---|---|
| 1 | 能量条（FE 已存 / 上限） | 已存 > 0 且上限 > 0 |
| 2 | 「容量：X / Y 字节，A / B 类型」 | 恒出现（`gui.goldenparadigm.jade.general.capacity`） |
| 3 | 「物品」小节 | 有物品 |
| 4 | 「流体」小节 | 有流体 |
| 5 | 「化学品」小节 | 有化学品**且**装了 Mekanism |
| 6 | 「源质」小节 | 有要素**且**装了 Thaumcraft |

数字全部读 `GPPortGeneralStorage`：`bytesUsed()` / `byteBudget()` / `typesUsed()` / `typeBudget()`，
能量读 `assembly.energy()`（`GPPortEnergyStorage`）。

**它不发包**。`GPJadePlugin` 的注释把理由写在类上：总成本来就会把内容随方块实体更新推给附近客户端
（`AbstractGPPortBE#onContentChanged` → `sendBlockUpdated`），窗口读的就是那一份；
再问服务端一次只会成为第三份副本，还可能和另外两份对不上。所以这个组件
**只在客户端半注册**，直接 `accessor.getBlockEntity()` 读。

小节内的合并规则（都为了「不要看起来像重复」）：

| 种类 | 合并依据 | 原因 |
|---|---|---|
| 物品 | `ItemStack.isSameItemSameComponents` 后累加数量 | 一种物品可能占多格 |
| 流体 | `FluidStack.isSameFluidSameComponents` 后累加 mB | 一格只有几百 mB，一条 1000 mB 的配方必然跨格 |
| 化学品 / 要素 | `GPRecipeStack.id()` 相同的合并 `amount` | 同上，跨格也合并成一行 |

每类最多画 `MAX_PER_KIND = 4` 行，超出折成「……还有 N 项」。图标：物品/流体用 Jade 自带，
化学品/要素用 `GPEmiJadeElement.of(stack, 1.0F)`；EMI 不在场时该调用返回 `null`，
`line(...)` 对 `null` 图标是容忍的——**文字与数量照画，只是没有图标**（与 §2.3 的反应釜产物不同）。

### 3.3 单种类端口（ITEM / FLUID / ENERGY / CHEMICAL / ESSENTIA）

本模组**不为它们提供自己的 Jade 面板**，靠的是别人现成的：

| 端口 kind | 谁画 | 备注 |
|---|---|---|
| `ITEM` | Jade 自带的 `ItemStorageProvider`（universal 附加包） | 按能力发现，不需要本模组做任何事 |
| `FLUID` | Jade 自带 `FluidStorageProvider` | 同上 |
| `ENERGY` | Jade 自带 `EnergyStorageProvider` | 同上 |
| `CHEMICAL` | Mekanism 的 `JadeTooltipRenderer` + `JadeDataProvider` | Mekanism 对 `Block.class` 注册渲染器、对 `BlockEntity.class` 注册数据源 |
| `ESSENTIA` | 无（Thaumcraft 没有对 Jade 面板做适配） | 只能靠端口窗口看内容 |

这就是 §4 那三个 mixin 存在的原因：这些「别人现成的面板」在总成上会**与本模组的面板叠在一起**。

### 3.4 `GPEmiJadeElement`

```java
public final class GPEmiJadeElement extends Element {
    private static final float SIZE = 16.0F;
    public static @Nullable GPEmiJadeElement of(GPRecipeStack stack, float scale);  // EMI 不在场返回 null
    @Override public Vec2 getSize();                                               // 16 * scale 见方
    @Override public void render(GuiGraphics graphics, float x, float y, float mouseX, float mouseY);
}
```

它把 `GPRecipeStack` 经 `compat/emi/GPEmiStacks#toEmiIngredient` 转成 `EmiIngredient` 后
**复用 EMI 自己的渲染**（`ingredient.render(...)`，`PoseStack` 里先 translate 再 scale）。
理由写在类注释里：化学品与要素都没有 Jade 能自己搭的图标，而它们在 EMI 里都有现成的画法，
复用同一个栈，tooltip 与配方页看到的才是同一张图。

`GPEmiStacks#toEmiIngredient` 的支持情况（决定「哪个 kind 有图标」）：

| kind | 依赖 | 缺失时 |
|---|---|---|
| `ITEM` / `FLUID` | 无 | — |
| `CHEMICAL` | Mekanism | 返回 `null`（并打一条 warn） |
| `ESSENTIA` | 无（若装了要素查看器则用其注册条目，否则自建 `GPEssentiaEmiStack`） | — |
| `AE` | AE2 **且** 栈里有 `tag` | 返回 `null` |

---

## 4. 可选模组面板抑制：三个 mixin + `GPPortPanels`

### 4.1 它们分别拦什么

| Mixin | 目标类 | 拦截点 | 拦掉的东西 | 半边 |
|---|---|---|---|---|
| `GeneralPortMekanismDataMixin` | `mekanism.common.integration.lookingat.jade.JadeDataProvider` | `appendServerData*`（HEAD，cancel） | Mekanism 为总成收集的化学品列表 | 服务端 |
| `GeneralPortMekanismPanelMixin` | `mekanism.common.integration.lookingat.jade.JadeTooltipRenderer` | `appendTooltip`（HEAD，cancel） | Mekanism 自己画到总成上的面板 | 客户端 |
| `GeneralPortStoragePanelMixin` | `snownee.jade.addon.universal.ItemStorageProvider`、`FluidStorageProvider`、`EnergyStorageProvider` | `appendTooltip` **和** `appendServerData`（HEAD，cancel） | Jade 自带的物品/流体/能量面板 | 两半 |

三者都是 `@Mixin(..., remap = false)`，被注入的方法名带 `*` 或固定名 + `@Coerce Accessor<?> accessor`
（用 `@Coerce` 是为了不把签名钉死在 Jade 的具体访问器类型上）。

### 4.2 为什么需要

总成要回答物品、流体、能量、化学品、源质**五种能力**，否则漏斗、管道、线缆够不到它
（`impl/common/port/GPPortCapabilities`）。而这些「别人现成的面板」是按**能力**发现的：

- Jade 的 universal 附加包看到 `ItemHandler` / `FluidHandler` / `EnergyStorage` 就加一块面板；
- Mekanism 看到化学品能力就加一块面板。

结果一个方块上出现好几块：本模组那块（§3.2），然后是一份原始物品列表、一份原始流体列表——
后者还**按格**列出，看起来就像重复。

**只取消 `appendTooltip` 不够**：数据提供者跑在服务端并把内容发过来，
不拦的话每次悬停都会收集并发送一份没人画的列表。所以数据侧与绘制侧都要拦
（`GeneralPortStoragePanelMixin` 一个类里同时注入了这两个方法）。

### 4.3 `GPPortPanels.isAssembly` 的作用

```java
// compat/jade/GPPortPanels
public static boolean isAssembly(Accessor<?> accessor) {
    return accessor instanceof BlockAccessor block
            && block.getBlock() instanceof AbstractGPPortBlock port
            && port.kind() == GPPortKind.GENERAL;
}
```

它是三个 mixin 的**唯一判断**，把「抑制范围」收窄到一件事：**只抑制通用总成**。

- 单种类端口**不**被抑制：物品端口照样显示 Jade 的原始列表——本模组没给它画面板，
  那是它唯一的内容视图；
- 能量端口同理，Mekanism 的化学品面板在化学品端口上照常工作。

判断用的是 `port.kind()`（方块实例上的字段，`AbstractGPPortBlock#kind()`），
不是方块状态，也不是方块 id——所以新加一个「多 kind 聚合」端口时，
**这里就是必须改的那一行**（见 §5.5）。

### 4.4 配置文件

```json
// src/main/resources/goldenparadigm.mixins.json（节选）
{
  "required": true,
  "package": "net.fodoth.skina.goldenparadigm.mixin",
  "mixins": [
    "jade.GeneralPortMekanismDataMixin",
    "jade.GeneralPortMekanismPanelMixin",
    "jade.GeneralPortStoragePanelMixin",
    "tmrv.TmrvRecipeSetPluginMixin"
  ],
  "injectors": { "defaultRequire": 1 },
  "client": [ "emi.GPReactionScrollMixin" ]
}
```

- 三个 jade mixin 放在 `mixins`（两半都加载）里，不在 `client` 里——
  即使 `JadeTooltipRenderer` 只在客户端有用，把它挂在两半也不会造成问题；
- **`"required": true` + `injectors.defaultRequire: 1`**：注入点找不到就会报错，而不是静默跳过。
  这在开发环境里是好事（Mekanism/Jade 版本升级改了方法名，你会**立刻**知道），
  但也意味着这三个 mixin 的注入目标是**硬依赖**；
- 仓库里**没有**为可选模组拆分第二个 mixin 配置文件，也没有 `@Pseudo`。
  因此「缺 Jade / 缺 Mekanism 时能否正常启动」**没有在本仓库里被保证**，见 §7。

---

## 5. 新增一台多方块机器：Jade 侧接入清单

### 5.1 方块仍是 `AbstractGPHostBlock` 时，哪些自动生效

| 项目 | 自动？ | 依据 |
|---|---|---|
| 面板整体出现 | **是** | 注册在 `AbstractGPHostBlock.class` |
| 「等级 N」行 | **是** | `structureTier()` 是基类方法，恒 ≥ 1 |
| 状态行（含关机 / 断电 / 结构不完整 / 功率不足） | **是** | `getStatus()` / `refusedCost()` |
| 开关摘要 | **是** | `getStateFlags()` + `AbstractGPHostMenu.FLAG_*` |
| 频道行 | **是** | `activeChannel()` |
| 进度条 | **是** | `getRecipeProgress()` / `getRecipeLength()` |
| 能量条 | **是**（有能源输入仓时） | `storedEnergy()` / `energyCapacity()` |
| 「能量等级」/「机器功率」/「最大输入」 | **是** | `effectiveEnergyTier()` / `activePowerDraw()` / `getInputEnergyRate()` |
| 预计产出（物品 / 流体 / 化学品 / 要素） | **是** | `activeProducts()` + 服务端的 `kind` 分支 |
| 端口被 Jade 看到时的表现 | **是** | `AbstractGPPortBlock` 那一条注册 |
| 资源（模型 / 贴图 / 语言键） | **否** | Jade 不读资源；唯一相关的语言键按 §5.2 第 3 条处理 |

### 5.2 你仍然要做的三件事（都不是 Jade 代码）

1. **方块实体必须是 `AbstractGPHostBE` 的子类**。否则 `GPReactorJadeProvider#appendServerData`
   第一行就返回，主机面板**连空行都不会有**。
2. **方块用 `AbstractGPHostBlock`（或它的子类）**。若换成别的方块类，需要在
   `GPJadePlugin` 里补一次 `registerBlockDataProvider` / `registerBlockComponent`
   （两处都要，缺一相就等于 §2.4 说的「一半没跑」）。
3. **文案能落到现成的语言键上就够了**。状态行与开关摘要用的是
   `gui.goldenparadigm.chemical_reactor.*` 这一套共用措辞；「等级/能量等级/机器功率/最大输入/进度」
   这些是通用键（`gui.goldenparadigm.jade.*`）。只要机器有物品名与机壳名，Jade 面板不需要新键。

### 5.3 需要额外字段时：怎么扩 provider / component

按顺序改三处（严格一一对应，漏一处就是「字段永远空」或「NBT 里多一个没人读的键」）：

**① 服务端加一个键**

```java
// compat/jade/GPReactorJadeProvider
static final String MY_FIELD = "MyField";          // 常量，与 ROOT 同风格
...
root.putInt(MY_FIELD, machine.<某个 public 读数>());
```

- 只往 `root` 里塞**面板会用到**的东西；`abstract` 的基类方法拿不到就说明该值属于实现层，
  需要在 `AbstractGPHostBE` 里加 public 钩子（那就不是「不改 Java」的范围了）；
- 新字段若来自「运行中的配方」，注意它只在该状态有意义，客户端也要相应加条件，不要每行都画 0。

**② 客户端加一行**

```java
// compat/jade/GPReactorJadeComponent#appendTooltip
int mine = root.getInt(GPReactorJadeProvider.MY_FIELD);
if (mine > 0) {
    tooltip.add(Component.translatable("gui.goldenparadigm.jade.my_field",
            GPEnergyFormat.formatExpanded(mine)).withStyle(ChatFormatting.GREEN));
}
```

- **沿用现有的两条风格**：能省则省（条件不成立就整行不画），数字统一走 `GPEnergyFormat` /
  `GPDurationFormat`，颜色只用 `ChatColor` 里的这几个（青=标签、绿=数值、灰=次要、红=故障）；
- 条形图统一用 `IElementHelper.get().progress(...)` + `BoxStyle.getNestedBox()`，
  文字色用 `0xFFFFFFFE`（§2.3）。

**③ 语言键两份**

`assets/goldenparadigm/lang/zh_cn.json` 与 `en_us.json` 各加一条。当前 13 条 jade 键在两份文件里都齐全：

| 键 | 用途 |
|---|---|
| `gui.goldenparadigm.jade.structure_tier.label` | 「等级 」 |
| `gui.goldenparadigm.jade.status.processing` | 「运行中」 |
| `gui.goldenparadigm.jade.channel` | 「频道：%s」 |
| `gui.goldenparadigm.jade.energy_tier.label` | 「能量等级：」 |
| `gui.goldenparadigm.jade.power` | 「机器功率：」 |
| `gui.goldenparadigm.jade.max_input` | 「最大输入：」 |
| `gui.goldenparadigm.jade.progress` | 「%s / %s」 |
| `gui.goldenparadigm.jade.energy` | 「%s/%s」 |
| `gui.goldenparadigm.jade.expected` | 「预计产出：」 |
| `gui.goldenparadigm.jade.more` | 「……还有 %s 项」 |
| `gui.goldenparadigm.jade.general.capacity` | 总成的字节/类型容量行 |

（另有 `gui.goldenparadigm.jade.power.value` / `max_input.value` 两条历史键，
当前组件不再使用——新加字段**不要**照这两条的写法再开一份 `*.value`，
直接用 `formatWithUnit` 拼进去。）

**要让某台机器有自己的状态措辞**：目前 `statusLine` 把键写死成
`gui.goldenparadigm.chemical_reactor.status.*`。要按机器分流，需要先拿到机器 id
（`AbstractGPHostBE#getMachineId()` 现在是 public abstract，但**当前仓库没有任何地方消费它**），
把 `machine.getMachineId()` 也塞进 `root`，再在 `statusLine` 里拼键，并为每台机器补齐两份语言文件。
这是一次**跨机器的行为改动**，不是「新机器加一行」。

**哪些改动会立刻编译报错**（好消息，别怕漏）：

- `GPHostStatus` 加常量 → `GPReactorJadeComponent#statusLine` 的 `switch` 没有 `default`，编译不过；
- `GPRecipeStackKind` 加常量 → provider 的 `switch (stack.kind())` 有 `default`（走 `named`），
  不会报错——**要人工确认**新的 kind 是否需要新的 `Kind` 分支与图标路径。

### 5.4 新方块类 / 新方块实体类

| 情形 | 要不要动 Jade |
|---|---|
| 方块直接 `new AbstractGPHostBlock(...)`（现有三台都是） | 不用 |
| 方块是 `AbstractGPHostBlock` 的子类 | 不用（继承能命中，端口那 180 个方块是现成的证据） |
| 方块**不是** `AbstractGPHostBlock` 的子类 | 要在 `GPJadePlugin` 两个回调里各注册一次 |
| 方块实体是 `AbstractGPHostBE` 的子类 | 不用 |
| 方块实体**不是** `AbstractGPHostBE` 的子类 | provider 直接返回 → 面板空白；需要自己的 provider |

### 5.5 新端口 kind 时要改哪些

| 位置 | 改什么 | 漏了会怎样 |
|---|---|---|
| `api/multiblock/port/GPPortKind` | 加常量，**必须追加在末尾**（`writeEnum` 按序数编码） | 旧存档/数据包里的 kind 编号整体错位 |
| `AbstractGPPortBE#ensureHandler` | `switch (kind())` 没有 `default` | 编译报错（好） |
| `GPPortTier` | 该 kind 的容量方法 | 端口建不出存储 |
| `GPPortStorages` + `impl/common/port/GPPortStorageBackendImpl` | 若内容类型来自可选模组 | 存储为 `null` |
| `impl/common/port/GPPortCapabilities` | 标准键或模组键的能力注册 | 管道/漏斗看不到它 |
| `registry/GPBlocks` | `PORT_BLOCKS` 是 `kind × mode × tier` 三重循环，自动覆盖新 kind | 没有方块；图标贴图要落在 `GPPortKind#icon()` 算出的路径（`block/multiblock/port/input_<id>`） |
| **`compat/jade/GPPortPanels#isAssembly`** | 若新 kind 也是「一份存储装多种内容」 | **两个面板同时出现**：本模组的 + Jade/Mekanism 的原始列表 |
| **`compat/jade/GPGeneralJadeComponent`** | 它是 `GPPortKind.GENERAL` 专用（容量行读 `GPPortGeneralStorage`） | 新 kind 不会被画；要么给它加分支，要么另写一个组件并在 `GPJadePlugin.registerClient` 里注册 |
| 端口窗口 / `GPPortScreens` | 新的槽位布局 | 窗口打不开（与 Jade 无关） |

**判断标准很简单**：新 kind 的端口如果同时回答多种能力（物品 + 流体 + 能量……），
就属于 `GENERAL` 那一族，`isAssembly` 必须认它；如果只回答一种，就按单种类端口处理，Jade 侧不用动。

### 5.6 `GPEmiJadeElement` 什么时候出现

它**不是**「注册项」，只在这两条路径上被 new：

| 位置 | 条件 | 结果 |
|---|---|---|
| `GPGeneralJadeComponent#chemicalRows` / `#essentiaRows` | `ModList.isLoaded("emi")` 且 `GPEmiStacks.toEmiIngredient` 能转 | 有图标 + 文字；转不出来就只有文字 |
| `GPReactorJadeComponent#emiIconOf`（产物里 `Kind == named`） | 同上 | 有图标才整行显示；转不出来**整行跳过** |

两条路径都要求**客户端装了 EMI**；EMI 不在场时两个 `of(...)` 都返回 `null`，不会崩。
与本仓库的 JEI 侧（`compat/jei/GPJeiPlugin`）**没有任何 Jade 联动**——JEI 不参与 tooltip。
`GPEmiJadeElement` 依赖的 `GPEmiStacks` 是 EMI 侧的共用工具类，
其中化学品需要 Mekanism、AE 需要 AE2 与栈里的 `tag`（见 §3.4）。

> 已知一个与此相关的小边界：反应釜产物在 `emiIconOf` 里重建栈时用的是
> `new GPRecipeStack(kind, id, 1L, null)`——**丢了 tag**，因此 `AE` 类产物在反应釜面板里
> 永远拿不到图标、整行跳过；总成面板走的是原栈（带 tag），所以那边的 AE 条目正常。

---

## 6. 常见错误与排查

### 6.1 面板完全不出现（连空行都没有）

| 检查 | 怎么确认 | 结论 |
|---|---|---|
| 方块实体是不是 `AbstractGPHostBE` 子类 | 看 `GPXxxBE extends ...` | 不是 → provider 第一行返回，改继承 |
| 方块是不是 `AbstractGPHostBlock` 子类 | `GPBlocks` 里的注册行 | 不是 → 两个回调各补一次注册 |
| 服务端那一半注册了吗 | `GPJadePlugin#register` | 漏了 → 客户端拿到空 `root`，组件直接 return |
| Jade 装了吗 | 别的方块有没有 Jade tooltip | 没装 → 本模组的类不会被加载（§1.1），这是预期行为 |
| 是否被 Jade 的其它插件关掉 | 换个方块试 | — |

### 6.2 面板出现但字段为空 / 某几行不显示

下表每一条「不显示」都是**设计**，不是 bug——先按它对照，再去怀疑代码：

| 现象 | 原因 |
|---|---|
| 没有能量条 | `energyCapacity() == 0`：没接能源输入仓（`getEnergyInputHandlers()` 为空） |
| 没有「最大输入」 | `getInputEnergyRate() == 0`，同上 |
| 没有「机器功率」 | 没在跑合成，`activePowerDraw()` 为 0 |
| 没有「能量等级」 | `effectiveEnergyTier() == 0`，同上：没有输入方向的能源仓或总成 |
| 没有「频道」 | 要么没在跑，要么 `activeChannel()` 为 `null`（空闲机器从不带频道） |
| 没有「预计产出」 | 没在跑；或产物列表为空（配方没有 outputs）；或全是 AE 产物（§5.6） |
| 没有开关摘要 | 四个开关全关（`getStateFlags()` 里那四位都为 0） |
| 状态行恒为「机器因结构不完整关闭」 | 结构没成型（`isFormed()` 为假）——注意 `getStatus()` 第一条就判这个 |

### 6.3 总成端口上出现多块面板（重复）

| 现象 | 原因 | 处理 |
|---|---|---|
| 本模组面板下面跟着一份按格的物品/流体列表 | `GeneralPortStoragePanelMixin` 没生效 | 确认 mixin 在 `goldenparadigm.mixins.json` 的 `mixins` 里、游戏是开发/重编译过的版本 |
| 出现 Mekanism 的化学品列表 | `GeneralPortMekanismPanelMixin` / `GeneralPortMekanismDataMixin` 没生效 | 同上，且目标方法名要与所用 Mekanism 版本一致 |
| **单种类**端口上也有多块面板 | **正常** | 只抑制 `GENERAL`（§4.3） |
| 新加的多 kind 端口上出现多块面板 | `GPPortPanels#isAssembly` 不认识它 | 改那一个判断（§5.5） |

### 6.4 服务端 / 客户端半边不匹配

- **只有服务端那一半**：`root` 有数据但没人画 → 玩家看不到任何东西（数据白传）。
  症状是「代码明明跑了却没反应」；先确认 `registerClient` 里有没有对应的 `registerBlockComponent`。
- **只有客户端那一半**：组件永远拿到空 `root`，`appendTooltip` 第一行就 return。
  症状是「面板一词不出现」，而不是「字段为空」——这两个症状能区分是哪一半漏了。
- **注册到了不同的类**：`registerBlockDataProvider(new ..., A.class)` 配
  `registerBlockComponent(new ..., B.class)`，A 不是 B 的父/子关系时两边都不会同时命中。

### 6.5 装/不装可选模组时的表现

| 缺什么 | 表现 | 是否预期 |
|---|---|---|
| 缺 Jade | 没有面板；本模组其余功能正常 | 预期（但见 §7 关于 mixin 硬依赖的说明） |
| 缺 Mekanism | 总成不显示「化学品」小节；Mekanism 那两个 mixin 的目标类不存在 | 小节缺失是预期；mixin 侧见 §7 |
| 缺 Thaumcraft | 总成不显示「源质」小节 | 预期 |
| 缺 EMI | 总成的化学/要素条目**只有文字没有图标**；反应釜的化学/要素产物**整行不显示** | 预期（§3.4 / §5.6） |
| 缺 AE2 | `AE` 类产物无图标 | 预期 |

### 6.6 改完之后怎么验证

1. `gradlew runClient`，进世界对着主机悬浮——最省事的回归是**三台机器各 hover 一次**：
   状态行、能量条、产物列表应该都不同而结构一致；
2. 对着通用总成与一个物品端口各 hover 一次：前者应只有**一块**面板，后者应有 Jade 自带列表；
3. 把机器关掉、拆掉一块机壳、拔掉能源仓，各 hover 一次，看状态行的四种文本是否都能出现；
4. 若游戏里装了 Jade 的配置界面，确认这三个 UID（§1.2）没有被手动关掉或排到不显示的位置。

---

## 7. 已知边界（读代码得出的、但没有实测的部分）

这几条**没有在本仓库里被验证过**，写在这里是为了避免有人照着猜：

1. **三个 jade mixin 的目标是硬依赖**。`goldenparadigm.mixins.json` 是 `"required": true`
   + `"injectors": { "defaultRequire": 1 }`，而三个 mixin 的目标类分别来自 Jade 与 Mekanism；
   仓库里没有为可选模组准备第二个配置文件，也没有 `@Pseudo`。
   要支持「缺 Mekanism / 缺 Jade 也能启动」，需要把这几个 mixin 拆到独立配置文件并让目标缺失时不致命。
   **这条没有实测**，改动前请在缺这些模组的实例里跑一次。
2. **面板刷新时机**由 Jade 决定（悬停那一刻请求一次服务端数据），本模组没有推送机制。
   所以运行中的机器进度条不会平滑走动，只在重新悬停时更新——这是 Jade 的通用行为，
   但「多久算重新悬停」没有在代码里体现，也没有实测数值。
3. **`STARTING` 状态目前不会被产生**。`GPHostStatus#STARTING` 的注释写明它是为预热阶段预留的，
   `getStatus()` 目前不会返回它；面板对它的显示（白字「其它原因」）因此从未在游戏里出现过。
4. **`getMachineId()` 目前没有任何消费者**（`添加新机器流程.md` §4.6 也记了这一条）。
   若要做「按机器分流状态文案」（§5.3），它是现成的入口，但需要先把它塞进 `root`。
5. **真空冷冻机与反应釜共用同一套状态文案键**是当前实现的事实，是否要分开没有在代码里表态。

---

## 8. 参考实现索引（当前真实路径）

包根 `src/main/java/net/fodoth/skina/goldenparadigm/`：

| 路径 | 内容 |
|---|---|
| `compat/jade/GPJadePlugin.java` | 插件入口：两个回调、两处 `registerBlockComponent`、一处 `registerBlockDataProvider` |
| `compat/jade/GPReactorJadeProvider.java` | 主机服务端数据：`ROOT = "GoldenParadigmReactor"` 与全部 NBT 键常量、产物编码 |
| `compat/jade/GPReactorJadeComponent.java` | 主机面板：行序、`statusLine`、`switchSummary`、进度/能量条、产物行 |
| `compat/jade/GPGeneralJadeComponent.java` | 总成面板：容量行、四类小节、合并规则、`MAX_PER_KIND = 4` |
| `compat/jade/GPEmiJadeElement.java` | tooltip 里的 EMI 原料元素（`Element` 子类） |
| `compat/jade/GPPortPanels.java` | `isAssembly(Accessor<?>)`：三个 mixin 的唯一判断 |
| `mixin/jade/GeneralPortMekanismDataMixin.java` | 拦 Mekanism 的 `JadeDataProvider#appendServerData*` |
| `mixin/jade/GeneralPortMekanismPanelMixin.java` | 拦 Mekanism 的 `JadeTooltipRenderer#appendTooltip` |
| `mixin/jade/GeneralPortStoragePanelMixin.java` | 拦 Jade 的 `ItemStorageProvider` / `FluidStorageProvider` / `EnergyStorageProvider` |
| `src/main/resources/goldenparadigm.mixins.json` | `mixins`（两半）与 `client`（`emi.GPReactionScrollMixin`）的清单 |
| `api/multiblock/host/AbstractGPHostBlock.java` | 主机方块：Jade 的注册键就是它 |
| `api/multiblock/host/AbstractGPHostBE.java` | provider 唯一认的类型；`getStatus` / `storedEnergy` / `getStateFlags` / `activeProducts` 等读数都在这里 |
| `api/multiblock/host/GPHostStatus.java` | 状态枚举（顺序即语义优先级；`INSUFFICIENT_ENERGY_HATCH` 追加在末尾） |
| `api/multiblock/host/AbstractGPHostMenu.java` | `FLAG_*` 位常量（面板的开关摘要读这四位） |
| `impl/common/host/inventory/GPMultiblockMenu.java` | 组件里引用 `FLAG_*` 时用的就是这个类（继承自上一行） |
| `api/multiblock/port/AbstractGPPortBlock.java` | 端口方块基类：总成组件的注册键；`kind()` 决定是否输出内容 |
| `api/multiblock/port/AbstractGPPortBE.java` | `kind()` / `generalStorage()` / `itemHandler()` / `fluidHandler()` 等；`ensureHandler` 的 kind `switch` |
| `api/multiblock/port/GPPortKind.java` | `GENERAL` 的定义、`icon()` 路径、`holdsEssentia()` / `holdsChemical()` |
| `api/multiblock/port/GPPortTier.java` | `byLevel(int)` / `code()` / `colour()`（面板的「能量等级」行） |
| `api/multiblock/port/GPPortGeneralStorage.java` | 总成面板读的 `bytesUsed` / `byteBudget` / `typesUsed` / `typeBudget` / `energy` |
| `api/multiblock/port/GPPortStorages.java` | 化学品/要素内容的读取入口（后端未安装时一律返回空） |
| `impl/common/port/GPPortCapabilities.java` | 能力注册——总成「必须回答五种能力」的由来，即 mixin 存在的原因 |
| `impl/common/port/GPPortBlock.java` | 端口方块的具体类（`AbstractGPPortBlock` 的子类，证明继承能命中注册） |
| `compat/emi/GPEmiStacks.java` | `toEmiIngredient`：哪个 kind 在什么条件下能变成图标 |
| `compat/thaumcraft/GPAspectName.java` | 要素 id → 显示名（面板的要素文字） |
| `api/util/GPEnergyFormat.java` / `api/util/GPDurationFormat.java` | 面板的数字与时长格式 |
| `assets/goldenparadigm/lang/zh_cn.json` / `en_us.json` | 13 条 `gui.goldenparadigm.jade.*` 键与 `gui.goldenparadigm.port.kind.*` 小节标题 |

相关文档：

- [多方块主机界面.md](多方块主机界面.md) —— 菜单、屏幕、数据槽、按钮；
- [多方块端口.md](多方块端口.md) —— 端口 kind / mode / tier、能力、穿透、端口窗口；
- [添加新机器流程.md](添加新机器流程.md) —— 新机器的完整文件与资源清单。
