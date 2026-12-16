# AgentGym 开发指南

## 当前发布（2026-10-26，Asia/Shanghai）

**当前正式版本为 v1.4.1 / versionCode 11 / DB11**，最初于 **2026-10-26 08:42:08 +08:00** 完成正式签名发布，现已于公开仓库提供同等字节身份的安装包。[正式 Release](https://github.com/jason131415/AgentGym/releases/tag/v1.4.1) · [Release Notes 1.4.1](release-notes/1.4.1.md) · [发布后治理与 backlog](post-release-governance.md) · [小规模试用方案](pilot-plan.md)。

构建 Source `7e6428318f2f3c2879bb34be1efdb0fd34044658`、Tag commit `63dc285bdea3525e3942972462b1cb63cb9aa53a` 与核对时 main `1edf74189d217b7a7362b08bc08797655707f82b` 分开登记；差异仅为文档。最终 main [CI 40250810343](https://github.com/jason131415/AgentGym/actions/runs/40250810343) 为该精确 SHA 的 completed/success。API37 定向 UI 历史结果 12/15 与 API24 三项复验 3/3 均保留；未完成签名版双 API 全应用回归，CI 不代替设备或真实用户验证。v1.2.0 旧数据无损迁移不承诺，卸载/清除数据会删除本地记录。

当前内置初学者课程为 16 章 / 78 小节 / 176 KP / 352 题，含 14 站路径和 322 术语；来源见[内容归属](content-attribution.md)，数据边界见[隐私说明](privacy.md)。本次仅准备治理和试用，尚未启动真实用户招募或测试。旧版本状态与未决 REVIEW 按原轮次保存，下方历史中的“当前”“待验收”“未启动”只指当时，不代表 v1.4.1 的现状或重新裁决。

<details>
<summary>历史快照：2026-10-20 v1.2.0 发布后登记（原文保留）</summary>

### 2026-10-20 发布登记（原文保留）

**当前正式版本为 v1.2.0 / versionCode 7 / DB10**，于 **2026-10-19 23:39:10 +08:00** 在现有私有仓库正式发布（Release ID `417342412`，draft=false / prerelease=false）；下载需要仓库访问权限。

Tag `v1.2.0` 的 annotated object 为 `fbcc4a876824a5cc2c8585a962b81ade44129abc`，peeled / 冻结构建 Source 为 `6e23fe850db547b12d92f4207bf7d55640fb02ab`；发布合并后的 main 为 `1b9e9e8948b12463748ab7f06975f70c41d9db7c`。Tag 绑定构建 Source；main 与 Source 的身份分别登记。main 的 [CI 39255846065](https://github.com/jason131415/AgentGym/actions/runs/39255846065) 为该精确 main SHA 的 completed/success，普通 CI 不替代签名设备接受。

[正式 Release / 三件套](https://github.com/jason131415/AgentGym/releases/tag/v1.2.0) · [Release Notes 1.2.0](release-notes/1.2.0.md) · 归档、Hash与访问限制（归档于私有仓：evidence/p6-post-release-01/ARCHIVE-INDEX.md） · B1实施待审回执（归档于私有仓：evidence/p6-post-release-01/B1-IMPLEMENTATION-REVIEW-RECEIPT.md）

历史 NO-GO、SC-08 **162 PASS / 1 FAIL / 0 BLOCKED**、H 每 API **394 PASS / 22 FAIL**、E1–E4 **140 PASS / 8 FAIL / 1 ERROR** 按原轮次保留。N05、EVIDENCE-C-01 的21组命令元数据缺口及 card 0→0 是有界接受；非零 card 保全、Fresh 自然到期 Review、历史视觉瞬态/ANR根因等限制仍在。冻结 metadata 的 `SOURCE_DECLARATION_PENDING_SIGNED_DEVICE_VALIDATION` 为构建时点字段，后置四格证据另行绑定同一 Source/APK，不改原件为 PASS。Stage-2 是发布执行回执，**不等于后续独立 Closeout 裁决**。

</details>

<details>
<summary>历史快照：实施前导航与2026-10-19待发布登记（原文保留）</summary>

以下所有“当前”“尚未发布”“待GO”仅指该历史快照；当前正式发布以上方登记为准。


**当前正式版本为 v1.1.1 / versionCode 6，已于 2026-10-04 正式发布，生产签名候选包已通过独立验收。** 版本功能与兼容性见 [Release Notes 1.1.1](release-notes/1.1.1.md)，安装包见 [GitHub Release](https://github.com/jason131415/AgentGym/releases/tag/v1.1.1)。API24/API37 均验证 v1.1.0→v1.1.1、v1.0.0→v1.1.1 同签名升级与全新安装；发布包身份及设备验收记录见[正式发布 metadata](https://github.com/jason131415/AgentGym/releases/download/v1.1.1/AgentGym-1.1.1-metadata.json)。历史 CI 修复提交（`336a4d9`）已通过 [Android CI Run #80](https://github.com/jason131415/AgentGym/actions/runs/37201881089)。

v1.1.0 历史回归为 JVM 155、API24/API37 各 318 通过，见发布源码测试汇总（归档于私有仓：evidence/v1.1-rc-prep/test-summary.json）；v1.0.0→v1.1.0 历史生产升级和数据保留验收见生产验收证据（归档于私有仓：evidence/v1.1-release-publication/README.md）。

已验收的错题历史、随机练习、Learning Tools 与 UI/UX 更新保持原契约。历史阶段记录保留在 docs/evidence（归档于私有仓：evidence/），各阶段快照不代表当前发布状态；学习工具设计见 [p5-02-learning-tools.md](p5-02-learning-tools.md)。无签名环境变量时 `assembleRelease` 生成 unsigned APK，正式签名与打包见 [release-signing.md](release-signing.md)。

**正式发布数据库版本（历史发布链）**：Released `v1.0.0` 使用 DB v8；Released `v1.1.0` 与 `v1.1.1` 使用 DB v9。v1.1.1 无 schema 或 Migration 变更。`MIGRATION_8_9` 新增三条 USER-owned learning-tools 表 `user_knowledge_favorite` / `user_block_note` / `user_block_highlight`（Entity：[LearningToolsEntities](../app/src/main/java/com/jason/agentgym/core/database/LearningToolsEntities.kt)），仅 CREATE TABLE / CREATE INDEX，无 Content FK、无 ON DELETE CASCADE；禁止 `fallbackToDestructiveMigration`。真实同签名升级已在 API24/API37 验证并保留既有学习记录。

历史 P4-03 内容基线：P4-03A–F 已冻结 Ch1–Ch16 的离线课程作者源与题目。Android runtime 内置 Full Course `hello-agents-full-v3.0.json`：16 章、78 节、176 知识点、369 题。旧 Ch1 V1.1 asset 保留用于真实升级回归；`packageId` 与 `course.id` 均未变。P4-03F 内容批次当时使用数据库 v7，后续 P4-04B 升级到 v8；P5-01 无 Migration、Entity 或 Mastery / Review / Practice / Reading / Chapter Test 算法变更。生产与门禁见 [content-pipeline.md](content-pipeline.md)，最终验证见 Batch F（归档于私有仓：evidence/p4-03/f/README.md）。

## V1.2 开发链与接受身份（2026-10-19）

**正式发布链为 `v1.1.1 / code6 / DB9`；V1.2 开发链为 Room v10、Question 2.0、Content 2.0、Mastery v2。F/G/H 均 ACCEPTED / CLOSED，V1.2 尚未公开发布。** P6-02I-01 规格已由负责人确认 APPROVED / FROZEN v1.0；I-02 受控实施将构建配置调整为 `versionName = "1.2.0"` / `versionCode = 7`。当前签名候选Source `6e23fe850db547b12d92f4207bf7d55640fb02ab`、APK `6da73abea4dd9a47bdb20be7221236a5a33195d9922854cfc2efb5043bb4148b` 已完成授权的B/C：B按N05本地化误报独立裁决接受，SC-08原162 PASS / 1 FAIL / 0 BLOCKED不变；C四格签名安装/升级、数据保全、Mastery、功能视觉和有限稳定性观察完成，**PENDING INDEPENDENT RELEASE GO-NO-GO**。见B/C报告（归档于私有仓：evidence/p6-02i/c-four-square-20261019/README.md）；[生产静态工具契约](production-rc-contract.md)继续适用，不把unsigned或C实施完成当作正式发布GO。

| 阶段 | 接受身份与入口 |
| --- | --- |
| F | Source `21402347561457b028ba030dec05e39943df82b8`；Closeout `660c4e075ec3002bfe2681c13fccb1952dadeae5`；F Closeout（归档于私有仓：evidence/p6-02f-closeout/README.md） |
| G | Source `fd5c7a53fc65275ef4fe85986c18fe74329b19c2`；Evidence `93ffa7cb35001f2a457f758efc97e1edb0194ff2`；Closeout `652df567627a06965cbfaf4654f92e8aeba27034`；G Closeout（归档于私有仓：evidence/p6-02g/accepted-closeout-20261015/README.md） |
| H | Source `556a36fab580c6458943d7c23f476a441f418af9`；Evidence `10fe7dd8ff9ce6b0d84b31c01fb1bcdcbb4b8cc5`；Closeout `2c5da763b693cd39469c94dc34a72aad9437e3bc`；H Closeout（归档于私有仓：evidence/p6-02h/Accepted_Closeout_20261018.md） |

G 最终内容版本为 `3.0+5caceca4e4c9.p6-02g-final2-closure1`，canonical SHA256 `66ee8fcc0a12cdc1a30af2f1917c4530c3067d1a86de9511dc895d905eb7af76`；16 章、78 节、176 KP、176 Card、2424 blocks、369 题。Room v10 使用显式 `MIGRATION_9_10`，稳定 `assessmentKey`、完整会话/答案 snapshot、Review lineage 与 Mastery v2 契约见 F0A（归档于私有仓：evidence/p6-02f0a/README.md）。原 G v1.0 冻结规格与批准的 v1.1 修订（归档于私有仓：evidence/p6-02g/frozen-spec/AgentGym_V1.2_P6-02G_Development_and_Acceptance_Specification_v1.1.md）均保留，规格来源边界见 G 入口（归档于私有仓：tasks/p6-02g/index.md）。

H 双 API 各完整执行 416 项，最终 App 实际结果均为 **394 PASS / 22 FAIL / 0 ERROR / 0 SKIP**；394 项适用方法通过，22 项历史前置 FAIL 按负责人已批准的双账本（归档于私有仓：evidence/p6-02h/final-one-repair/historical-22-double-ledger.json）独立采用历史阶段 PASS，不回填最终 App。JVM 206/206、Build/Lint 等采用 H Closeout 明示的既有证据和继承范围。本次合并只做静态身份与文档检查，未重跑 H、构建、Lint 或 JVM；上文发布 CI 和下文历史测试记录仅适用于各自原 SHA，不能记成本次新 PASS。

I 阶段本轮使用冻结签名包完成C四格；H debug/迁移证据未用于替代该执行。card仅按批准的0→0结构例外采用，非零card保全仍未验证；正式发布GO-NO-GO另待独立裁决。普通 Android CI 的既有打包步骤属于 CI 验证与临时 artifact，不构成 I 启动或正式发布。[当前状态](status.md)区分 2026-10-18 关闭身份与 2026-10-10 审计快照；下文保留既有环境、命令与历史阶段记录。


</details>

## 环境搭建

1. 安装 Android Studio（最新稳定版）。
2. 安装 JDK 17（Android Studio 内置 JBR 亦可）。
3. 通过 SDK Manager 安装：
   - Android SDK Platform 37（`platforms;android-37`）
   - Android SDK Build-Tools 37
   - 如需跑仪器化测试：任一 API 24 及以上模拟器镜像或真机
4. 克隆仓库后，Android Studio 会自动生成 `local.properties`（含本机 SDK 路径）。
   > `local.properties` 不得提交到版本库（已在 `.gitignore`）。

### Windows 中文路径注意事项（重要）

本项目默认位于一个含非 ASCII 字符的 Windows 目录（例如 `D:\项目\...` 这类用户自定义中文路径）。已知问题：

- JDK 17 的 JVM 启动器在 Windows 上按系统 ANSI 代码页（GBK）解码测试任务用 `@argfile` 传入的 classpath，中文路径会被解码成乱码，导致 `testDebugUnitTest` / `connectedDebugAndroidTest` 报 `ClassNotFoundException`（无堆栈）。
- **P1-04 实测结论**：NTFS junction（`D:\AgentGym` / `C:\AgentGymP104`）**不可用** —— Gradle 会 `getCanonicalFile` 解析回真实中文路径，argfile 依旧损坏；换 JDK 21（Android Studio JBR）对中文路径同样无效（问题在 argfile 解码，与 JDK 版本无关）。
- **纯 ASCII 工作路径**：建议将仓库克隆在纯 ASCII 路径（例如 `C:\dev\AgentGym`）执行 Gradle 测试 / Lint / connected 任务，避免中文路径触发 JDK argfile 解码异常。
- 若 Windows 上 Gradle 报 `Unable to establish loopback connection`，可在**当前命令进程**中把 `TEMP` 和 `TMP` 都设为已创建的纯 ASCII 临时目录后重试，不要改写系统级环境变量。

## Build（构建）

当前 v1.4.1 内容门禁与历史契约分开执行（完整步骤见 `.github/workflows/android-ci.yml` 和[CI 内容契约](ci-content-contract.md)）：

```bash
python scripts/verify-current-content.py --out build/content/beginner-full-v1.0.json
python scripts/verify-historical-final2.py --out build/content/historical-final2.json
python -m unittest discover -s scripts/tests -v
```

第一项重建当前初学者课程并检查课程/路径/术语的完整 JSON、原字节和身份；第二项检查 v1.2 Final2 冻结身份，不能互换。下列 P4-02 门禁保留为 Ch1 Golden 与历史来源验证，不是当前 352 题课程的单独验收：

```bash
python -m unittest discover -s tools/content_pipeline/tests
python tools/content_pipeline/pipeline.py lint --manifest content-src/hello-agents/manifest.json
python tools/content_pipeline/pipeline.py build --manifest content-src/hello-agents/manifest.json --out build/content/hello-agents.json
python tools/content_pipeline/pipeline.py verify --manifest content-src/hello-agents/manifest.json --asset app/src/main/assets/content/hello-agents/hello-agents-ch01-v1.1.json
python tools/content_pipeline/pipeline.py verify-source --manifest content-src/hello-agents/manifest.json --source-root <pinned-local-hello-agents-checkout>
python tools/content_pipeline/pipeline.py report --manifest content-src/hello-agents/manifest.json --out docs/evidence/p4-02/content-report.md
```

Android 验证矩阵：`clean`、`testDebugUnitTest`、`lintDebug`、`assembleDebug`、`assembleDebugAndroidTest`、API24 与 API37 分别全量 `connectedDebugAndroidTest`、`lintRelease`、`assembleRelease`。保留每台设备真实 XML，并检查 `tests > 0`、`failures=errors=0`。

```bash
./gradlew clean
./gradlew assembleDebug          # debug APK（设备验收使用）
./gradlew assembleRelease        # 无 production signing env 时输出 release unsigned APK；env 完整时输出 production-signed app-release.apk
./gradlew lintRelease            # release lint（0 error）
./gradlew assembleDebugAndroidTest
```

产物：`app/build/outputs/apk/debug/app-debug.apk`、`app/build/outputs/apk/release/app-release-unsigned.apk`（无 signing env）或 `app-release.apk`（production signing env 完整）。
RC/final 发布包（重命名 + SHA-256 + metadata）：`dist/`（由 `scripts/package-rc.ps1` 生成，跨平台）；production 正式包由 `scripts/package-production-release.ps1` 打包（只接受 Gradle 已签名的 `app-release.apk`）。旧 `scripts/package-beta.ps1` 保留为 Beta 历史工具。

其他常用任务：

```bash
./gradlew clean          # 清理构建产物
./gradlew build          # 完整构建
```

> 注意：若修改 `app/src/main` 后 APK 未刷新（`app-debug.apk` 时间戳不变），先删除该 APK 再重新 `assembleDebug`（个别 Windows 环境下 Gradle 的 up-to-date 判定可能异常）。

## Test（测试）

```bash
# JVM 单元测试（Parser / Validator / Canonical SHA / Theme / DataStore / StudySessionTracker(FakeClock)
#   / PracticeJudger / OptionShuffler / QuestionEntityMapper / CheckpointQuestionAssembler / StringListCodec）
./gradlew testDebugUnitTest

# Lint
./gradlew lintDebug

# 仪器化 UI / 数据层测试（需要已启动的模拟器/真机，且已安装目标 APK 的 debug 变体）
./gradlew connectedDebugAndroidTest
```

测试报告输出：`app/build/reports/tests/`、`app/build/reports/androidTests/`。

### 仪器化测试清单（P1-04 基线 + P2-01 + P2-02 + P2-03 + P3-01 + P4-01 + P4-03 + P4-04 + P5-01B2B）

以下为历史阶段测试设计清单，表内旧版本、DB、题数与测试断言不代表 v1.4.1 当前实现或本轮已执行结果。当前测试应以实际源码及原生结果为准；v1.4.1 已执行范围见 Release Notes，签名全量回归仍待执行。

| 类 | 覆盖 |
| --- | --- |
| `AppNavigationTest` | 默认首页 / 5 Tab / 知识地图返回 / 重复点击不压栈 |
| `HomeUiTest` | 学习目标优先级、已完成阅读后的练习入口、复习和统计聚合、首页导航 |
| `P301EvidenceUiTest` | API 37 真实页面截图、Light / Dark 切换、1.3 倍字体与关键操作可见性 |
| `LearnScreenUiTest` | 学习页展示真实课程目录（来自 Room）/ 滚动到末节 / 知识地图导航 |
| `OfflineBootstrapInstrumentedTest` | 清空数据后仍能离线导入渲染课程 / 离线阅读并完成知识点 |
| `MigrationTest` | v1 TEMP INFRA → v9：完整迁移链（1→2→3→4→5→6→7→8→9）、内容和用户表结构、P5-02B 三张 learning-tools 表无 Content FK |
| `Migration23Test` | v2 内容 schema → v9：内容与已有用户数据保留 |
| `ContentImporterInstrumentedTest` | 首导精确基线 / 幂等 / 伪造 hash / UnsupportedSchema / 坏包回滚 / 新版本原子替换 / 顺序 |
| `ProgressRepositoryInstrumentedTest` | Progress 状态机全清单（首 start / firstStartedAt 不重置 / 位置读写 / completeCard 幂等 / COMPLETED+completedAt+completedContentVersion / 不降级 / 0→1 / DB 关重开） |
| `ContentUpdateProtectionTest` | 课程更新保护（关键回归）：同 Course 新 contentVersion 导入后三张用户表保留、COMPLETED 不变；失败不得交付 |
| `KnowledgePointReaderUiTest` | Reader 六类 Block + SourceRef / 显式完成 0→1/8 12.5% / activity recreate / 阅读位置恢复 / 知识地图无回归 / 完成→开始随堂练习入口 |
| `QuestionRepositoryTest` | 8 KP → 11 题 checkpoint 映射与顺序（learning_card + card_checkpoint_question）、reviewed 过滤、Question 字段完整性 |
| `PracticeRepositoryTest` | Session 创建 / 恢复未完成 / 单事务提交 / 完成 / AlreadyAnswered 双保险 / 非法选项拒绝 / Session 恢复 / Option 顺序稳定 |
| `PracticeContentUpdateProtectionTest` | Question 内容更新与删除后 UserAnswer / PracticeSession 保留且快照不变（无 CASCADE） |
| `PracticeUiTest` | Reader→练习→答错解析→重学→Back 恢复原解析 / 多选 a+b 错、a+b+c 对 / 情景题 scenarioContext / 判断题 / Practice Tab 历史与继续 / Activity recreate 后会话与解析保留 |
| `Migration45Test` | 真实 v4 数据升级 v9；内容、阅读与练习用户数据保留；`reviewScheduleId` 旧行 null |
| `Migration34Test` | v3 → v9 全迁移链；已有用户状态保留 |
| `ReviewRepositoryTest` | FakeClock 调度全链、去重、事务回滚、会话创建/恢复、答案快照与 Practice 正确率隔离 |
| `ReviewContentUpdateProtectionTest` | 内容更新、题目删除及恢复后 ReviewSchedule 和用户历史保留 |
| `ReviewUiTest` | 空状态、到期/即将到期、答对/答错解析、完整周期、会话恢复、导航与统计隔离，以及八种状态截图 |
| `Migration56Test` | v5 现有六张用户表零丢失、无 Content FK、历史回填与幂等 |
| `Migration67Test` / `Migration78Test` | v6→v7 章节测试表 / v7→v8 practice_session 重建（RANDOM_COURSE 泛化）；用户数据保留 |
| `Migration89Test` | v8→v9：真实 v8 DB（含 Content + 进度 + Practice v8 字段 + Review + Mastery + ChapterTest）迁移后旧数据零丢失、user_version=9、三张 learning-tools 表 schema/index 正确且行数=0、无 Content FK；fresh v9 DB 空表证据 |
| `LearningToolsRepositoryTest` | 收藏 / 笔记 / 高亮完整契约：snapshot 冻结、幂等（createdAt 保留）、updatedAt DESC 排序、blank 笔记拒绝且不覆盖、删除幂等、counts 响应、缺失锚点拒绝创建、FakeClock 时间语义 |
| `ContentBlockSnapshotFormatterTest` | snapshot formatter 六类 block（paragraph/bullet/numbered/callout/code/table）+ malformed JSON 降级 + UNKNOWN 兜底，永不 throw |
| `LearningToolsContentUpdateProtectionTest` | 课程更新保护：同锚点新 contentVersion 后三表保留、快照不被覆写、availability=true；锚点删除后三表保留、availability 自动重算为 false、历史收藏/笔记/高亮仍可编辑与删除 |
| `LearningToolsUiTest` | P5-02D：24 项覆盖 Profile 入口、总览计数、收藏/笔记/高亮管理、历史项导航门禁、逐级 Back、总览及三类列表 Activity recreate、Dark 与 fontScale 1.3 |
| `MasteryIntegrationTest` | 阅读/答题/复习同事务计分、回滚、跨日、回填和内容更新保护 |
| `LearningInsightsRepositoryTest` / `LearningInsightsUiTest` | 学习统计聚合口径（CHECKPOINT / REVIEW 隔离）、知识地图导航 |
| `HomeUiTest` / `AppNavigationTest` / `LearnScreenUiTest` | 首页 Dashboard、5 Tab、学习目录（见上） |
| `ReleaseConfigInstrumentedTest` | Production 发布契约：applicationId / versionName 1.1.1 / versionCode 6 / FLAG_ALLOW_BACKUP 未启用 / 无 INTERNET 权限 / 仅 Launcher Activity exported |
| `AboutUiTest` | Profile → About → Back；版本 1.1.1 / 内容 / 本地数据 / Attribution / License；Light / Dark / fontScale 1.3 |
| `BetaCriticalPathUiTest` | Fresh Install + Offline 启动 → 内容导入 → Home learningTarget → Reader → 显式完成 → 状态更新 → CHECKPOINT → 提交 → 解析 → due Review → REVIEW 会话 → Profile 统计 → 重启数据保留；`dataSurvivesAppRestartAndThemeStaysPersistent` 同时作为 Beta→RC 升级验收的代表性用户数据种子（P3-02 / P5-01A） |

Runner 已配置 `clearPackageData=perTest`：每个仪器化测试从清空安装开始。**设备矩阵**：API 24 与 API 37 双设备全量执行（`connectedDebugAndroidTest` 会自动跑所有在线设备）。

在本机测试 AVD 上，旧 APK 有时导致 `INSTALL_FAILED_ALREADY_EXISTS`，此时 Gradle 可能仍显示 `BUILD SUCCESSFUL`，但实际上没有运行测试。应检查 `app/build/outputs/androidTest-results/connected/debug/TEST-*.xml` 中 `tests` 大于 0；遇到该安装冲突时，先在对应模拟器上对 `com.jason.agentgym` 和 `com.jason.agentgym.test` 执行 `adb shell pm uninstall --user 0`，再重新运行。P2-01 验证记录见[复习开发说明](review.md)和页面截图（归档于私有仓：evidence/p2-01/README.md）。

本机 API 24 旧系统镜像曾在启动 SystemUI 时触发 `goldfish_dma_mmap` 内核崩溃，表现为 adb 已连接但系统属性读取超时、Gradle 提示 `Unknown API Level`。使用模拟器启动参数 `-no-snapshot-load -feature -GLDirectMem -feature -Vulkan` 后可正常启动；应再确认 `adb shell getprop sys.boot_completed` 为 `1`，以及测试 XML 中有实际用例数。该参数仅用于本机测试模拟器，不修改项目 CI。

## Lint

```bash
./gradlew lintDebug
```

结果：`app/build/reports/lint-results-debug.html`。P1-03 要求 lint 无阻断错误（error 级别为 0）。

## 学习进度开发约定（P1-03 新增）

1. **时间一律 epochMillis**：任何学习数据时间字段都是 `Long epochMillis`，禁止混用 String ISO / LocalDateTime。业务代码禁止直接 `System.currentTimeMillis()`，一律注入 `TimeProvider`（测试用 `FakeClock`）。
2. **状态机纪律**：`NOT_STARTED`（无记录）/ `IN_PROGRESS` / `COMPLETED`。COMPLETED 永不降级；只有用户显式点击「完成本知识点」才写 COMPLETED，禁止滚动到底自动完成。
3. **用户数据与内容隔离**：用户表（user_knowledge_progress / user_card_progress / study_session）**禁止** Content FK 与 ON DELETE CASCADE；只保存稳定 `knowledgePointId` / `cardId` 逻辑引用。内容更新（DELETE + INSERT 同 ID）后用户数据必须保留（跑 `ContentUpdateProtectionTest` 验证）。
4. **阅读位置**：只持久化 `currentCardId` + `currentBlockIndex`；不做像素级恢复、不存 LazyListState；位置失效安全回退到首卡首块。
5. **StudySession**：只计前台时长；onPause 结算 + lastResumedAt=null，onResume 恢复；endedAt==null 的 open session 在启动时直接关闭，绝不把后台/进程死亡时间补进 duration。
6. **版本升级**：涉及新表 → 写显式 `MIGRATION_2_3` + Migration Test；**禁止** destructive migration。
7. **Reader UI**：单一 UI State（Loading/Ready/Error）；UI 不直接访问 DAO、不直接读 assets；六类 ContentBlock（paragraph / bullet_list / numbered_list / callout / code / table）+ 未知 style 兜底，code/table 横向滚动禁止压列。

## 内容包开发约定（P1-02 保留）

1. **Schema 契约**：V1.0 用于旧包兼容；当前生产契约是 `docs/content-schema/AgentGym_ContentPackage_Schema_V1.1.json`。内容格式改动须同步评估 DTO、Mapper、Validator 与 Migration 影响。
2. **内置内容包**：当前 Full Course asset 在 `app/src/main/assets/content/hello-agents/hello-agents-full-v3.0.json`；旧 Ch1 V1.1 asset 留作升级回归。作者源在 `content-src/hello-agents/`，替换流程见 [内容生产流水线](content-pipeline.md) 和 [导入说明](content-import.md)。
3. **Strict Parse**：DTO 必须与 Schema 一一对应；新字段 → 同步更新 DTO + Mapper + Validator + 测试。
4. **稳定 ID**：ContentBlock / SourceRef 使用确定性 ID（`{parentId}.block.{000}` / `{ownerType}.{ownerId}.source.{000}`），**禁止随机 UUID**；学习记录未来依赖这些 ID 的稳定性。
5. **顺序**：数组顺序对象一律在导入时生成 `orderIndex`；所有 UI 查询显式 `ORDER BY orderIndex`。
6. **迁移纪律**：数据库版本升级必须写显式 `Migration` + Migration Test；**禁止** `fallbackToDestructiveMigration`。
7. **完整性**：任何内容包导入前必须通过 Canonical SHA-256 校验；Integrity 不匹配 → 整包拒绝。

## 练习开发约定（P1-04 新增）

1. **判题纪律**：正确性判断统一基于 optionId 集合（`selected.toSet() == correct.toSet()`）；禁止按 A/B/C/D 位置判断；多选精确集合，不做部分得分。
2. **题序固化**：Session 创建时 `questionIdsJson` 固化；任何重建路径（recomposition / recreate / restart）不得重新生成题序。
3. **历史快照**：UserAnswer 必须保存 `selectedOptionIdsJson + correctOptionIdsJson + questionVersion + contentVersion`；这些 JSON 一律经 `StringListCodec` 编解码，禁止 UI 手拼 JSON。
4. **用户数据保护**：`practice_session` / `user_answer` 禁止 Content FK 与 CASCADE；Question 内容更新 / 删除后历史必须保留（跑 `PracticeContentUpdateProtectionTest` 验证）。
5. **防重复提交**：UI disabled + Repository 预查 + DB `UNIQUE(sessionId, questionId)` 三层；Repository 层必须有防御，不能只靠 UI。
6. **提交事务**：UserAnswer INSERT 与 Session 推进必须在同一个 `withWriteTransaction`。
7. **Option 顺序**：`shuffleOptions=false` 保 orderIndex；`true` 用 `stableHash(sessionId:questionId)` 确定性打乱；同 Session 内跨重启稳定。
8. **Relearn**：答错 → 「重新学习该知识点」是 **push** Reader（禁止 replace）；Back 后必须回到原 Practice 解析上下文。
9. **阅读与答题分离**：阅读完成 ≠ 答题正确 ≠ mastery；ReviewSchedule 由 P2-01 引入，章节综合测试由 P4-01 独立实现；随机练习见 [P4-04B](random-practice.md)，AI 出题与云同步仍未实现。
10. **版本升级**：涉及新表 → 显式 `MIGRATION_3_4` + Migration Test；禁止 destructive migration。

## 复习开发约定（P2-01）

固定 1/3/7/30 天调度、v4→v5 迁移、同事务提交、复习会话恢复、内容更新保护及“完成周期不等于掌握”的规则见 [复习开发说明](review.md)。Review 与 CHECKPOINT 共用 `UserAnswer`；普通练习的“继续”和正确率查询必须筛选 `mode = CHECKPOINT`。Review 页面经 ViewModel/Repository 取数据，题目不可用时保留任务并禁用入口。

## 掌握度开发约定（P2-02）

算法 v1、v5→v6 迁移、历史答案保护、同事务更新及缺失记录回填见 [掌握度说明](mastery.md)。后续 UI 只能通过 `MasteryRepository` 读取掌握度。

## 知识地图与学习统计（P2-03）

查询、分段、当前 Content 过滤与展示口径见 [知识地图与学习统计](learning-insights.md)。P2-03 阶段为 DB v6（当前整体已到 v9）；地图和 Profile 仅读取已持久化数据。新增 `LearningInsightsRepositoryTest` 与 `LearningInsightsUiTest` 覆盖聚合、内容过滤和导航。

## 开发约定

1. **范围纪律**：P4-01 的 Ch1 Chapter Test 已完成；P4-02 建立 Ch1 Golden 内容生产流水线，P4-03A/B 分别扩展 Ch2–Ch4 和 Ch5–Ch7 作者源，尚未切换 APK 内置资源。两批次均未改变 MasteryCalculator、ReviewScheduler、CHECKPOINT·REVIEW 统计、Reading Progress、StudySession、Practice 判题或 Chapter Test scoring；`applicationId` 保持 `com.jason.agentgym`。详见 [章节综合测试说明](chapter-test.md)。
2. **版本纪律**：依赖版本一律改 `gradle/libs.versions.toml`；只用 stable；确需调整版本必须说明原因。当前正式版本号 `versionCode = 6` / `versionName = 1.1.1`，About、APK 名称、Release Notes、验收报告必须一致；`v1.1.1` annotated Tag 指向 production source commit `45e362f95d2b79e3fde7e1b819e9acfd25500ad6`，GitHub Release 已正式发布；v1.0.0 与 v1.1.0 的 Tag、Release 及资产保持冻结，应用商店上传须另行授权。
3. **隐私纪律**：`android:allowBackup="false"`；不新增 `backup_rules.xml` / `data_extraction_rules.xml`；Manifest 不声明 `android.permission.INTERNET`；不新增 Analytics / Crash Reporting / Ads / Push / Remote Config / AI SDK / Retrofit / OkHttp 等网络 SDK；SourceRef GitHub 链接一律走系统浏览器 / external Intent。
4. **包纪律**：新代码按 `core/*` / `data/*` / `domain/*` / `feature/*` 分层落位；不建空目录 / 空 Repository / 空 UseCase。
5. **UI 纪律**：颜色、间距、字号用 `core/ui/theme/` 的 Token；组件复用优先放 `core/ui/components/`。
6. **导航纪律**：路由必须 `@Serializable` 且实现 `NavKey`；新增页面先问「是 Tab 还是二级页」；Reader 是 Learn 的二级页，About 是 Profile 的二级页。
7. **持久化纪律**：UI 不直接碰 DataStore / Room / assets JSON；一律经 ViewModel → Repository；JSON 反序列化只在 Repository 层。
8. **提交纪律**：不提交 `local.properties`、密钥、Token、APK、个人绝对路径与临时日志；`dist/` 加入 `.gitignore`。
9. **验证纪律**：交付前必须完整执行并汇报 `clean` / `assembleDebug` / `testDebugUnitTest` / `lintDebug` / `assembleDebugAndroidTest` / `connectedDebugAndroidTest` / `lintRelease` / `assembleRelease`；设备验证按 API 24 与 API 37 分别执行；无网络 + 清 App 数据后仍可导入课程、阅读并保存进度；Force Stop / 重启后进度仍存在；P5-01A 需真实 `0.2.0-beta.1 → 1.0.0-rc.1` `adb install -r` 覆盖升级验证数据保留，P5-01B2A 需 RC debug → production `install -r` 签名不兼容（EXPECTED INCOMPATIBILITY）后再 fresh install；Evidence XML 中 `tests > 0` 才算真实执行，BUILD SUCCESSFUL 但 tests=0 视为失败。发布后远端资产必须再做 byte-for-byte（size + SHA-256）与 signature / metadata 核验（P5-01B2B）。

## P5-02E 搜索与 Reader 定位

架构为 Screen → SearchViewModel → LearningSearchRepository → ContentDao 的只读 ContentSearchRow projection / LearningToolsRepository Notes Flow；Screen 不接触 Entity。projection 按 courseId 限定，LEFT JOIN 保留没有 Block 的 Card；没有读 Question tables。ContentBlockSnapshotFormatter 统一生成六类正文可读文本，损坏的可选 JSON 安全降级。历史 Note 仅匹配 noteText，快照用于上下文展示，禁止导航。

SearchRoute 是有父页面的二级页，非 Tab、非 immersive；Learn 父页高亮 Learn，LearningTools 父页高亮 Profile。Reader anchor 优先级为有效 anchor → 对应 Block；无效非空 anchor → 顶部；null → 原 restoredPosition。定位与保存收集器在同一个 effect 中顺序执行，先定位、等待布局帧，再以定位后的视口为基准，后续位置变化才允许写进度。已有练习 / 重学 / 阅读完成语义不变。

新增 JVM SearchRepositoryTest（含 empty no-scan、Locale.ROOT、六类正文、排除范围、去重、排序、surrogate snippet）、SearchViewModelTest（空查询、旧请求取消、SavedStateHandle）及 InitialReaderTargetTest。新增真实 Room SearchCorpusIntegrationTest、SearchUiTest、ReaderAnchorUiTest，并扩展 LearningToolsUiTest 的精确 Block 断言与 AppNavigationTest。完整回归与真实 XML 见 P5-02E evidence（归档于私有仓：evidence/p5-02/e/README.md）。

## P5-02F 最终回归与功能验收

P5-02A–F 及总体、P5-03A / B / C / D1 / D2 / D3 / E 及 P5-03 overall 全部 ACCEPTED / CLOSED。P5-02F 与 P5-03E（归档于私有仓：evidence/p5-03/e/README.md） 历史证据保持原始验收记录；后续 v1.1.0 已正式发布并 ACCEPTED / CLOSED，见 [Release Notes 1.1.0](release-notes/1.1.0.md)。当前正式版为图标 patch release v1.1.1，见 [Release Notes 1.1.1](release-notes/1.1.1.md)。

最终源码 `150fbd2f6d25981192015d7513762e918d9da1f3`：仅补强 Note/Highlight 锚点无阅读进度写入与非零九表隔离测试，并修复 Search fontScale 测试对 Activity 重建的等待。产品代码、DB v9、显式 Migration 链、1.0.0/code4、内容与 v1.0.0 Tag/Release 未变。最终 `clean` 后禁用缓存执行 JVM/build/lint；JVM 151，API24/API37 unfiltered 各 281，零 failure/error/skip；classname+name set 零差异。

FontScale 测试应等待新的 Activity identity + RESUMED + 真实 configuration + route/layout，不能在旧 resources 已变化但 Activity 仍在销毁时再次 recreate。恢复 fontScale 后也等待新 Activity，防止污染下一用例。Force Stop 验证必须在创建数据后实际停止进程、确认 pid 空、Launcher 启动，verify 阶段只读取且不得 seed。真实运行收据、失败诊断、最终 XML 与验收矩阵见 P5-02F evidence（归档于私有仓：evidence/p5-02/f/README.md），后续视觉审计输入见 20 张视觉基线（归档于私有仓：evidence/p5-02/f/visual-baseline/README.md）。
