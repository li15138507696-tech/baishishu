# 百世书

**一世修行，留一页书。** 百世书记下玩家在蛊真人本体中经历的每一世。完成转世后，按本世的转数、熟练度和挑战结算功绩，再选择下一世的传承与属性。

- **历世档案**记录今生、前世和里程碑，按 **B** 打开书页。
- **功绩与传承**用于解锁跨世选择，属性点可在新的一世重新分配。
- **挑战与联动**支持本世挑战，以及可选的天命、道途和蛊界100天联动。

运行环境为 Minecraft 1.21.1、NeoForge 21.1.x 与 Java 21，需要蛊真人本体（`guzhenren`）。

[玩家介绍](docs/介绍.md) · [玩法说明](docs/玩法说明.md) · [验证记录](docs/测试记录.md)

> 本版状态：**代码完成 + 编译通过 + 静态证据齐全，未做任何运行验证**。
> 运行验证缺口与原因见 `docs/测试记录.md` 第 4 节。

## 目录

| 路径 | 内容 |
| --- | --- |
| `src/main/java/net/baishishu/core/` | 世代、功绩、传承、属性点、挑战、结算、倍率（`ScrollService`、`PointRules`、`PointStat` 等） |
| `src/main/java/net/baishishu/data/` | 持久化（`PlayerScroll`、`ScrollStore` extends `SavedData`、`LifeRecord`） |
| `src/main/java/net/baishishu/mixin/` | 转世锚点 `JingJieBaoCunMixin` + `gen/` 下 2403 个自动生成的熟练度拦截 mixin |
| `src/main/java/net/baishishu/compat/` | 本体反射适配 `BaseMod`、天命反射联动 `TianfuLink`（全反射，缺依赖不炸类加载） |
| `src/main/java/net/baishishu/core/Integrations.java` | 三界联动统一入口：采样、功绩折算、道途共鸣、状态行 |
| `src/main/java/net/baishishu/client/` | 五页界面 `ScrollScreen`、按键 `Keybinds`（默认 B 键）、同步分发 `ClientPayloadHandler`（静默刷新 / 主动打开） |
| `src/main/java/net/baishishu/network/` | `ScrollSyncPayload` / `ConfigSubmitPayload` / `ActionPayload` |
| `docs/介绍.md` | 模组介绍：定位、核心循环、五页界面、传承 / 加点 / 功绩 / 挑战 / 联动一页速览 |
| `docs/玩法说明.md` | 中文玩法（含「设计默认值」标注） |
| `docs/证据清单.md` | 转世识别 / 结算幂等 / 熟练度拦截的证据与未核实项 |
| `docs/测试记录.md` | 已验证 vs 未验证清单、复现命令 |
| `_analysis/` | 本体解包与静态分析产物（classes、disasm、reports） |

## 构建

```powershell
$env:GRADLE_USER_HOME='D:\daima\.gradle-home'
$env:JAVA_HOME='C:\Users\ADMIN\.jdks\temurin-21'
Set-Location 'D:\daima\mcmod\百世书'
.\gradlew.bat build --offline --console=plain
# 产物：build\libs\百世书10.4.jar
```

- 当前构建目标：`D:/daima/mcmod/蛊真人本体/guzhenrn蛊真人模组本体10.4.jar`。
  产物名 = **百世书 + 适配的本体版本**（`百世书10.4.jar`），`mods.toml` 里的 `version` 仍是模组版本（当前 `0.5.0`）。
  换本体版本：`-Pbaishishu.baseJar=<整包路径> -Pbaishishu.baseSuffix=<版本>`（版本默认取 `gradle.properties` 的 `baishishu.baseSuffix`）；
  产物名可用 `-Pbaishishu.artifactBase=<前缀>` 覆盖（默认 `百世书`）。
- 离线构建：本机网络不可用，依赖全部取自 `D:/game/mcmod/1/.minecraft` 的 NeoForge 21.1.259 实例库。
- `build.gradle` 的 `extractBaseCore` 会从 10.4 整包解出 `META-INF/jarjar/*.jar`（内嵌本体）作为编译依赖；
  解包缓存按「整包路径+大小+修改时间」校验，换整包会强制重新解包。**不修改**原始整包，也**不把本体重新打包**进本 mod。
