# P5-02 V1.1 Learning Tools — Requirements & Architecture Freeze（SSOT）

> 本文档是 P5-02（V1.1 Learning Tools）的**唯一产品 / 架构 SSOT**。
> P5-02A 只冻结需求与架构，**不实现任何代码**：禁止修改数据库、版本号，禁止开始 P5-02B。
> 本文档冻结的范围：收藏、笔记、高亮、全文搜索、数据生命周期、导航与 UI 入口、DB v9 计划、后续开发批次、验收标准。

## 1. P5-02 总体产品原则

P5-02 = **V1.1 Learning Tools**。

目标：让 AgentGym 从「学习 / 练习 / 复习」闭环，增加用户自己的「**整理 / 标记 / 找回**」能力。

保持以下产品边界（硬约束，P5-02 全阶段有效）：

- **Offline-first**
- **无账号**
- **无云同步**
- **无 INTERNET permission**
- **无 AI 搜索**
- **无服务端搜索**
- **用户学习工具数据全部本机持久化**
- **卸载应用仍会删除本地用户数据**（不改变既有隐私边界，`allowBackup=false` 保持）
- **不改变 Mastery v1**
- **不改变 Review 1/3/7/30**
- **不改变 Chapter Test pass=80**
- **不改变 Practice 判题**
- **不改变 Reading completion**
- **不改变当前 Full Course 内容**
- **不改变现有 5 Tab**

## 2. 收藏需求冻结

V1.1 收藏的粒度固定为 **Knowledge Point**。

不是：Chapter、Section、Card、Question、单个 Block。

语义：

- 一个 `knowledgePointId` 最多存在一个收藏状态（toggle）。
- Reader 顶部提供**收藏 / 取消收藏**操作。
- 收藏后可从「学习工具 > 收藏」查看。
- 排序：**最近收藏优先**（按收藏时间倒序，稳定回退 updatedAt DESC）。

收藏记录必须保存足够的 snapshot，保证：

- 即使以后课程内容版本更新、知识点暂时不存在，用户收藏记录也**不能因为 Content replace 被级联删除**。
- 如果当前课程仍存在该 `knowledgePointId`：允许点击进入 Reader。
- 如果当前课程已经不存在：仍显示历史 snapshot，**明确标记「历史内容 / 当前课程中不可用」**，此时**不允许跳转到不存在的 Reader**。

## 3. 笔记需求冻结

V1.1 笔记粒度固定为 **Content Block**。

规则：

- 一个 `blockId` 最多一条用户笔记。
- 支持：**创建 / 查看 / 编辑 / 删除**。
- 笔记内容：**纯文本**。

不做（V1.1）：Markdown 编辑器、富文本、图片、附件、语音、多条 thread、AI 总结、云同步。

交互：

- Reader 每个内容 Block 提供「添加笔记」。
- 已有笔记时显示「编辑笔记」。
- Reader 中存在**轻量笔记状态提示**（note indicator），但不能破坏正文阅读体验。

「学习工具 > 笔记」展示所有笔记。排序：**updatedAt DESC**。

笔记必须保存：

- 当前 anchor ids（`blockId` / `knowledgePointId` / `cardId`）
- 用户 `noteText`
- 原内容 snapshot（标题 + block 可读文本）
- `contentVersion`
- `createdAt`
- `updatedAt`

课程更新后：用户笔记**不能被删除**。

- 如果 `blockId` 当前仍存在：允许定位到当前 Reader 对应 Block。
- 如果 `blockId` 已不存在：仍显示笔记 + 原始内容 snapshot，**标记「历史内容」**，不允许定位到失效 anchor。

## 4. 高亮需求冻结

**重要：P5-02 V1.1 高亮采用 BLOCK-LEVEL HIGHLIGHT**，即「高亮此段 / 取消高亮」，**不是任意字符 range 选中**。

原因（写入设计文档，作为实现依据）：

- 当前课程 Reader 原生以稳定 `ContentBlock.id` 为内容单元；
- Block-level 高亮能够：
  1. 与当前数据模型天然对应；
  2. 保持 **stable anchor**；
  3. 简化 **Activity recreate / restart 恢复**；
  4. 更可靠地保护 content update 后的用户数据；
  5. 避免字符 offset 在课程文本更新后失效；
  6. 避免 Compose 文本 selection 与多 Block 类型带来的不稳定行为。

