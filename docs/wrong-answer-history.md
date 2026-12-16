# P4-04A 错题独立历史

> 本分支 P6-02F0A 已升级到 Room v10：稳定 assessmentKey、完整会话/答案 snapshot、Mastery v2 和 Review lineage。当前契约与验证见 P6-02F0A（归档于私有仓：evidence/p6-02f0a/README.md）；下文保留历史阶段说明。

P4-04A 已独立验收通过。P4-04B 在原有聚合中增加 `RANDOM_PRACTICE` 来源：`mode=CHECKPOINT` 且 `sessionKind=RANDOM_COURSE` 的错误答案显示“随机练习”；事件保留规则和计数口径不变。详情见[全课程随机练习](random-practice.md)。下文 v7 与三类来源描述记录的是 P4-04A 验收时的基线。

错题历史记录每一次持久化的错误答题事件（`isCorrect=false`），不是当前 `ReviewSchedule` 的视图。一次答错对应一条记录；同一题再次答错再添一条，后来答对或复习周期完成都不会删除先前记录。页面显示事件总数和按 `questionId` 去重的题目数，按答题时间倒序、`historyId` 倒序稳定排列。

三类来源通过只读查询聚合：`user_answer JOIN practice_session` 的 `CHECKPOINT` 与 `REVIEW`，以及 `chapter_test_answer JOIN chapter_test_attempt` 的 `CHAPTER_TEST`。章节测试题干由 `questionSnapshotsJson` 冻结快照提供；即使当前题目被删除，原题干仍可显示。随堂练习和复习没有完整题干快照；当前题目存在时仅用当前题干辅助展示，删除后仍保留事件并显示“题目内容暂不可用”“历史答错记录仍已保留”。不会用当前选项文本重新解释旧答案。

知识点标题来自当前内容，删除后显示“知识点内容已更新”。本页仅是列表，不提供重答、删除、收藏、搜索或筛选。

数据库保持 v7，无新增 Entity、Migration 或答题表 schema 变更。聚合只读取历史，不写入 `ReviewSchedule`，不改变 Mastery、1/3/7/30 复习周期、随堂判题或正确率，也不破坏章节测试对 `user_answer`、Review 和 Mastery 的隔离。

## P5-03D3 当前可用性提示

用户授权的最小 Repository 修复统一检查 CHECKPOINT / REVIEW / CHAPTER_TEST 原题当前是否存在。当前原题缺失时，错题历史页面显示“题目内容暂不可用”“历史答错记录仍已保留”；章节测试的原题干仍保存在 attempt snapshot 和历史投影中，当前原题恢复后继续展示原快照题干，不用新的 live stem 替换旧题干。

这只改变可用性展示，事件保留、按时间及historyId排序、wrongEventCount、uniqueQuestionCount和Review独立性不变。Chapter Test Result继续直接读取attempt snapshot，即使当前题目删除也能查看完整逐题结果。没有改DB v9、Schema、Migration或任何历史事件。授权与当前验证见 P5-03D3 evidence（归档于私有仓：evidence/p5-03/d3/README.md）。上文保留P4-04A当时的v7基线和历史展示记录。
