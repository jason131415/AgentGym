# AgentGym 内容来源与许可

## 当前内置内容

**AgentGym v1.4.1**（2026-10-26 核对）内置面向初学者改写的 Hello-Agents 全课程：

- 课程：Hello-Agents（`hello-agents.zh-cn`），内容版本 `4.0-beginner-full.2`
- 结构：16 章 / 78 小节 / 176 KP / **352 题**（每 KP 2 题）
- 内容包：`app/src/main/assets/content/hello-agents/beginner-full-v1.0.json`
- 配套：`app/src/main/assets/content/beginner/learning-path.json`（14 站）与 `beginner-terms.json`（322 术语，同目录）
- 初学者作者源：`content-src/beginner-full/`；构建与来源映射：`tools/content_ag3/build_full_pack.py`、`course_source.py`；当前字节身份：`scripts/current-content-identity.json`

原 369 题的 `hello-agents-full-v3.0.json` 属于历史课程基线，不能作为当前运行时课程统计。当前生产与核对入口见[CI 内容契约](ci-content-contract.md)。

## 来源与历史锁定

- 原始上游项目（Datawhale 官方）：<https://github.com/datawhalechina/hello-agents>
- 本仓库构建与校验所用固定快照仓库：<https://github.com/jason131415/hello-agents>
- 分支：`main`
- 固定 upstream commit：`5caceca4e4c9a3d25cd14627881436953f4d6912`
- 源文件：`docs/chapter1` – `docs/chapter16` 下的中文章节 Markdown

以下为原课程来源锁定记录；初学者版本复用原课程结构、已接受 pilot 与新作者源，新增 KP/题目 SourceRef 映射到仓库内原章 JSON，`sourceSha` 语义见 `course_source.py`，不能将旧上游锁验证直接算作新改写内容的逐句语义验收。抽审列入[发布后 backlog](post-release-governance.md)。

历史 Ch1–Ch16 中文来源均经过 `content-src/hello-agents/source-lock-*.json` 的 **SourceRef** 验证（repository commit + 文件 Git blob SHA + 行号范围 + heading path），由 `tools/content_pipeline` 生产流水线核对，见 [内容生产流水线](content-pipeline.md)（历史 P4-03 原始校验证据归档于私有归档仓 `AgentGym-archive` 的 `docs/evidence/p4-03/`）。

## Attribution

内容改编自 Hello-Agents 项目，版权归原始作者：

> Hello-Agents / Datawhale contributors

## License

> CC BY-NC-SA 4.0（知识共享 署名-非商业性使用-相同方式共享 4.0 国际）

本仓库**不自行重新解释或改写该许可证**；使用、分发或再创作本课程内容前，请阅读并遵守 CC BY-NC-SA 4.0 原文条款（<https://creativecommons.org/licenses/by-nc-sa/4.0/>）。

课程许可与 AgentGym 应用源代码许可分离管理：应用源代码采用 [Apache License 2.0](../LICENSE)，内置课程与题库内容采用 [CC BY-NC-SA 4.0](../CONTENT-LICENSE.md)（详见 [NOTICE](../NOTICE)）。初学者改写完整保留原始作者署名与内容许可。
