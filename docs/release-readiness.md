# AgentGym final release readiness

## 阶段状态

| 阶段 | 状态 |
| --- | --- |
| P5-01A RC | **ACCEPTED / CLOSED** |
| P5-01B1 signing plumbing | **ACCEPTED / CLOSED** |
| P5-01B2A production signed candidate | **ACCEPTED / CLOSED** |
| P5-01B2B Tag / GitHub Release | **ACCEPTED / CLOSED** |

**总状态：P5-01 AgentGym v1.0.0 — ACCEPTED / CLOSED；v1.0.0 — OFFICIALLY RELEASED.**

正式版本：`1.0.0` / code `4`。

- **v1.0.0 Tag：CREATED**（annotated，指向 production source commit）
- **GitHub Release：CREATED**（published，AgentGym 1.0.0）
- Production source commit：`e0895935c4291b826506d88c5e58a2972730371d`
- Production APK SHA-256：`193bce2dc51333ff987fc0fe75412c27c346ab29f818633b3988c6c8e54a152d`
- Production signer certificate SHA-256（已冻结）：`6647098813af35cba2e7d093bbfc904c406fdb7cf2b22b2d2a72ee814572bb7c`

普通 CI 无 signing env 时继续构建 unsigned release。P5-01B2B 已完成正式发布（annotated Tag + GitHub Release + 远端 byte-for-byte / signature / metadata 核验）并通过独立验收（ACCEPTED / CLOSED）；v1.0.0 OFFICIALLY RELEASED。

## B2A hard gates

- Production signer 已由用户生成并保管；certificate fingerprint 已冻结。
- `1.0.0` / code `4`；Gradle signed APK；signature verification PASS，签名不等于已知 debug 证书。
- API24 与 API37 的 production APK fresh install PASS；Full Course invariant PASS；无 `INTERNET`；`allowBackup=false`。
- JVM 100；API24 192；API37 192；release SHA-256。
- RC debug → production `install -r` 记录 **EXPECTED INCOMPATIBILITY**（`INSTALL_FAILED_UPDATE_INCOMPATIBLE`），随后 fresh install PASS。

## B2B publication gates

- annotated `v1.0.0` Tag peeled 到 production source commit（RC commit），未指向 evidence commit / main。
- GitHub Release：`https://github.com/jason131415/AgentGym/releases/tag/v1.0.0`，isDraft=false、isPrerelease=false。
- Release assets 仅三个正式冻结产物：`AgentGym-1.0.0.apk` / `.sha256` / `-metadata.json`。
- 远端重新下载 APK 与本地 frozen APK **byte-for-byte 一致**（size 10808448，SHA-256 相同）；远端 signature / metadata 核验 PASS。

`0.2.0-beta.1` 和 `1.0.0-rc.1` 属 debug distribution/testing。正式生产升级链从 `1.0.0` 开始。

Android Developer Verification：`com.jason.agentgym` + 已冻结的 production certificate，当前 **NOT ASSESSED / USER ACTION**；见 [release-signing.md](release-signing.md)。
