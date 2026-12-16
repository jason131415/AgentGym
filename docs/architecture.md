# AgentGym 架构说明（P3-02）

本文档描述至 P3-02（Beta 发布准备）的架构决策，并保留 P3-01（UI/UX 设计系统）、P2-03（知识地图与学习统计）、P2-02（掌握度）、P2-01（错题复习）、P1-04（随堂练习）、P1-03（学习阅读与进度）、P1-02（课程数据层）与 P1-01（工程基线）的历史决策。P3-02 为发布收口阶段：核心学习闭环业务冻结，只做版本、隐私、图标、About 与发布验证；数据库保持 v6，无新增 Migration / Entity。

## 1. Offline First（离线优先）

AgentGym 的核心产品假设：用户在无网络环境下仍可完整学习、练习与复习。因此：

- 不引入任何网络库（Retrofit / OkHttp / AI SDK 等全部延后）；
- 内置内容包作为 **app asset** 随 APK 发布，首次启动离线导入；
- 所有本地持久化走 DataStore（偏好）与 Room3（业务内容）；
- 在线内容同步 / 后台下载是**后续任务**，当前阶段不实现。

## 2. 为什么是单 module

P1 阶段只有 app 一个 Gradle module，理由：

1. 业务边界尚未经过真实需求验证，过早拆 module 只会制造昂贵的重构成本；
2. 单 module 下用 **package 分层** 表达职责边界，成本低、可演进；
3. 只有当出现明确的独立编译/复用/团队边界需求时，才拆 feature module。

## 3. Package 分层（P1-04）

```
com.jason.agentgym
├─ AgentGymApp.kt          # Hilt 根 + WorkManager Configuration.Provider
├─ MainActivity.kt         # 只承载 Compose Root
├─ core
│  ├─ navigation           # 路由定义 + AgentGymRoot（导航壳）
│  ├─ ui
│  │  ├─ theme             # Color / Theme / Type / Shape / Dimens / ThemeViewModel
│  │  └─ components        # 底部导航栏、自绘图标、共享占位组件
│  ├─ database             # 内容表（15 Entity）+ 用户学习表（3 Entity）+ 练习表（2 Entity）+ 复习表（1 Entity）+ Migration + Hilt Module
│  ├─ time                 # TimeProvider（可注入时钟）+ TimeModule（Hilt @Singleton）
│  └─ datastore            # ThemeMode + ThemePreferencesRepository + Hilt Module
├─ data
│  ├─ content
│  │  ├─ dto               # P0-03 契约的 Strict DTO（无默认值、必需字段非空）
│  │  ├─ parser            # ContentPackageParser + CanonicalSha256
│  │  ├─ validator         # ContentValidationError + ContentPackageValidator
│  │  ├─ importer          # ContentImportResult + ContentPackageMapper + ContentImporter
│  │  ├─ dao               # ContentDao（Room3，全部查询显式 ORDER BY orderIndex；P1-04 新增 checkpoint 顺序查询）
│  │  └─ util              # StringListCodec（questionIdsJson / selectedOptionIdsJson / correctOptionIdsJson 保序编解码）
│  ├─ progress
│  │  ├─ dao               # LearningProgressDao（三张用户表 DAO + 事务查询）
│  │  └─ session           # StudySessionStore + RoomStudySessionStore + StudySessionTracker（纯 Kotlin）
│  ├─ practice
│  │  ├─ dao               # PracticeDao（practice_session / user_answer + AnswerStatsRow）
│  │  └─ mapper            # QuestionEntityMapper + CheckpointQuestionAssembler（reviewed 过滤）
│  ├─ mastery
│  │  ├─ dao               # MasteryDao（user_mastery 读写）
│  │  └─ MasteryUpdater    # 阅读/答题/复习同事务计分 + 缺失回填（P2-02）
│  ├─ review/dao           # ReviewDao（待复习、即将复习、完成数）
│  └─ repository           # ContentRepositoryImpl + LearningProgressRepositoryImpl + QuestionRepositoryImpl
│                          # + PracticeRepositoryImpl + ReviewRepositoryImpl + MasteryRepositoryImpl
│                          # + LearningInsightsRepositoryImpl（P2-03 聚合）
├─ domain
│  ├─ model                # CourseSummary / ChapterOutline / SectionOutline / KnowledgePointSummary
│  │                       # + P1-03：KnowledgePointDetail / LearningCardDetail / ContentBlock / SourceRef
│  │                       # / KnowledgeProgress / ChapterReadingProgress / ReaderPosition / StudySessionSummary
│  │                       # + P1-04：PracticeQuestion / QuestionOption / QuestionSourceRef / QuestionType /
│  │                       # QuestionDifficulty / PracticeSession / UserAnswerRecord / PracticeSummary /
│  │                       # KnowledgePointPracticeSummary / PracticeJudger（纯集合判题）/ OptionShuffler（确定性打乱）
│  ├─ review               # ReviewScheduler（固定 1/3/7/30 天）+ ReviewDashboard / ReviewItem
│  └─ repository           # ContentRepository + LearningProgressRepository + QuestionRepository + PracticeRepository + ReviewRepository（接口）
└─ feature
   ├─ home / learn / practice / review / profile   # 5 个底部 Tab
   ├─ knowledgemap         # learn 的二级页（非 Tab）
   ├─ reader               # KnowledgePointReaderScreen + ViewModel（P1-03 阅读页；P1-04 增加练习入口）
   ├─ practice             # PracticeScreen + PracticeSessionScreen + ViewModel（一题一屏；CHECKPOINT/REVIEW 复用）
   └─ review               # ReviewScreen + ViewModel（待复习、即将复习、完成周期）
   └─ profile/about        # AboutScreen（P3-02 Profile 二级页：版本 / 隐私 / Attribution）
```

