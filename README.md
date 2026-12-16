<div align="center">

# AgentGym

### 从零开始、系统学会 AI Agent 的离线优先 Android 学习应用：按路径读完、随堂练会、到期记牢

**简体中文** | [English](README.en.md)

[![Android CI](https://github.com/jason131415/AgentGym/actions/workflows/android-ci.yml/badge.svg)](https://github.com/jason131415/AgentGym/actions/workflows/android-ci.yml)
[![Release v1.4.1](https://img.shields.io/badge/Release-v1.4.1-2563eb)](https://github.com/jason131415/AgentGym/releases/tag/v1.4.1)
[![Code License: Apache-2.0](https://img.shields.io/badge/Code%20License-Apache--2.0-blue.svg)](LICENSE)
[![Content License: CC BY-NC-SA 4.0](https://img.shields.io/badge/Content%20License-CC%20BY--NC--SA%204.0-64748b.svg)](CONTENT-LICENSE.md)
[![Android 7.0+](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3DDC84?logo=android&logoColor=white)](app/build.gradle.kts)
[![Kotlin + Compose](https://img.shields.io/badge/Kotlin-Jetpack%20Compose%20%2F%20M3-7F52FF?logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![Offline-first](https://img.shields.io/badge/Offline--First-No%20INTERNET%20Permission-0F766E)](docs/privacy.md)
[![Course: 176 KPs / 352 Questions](https://img.shields.io/badge/Course-176%20KPs%20%C2%B7%20352%20Questions-4353E5)](#内置课程与内容体系)

[为什么做它](#为什么做agentgym) · [学习闭环](#端到端离线学习闭环) · [核心亮点](#核心亮点) · [实景展示](#产品实景展示) · [快速上手](#快速上手) · [内置课程](#内置课程与内容体系) · [系统架构](#系统架构与目录结构) · [Roadmap](#roadmap) · [参与贡献](#参与贡献)

<br />

<img src="docs/images/hero-showcase.png" alt="AgentGym 首页推荐路径、本站进度与深色模式全景预览" width="96%" />

</div>

---

## 为什么做「AgentGym」？

AI Agent 的文章、教程和视频从不缺，初学者真正卡住的往往不是“找不到资料”，而是**“收藏了一堆长文却一直没读完，读完了也不知道自己到底懂没懂，过两周又全忘光”**。在手机上看 GitHub Markdown 或网页教程，经常还要忍受断网打不开、排版拥挤、没有随堂练习、更没有错题追踪。

**AgentGym** 是一款**零联网权限、零账号体系、离线优先**的 Android 原生学习应用（Kotlin + Jetpack Compose / Material 3）。它基于 Datawhale 开源教程 **[Hello-Agents](https://github.com/datawhalechina/hello-agents)** 面向零工程背景读者重塑成完整的移动学习闭环，课程随安装包内置，打开就能学：

| 自学 AI Agent 常见痛点 | AgentGym 的工程化解法 |
|---|---|
| 教程动辄十几章、几十万字，不知道从哪开始，中途容易放弃 | **14 站初学者推荐路径**：将 176 个知识点拆解为 79 必读 + 97 选读，首页直接指明下一步；想按传统顺序读时一键切换完整 16 章课程，两套路径共享进度 |
| 看完文字觉得“好像懂了”，一到实际场景还是分不清概念边界 | **读完即练 + 干扰项误解解析**：每个知识点紧跟 2 道随堂练习（共 352 题），答错时不是简单标红，而是逐项拆解“为什么这个选项看起来对、实际不成立” |
| 刷完题就忘，错题没有沉淀，进度条把“点开过”伪装成“已掌握” | **1 / 3 / 7 / 30 天间隔复习 + 三指标严格隔离**：答错自动排入复习计划，错题独立成册永久留存；阅读完成、练习正确率与掌握度分开核算，互不冒充 |
| 担心在线学习平台广告弹窗、账号绑定或学习记录上传云端 | **彻底离线优先**：Manifest 不声明 `android.permission.INTERNET`，零统计/广告/崩溃/网络 SDK，`allowBackup="false"`，所有进度、笔记与高亮 100% 留在本机 |
| 课程迭代更新时最怕把用户历史答题、笔记和高亮一起冲掉 | **用户数据与内容表严格解耦**：Room3 数据库中用户表禁止对内容表建立外键级联删除，采用稳定逻辑 ID + 答案/正文快照冻结，内容升级不丢学习历史 |

---

## 端到端离线学习闭环

```mermaid
flowchart LR
    A["1. 按路径起步<br/>14 站推荐路径 / 完整 16 章<br/>首页直达下一知识点"] --> B["2. 卡片式阅读<br/>6 类结构化正文块<br/>自动恢复位置 · 术语速查"]
    B --> C["3. 随堂即时检验<br/>每知识点 2 道题<br/>干扰项逐个附误解解析"]
    C --> D["4. 错题与间隔复习<br/>错题独立成册留存<br/>1 / 3 / 7 / 30 天定时复查"]
    D --> E["5. 掌握度与沉淀<br/>知识地图 · 章节综合测试<br/>收藏 / 笔记 / 高亮 / 离线搜索"]
```

---

## 核心亮点

- **专为初学者重写的路径化学习体验**：
  - 首页聚焦「今天学什么」，直出当前站点、步骤进度与下一步知识点，消除打开 App 后的选择疲劳；
  - 支持 **14 站推荐路径**（先抓主干，选读不阻塞主线）与 **完整课程路径** 一键切换，共用同一套进度与答题记录；
  - 支持浅色 / 深色模式一键切换，适配系统字体缩放（含 1.3× 大字走查），阅读页自动保存并恢复阅读位置。
- **读、练、错、复四环紧扣且指标诚实**：
  - **显式完成阅读**：不会因为滑到底部就悄悄标记已读，只有主动点击「完成阅读」才计入完成状态；
  - **随堂练习 + 随机练习 + 章节测试**：支持未完成会话恢复、确定性选项顺序、答案快照留存；章节测试 80 分通过并定位薄弱知识点；
  - **错题历史独立成册**：记录每一次答错上下文，不会因为后续复习做对而被覆盖抹除；错题自动进入 `1 / 3 / 7 / 30` 天复习队列。
- **顺手的本地学习工具箱**：
  - 内置 **322 条中英对照术语表**（含出处知识点），阅读时随时查词；
  - 支持知识点收藏、正文块级高亮与学习笔记，以及毫秒级**全课程 + 笔记离线搜索**，点击结果直接跳转回对应知识点与正文锚点。
- **严谨的内容包契约与数据工程**：
  - 课程资产遵循声明式 JSON Schema（`docs/content-schema/`），导入前执行严格解析、完整性业务校验与 **Canonical SHA-256** 字节校验，单事务原子替换；
  - 历史内容构建流水线提供确定性构建与上游 `SourceRef` 坐标核验，CI 自动门禁覆盖内容、单测、Lint、Debug/Release 构建与 APK 静态核验。

---

## 产品实景展示

顶部总览图展示了 **成长型首页（当前站点与下一步任务）**、**14 站路径推进状态** 与 **Material 3 深色模式**。

下图展示了核心学习链路：**结构化知识卡片阅读页（学习目标 + 术语/收藏入口）**、**随堂练习即时判题** 与 **常见误解辨析及教材出处标注**：

<div align="center">
  <img src="docs/images/features-reader-practice.png" alt="AgentGym 知识卡片阅读、随堂检验与误区出处辨析预览" width="96%" />
</div>

> 截图取自测试设备（v1.4.0 开发预览，核心界面已完整纳入 v1.4.1 正式版）；如需单张原图，可在 [`docs/screenshots/readme/`](docs/screenshots/readme/) 查看。

---

## 快速上手

### 方式 A：普通学习者（30 秒直接装机）

1. 前往 **[AgentGym v1.4.1 Release 页面](https://github.com/jason131415/AgentGym/releases/tag/v1.4.1)** 下载正式签名安装包 **`AgentGym-1.4.1.apk`**（约 **12.6 MiB**，支持 **Android 7.0 / API 24+**）。
2. 在手机上按系统提示允许安装来源并完成安装，打开即可离线开始学习，无需注册账号或联网。
3. 如需核验安装包完整性，可对照同一 Release 附带的 `AgentGym-1.4.1.apk.sha256` 与 `AgentGym-1.4.1-metadata.json`：
   - APK SHA-256：`c7b0ce225563f838c8ffdfb8be4e1bb5cdd4390530b97164bce040bfb304e727`
   - 生产证书身份见 [docs/production-signing-identity.md](docs/production-signing-identity.md)

<details>
<summary>旧版 v1.2.0 用户升级说明与版本对比（点击展开）</summary>

- **升级注意**：v1.4.1 对内置课程与题库进行了面向初学者的全面重写，**不承诺 v1.2.0 → v1.4.1 旧学习数据无损迁移**。建议卸载旧版后全新安装（注意：卸载会永久清除本地进度、笔记与练习记录；如需保留旧记录请暂不卸载）。

| 对比项 | v1.2.0（历史归档版） | v1.4.1（当前正式版） |
| --- | --- | --- |
| 版本 / 数据库 | 1.2.0 / versionCode 7 / DB 10 | **1.4.1 / versionCode 11 / DB 11** |
| 首页与路径 | 章节目录首页 | **成长型首页 + 14 站推荐路径** |
| 内置课程 | Hello-Agents 原版全课程（369 题） | **初学者改写课程（352 题 + 误解解析 + 322 术语表）** |
| 详细发布说明 | [Release Notes 1.2.0](docs/release-notes/1.2.0.md) | [Release Notes 1.4.1](docs/release-notes/1.4.1.md) |

</details>

### 方式 B：开发者（5 分钟本地构建运行）

#### 环境要求
- **Android Studio**（最新稳定版）与 **JDK 17**
- **Android SDK Platform 37** & **Build-Tools 37**（仪器化测试需 API 24+ 模拟器或真机）
- **Python 3.10+**（用于运行内容构建与契约校验脚本）

> **Windows 用户提示**：请务必将仓库克隆在**纯 ASCII 路径**（例如 `C:\dev\AgentGym`），避免 Windows 下 JDK `@argfile` 对中文路径的编码问题导致测试报 `ClassNotFoundException`（详见 [开发指南](docs/development.md)）。

```bash
# 1. 克隆公开仓库
git clone https://github.com/jason131415/AgentGym.git
cd AgentGym

# 2. 校验当前初学者课程资产与字节身份
python scripts/verify-current-content.py --out build/content/beginner-full-v1.0.json

# 3. 运行 JVM 单元测试、Lint 并构建 Debug APK
./gradlew testDebugUnitTest lintDebug assembleDebug
```

构建完成后，Debug 安装包位于 `app/build/outputs/apk/debug/app-debug.apk`。无签名环境变量时 `./gradlew assembleRelease` 会输出未签名 Release 包；正式签名构建方式见 [docs/release-signing.md](docs/release-signing.md)。

---

## 内置课程与内容体系

内置课程以 Datawhale 社区开源教程 **[Hello-Agents](https://github.com/datawhalechina/hello-agents)** 中文版为基础改写（构建校验锁定上游快照见 [jason131415/hello-agents](https://github.com/jason131415/hello-agents)）：先用生活化类比讲清直觉，再落到架构与工程边界，从「什么是智能体」一路学到三大毕业项目与毕业设计。

| 内容维度 | v1.4.1 当前内置规模 | 说明 |
| --- | --- | --- |
| 课程结构 | **16 章 / 78 小节** | 覆盖智能体基础、LLM、框架、记忆、上下文工程、训练评估与实战项目 |
| 知识点卡片 | **176 个知识点** | 单个阅读约 4–10 分钟，含段落、列表、提示框、代码与表格 6 类内容块 |
| 随堂题库 | **352 道练习题** | 每知识点固定 2 题，所有干扰项均附具体误解解析 |
| 推荐路径 | **14 站学习路径** | 完整覆盖全部 176 个知识点（79 必读 + 97 选读），支持与全课程随时切换 |
| 术语表 | **322 条术语** | 中英对照释义，支持直达对应出处知识点 |

---

## 系统架构与目录结构

客户端遵循严格的单向分层架构：**Compose UI → ViewModel → Repository → Room3 / DataStore / Assets**，UI 层不直接接触 DAO 或原始 JSON。

```text
AgentGym/
├── .github/
│   ├── workflows/android-ci.yml      # 全量 CI：内容校验、上游核验、单测、Lint、构建与 APK 静态门禁
│   └── ISSUE_TEMPLATE/               # Bug 反馈与课程/题目勘误模板
├── app/
│   ├── build.gradle.kts              # minSdk 24 / targetSdk 37 / 环境变量签名隔离配置
│   └── src/
│       ├── main/
│       │   ├── assets/content/       # 随包内置课程 JSON、14 站学习路径与 322 术语表
│       │   └── java/com/jason/agentgym/
│       │       ├── core/             # database (Room3 + 显式 Migration)、navigation、ui/theme、components
│       │       ├── data/             # content 导入与校验、DAO、Repository 实现、DataStore
│       │       ├── domain/           # 练习判题、复习调度、掌握度核算、搜索与学习工具领域模型
│       │       └── feature/          # home / learn / reader / practice / review / map / search / profile / about
│       ├── test/                     # 34 个 JVM 单元测试文件
│       └── androidTest/              # 45 个仪器化测试（含多版本 Migration 与内容更新保护回归）
├── content-src/                      # 初学者课程作者源（beginner-full/）与历史来源锁（hello-agents/）
├── tools/                            # 确定性内容构建器、Schema/教学质量门禁与单元测试
├── scripts/                          # 资产字节身份核验、RC 打包与静态校验脚本及契约测试
├── docs/                             # 架构、开发指南、内容契约、隐私说明、Release Notes 与实景图
├── LICENSE                           # 应用源代码许可（Apache-2.0）
├── CONTENT-LICENSE.md                # 内置课程内容许可（CC BY-NC-SA 4.0）
├── NOTICE                            # 双许可边界与版权声明
├── CONTRIBUTING.md                   # 开源贡献指南
└── SECURITY.md                       # 安全漏洞披露与离线隐私架构说明
```

---

## 本地开发与验证

```bash
# 1. 内容流水线与合约测试
python -m unittest discover -s tools/content_pipeline/tests
python -m unittest discover -s tools/content_final2/tests -v
python scripts/verify-current-content.py --out build/content/beginner-full-v1.0.json
python scripts/verify-historical-final2.py --out build/content/historical-final2.json
python -m unittest discover -s scripts/tests -v

# 2. Android 单元测试、Lint 与打包
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew lintRelease assembleRelease

# 3. 仪器化测试（需已连接 API 24+ 模拟器或真机）
./gradlew connectedDebugAndroidTest
```

### 核心文档索引

| 文档 | 内容 |
| --- | --- |
| [架构说明](docs/architecture.md) | 分层结构、数据流与核心设计决策 |
| [开发指南](docs/development.md) | 环境搭建、构建、测试矩阵与 Windows 路径说明 |
| [内容导入契约](docs/content-import.md) | 内容包 Schema、完整性校验与原子导入机制 |
| [CI 内容契约](docs/ci-content-contract.md) | 运行时资产字节身份与自动化校验门禁 |
| [Release Notes 1.4.1](docs/release-notes/1.4.1.md) | v1.4.1 功能亮点、签名校验与验收边界 |
| [发布后治理](docs/post-release-governance.md) | 发布基线、历史边界与后续治理 backlog |
| [小规模试用方案](docs/pilot-plan.md) | 5–10 人 / 7–14 天真实试用反馈与退出规则 |
| [隐私说明](docs/privacy.md) | 本机存储明细、零网络权限与数据删除边界 |

---

## Roadmap

- [x] 离线优先 Android 原生架构（Kotlin + Jetpack Compose / Material 3 + Room3 + Hilt + Navigation3）
- [x] Hello-Agents 初学者全课程改写（16 章 / 78 小节 / 176 KP / 352 题 / 干扰项误解解析 / 322 术语表）
- [x] 14 站推荐路径与完整课程双路径切换 + 成长型首页与深色模式
- [x] 错题独立成册、1 / 3 / 7 / 30 天间隔复习、章节综合测试与三指标独立统计
- [x] 收藏、块级高亮、笔记与离线全量搜索 + 生产签名 v1.4.1 公开发布与全量 Android CI
- [ ] 推进初学者 176 知识点与 352 道练习题的社区语义抽审与勘误迭代
- [ ] 完成 5–10 人小规模真实用户试用与设备稳定性长期回归
- [ ] 支持本机学习记录的离线 JSON 导入 / 导出备份（换机不丢进度）
- [ ] 基于声明式内容包 Schema 扩展更多开放课程包导入能力

---

## 参与贡献

欢迎提交 Issue 反馈使用问题、为 352 道练习题与课程正文提交勘误，或发起 Pull Request 改进客户端与工具链！提交前请先阅读：

- 贡献指南与提交流程：[CONTRIBUTING.md](CONTRIBUTING.md)
- 安全与隐私策略：[SECURITY.md](SECURITY.md)
- 工程约束与核心不变量：[AGENTS.md](AGENTS.md)

如果 AgentGym 帮你更系统、更安心地学会了 AI Agent，欢迎点一个 **Star** 支持！

---

## 隐私承诺、开源许可与致谢

- **零联网隐私承诺**：本应用不声明 `android.permission.INTERNET`，无账号系统、无任何统计/广告/崩溃/网络 SDK，学习记录 100% 存储在你的手机本地（详见 [隐私说明](docs/privacy.md)）。
- **仓库归档说明**：本公开仓库以 `v1.4.1` 干净代码快照起步，v1.4.1 正式签名 APK 与原始冻结发布逐字节一致；早期完整开发提交历史与过程验收归档保留于私有归档仓 `AgentGym-archive`。
- **双许可说明**（详见 [NOTICE](NOTICE)）：
  - **应用源代码、构建脚本与工具**：基于 **[Apache License 2.0](LICENSE)** 开源。
  - **内置课程内容、学习路径、术语表与题库**：改编自 Datawhale 社区开源项目 **[Hello-Agents](https://github.com/datawhalechina/hello-agents)**，版权归 **Hello-Agents / Datawhale contributors** 所有，遵循 **[CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/)**（署名—非商业性使用—相同方式共享 4.0 国际），详见 [CONTENT-LICENSE.md](CONTENT-LICENSE.md) 与 [内容来源与许可](docs/content-attribution.md)。课程内容**不可用于商业用途**；如基于本应用源码开发商业产品，请移除并替换 Hello-Agents 课程资产。
