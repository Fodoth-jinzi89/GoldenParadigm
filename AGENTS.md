# NeoForge 1.21.1 开发规范

## 项目结构

src/main/java/net/fodoth/skina/goldenparadigm/
├── api/          # 纯契约层：ctm / multiblock / util，不依赖实现包
├── impl/         # 实现层：common（host/port/shell/projector）与 client（ctm/gui/projector）
├── compat/       # 可选模组：emi / jei / jade / thaumcraft
├── event/        # 客户端与通用事件
├── network/      # 数据包
├── registry/     # 方块、物品、方块实体、菜单、配方类型/序列化器、创造栏
├── config/       # 配置
├── mixin/        # Mixin 注入
├── util/         # 共享工具
└── gametest/     # GameTest

资源目录：src/main/resources/

本模组负责多方块、连接纹理与 JSON 小说书；其它功能留在 GoldenTweaks。
`docs/` 下是当前实现的中文开发文档，入口见 `docs/文档索引.md`：
`原生多方块与基础反应釜.md`（架构总览）、`多方块主机界面.md`（主机界面）、
`多方块端口.md`（端口）、`多方块配方.md`（配方）、`EMI与JEI页面.md`（配方查看器）、
`Jade页面.md`（Jade 提示页）、`小说书API.md`（JSON 小说书）、`添加新机器流程.md`（整机注册清单）、
`添加新机壳流程.md`（连接纹理机壳）。

## 构建（JDK 21）

```
gradlew build
gradlew runClient
gradlew runServer
gradlew genIntellijRuns
```

**Gradle 自身必须运行在 JDK 21 上。** `JAVA_HOME` 指向 25/27 之类的新版本时，首次（冷配置）
构建会报 `Unsupported class file major version 71`——Gradle 9.2.1 的 Groovy 不支持那个 class
版本，这与 `toolchain` 设成 21 无关。构建前确认：

```
$env:JAVA_HOME = "C:\Program Files\BellSoft\LibericaJDK-21"
```

网络拉取走系统代理（已配置在 `~/.gradle/gradle.properties` 与 git 全局 `http.proxy`）：
gradle 用 `127.0.0.1:10809`，git 用 `socks5://127.0.0.1:10808`。不要在项目里重复写代理，
也不要用 `--offline` 绕过依赖解析。

### 部署到生产客户端

生产环境只有整合包客户端，没有独立服务端：

```
E:\机械动力魔法大冒险\.minecraft\versions\hkx
```

构建后运行：

```
python script/deploy.py
```

脚本会找 `build/libs/goldenparadigm-*.jar` 的最新产物；如果检测到该客户端正在运行，
直接跳过，避免替换正在被 JVM 占用的 jar。关闭客户端后重跑即可。部署时先删除 `mods/`
里旧的 `goldenparadigm` jar，再复制新 jar，保证不会同时加载两份。

- `--dry-run`：只报告，不改文件。
- `--force`：忽略运行检测强制部署（客户端运行中时可能因文件占用失败）。
- `--mods <目录>`：覆盖生产 `mods` 路径。

## 依赖（本地依赖，不走远端模组仓库）

第三方模组一律从 `libs/` 取，**不要**把模组写成 `maven.modrinth:` 之类的远程坐标：

| 子目录 | Gradle 配置 | 用途 |
|---|---|---|
| `libs/compileOnly/` | `compileOnly fileTree(...)` | 仅编译期可见的模组 |
| `libs/implementation/` | `implementation fileTree(...)` | 编译期与运行期都可见 |
| `libs/runtimeOnly/` | `runtimeOnly fileTree(...)` | 仅运行期可见 |
| `libs/reference/` | 无 | 仅供人工查阅的反编译参考，不参与编译 |

- jar 不随仓库分发，`.gitignore` 已排除；清单见 `libs/README.md`。
- 版本以整合包实例的 `mods/` 为准，更新时只换 jar，`build.gradle` 不用动。
- 同一模组不要在两个子目录各放一份，否则重复类冲突；同时需要编译期与运行期时只保留
  `implementation/` 那份。