**分层原则**：Compose UI 只消费 `domain/model` + `domain/repository`，绝不直接读 assets JSON，也不直接把 Room Entity 暴露给 UI；`data/*` 是唯一的「数据库 + 文件」访问层。JSON 反序列化（itemsJson / headersJson / rowsJson / headingPathJson）只发生在 Repository 层。

## 4. 依赖注入（Hilt）

- `AgentGymApp` 标注 `@HiltAndroidApp`，是组件图根节点；
- 本阶段提供的绑定：
  - `DataStore<Preferences>`（`DataStoreModule`）
  - `AppDatabase`（`DatabaseModule`，v6 + MIGRATION_1_2 + MIGRATION_2_3 + MIGRATION_3_4 + MIGRATION_4_5 + MIGRATION_5_6）
  - `ContentDao` / `LearningProgressDao` / `PracticeDao` / `ReviewDao` / `MasteryDao`（`DatabaseModule`）
  - `ContentImporter`（`DatabaseModule`）
  - `ContentRepositoryImpl` → `ContentRepository`（`DatabaseModule`，`@Singleton`）
  - `LearningProgressRepositoryImpl` → `LearningProgressRepository`（`DatabaseModule`，`@Singleton`）
  - `QuestionRepositoryImpl` → `QuestionRepository`（`DatabaseModule`，`@Singleton`）
  - `PracticeRepositoryImpl` → `PracticeRepository`（`DatabaseModule`，`@Singleton`）
  - `ReviewRepositoryImpl` → `ReviewRepository`（`DatabaseModule`，`@Singleton`）
  - `MasteryRepositoryImpl` → `MasteryRepository`（`DatabaseModule`，`@Singleton`）
  - `LearningInsightsRepositoryImpl` → `LearningInsightsRepository`（`DatabaseModule`，`@Singleton`）
  - `MasteryUpdater`（`DatabaseModule`，`@Singleton`）
  - `TimeProvider`（`TimeModule`，`SystemTimeProvider`，`@Singleton`）
  - `RoomStudySessionStore` → `StudySessionStore`
  - `ThemePreferencesRepository`
  - `ThemeViewModel` / `HomeViewModel` / `LearnViewModel` / `KnowledgePointReaderViewModel` / `PracticeViewModel` / `PracticeSessionViewModel` / `ReviewViewModel` / `ProfileViewModel`（`@HiltViewModel`）