**任意文字范围高亮：OUT OF SCOPE FOR V1.1**，可作为未来增强。

所有六类 Reader Block 均允许整块高亮：

- `paragraph`
- `bullet_list`
- `numbered_list`
- `callout`
- `code`
- `table`

交互：

- 高亮后，Reader 对整个 Block 提供**明确但不刺眼的高亮背景**。
- 再次操作：**取消高亮**。
- 「学习工具 > 高亮」展示高亮历史，排序：**最近高亮优先**。
- 课程更新 / block 删除后的历史保护规则与笔记一致（见 §6、§7）。

## 5. 数据模型冻结（P5-02B 目标模型）

P5-02A **不实际创建 Entity**，仅在本文档冻结 P5-02B 的目标模型。

计划：**DB v8 → v9**，新增三个 **USER-owned tables**：

### 5.1 `user_knowledge_favorite`

建议字段：

| 字段 | 类型 | 约束 |
| --- | --- | --- |
| `knowledgePointId` | TEXT | PRIMARY KEY |
| `knowledgePointTitleSnapshot` | TEXT | NOT NULL |
| `sectionTitleSnapshot` | TEXT | 可空 |
| `chapterTitleSnapshot` | TEXT | 可空 |
| `contentVersion` | TEXT | NOT NULL |
| `createdAt` | INTEGER | NOT NULL |
| `updatedAt` | INTEGER | NOT NULL |

### 5.2 `user_block_note`

建议字段：

| 字段 | 类型 | 约束 |
| --- | --- | --- |
| `blockId` | TEXT | PRIMARY KEY |
| `knowledgePointId` | TEXT | NOT NULL |
| `cardId` | TEXT | NOT NULL |
| `knowledgePointTitleSnapshot` | TEXT | NOT NULL |
| `cardTitleSnapshot` | TEXT | NOT NULL |
| `blockTypeSnapshot` | TEXT | NOT NULL |
| `blockTextSnapshot` | TEXT | NOT NULL |
| `noteText` | TEXT | NOT NULL |
| `contentVersion` | TEXT | NOT NULL |
| `createdAt` | INTEGER | NOT NULL |
| `updatedAt` | INTEGER | NOT NULL |

### 5.3 `user_block_highlight`

建议字段：

| 字段 | 类型 | 约束 |
| --- | --- | --- |
| `blockId` | TEXT | PRIMARY KEY |
| `knowledgePointId` | TEXT | NOT NULL |
| `cardId` | TEXT | NOT NULL |
| `knowledgePointTitleSnapshot` | TEXT | NOT NULL |
| `cardTitleSnapshot` | TEXT | NOT NULL |
| `blockTypeSnapshot` | TEXT | NOT NULL |
| `blockTextSnapshot` | TEXT | NOT NULL |
| `contentVersion` | TEXT | NOT NULL |
| `createdAt` | INTEGER | NOT NULL |
| `updatedAt` | INTEGER | NOT NULL |

可以为 `knowledgePointId`、`cardId`、`updatedAt` 增加必要 index（具体索引由 P5-02B 在实现时按查询路径确定，但必须覆盖上述三列的查询需求）。

## 6. User-data architecture contract

这三个新表必须定义为 **USER-OWNED DATA**，严格遵守现有 AgentGym 用户数据生命周期规则。

**禁止**对以下 Content tables 建立 ForeignKey：

- `knowledge_point`
- `learning_card`
- `content_block`
- `chapter`
- `section`
- `course`
- `content_package`

**禁止** `ON DELETE CASCADE`。

原因：课程内容 replace / `contentVersion` 更新，**不得删除用户自己的收藏、笔记、高亮**。只保存 stable logical ids + snapshots。

Content update 后：

1. **当前 anchor 存在** → 可以继续打开当前内容。
2. **当前 anchor 不存在** → 保留用户记录和 snapshot；UI 标记历史内容；**不 crash；不自动删除**。

## 7. Snapshot 规则

- snapshot 是用户创建收藏 / 笔记 / 高亮时，对**可读上下文**的保护。
- snapshot **不作为当前课程内容 SSOT**。
- 正常情况下，当前 Content 数据是 Reader 展示的权威。
- snapshot 只用于：
  - anchor 已删除；
  - `contentVersion` 已变化后的历史上下文；
  - 学习工具列表中的稳定摘要。
