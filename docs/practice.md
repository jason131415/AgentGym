# 随堂练习与答案解析系统（P1-04）

> 本分支 P6-02F0A 已升级到 Room v10：稳定 assessmentKey、完整会话/答案 snapshot、Mastery v2 和 Review lineage。当前契约与验证见 P6-02F0A（归档于私有仓：evidence/p6-02f0a/README.md）；下文保留历史阶段说明。

P4-04B 扩展了现有会话：[全课程随机练习](random-practice.md)继续使用 `PracticeSessionScreen` 和 CHECKPOINT 判题语义，数据库 v8 为每道题冻结 owning KP。以下 P1-04 内容保留原阶段契约。

本文档说明 P1-04「随堂练习与答案解析」的实现契约：Practice Session 生命周期、UserAnswer 历史快照、QuestionRepository / PracticeRepository 职责、判题算法、Option Shuffle、Relearn 上下文恢复、内容更新保护与 DB v4 Migration。

## 1. 核心闭环

```
Reader（完成本知识点）
   → 开始随堂练习（N 题）
   → 一题一屏 → 选择答案 → 提交
   → 立即判题并锁定 → 同屏解析（正确/错误 + 你的答案 + 正确答案 + explanation + SourceRef + 相关知识点）
   → 下一题 / 完成练习
```

Practice Tab 提供第二个入口：知识点练习列表（题数 / 历史正确率 / 开始或继续练习 / 暂无练习题）。

## 2. DB v4 Migration

- `AppDatabase.version = 4`；显式 `MIGRATION_3_4`（`core/database/Migrations.kt`）。
- `MIGRATION_3_4` **只做**：`CREATE TABLE practice_session`、`CREATE TABLE user_answer`、3 条 `CREATE INDEX`（含 `UNIQUE(sessionId, questionId)`）。
- **禁止** `fallbackToDestructiveMigration`；不 DROP P1-03 用户表、不 DROP Content 表、不清空 Progress / StudySession。
- 自动化验证（`MigrationTest` v1→v4、`Migration23Test` v2→v4）：P1-02 内容（1 Course / 1 Chapter / 3 Sections / 8 KnowledgePoints / 8 LearningCards / 15 ContentBlocks / 11 Questions / 40 QuestionOptions）零丢失；P1-03 三张用户表保留；新表 `foreign_key_list` 为空（无 Content FK）。

## 3. Practice Session

`practice_session` 字段：`id`（UUID）、`mode`（CHECKPOINT）、`knowledgePointId`、`cardId?`、`contentVersion`、`questionIdsJson`、`currentQuestionIndex`、`status`（IN_PROGRESS / COMPLETED）、`startedAt`、`completedAt?`、`updatedAt`。

- **questionIdsJson 固化**：Session 创建时把本次练习题序（来自 QuestionRepository 的 checkpoint 顺序）编码为 JSON 保存；Compose recomposition / Activity recreate / App restart 都不会重新生成题序。
- 开始规则（`startOrResume`）：
  1. 读取 checkpoint questions；为空 → `NoQuestions`（**不得创建空 Session**）；
  2. 该 KP 已有 IN_PROGRESS Session → `Resumed`（优先恢复，不自动新建）；
  3. 否则 → 创建新 Session（`Started`）。
- 允许重复练习：COMPLETED 后可再开始，**新建** Session；历史 UserAnswer 保留、不覆盖。
- 提交答案事务（`submitAnswer`）：UserAnswer INSERT + Session 推进（currentQuestionIndex / status / updatedAt）在**同一个 `withWriteTransaction`** 内完成；最后一题回答后自动置 `COMPLETED` 并写 `completedAt`。
- 防重复提交：UI 提交后立即 disabled + Repository 预查 `findAnswer`（AlreadyAnswered）+ 数据库 `UNIQUE(sessionId, questionId)`（并发兜底）。
- 非法选项拒绝：`selectedOptionIds` 中任何一项不属于当前 Question → `InvalidSelection`，**不写 UserAnswer**。

## 4. UserAnswer 历史快照

`user_answer` 字段：`id`、`sessionId`、`questionId`、`knowledgePointId`、`questionVersion?`、`contentVersion`、`selectedOptionIdsJson`、`correctOptionIdsJson`、`isCorrect`、`answeredAt`。

保存 `correctOptionIdsJson` 的原因：未来 Question 内容可能更新（例如 v1 正确答案 = B，v2 正确答案 = A），历史记录必须仍能解释「用户当时面对的正确答案是什么」。因此快照必须包含：`selectedOptionIdsJson + correctOptionIdsJson + questionVersion + contentVersion`。

**用户数据保护**：`practice_session` / `user_answer` 都不声明 `ForeignKey -> Question / KnowledgePoint / ContentPackage`，无 CASCADE；课程更新（DELETE + INSERT 相同稳定 ID）与 Question 删除都不会删除 UserAnswer（`PracticeContentUpdateProtectionTest` 自动回归）。

## 5. QuestionRepository

`domain/repository/QuestionRepository`：

- `getCheckpointQuestions(knowledgePointId): List<PracticeQuestion>`
- `getQuestion(questionId): PracticeQuestion?`
- `observeQuestionCountByKnowledgePoint(chapterId): Flow<Map<String, Int>>`
- `observeCheckpointQuestionCount(knowledgePointId): Flow<Int>`（Reader 练习入口用；响应式计数，内容晚导入时自动补发，避免首装竞态）

**Checkpoint 题顺序**来自 `learning_card.orderIndex + card_checkpoint_question.orderIndex`（ContentDao join 查询显式排序），**不** `ORDER BY questionId`、不依赖 SQLite 默认顺序。当前基线（8 KP → 11 题）：