- 不创建空的 Repository / Service / UseCase / Manager。

## 5. Navigation 架构

- 技术：**Navigation3**（`androidx.navigation3:navigation3-runtime` + `-ui`），type-safe route：
  - 路由是 `@Serializable` 且实现 `NavKey` 的 `data object`（`core/navigation/AgentGymRoutes.kt`）；
  - 栈模型：单一 `NavBackStack<NavKey>`，由 `rememberNavBackStack` 管理。
- 层级：`AgentGymApp → MainActivity → AgentGymRoot → Scaffold → NavDisplay → Feature Screen`。
- 行为契约：
  - 默认进入 `HomeRoute`；
  - 5 个顶层 Tab 固定顺序 home / learn / practice / review / profile；
  - 点击当前 Tab = no-op（不重复压栈）；
  - 切换 Tab = 清空栈并压入目标根路由；
  - `KnowledgeMapRoute` 压栈于 `LearnRoute` 之上，系统返回键 / onBack 弹出；
  - **P1-03**：`KnowledgePointReaderRoute(knowledgePointId)` 压栈于 `LearnRoute` 之上；`Learn → 点击知识点 → Reader → Back → Learn`；Reader 无底部导航栏（二级阅读页）。
  - **P1-04**：`PracticeSessionRoute(sessionId)` 可从 Reader（开始随堂练习）或 Practice Tab（开始/继续）压栈，沉浸式二级页隐藏底部 5 Tab；「重新学习该知识点」把 `KnowledgePointReaderRoute` **push 到 Practice 之上**，Back 弹出 Reader 后回到**原 Practice 解析上下文**（`rememberSaveable viewedIndex` 保持，不重开练习、不丢答案、不跳题）。

## 6. DataStore 职责

- 唯一职责（至今）：持久化 `themeMode`（SYSTEM / LIGHT / DARK）。
- 明确不存：学习记录、课程内容、题目、masteryScore、错题。

## 7. Room3 内容数据层（P1-02 核心）

### 7.1 版本与 Migration

- `AppDatabase`：`version = 6`，`exportSchema = false`。
- v1（P1-01）：仅 TEMP INFRA 占位表 `temp_infra_meta`。
- v2（P1-02）：删除 `temp_infra_meta`，创建 15 张正式内容表（见下）。
- v3（P1-03）：新增 3 张用户学习数据表（见 7.5），内容表不动。
- v4（P1-04）：新增 2 张用户练习数据表 `practice_session` / `user_answer`（见 7.6），内容表与 P1-03 用户表不动。
- v5（P2-01）：新增用户表 `review_schedule`，给 `practice_session` 增加 nullable `reviewScheduleId`；内容和已有用户表数据不删除。
- v6（P2-02）：新增用户掌握度表 `user_mastery`（见 7.7），无 Content FK。
- `MIGRATION_1_2`（`core/database/Migrations.kt`）为显式 Migration：DROP 占位表 + 15 张 CREATE TABLE + 9 个 CREATE INDEX（与 @Entity 声明逐一镜像）。
- `MIGRATION_2_3`（同文件）为显式 Migration：纯 `CREATE TABLE` 3 张 + 2 个 CREATE INDEX；不动内容表。
- `MIGRATION_3_4`（同文件）为显式 Migration：纯 `CREATE TABLE` 2 张 + 3 个 CREATE INDEX（含 `UNIQUE(sessionId, questionId)`）；**不 DROP** 任何 P1-03 用户表或 Content 表。
- `MIGRATION_4_5`（同文件）显式创建 `review_schedule`、唯一 `(knowledgePointId, questionId)` 与 `(status, nextDueAt)` 索引，并用 `ALTER TABLE` 增加 `practice_session.reviewScheduleId`；`Migration45Test` 验证真实 v4 用户数据零丢失。
- `MIGRATION_5_6`（同文件）显式创建 `user_mastery`；`Migration56Test` 验证 v5 六张用户表零丢失、无 Content FK、历史回填与幂等。
- **禁止** `fallbackToDestructiveMigration`；Migration Test（`MigrationTest` v1→v6 + `Migration23Test` / `Migration34Test` / `Migration45Test` / `Migration56Test`）在真实旧版本库（含种子行 / 真实 P1-02 导入数据）上验证内容零丢失、P1-03 用户表保留、新表无 Content FK。