- 纯库（没有独立模组 jar 的，如 `icu4j`）才允许写 maven 坐标。

## 代码风格

- Java 21，保持现有格式，不做无关的重排版。
- 类名 PascalCase，方法与字段 camelCase，常量 UPPER_SNAKE_CASE。
- 使用 `@NotNull` / `@Nullable`；优先复用已有依赖；import 规范，方法体内不写全限定名。
- **注释与文档注释一律用中文**；标识符、API 名与日志保持原样（日志是为查问题用的，
  统一用英文，便于对照上游源码）。

### Mixin

- 放在 `mixin/` 下，使用 `@Mixin`，包名与目标类保持一致。
- 改动后同步更新 `goldenparadigm.mixins.json`。
- `@Unique` 成员以 `gp$` 前缀。
- 优先 `@Inject(cancellable = true)`，少用 `@Overwrite`（后者必须写 `@author` 与 `@reason`）。
- 辅助类不要放进 `mixin/`。
- 兜底顺序：反射 → VarHandle → ASM（最后手段）。Mixin 可以指向任何依赖。

### CTM

- 一张机壳要三张图：`<id>.png`（base ⊕ frame）、`<id>_ctm.png`（omni 原图）。
  `_ctm.png` 的名字由方块 id 拼出，不能随便起。
- **加机壳只需要让方块实现 `CTConnectedBlock`**：模型包装、贴图集解析、邻居判定全部从
  方块注册表自动发现，不需要任何手工列表。
- 图纸格子布局由 `CTTypes` 决定，方块在注册时声明
  （`new ShellBlock(props, CTTypes.OMNIDIRECTIONAL)`）。`_ctm.png` 必须按同一布局绘制：
  8×8 格、47 个有效格。
- 以性能和可读性为目标做尽可能彻底的优化改写：能证明等价的化简就做，死条件、恒真判断一律清掉，
  不必为了「与上游一致」保留冗余代码。
- 但改动索引公式前**必须穷举验证**：枚举全部 256 种邻居组合，对比新旧输出是否完全一致。
  图纸是按表画的，公式错了不会报任何错，只会让所有贴图悄悄错位。
- 旧系统里「方块必须手工登记进 `allCasings()`」的坑在这里已经不存在，但如果给方块换了
  别的纹理名（不与 id 同名），仍然会静默失效。
- 详见 `docs/添加新机壳流程.md`。

## 协作约束

- 只面向 NeoForge 1.21.1，不做 Fabric／多加载器。
- 未经要求不要改 `build.gradle` / `settings.gradle`。
- 不要新增远程模组依赖，把 jar 放进 `libs/` 代替。
- 只做外科手术式修改：不重排 import、不整体格式化、不顺手修无关问题。
- 配置项放 `config/`，不要散落成常量。
- 取能跑通的最小实现，不预留没在用的抽象，不留半成品替换。
- 模块之间保持边界；新增库之前先确认现有 API 够不够。
- 工作目录消失时自己重建，不要卡住。
- 如果 Bash 报错 `spawn ... ENOENT` 且 cwd 指向不存在的目录，说明上次 `cd` 进了不存在的
  路径；先创建该目录或用 `cd` 回到存在的目录，再继续执行，不要卡住。

## 测试

正式的机器逻辑验证走 NeoForge GameTest（`gradlew runGameTestServer`），
测试类放在 `gametest/`，使用 `data/goldenparadigm/structure/empty.nbt` 模板。
`build.gradle` 里的 `gameTestServer` run 就是为此存在的。

常用验证手段：

- `gradlew build`
- `gradlew runGameTestServer`：多方块成型、端口取放、配方开工与产物断言
- `gradlew runClient` 进游戏实测界面与贴图
- 日志：`run/logs/latest.log`、`run/logs/debug.log`、`run/crash-reports/`、
  `run-gametest/logs/`
- 改 CTM 时必须进游戏看贴图是否真的连上，编译通过不代表生效；日志里搜 `[GP-CTM]`
  可以确认机壳数量、图纸宽度与布局。

## 版本控制

- 提交信息简短、说明做了什么。
- PR 说明改了什么、为什么；有画面变化的话附截图。
