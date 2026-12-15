package com.kaishantoolbox.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kaishantoolbox.app.ui.screens.ArchiveScreen
import com.kaishantoolbox.app.ui.screens.BatchScreen
import com.kaishantoolbox.app.ui.screens.CutoutScreen
import com.kaishantoolbox.app.ui.screens.DocumentScanScreen
import com.kaishantoolbox.app.ui.screens.FormulaScreen
import com.kaishantoolbox.app.ui.screens.IdPhotoScreen
import com.kaishantoolbox.app.ui.screens.ImageCompressionScreen
import com.kaishantoolbox.app.ui.screens.ImageEditorScreen
import com.kaishantoolbox.app.ui.screens.ImageFormatScreen
import com.kaishantoolbox.app.ui.screens.ImageStitchSplitScreen
import com.kaishantoolbox.app.ui.screens.OcrScreen
import com.kaishantoolbox.app.ui.screens.OfficeScreen
import com.kaishantoolbox.app.ui.screens.PdfAnnotateScreen
import com.kaishantoolbox.app.ui.screens.PdfToolboxScreen
import com.kaishantoolbox.app.ui.screens.PrivacyMaskScreen
import com.kaishantoolbox.app.ui.screens.QrScreen
import com.kaishantoolbox.app.ui.screens.VideoScreen
import com.kaishantoolbox.app.ui.screens.WorksheetRestoreScreen

enum class ToolCategory(val label: String) {
    SCAN("扫描识别"),
    IMAGE("图像处理"),
    PDF("文档处理"),
    FILE("文件处理"),
    MEDIA("多媒体"),
    OTHER("其他工具"),
}

enum class ToolId(
    val title: String,
    val subtitle: String,
    val category: ToolCategory,
    val emoji: String,
    val accent: Color,
) {
    DOCUMENT_SCAN("文档扫描", "自动裁边、透视校正、多页导出", ToolCategory.SCAN, "▣", Color(0xFF0F766E)),
    OCR("图片转文字 OCR", "批量图片与 PDF 离线识别", ToolCategory.SCAN, "文", Color(0xFF2563EB)),
    FORMULA("公式识别", "离线 OCR + 常用 LaTeX 规范化", ToolCategory.SCAN, "∑", Color(0xFF7C3AED)),

    WORKSHEET_RESTORE("试卷还原", "擦除彩色笔迹、增强纸面", ToolCategory.IMAGE, "卷", Color(0xFFDC2626)),
    CUTOUT("抠图", "GrabCut、人像分割、手动擦除", ToolCategory.IMAGE, "抠", Color(0xFF059669)),
    ID_PHOTO("标准证件照", "一寸/二寸规格、换底色", ToolCategory.IMAGE, "照", Color(0xFFEA580C)),
    IMAGE_EDITOR("基础图片编辑", "旋转、翻转、缩放、画笔和文字", ToolCategory.IMAGE, "修", Color(0xFF0891B2)),
    COMPRESS("图片压缩", "质量、尺寸、指定 KB", ToolCategory.IMAGE, "缩", Color(0xFF4F46E5)),
    FORMAT("图片格式转换", "JPG/PNG/WebP/BMP/TIFF", ToolCategory.IMAGE, "格", Color(0xFF9333EA)),
    STITCH_SPLIT("拼接与分割", "长图拼接、网格拼接、长图切分", ToolCategory.IMAGE, "拼", Color(0xFFDB2777)),
    PRIVACY("隐私遮挡", "马赛克、模糊、水印、去 EXIF", ToolCategory.IMAGE, "隐", Color(0xFF475569)),

    PDF_TOOLBOX("PDF 工具箱", "转换、合并、拆分、重排、压缩", ToolCategory.PDF, "PDF", Color(0xFFB91C1C)),
    PDF_ANNOTATE("PDF 批注", "高亮、下划线、手写与表单", ToolCategory.PDF, "批", Color(0xFFC2410C)),
    OFFICE("Office 转 PDF", "Word、Excel、PPT、TXT、HTML", ToolCategory.PDF, "办", Color(0xFF1D4ED8)),

    ARCHIVE("压缩与解压", "ZIP/7Z/RAR/TAR/GZIP", ToolCategory.FILE, "压", Color(0xFF7C2D12)),
    BATCH("批量处理", "压缩、转换、OCR、重命名", ToolCategory.FILE, "批", Color(0xFF0D9488)),

    VIDEO("视频压缩", "按目标 MB 转码为 MP4", ToolCategory.MEDIA, "播", Color(0xFFBE123C)),
    QR("二维码", "生成与图片识别", ToolCategory.OTHER, "码", Color(0xFF111827)),
}