### 7.2 Entity（15 张表）

| Entity | 表名 | 关键字段 / 约束 |
| --- | --- | --- |
| ContentPackageEntity | content_package | packageId PK、schemaVersion、contentVersion、generatedAt、courseId、payloadSha256、importedAt |
| CourseEntity | course | id PK、packageId（FK→content_package，CASCADE）、title、language、sourceRepository、sourceBranch、license、attribution |
| ChapterEntity | chapter | id PK、courseId（FK→course，CASCADE）、orderIndex、title、summary |
| SectionEntity | section | id PK、chapterId（FK→chapter，CASCADE）、orderIndex、title |
| KnowledgePointEntity | knowledge_point | id PK、sectionId（FK→section，CASCADE）、orderIndex、title、summary、estimatedMinutes、difficulty |
| KnowledgePointPrerequisiteEntity | knowledge_point_prerequisite | PK(knowledgePointId, prerequisiteId)、双 FK→knowledge_point、orderIndex |
| KnowledgePointTagEntity | knowledge_point_tag | PK(knowledgePointId, tag)、FK→knowledge_point、orderIndex |
| LearningCardEntity | learning_card | id PK、knowledgePointId（FK→knowledge_point，CASCADE）、orderIndex、title |
| ContentBlockEntity | content_block | id PK（稳定 ID）、cardId（FK→learning_card，CASCADE）、orderIndex、type、text、itemsJson、language、code、assetId、caption、headersJson、rowsJson、style |
| CardCheckpointQuestionEntity | card_checkpoint_question | PK(cardId, questionId)、双 FK（learning_card / question）、orderIndex |
| QuestionEntity | question | id PK、type、difficulty、scenarioContext、stem、explanation、reviewStatus、reviewedBy、version、shuffleOptions、estimatedSeconds |
| QuestionOptionEntity | question_option | PK(questionId, optionId)、FK→question、orderIndex、text、isCorrect |
| QuestionKnowledgePointEntity | question_knowledge_point | PK(questionId, knowledgePointId)、双 FK（question / knowledge_point）、orderIndex |
| SourceRefEntity | source_ref | id PK（稳定 ID）、ownerType（knowledgePoint/question）、ownerId、orderIndex、repository、path、sourceSha、headingPathJson、lineStart、lineEnd、url、attribution、license（多态，无 FK，引用完整性由业务 Validator 保证） |
| AssetEntity | asset | id PK、type、path、sha256 |

外键列均带显式 `@Index`（迁移 SQL 同步 9 条 CREATE INDEX），避免 Room3 的未索引外键警告。

### 7.3 稳定 ID 与 orderIndex（P0-03 契约）

- ContentBlock / SourceRef 在 JSON 中**没有 id**：导入时生成**可重复稳定 ID**（禁止随机 UUID）：
  - ContentBlock：`{cardId}.block.{index 三位补零}`，如 `ha.ch01.s01.kp01.card01.block.000`
  - SourceRef：`{ownerType}.{ownerId}.source.{index 三位补零}`，如 `knowledgePoint.ha.ch01.s01.kp01.source.000`
- 数组顺序对象（KnowledgePoint / LearningCard / ContentBlock / QuestionOption / SourceRef / 各类 ref）在导入时按 JSON 数组位置生成 `orderIndex`；Chapter / Section 使用 JSON 显式 `order`。
- **所有 UI 查询显式 `ORDER BY orderIndex`**，不依赖 SQLite 默认返回顺序。

