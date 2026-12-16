# AgentGym production signing（P5-01B2B）

P5-01A RC：**ACCEPTED / CLOSED**。P5-01B1 signing plumbing：**ACCEPTED / CLOSED**。P5-01B2A production signed candidate：**ACCEPTED / CLOSED**。P5-01B2B：**ACCEPTED / CLOSED**。**P5-01 = ACCEPTED / CLOSED；AgentGym 1.0.0 = OFFICIALLY RELEASED** —— `1.0.0` / code `4` 已由 production signer 签名并发布为 annotated Tag `v1.0.0` 与正式 GitHub Release（published），并经独立验收关闭。

- Production key：**provisioned by user**
- Certificate SHA-256：`6647098813af35cba2e7d093bbfc904c406fdb7cf2b22b2d2a72ee814572bb7c`
- Version：`1.0.0` / `4`
- v1.0.0 Tag：**CREATED**（annotated，指向 production source commit `e0895935c4291b826506d88c5e58a2972730371d`）
- GitHub Release：**CREATED**（AgentGym 1.0.0，`https://github.com/jason131415/AgentGym/releases/tag/v1.0.0`）

**不记录 secret / alias / keystore path。** 私钥、store password、key password、alias、本机 keystore 路径一律不写入本仓库；构建只消费 `AGENTGYM_SIGNING_*` 环境变量。

## 签名身份与升级边界

`0.2.0-beta.1` 和 `1.0.0-rc.1` 的设备测试包使用开发机 debug signer。`1.0.0` 起使用 production signer，**正式生产升级链从 `1.0.0` 开始**。debug Beta / RC → production `1.0.0` 因证书不一致，不能 Android 原地覆盖升级；B2A 将 `INSTALL_FAILED_UPDATE_INCOMPATIBLE` 记录为 **EXPECTED INCOMPATIBILITY**，再验证 fresh install。不得为了兼容测试包而用 debug key 签正式包。

## 环境变量与构建

仅使用以下环境变量，不使用 `keystore.properties`、`signing.properties` 或 `release.properties`：

- `AGENTGYM_SIGNING_STORE_FILE`
- `AGENTGYM_SIGNING_STORE_PASSWORD`
- `AGENTGYM_SIGNING_KEY_ALIAS`
- `AGENTGYM_SIGNING_KEY_PASSWORD`

四项全无：普通开发与 CI 的 `assembleRelease` 继续输出 `app-release-unsigned.apk`。四项齐全：Gradle `signingConfigs.release` 输出 `app-release.apk`。仅配置部分：Gradle 配置阶段报 `production signing environment is incomplete`，只列缺失变量名。`STORE_FILE` 可在运行时指向本机绝对路径；该路径和任何密码、alias 值不得写入源码、metadata、evidence 或日志。不要在命令行传密码。`scripts/check-production-signing-env.ps1 -NoSecrets` 仅显示状态和变量名。

私钥不入 Git；`*.jks`、`*.keystore`、`*.p12`、`*.pfx` 均忽略。生产 key 的 validity 应至少 **25 年**，私钥必须至少有 **2 份离线备份**，由用户保管。公开的 certificate SHA-256 已冻结到 [production-signing-identity.md](production-signing-identity.md)。production 打包脚本只接受 Gradle 已签名的 `app-release.apk`，不对 unsigned 包进行手工签名；产物校验包含 `apksigner verify --verbose --print-certs` 和已知 debug 证书拒绝。

## Android Developer Verification

计划 package 为 `com.jason.agentgym`；production certificate 已冻结（见 [production-signing-identity.md](production-signing-identity.md)）。registration status：**NOT ASSESSED / USER ACTION**。未来在 Android Developer Console / Play Console 注册时须使用 package 与 signer certificate。[Android 官方说明](https://developer.android.com/developer-verification/guides)显示，2026-09-30 初期 enforcement 针对巴西、印尼、新加坡、泰国认证设备上的参与商店安装；直接 GitHub sideload 当前不构成同一强制 blocker，但未注册应用的用户安装流程可能增加额外步骤，ADB 安装不变。官方计划 2027 扩展全球，应在此前完成 verification planning。该事项是后续 release/compliance 跟进，B2A 不做账号操作；正式行动前再核对最新政策。
