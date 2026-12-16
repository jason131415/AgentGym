# AgentGym Beta Readiness（P3-02）

本文件记录 AgentGym Core Ch1 Beta（`0.2.0-beta.1`）的发布准备检查清单与结果。

## 版本与标识

- `versionCode = 2`
- `versionName = 0.2.0-beta.1`
- `applicationId = com.jason.agentgym`（未变）
- 数据库 `AppDatabase.version = 6`（未变，无新增 Migration / Entity）
- 不创建 Git tag、不创建 GitHub Release、不上传 Play Store

## 隐私与本地数据边界

- `android:allowBackup="false"`（系统云备份关闭）
- 不新增 `backup_rules.xml` / `data_extraction_rules.xml`
- 无账号、无云同步；学习进度 / 练习答案 / ReviewSchedule / Mastery / Theme 全部保存在本机
- 清除 App Data 或卸载会删除本地学习记录（见 [privacy.md](privacy.md)）

## 网络边界

- Manifest 不声明 `android.permission.INTERNET`
- 无 Analytics / Crash Reporting / Ads / Push / Remote Config / AI SDK / Retrofit / OkHttp 等网络 SDK
- SourceRef GitHub 链接经系统浏览器 / external Intent 打开

## Launcher Icon

- API 26+：Adaptive Icon（`mipmap-anydpi-v26/ic_launcher.xml` + `ic_launcher_round.xml`，蓝色品牌背景 + 白色 A monogram）
- API 24/25：vector fallback（`mipmap/ic_launcher.xml` / `ic_launcher_round.xml`）
- 未重新设计品牌：保留蓝色与 A monogram；无网络下载 / 远程图标 / 大 bitmap

## About 页面

- Profile 二级页 `AboutRoute` / `AboutScreen`
- 展示：AgentGym、版本 0.2.0-beta.1、当前 Beta 内容（Hello-Agents 第一章）、本地数据说明、内容来源与许可（Hello-Agents / Datawhale contributors，CC BY-NC-SA 4.0）、查看源项目（系统浏览器）
- 离线完整可读；Back → Profile

## 设备验证矩阵

| 项 | API 24 | API 37 |
| --- | --- | --- |
| Fresh Install / Offline 启动 | 见 evidence/p3-02 | 见 evidence/p3-02 |
| 全量 instrumentation（XML tests>0） | api24-test-results.xml | api37-test-results.xml |
| P3-01 → P3-02 覆盖升级（adb install -r） | 视成本 | 必做 |
| Force Stop / Restart 数据保留 | 必做 | 必做 |

## 发布包

- `dist/AgentGym-0.2.0-beta.1-debug.apk(.sha256)`
- `dist/AgentGym-0.2.0-beta.1-release-unsigned.apk(.sha256)`
- 打包脚本 `scripts/package-beta.ps1`（复制 APK → 读取版本名 → 重命名 → SHA-256）

## 构建命令

```bash
./gradlew clean
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
./gradlew assembleDebugAndroidTest
./gradlew connectedDebugAndroidTest
./gradlew lintRelease
./gradlew assembleRelease
```

## CI

GitHub Actions（`android-ci.yml`）保留 testDebugUnitTest / lintDebug / assembleDebug，新增 lintRelease / assembleRelease 与 debug APK artifact 上传。正式 PASS 前需在 GitHub **Settings → Billing & plans** 恢复支付 / spending limit；阻塞期间 P3-02 以 CONDITIONAL PASS 收口。
