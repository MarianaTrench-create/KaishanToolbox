# 开山工具箱（Kaishan Toolbox）

[![Android CI](https://github.com/MarianaTrench-create/KaishanToolbox/actions/workflows/android.yml/badge.svg)](https://github.com/MarianaTrench-create/KaishanToolbox/actions/workflows/android.yml)
[![License](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)
[![Android](https://img.shields.io/badge/Android-10%2B-3DDC84.svg)](https://developer.android.com/)

面向高中生学习与日常资料处理的原创 Android 工具箱：扫描、OCR、图像处理、PDF、Office、压缩包、批量任务、视频压缩和二维码，共 18 项功能。应用离线优先、无账号，文件和识别结果都在本机处理。

![开山工具箱首页](docs/screenshots/home.png)

## 功能一览

| 分类 | 功能 | 实现能力 |
| --- | --- | --- |
| 扫描识别 | 文档扫描 | OpenCV 自动找边、透视校正、CLAHE 增强、黑白化、多页合并为 PDF |
| 扫描识别 | 图片转文字 OCR | ML Kit 离线中文/拉丁文字识别；支持批量图片与 PDF 页面，导出 TXT 或带隐藏文字层的可搜索 PDF |
| 扫描识别 | 公式识别 | 离线 OCR 后规范化希腊字母、上下标、常见算术符号与根号，输出纯文本和 LaTeX；不宣称完整数学排版识别 |
| 图像处理 | 试卷还原 | HSV 识别红/蓝/绿彩色笔迹，OpenCV Telea 修复纸面，再增强对比度；不删除黑色手写 |
| 图像处理 | 抠图 | OpenCV GrabCut 主体分割、ML Kit 人像分割、透明 PNG 与手动擦除 |
| 图像处理 | 标准证件照 | 一寸、小一寸、大一寸、二寸、小二寸 5 种规格，300 DPI 像素计算、白/蓝/红底色、目标 KB 压缩 |
| 图像处理 | 基础图片编辑 | 旋转、水平/垂直翻转、缩放、自由画笔、文字与矩形标注 |
| 图像处理 | 图片压缩 | 质量、最大边长、目标 KB 三选一或组合，JPEG 重编码 |
| 图像处理 | 图片格式转换 | JPG、PNG、WebP、BMP、TIFF；HEIC/AVIF 可作为输入（取决于系统解码器） |
| 图像处理 | 图片拼接与分割 | 纵向拼接、横向拼接、2 列网格拼接、长图等分切分 |
| 图像处理 | 隐私遮挡 | 拖拽框选、马赛克、高斯模糊、文字水印、重新编码移除 EXIF |
| 文档处理 | PDF 工具箱 | 图片转 PDF、PDF 转图片、合并、提取、删除、重排、旋转、重渲染压缩 |
| 文档处理 | PDF 批注 | 自由画笔、高亮、下划线、文字批注；基础 AcroForm 字段填写；另存新 PDF |
| 文档处理 | Office 转 PDF | TXT、HTML、DOCX、XLSX、PPTX 转分页 PDF，保留主要文字与表格文本 |
| 文件处理 | 压缩与解压 | ZIP 创建/解压（AES 密码）、7Z 创建/解压（密码）、TAR/TAR.GZ 创建/解压、GZIP、RAR 解压；拒绝路径越界 |
| 文件处理 | 批量处理 | 多图批量压缩、转 WebP、OCR 汇总、顺序重命名（保存副本） |
| 多媒体 | 视频压缩 | Media3 Transformer 按目标 MB 转码为 H.264 + AAC MP4 |
| 其他工具 | 二维码 | ZXing 生成二维码 PNG；ML Kit 从拍照或图片识别二维码/条码 |

## 界面截图

| 首页 | 二维码 |
| --- | --- |
| ![首页](docs/screenshots/home.png) | ![二维码](docs/screenshots/qr.png) |

## 下载与安装

在 [GitHub Releases](https://github.com/MarianaTrench-create/KaishanToolbox/releases) 下载对应架构的 APK：

- `arm64-v8a`：绝大多数近年 Android 手机，推荐优先安装。
- `armeabi-v7a`：32 位 ARM 设备。

当前 `v1.0.1` 发布包大小：`arm64-v8a` 约 91.3 MiB（95,767,641 字节），`armeabi-v7a`
约 71.7 MiB（75,186,917 字节）；SHA-256 见 [release/SHA256SUMS.txt](release/SHA256SUMS.txt)。

```powershell
adb install -r .\KaishanToolbox-1.0.1-arm64-v8a.apk
```

系统要求：Android 10（API 29）及以上。当前 `1.0.x` 版本使用 Android Debug 证书签名，便于开源展示与直接安装；需要长期升级或上架时应替换为自己的发布签名，详见 [docs/release-signing.md](docs/release-signing.md)。

## 从源码构建

环境：

- JDK 17
- Android SDK Platform 37 与 Build Tools 36+
- Gradle 9.8.2（仓库自带 Wrapper）

```powershell
$env:ANDROID_HOME = "D:\Android\Sdk"
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-17\"

.\gradlew.bat testDebugUnitTest
.\gradlew.bat lintDebug
.\gradlew.bat assembleDebug

# 生成默认通用 APK（arm64-v8a + armeabi-v7a）
.\gradlew.bat assembleRelease

# 或按 ABI 生成更小的 Release APK
.\gradlew.bat assembleRelease -PtargetAbi=arm64-v8a
.\gradlew.bat assembleRelease -PtargetAbi=armeabi-v7a

# 验证 Release DEX 保留了 ML Kit JNI 注册方法
pwsh .\scripts\verify_release_mlkit_jni.ps1 `
  -ApkPath .\app\build\outputs\apk\release\app-release.apk
```

Windows 下 Android Gradle Plugin 9 要求工程路径为 ASCII；请克隆到 `D:\CodexWorktrees\KaishanToolbox` 等纯英文路径构建。

## 架构

- Kotlin + Jetpack Compose Material 3，单 Activity、单模块。
- `core/`：业务参数、路径安全、压缩/码率/页码规则与导出。
- `tools/`：OpenCV、ML Kit、PDFBox、Media3、Zip4j、Commons Compress、Junrar、ZXing 的适配编排。
- `ui/`：首页、公共组件与 18 个工具页面。
- 输入通过系统文件选择器或系统相机获得临时授权；输出保存到 `Download/KaishanToolbox`。
- 合并后的 Android 清单显式移除 `INTERNET` 与 `ACCESS_NETWORK_STATE`，应用没有联网能力。

详细设计见 [docs/architecture.md](docs/architecture.md)，用户说明见 [docs/user-guide.md](docs/user-guide.md)。

## 验证

- JVM 单元测试：13 项业务规则全部通过。
- 真机测试：vivo V1981A（Android 12 / API 31），7 组核心处理器测试逐项通过，覆盖 OpenCV、PDFBox、POI、压缩包、Media3、ML Kit/ZXing 和 MediaStore 导出。
- `lintDebug`：0 error。
- `assembleRelease`：R8 混淆与资源压缩通过，APK 签名与包信息已校验。
- R8 Release 在 vivo V1981A 上冷启动 330 ms，并实际生成二维码。
- `v1.0.1` 修复 Release 抠图时 ML Kit JNI 注册被 R8 裁剪导致的 native crash；真机完成人像分割、结果预览与透明 PNG 保存。

完整证据、限制与复现命令见 [docs/test-report.md](docs/test-report.md)。

## 已知限制

- 公式识别是 OCR + 规则规范化，不是专用数学公式模型；复杂分式、矩阵和积分需人工核对。
- 试卷还原只处理彩色笔迹；黑色手写暂时保留。
- Office 转 PDF 侧重文字和表格内容，不保留复杂排版、图片、图表、动画。
- PDF 批注保存时扁平化到新 PDF，原 PDF 文本层会变成页面图像；原文件不修改。
- HEIC/AVIF 作为输入时依赖设备系统解码能力；输出稳定支持 JPG、PNG、WebP、BMP、TIFF。
- RAR 只支持解压；GZIP 只打包单个文件，多文件请选 TAR.GZ 或 ZIP。
- 二维码识别通过拍照或选图完成，不提供实时相机预览。
- OpenCV、ML Kit 和 POI 使安装包体积明显大于普通轻量应用。

## 参与贡献

请阅读 [CONTRIBUTING.md](CONTRIBUTING.md)。安全问题请按 [SECURITY.md](SECURITY.md) 私下报告，不要在公开 Issue 中粘贴个人证件照或未脱敏文档。

## 许可证

项目原创代码采用 [Apache License 2.0](LICENSE)。第三方组件和模型的许可说明见 [NOTICE](NOTICE)。

