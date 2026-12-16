# AgentGym 学习进度系统说明（P1-03）

本文档记录 P1-03「学习阅读与进度系统」的设计决策与实现约定：Progress 状态机、完成语义、阅读位置、StudySession、TimeProvider、内容/用户数据生命周期隔离、课程更新保护、DB v3 Migration。

## 1. 核心闭环

```
学习 Tab
  → 选择 Knowledge Point
  → KnowledgePointReader
  → 读取真实 LearningCard / ContentBlock（Room → Repository → Domain）
  → 保存阅读位置（currentCardId + currentBlockIndex）
  → 记录 StudySession（只计前台）
  → 用户显式点击「完成本知识点」
  → UserKnowledgeProgress = COMPLETED
  → 返回 Learn
  → 章节阅读进度 0/8 → 1/8
  → App 重启 / 离线后状态仍存在
```

**阅读完成率 ≠ 掌握度**。本阶段禁止把阅读完成状态称为 mastery / 掌握度 / 熟练度；UI 指标一律叫「已完成 / 阅读进度 / 学习进度」。

## 2. Progress 状态机

枚举：`NOT_STARTED` / `IN_PROGRESS` / `COMPLETED`。数据库无记录 = `NOT_STARTED`。

| 事件 | 行为 |
| --- | --- |
| 第一次进入（无 progress） | 创建 `IN_PROGRESS`：写 `firstStartedAt`、`lastStudiedAt` |
| 再次进入（IN_PROGRESS） | 只更新 `lastStudiedAt` + 阅读位置；`firstStartedAt` 不变 |
| 再次进入（COMPLETED） | 不降级回 IN_PROGRESS；只更新 `lastStudiedAt` + 阅读位置 |
| 完成某张 Card | 写 `UserCardProgress.completedAt`（幂等，重复执行不产生异常数据） |
| 用户点击「完成本知识点」 | 写 `status=COMPLETED`、`completedAt=now`、`completedContentVersion=当前 contentVersion` |

**禁止**：滚动到底自动 COMPLETED；滑到底 = 自动完成。只有显式点击才完成。

## 3. 章节阅读进度（动态计算）

不新增 ChapterProgressEntity。章节进度 = `completedKnowledgePoints / totalKnowledgePoints` 实时计算：

| 完成数 | 显示 |
| --- | --- |
| 0 / 8 | 已完成 0 / 8 0% |
| 1 / 8 | 已完成 1 / 8 12.5% |
| 4 / 8 | 已完成 4 / 8 50% |
| 8 / 8 | 已完成 8 / 8 100% |

## 4. Reading Position（阅读位置）

- **不做像素级恢复**；不把 `LazyListState` 内部序列化结果存数据库。
- 业务持久化仅两个字段：`currentCardId`（String?）+ `currentBlockIndex`（Int?）。例如 `card: ha.ch01.s01.kp01.card01, blockIndex: 2`。
- 重新打开时滚动到对应 Block 附近。
- 内容位置失效安全回退（不崩溃）：
  - `currentBlockIndex` 超出新版范围 → 回到当前 Card 第一块；
  - `currentCardId` 也不存在 → 回到 Knowledge Point 第一张 Card 第一块；
  - 无保存位置 → 停在 Reader 顶部（Header）。

## 5. completedContentVersion

知识点完成时记录当时的 `contentVersion`（内容包 `contentVersion` 字段）。**内容版本变化不自动取消 COMPLETED**；未来若产品需要「内容更新后建议重新学习」，再单独设计。

## 6. StudySession（学习会话）

用途：以后统计累计学习时间 / 今日学习时间 / 学习习惯。本阶段核心约束：**后台时间不计**。

### 生命周期

```
Reader 前台活跃     → 创建或恢复 Session（startedAt + lastResumedAt = now）
App/Reader 进后台   → now - lastResumedAt 累加进 durationMillis；lastResumedAt = null
回到前台           → lastResumedAt = now
离开 Reader        → 写 endedAt，关闭 Session
完成 Knowledge Point → 同时结束当前 Session
```

### 异常退出恢复

App 启动时发现 `endedAt == null` 的 open session：**直接关闭**（写 endedAt），绝不把 `now - startedAt` 全部补进 duration。宁可少算，也不能把数小时后台/进程死亡时间算成学习时间。

### Session ID

StudySession 属于用户事件数据（非课程稳定内容 ID），允许 UUID 随机生成。「稳定 ID 禁止随机 UUID」规则只针对课程内容。

### FakeClock 测试

`TimeProvider` 可注入。自动测试场景：

```
前台阅读 30 秒 → 后台 5 分钟 → 前台阅读 20 秒
最终 duration ≈ 50 秒（而不是 350 秒）
```

## 7. TimeProvider

核心业务逻辑不直接调 `System.currentTimeMillis()`；统一经 `core/time/TimeProvider`（interface）注入，`SystemTimeProvider` 为默认实现，Hilt `@Singleton` 绑定。自动测试注入 `FakeClock` 控制时间。所有时间字段统一 `Long epochMillis`，不混用 String ISO / LocalDateTime / Long。

## 8. 用户数据与课程内容生命周期隔离

从 P1-03 起，`UserKnowledgeProgress` / `UserCardProgress` / `StudySession` 都是**用户自己的数据**，与 `Course / Chapter / Section / KnowledgePoint / LearningCard / ContentBlock` 生命周期不同：

- **禁止**用户数据表通过 `ON DELETE CASCADE` 依赖 Content Entity；
- 用户数据表只保存稳定逻辑引用 `knowledgePointId` / `cardId`（String 列，无 FK）；
- 不建立会导致内容删除时用户数据一起被删除的 Content FK。