### 7.4 复杂字段

`items` / `headers` / `rows` / `headingPath` 用 kotlinx.serialization 编码为单列 JSON 字符串存储，本阶段不需要独立关系查询，不为此拆分低价值表。P1-03 起由 Repository 层反序列化为 Domain Object，UI 不解析 JSON。

### 7.5 用户学习数据表（P1-03，3 张）

| Entity | 表名 | 关键字段 / 约束 |
| --- | --- | --- |
| UserKnowledgeProgressEntity | user_knowledge_progress | knowledgePointId（String PK）、status（NOT_STARTED / IN_PROGRESS / COMPLETED）、firstStartedAt、lastStudiedAt、completedAt（nullable）、completedContentVersion（nullable）、currentCardId（nullable）、currentBlockIndex、updatedAt |
| UserCardProgressEntity | user_card_progress | cardId（String PK）、knowledgePointId、lastBlockIndex、completedAt（nullable）、updatedAt |
| StudySessionEntity | study_session | id（String PK，UUID）、knowledgePointId、cardId（nullable）、startedAt、lastResumedAt（nullable）、endedAt（nullable）、durationMillis、createdAt、updatedAt |

**生命周期隔离（最重要架构约束）**：

- 用户数据表**不持有任何 Content FK**，不依赖 Content Entity 的 ON DELETE CASCADE；
- 只保存稳定逻辑引用 `knowledgePointId` / `cardId`（普通 String 列）；
- 课程内容更新（DELETE + INSERT 相同稳定 ID）不会删除用户数据；
- 无固定 `userId`（V1 本地单用户；未来账号/云同步再做 Migration 增加 owner 维度）；
- 所有时间字段 `Long epochMillis`，经 `TimeProvider` 注入。

索引：`user_knowledge_progress` 加 `knowledgePointId` 查询索引；`study_session` 加 `knowledgePointId` 索引。

### 7.6 用户练习数据表（P1-04，2 张）

| Entity | 表名 | 关键字段 / 约束 |
| --- | --- | --- |
| PracticeSessionEntity | practice_session | id（String PK，UUID）、mode（CHECKPOINT）、knowledgePointId、cardId（nullable）、contentVersion、questionIdsJson（**创建时固化的题序**）、currentQuestionIndex、status（IN_PROGRESS / COMPLETED）、startedAt、completedAt（nullable）、updatedAt |
| UserAnswerEntity | user_answer | id（String PK，UUID）、sessionId、questionId、knowledgePointId、questionVersion（nullable）、contentVersion、selectedOptionIdsJson、correctOptionIdsJson、isCorrect、answeredAt；**UNIQUE 索引 (sessionId, questionId)** |

**历史快照（最重要设计）**：UserAnswer 保存 `selectedOptionIdsJson + correctOptionIdsJson + questionVersion + contentVersion` —— 未来 Question 内容更新（正确答案变化）或 Question 被删除时，历史答题记录仍能解释「用户当时面对的正确答案是什么」。

**用户数据保护延续 P1-03 原则**：两张练习表**不持有任何 Content FK、无 CASCADE**；只用稳定逻辑 ID 引用；课程更新 / Question 删除不会删除 UserAnswer（自动回归测试覆盖）。

索引：`user_answer` 加 `UNIQUE(sessionId, questionId)`（防重复提交的第二道防线）+ `knowledgePointId` 查询索引；`practice_session` 加 `knowledgePointId` 索引。

### 7.7 掌握度快照表（P2-02，1 张）

| Entity | 表名 | 关键字段 / 约束 |
| --- | --- | --- |
| UserMasteryEntity | user_mastery | knowledgePointId（String PK）、score / readingScore / assessmentScore / retentionScore、questionCountAtCalculation、algorithmVersion、contentVersionAtCalculation、lastEvidenceAt、calculatedAt |

