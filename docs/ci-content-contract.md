# CI 内容与开发打包身份

## 当前 v1.4.1 契约（2026-10-26 核对）

当前运行时为初学者课程 `4.0-beginner-full.2`，16 章 / 78 小节 / 176 KP / 352 题，附 14 站路径与 322 术语。`scripts/verify-current-content.py` 调用 `tools/content_ag3` 重建、执行 Schema/业务/教学/题目门禁，并按 `scripts/current-content-identity.json` 核对三个资产的完整 JSON 与原字节。Raw SHA 为 `a87ee13dcb82e6c763cc9e2c573db0a8a97b64db06d7c654cbd0fcc01466145d`，Canonical 为 `063223a059aa28cd1ad6f0921c8736a96bd72cbb5580eac2cd66274fd43cb805`。

```text
python scripts/verify-current-content.py --out build/content/beginner-full-v1.0.json
python scripts/verify-historical-final2.py --out build/content/historical-final2.json
python -m unittest discover -s scripts/tests -v
```

第二项独立核对历史 v1.2 Final2；旧 369 题不作为当前 runtime 资产。当前 APK 验证还检查三个内嵌资产；完整构建/打包步骤以 `.github/workflows/android-ci.yml` 和现行脚本为准。普通 CI 产出 debug/unsigned 临时附件，不替代生产签名或真实设备验证。正式发布见 [v1.4.1 Release Notes](release-notes/1.4.1.md)，事实核对与后续门槛见[发布后治理](post-release-governance.md)。

<details>
<summary>历史快照：V1.2 Final2 CI 修复契约（原文保留）</summary>

下文“当前”“正式发布”“入口”仅指原修复时点；现行脚本含义以上方及当前实现为准，不重写历史 Hash 或验收结论。

P6-V12-POST-MERGE-CI-REPAIR-01，基线 `f4b328d822a591b47d5b79d2ac5466cbe48602f1`。

CI 保留两套独立校验：

- P4-03F：原 manifest、Canonical、作者源及锁定上游来源保持不变；两次构建历史包并逐字节比较，再以原 manifest 校验该历史包。
- 当前候选：`tools/content_final2/pipeline.py` 实际重建 Final2，由 `scripts/verify-current-content.py` 比较完整 JSON、原始字节及独立计算的 Canonical。`--out` 保存本次重建包。

当前身份来源为既有冻结 `app/src/androidTest/assets/p6-02g/final2-manifest.json`，校验器固定其 LF 文本 SHA 和 Final2 作者输入 LF 文本 SHA，避免输出值反写预期。Git 的 LF/CRLF 文本转换仅适用于这两个输入指纹；runtime 和 APK 内嵌资产必须原字节相同。

权威身份为 `3.0+5caceca4e4c9.p6-02g-final2-closure1`：

- Raw SHA256：`e4b7504216ffe91f4bc9303321c7a2f4e8e72ee20f32dd709086a450fa61c362`
- Canonical SHA256：`66ee8fcc0a12cdc1a30af2f1917c4530c3067d1a86de9511dc895d905eb7af76`
- 176 KP、2417 个旧块与 7 个追加块、369 题；受控父候选 raw/canonical 及作者追加范围由现有 producer 和门禁共同检查。旧块前缀、非范围 KP 完整对象及全部题目保持一致。

`package-rc.ps1` 在复制 APK 前重建并校验资产和两个 APK 内嵌内容，再由验证身份生成 metadata（含完整内容版本），最后独立回验 metadata。显式 `ContentCanonicalSha256` 是额外断言，不能覆盖真实身份。

`verify-rc-artifacts.ps1` 默认通过同一门禁取得预期 raw SHA，同时校验 metadata 的版本、applicationId、Git HEAD、完整内容版本、两类内容 Hash、APK 文件名/大小/Hash 与内嵌资产。`-Metadata` 可指定待验 metadata；默认位于当前版本的 `dist/`。

校验历史产物时，显式传入 `-ExpectedVersionName`、`-ExpectedVersionCode`、`-ExpectedAssetSha256` 和 APK 路径。该模式使用调用方提供的历史身份，不读取当前 producer 或当前 metadata；日志明确标注历史模式。历史模式不接受 `-Metadata`。

入口：

```text
python -m unittest discover -s tools/content_pipeline/tests
python -m unittest discover -s tools/content_final2/tests -v
python -m unittest discover -s scripts/tests -v
python scripts/verify-current-content.py --out build/content/hello-agents-final2.json
pwsh -File scripts/package-rc.ps1
pwsh -File scripts/verify-rc-artifacts.ps1
```

身份门禁不支持禁用 Python assertions。版本升级时须经授权更新内容及冻结身份契约，不能仅更新脚本里的实际 Hash 来放行。正式发布事实仍为 v1.1.1/code6/DB9；当前开发 Room v10，开发版本配置仍为 1.1.1/code6。以上均为普通 CI 与 unsigned 开发产物验证，不启动 I、签名或正式发布。

</details>
