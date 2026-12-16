# Content production pipeline (P4-02)

当前正式生产格式是 Content Package V1.1。`content-src/hello-agents/manifest.json` 与 `source-lock.json` 继续锁定 P4-02 Ch1 Golden；`manifest-p4-03a.json` 与 `source-lock-p4-03a.json` 冻结 Ch1–Ch4；`manifest-p4-03b.json` 与 `source-lock-p4-03b.json` 冻结 Ch1–Ch7；`manifest-p4-03c.json` 与 `source-lock-p4-03c.json` 冻结 Ch1–Ch9；`manifest-p4-03d.json` 与 `source-lock-p4-03d.json` 冻结 Ch1–Ch11；`manifest-p4-03e.json` 与 `source-lock-p4-03e.json` 冻结 Ch1–Ch13。`manifest-p4-03f.json` 与 `source-lock-p4-03f.json` 冻结最终 Ch1–Ch16；`manifest-full.json` 与 `source-lock-full.json` 是当前相同内容的工作入口。正式 runtime asset 为 `app/src/main/assets/content/hello-agents/hello-agents-full-v3.0.json`。

## 作者源与锁

- `manifest.json` 固定包身份、版本、`generatedAt`、文件清单、章节顺序和预期 canonical SHA。`chapterFiles` 是唯一顺序来源；构建不扫描目录，也不读取时钟。
- `course.json` 保留最终包的 `course` 对象。`chapters/ch01.json` 保留最终 `chapter` 对象及本章全部 questions，构建后将 questions 合并到顶层。
- `source-lock.json` 将章节绑定到 Hello-Agents Markdown 路径、repository 和来源版本。正式契约采用双层 Provenance（A+ 修订，2026-09-27 冻结）：`commitSha` 表示整个来源仓库的固定快照（Repository Commit SHA）；`files[].blobSha` 表示具体来源 Markdown 文件的 Git blob object SHA（File Blob SHA）；Content Package 的 `SourceRef.sourceSha` 继续表示来源文件的 Git blob SHA，**不是** Repository Commit SHA。即 `SourceRef.sourceSha == source-lock.files[].blobSha`，而不是 `SourceRef.sourceSha == source-root HEAD`。P4-02 只锁 Ch1：repository `jason131415/hello-agents`、commit `0a33789e7e2b9f1bb033dfacf792923566ee8b3b`、path `docs/chapter1/第一章 初识智能体.md`、blob `bcfac6b0112002fbb3dc89eadc925b8f916de18f`。禁止在 source-lock 中使用含义模糊的单一 `sourceSha` 同时表示 commit 和 blob。
- `templates/chapter-template.json` 仅供人工写作参考；scaffold 生成空骨架，不生成知识或审核状态，也不编辑 manifest。
- P4-03A 的 `manifest-p4-03a.json` 固定 `packageId=hello-agents.zh-cn.chapter01.sample`、`contentVersion=3.0+5caceca4e4c9`、Ch1–Ch4 的显式顺序及 canonical SHA `afe3fa816984f4be826c5019fec53c1c097edb403c145d24c9c8714c1501b444`。`source-lock-p4-03a.json` 固定 Hello-Agents commit `5caceca4e4c9a3d25cd14627881436953f4d6912` 与四章文件 blob。当前 Ch3 锁定 Markdown 实际在第 1 行有 H1，SourceRef 按真实标题层级记录；无 H1 的解析情形由独立回归测试覆盖。
- P4-03B 的 `manifest-p4-03b.json` 与 `source-lock-p4-03b.json` 冻结 Ch1–Ch7。Full Manifest 与 Source Lock 可供后续批次继续扩展，不能作为 Batch A 或 Batch B 的历史回归入口。
- P4-03C 的 `manifest-p4-03c.json` 与 `source-lock-p4-03c.json` 冻结 Ch1–Ch9，canonical SHA 为 `4c02b39392b99c45d4d68afb31f411db69104b0a766d463e291f4e52c22229b1`。历史 Batch Test 只读取对应冻结 manifest；Full Manifest 只用于当前 Batch 与 CI 当前门禁。
- P4-03D 的 `manifest-p4-03d.json` 与 `source-lock-p4-03d.json` 冻结 Ch1–Ch11，canonical SHA 为 `149167e36c2dc1f73d9f81e55813ac16d7f7a9057201c7e53ce5d0202309abaa`。Ch10/Ch11 作者源可由固定来源 checkout 上的 `author_batch_d.py` 复现；不得复制 Full 包到 APK assets。
- P4-03E 的 `manifest-p4-03e.json` 与 `source-lock-p4-03e.json` 冻结 Ch1–Ch13，canonical SHA 为 `d36ca3c0f14c44052a291e2aca995b08d8a914577bcf3a104bad1cd222f44ed0`。Ch12/Ch13 只以固定 checkout 的中文版 Markdown 为来源，可由 `author_batch_e.py` 复现。