@Composable
fun KaishanApp() {
    var currentTool by remember { mutableStateOf<ToolId?>(null) }
    BackHandler(enabled = currentTool != null) {
        currentTool = null
    }
    val tool = currentTool
    if (tool == null) {
        HomeScreen(onOpen = { currentTool = it })
    } else {
        val back = { currentTool = null }
        when (tool) {
            ToolId.DOCUMENT_SCAN -> DocumentScanScreen(back)
            ToolId.OCR -> OcrScreen(back)
            ToolId.FORMULA -> FormulaScreen(back)
            ToolId.WORKSHEET_RESTORE -> WorksheetRestoreScreen(back)
            ToolId.CUTOUT -> CutoutScreen(back)
            ToolId.ID_PHOTO -> IdPhotoScreen(back)
            ToolId.IMAGE_EDITOR -> ImageEditorScreen(back)
            ToolId.COMPRESS -> ImageCompressionScreen(back)
            ToolId.FORMAT -> ImageFormatScreen(back)
            ToolId.STITCH_SPLIT -> ImageStitchSplitScreen(back)
            ToolId.PRIVACY -> PrivacyMaskScreen(back)
            ToolId.PDF_TOOLBOX -> PdfToolboxScreen(back)
            ToolId.PDF_ANNOTATE -> PdfAnnotateScreen(back)
            ToolId.OFFICE -> OfficeScreen(back)
            ToolId.ARCHIVE -> ArchiveScreen(back)
            ToolId.BATCH -> BatchScreen(back)
            ToolId.VIDEO -> VideoScreen(back)
            ToolId.QR -> QrScreen(back)
        }
    }
}

@Composable
private fun HomeScreen(onOpen: (ToolId) -> Unit) {
    var query by remember { mutableStateOf("") }
    var categoryLabel by remember { mutableStateOf("全部") }
    val categories = listOf("全部") + ToolCategory.entries.map { it.label }
    val filtered = remember(query, categoryLabel) {
        ToolId.entries.filter { tool ->
            val categoryOk = categoryLabel == "全部" || tool.category.label == categoryLabel
            val queryOk = query.isBlank() ||
                tool.title.contains(query.trim(), ignoreCase = true) ||
                tool.subtitle.contains(query.trim(), ignoreCase = true)
            categoryOk && queryOk
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                HeroCard()
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("搜索 18 项工具") },
                )
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    categories.forEach { category ->
                        FilterChip(
                            selected = categoryLabel == category,
                            onClick = { categoryLabel = category },
                            label = { Text(category) },
                        )
                    }
                }
            }
            if (filtered.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "没有匹配的工具，换个关键词试试。",
                            modifier = Modifier.padding(24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(filtered, key = { it.name }) { tool ->
                    ToolCard(tool = tool, onClick = { onOpen(tool) })
                }
            }
        }
    }
}

@Composable
private fun HeroCard() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF0F766E), Color(0xFF0E7490), Color(0xFF1D4ED8)),
                ),
            )
            .padding(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "开山工具箱",
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
            )
            Text(
                "离线处理 · 本地优先 · 无账号 · 18 项学习与日常工具",
                color = Color.White.copy(alpha = 0.9f),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("OpenCV", "ML Kit", "PDFBox", "Media3").forEach { label ->
                    Surface(
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            label,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolCard(tool: ToolId, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(tool.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    tool.emoji,
                    color = tool.accent,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                )
            }
            Text(
                tool.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                tool.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                tool.category.label,
                style = MaterialTheme.typography.labelSmall,
                color = tool.accent,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