- 同样**无 Content FK**：只保存稳定 `knowledgePointId` 逻辑引用，内容更新不级联删除掌握度。
- 算法 v1（`MasteryUpdater` + `MasteryCalculator`，整数运算）：阅读 0–20、当前 reviewed checkpoint 最近答题 0–40、复习保持 0–40；同事务更新，历史答案不重算；内置课程启动后只回填缺失记录。
- UI 只能通过 `MasteryRepository` 读取掌握度。

## 8. 内容包导入管线（P1-02 核心）

数据流（`ContentImporter.import`）：

```
Read bundled JSON (assets)
  → Strict deserialize（ContentPackageParser，ignoreUnknownKeys=false、必需字段无默认值）
  → Integrity validation（Canonical SHA-256 与 integrity.payloadSha256 比对）
  → Business validation（ContentPackageValidator）
  → DTO → Entity mapping（ContentPackageMapper，稳定 ID + orderIndex）
  → Room3 单事务写入（withWriteTransaction，原子）
  → ContentPackage 元数据行 + Ready
```

- **事务**：全部写入在同一 `withWriteTransaction` 内；任何一步失败整包回滚，数据库保持导入前状态（Course 写了一半 Chapter 没写完等半成品不可能出现）。
- **幂等**：`packageId + contentVersion + payloadSha256` 三者一致 → `AlreadyCurrent`，零写入；新 `contentVersion` → 同一事务内 `replaceCourse`（先删旧再插新），稳定内容 ID 不变。
- **失败类型**：`Imported` / `AlreadyCurrent` / `InvalidPackage(errors)` / `UnsupportedSchema` / `IntegrityMismatch(expected, actual)` / `MalformedPackage` / `StorageFailure` —— 失败类型可区分、错误可定位（如 `BrokenReference(questionId, knowledgePointId)`）。

Canonical SHA-256 算法、业务校验规则、迁移细节与固定验收统计见 [docs/content-import.md](content-import.md)。

## 9. Repository / Domain（最小 API）

- `domain/model`：`CourseSummary`、`ChapterOutline`（含 sections）、`SectionOutline`（含 knowledgePoints）、`KnowledgePointSummary`（title / summary / estimatedMinutes / difficulty）。
- P1-03 新增 `domain/model`：`KnowledgePointDetail`（KP 基本信息 + cards + sourceRefs，按 orderIndex 排序）、`LearningCardDetail`、`ContentBlock`（六类 + UNKNOWN 兜底）、`SourceRef`（headingPath / lineStart / lineEnd / attribution / license / url）、`KnowledgeProgress`、`ChapterReadingProgress`（percentLabel 如 "12.5%"）、`ReaderPosition`、`StudySessionSummary`。
- `domain/repository/ContentRepository`：
  - `suspend fun ensureBundledContent(): ContentImportResult`
  - `fun observeCourse(courseId: String): Flow<CourseSummary?>`
  - `fun observeChapters(courseId: String): Flow<List<ChapterOutline>>`
  - `fun observeKnowledgePointDetail(knowledgePointId: String): Flow<KnowledgePointDetail?>`（P1-03）
- `ContentRepositoryImpl`：读取 `assets/content/hello-agents/hello-agents-ch01-v1.0.json` → 调 importer；UI Flow 由各表 Flow 按 `ORDER BY orderIndex` 装配（`flatMapLatest` 组合章节→节→知识点）；`observeKnowledgePointDetail` 在 Repository 层解码 `itemsJson / headersJson / rowsJson / headingPathJson`。
- `domain/repository/LearningProgressRepository`（P1-03）：
  - `observeKnowledgeProgress(knowledgePointId): Flow<KnowledgeProgress>`
  - `observeChapterReadingProgress(chapterId): Flow<ChapterReadingProgress>`
  - `observeAllKnowledgeProgress(chapterId): Flow<Map<String, KnowledgeProgress>>`
  - `suspend startKnowledgePoint(knowledgePointId, contentVersion)`
  - `suspend saveReadingPosition(knowledgePointId, cardId, blockIndex)`
  - `suspend completeCard(knowledgePointId, cardId)`
  - `suspend completeKnowledgePoint(knowledgePointId, contentVersion)`
