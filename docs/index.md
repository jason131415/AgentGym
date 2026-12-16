# AgentGym 文档入口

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


## 当前入口（2026-10-19）

正式发布为 **v1.1.1 / code6 / DB9**；V1.2 开发为 **Room v10 / Question 2.0 / Content 2.0 / Mastery v2，F/G/H ACCEPTED / CLOSED**。V1.2 尚未公开发布。I的B已按N05采集本地化误报独立裁决接受，SC-08原162 PASS / 1 FAIL / 0 BLOCKED不变；C四格已完成，待独立发布GO-NO-GO，见B/C报告与四格矩阵（归档于私有仓：evidence/p6-02i/c-four-square-20261019/README.md）。当前使用 [README](../README.md)、[开发指南](development.md)、[状态登记](status.md)及任务总索引（归档于私有仓：tasks/index.md）。

- [正式发布记录 1.1.1](release-notes/1.1.1.md)。
- F Closeout（归档于私有仓：evidence/p6-02f-closeout/README.md）、G Closeout（归档于私有仓：evidence/p6-02g/accepted-closeout-20261015/README.md）、H Closeout（归档于私有仓：evidence/p6-02h/Accepted_Closeout_20261018.md）；完整提交身份及 394/22 双账本边界见状态登记。
- G 任务与规格入口（归档于私有仓：tasks/p6-02g/index.md）、H 任务入口（归档于私有仓：tasks/p6-02h/index.md）。

权威来源索引（归档于私有仓：authority-index.json）继续保存原审计身份与未解决 REVIEW；B2-1 回收、G 冻结规格及原证据均保持历史事实。本次仅协调合并导航，不开展 B2-2/B3。


</details>

## 历史导航快照（2026-10-10）

下文保留原审计入口与固定 SHA；其中 G BLOCKED 是历史观察，后续关闭以本页当前入口为准。

观察日期：2026-10-10。正式发布为 **v1.1.1 / DB9**；开发链 **F=ACCEPTED / CLOSED，G=BLOCKED**。当前身份与来源限制见 [状态登记](status.md)，机器可读映射见 权威来源索引（归档于私有仓：authority-index.json）。

| 阅读目的 | 入口与适用范围 |
| --- | --- |
| 使用与构建 | [项目说明](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/README.md) · [开发指南](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/development.md)，固定 main 发布快照 |
| 正式发布 | [1.1.1 Release Notes](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/release-notes/1.1.1.md)，发布源与文档提交分开登记 |
| 内容契约 | [Schema v1.1 原件](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/content-schema/AgentGym_ContentPackage_Schema_V1.1.json) · [导入契约](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/content-import.md) · [内容管线](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/content-pipeline.md) |
| 学习与练习 | [学习进度](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/learning-progress.md) · [练习](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/practice.md) · [章节测试](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/chapter-test.md) · [复习](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/review.md) · [掌握度](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/mastery.md) |
| 阶段任务 | 任务总索引（归档于私有仓：tasks/index.md） · P6-02F（归档于私有仓：tasks/p6-02f/index.md） · P6-02G（归档于私有仓：tasks/p6-02g/index.md） |
| B2-1 回收原件 | F Closeout（归档于私有仓：evidence/p6-02f-closeout/README.md） · G 冻结规格（归档于私有仓：specifications/p6-02g/AgentGym_V1.2_P6-02G_Development_and_Acceptance_Specification_v1.0.md） · G 来源索引（归档于私有仓：specifications/p6-02g/SOURCE_INDEX.md） · 回收时点记录（归档于私有仓：evidence/documentation-governance/b2-1/recovery-record.json），仅八项，ACCEPTED / CLOSED；本次 main fast-forward 整合已授权 |
| 历史范围 | [P3-02 / DB6 架构快照](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/architecture.md) · [1.0.0-rc.1 SSOT](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/rc-readiness.md) · [v1.0.0 关闭记录](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/release-readiness.md)，各自仅适用于原时点 |

历史来源继续由完整 SHA 与原始路径锁定；B2-1 八份原件按白名单原路径回收，字节身份见独立回收记录。Schema README 的旧 Ch1 描述保留为 DG-09 REVIEW，G 的错误 frozen-spec 副本不作为规格入口。原历史断链只登记，不修复冻结正文；未决出处见状态页。
