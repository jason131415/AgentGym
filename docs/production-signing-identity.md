# AgentGym production signing identity

- Package：`com.jason.agentgym`
- Production signer：**PROVISIONED**
- Certificate SHA-256：`6647098813af35cba2e7d093bbfc904c406fdb7cf2b22b2d2a72ee814572bb7c`
- First production version：`1.0.0` / versionCode `4`

该 certificate SHA-256 由 P5-01B2A 首次 production signed build 后，经 `apksigner verify --verbose --print-certs` 独立提取并冻结为正式 signer 身份。

**私钥、密码、alias、本机 keystore 路径均不记录在此。** 这些材料由用户本人保管；本仓库只消费环境变量完成构建，不打印、不导出、不记录任何 secret 值。

后续 `1.0.x`、`1.1.x`、`2.x` 必须保持同一 production app signing certificate identity，除非未来采用 Android 官方支持的 signer migration 机制。
