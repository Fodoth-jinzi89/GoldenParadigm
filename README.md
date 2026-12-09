# GoldenParadigm

NeoForge 1.21.1 的多方块结构与连接纹理（CTM）实现，从 GoldenTweaks 拆分而来。

## 构建

需要 JDK 21，wrapper 已随仓库提供：

```
gradlew build
gradlew runClient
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
├── multiblock/   多方块结构、端口、仓室
├── ctm/          连接纹理
├── client/       客户端渲染与界面
├── config/       配置
├── mixin/        Mixin 注入
└── util/         共享工具
```

## 依赖

第三方模组通过 `libs/` 下的本地 jar 引入，不使用远程模组仓库，详见 `libs/README.md`。

## 许可

PolyForm Noncommercial 1.0.0，见 `LICENSE`。
