# AgentGym 状态登记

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

PR01/PR02/PR03/PR15/PR20/PR23 本轮仅实施发布导航与证据追溯，待独立验收。DG-01～DG-18 的既有 REVIEW 与缺件继续登记；不凭路径映射补造原始裁决。PR19 仅建议评估 main 保护与必需审阅/CI 门禁，本轮未改仓库设置。B2/B3 未启动。

</details>

<details>
<summary>历史快照：实施前导航与2026-10-19待发布登记（原文保留）</summary>

以下所有“当前”“尚未发布”“待GO”仅指该历史快照；当前正式发布以上方登记为准。


## 当前状态（2026-10-19，Asia/Shanghai）

正式发布保持 **v1.1.1 / versionCode 6 / DB9**（2026-10-04）；[正式发布记录](release-notes/1.1.1.md)不变。**V1.2 的 F/G/H 均 ACCEPTED / CLOSED；尚未公开发布。** 当前签名候选 Source `6e23fe850db547b12d92f4207bf7d55640fb02ab`；APK `6da73abea4dd9a47bdb20be7221236a5a33195d9922854cfc2efb5043bb4148b`，1.2.0/code7/DB10。

**B ACCEPTED WITH DOCUMENTED N05 HARNESS FALSE NEGATIVE**；N05 原缺工具执行exit1、中文文件不存在异常及无成功回执已按本次独立裁决核实。SC-08 正式结果仍为 **162 PASS / 1 FAIL / 0 BLOCKED**，没有改写或重跑。

**C FOUR-SQUARE VALIDATION COMPLETE / PENDING INDEPENDENT RELEASE GO-NO-GO**。F24/F37、U24/U37均使用同一冻结APK，四格初始与T2各176条Mastery独立复算全部相符；U的DB9→DB10、T0/T1/T2及11表全字段保全通过。每格4主题字号组合×16章Reader、主要页和宽代码/表格专项、3次冷启动、3次后台返回及离线业务窗口均完成。离线窗口F24 56.1、F37 70.9、U24 56.1、U37 67.4分钟。card严格限定0→0结构例外，非零card保全未验证。

原签名Fresh两端16/176 Mastery失败、N05原FAIL及其他历史失败均保留；原19,795份证据前后Hash0漂移。普通采集脚本问题和主Agent汇总图误判纠正单列；当前四格无应用FAIL或未完成必需项。有限观察不证明历史视觉/ANR根因修复，正式发布风险与GO-NO-GO仍待独立裁决。完整证据见B/C交付报告（归档于私有仓：evidence/p6-02i/c-four-square-20261019/README.md）。

| 阶段 | 当前关闭身份 | 证据入口 |
| --- | --- | --- |
| F | Source `21402347561457b028ba030dec05e39943df82b8`；Closeout `660c4e075ec3002bfe2681c13fccb1952dadeae5` | F Closeout（归档于私有仓：evidence/p6-02f-closeout/README.md） |
| G | Source `fd5c7a53fc65275ef4fe85986c18fe74329b19c2`；Evidence `93ffa7cb35001f2a457f758efc97e1edb0194ff2`；Closeout `652df567627a06965cbfaf4654f92e8aeba27034` | G 独立验收关闭登记（归档于私有仓：evidence/p6-02g/accepted-closeout-20261015/README.md） |
| H | Source `556a36fab580c6458943d7c23f476a441f418af9`；Evidence `10fe7dd8ff9ce6b0d84b31c01fb1bcdcbb4b8cc5`；Closeout `2c5da763b693cd39469c94dc34a72aad9437e3bc` | H 独立验收关闭登记（归档于私有仓：evidence/p6-02h/Accepted_Closeout_20261018.md） · H 任务入口（归档于私有仓：tasks/p6-02h/index.md） |

最终 G 内容为 `3.0+5caceca4e4c9.p6-02g-final2-closure1`（176 KP / 2424 blocks / 369 题）；H 双 API 各 416 项实际结果均为 394 PASS / 22 FAIL / 0 ERROR / 0 SKIP，394 项适用 PASS，22 项历史前置 FAIL 按批准双账本保留。此次整合未重新执行测试，远端 CI 结果须按合并 SHA 单独读取。

原 `authority-index.json`、DG-01～DG-18 未解决 REVIEW、B2-1 回收证据与历史结论均原样保留；F/G/H 当前关闭登记不代替历史出处补证，不启动 B2-2/B3。 本次仅执行已授权的B裁决登记和C四格验收；未重新构建、签名或打包，未重跑unsigned/SC-08，未合并PR、Tag、Release或正式发布。


</details>