| Knowledge Point | Question IDs |
| --- | --- |
| ha.ch01.s01.kp01 智能体的四个基本要素 | 001, 002 |
| ha.ch01.s01.kp02 传统智能体的演进 | 003 |
| ha.ch01.s01.kp03 LLM 驱动智能体的新范式 | 004 |
| ha.ch01.s02.kp01 PEAS 任务环境模型 | 005 |
| ha.ch01.s02.kp02 感知-思考-行动-观察闭环 | 006, 007 |
| ha.ch01.s02.kp03 Thought / Action / Observation 交互协议 | 008 |
| ha.ch01.s04.kp01 工具型与自主协作者 | 009 |
| ha.ch01.s04.kp02 Workflow 与 Agent 的差异 | 010, 011 |

仅暴露 `reviewStatus = reviewed` 的题；draft / rejected / deprecated 永不进入用户练习。Domain 模型 `PracticeQuestion` 包含：questionId / knowledgePointIds / type / difficulty / scenarioContext / stem / options / explanation / sourceRefs / shuffleOptions / estimatedSeconds / version。

## 6. 判题算法（PracticeJudger）

- 统一基于 **optionId 集合**判断：`selected.toSet() == correct.toSet()`；**不**根据 A/B/C/D UI 位置判断。
- single_choice / true_false / scenario：单选语义，必须恰好 1 项才可提交；判题仍为集合相等。
- scenario 不是新判题算法：只是 UI 多 `scenarioContext`（场景描述 → Stem → Options），判题同单选。
- multiple_choice：`selectedSet == correctSet` 才正确（例如 004 题正确 = {a,b,c}：a+b 错误、a+b+c+d 错误、a+b+c 正确）。**不做部分得分**。
- 提交门槛（`selectionError`）：single/true_false/scenario 恰 1 项才 enable 提交；multiple ≥ 1 项即可提交（判题仍要求精确集合）。

## 7. Option Shuffle（OptionShuffler）

- `shuffleOptions = false`：严格保持 `question_option.orderIndex`。
- `shuffleOptions = true`：`seed = stableHash(sessionId + ":" + questionId)`（FNV-1a）做确定性 Fisher-Yates 打乱。
- 保证：第一次打开 = Activity recreate = App restart，同 Session 内选项顺序**完全一致**；禁止每次 recomposition 随机打乱。
- UI 选项整行可点、触控区 ≥ 48dp；多选显示「多选题」徽标 + Checkbox 语义。

## 8. 一题一屏与解析

- 沉浸式二级页（隐藏底部 5 Tab）；顶部 `返回` + `1 / 2 单选题 · Easy`。
- 提交后**不自动跳下一题**：当前页进入解析状态 —— 回答正确 / 回答错误 → 你的答案 → 正确答案 → `explanation` → SourceRef（headingPath / lineStart-lineEnd / attribution / license / 查看 GitHub 原文，断网不影响本地解析）→ 相关知识点。
- 答错显示「重新学习该知识点」：点击 **push** Reader（不是 replace）；Back 后**回到原 Practice 解析上下文**（不重新开始练习、不丢 Q1 答案、不自动跳 Q2）。实现：PracticeSessionScreen 的 `viewedIndex` 用 `rememberSaveable` 保存，ViewModel 按「该题是否已有 UserAnswer」派生 Question vs Explanation。
- 阅读完成 ≠ 答题表现 ≠ mastery：答错不改变阅读状态；答题全对不产生 mastery；本阶段无 ReviewSchedule / 错题本 / masteryScore / 章节测试 / AI 出题。

## 9. Session Resume

- Activity recreate：Session、当前 questionIndex、已提交题的 Explanation 状态全部保留（Room Flow + saveable viewedIndex）。
- Force Stop / 重启：Practice Tab 显示「练习进行中」+ 继续练习，恢复到未完成题目。
- Option 顺序恢复：同 Session 用 stableHash 种子，顺序与首次一致。

## 10. Practice Tab

每知识点一行：标题 / 题数 / 历史正确率（**练习表现**，仅基于已提交 UserAnswer；如 正确 3 / 总答 5 → 正确率 60%）/ 开始练习 或 继续练习 /（0 题时）暂无练习题。指标叫「正确率 / 练习表现」，不叫 mastery。

## 11. 内容更新保护（自动回归）

1. 导入 content v1 → 开始 Practice → 提交答案 → 产生 PracticeSession + UserAnswer；
2. 导入同 Course 新 contentVersion（修改 stem/options，questionId 稳定）→ 验证：Session 存在、UserAnswer 存在、`selectedOptionIdsJson` / `correctOptionIdsJson` / `isCorrect` 不变；
3. 再导入移除原 Question 的 content v2 → 验证：UserAnswer / PracticeSession 仍然存在（无 CASCADE 删除）。

## 12. 测试

- JVM（`testDebugUnitTest`，56/56）：`PracticeJudgerTest`（14）、`OptionShufflerTest`（7）、`QuestionEntityMapperTest`（2）、`CheckpointQuestionAssemblerTest`（4）、`StringListCodecTest`（4）。
- 仪器化（`connectedDebugAndroidTest`，双设备 API 24 + API 37 各 72/72）：`MigrationTest` / `Migration23Test`（v1/v2 → v4）、`QuestionRepositoryTest`（映射顺序）、`PracticeRepositoryTest`（Session / 事务 / 防重 / 恢复）、`PracticeContentUpdateProtectionTest`、`PracticeUiTest`（6 全流程 UI）、原有导航 / 阅读 / 离线 / 生命周期测试。