- 10.4 与 10.20 的内嵌本体字节一致（SHA-256 `b6d314d3…01fe2bc`），所以代码层无需改本体适配；
  外层 `guzhenren_library` 不同，故仍按整包版本打后缀区分。
- JDK：使用本机 `temurin-21`；构建以 Java 21 的 `sourceCompatibility/targetCompatibility` 编译。注意：机器默认 `JAVA_HOME` 是 JDK 17，直接跑会报「无效源发行版：21」，必须显式指向 JDK 21。

## 安装

1. 客户端/服务端需 NeoForge **21.1.65+**（实测平台 21.1.259）、MC **1.21.1**。
2. 把蛊真人本体 **10.4**（含内嵌 `guzhenren` 的那个整包）和 `百世书10.4.jar` 一起放进 `mods/`；删除旧版百世书 JAR。客户端和服务端须使用同一版百世书（网络协议 4）。
3. 天命 / 恶意 / 道途均为**可选**联动：装了自动生效（`tianfu`、`guzhenren_malice`、`daotu`），不装就静默降级——界面与 `/baishishu status` 里也不会出现该模组的任何行、按钮或占位文字。
   旧存档里已锁定的天命基础传承会保留到本世结束。

## 进服后 5 分钟自检

1. 看日志有没有 `baishishu.gain.mixins.json` 的 `injection failure`。
2. `/baishishu status`：应打印世数 1、功绩 0、无传承。
3. 打开书（**B 键** / 右键 / `/baishishu open`；书 = 纸 + 墨囊合成）确认五页都在、文案是中文。随手点几下「购入 1 点」「刷新」，界面应原地刷新，不会跳回第一页。
4. 走一次本体转世：应只多一条历史，功绩按明细增加，播放翻书、渐暗、重生过场；**百世书配置界面不会自己弹出**，需要你按 B 才打开。
5. 死一次（不回城）：世数不应变化。

## 版本变更

- **0.5.0-10.4（构建变体）**：编译目标切到蛊真人整包 **10.4**，产物命名 `百世书10.4.jar`
  （规则：百世书 + 适配的本体版本）；
  10.4 内嵌本体与 10.20 字节一致（SHA-256 相同），2403 个熟练度 mixin、转世锚点 `shiqiao` 两处
  `putfield`（pc 1489 / 2700）均已在 10.4 本体上复核通过。
- **0.3.4**：书页增加纸纹、页边厚度、封皮与书脊；本体确认转世成功后播放一次翻页、黑场、重生过场，普通死亡和登录恢复不触发。
- **0.3.2**：精力加点改为每点 **+50** 并硬封顶 **1000**（本体精力上限最高就是 1000，原先 +100/点会写超到 2000 白费点数）。
- **0.3.1**：联动内容按安装情况显示——没装的模组不出现状态行、不出现兑换按钮，三个都没装时「三界联动」整块不显示（无占位文字）。
- **0.3.0**：三界联动——天命（难度功绩 10~40、20 功绩换 1 天赋点）、恶意（难度功绩 5~20、百人劫三波/六波/终局/通关 +15~60 且通关 +1 永久属性点）、
  道途（试炼通关 +40、主道与本世主修同源则 +25 且该流派倍率 +0.10）。全部反射只读，缺任一模组自动降级；里程碑页新增「三界联动」状态区。
- **0.2.3**：属性点收益 ×10（生命 +20/点、攻击 +5/点、护甲 +10/点、精力与念头 +100/点、气运与寿元 +10/点）；
  功绩获取整体放宽——转数 10×r，流派门槛 1000/10000/100000 → 500/5000/50000、档位 5/10/20 → 10/20/40，挑战奖励 ×2。
- **0.2.2**：转数功绩上限对齐本体「最高五转」（`ScrollService.MAX_ZHUAN = 5`）。
- **0.2.1**：数据同步不再等于弹窗（`ScrollSyncPayload` 增加 `open` 标志，协议版本 3）；
  界面打开时就地刷新、保留草稿与标签页；快捷键默认改为 B 键；传承页在被禁用时显示原因（第一世 / 已锁定 / 功绩不足）；
  转世结算改为聊天栏提示。
- **0.2.0**：基础传承改为「功绩买永久属性点 + 每世重分配」。
- **0.1.0**：首个可编译版本（世数、传承、挑战、历史、五页界面）。
