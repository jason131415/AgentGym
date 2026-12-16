# P2-02 掌握度数据契约

> 本分支 P6-02F0A 已升级到 Room v10：稳定 assessmentKey、完整会话/答案 snapshot、Mastery v2 和 Review lineage。当前契约与验证见 P6-02F0A（归档于私有仓：evidence/p6-02f0a/README.md）；下文保留历史阶段说明。

P4-04B 的[随机练习](random-practice.md)仍是 CHECKPOINT 证据。提交时只按当前题冻结的 owning KP 重算掌握度；算法版本及公式保持 v1。以下描述是 P2-02 基础契约。

`user_mastery` 是独立于 Content 生命周期的用户快照，以稳定 `knowledgePointId` 为主键，无外键与级联删除。数据库 v5→v6 仅创建该表。算法版本固定为 1。

计算仅在 `MasteryCalculator`：阅读状态为 0/10/20；当前内容中去重后的 reviewed checkpoint 题目，逐题取该知识点的最新 `UserAnswer.isCorrect`，按正确题数分配 0–40；保持分按每题 ReviewSchedule 阶段 0/10/20/30/40 计算，没有 Schedule 时一次正确为 20、相隔至少 24 小时的两次 CHECKPOINT 正确为 40，再按题数平均。所有舍入使用整数运算。StudySession 时长、题型、难度和当前正确选项均不参与。

阅读首次开始、首次完成和 CHECKPOINT/REVIEW 答案提交在各自原有写事务内重算；位置保存、卡片完成和已完成知识点的重复打开不重算。内置课程 bootstrap 成功后，`ensureMissingForCourse` 只计算缺失行。普通 Content 导入不会覆盖既有快照；只有后续新的学习证据或显式调用 `recalculateKnowledgePoint` 才按当时的题目集合重算。

上层统一通过 `MasteryRepository` 观察或读取，不访问 `MasteryDao`。知识地图和统计 UI 留待 P2-03。
