# 章节综合测试（P4-01）

章节测试验证同一章内跨知识点的综合理解。它与随堂练习、错题复习、掌握度分别记录：章节测试答题只写入 `chapter_test_attempt` 和 `chapter_test_answer`，不生成 `user_answer`、`review_schedule` 或 `user_mastery` 更新，也不改变阅读完成状态。

## 内容与导入

- Content Schema V1.1 在 Chapter 中增加有序的 `chapterTestQuestionIds`；V1.0 内容包仍可解析和导入。题目顺序由内容包固定，当前不随机抽题。
- 每道章节测试题至少关联本章两个 Knowledge Point，全部章节测试题合起来覆盖本章所有 Knowledge Point。题目不得与 Learning Card 的 CHECKPOINT 引用重叠；导入前需通过完整性、引用、审核状态和业务校验。
- 内置 Ch1 V1.1 内容包含 11 道原随堂题和 10 道章节测试题。课程替换时，导入器从 `question_knowledge_point` 关系找到旧课程全部题目，清除旧内容及引用；用户 Attempt/Answer 与完整题目快照独立保存。

## 数据与规则

- DB v7 的 `MIGRATION_6_7` 新建内容关系表 `chapter_test_question`，以及独立的用户历史表 `chapter_test_attempt`、`chapter_test_answer`。历史表不使用指向课程内容的外键或级联删除。
- 本章当前内容中的所有 Knowledge Point 阅读状态均为 `COMPLETED` 后解锁；随堂练习正确率和 Mastery 不参与解锁。
- 开始时在事务内冻结完整题目快照，包括题干、情境、选项、答案解释、知识点、来源及版本。相同内容版本的未完成 Attempt 可恢复；内容版本变化后，旧未完成 Attempt 标记为 `ABANDONED`，已完成历史保留并标注“历史版本”。
- 提交只接受当前题、快照中的选项 ID。多选题按选项 ID 集合完全相等判定，无部分得分；答案插入与进度推进在同一事务中完成，并由 Repository 与数据库唯一约束防重复。
- 每题等权，`scorePercent = (correctCount * 100 + totalQuestions / 2) / totalQuestions`，至少 80 分通过。Ch1 固定 10 题，8/10 为 80 分通过，7/10 为 70 分未通过。重测创建新 Attempt，不覆盖已完成历史。
- 结果页从冻结快照展示逐题结果。薄弱知识点只根据本次错题的关联知识点计算，最多显示 3 个；当前内容已删除的知识点仍保留历史 ID，并显示“历史知识点”。

## 界面与验证

Learn 章节摘要和 Practice Tab 都提供章节测试入口。Intro 展示锁定、开始或继续、当前版本成绩与历史；Session 一题一屏，提交后直接进入下一题，完成后进入 Result；Result 可返回 Intro、重新测试或进入相关知识点 Reader。Session 退出时 Attempt 保持未完成，可继续。

自动化覆盖 Schema/Parser/Validator、导入与内容替换、v6→v7 迁移、Repository 评分和历史保护、Mastery/Review/CHECKPOINT 隔离，以及入口、答题、恢复、重测和结果导航。设备运行记录、XML 与截图见 P4-01 验证证据（归档于私有仓：evidence/p4-01/README.md）。