### 内容版本升级保护（自动测试）

P1-02 已支持同一 Course 新 `contentVersion` 更新（事务内 DELETE + INSERT 相同稳定 ID）。P1-03 回归测试 `ContentUpdateProtectionTest` 验证：

1. 导入 v1 内容；
2. 完成 `ha.ch01.s01.kp01` → 产生 UserKnowledgeProgress + UserCardProgress + StudySession；
3. 构造同一 Course 的新 contentVersion（稳定内容 ID 不变）；
4. 导入新版本（DELETE + INSERT 同 ID）；
5. 验证：UserKnowledgeProgress / UserCardProgress / StudySession 仍存在，COMPLETED 状态与 completedContentVersion 不变。

该测试失败 → P1-03 不得交付。

### 内容被移除时

未来某 Knowledge Point 在新版本课程中消失：对应历史 UserProgress **允许保留，不自动删除**；当前 UI 找不到对应内容时忽略该历史记录（历史用户数据）。

## 9. DB v3 Migration

- P1-02：`AppDatabase version = 2`（15 张内容表，MIGRATION_1_2）。
- P1-03：`AppDatabase version = 3`，新增 `MIGRATION_2_3`：纯 `CREATE TABLE` 3 张 + 2 条索引，不动内容表。
- **禁止** `fallbackToDestructiveMigration`。
- `Migration23Test`：在真实 v2 库（导入 P1-02 内容包、15 表有数据）上执行 `MIGRATION_2_3` → 验证：
  - `PRAGMA user_version = 3`；
  - P1-02 内容零丢失（1 Course / 1 Chapter / 3 Sections / 8 KP / 8 Cards / 15 Blocks / 11 Questions / 40 Options）；
  - 三张新用户表存在且为空；
  - `PRAGMA foreign_key_list` 三张新表均无 FK（无 Content CASCADE）。

## 10. 表结构

| 表 | 关键列 | 说明 |
| --- | --- | --- |
| `user_knowledge_progress` | knowledgePointId（PK，String）、status、firstStartedAt、lastStudiedAt、completedAt（nullable）、completedContentVersion（nullable）、currentCardId（nullable）、currentBlockIndex、updatedAt | 每知识点一行 |
| `user_card_progress` | cardId（PK，String）、knowledgePointId、lastBlockIndex、completedAt（nullable）、updatedAt | 每张卡一行 |
| `study_session` | id（PK，String UUID）、knowledgePointId、cardId（nullable）、startedAt、lastResumedAt（nullable）、endedAt（nullable）、durationMillis、createdAt、updatedAt | 用户事件数据 |

三表均无 userId（V1 本地单用户；未来账号/云同步再做 Migration 增加 owner 维度）。三表均无 Content FK / CASCADE。

## 11. Domain 与 Repository

- `domain/model`：`KnowledgePointDetail`（基本信息 + cards + sourceRefs，按 orderIndex 排序）、`LearningCardDetail`、`ContentBlock`（六类 + UNKNOWN 兜底）、`SourceRef`、`KnowledgeProgress`、`ChapterReadingProgress`、`ReaderPosition`、`StudySessionSummary`（按需创建）。
- `domain/repository/LearningProgressRepository`：
  - `observeKnowledgeProgress(knowledgePointId): Flow<KnowledgeProgress>`
  - `observeChapterReadingProgress(chapterId): Flow<ChapterReadingProgress>`
  - `observeAllKnowledgeProgress(chapterId): Flow<Map<String, KnowledgeProgress>>`
  - `startKnowledgePoint(knowledgePointId, contentVersion)`
  - `saveReadingPosition(knowledgePointId, cardId, blockIndex)`
  - `completeCard(knowledgePointId, cardId)`
  - `completeKnowledgePoint(knowledgePointId, contentVersion)`
- `ContentRepository.observeKnowledgePointDetail(knowledgePointId): Flow<KnowledgePointDetail?>`：Repository 层负责把 Room 中 `itemsJson / headersJson / rowsJson / headingPathJson` 解析成 Domain Object，**UI 不解析 JSON**。
- Card + KP 需要一致性更新的路径使用 Room `withWriteTransaction`。

## 12. Reader UI 约束

- 单一 UI State：`Loading / Ready(detail, progress, restoredPosition, isCompleted, isCompleting) / Error(message)`；
- UI 不直接访问 DAO、不直接读 assets；
- 完成动作防重复点击（isCompleting 互斥）；
- 数据库错误不崩溃（runCatching 兜底 + Error 状态）；
- 成功完成以后 UI 立即刷新。

六类 ContentBlock 渲染要求：paragraph 合理字号行高；bullet_list / numbered_list 项目符号与序号；callout 支持 important 等 style（未知 style 用默认样式不崩溃）；code Monospace + 保换行缩进 + 横向滚动；table 表头 + 行数据 + 窄屏横向滚动、禁止压列到不可读。

## 13. 禁止项（P1-03）

- 阅读完成率 = mastery；滚动到底自动完成 KP；
- UserProgress 表 ON DELETE CASCADE 依赖 Content；
- 课程更新清空 UserProgress / StudySession；destructive migration；
- UI 直接访问 DAO；Reader 直接读 assets JSON；
- 提前开发：随堂练习 / 章节测试 UI / QuestionRepository 完整业务 / UserAnswer / 错题本 / ReviewSchedule / masteryScore / 知识地图掌握度着色 / 登录账号 / 云同步 / 在线课程更新 / 后台课程下载 / 笔记收藏高亮 / 全文搜索 / 16 章扩展。