- P4-03F 的 `manifest-p4-03f.json` 与 `source-lock-p4-03f.json` 冻结 Ch1–Ch16，canonical SHA 为 `14a5d7ef49d0c487dc2ded2bebd338c2e3e018adc5af17b793e46f72fcf222de`。Ch14–Ch16 只引用锁定的中文版 Markdown，可由 `author_batch_f.py` 复现；历史 E 快照保持独立。`packageId` 与 Ch1 稳定 ID 不变。

## 本地命令

在仓库根目录使用 Python 3 标准库运行，不需要第三方依赖：

```bash
python -m unittest discover -s tools/content_pipeline/tests
# 在固定 Hello-Agents checkout 已展开 Ch8–Ch16 时，可复现 Batch C/D/E 作者源
python tools/content_pipeline/author_batch_c.py
python tools/content_pipeline/author_batch_d.py
python tools/content_pipeline/author_batch_e.py
python tools/content_pipeline/author_batch_f.py
python tools/content_pipeline/pipeline.py lint --manifest content-src/hello-agents/manifest.json
python tools/content_pipeline/pipeline.py build --manifest content-src/hello-agents/manifest.json --out build/content/hello-agents.json
python tools/content_pipeline/pipeline.py verify --manifest content-src/hello-agents/manifest.json --asset app/src/main/assets/content/hello-agents/hello-agents-ch01-v1.1.json
python tools/content_pipeline/pipeline.py verify-source --manifest content-src/hello-agents/manifest.json --source-root <pinned-local-hello-agents-checkout>
python tools/content_pipeline/pipeline.py report --manifest content-src/hello-agents/manifest.json --out docs/evidence/p4-02/content-report.md
python tools/content_pipeline/pipeline.py scaffold-chapter --number 2 --out <scratch-directory>/ch02.json

# P4-03A/B/C/D/E historical snapshots and P4-03F final gate
python tools/content_pipeline/pipeline.py lint --manifest content-src/hello-agents/manifest-p4-03a.json
python tools/content_pipeline/pipeline.py build --manifest content-src/hello-agents/manifest-p4-03a.json --out build/content/hello-agents-p4-03a.json
python tools/content_pipeline/pipeline.py verify-source --manifest content-src/hello-agents/manifest-p4-03a.json --source-root build/source/hello-agents
python tools/content_pipeline/pipeline.py lint --manifest content-src/hello-agents/manifest-p4-03b.json
python tools/content_pipeline/pipeline.py build --manifest content-src/hello-agents/manifest-p4-03b.json --out build/content/hello-agents-p4-03b.json
python tools/content_pipeline/pipeline.py verify-source --manifest content-src/hello-agents/manifest-p4-03b.json --source-root build/source/hello-agents
python tools/content_pipeline/pipeline.py lint --manifest content-src/hello-agents/manifest-p4-03c.json
python tools/content_pipeline/pipeline.py build --manifest content-src/hello-agents/manifest-p4-03c.json --out build/content/hello-agents-p4-03c.json
python tools/content_pipeline/pipeline.py verify-source --manifest content-src/hello-agents/manifest-p4-03c.json --source-root build/source/hello-agents
python tools/content_pipeline/pipeline.py lint --manifest content-src/hello-agents/manifest-p4-03d.json
python tools/content_pipeline/pipeline.py build --manifest content-src/hello-agents/manifest-p4-03d.json --out build/content/hello-agents-p4-03d.json
python tools/content_pipeline/pipeline.py verify-source --manifest content-src/hello-agents/manifest-p4-03d.json --source-root build/source/hello-agents
python tools/content_pipeline/pipeline.py lint --manifest content-src/hello-agents/manifest-full.json
python tools/content_pipeline/pipeline.py build --manifest content-src/hello-agents/manifest-full.json --out build/content/hello-agents-full.json
python tools/content_pipeline/pipeline.py verify-source --manifest content-src/hello-agents/manifest-full.json --source-root build/source/hello-agents
python tools/content_pipeline/pipeline.py lint --manifest content-src/hello-agents/manifest-p4-03e.json
python tools/content_pipeline/pipeline.py build --manifest content-src/hello-agents/manifest-p4-03e.json --out build/content/hello-agents-p4-03e.json
python tools/content_pipeline/pipeline.py verify-source --manifest content-src/hello-agents/manifest-p4-03e.json --source-root build/source/hello-agents
python tools/content_pipeline/pipeline.py verify --manifest content-src/hello-agents/manifest-p4-03f.json --asset app/src/main/assets/content/hello-agents/hello-agents-full-v3.0.json
python tools/content_pipeline/pipeline.py report --manifest content-src/hello-agents/manifest-p4-03f.json --out docs/evidence/p4-03/f/content-report.md
```

