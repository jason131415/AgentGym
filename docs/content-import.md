# AgentGym 内容包导入说明（P1-02）

> 本分支 P6-02F0A 已升级到 Room v10：稳定 assessmentKey、完整会话/答案 snapshot、Mastery v2 和 Review lineage。当前契约与验证见 P6-02F0A（归档于私有仓：evidence/p6-02f0a/README.md）；下文保留历史阶段说明。

本文档记录 AgentGym 内容包（Content Package）的运行时导入机制。V1.0 Schema 保留作兼容契约；当前正式生产使用 `docs/content-schema/AgentGym_ContentPackage_Schema_V1.1.json`。作者源、审核和构建流程见 [内容生产流水线](content-pipeline.md)。

## 1. Content Package 数据流

```
assets/content/hello-agents/hello-agents-ch01-v1.1.json（流水线生成的内置包，随 APK 发布）
  │  ContentRepositoryImpl.ensureBundledContent() 读取文本
  ▼
ContentPackageParser.parse(raw)
  │  Strict deserialize：ignoreUnknownKeys=false；必需字段无默认值；缺字段/未知字段/非法 JSON 直接失败
  ▼
CanonicalSha256.of(jsonElement)  ==  dto.integrity.payloadSha256
  │  不一致 → IntegrityMismatch(expected, actual)，禁止导入
  ▼
ContentPackageValidator.validate(dto)
  │  全部业务校验通过 → 继续；任何错误 → InvalidPackage(errors)，整包拒绝
  ▼
ContentPackageMapper.map(dto, sha, importedAt)
  │  DTO → Room Entity（稳定 ID + orderIndex + 复杂字段 JSON 编码）
  ▼
ContentImporter：database.withWriteTransaction { … }
  │  原子事务：任何失败整体回滚，数据库保持导入前状态
  ▼
ContentPackage 元数据行 + Imported / AlreadyCurrent
```

## 2. Stable ID（稳定 ID）

ContentBlock / SourceRef 在 JSON 中**没有 id**，数据库**禁止生成随机 UUID**，必须生成可重复的稳定 ID：

| 对象 | 规则 | 示例 |
| --- | --- | --- |
| ContentBlock | `{cardId}.block.{index 三位补零}` | `ha.ch01.s01.kp01.card01.block.000` |
| SourceRef | `{ownerType}.{ownerId}.source.{index 三位补零}` | `knowledgePoint.ha.ch01.s01.kp01.source.000`（question 同理） |

同一个内容包重复导入（包括不同 contentVersion）会生成**完全相同**的 ID；未来用户学习记录依赖这些 ID 的稳定性——标题、文字修改不会改变 ID。

## 3. orderIndex（数组顺序）

KnowledgePoint / LearningCard / ContentBlock / QuestionOption / SourceRef / 各类引用（prerequisite、tag、checkpoint、question–KP）在 JSON 中没有显式 order，导入时**按 JSON 数组位置生成 orderIndex**（从 0 开始）。Chapter / Section 使用 JSON 中显式的 `order` 字段。

**所有 UI 查询必须显式 `ORDER BY orderIndex`**，禁止依赖 SQLite 默认返回顺序。

## 4. Integrity 算法（Canonical SHA-256）

`integrity.payloadSha256` 的精确计算算法（`data/content/parser/CanonicalSha256.kt`）：

1. 从顶层 JSON Object 移除 `integrity` 键（其余任何位置都不动）；
2. JSON Object 的所有 key **递归**按字典序（Unicode code point 序）排序；
3. JSON Array 顺序**保持不变**；
4. 输出 compact JSON：无空格、无换行；
5. 编码为 UTF-8：中文等非 ASCII **保持原样**，不转成 `\uXXXX`；
6. 对字符串按标准 JSON 短转义（`\n` `\r` `\t` `\b` `\f`），其余控制字符用 `\uXXXX`；
7. 对 UTF-8 bytes 计算 SHA-256，输出 lowercase hex。

V1.0 兼容 Sample Pack 的固定 SHA：

```
expected: 1b09aeaeb136cbd20259b89d7f358a904e72784336293bac51335302e3df0fb7
```

当前生产 V1.1 Ch1 的固定 SHA 是 `b3157360de1bb480ec60d3ebcc551730bb14f4bd038f146c843fdc1810f3e765`。`CanonicalSha256Test` 保留 V1.0 兼容断言，`Ch1ProducerCanonicalTest` 与 Python producer golden test 对照 V1.1；不一致 → `IntegrityMismatch`，**禁止导入**。

## 5. Business Validation（业务校验）

写入数据库前，`ContentPackageValidator` 至少检查（错误类型可定位，如 `BrokenReference(questionId=…, knowledgePointId=…)`，禁止只返回「导入失败」）：