- `blockTextSnapshot` 必须是**用户可读的 normalized display text**，而不是 raw JSON。
- 对 `bullet_list` / `numbered_list` / `table`，需要在后续实现中转换为可读文本 snapshot（例如：列表项以「·」前缀逐行拼接；表格以行列文本拼接为可读摘要）。

## 8. 数据删除语义

- **收藏**：toggle remove。
- **笔记**：必须**显式删除确认**。
- **高亮**：toggle remove。
- 不提供「清空全部学习工具数据」，除非未来专门设计。
- Content import / update：**不得自动删除**这些 USER-owned rows。

## 9. 导航冻结

现有 5 个 Bottom Tabs：

- Home
- Learn
- Practice
- Review
- Profile

**必须保持 EXACTLY 5。禁止新增第 6 个「工具」Tab。**

新增二级 Route 计划（全部为二级页）：

- `LearningToolsRoute`
- `FavoritesRoute`
- `NotesRoute`
- `HighlightsRoute`
- `SearchRoute`

入口：

- Profile 增加「**学习工具**」入口（`SectionHeader("学习工具")`）。
- 学习工具页包含：收藏、笔记、高亮。
- Learn 页面增加**搜索入口**。
- `SearchRoute` 也可以从 `LearningToolsRoute` 进入。

所有二级页：**Back 返回原父页面**。

## 10. Reader 导航扩展计划

当前：

```
KnowledgePointReaderRoute(knowledgePointId)
```

P5-02 后续允许扩展为类似：

```
KnowledgePointReaderRoute(knowledgePointId, anchorBlockId = null)
```

目标：搜索结果、笔记、高亮可以直接打开知识点 Reader，并定位到对应 Block。

要求：

- `anchorBlockId = null` 必须保持当前 Reader 行为**完全不变**。
- invalid / missing `anchorBlockId`：**安全回退 Reader 顶部，不得 crash**。

P5-02A 只记录计划，**不得修改 Route 源码**。

## 11. Reader UI 交互冻结

- Reader Header：增加**知识点收藏 toggle**。
- 每个 Content Block：提供**轻量 annotation action**，至少包括：
  - 高亮此段 / 取消高亮
  - 添加笔记 / 编辑笔记
- 不要让每段正文长期出现大量大按钮。优先：**小型 icon / overflow action / compact affordance**。
- 高亮状态：直接通过 **Block 背景视觉**表示。
- 有笔记状态：提供**小型 note indicator**。
- **Light / Dark 都必须清晰**。
- **fontScale 1.3 必须可用**。

## 12. Learning Tools 页面冻结

- Profile 中新增 `SectionHeader("学习工具")`，入口：**学习工具**。
- LearningTools 页面：收藏、笔记、高亮，**显示各自当前数量**。

各子页展示内容：

**Favorites（收藏）**：
- 知识点标题
- 章节 / 小节上下文
- 收藏时间

**Notes（笔记）**：
- 知识点标题
- 卡片标题
- 原正文摘要
- 笔记正文
- 最后更新时间

**Highlights（高亮）**：
- 知识点标题
- 卡片标题
- 高亮正文摘要
- 高亮时间

导航行为：
- 当前 anchor 可用：点击进入 Reader 对应位置。
- anchor 不存在：显示**历史内容标记**，不可导航。

## 13. 全文搜索范围冻结

P5-02 V1.1「全文搜索」定义为：**完全离线的本地课程内容 + 用户笔记搜索**。

搜索范围：

- Knowledge Point title
- Knowledge Point summary
- Learning Card title
- Content Block 的可读正文
- User Note `noteText`

**暂不搜索**：

- Question stem
- Question explanation
- Wrong Answer History
- Chapter Test history
- Review history
- SourceRef URL / SHA
- 用户学习统计
- Settings
- GitHub source 页面

## 14. 搜索匹配语义

为了保证 **API24 / 中文内容 / 离线 / 跨设备一致性**：

- V1.1 **不使用网络搜索**。
- **不强制使用 SQLite FTS tokenizer**。

设计采用 **LOCAL UNICODE SUBSTRING SEARCH**：

- 用户输入 query trim 后，对**本地规范化显示文本**进行 contains 匹配。
- Latin 匹配：**case-insensitive**。
- 中文：按 **Unicode substring** 匹配。

