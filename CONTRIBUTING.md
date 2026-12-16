# 参与贡献（Contributing to AgentGym）

感谢你对 AgentGym 的关注。欢迎任何形式的贡献，包括但不限于：

- 提交 Bug 反馈与兼容性问题
- 指出内置课程或 352 道随堂练习题中的错别字、概念偏差或干扰项歧义
- 优化 Android 客户端代码、无障碍体验或测试覆盖
- 按 `docs/content-schema/` 规范完善内容工具或编写兼容内容包

## 双许可协议说明

提交 Pull Request 前，请知悉本仓库的双许可边界：

- 向**应用源码、工具脚本或工程文档**提交的贡献，默认按 [Apache-2.0](LICENSE) 授权。
- 向**课程内容与题库**（`content-src/`、`app/src/main/assets/content/`）提交的贡献，默认按 [CC BY-NC-SA 4.0](CONTENT-LICENSE.md) 授权。

## 开发与验证环境

详细环境搭建与 Windows 路径注意事项见 [开发指南](docs/development.md)。提交 PR 前，建议至少在本地通过以下基础校验：

```bash
# 1. 校验当前初学者课程与内容工具单测
python scripts/verify-current-content.py --out build/content/beginner-full-v1.0.json
python -m unittest discover -s scripts/tests -v

# 2. 运行 Android JVM 单元测试与 Lint
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## 编码与架构约定

- 保持 **离线优先**：不引入 `android.permission.INTERNET`，不添加统计、广告、崩溃上报或网络 SDK。
- 遵循 `core/*`、`data/*`、`domain/*`、`feature/*` 分层：Compose UI 仅通过 ViewModel 与 Repository 读写业务数据。
- Room 数据库结构变更必须提供显式 `Migration` 与覆盖旧库升级的测试，禁止使用 destructive migration；用户学习历史不得与课程内容表建立级联删除。
- 禁止提交 `local.properties`、签名密钥、Token 或个人本机绝对路径。

## 报告问题与提交勘误

- 遇到应用崩溃、显示异常或数据问题，请使用 **Bug Report** Issue 模板。
- 发现课程正文、术语表或练习题解析有误，请使用 **课程内容 / 题目勘误** Issue 模板，尽量附上章节号、知识点标题或题干片段。