| 规则 | 失败类型 |
| --- | --- |
| `schemaVersion` 必须为 `1.0` | `UnsupportedSchema` |
| packageId / course / chapter / section / knowledgePoint / learningCard / question 的 ID 不能重复 | `DuplicateId` |
| 所有 `prerequisiteIds` 必须指向包内真实存在的 KnowledgePoint | `BrokenPrerequisite` |
| 所有 `checkpointQuestionIds` 必须存在 | `BrokenCheckpointQuestion` |
| 所有 `question.knowledgePointIds` 必须存在 | `BrokenReference` |
| 所有 `correctOptionIds` 必须属于当前题的 `options` | `BrokenCorrectOption` |
| single_choice / true_false 必须 `correctOptionIds.size == 1` | `BrokenCorrectOption` |
| 正式内容包要求 `reviewStatus == "reviewed"`；出现 draft / rejected / deprecated → 整包拒绝 | `UnreviewedQuestion` |
| SourceRef 若 `lineStart` / `lineEnd` 同时存在，必须 `lineEnd >= lineStart` | `BrokenLineRange` |
| ContentBlock 若带 `assetId`，必须在 `assets` 中找到 | `BrokenAssetReference` |

任何悬空引用 → 整包拒绝，**不做部分导入**。

## 6. Migration（数据库迁移）

- `AppDatabase` 版本：v1（P1-01，仅 TEMP INFRA 占位表 `temp_infra_meta`）→ **v2（P1-02，正式内容 schema）**。
- `MIGRATION_1_2`（`core/database/Migrations.kt`）是显式 Migration：
  1. `DROP TABLE temp_infra_meta`；
  2. 创建 15 张内容表（SQL 与 @Entity 定义逐一镜像，含 nullable 列）；
  3. 创建 9 个外键索引（与实体 `@Index` 一致）。
- **禁止** `fallbackToDestructiveMigration`。
- `MigrationTest`：用原生 SQLite 构建真实 v1 库（含种子行）→ 以 `AppDatabase + MIGRATION_1_2` 重开 → 验证占位表消失、15 表齐全、无残留数据。

## 7. Transaction（事务）

导入的所有写入（15 张表）在**同一个** `database.withWriteTransaction { … }` 内执行：

- 写入顺序保证外键依赖（父表先于子表；questions/options/qkp 先于 card_checkpoint_question）；
- 任何一步失败 → 整个事务回滚 → 数据库保持导入前状态；
- **半成品不可能出现**（例如 Course 已写入、Chapter 写了一半、Question 没写完）。

## 8. Idempotency（幂等）

- 幂等键：`packageId + contentVersion + payloadSha256`。
- 三者一致重复导入 → `AlreadyCurrent`，**零写入**，数据库数量不增长。
- 同一 Course 出现新 `contentVersion` → 同一事务内 `replaceCourse`（先删旧后插新）：
  - 删除顺序注意外键：source_ref 先删（其 question 分支依赖 card_checkpoint_question，而删 question 会级联删 checkpoint 行）；再删 question（级联 option / qkp / checkpoint）；再删 course（级联章节树）；再删 package / assets。
  - 稳定内容 ID 不因标题/文字修改而改变。

## 9. Sample Pack 固定统计（验收基线）

以下表格是 V1.0 兼容包的既有验收基线。当前 V1.1 Ch1 包保留 1 Chapter、3 Sections、8 KP、8 Cards、15 Blocks；题目扩展到 21（11 CHECKPOINT、10 Chapter Test），具体生产统计见 P4-02 content report（归档于私有仓：evidence/p4-02/content-report.md）。

| 对象 | 数量 | 基线 |
| --- | --- | --- |
| ContentPackage | 1 | ✓ |
| Course | 1 | ✓ |
| Chapter | 1 | ✓ |
| Section | 3 | ✓ |
| KnowledgePoint | 8 | ✓ |
| LearningCard | 8 | ✓ |
| ContentBlock | 15 | ✓ |
| Question | 11 | ✓（5 single_choice / 3 scenario / 2 true_false / 1 multiple_choice） |
| QuestionOption | 40 | ✓ |
| CardCheckpointQuestion（Checkpoint Ref） | 11 | ✓ |
| KnowledgePointPrerequisite（Prerequisite Ref） | 7 | ✓ |
| KnowledgePointTag（Tag） | 20 | ✓ |
| SourceRef | 19 | ✓ |
| Asset | 0 | ✓ |

全部 Question 的 `reviewStatus == "reviewed"`。

## 10. 如何替换内置内容包

1. 编辑 `content-src/hello-agents/` 中的作者源与 manifest，完成原文核查和人工审核；当前正式 Schema 为 V1.1。
2. 运行 producer tests、lint、verify-source、report 和 build；构建器计算 canonical SHA 并写入 integrity，禁止手工改写 hash。
3. 将审核后的构建产物用于当前 Ch1 Android asset；运行 verify 防止作者源和资产双向漂移。当前 P4-02 golden 不改 `packageId`、`course.id`、`contentVersion`、`generatedAt` 或 hash。
4. 内容实际改版时同步测试 fixture 与固定 SHA 断言；若 Schema 或数据库表结构变化，另行评估 DTO、Mapper、Validator、Entity 和显式 Migration，不在 P4-02 中修改。
5. 运行 `testDebugUnitTest`、`lintDebug` 和 API24/API37 的 `connectedDebugAndroidTest`；以真实 XML 用例数确认设备测试执行。