理由：避免 SQLite FTS tokenizer 在中文和旧 Android SQLite 环境中的兼容差异。

当前课程规模（16 Chapters / 78 Sections / 176 Knowledge Points / 176 Cards）足够小，V1.1 允许 Repository 在**本地 bounded dataset** 上搜索。

**不增加**：Elasticsearch、Lucene、网络索引、AI embedding、向量数据库、远端 API。

## 15. Search result 语义

结果类型至少：

- `KNOWLEDGE_POINT`
- `CARD`
- `CONTENT_BLOCK`
- `NOTE`

结果显示：

- 匹配类型
- 知识点标题
- 上下文
- 匹配 snippet

点击行为：

- `KNOWLEDGE_POINT` → Reader 顶部
- `CARD` / `CONTENT_BLOCK` → Reader `anchorBlockId`
- `NOTE` → 当前 anchor 存在时 Reader `anchorBlockId`
- NOTE anchor 已失效：显示历史笔记，**不导航**

边界：

- 空 query：**不执行全文扫描**，显示搜索提示。
- 无结果：明确显示「**未找到相关内容**」。

## 16. 搜索排序

V1.1 **不实现复杂 relevance scoring**。确定性排序：

1. Knowledge Point title match
2. Knowledge Point summary / Card title
3. Content Block
4. User Note

同类型内部：按课程自然顺序：

```
chapter.orderIndex → section.orderIndex → knowledgePoint.orderIndex → card.orderIndex → block.orderIndex
```

当前 Note 按 anchor 的课程自然位置排序；**历史失效 Note 排在可导航 Note 之后**，历史组按 **updatedAt DESC → blockId ASC** 排序。

## 17. 搜索与内容快照边界

- 搜索正常课程正文时：**当前 Room Content 是 SSOT**。不能使用历史 snapshot 替代当前课程内容。
- Note 搜索：搜索 `noteText`。
- **Highlight 不单独加入全文检索**（它本质仍是课程正文，否则会产生重复搜索结果）。
- **Favorite 也不单独加入全文检索**。

## 18. P5-02 明确 OUT OF SCOPE

P5-02 V1.1 **不包含**：

- 任意字符范围高亮
- Markdown 笔记
- 富文本
- 图片笔记
- 附件
- 语音笔记
- 笔记标签
- 收藏文件夹
- 批量整理
- 搜索历史
- 模糊拼音搜索
- 语义搜索
- AI 总结
- AI 搜索
- AI 问答
- 账号
- 登录
- 云同步
- 多设备同步
- 在线内容
- 分享
- 导出
- 导入
- 题库全文搜索

上述功能**不允许在 P5-02 偷做**。

## 19. DB migration 计划（仅设计，不实现）

P5-02B 计划：

- `AppDatabase`：**v8 → v9**
- 新增 Entity：
  - `UserKnowledgeFavoriteEntity`
  - `UserBlockNoteEntity`
  - `UserBlockHighlightEntity`
- 新增 **`MIGRATION_8_9`**

要求：**完全 additive**。不得：

- DROP existing table
- ALTER existing business semantics
- destructive migration

Migration 8→9 必须验证：

- v8 所有 Content rows 保留
- v8 所有 Progress rows 保留
- Practice history 保留
- Review 保留
- Mastery 保留
- Chapter Test 保留
- Wrong Answer History 保留
- Random Practice session data 保留
- 新表初始 **0 rows**

## 20. Repository 边界计划

后续计划新增独立 domain repository：

- **`LearningToolsRepository`**：职责 = favorite / note / highlight。
- **`LearningSearchRepository`**：搜索独立。

原因：用户 annotation CRUD 与课程全文检索职责不同。

UI 不允许直接访问 DAO。保持：

```
Screen → ViewModel → Repository → DAO / ContentRepository
```

## 21. Content update protection 计划

P5-02 必须新增专门自动测试：

1. 创建 favorite、note、highlight；
2. 随后执行**新 contentVersion replace**。

要求：

- 三个 USER-owned record **全部保留**。
- 如果对应 block / KP 删除：**snapshot 仍可读**。
- 如果对应 ID 保留：**可继续定位当前内容**。
- 不得因 Content CASCADE 删除用户数据。

## 22. 测试计划冻结

P5-02 后续至少包含：

