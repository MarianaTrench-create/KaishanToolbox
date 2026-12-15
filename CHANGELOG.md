# 更新日志

## 1.0.1 — 2026-12-15

### 修复

- 修复 Release 版本点击“抠图 → 人像 AI 分割”时闪退的问题。
- 根因是 R8 裁剪了 ML Kit JNI 运行时注册所需的 `mlkit_vision_mediapipe.zzhr.zzb(long)` 方法，导致 `libxeno_native.so` 注册失败并触发 SIGABRT。
- 在 `proguard-rules.pro` 中完整保留 ML Kit 内部 `mlkit_vision_*` 类和成员。

### 质量保障

- 新增 `scripts/verify_release_mlkit_jni.ps1`，直接检查 Release APK 的 DEX 方法表。
- Android CI 增加 Release 构建与 JNI 回归守卫。
- vivo V1981A 真机复测修复版：人像分割、结果预览和透明 PNG 保存均成功，无新增 native crash。

## 1.0.0 — 2026-12-15

首个公开版本。

### 新增

- 18 项工具：文档扫描、OCR、公式识别、试卷还原、抠图、证件照、图片编辑、图片压缩、格式转换、拼接与分割、隐私遮挡、PDF 工具箱、PDF 批注、Office 转 PDF、压缩与解压、批量处理、视频压缩、二维码。
- 离线优先架构，合并清单移除网络权限。
- ZIP/7Z/TAR/TAR.GZ/GZIP/RAR 解压与路径越界防护。
- Media3 按目标 MB 压缩 MP4。
- OpenCV 文档扫描、GrabCut、试卷修复与 BMP/TIFF 编解码。
- Apache POI on Android 5.2.5-4 文档读取。
- GitHub Actions、单元测试、真机测试、截图与用户说明。

### 已知限制

- 公式识别为 OCR + 规则规范化。
- PDF 批注保存后扁平化。
- Office 转换不保留复杂样式和媒体对象。

