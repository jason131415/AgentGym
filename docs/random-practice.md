# P4-04B 全课程随机练习

Practice 页的随机练习只使用当前 Full Course 中 `reviewStatus=reviewed` 的 CHECKPOINT 引用。题池由 `learning_card → card_checkpoint_question → question` 构成，按章节、节、知识点、卡片、引用顺序和题目 ID 稳定排序；Chapter Test 专用题不参与。当前课程有 209 道符合条件的唯一题，每题只有一个 owning KnowledgePoint。未来若一题被多个知识点的卡片引用，该题会被排除。

每次开始生成新的 `sessionId`，用 `stableHash("random-practice:$sessionId")` 确定性排列稳定题池，默认不重复抽 10 题；不足 10 题时抽取全部，空题池不创建会话。创建后 `questionIdsJson` 和等长的 `questionKnowledgePointIdsJson` 即为权威快照。恢复、重建 Activity 或重启应用不会重新选题或改变题序。

Random 沿用 `practice_session` 和 `user_answer`：`mode=CHECKPOINT`、`sessionKind=RANDOM_COURSE`、`knowledgePointId=null`。普通 CHECKPOINT 和 REVIEW 新会话也写每题的归属快照；v7 迁移行映射为 `[]`，仅这些旧行回退到原会话 KP。随机答案必须按当前题索引读取冻结 owner，映射损坏即拒绝提交。

随机答错会在真实 KP 与题目上创建或重置 stage 0 的 `ReviewSchedule`，下一次到期为 +1 天；答对不创建或推进复习。每道答案仅触发对应 KP 的 Mastery v1 重算，同时以 CHECKPOINT 证据计入该 KP 的练习答题数、正确数和正确率。错题独立历史的来源显示“随机练习”，后续答对、复习完成或内容删除不删除旧错误事件。

`startOrResumeRandom` 只恢复当前 `contentVersion` 的进行中会话。旧版本未完成随机会话改为 `ABANDONED` 并保留历史答案，再创建新版本会话。数据库从 v7 升至 v8，显式 `MIGRATION_7_8` 重建 `practice_session` 以允许 nullable KP，并增加会话种类和冻结映射；没有新增 Entity。
