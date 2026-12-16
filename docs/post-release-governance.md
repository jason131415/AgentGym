# AG-POST-01：v1.4.1 发布后治理

核对日期：2026-10-26（Asia/Shanghai）。本页是发布后准备登记，不是新发布或真实用户验收报告。

## 已核实的发布基线

| 对象 | 只读核对结果 |
| --- | --- |
| 仓库 | `jason131415/AgentGym`，private；下载须有仓库访问权限 |
| main | `1edf74189d217b7a7362b08bc08797655707f82b`，与本轮起始本地 HEAD 一致；工作区无已有修改 |
| 最新正式 Release | [v1.4.1](https://github.com/jason131415/AgentGym/releases/tag/v1.4.1)，ID `423754750`；draft=false / prerelease=false；发布时间 2026-10-26 08:42:08 +08:00 |
| Tag | annotated object `cd8ece37953413184ef8d4b277f3faae241fd7e2` → commit `63dc285bdea3525e3942972462b1cb63cb9aa53a` |
| APK 构建源码 | `7e6428318f2f3c2879bb34be1efdb0fd34044658`；到 Tag、到上述 main 的差异仅为文档，按 Git diff 核对 |
| 主线 CI | [40250810343](https://github.com/jason131415/AgentGym/actions/runs/40250810343)，精确 main SHA，completed/success |
| 先前 CI | [40204722057](https://github.com/jason131415/AgentGym/actions/runs/40204722057) 对应构建源码；[40248369994](https://github.com/jason131415/AgentGym/actions/runs/40248369994) 对应 Tag commit，均 success；与最终 main 分开登记 |
| 当前配置 | `1.4.1` / versionCode `11` / DB `11`，见构建配置与 `AppDatabase`；16 章 / 78 小节 / 176 KP / 352 题 / 14 站 / 322 术语，见当前内容身份文件 |
| 仓库治理观察 | branch API 返回 main `protected=false`；本轮未更改保护、权限或其他设置 |

Release 附件 API 返回以下身份；本轮未下载或重验 APK 字节、签名或设备行为，不能将 API digest 写成新一轮 APK 验收。

| 附件 | 大小（字节） | API SHA-256 |
| --- | ---: | --- |
| `AgentGym-1.4.1.apk` | 13226587 | `c7b0ce225563f838c8ffdfb8be4e1bb5cdd4390530b97164bce040bfb304e727` |
| `AgentGym-1.4.1.apk.sha256` | 86 | `15ffe95ea55abaf7347a08182339725815dfebd01b327719df9057cb4564e081` |
| `AgentGym-1.4.1-metadata.json` | 2255 | `438a85a7163217bfe0979dc3e9c85958fc9b142cfef317c1f65ad228db9f1167` |

API 查询覆盖 main、latest Release、tag ref/tag object、main workflow runs、全部 open/closed Issues（含 PR）。当时共 9 条已关闭 PR（#1–#9），**0 条普通 Issue、0 条开放 PR**。创建前以状态不限的 Issue 清单再次去重；后续同主题反馈追加到下表对应项，只有独立根因才新建 Issue。

## 文档核对与证据边界

| 文件 | 本轮处置 |
| --- | --- |
| `status.md` / `development.md` / `index.md` | 当前发布改为 v1.4.1；旧当前发布正文收进明确的历史快照，原结果与 SHA 保留 |
| `privacy.md` | 适用版本更新；补足笔记、高亮、收藏等本地数据与反馈自愿提交边界 |
| `content-attribution.md` | 当前资产、352 题、路径与术语更新；区分初学者作者源和历史上游锁，不把旧流水线证据当作新课程语义验收 |
| `ci-content-contract.md` | 增加实际初学者校验入口；原 Final2 契约保留为历史快照 |
| `README.md` | 已为 v1.4.1；补治理与试用导航，并区分最终 main CI |
| 其他根层文档 | 架构、功能、Beta/RC、签名及内容管线文档按标题和阶段审视；历史基线/冻结契约不改写，不代表 v1.4.1 全量复验，入口以本页、当前状态和 Release Notes 为准 |

原始 `docs/evidence/`、`docs/receipts/`、冻结规格、`authority-index.json` 和旧 Release Notes 均不修改。v1.2 的 FAIL / ERROR / UNKNOWN 和未决 REVIEW 保持原轮次；本次不重新裁决。v1.4.1 采用 [Release Notes](release-notes/1.4.1.md) 的有界结果：API37 定向 UI 为 12/15，三项系统焦点超时另有 API24 3/3；签名版双 API 全应用回归未完成。普通 CI、产品试用、签名设备验收分别登记。旧数据无损迁移不承诺，不能将卸载旧版作为保留数据方案。

## 结构化 backlog

P0：隐私泄露、可复现数据丢失或阻断核心学习，立即暂停受影响试用；P1：正式扩大试用前必须处理；P2：本轮试用后评估。下列为工作优先级，**不是已确认缺陷严重度**。负责人均待维护者认领；创建 Issue 不自动启动实现、改设置或招募。

| ID / 工作项 | 优先级与状态 | 完成定义（DoD） | 依赖 |
| --- | --- | --- | --- |
| GOV：发布治理与历史缺口分流 | P1 / 待执行 | 提交当前保护/审阅/CI 策略建议及影响；将历史 REVIEW 按可定位出处分为已解决、需补证、仍未知；取得实际决策后才改设置。每项有来源和 owner，不把旧缺口直接认作当前 bug | 本 PR；设置变更另行授权 |
| DATA：本地数据保护与退出核查 | P1 / 试用前门槛 | 在专用测试设备/数据上核对无账号、无 INTERNET、备份声明；验证新建进度/答案/笔记/高亮/收藏重启保留，以及清除/卸载的删除提示与行为；记录版本、设备、原生结果及厂商传输未覆盖范围；反馈渠道、保留期、删除负责人确定 | 本 PR；设备执行单独安排，不接触用户旧数据 |
| QUALITY：签名版本关键链与稳定性验证 | P1 / 待验证 | 同一正式 APK 记录 Hash/证书/版本，API24、API37 各完成 Fresh 离线导入→阅读→答题→错题→自然到期 Review→重启保留、主题/大字与主要导航；XML/观察记录保留失败，设备异常与应用失败分开；未执行为 UNKNOWN。30 天周期不伪造到期 | DATA；设备窗口；签名全量回归另列后续范围 |
| CONTENT：初学者内容与题目语义抽审 | P1 / 待验证 | 16 章每章至少 2 KP 及其 4 题（合计至少 32 KP / 64 题），覆盖首尾章与难点章；14 站路径全部检查顺序/必选关系，322 术语全量做引用完整性检查并人工抽审至少 32 条；逐项列来源、答案解释/干扰项、歧义、勘误及复核人；严重错误为 0 才进入扩大试用评估。自动门禁不代替语义审阅 | 当前内容身份；人工复核人 |
| PILOT：5–10 人真实用户试用与复盘 | P1 / 准备完成、尚未招募 | 按[试用方案](pilot-plan.md)完成启动门槛、实际参与记录、退出/缺失分母、指标计数和脱敏复盘；结果只能是继续有界试用 / 整改后再试 / 证据不足；不宣称学习效果或商业需求已验证 | DATA；QUALITY 与 CONTENT 的 P1 阻断项清零或明确缩小范围；维护者启动登记 |

已创建的主 Issue（同根因反馈继续归入对应项）：

- [GOV #10：发布治理与历史缺口](https://github.com/jason131415/AgentGym/issues/10)
- [DATA #11：本地数据保护与退出核查](https://github.com/jason131415/AgentGym/issues/11)
- [QUALITY #12：正式签名包关键链验证](https://github.com/jason131415/AgentGym/issues/12)，依赖 #11
- [CONTENT #13：内容与题目语义抽审](https://github.com/jason131415/AgentGym/issues/13)
- [PILOT #14：真实用户试用](https://github.com/jason131415/AgentGym/issues/14)，依赖 #11、#12、#13 的启动门槛

跨项发现只保留一个主 Issue，其余通过依赖链接引用。

## AG-POST-01 完成与后续验收

本次交付限定为：事实核对、文档最小同步、可追踪 backlog、可执行试用方案和一个独立 PR。文档 diff/链接检查与 PR CI 单独报告；CI pending 不写 success。没有启动真实用户招募、设备测试、备份/迁移实现、内容修改或权限调整。后续缺陷修复须另开有范围的任务；合并 main、新 APK/Tag/Release、签名操作均未获本次授权。

## 本次本地验证

2026-10-26 已检查 9 份变更 Markdown 的相对链接（含 27 个新增本地链接）、details/代码块配对，新增及既有相对断链均为 0；逐段比对原 v1.2 发布登记与历史 CI 契约正文，原文保留。三个当前内容资产 SHA256 与冻结身份文件一致（3/3），独立计数为 16 章 / 78 小节 / 176 KP / 352 题。Source→Tag→main diff 均仅含 README / Release Notes 文档。`git diff --check` 通过，修改范围仅 README 与 docs Markdown。

上述是文档、来源身份和静态核对，未执行本地 Gradle/设备/签名回归。治理 PR 的新 CI 需按其提交另行读取，结果见 PR checks；不得沿用本页基线 main CI 作为 PR CI。