- `LearningProgressRepositoryImpl`：状态机实现（无行 = NOT_STARTED；首次 start → IN_PROGRESS 写 firstStartedAt；重复 start 只刷 lastStudiedAt；COMPLETED 永不降级；completeCard / completeKnowledgePoint 幂等保首 completedAt）；card + KP 一致性更新用 Room `withWriteTransaction`。
- `domain/repository/QuestionRepository`（P1-04）：
  - `suspend fun getCheckpointQuestions(knowledgePointId): List<PracticeQuestion>` —— 顺序严格来自 `learning_card.orderIndex + card_checkpoint_question.orderIndex` 的 join 查询，**不允许 ORDER BY questionId 或依赖 SQLite 默认顺序**；经 `CheckpointQuestionAssembler` 组装并过滤 `reviewStatus = reviewed`（draft / rejected / deprecated 永不进入练习）；
  - `suspend fun getQuestion(questionId): PracticeQuestion?`（同样 reviewed 过滤）；
  - `fun observeQuestionCountByKnowledgePoint(chapterId): Flow<Map<String, Int>>`（Practice Tab 题数）。
- `domain/repository/PracticeRepository`（P1-04）：
  - `suspend fun startOrResume(knowledgePointId): StartResult`（NoQuestions / Resumed / Started）—— 有 IN_PROGRESS 优先恢复，绝不自动重复建 Session；无题绝不建空 Session；
  - `fun observeSession(sessionId): Flow<PracticeSession?>` / `suspend getSession / getAnswersForSession`；
  - `suspend fun submitAnswer(sessionId, questionId, selectedOptionIds): SubmitResult` —— **单事务**（UserAnswer INSERT + Session 推进 + 最后一题置 COMPLETED）；Repository 层双重防重复（先查后插 + DB UNIQUE 兜底）；非法选项（不属于本题）拒绝；非当前题拒绝；
  - `fun observeKnowledgePointPracticeSummaries(chapterId): Flow<List<KnowledgePointPracticeSummary>>`（题数 / 已答 / 答对 / 是否有进行中 Session）。
- 判题与打乱（`domain/model`，纯函数）：
  - `PracticeJudger`：统一按 **optionId 集合** 判断 `selected == correct`；`selectionError(type, selection)` 给出提交门槛（single/true_false/scenario 恰好 1 个，multiple ≥ 1 即可提交，判题仍要求精确集合）；
  - `OptionShuffler`：`stableHash(sessionId + ":" + questionId)`（FNV-1a）作种子做确定性 Fisher-Yates；同 Session 内选项顺序在 首次打开 / Activity recreate / App restart 后完全一致；`shuffleOptions=false` 严格保持 `question_option.orderIndex`。
- **原则**：Compose 只消费 `domain/model` + `domain/repository`；UI 不判题、不解析 SourceRef JSON、不直接访问 DAO；UserAnswer 判题与正确性判断只发生在 Repository / Judger。

## 10. Bootstrap

- 不在 `MainActivity` 里做导入：`LearnViewModel` 在 `viewModelScope` 中调用 `ensureBundledContent()`；
- 状态机 `ContentBootstrapState`：`Loading`（导入中）→ `Ready` / `Error(message)`；
- 导入失败 App Shell 不崩溃，LearnScreen 显示「课程导入失败」+「重新导入」按钮（`retryImport`）。

## 11. 测试策略（至 P3-02）

