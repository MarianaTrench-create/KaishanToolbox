# 贡献指南

感谢参与开山工具箱。提交代码前请先确认改动与“离线、本地处理、不覆盖原文件”的产品边界一致。

## 开发流程

1. Fork 仓库并从 `main` 创建功能分支。
2. 不引入遥测、广告、账号或远程上传逻辑。
3. 新的业务规则先写 JUnit 测试，再实现最小改动。
4. Android 库调用集中在 `tools/`，界面不直接实现底层格式解析。
5. 运行以下检查后再提交 Pull Request：

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

6. 如修改了设备端处理逻辑，请补充 `androidTest` 用例，并在 PR 中注明真实测试设备、Android 版本和结果。
7. 如修改 ML Kit、R8/ProGuard 或原生依赖，请构建 Release 后运行：

```powershell
pwsh .\scripts\verify_release_mlkit_jni.ps1 `
  -ApkPath .\app\build\outputs\apk\release\app-release.apk
```

## 代码风格

- Kotlin 官方代码风格，4 空格缩进。
- 用户界面和错误消息使用简体中文，标识符用英文。
- 每个工具应保留清晰的输入、处理中、成功、失败和导出状态。
- 新依赖必须记录许可证，并优先选择维护活跃、体积可控的成熟库。
- 不允许提交密钥库、`keystore.properties`、个人文件或未脱敏截图。

## 提交信息

建议使用 Conventional Commits：

- `feat: ...`
- `fix: ...`
- `docs: ...`
- `test: ...`
- `build: ...`

## Pull Request 检查

- 说明用户可见变化与关联 Issue。
- 列出已运行的测试命令和真实结果。
- 涉及权限或第三方依赖变化时更新 README、NOTICE 和隐私边界说明。

