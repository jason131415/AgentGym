# AgentGym

**从零开始，系统学会 AI Agent。**

AgentGym 是一款面向初学者的 Android 离线学习应用。它把 Datawhale 社区的开源教程 [Hello-Agents](https://github.com/datawhalechina/hello-agents)（锁定上游快照见 [jason131415/hello-agents](https://github.com/jason131415/hello-agents)）做成了可以按路径读完、练会、记牢的形式：课程随安装包内置，阅读、练习、错题复习和进度记录都发生在手机上，不联网、不注册也能用。

[![Release v1.4.1](https://img.shields.io/badge/release-v1.4.1-2563eb)](https://github.com/jason131415/AgentGym/releases/tag/v1.4.1)
[![Code License: Apache-2.0](https://img.shields.io/badge/code%20license-Apache--2.0-blue.svg)](LICENSE)
[![Content License: CC BY-NC-SA 4.0](https://img.shields.io/badge/content%20license-CC%20BY--NC--SA%204.0-lightgrey.svg)](CONTENT-LICENSE.md)
![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B-3ddc84)
![Offline-first](https://img.shields.io/badge/offline--first-0f766e)
![Kotlin](https://img.shields.io/badge/Kotlin-7f52ff)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-4285f4)

**[下载正式版 v1.4.1](https://github.com/jason131415/AgentGym/releases/tag/v1.4.1)** · [内置课程](#内置课程) · [版本状态](#版本状态) · [开源许可](#开源许可与内容致谢) · [开发文档](#开发文档)

> 本公开仓库以 `v1.4.1` 干净代码快照起步；早期开发历史与完整测试验收归档保留于私有归档仓 `AgentGym-archive`。欢迎通过 Issue 反馈使用问题或课程题目勘误。

## 界面预览

以下截图取自 **v1.4.0 开发预览**，展示的主要界面已纳入 **v1.4.1 正式版**。截图为测试设备上的示例，最终外观以正式安装包为准（详见[版本状态](#版本状态)）。

<table>
  <tr>
    <th align="center">首页 · 今天学什么</th>
    <th align="center">学习路径 · 本站进度</th>
    <th align="center">深色模式</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/readme/01-home-light.png" width="210" alt="首页展示推荐路径第 1 站、下一个知识点和成长足迹"></td>
    <td align="center"><img src="docs/screenshots/readme/02-path-progress-light.png" width="210" alt="首页展示 14 站学习路径、本站 8 步的完成情况"></td>
    <td align="center"><img src="docs/screenshots/readme/03-home-dark.png" width="210" alt="深色模式下的首页"></td>
  </tr>
  <tr>
    <th align="center">阅读 · 知识卡片</th>
    <th align="center">练习 · 随堂检验</th>
    <th align="center">阅读 · 误区与出处</th>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/readme/04-reader-light.png" width="210" alt="阅读页展示知识点标题、学习目标、正文与完成阅读按钮"></td>
    <td align="center"><img src="docs/screenshots/readme/05-practice-light.png" width="210" alt="随堂练习展示单选题干、四个选项与提交答案按钮"></td>
    <td align="center"><img src="docs/screenshots/readme/06-reader-note-light.png" width="210" alt="阅读页展示常见误解辨析、进阶补充与教材出处"></td>
  </tr>
</table>

截图取自测试设备，示例进度来自走查场景。

## 不只是读完

AI Agent 的资料不缺，缺的是读完之后真的会。AgentGym 把学习拆成一条有下一步的链子：

1. **按路径学。** 14 站推荐路径从「认识智能体」一直排到毕业设计，每站标出必读与选读；想自由安排时，也可以切回完整课程，按章节顺序读。
2. **读完就练。** 每个知识点后面都跟着随堂练习，提交后立刻判题，并给出这道题为什么这样选。
3. **错了知道错在哪。** 选错时不只是标红，而是说明这个选项背后的理解偏差——把「看起来对」和「实际成立」区分开。
4. **到期再回来。** 答错的知识点自动进入 1 / 3 / 7 / 30 天复习计划；错题历史单独保存，不会因为复习完成就消失。

阅读进度、练习正确率和掌握度是三个独立指标，不会互相冒充。

## 核心能力

- **学习路径**　14 站推荐路径（79 个必读 + 97 个选读知识点）与完整课程路径一键切换，两条路径共用同一套知识点、练习和学习记录。*（v1.4.1 正式版）*
- **结构化课程**　16 章 / 78 小节 / 176 个知识点，正文按卡片呈现段落、列表、代码与表格，自动恢复阅读位置，文末标注教材出处。
- **知识点练习**　随堂练习即时判题并展示答案解析，支持随机练习与未完成会话恢复；1.4.1 课程每个知识点固定 2 道题，干扰项附误解解析。
- **错题与复习**　错题独立成册，记录每次答错；答错后按 1 / 3 / 7 / 30 天固定间隔进入复习，查看到期、即将到期与已完成。
- **进度追踪**　知识地图展示课程结构与前置关系；阅读进度、练习正确率、掌握度、累计学习时长分开统计；章节测试 80 分通过，附薄弱知识点。
- **学习工具**　收藏知识点、写笔记、高亮正文块；离线搜索课程与笔记，直接跳回对应知识点或正文位置。

## 内置课程

课程以 Datawhale 开源项目 [Hello-Agents](https://github.com/datawhalechina/hello-agents) 中文版为基础改写（构建校验锁定快照见 [jason131415/hello-agents](https://github.com/jason131415/hello-agents)），面向没有 AI 工程背景的读者：术语先解释再用，例子尽量落在生活场景里。

**v1.4.1 正式版**（Tag `v1.4.1`）内置的初学者教学版本：

| 项目 | 内容 |
| --- | --- |
| 章节 | 16 章 / 78 小节 |
| 知识点 | 176 个，单个约 4–10 分钟 |
| 练习 | 352 道，每知识点 2 道，干扰项逐个附误解解析 |
| 推荐路径 | 14 站，覆盖全部 176 个知识点（79 必读 + 97 选读） |
| 术语表 | 322 条，中英对照，含出处知识点 |

课程从「什么是智能体」讲起，经过大语言模型、框架、记忆、上下文工程、训练与评估，最后落到三个毕业项目和一个毕业设计。

历史正式版 v1.2.0 内置的是上一版 Hello-Agents 全课程：同样是 16 章 / 78 小节 / 176 个知识点，配 369 道题（单选、多选、判断与情景题），没有推荐路径和术语表。

## 下载与安装

当前正式版为 **v1.4.1**（2026-10-26 发布，versionCode 11）。

**[→ 下载正式签名 APK：AgentGym-1.4.1.apk](https://github.com/jason131415/AgentGym/releases/tag/v1.4.1)**

- 系统要求：Android 7.0（API 24）及以上；APK 大小 **13,226,587 字节**（约 12.6 MiB）。
- 同一 Release 提供 `AgentGym-1.4.1.apk.sha256` 和 `AgentGym-1.4.1-metadata.json`，可验证安装包 SHA-256、签名证书与构建来源。
- APK SHA-256：`c7b0ce225563f838c8ffdfb8be4e1bb5cdd4390530b97164bce040bfb304e727`。
- 新用户：下载 APK → 按 Android 系统提示授权安装来源 → 安装并打开；课程随包内置，无须账号或联网。
- **v1.2.0 用户注意**：本版课程和题库已重做，**不承诺旧学习数据无损迁移**。建议卸载旧版后全新安装，但卸载会永久清除本地进度、笔记及练习记录；如需保留旧记录，请暂不卸载。没有云端恢复服务，也不将旧版原地升级视为已验证路径。

详见 [v1.4.1 正式发布说明](docs/release-notes/1.4.1.md)。

## 版本状态

| 对比项 | v1.2.0 历史正式版 | v1.4.1 当前正式版 |
| --- | --- | --- |
| 状态 | 2026-10-19 正式发布 | **2026-10-26 正式发布** |
| 版本 | 1.2.0 / versionCode 7 / DB 10 | 1.4.1 / versionCode 11 |
| 代码位置 | 历史 Tag `v1.2.0` | 发布 Tag [`v1.4.1`](https://github.com/jason131415/AgentGym/tree/v1.4.1) |
| 下载 | [Releases v1.2.0](https://github.com/jason131415/AgentGym/releases/tag/v1.2.0) | [Releases v1.4.1](https://github.com/jason131415/AgentGym/releases/tag/v1.4.1) |
| 首页 | v1.2.0 首页 | 成长型首页（本文截图预览） |
| 课程 | Hello-Agents 全课程，369 题 | 初学者改写课程，352 题 + 14 站路径 + 术语表 |

**发布可追溯性**：v1.4.1 正式签名 APK 构建自私有归档仓的冻结提交 `7e6428318f2f3c2879bb34be1efdb0fd34044658`；当前公开仓库以该正式版本代码及文档快照起步，并在 [v1.4.1 Release](https://github.com/jason131415/AgentGym/releases/tag/v1.4.1) 提供完全一致（字节与 SHA-256 相同）的签名安装包。UI 截图源于 v1.4.0 开发预览，正式能力与已验收边界以 [Release Notes](docs/release-notes/1.4.1.md) 为准。

## 隐私与离线

- 应用未声明 `android.permission.INTERNET`，课程随包内置，阅读、练习、复习与搜索全部离线完成。
- 学习数据（阅读进度、答题记录、错题、复习计划、掌握度、笔记与高亮）只保存在本机，不上传，也没有账号体系。
- `allowBackup="false"`，系统备份已关闭。卸载应用或清除应用数据会永久删除学习记录。

详见[隐私说明](docs/privacy.md)。

## 开源许可与内容致谢

本仓库采用**代码与课程内容分离的双许可模式**（详见 [NOTICE](NOTICE)）：

- **应用源代码与构建工具**：采用 **[Apache License 2.0](LICENSE)** 开源许可。
- **内置课程内容与题库**：改编自 Datawhale 社区开源教程 **[Hello-Agents](https://github.com/datawhalechina/hello-agents)**，版权归 **Hello-Agents / Datawhale contributors** 所有，按 **[CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)**（署名—非商业性使用—相同方式共享 4.0 国际）使用与共享，详见 [CONTENT-LICENSE.md](CONTENT-LICENSE.md) 与 [内容来源与许可](docs/content-attribution.md)。课程内容不可用于商业用途；如基于本应用源码开发商业产品，请移除并替换 Hello-Agents 课程资产。

欢迎参与代码改进或提交课程/题目勘误，详见 [CONTRIBUTING.md](CONTRIBUTING.md)。

## 开发文档

Kotlin · Jetpack Compose / Material 3 · Room · Coroutines / Flow · Hilt；minSdk 24，targetSdk 37，依赖版本集中在 `gradle/libs.versions.toml`。

| 文档 | 内容 |
| --- | --- |
| [架构说明](docs/architecture.md) | 分层结构、数据流与基础设计决策 |
| [开发指南](docs/development.md) | 环境搭建、构建、测试与 Windows 路径注意事项 |
| [内容导入](docs/content-import.md) | 内容包 Schema、校验与原子导入契约 |
| [Release Notes 1.2.0](docs/release-notes/1.2.0.md) | 历史正式版功能、升级与数据说明 |
| [Release Notes 1.4.1](docs/release-notes/1.4.1.md) | 当前正式版亮点、签名校验与验收边界 |
| [发布后治理](docs/post-release-governance.md) | 当前事实、历史边界与治理 backlog |
| [小规模试用方案](docs/pilot-plan.md) | 5–10 人 / 7–14 天，反馈、指标与退出规则；尚未启动 |

```bash
git clone https://github.com/jason131415/AgentGym.git
cd AgentGym
./gradlew assembleDebug
```
