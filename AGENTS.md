# NeoForge 1.21.1 Agent Rules

## Project Structure

src/main/java/net/fodoth/skina/goldenparadigm/
├── multiblock/   # 多方块：结构、端口、仓室、成型判定
├── ctm/          # 连接纹理（CTM）的解析与贴图集 shift
├── client/       # 客户端渲染与界面
├── config/       # 配置
├── mixin/        # Mixin 注入
└── util/         # 共享工具

Resources: src/main/resources/

本模组只负责多方块与连接纹理；其它功能留在 GoldenTweaks。

## Build (JDK 21)

./gradlew build runClient runServer genIntellijRuns

**Gradle 自身必须运行在 JDK 21 上。** `JAVA_HOME` 指向 25/27 之类的新版本时，首次（冷配置）
构建会报 `Unsupported class file major version 71`——Gradle 9.2.1 的 Groovy 不支持那个 class
版本，这与 `toolchain` 设成 21 无关。构建前确认：

```
$env:JAVA_HOME = "C:\Program Files\BellSoft\LibericaJDK-21"
```

网络拉取走系统代理（已配置在 `~/.gradle/gradle.properties` 与 git 全局 `http.proxy`）：
gradle 用 `127.0.0.1:10809`，git 用 `socks5://127.0.0.1:10808`。不要在项目里重复写代理，
也不要用 `--offline` 绕过依赖解析。

## Dependencies（本地依赖，不走远端模组仓库）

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

## Code Style

- Java 21, preserve existing formatting.
- PascalCase classes, camelCase methods/fields, UPPER_SNAKE_CASE constants.
- Use @NotNull/@Nullable; prefer existing dependencies; proper imports (no FQCN in bodies).

### Mixins

- Under mixin/, use @Mixin, match target package layout.
- Update goldenparadigm.mixins.json on changes.
- @Unique members with gp$ prefix.
- Prefer @Inject(cancellable=true) over @Overwrite (latter needs @author + @reason).
- Helper classes stay out of mixin/.
- Fallback: reflection → VarHandle → ASM (last resort). Mixins may target any dependency.

### CTM

- 一张机壳要三张图：`<id>.png`（base ⊕ frame）、`<id>_ctm.png`（omni 原图）。
  `_ctm.png` 的名字由方块 id 拼出，不能随便起。
- **方块必须登记进 `allCasings()`**：图纸齐全、名字也对，但没登记就永远不连接，
  且没有任何报错。这是最隐蔽的一类失败。
- `CASINGS` 的下标写进了端口方块的 `CASING` 属性，只能追加到末尾，不能插在中间。
- 详见 GoldenTweaks 仓库的 `docs/添加新机壳流程.md`。

## Agent Constraints

- Target: NeoForge 1.21.1 only. No Fabric/multi-loader.
- Don't touch build.gradle/settings.gradle unless asked.
- Don't add a remote mod dependency; put the jar in libs/ instead.
- Surgical edits only — no import reordering, reformatting, or unrelated fixes.
- Configuration goes in config/, not scattered constants.
- Smallest working implementation — no speculative abstractions, no unfinished replacements.
- Keep modules separated; check existing APIs before adding new libs.
- If working directory vanishes, create a new one.
- 如果 Bash 报错 `spawn ... ENOENT` 且 cwd 指向不存在的目录，说明上次 `cd` 进了不存在的路径；
  先创建该目录或用 `cd` 回到存在的目录，再继续执行，不要卡住。

## Testing

No formal suite. Verify with:
- ./gradlew build
- ./gradlew runClient for gameplay
- Logs: run/logs/latest.log, run/logs/debug.log, run/crash-reports/
- For CTM changes: 进游戏看贴图是否连接，不能只看编译是否通过。

## Git

- Short descriptive commits.
- PRs: explain what/why; screenshots for visuals.