## 历史快照：2026-10-10 文档审计与 B2-1 关闭

下文全文保留 2026-10-10 原观察；其中“当前”“本次”、G BLOCKED、B1 待修复和停止边界仅对应原时点，不代表 2026-10-18 的 G/H 状态。

观察日期：2026-10-10（Asia/Shanghai）。依据经哈希核实的 Phase A 审计包和本轮实时远端 refs；23 条来源分支均无新增漂移。完整 SHA、原始路径、blob/SHA256、权威范围及 REVIEW 项见 authority-index.json（归档于私有仓：authority-index.json）。

| 层级 | 保留状态 | 身份与出处 |
| --- | --- | --- |
| Released | **v1.1.1 / versionCode 6 / DB9** | main 文档基线 `addd2a3d4b059424c1c3c24f12e0f20c05068909`；发布源 `45e362f95d2b79e3fde7e1b819e9acfd25500ad6`；[正式发布记录](https://github.com/jason131415/AgentGym/blob/addd2a3d4b059424c1c3c24f12e0f20c05068909/docs/release-notes/1.1.1.md) |
| P6-02F | **ACCEPTED / CLOSED** | 正式接受候选 `21402347561457b028ba030dec05e39943df82b8`；docs-only Closeout `660c4e075ec3002bfe2681c13fccb1952dadeae5`；[既有关闭记录](https://github.com/jason131415/AgentGym/blob/660c4e075ec3002bfe2681c13fccb1952dadeae5/docs/evidence/p6-02f-closeout/README.md)；最终独立裁决全文缺口为 **DG-06 REVIEW** |
| P6-02G 规格 | **APPROVED / FROZEN v1.0** | `43bdbde164a3c32f283fac51fb0568ef6b28c955`；[原 specifications 入口](https://github.com/jason131415/AgentGym/blob/43bdbde164a3c32f283fac51fb0568ef6b28c955/docs/specifications/p6-02g/AgentGym_V1.2_P6-02G_Development_and_Acceptance_Specification_v1.0.md)；实际实施消费的任务书节号映射为 **DG-17 REVIEW** |
| P6-02G 实施 | **BLOCKED** | [R1 响应](https://github.com/jason131415/AgentGym/blob/0c58047bf49f2b9600fb4f77f6e00b9890e6c8e1/docs/evidence/p6-02g/P6-02G_R1_Independent_Review_Response.md)与[2026-10-10 B1 复验](https://github.com/jason131415/AgentGym/blob/0c58047bf49f2b9600fb4f77f6e00b9890e6c8e1/docs/evidence/p6-02g/b1-repair/revalidation-20261010/P6-02G_B1_Repair_Report.md)；远端观察 HEAD `0c58047bf49f2b9600fb4f77f6e00b9890e6c8e1`，本地 G 上下文仍为 `90c9779e9a6f3b01de0daf63cdce2849dd0c793f` |
| G 的 B1 子任务 | **REPAIR REQUIRED / APPROVAL REQUIRED** | tested source `90c9779e9a6f3b01de0daf63cdce2849dd0c793f`；复验证据提交 `869cbc1cbfd4003fe7cc95a3f7bf9d19d91d60e8`；[Git 回执](https://github.com/jason131415/AgentGym/blob/0c58047bf49f2b9600fb4f77f6e00b9890e6c8e1/docs/evidence/p6-02g/b1-repair/revalidation-20261010/Git_Receipt.md)；最终观察 HEAD 是另一身份 |
| 文档治理 | **B0–B1 ACCEPTED / CLOSED** | 独立评审仅覆盖六份文档的导航、状态登记与来源索引；已 fast-forward 整合 main 至 `19ef6ce8599b7c3cccfd2426db94738dfca023a5`；B2-1 另按本次八项授权执行 |
| B2-1 原件回收 | **ACCEPTED / CLOSED** | 2026-10-10 本次用户独立裁决确认八项原件、11 文件范围与 main 保护；回收时点记录（归档于私有仓：evidence/documentation-governance/b2-1/recovery-record.json）原样保留，19 处历史断链仍为已知限制；本次仅授权 fast-forward 整合 main |

本次关闭依据为 2026-10-10 当前用户交接中的独立评审结论及 main 整合授权。验收不改变 DG-01–DG-18 的 REVIEW 登记，也不改变 P6-02F、P6-02G 的业务验收结论；`authority-index.json` 保留原观察快照。B2-1 回收记录保留原实施时点的待验收状态，当前关闭结论在本页登记，不回写历史证据。

## 证据采用边界

- F 的接受结论沿用既有交接与 Closeout。旧实施报告、旧 REPAIR REQUIRED 审计保持原时点；不据最终关闭回写它们。
- G 的[自动 Gate 纠偏](https://github.com/jason131415/AgentGym/blob/0c58047bf49f2b9600fb4f77f6e00b9890e6c8e1/docs/evidence/p6-02g/Content_Gate_Reconciliation.md)为 **13 PASS / 1 WARN / 2 REVIEW，聚合 REVIEW_PENDING**。GATE-12 追溯 WARN、GATE-15 语义 REVIEW、GATE-13 接受依据缺失及继承等级分别保留，不能简写成完整 Content 2.0 通过。
- [原 B1 复验报告](https://github.com/jason131415/AgentGym/blob/0c58047bf49f2b9600fb4f77f6e00b9890e6c8e1/docs/evidence/p6-02g/b1-repair/revalidation-20261010/P6-02G_B1_Repair_Report.md)记载九表保留检查被旧 ID 断言遮挡及 Practice 后续 Q2 失败。这里只建立来源入口，未进行本轮应用验证或重新裁决。
- Phase A 的 main CI #81 success、F/G 的 CI_NOT_TRIGGERED 仅适用于其观察时点和 SHA。B0–B1 初次交付仅推治理分支，CI_NOT_TRIGGERED；本次关闭与 main 整合仅做文档验证，提交标记 `[skip ci]`，实际远端状态由 Completion Report 给出。

## 保留的 REVIEW

Phase A 的 DG-01–DG-18 均继续登记，导航新增不等于全部 finding 已解决。重点待决项如下。

| 项目 | 本批保留处理 |
| --- | --- |
| DG-06 / DG-17 | F 最终独立裁决全文、G 实际输入任务书/批准出处/节号裁决未恢复；不自行补证或裁决 |
| DG-07 / DG-08 / DG-16 | F0A、E1–E4 接受原件与 P4/P5 本地原件待补全；失效 Worktree 未提交内容 UNKNOWN |
| DG-02 / DG-03 / DG-09 / DG-11 | 原冻结副本、旧导航与历史断链未修改；正确原始入口另行引用 |
| DG-04 / DG-05 / DG-14 / DG-18 | 历史报告、纠偏、B1 复验、运行身份及附加语义层分开登记，原证据不改 |
| DG-01 / DG-10 / DG-12 / DG-13 / DG-15 | B0–B1 导航已验收；各 REVIEW、历史已修订冲突、CI 分层与多版本关系保留原出处和范围 |

Phase A 包在仓库外原位保存，包名与 SHA256 见权威索引；`authority-index.json` 的历史观察事实与 DG-01–DG-18 REVIEW 原样保留。B2-1 已 ACCEPTED / CLOSED，仅覆盖八项原件回收及 11 文件范围；DG-06 / DG-17 的原始裁决缺口未补齐。本次关闭记录与 main fast-forward 整合完成后停止，不启动 B2-2、B3–B5 或 P6 业务任务；整合 SHA 与实际验证结果由 Completion Report 给出。


## 历史执行快照：P6-02I-03-MASTERY-REPAIR-01（2026-10-18）

以下保留当时执行状态；当前B/C结论以上方2026-10-19登记为准。

上文保留原签名候选及历史状态，本段登记本轮新 Source，原签名操作授权不延伸至新候选。Mastery 最小修复已由 `9ea3274151effc3ca5e15090794983dc41853791` 提交至 PR #2 原分支；本地 JVM 212/212、Mastery/持久化/lineage 双 API 各32/32、unsigned Build/Lint及新 Source CI 44/44通过。SC-08有界补采9个分支触达目标拒绝点；卡片非零历史要求按 `D-01-CARD-LEGACY-NONZERO — N/A / APPROVED BOUNDED EXCEPTION` 归档，非零card保全仍未验证。

**完整 unsigned 回归尚未通过**：扩展 UI 有系统中断、ANR、断言失败和未完成运行，原生 XML 与 UNKNOWN 全部保留。当前为 **MASTERY REPAIR IMPLEMENTED / UNSIGNED CORE VERIFIED / EXPANDED UI BLOCKED / PENDING SIGNED RC REVALIDATION**；不宣布达到完整 `UNSIGNED VERIFIED`，RC NO-GO继续有效。原19,795份原件重Hash0漂移；未使用生产密钥、未操作既有F/U设备、未改原T0或失败候选。PR #2保持Draft，不合并、不Tag/Release。新签名候选须先解决unsigned回归阻塞，并另获明确授权。见本轮交付与证据（归档于私有仓：evidence/p6-02i/i-03-mastery-repair/README.md）。