- `Migration89Test`
- `LearningToolsRepositoryTest`
- `LearningToolsContentUpdateProtectionTest`
- `ReaderLearningToolsUiTest`
- `LearningToolsUiTest`
- `SearchRepositoryTest`
- `SearchUiTest`
- `AppNavigationTest` 扩展

至少覆盖：

- favorite toggle + restart
- note create/edit/delete + restart
- highlight toggle + restart
- content update survival
- deleted anchor snapshot
- search Chinese substring
- search Latin case-insensitive
- search empty query
- search no result
- search note
- search result → Reader anchor
- invalid anchor safe fallback
- Light
- Dark
- fontScale 1.3
- Activity recreate
- Force Stop / restart

## 23. Release/version discipline

P5-02 是 V1.1 功能开发阶段。P5-02A **不修改**：

- `versionName = 1.0.0`
- `versionCode = 4`

也**不**：

- 创建 1.1.0 tag
- 创建 GitHub Release
- 重新签 production APK

V1.1 的 version bump、release candidate、production APK、tag、release **留给后续正式发布阶段**。

## 24. P5-02 开发批次冻结

推荐批次：

| 批次 | 内容 |
| --- | --- |
| **P5-02A** | Requirements & Architecture Freeze（本批次） |
| **P5-02B** | DB v9 + LearningToolsRepository |
| **P5-02C** | Reader 收藏 / 笔记 / Block Highlight |
| **P5-02D** | Learning Tools pages + navigation |
| **P5-02E** | Offline Full-text Search + Reader deep link |
| **P5-02F** | Full Regression + V1.1 Feature Acceptance |

**P5-02F 只表示 V1.1 feature set accepted，不等于 1.1.0 production release。**

## 25. 验收标准（P5-02 总体）

P5-02（V1.1 Learning Tools）作为整体验收时，以下标准必须全部满足；P5-02A 本批次只交付本文档与状态更新：

1. **功能验收**：收藏 / 笔记 / 高亮 / 全文搜索按本文档冻结语义工作（粒度、排序、snapshot、导航行为全部一致）。
2. **数据生命周期**：Content replace 后三个 USER-owned 表记录全部保留；失效 anchor 显示历史 snapshot 并标记「历史内容」，不 crash、不自动删除、不可导航到失效位置；有效 anchor 可继续定位当前内容。
3. **架构验收**：DB v9 完全 additive；无 Content FK、无 ON DELETE CASCADE；Repository 分层符合 `Screen → ViewModel → Repository → DAO / ContentRepository`；UI 不直接访问 DAO。
4. **搜索验收**：LOCAL UNICODE SUBSTRING SEARCH 语义（中文 substring、Latin case-insensitive）、确定性排序、空 query 不扫描、无结果提示、Note 失效 anchor 不导航。
5. **UI/导航验收**：仍为 EXACTLY 5 个 Bottom Tabs；新增均为二级页且 Back 返回原父页面；Reader header 收藏 toggle；Block 级 annotation 为轻量 affordance；高亮背景与笔记 indicator 在 Light / Dark / fontScale 1.3 下清晰可用。
6. **回归验收**：Mastery v1、Review 1/3/7/30、Chapter Test pass=80、Practice 判题、Reading completion、当前 Full Course 内容、5 Tab 均无业务改动；v8→v9 迁移保留全部既有用户数据；API24 / API37 双设备通过。
7. **版本纪律**：V1.1 阶段不修改 1.0.0 / code 4；不创建 1.1.0 tag / Release；不重签 production APK。

## 26. 本批次（P5-02A）变更范围

P5-02A 只允许修改：

- `docs/p5-02-learning-tools.md`（本文档，新建）
- `README.md`
- `docs/development.md`

**严格禁止**修改：`app/**`、`gradle/**`、`scripts/**`、`.github/**`、`content-src/**`、`assets/**`、`tests/**`；禁止 DB v9 实现、Entity、DAO、Repository、Route、UI、ViewModel、Migration、版本号、生产签名、Tag、Release。

## 27. 文档状态

