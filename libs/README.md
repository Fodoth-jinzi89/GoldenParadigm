# libs —— 本地编译依赖（不随仓库分发）

本目录存放编译期需要的第三方模组 jar，由根目录 `build.gradle` 通过 `fileTree` 与 `flatDir` 引入：

| 子目录 | Gradle 配置 | 说明 |
|---|---|---|
| `compileOnly/` | `compileOnly fileTree(...)` | 仅编译期可见，不会进运行期 classpath |
| `implementation/` | `implementation fileTree(...)` | 编译期与运行期都可见 |
| `runtimeOnly/` | `runtimeOnly fileTree(...)` | 仅运行期可见 |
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

暂无。按上面的约定把 jar 放到对应子目录即可，`build.gradle` 不需要改动。
