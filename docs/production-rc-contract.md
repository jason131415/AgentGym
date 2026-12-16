# V1.2 生产静态工具契约

本说明对应冻结的 P6-02I v1.0 规格（归档于私有仓：tasks/p6-02i/P6-02I-RC-Spec-v1.0.md） SC-01～08。生产签名、真实升级及发布仍须相应授权。脚本只检查/复制现有 APK，不构建、不签名、不安装、不声明 RC READY。运行需要 PowerShell 7+、Python、Git、JDK 和 Android SDK build-tools。

## 当前模式与独立身份

`verify-production-apk.ps1` 默认 Current，版本来自源码并受规格 `1.2.0/code7` 固定约束；包名、SDK、Room 声明和生产证书固定。Final2 复用 `verify-current-content.py`，独立锁定 manifest/作者输入指纹，运行现有 producer，比较完整 JSON、原字节、canonical、2417 原块与7追加块、176 KP及369完整题目。APK 必须只有一个目标 asset，并与独立身份一致。

真实 `aapt` 读取 APK 配置、权限及 Manifest；真实 `apksigner` 的退出码、单 signer、全部公开证书及签名方案必须可解析且符合冻结生产身份。Windows 直接使用 SDK 的 apksigner.jar，不经 batch 路径重解释。工具缺失、超时、非零退出、非法 JSON 或字段不符均失败。普通 unsigned 构建不能通过生产验签。

当前模式必须显式提供 `-ExpectedSourceCommit` 和 `-BuildReceipt`。Source Commit 在 Git 中可解析，生产输入路径不得有相对该提交的已暂存/未暂存改动或未跟踪输入；docs-only 证据提交可与 Source Commit 分开。源码清单使用 `git ls-tree` 顺序，对 app/content-src/tools/scripts/gradle及根构建文件的实际原字节 SHA256 构造 `path<TAB>sha256<LF>`，再取整个 UTF-8 清单的 SHA256。`Get-AGSourceInputSha` 是与验证器共用的生成入口；行尾参与构建输入身份，因此构建副本必须与回执清单相等。

构建执行方在真正的干净源码、构建/签名日志及产物基础上提供回执，不能从待验 metadata 倒推它。回执最少包含：

```json
{
  "schemaVersion": 1,
  "sourceCommit": "实际构建的完整40位Source Commit",
  "sourceInputSha256": "实际构建输入清单的64位SHA256",
  "cleanSource": true,
  "apkSha256": "现有生产签名APK的64位SHA256",
  "unsignedApkSha256": "同源码unsigned构建产物的64位SHA256",
  "buildCommand": "实际执行并含assembleRelease的命令",
  "evidence": "受控构建与签名前后身份日志入口"
}
```

这是结构示例，不是本次生产构建/签名回执；不得直接复制占位值执行。

独立保留同源码 unsigned APK，默认在 `app/build/outputs/apk/release/app-release-unsigned.apk`，可通过 `-UnsignedApk` 指向封存副本；验证器实际读取其 Hash、版本/SDK及内嵌内容与构建回执比较，不能只相信 metadata 或回执中的 unsigned Hash 字符串。

```powershell
pwsh -File scripts/verify-production-apk.ps1 -Apk <existing-signed.apk> -ExpectedSourceCommit <source-sha> -BuildReceipt <actual-build-receipt.json>
pwsh -File scripts/package-production-release.ps1 -ExpectedSourceCommit <source-sha> -BuildReceipt <actual-build-receipt.json>
```

打包器的 `ExpectedVersionCode` 默认从源码解析；显式值只作断言，不能改预期。`ExpectedSignerSha256` 同理。原有签名环境变量接口保持不变；本工具不读取 secret。

## 打包与三件套

默认输出到全新 `dist/production-1.2.0/`，可用 `-OutputDirectory` 指向另一全新位置；现有目录直接拒绝，禁止覆盖或借旧 dist 冒充本次成功。先在 `.INVALID-production-*` 目录完成复制前验签、复制后源/目标 Hash 比较、metadata/sidecar 重新读取验证，再移动为最终目录并复核三件套。失败文件保留在 INVALID 目录；失败不输出成功回执。

成功目录只含 `AgentGym-1.2.0.apk`、其 `.sha256` 和 `AgentGym-1.2.0-metadata.json`。metadata 包含版本、包名、Source Commit/gitCommit、构建输入及回执 Hash、unsigned APK Hash、SDK、DB声明、完整内容身份、APK 名/大小/Hash、公开证书和证据入口。验证时与实际 APK、独立源码及构建回执逐字段/类型比较；sidecar 独立检查格式、Hash和文件名。

`databaseVersion=10` 是源码声明，`databaseVersionBasis=SOURCE_DECLARATION_PENDING_SIGNED_DEVICE_VALIDATION` 明示边界。metadata 与静态校验不能证明设备 DB10。真实签名设备 DB10、EV/ISO及正式升级保全证据须在后续独立接受中补齐，SC-04/RC-01/RC-06 的设备部分不得因静态工具成功而关闭。

## 历史接口与测试边界

正式旧包生产验证必须显式选择 `-IdentityMode HistoricalV111`，完整提供 `-ExpectedVersionName 1.1.1 -ExpectedVersionCode 6 -ExpectedSignerSha256 <冻结公开证书>`。它还检查正式 APK 的冻结大小、完整 APK Hash 与旧 raw asset，真实验签，不读取当前 Final2作为旧包预期。当前与历史参数混用、不完整参数或错误历史身份失败；默认模式不会自动降级。历史模式是 APK 身份核验，原历史 metadata/fixture 不重写。

现有 `verify-rc-artifacts.ps1` 的 unsigned 历史 `ExpectedVersionName/Code/ExpectedAssetSha256` 接口保持原样。当前 unsigned 正常 CI 继续使用 `package-rc.ps1` 及现有校验器。

新增测试文件仅为 `scripts/tests/test_production_contract.py`，说明仅为本文件及开发指南中受影响的当前链描述。纯解析/合成 ZIP/模拟打包会在测试名中标明 mock，覆盖 SC/P/N 分支，但不能替代生产候选的真实 P-01。可选环境变量 `AGENTGYM_TEST_OFFICIAL_APK` 仅指向已下载的公开正式旧包，开启真实 P-02与签名损坏负例；CI 未提供旧包时明确 skip，不称生产验签通过。测试不生成生产 key，不访问签名 secret，不修改黄金原件。

当前第一实施阶段可完成实现、分支测试、真实历史验证、当前 unsigned 负例及新 Source CI；P-01 的真实生产签名候选与静态三件套最终接受、候选设备门禁仍待明确签名/设备授权。最终状态必须保留这一边界。