`verify-source` 只读本地 Git checkout，不联网跟随 `main`。验证算法（6 步）：①source-root 必须是 Git repository 根；②`git rev-parse HEAD` 必须等于 lock `commitSha`（repository snapshot 门禁）；③对 lock `files[]` 每个文件，`git rev-parse "HEAD:<path>"` 得到的 blob SHA 必须等于该文件 `blobSha`；④对同一批文件执行 `git hash-object <path>`，要求 working-tree 文件当前 blob 等于该文件 `blobSha`（Working Tree Blob Gate，防止 HEAD 与 HEAD:path 正确但工作区文件存在未提交修改；只核验 lock 列出的来源文件，不要求整个 repo clean）；⑤每条 SourceRef 按 repository + path 找到对应 locked file，`SourceRef.sourceSha` 必须等于该文件 blob SHA；⑥继续执行 path exists、path 不越界、headingPath hierarchy、lineStart/lineEnd 边界、行范围属于最深标题、repository 匹配检查。全部 hard errors 必须为 0。它确认引用位置，不确认知识点划分或题目答案的语义正确性。

## 审核与发布

作者修改 fragment 后，先核对原文与出处，再由人工审核题目并填写 `reviewStatus=reviewed`、非空 `reviewedBy`。运行 lint、verify-source、report；报告中的 hard errors 必须为 0。正式发布只允许 Reader 已实现的 paragraph、bullet_list、numbered_list、callout、code、table；image 和 quote 会被拒绝。warning 用于人工复核，不自动改写内容。

内容确需变更时，人工决定新 `contentVersion` 与预期 hash，更新 manifest，运行 build，将产物复制到 Android asset 与相应测试 fixture，再运行 verify 和 Android 回归。P4-02 的 Ch1 golden 不改身份、版本、时间戳或 hash。CI 在 Gradle 前运行 Python tests、lint 和 verify；真实来源核验为本地正式门禁。

## 故障处理

- `canonical SHA drift`：源内容与 manifest 预期不一致。先检查是否有未经审核的内容改动；不能为了过关盲改预期值。
- `asset JSON differs`：作者源与内置 asset 漂移。核对内容和版本后重新 build，禁止直接手改 asset。
- `source-root HEAD differs`：本地 checkout 的 `HEAD` 不等于 lock `commitSha`（仓库快照不一致）。切换到 lock commit 再重跑；不从网络抓取 mutable branch。
- `working-tree blob differs`：lock 列出的来源文件在工作区存在未提交修改。核对并还原该文件内容至锁定 blob 后重跑；不做 repo 整体 clean 检查。
- `headingPath missing` / `outside deepest heading scope`：核对 Markdown 标题层级与真实行范围，修正 SourceRef 后重新审核。
- Android 构建成功但 connected XML 的 `tests=0`：没有完成设备验证；按 [开发指南](development.md)检查模拟器和测试安装。
