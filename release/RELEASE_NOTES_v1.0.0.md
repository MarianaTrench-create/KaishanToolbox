# 开山工具箱 v1.0.0

首个公开版本，面向学习与日常资料处理的离线 Android 工具合集。

## 下载

- `KaishanToolbox-1.0.0-arm64-v8a.apk`：推荐，适用于绝大多数 Android 10+ 手机。
- `KaishanToolbox-1.0.0-armeabi-v7a.apk`：适用于 32 位 ARM 设备。
- `SHA256SUMS.txt`：发布文件校验值。

## 主要功能

- 文档扫描、图片/PDF OCR、公式识别（OCR + LaTeX 规则规范化）
- 试卷还原、GrabCut/人像抠图、标准证件照、图片编辑、压缩、格式转换、拼接切分、隐私遮挡
- PDF 工具箱、PDF 批注与基础表单填写、Office（TXT/HTML/DOCX/XLSX/PPTX）转 PDF
- ZIP/7Z/TAR/GZIP/RAR 压缩与解压、批量处理、Media3 视频压缩、二维码生成与识别

## 隐私边界

- 源码不包含账号、广告、统计或远程上传。
- 合并后的 Android 清单不含 `INTERNET`、`ACCESS_NETWORK_STATE` 权限。
- 结果写入系统下载目录的 `KaishanToolbox` 文件夹，不覆盖原文件。
- 解压前检查压缩包路径，拒绝目录穿越。

## 验证

- JVM 业务测试 13 项通过。
- vivo V1981A（Android 12 / API 31）7 组真机处理器测试逐项通过。
- `lintDebug` 0 error，R8 Release 构建通过。
- R8 Release 冷启动 330 ms，并完成二维码实际生成。

## 签名说明

`v1.0.0` 为课程实践与首次开源展示构建，使用 Android Debug 证书签名：

```text
SHA-256: 978153a205fc8d16c19419e3b3ab82edabb2b54debc9743a47c2d98dfa513866
```

长期维护版本请使用独立发布签名；替换签名后需先卸载旧版。

## 已知限制

- 公式识别为 OCR + 常用符号规范化，复杂公式需人工核对。
- 试卷还原只处理彩色笔迹。
- Office 转换侧重文字和表格文本，不保留复杂样式、图片或动画。
- PDF 批注保存后扁平化。
- RAR 仅支持解压，GZIP 仅支持单文件。

完整说明见仓库 [README.md](../README.md) 与 [测试报告](../docs/test-report.md)。