| 层 | 内容 | 运行方式 |
| --- | --- | --- |
| JVM 单元测试 | 内容解析与校验、学习状态、四种题型判题、选项顺序、`ReviewSchedulerTest` 固定间隔与答错重置、MasteryCalculator、MasteryBandClassifier | `testDebugUnitTest` |
| 仪器化 数据层 | v1→v2→v3→v4→v5→v6 全链迁移、练习与复习 Repository 的事务/去重、内容更新保护、历史快照、统计隔离、Mastery 同事务计分 | API 24 / API 37 上运行 AndroidJUnitRunner |
| 仪器化 UI | 导航、Learn/Home/Profile、Reader、Practice 全流程、Review 全周期、Offline Bootstrap、Learning Insights、P301 截图、**About**、**BetaCriticalPath**、**ReleaseConfig** | API 24 / API 37 上运行 AndroidJUnitRunner |

Runner 配置 `testInstrumentationRunnerArguments["clearPackageData"] = "perTest"`：每个仪器化测试从清空安装开始，确定性覆盖首次导入路径。设备矩阵：API 24 + API 37 双设备全量执行（P3-02 证据见 `docs/evidence/p3-02/`，XML 中 `tests > 0` 才算真实执行）。

## 12. 版本管理

- 所有依赖版本集中在 `gradle/libs.versions.toml`（Version Catalog），**禁止**在多个 build.gradle.kts 中硬编码版本。
- P1-02 新增：`kotlinx-serialization-json` 1.9.0（stable）。
- P1-03 新增：androidTest 依赖 `room-compiler`（ksp 生成 androidTest 中的 DAO 实现）。
- 只允许 stable 版本；若因兼容问题调整版本，必须在任务报告中说明 原版本 / 调整后版本 / 原因 / 影响。

## 13. 历史演进

- P1-01 阶段 Room3 只有 TEMP INFRA 占位表（`temp_infra_meta`），用于验证 Room3 KSP 管线；**P1-02 已正式替换**，占位 Entity / DAO / 注释全部清除，仅保留在 Migration 历史中（`MIGRATION_1_2` 负责删除旧表）。
- P1-02 建立 15 张正式内容表、内容包导入管线（Strict Parse → Canonical SHA-256 → Business Validator → 原子事务）、LearnScreen 真实目录；版本升至 v2。
- P1-03 增加用户学习数据层（3 张用户表 + `MIGRATION_2_3`）、阅读器与进度状态机、StudySession、TimeProvider；明确用户数据与课程内容生命周期隔离。
- P1-04 增加练习数据层（`practice_session` / `user_answer` + `MIGRATION_3_4`，历史快照与无 Content FK 保护）、QuestionRepository / PracticeRepository、一题一屏四种题型与即时解析、答错重学上下文恢复、Session Resume 与确定性 Option Shuffle、Practice Tab 数据化；版本升至 v4。
- P2-01 增加 `review_schedule`、`MIGRATION_4_5`、ReviewScheduler 与 ReviewRepository；错题从普通练习进入固定 1/3/7/30 天复习周期，Review Tab 数据化并复用一题一屏解析；版本升至 v5。普通练习统计只计算 `CHECKPOINT`，内容更新不会删除复习状态。
- P2-02 增加 `user_mastery`、`MIGRATION_5_6` 与 Mastery 算法 v1：阅读 / 最近正确 / 复习保持分别计分，内容导入只补缺失快照；版本升至 v6。
- P2-03 增加功能版知识地图（章节 / 小节 / KP / 前置关系）与 Profile 学习统计；`LearningInsightsRepositoryImpl` 只读聚合。
- P3-01 统一 Compose 设计系统（Token 化主题、Home Dashboard、Light/Dark/System + 1.3 倍字体）；业务规则与 DB v6 不变。
- P3-02 Beta 收口：versionCode 2 / versionName 0.2.0-beta.1、`allowBackup=false`、无 INTERNET 权限、Adaptive Launcher Icon（API26+ adaptive / API24-25 fallback）、About 二级页、privacy / content-attribution 文档、release unsigned 构建与 SHA-256；业务冻结，不新增 Migration / Entity。
- P1-01 的离线优先、单 module、package 分层、Token 化主题、Navigation3 契约、提交纪律等决策延续至今。
