# 开山工具箱架构与功能方案

## 产品边界

- 应用名：开山工具箱（Kaishan Toolbox）
- 包名：`com.kaishantoolbox.app`
- 平台：Android 10 及以上（`minSdk = 29`）
- 核心原则：离线优先、本地处理、无需账号、默认不上传任何用户文件
- 定位：面向高中生与日常学习场景的实用工具合集，覆盖课程方案中的 18 项功能

## 技术架构

应用采用单模块 Kotlin + Jetpack Compose 架构，按职责分为三层：

1. 界面层：`ui/` 下按“主页 + 工具页”组织，统一使用 Material 3 组件、系统文件选择器和相机拍照契约。
2. 业务层：`tools/` 下每个工具对应独立实现类，只负责参数编排、状态与结果；耗时任务在 `Dispatchers.IO` 执行。
3. 基础层：`core/` 下提供导出、路径安全和库适配。图像、PDF、Office、压缩包、视频、OCR、条码均调用成熟开源库或系统框架，不重复实现底层格式、编解码器和视觉算法。

依赖选择：

- Jetpack Compose + Material 3：界面
- OpenCV：文档边缘检测、透视变换、增强、阈值、GrabCut 抠图、修复与图片格式编解码
- ML Kit 中文文字识别：离线 OCR
- ML Kit 条码扫描与人像分割：二维码和主体抠图
- ZXing Core：二维码生成
- PDFBox Android：PDF 合并、拆分、旋转、提取、批注与可搜索 PDF
- POI on Android 5.2.5-4（centic9）：DOCX、XLSX、PPTX 读取
- Zip4j、Apache Commons Compress、Junrar、XZ：压缩包创建与解压
- AndroidX Media3 Transformer：视频压缩与 MP4 输出
- Android `PdfDocument`/`PdfRenderer`、`StaticLayout`：图片与 Office 内容转 PDF

## 数据与权限边界

- 不申请全盘存储权限；输入通过系统文件选择器或系统相机获得临时授权。
- 结果写入系统“下载”目录下的 `KaishanToolbox` 子目录，或应用私有工作目录。
- 相机拍照使用 `FileProvider` 临时 URI；不申请常驻相机权限。
- 所有识别、压缩、转码和文档转换都在本机完成，不调用远程接口；合并清单显式移除依赖带入的 `INTERNET` 与 `ACCESS_NETWORK_STATE` 权限。
- 删除 EXIF 的方式是把像素重新编码为新的 JPEG/PNG，而不是只修改扩展名。

## 18 项功能实现方案

### 扫描与识别

1. **文档扫描**：拍照或选择图片 → OpenCV 边缘检测与轮廓近似 → `getPerspectiveTransform` 透视校正 → CLAHE/自适应阈值增强 → 支持多页追加 → 导出多页 PDF。
2. **图片转文字 OCR**：支持批量图片和 PDF 页面 → ML Kit 中文/拉丁文字识别 → 汇总文本 → 保存 TXT 或生成带图片和隐藏 OCR 文本层的可搜索 PDF。
3. **公式识别**：使用同一离线 OCR 引擎读取公式图片，再把常见数学符号、上下标、希腊字母和常见分式/根号写法规范化为纯文本与 LaTeX；界面明确标注这是“OCR + 规则规范化”。

### 图像处理

4. **试卷还原**：用 OpenCV HSV 色彩分割提取彩色笔迹，再使用 OpenCV `inpaint` 修复并增强纸面；支持阈值调节。
5. **抠图**：支持 OpenCV GrabCut 自动主体分割、ML Kit 人像分割和手动擦除残留背景。
6. **标准证件照**：内置一寸（25×35 mm）、小一寸（22×32 mm）、大一寸（33×48 mm）、二寸（35×49 mm）、小二寸（35×45 mm）；300 DPI 计算像素尺寸，支持白/蓝/红背景和指定 KB 内压缩。
7. **基础图片编辑**：旋转、水平/垂直翻转、缩放、自由画笔、添加文字与矩形标注，结果导出为新图片。
8. **图片压缩**：支持质量滑块、最大边长限制和指定 KB 目标；二分/递进调整 JPEG 质量，必要时等比缩小尺寸。
9. **图片格式转换**：HEIC/AVIF 等系统可解码格式通过 Android `ImageDecoder` 读取，JPG/PNG/WebP/BMP/TIFF 通过 OpenCV `imgcodecs` 输出；某格式是否可读取决于设备系统解码器，界面会给出真实错误。
10. **图片拼接与分割**：支持横向/纵向长图拼接、2×2/3×3 网格拼接，以及按等分份数切分长图并批量导出。
11. **隐私遮挡**：框选区域做马赛克或模糊，添加文字水印，重新编码以移除 EXIF 位置信息。

### 文档处理

12. **PDF 工具箱**：图片转 PDF、PDF 转图片、多 PDF 合并、按页码拆分/提取、按页码重排、删页、旋转和重渲染压缩。
13. **PDF 批注**：渲染 PDF 页面后叠加高亮、下划线、自由手写与文字批注；保存时把批注扁平化到新 PDF，原文件不改动。
14. **Office 转 PDF**：用 POI on Android 5.2.5-4 读取 DOCX、XLSX、PPTX，再通过 PDFBox 排版输出 PDF；TXT/HTML 直接排版。不承诺保留复杂样式、动画或图表。

### 文件处理

15. **压缩与解压**：ZIP 创建/解压并支持密码；7Z 创建/解压，解压支持密码；TAR/GZIP 创建/解压；RAR 解压。所有路径进行 Zip Slip 越界防护。
16. **批量处理**：多图批量压缩、格式转换、OCR 和顺序重命名，汇总成功/失败数量并输出结果。

### 多媒体与其他

17. **视频压缩**：读取时长后按目标 MB 计算视频码率，使用 AndroidX Media3 Transformer 转码为 H.264 + AAC MP4。
18. **二维码**：从拍照或图片识别二维码/条码；输入文本、网址或 Wi-Fi 内容生成二维码 PNG。

## 验证策略

- JVM 单元测试覆盖：尺寸换算、压缩比计算、视频码率计算、页码解析、路径安全、批量命名、公式规范化、角点排序和业务编排。
- 真机测试覆盖：OpenCV 扫描/格式/抠图、OCR、条码、PDF、POI 文档转换、压缩包、人像分割、Media3 视频转码与安装启动。
- 构建验证：`testDebugUnitTest`、`lintDebug`、`assembleDebug`、`assembleRelease`（使用仓库内 debug 签名或用户提供的发布签名）。
- GitHub 发布：公开仓库、README、Apache-2.0 许可证、CI、贡献指南、问题模板和首个 Release 安装包。