- **P5-01 = ACCEPTED / CLOSED**
- **v1.0.0 = OFFICIALLY RELEASED**（Released v1.0.0 = DB v8）
- **P5-02A = ACCEPTED / CLOSED**
- **P5-02B = ACCEPTED / CLOSED**
- **P5-02C = Reader Favorites / Notes / Block Highlight — ACCEPTED / CLOSED**
- **P5-02D = Learning Tools pages + navigation ACCEPTED / CLOSED**
- **P5-02E = Offline Search + Reader Deep Link ACCEPTED / CLOSED**
- **P5-02F = Full Regression + V1.1 Feature Acceptance complete, pending independent acceptance**
- **P5-03 = NOT STARTED**
- **V1.1 Release = NOT STARTED**

数据库版本现状：

| 环境 | DB 版本 |
|---|---|
| Current development main | **DB v9** |
| Released v1.0.0 | **DB v8** |

（P5-02C / P5-02D 未修改数据库：DB v9 保持不变，未新增 Entity / table / Migration，未修改 P5-02B 已冻结的 Repository 语义。P5-02D 仅新增 `feature/learningtools/` 页面与 ViewModel、四个二级 Route（LearningTools / Favorites / Notes / Highlights），全部数据经 ViewModel → LearningToolsRepository Room Flow。）

## 28. P5-02E 实现状态与契约

P5-02D = ACCEPTED / CLOSED。P5-02E = Offline Search + Reader Deep Link ACCEPTED / CLOSED。P5-02F = complete, pending independent acceptance；P5-03 / V1.1 Release = NOT STARTED。

- LearningSearchRepository 仅搜索当前 Room 课程内容与用户 noteText；空 query trim 后在任何 corpus 读取和 Note Flow 收集之前返回。
- Locale.ROOT lowercase + Unicode contains；无网络、FTS、AI、搜索历史或 Question 搜索。六类正文由现有 ContentBlockSnapshotFormatter 规范化，raw JSON 不参加匹配。
- 知识点 title 优先 summary，每个 KP / Card / Block / Note 最多一条结果；Favorite / Highlight 不产生额外结果。确定性 tier / 五级自然位置 / stableResultId 排序；历史 Notes 的 updatedAt DESC / blockId ASC 排序。
- Card 使用按 block.orderIndex 排序的首 Block，异常无 Block 时 anchor=null。历史 Note 保留知识点 / 卡片 / 正文快照上下文，显示历史内容与当前课程中不可用且无 click action。
- 同一 SearchRoute 接收 Learn 或 LearningTools 父页面；Back 回到原父页面，bottom bar 保留且选中原父 Tab。
- KnowledgePointReaderRoute / Screen 新增默认 null 的 anchorBlockId；有效锚点精确定位，失效非空锚点回退顶部，null 完整保留既有恢复行为。Notes / Highlights 当前项升级精确 Block 导航，Favorites 不变。
- 初始锚点 / saved-position 程序定位及布局稳定结束后再开始监听后续位置移动；只打开 deep link 不调用 saveReadingPosition。
- 本批无 Entity / table / Migration / DB 升级，DB v9；Released v1.0.0 DB v8。版本保持 1.0.0 / code 4，production signing 未配置，不修改 Tag / Release。

## 29. P5-02F 最终功能验收执行记录

P5-02A / B / C / D / E = ACCEPTED / CLOSED。P5-02F = Full Regression + V1.1 Feature Acceptance complete, pending independent acceptance；P5-02 总体验收仍由独立验收决定。P5-03 = NOT STARTED；V1.1 Release = NOT STARTED。§1–§25 冻结需求与标准未改写。

最终 source `150fbd2f6d25981192015d7513762e918d9da1f3`；只补强验收覆盖并修复 Search 大字体仪器化测试时序，无产品代码修改。最终 JVM 151、API24/API37 各 281，零 failure/error/skip，双设备 testcase set MATCH；Debug/AndroidTest/unsigned Release 构建与 Debug/Release Lint 均通过。双设备 fresh offline bootstrap、真实三类 annotation Force Stop/relaunch、content update protection、REAL v8→v9、Activity recreate、Dark/font1.3 均已重新验证。

完整 §1–§25 映射、最终 XML、原始 shell 收据、修复前失败记录与 20 张最终源码视觉基线见 P5-02F evidence（归档于私有仓：evidence/p5-02/f/README.md）。保留 DB v9、1.0.0/code4、production signing NOT_CONFIGURED、冻结课程及 v1.0.0 Tag/Release。视觉基线只供后续 P5-03 审计，不启动 UI redesign 或 V1.1 release。
