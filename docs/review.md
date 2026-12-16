# P2-01 错题复习与 ReviewSchedule

> 本分支 P6-02F0A 已升级到 Room v10：稳定 assessmentKey、完整会话/答案 snapshot、Mastery v2 和 Review lineage。当前契约与验证见 P6-02F0A（归档于私有仓：evidence/p6-02f0a/README.md）；下文保留历史阶段说明。

P4-04B 的[随机练习](random-practice.md)使用 `mode=CHECKPOINT`：答错在当前题冻结 owning KP 上建立 stage 0、+1 天复习任务，答对不创建或推进任务。1/3/7/30 周期未变。

## 范围与数据边界

随堂练习（`CHECKPOINT`）答错后，应用自动为该知识点与题目建立一条复习任务。复习使用同一套 `PracticeSessionScreen`、`UserAnswer` 历史快照和题目解析；每个 `REVIEW` 会话只包含一道题。课程导入、阅读完成和普通练习正确率与复习状态相互独立。P2-01 不计算掌握度，也不发送通知。

数据库从 v4 显式升级到 v5：`MIGRATION_4_5` 创建 `review_schedule` 及索引，并给 `practice_session` 增加 nullable `reviewScheduleId`。旧 `CHECKPOINT` 行保持 null；`REVIEW` 行保存关联任务的稳定 ID。迁移不删除或重建既有内容及用户表。

| 字段 | 含义 |
| --- | --- |
| `id` | `review:{knowledgePointId}:{questionId}`，同一对 ID 始终指向同一任务 |
| `knowledgePointId` / `questionId` | 稳定逻辑引用，不是 Content 外键 |
| `status` / `stage` / `nextDueAt` | `ACTIVE` 或 `COMPLETED`；阶段 0–3；下次到期的 epochMillis |
| `firstScheduledAt` / `lastReviewedAt` / `completedAt` / `updatedAt` | 创建、最近复习、完成、更新时刻，均为 epochMillis |
| `reviewCount` / `lastReviewAnswerId` | 仅统计和关联 `REVIEW` 模式的提交 |

数据库以 `UNIQUE(knowledgePointId, questionId)` 阻止重复任务，并以 `(status, nextDueAt)` 支持列表查询。`review_schedule`、`practice_session` 和 `user_answer` 均没有指向内容表的外键或级联删除：更新课程或删除题目不会清除用户状态和历史答案。

## 固定调度规则

`ReviewScheduler` 是无数据库依赖的纯业务逻辑。时间由 `TimeProvider` 注入，一天固定为 `86_400_000` 毫秒；测试使用 FakeClock 精确断言。

| 操作 | 结果 |
| --- | --- |
| `CHECKPOINT` 答错 | 创建、重置或重新激活同一任务：`ACTIVE`、stage 0、`now + 1 天`；不增加 `reviewCount` |
| `CHECKPOINT` 答对 | 任务保持原状；没有任务时也不创建 |
| stage 0/1/2 的 `REVIEW` 答对 | 分别进入 stage 1/2/3，下次为 `now + 3/7/30 天` |
| stage 3 的 `REVIEW` 答对 | `COMPLETED`、`nextDueAt = null`、`completedAt = now` |
| 任意 stage 的 `REVIEW` 答错 | 回到 `ACTIVE` stage 0，`now + 1 天`，清除 `completedAt` |

每次 `REVIEW` 提交令 `reviewCount += 1`，并更新 `lastReviewedAt`、`lastReviewAnswerId`。完成四阶段只表示**本轮复习周期完成**，不表示已掌握。

`PracticeRepository.submitAnswer()` 在一个 Room `withWriteTransaction` 中决定并写入复习任务，同时写入 `UserAnswer`、推进或完成 `PracticeSession`；任一步失败则全部回滚。`UNIQUE(sessionId, questionId)` 与提交前检查阻止重复答案及重复推进。Review 会话的创建与恢复也在写事务中检查同一任务的现有进行中会话。普通练习查找进行中会话和统计正确率时仅筛选 `CHECKPOINT`。

## 页面与内容更新

Review Tab 按 `nextDueAt ASC` 分别展示到期（`nextDueAt <= now`）与即将到期任务，以及已完成周期数。空列表显示明确提示。`ReviewScreen` 在进入页面和生命周期恢复时刷新当前时间；从复习会话返回时重新读取任务。页面经 ViewModel 与 Repository 获取业务模型，不直接访问 DAO。

未到期任务在“即将复习”中显示禁用的“未到复习时间”。`ReviewRepository.startOrResumeReview()` 在同一写事务内读取 `TimeProvider`，先检查 `ACTIVE`、非空到期时间及 `nextDueAt <= now`，然后才检查题目并查询未完成会话；未到期返回 `NotDue(nextDueAt)`。因此普通练习再次答错并重置到期时间后，旧的未完成复习会话也必须等到新到期时间才能继续。

Review 卡片展示当前内容中的知识点标题、题干、阶段和到期状态。题目从当前内容包消失或不再为 `reviewed` 时，原任务仍保留并显示“题目内容暂不可用”，开始按钮禁用；题目以同一 ID 恢复后，原任务再次可用。已开始但尚未作答的会话遇到题目删除时也显示可返回的提示，不清除用户历史。题目内容更新后，新复习使用最新版题目；旧 `UserAnswer` 的所选选项、正确选项、题目版本和内容版本保持原快照。

复习作答沿用四种题型、确定性选项顺序、答案解析、SourceRef 和“重新学习该知识点”导航。解析页不会自动关闭；完成页按数据库中的新任务状态显示“下一次复习：N 天后”或“本轮复习周期已完成”。

## 验证

先把主项目源码与构建配置同步到真实英文路径副本 `C:\AgentGymTest`，保留副本内既有日志；在该目录按顺序运行 `clean`、`assembleDebug`、`testDebugUnitTest`、`lintDebug`、`connectedDebugAndroidTest`。仪器化测试覆盖 v4→v5 数据保留、事务回滚、去重、完整阶段链、题目更新/删除/恢复、Review UI、导航与普通练习统计隔离。API 24 与 API 37 均运行全量测试。离线运行 Review UI、强制停止后恢复，以及八种页面状态截图（归档于私有仓：evidence/p2-01/README.md）均有实测记录。

2026-09-25 本机验收：`clean`、`assembleDebug`、`testDebugUnitTest`（71/71）、`lintDebug` 通过；加入未到期门禁的两项回归后，`connectedDebugAndroidTest` 的 API 24 和 API 37 报告各为 103/103、0 失败。此前关闭 Wi-Fi 和移动数据后，两个 API 的离线启动/阅读测试各 2/2；本次改动后 API 37 的 Review UI 断网交互测试 10/10。两个 API 均经真实 Force Stop 与重启确认任务和未完成会话仍在；本次改动后再次在 API 37 验证“继续复习”进入同一 Session ID。测试日志和 XML 报告保存在 `C:\AgentGymTest` 测试副本中。
