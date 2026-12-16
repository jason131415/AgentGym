# P2-03 知识地图与学习统计

`LearningInsightsRepository` 是地图和 Profile 的共同只读边界。它通过当前课程的章节、小节和知识点目录筛选用户历史；内容删除时排除孤儿用户数据，同 ID 恢复后重新显示既有记录。前置关系按 `orderIndex`、`prerequisiteId` 排序，忽略不在当前目录中的前置知识点。

Mastery 只读取 `user_mastery`；缺少记录按 0 分展示，不触发重算。展示分段为 0 未开始、1–39 入门、40–69 建立中、70–89 巩固中、90–100 高掌握度。平均值使用整数四舍五入。

阅读“已开始”包括 `IN_PROGRESS` 与 `COMPLETED`，已完成阅读只计 `COMPLETED`。随堂练习从 `PracticeDao.observeAnswerStats` 读取，因此只包含 CHECKPOINT 答案；无答案时正确率为 `null`，页面显示“暂无作答”。复习任务分别计 ACTIVE 与 COMPLETED。累计学习时长求和 `StudySession.durationMillis`，不使用时间戳差值。

地图节点打开 Reader；Reader 返回地图，地图顶部返回 Learn。页面通过 Flow 随内容及用户记录变化更新。DB 版本保持 6，无新 Entity 或 Migration。
