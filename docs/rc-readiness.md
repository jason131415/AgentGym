# AgentGym RC Readiness（P5-01A）

本文件是 AgentGym `1.0.0-rc.1` 发布准备的 **Single Source of Truth（SSOT）**，记录 RC 的版本、边界、验证矩阵与发布状态。

## 版本与标识

- `versionCode = 3`
- `versionName = 1.0.0-rc.1`
- `applicationId = com.jason.agentgym`
- `minSdk = 24` / `targetSdk = 37` / `compileSdk = 37`
- 数据库 `AppDatabase.version = 8`（显式 Migration 1→2→3→4→5→6→7→8，无新增 Migration / Entity）
- 不创建 Git tag、不创建 GitHub Release、不上传 Play Store（本阶段）

## 内容

- 当前内置课程：Ch1–Ch16 Full Course
  - 16 Chapters / 78 Sections / 176 Knowledge Points / 369 Questions
  - 209 CHECKPOINT / 160 Chapter Test
- Runtime asset：`app/src/main/assets/content/hello-agents/hello-agents-full-v3.0.json`
  - SHA-256：`8c15dc87e3dfb33bff5f5c6ccfdbaf0e4ea084c2843898a566024c2e584e9a52`
- P4-03F canonical：`14a5d7ef49d0c487dc2ded2bebd338c2e3e018adc5af17b793e46f72fcf222de`
- 旧 Ch1 V1.1 asset 保留用于升级回归

## 隐私边界

- 阅读进度 / Practice / Random Practice 答题 / 错题历史 / ReviewSchedule / Mastery / Chapter Test Attempt / Answer / StudySession / Theme 全部本机保存
- 无账号 / 无登录 / 无云同步 / 无 Analytics / 无 Ads / 无 Crash Reporting / 无 Push / 无 Remote Config / 无 AI SDK
- 清 App Data / Uninstall 会删除本地用户数据（详见 [privacy.md](privacy.md)）

## 权限边界

- Manifest 不声明 `android.permission.INTERNET`
- 唯一 app-owned exported Activity：`com.jason.agentgym.MainActivity`（launcher）
- `InitializationProvider` 在 merge 时移除

## 备份边界

- `android:allowBackup="false"`
- 不新增 `backup_rules.xml` / `data_extraction_rules.xml`

## 验证矩阵

| 项 | 状态 |
| --- | --- |
| Fresh Install（API24 / API37） | P5-01A 双设备执行 |
| 0.2.0-beta.1 → 1.0.0-rc.1 覆盖升级（API24 / API37） | P5-01A 双设备执行（DB v6→v8、Ch1→Full Course、用户数据保留） |
| Force Stop / Restart | 升级后双设备执行 |
| JVM `testDebugUnitTest` | 100/100 |
| API24 full `connectedDebugAndroidTest` | 192/192 |
| API37 full `connectedDebugAndroidTest` | 192/192 |
| `lintDebug` / `lintRelease` | 0 error |
| `assembleDebug` / `assembleRelease` / `assembleDebugAndroidTest` | 通过 |
| APK artifact SHA-256 | 见 docs/evidence/p5-01/a |

## 发布包

- `dist/AgentGym-1.0.0-rc.1-debug.apk(.sha256)`
- `dist/AgentGym-1.0.0-rc.1-release-unsigned.apk(.sha256)`
- `dist/AgentGym-1.0.0-rc.1-metadata.json`
- 打包脚本 `scripts/package-rc.ps1`（跨平台，CI 以 pwsh 执行）

## 签名状态

- **Production signing: NOT CONFIGURED**
- P5-01A 仅产出 debug APK（设备 RC / 升级验收）与 release-unsigned APK（release 构建与 manifest/artifact 验证）
- release-unsigned APK **不是**最终可分发生产 APK
- 正式生产签名属于 P5-01B（见 [release-signing.md](release-signing.md)）

## CI 状态

- GitHub Actions workflow 已更新为 RC metadata / artifact（debug APK + release-unsigned APK + RC dist artifacts + SHA + metadata）
- 远端运行状态与分类：见 docs/evidence/p5-01/a/README.md（PRE-RUN INFRA BLOCKER / UNKNOWN 时记录）

## 独立验收状态

- **RC status = ACCEPTED / CLOSED**
- P5-01B1 signing plumbing：implementation complete, pending independent acceptance；后续状态见 [release-readiness.md](release-readiness.md)
- P5-01B2 production key / v1.0.0 Tag / GitHub Release：NOT STARTED
- P5-02：NOT STARTED
