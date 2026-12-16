# AgentGym Content Schema

本目录是 AgentGym 内容生产与开发的**契约文档**：

- `AgentGym_ContentPackage_Schema_V1.0.json` — 兼容旧包的 V1.0 Schema。
- `AgentGym_ContentPackage_Schema_V1.1.json` — 上一代生产 Schema；Ch1 Chapter Test 使用此版本。
- `AgentGym_ContentPackage_Schema_V1.2.json` — 当前生产 Schema（AG-BEG-02）：题目选项新增可选 `misconception`（错选时的误解说明），内容块新增 `heading` 类型。V1.0/V1.1 包仍可导入。
- 导入机制、Stable ID、Integrity 算法、业务校验、Migration、事务、幂等与内置包统计：见 [../content-import.md](../content-import.md)。

当前内置包是 `beginner-full-v1.0.json`（AG-BEG-03 全课程初学者教学版：16 章 / 176 知识点 / 352+ 题，五知识点 AG-BEG-01-R1 样板逐字复用），由 `tools/content_ag3/build_full_pack.py` 从 `content-src/beginner-full/` 各章作者文件组装（canonical SHA-256 完整性校验；`tools/content_ag3/validate_pack.py` 为独立门禁）。配套资产：`app/src/main/assets/content/beginner/beginner-terms.json` 术语表与 `learning-path.json` 推荐学习路径。AG-BEG-02 试点包 `beginner-pilot-v1.0.json` 保留在 APK 中作为升级路径夹具；v1.0/v1.1/v3.0 资产保留在 git 历史与测试夹具中。
