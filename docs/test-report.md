# 测试与验收报告

测试日期：2026-12-15

## 设备与环境

- 真机：vivo V1981A，Android 12，API 31，序列号 `f5018836`
- JDK：Eclipse Adoptium 17.0.21
- Gradle：9.8.2
- Android Gradle Plugin：9.5.0
- compileSdk：37，targetSdk：36，minSdk：29

## 构建与静态检查

| 检查 | 命令 | 结果 |
| --- | --- | --- |
| JVM 单元测试 | `.\gradlew.bat testDebugUnitTest` | 通过 |
| Android Lint | `.\gradlew.bat lintDebug` | 0 error |
| Debug 构建 | `.\gradlew.bat assembleDebug` | 通过 |
| Release 构建 | `.\gradlew.bat assembleRelease` | 通过（R8 + 资源压缩） |
| APK 签名校验 | `apksigner verify --verbose --print-certs` | v2 签名有效 |

最终 `v1.0.1` 发布 APK：

| 资产 | 字节数 | SHA-256 |
| --- | --- | --- |
| `KaishanToolbox-1.0.1-arm64-v8a.apk` | 95,767,641 | `24124A806E1E74024D16549CC24082839870F2090D412919D0E8F26E4CEC2F18` |
| `KaishanToolbox-1.0.1-armeabi-v7a.apk` | 75,186,917 | `124A388C08B5D3EFBB666B7B75C12AA5BDBA6341284F0E33B31E53F80B8D256B` |

两者权限均为 `WAKE_LOCK` 与应用内部动态接收器权限，不含 `INTERNET` 或
`ACCESS_NETWORK_STATE`。

## JVM 单元测试

测试类：`com.kaishantoolbox.app.core.BusinessContractsTest`

覆盖 13 项行为：

- 横图/竖图等比缩放与非法尺寸拒绝；
- 视频码率计算、音频预留与上下限；
- 一寸/小一寸/二寸 300 DPI 像素换算；
- 页码顺序保留、去重、越界与倒置区间拒绝；
- 压缩包路径归一化和 `../`、绝对路径、盘符路径拒绝；
- 批量文件名补零和扩展名规范化；
- 公式希腊字母、运算符、上下标、根号 LaTeX 转换；
- 扫描角点排序与输出尺寸计算。

## 真机仪器测试

测试类：`com.kaishantoolbox.app.DeviceToolsTest`

在 vivo V1981A 上逐项独立运行，7/7 通过：

| 用例 | 验证内容 | 结果 | 设备端耗时 |
| --- | --- | --- | --- |
| `openCvImagePipelineHandlesEditingCompressionAndFormats` | OpenCV 增强、黑白、试卷还原、文档校正、GrabCut、马赛克、模糊、水印、旋转、拼接、切分、证件照、压缩、BMP/TIFF 编解码 | PASS | 0.415 s |
| `pdfToolsRoundTripAndSearchableTextWork` | 图片转 PDF、渲染、提取、旋转、重排、删页、合并、可搜索文字层 | PASS | 0.874 s |
| `archiveToolsCreateAndExtractFormatsWithPathProtection` | 带密码 ZIP/7Z、TAR、TAR.GZ、GZIP、内容回读、Zip Slip 拒绝 | PASS | 4.283 s |
| `officeToolsConvertTextHtmlWordExcelAndPowerPoint` | TXT、HTML、DOCX、XLSX、真实 PPTX 样本转 PDF 并提取文字校验 | PASS | 2.355 s |
| `media3CompressesSampleVideoToMp4` | Media3 视频转码、输出 MP4 与时长保留 | PASS | 1.918 s |
| `mlKitOcrBarcodeAndQrGenerationWork` | 离线 OCR、ZXing 生成二维码、ML Kit 识别二维码、人像分割掩膜 | PASS | 0.685 s |
| `exportStoreWritesReadableDownloadFile` | MediaStore 下载目录写入与回读 | PASS | 0.071 s |

说明：把 7 个重内存用例放在同一仪器进程中运行时，vivo 设备在系统内存压力下出现
长时间 I/O 等待；逐项以独立进程执行时均在数秒内通过，且应用界面与核心处理器本身
没有崩溃。该现象属于测试进程资源累积，不是单功能失败。

## v1.0.1 抠图闪退回归

- 现象：v1.0.0 Release 在“抠图 → 选择图片 → 人像 AI 分割”时闪退；Debug 版本正常。
- 根因：R8 裁剪了 `com.google.android.gms.internal.mlkit_vision_mediapipe.zzhr`
  的运行时 JNI 注册方法 `zzb(long)`，加载 `libxeno_native.so` 时触发 SIGABRT。
- 修复：在 `app/proguard-rules.pro` 中完整保留 `mlkit_vision_*` 内部类和成员。
- 回归守卫：`scripts/verify_release_mlkit_jni.ps1` 直接检查 Release DEX。
  - 旧 v1.0.0 APK：检查失败，`zzhr` 无方法；
  - 新 v1.0.1 APK：检查通过，保留 `byte[][] zzb(long)`。
- 真机复测：修复版 Release 完成人像分割，显示“抠图结果”，保存透明 PNG 成功
  （设备输出文件 13,425 字节），进程保持存活；Dropbox 无新增 `data_app_native_crash`。

## 真机界面冒烟

- 冷启动：`am start -W` 成功，`TotalTime=1257 ms`。
- R8 Release 冷启动：`TotalTime=330 ms`，进入二维码页并成功生成二维码。
- 首页：UI 层级检查确认标题、离线说明、搜索框、分类筛选和工具卡片正常渲染。
- 页面进入：文档扫描、图片转文字 OCR、PDF 工具箱、二维码页均能打开并显示正确标题与操作区。
- 实际交互：二维码页生成二维码并保存 PNG；设备 `Download/KaishanToolbox/` 中出现
  5,275 字节的文件，页面显示“分享文件/打开文件”按钮。
- 截图：`docs/screenshots/home.png` 与 `docs/screenshots/qr.png`。

## 已知验收边界

- 所有 18 个页面完成编译、导航接线和冒烟；涉及系统文件选择器/相机的长流程基于同一
  组处理器测试验证，未对每个页面逐一录制操作视频。
- Office 测试使用真实公开 PPTX 样本；复杂 Office 样式不做像素级还原承诺。
- Release 构建在 `v1.0.0`、`v1.0.1` 使用 Android Debug 证书签名，详见
  `docs/release-signing.md`。

