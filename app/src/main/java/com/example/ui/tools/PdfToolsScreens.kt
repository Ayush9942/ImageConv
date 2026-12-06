package com.example.ui.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CallMerge
import androidx.compose.material.icons.outlined.CallSplit
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ExportableFile
import com.example.data.ImageStorageRepository
import com.example.data.OutputFormat
import com.example.data.ToolkitExportHelper
import com.example.tools.image.ImageToolkitEngine
import com.example.tools.pdf.PageNumberFormat
import com.example.tools.pdf.PageNumberPosition
import com.example.tools.pdf.PdfMetadataInfo
import com.example.tools.pdf.PdfPageSizeOption
import com.example.tools.pdf.PdfToolkitEngine
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.ProcessingBanner
import com.example.ui.components.QuickImageEditDialog
import com.example.ui.components.ToolScaffold
import com.example.ui.components.ToolSectionCard
import com.example.ui.components.UnifiedExportCard
import com.example.ui.components.quickRotateImageUri
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class PickedPdfFile(
    val file: File,
    val displayName: String,
    val pageCount: Int
)

// Helper composable for single PDF selection + preview of first page
@Composable
private fun PdfPickerSection(
    pickedPdf: PickedPdfFile?,
    previewBitmap: Bitmap?,
    onPickPdf: () -> Unit
) {
    ToolSectionCard(title = "Select PDF Document", icon = Icons.Outlined.PictureAsPdf) {
        Button(
            onClick = onPickPdf,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Icon(Icons.Outlined.FolderOpen, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (pickedPdf == null) "Choose PDF File" else "Change PDF File")
        }
        if (pickedPdf != null) {
            Text(
                text = "${pickedPdf.displayName} • ${pickedPdf.pageCount} page(s) • ${ImageStorageRepository.formatFileSize(pickedPdf.file.length())}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = MaterialTheme.colorScheme.primary
            )
            previewBitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "PDF first page preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 1. IMAGE TO PDF
// ---------------------------------------------------------------------------
@Composable
fun ImageToPdfScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var images by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pageSize by remember { mutableStateOf(PdfPageSizeOption.A4) }
    var withMargins by remember { mutableStateOf(true) }
    var customName by remember { mutableStateOf("ImageConv_Document") }
    var processing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    val multiGallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) {
        if (it.isNotEmpty()) { images = images + it; results = emptyList() }
    }
    val multiFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) { images = images + it; results = emptyList() }
    }

    ToolScaffold("Image to PDF", "Crop, edit & combine images into a PDF", onNavigateBack, snackbar) {
        ErrorBannerCard(message = error, onDismiss = { error = null })
        ToolSectionCard(title = "Selected Images (${images.size})", icon = Icons.Outlined.PhotoLibrary) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { multiGallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Add Gallery") }
                FilledTonalButton(
                    onClick = { multiFiles.launch(arrayOf("image/*")) },
                    shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Add Files") }
            }
            if (images.isNotEmpty()) {
                Text(
                    text = "Tap the crop or rotate icon on any page to edit before creating your PDF.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            images.forEachIndexed { idx, uri ->
                val name = remember(uri) { ToolkitExportHelper.queryDisplayName(context, uri, "Image ${idx + 1}") }
                PdfEditableImageRow(
                    index = idx,
                    uri = uri,
                    label = "${idx + 1}. $name",
                    canMoveUp = idx > 0,
                    canMoveDown = idx < images.lastIndex,
                    onEdit = { editingIndex = idx },
                    onQuickRotate = {
                        scope.launch {
                            val rotated = quickRotateImageUri(context, uri)
                            if (rotated != null) {
                                images = images.toMutableList().apply { set(idx, rotated) }
                                results = emptyList()
                            }
                        }
                    },
                    onMoveUp = { images = images.toMutableList().apply { val x = removeAt(idx); add(idx - 1, x) } },
                    onMoveDown = { images = images.toMutableList().apply { val x = removeAt(idx); add(idx + 1, x) } },
                    onRemove = { images = images.toMutableList().apply { removeAt(idx) } }
                )
            }
        }

        val editIdx = editingIndex
        if (editIdx != null && editIdx in images.indices) {
            QuickImageEditDialog(
                sourceUri = images[editIdx],
                title = "Edit & Crop Page ${editIdx + 1}",
                onDismiss = { editingIndex = null },
                onApplied = { editedUri ->
                    editingIndex = null
                    images = images.toMutableList().apply { set(editIdx, editedUri) }
                    results = emptyList()
                }
            )
        }

        if (images.isNotEmpty()) {
            ToolSectionCard(title = "PDF Layout") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PdfPageSizeOption.entries.forEach { opt ->
                        FilterChip(selected = pageSize == opt, onClick = { pageSize = opt }, label = { Text(opt.label) })
                    }
                }
                if (pageSize != PdfPageSizeOption.FIT_IMAGE) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Page margins", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = withMargins, onCheckedChange = { withMargins = it })
                    }
                }
                OutlinedTextField(
                    value = customName, onValueChange = { customName = it },
                    label = { Text("Output PDF filename") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    scope.launch {
                        processing = true; error = null; progress = 0.05f
                        try {
                            val out = withContext(Dispatchers.IO) {
                                PdfToolkitEngine.imagesToPdf(
                                    context, images, pageSize,
                                    marginPt = if (withMargins) 24f else 0f,
                                    customName = customName
                                ) { progress = it }
                            }
                            results = listOf(out)
                        } catch (e: Exception) {
                            error = e.message ?: "Failed to create PDF."
                        } finally { processing = false }
                    }
                },
                enabled = !processing, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(Icons.Outlined.PictureAsPdf, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Create PDF (${images.size} page${if (images.size == 1) "" else "s"})")
            }
        }
        if (processing) ProcessingBanner("Generating PDF…", progress)
        UnifiedExportCard(results, snackbar)
    }
}

// ---------------------------------------------------------------------------
// 2. PDF TO IMAGE
// ---------------------------------------------------------------------------
@Composable
fun PdfToImageScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var picked by remember { mutableStateOf<PickedPdfFile?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var format by remember { mutableStateOf(OutputFormat.PNG) }
    var rangeText by remember { mutableStateOf("") }
    var renderWidth by remember { mutableIntStateOf(1600) }
    var processing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                processing = true; error = null; results = emptyList()
                try {
                    val (loaded, bmp) = withContext(Dispatchers.IO) {
                        val f = ToolkitExportHelper.copyUriToTempFile(context, uri, "pdf_in", "pdf")
                        val count = PdfToolkitEngine.getPageCount(f)
                        val name = ToolkitExportHelper.queryDisplayName(context, uri, "document.pdf")
                        val first = PdfToolkitEngine.renderPageBitmap(f, 0, 720)
                        PickedPdfFile(f, name, count) to first
                    }
                    picked = loaded
                    rangeText = "1-${loaded.pageCount}"
                    preview = bmp
                } catch (e: Exception) {
                    error = e.message ?: "Unable to read PDF."
                } finally { processing = false }
            }
        }
    }

    ToolScaffold("PDF to Image", "Export PDF pages as high-res images", onNavigateBack, snackbar) {
        ErrorBannerCard(message = error, onDismiss = { error = null })
        PdfPickerSection(picked, preview) { pdfPicker.launch(arrayOf("application/pdf")) }

        picked?.let { pdf ->
            ToolSectionCard(title = "Export Options", icon = Icons.Outlined.Image) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(OutputFormat.PNG, OutputFormat.JPG, OutputFormat.WEBP).forEach { fmt ->
                        FilterChip(selected = format == fmt, onClick = { format = fmt }, label = { Text(fmt.displayName) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1200 to "Standard", 1600 to "High", 2200 to "Ultra").forEach { (w, lbl) ->
                        FilterChip(selected = renderWidth == w, onClick = { renderWidth = w }, label = { Text(lbl) })
                    }
                }
                OutlinedTextField(
                    value = rangeText, onValueChange = { rangeText = it },
                    label = { Text("Pages (e.g. 1-${pdf.pageCount} or 1, 3)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    scope.launch {
                        processing = true; error = null; progress = 0.05f
                        try {
                            val pages = if (rangeText.isBlank()) (0 until pdf.pageCount).toList()
                            else PdfToolkitEngine.parsePageRange(rangeText, pdf.pageCount)
                            val base = ImageStorageRepository.stripExtension(pdf.displayName)
                            val out = withContext(Dispatchers.IO) {
                                PdfToolkitEngine.pdfToImages(context, pdf.file, pages, format, renderWidth, base) { progress = it }
                            }
                            results = out
                        } catch (e: Exception) {
                            error = e.message ?: "Failed to render PDF pages."
                        } finally { processing = false }
                    }
                },
                enabled = !processing, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) { Text("Convert PDF Pages to ${format.displayName}") }
        }
        if (processing) ProcessingBanner("Rendering PDF pages…", progress)
        UnifiedExportCard(results, snackbar)
    }
}

// ---------------------------------------------------------------------------
// 3. PDF COMPRESSOR
// ---------------------------------------------------------------------------
@Composable
fun PdfCompressorScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var picked by remember { mutableStateOf<PickedPdfFile?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var presetIdx by remember { mutableIntStateOf(1) } // 0=Light, 1=Balanced, 2=Strong
    var customName by remember { mutableStateOf("") }
    var processing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                processing = true; error = null; results = emptyList()
                try {
                    val (loaded, bmp) = withContext(Dispatchers.IO) {
                        val f = ToolkitExportHelper.copyUriToTempFile(context, uri, "pdf_cmp", "pdf")
                        val c = PdfToolkitEngine.getPageCount(f)
                        val n = ToolkitExportHelper.queryDisplayName(context, uri, "document.pdf")
                        PickedPdfFile(f, n, c) to PdfToolkitEngine.renderPageBitmap(f, 0, 720)
                    }
                    picked = loaded
                    customName = "${ImageStorageRepository.stripExtension(loaded.displayName)}_compressed"
                    preview = bmp
                } catch (e: Exception) { error = e.message ?: "Failed to open PDF." }
                finally { processing = false }
            }
        }
    }

    ToolScaffold("PDF Compressor", "Reduce PDF file size cleanly", onNavigateBack, snackbar) {
        ErrorBannerCard(message = error, onDismiss = { error = null })
        PdfPickerSection(picked, preview) { pdfPicker.launch(arrayOf("application/pdf")) }

        picked?.let { pdf ->
            ToolSectionCard(title = "Compression Level", icon = Icons.Outlined.Compress) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Light", "Balanced", "Strong").forEachIndexed { idx, lbl ->
                        FilterChip(selected = presetIdx == idx, onClick = { presetIdx = idx }, label = { Text(lbl) })
                    }
                }
                OutlinedTextField(
                    value = customName, onValueChange = { customName = it },
                    label = { Text("Output filename") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
            Button(
                onClick = {
                    val (q, w) = when (presetIdx) {
                        0 -> 0.80f to 1500
                        1 -> 0.60f to 1150
                        else -> 0.40f to 850
                    }
                    scope.launch {
                        processing = true; error = null; progress = 0.05f
                        try {
                            val out = withContext(Dispatchers.IO) {
                                PdfToolkitEngine.compressPdf(context, pdf.file, q, w, customName) { progress = it }
                            }
                            results = listOf(out)
                        } catch (e: Exception) { error = e.message ?: "Compression failed." }
                        finally { processing = false }
                    }
                },
                enabled = !processing, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) { Text("Compress PDF") }
        }
        if (processing) ProcessingBanner("Compressing PDF…", progress)
        UnifiedExportCard(results, snackbar)
    }
}

// ---------------------------------------------------------------------------
// 4. MERGE PDF
// ---------------------------------------------------------------------------
@Composable
fun MergePdfScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var files by remember { mutableStateOf<List<PickedPdfFile>>(emptyList()) }
    var customName by remember { mutableStateOf("ImageConv_Merged") }
    var processing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }

    val multiPdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                processing = true; error = null; results = emptyList()
                try {
                    val added = withContext(Dispatchers.IO) {
                        uris.map { uri ->
                            val f = ToolkitExportHelper.copyUriToTempFile(context, uri, "merge", "pdf")
                            val c = PdfToolkitEngine.getPageCount(f)
                            val n = ToolkitExportHelper.queryDisplayName(context, uri, "document.pdf")
                            PickedPdfFile(f, n, c)
                        }
                    }
                    files = files + added
                } catch (e: Exception) { error = e.message ?: "Could not load selected PDFs." }
                finally { processing = false }
            }
        }
    }

    ToolScaffold("Merge PDF", "Combine multiple PDFs in order", onNavigateBack, snackbar) {
        ErrorBannerCard(message = error, onDismiss = { error = null })
        ToolSectionCard(title = "PDF Queue (${files.size})", icon = Icons.Outlined.CallMerge) {
            Button(
                onClick = { multiPdfPicker.launch(arrayOf("application/pdf")) },
                shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Add PDF Files") }

            files.forEachIndexed { idx, item ->
                ReorderableItemRow(
                    label = "${idx + 1}. ${item.displayName} (${item.pageCount}p)",
                    canMoveUp = idx > 0,
                    canMoveDown = idx < files.lastIndex,
                    onMoveUp = { files = files.toMutableList().apply { val x = removeAt(idx); add(idx - 1, x) } },
                    onMoveDown = { files = files.toMutableList().apply { val x = removeAt(idx); add(idx + 1, x) } },
                    onRemove = { files = files.toMutableList().apply { removeAt(idx) } }
                )
            }
        }

        if (files.size >= 2) {
            ToolSectionCard(title = "Output") {
                OutlinedTextField(
                    value = customName, onValueChange = { customName = it },
                    label = { Text("Merged PDF filename") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
            Button(
                onClick = {
                    scope.launch {
                        processing = true; error = null
                        try {
                            val out = withContext(Dispatchers.IO) {
                                PdfToolkitEngine.mergePdfs(context, files.map { it.file }, customName)
                            }
                            results = listOf(out)
                        } catch (e: Exception) { error = e.message ?: "Merge failed." }
                        finally { processing = false }
                    }
                },
                enabled = !processing, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) { Text("Merge ${files.size} PDFs") }
        }
        if (processing) ProcessingBanner("Merging PDFs…")
        UnifiedExportCard(results, snackbar)
    }
}

// ---------------------------------------------------------------------------
// 5. SPLIT PDF
// ---------------------------------------------------------------------------
@Composable
fun SplitPdfScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var picked by remember { mutableStateOf<PickedPdfFile?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var rangeText by remember { mutableStateOf("1-1") }
    var splitEach by remember { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                processing = true; error = null; results = emptyList()
                try {
                    val (loaded, bmp) = withContext(Dispatchers.IO) {
                        val f = ToolkitExportHelper.copyUriToTempFile(context, uri, "split", "pdf")
                        val c = PdfToolkitEngine.getPageCount(f)
                        val n = ToolkitExportHelper.queryDisplayName(context, uri, "document.pdf")
                        PickedPdfFile(f, n, c) to PdfToolkitEngine.renderPageBitmap(f, 0, 720)
                    }
                    picked = loaded
                    rangeText = "1-${loaded.pageCount}"
                    preview = bmp
                } catch (e: Exception) { error = e.message ?: "Unable to read PDF." }
                finally { processing = false }
            }
        }
    }

    ToolScaffold("Split PDF", "Extract page ranges or separate pages", onNavigateBack, snackbar) {
        ErrorBannerCard(message = error, onDismiss = { error = null })
        PdfPickerSection(picked, preview) { pdfPicker.launch(arrayOf("application/pdf")) }

        picked?.let { pdf ->
            ToolSectionCard(title = "Split Options", icon = Icons.Outlined.CallSplit) {
                OutlinedTextField(
                    value = rangeText, onValueChange = { rangeText = it },
                    label = { Text("Page range (e.g. 1-3, 5)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Export each page as separate PDF", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = splitEach, onCheckedChange = { splitEach = it })
                }
            }
            Button(
                onClick = {
                    scope.launch {
                        processing = true; error = null
                        try {
                            val base = ImageStorageRepository.stripExtension(pdf.displayName)
                            val out = withContext(Dispatchers.IO) {
                                PdfToolkitEngine.splitPdf(context, pdf.file, rangeText, splitEach, base)
                            }
                            results = out
                        } catch (e: Exception) { error = e.message ?: "Split failed." }
                        finally { processing = false }
                    }
                },
                enabled = !processing, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) { Text("Split PDF") }
        }
        if (processing) ProcessingBanner("Splitting PDF…")
        UnifiedExportCard(results, snackbar)
    }
}

// ---------------------------------------------------------------------------
// 6. ADD PAGES TO PDF
// ---------------------------------------------------------------------------
@Composable
fun AddPagesPdfScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var basePdf by remember { mutableStateOf<PickedPdfFile?>(null) }
    var extraPdf by remember { mutableStateOf<PickedPdfFile?>(null) }
    var extraImages by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var insertPosText by remember { mutableStateOf("1") }
    var customName by remember { mutableStateOf("updated_document") }
    var processing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }
    var editingExtraIdx by remember { mutableStateOf<Int?>(null) }

    val basePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    val f = ToolkitExportHelper.copyUriToTempFile(context, uri, "base_add", "pdf")
                    PickedPdfFile(f, ToolkitExportHelper.queryDisplayName(context, uri, "base.pdf"), PdfToolkitEngine.getPageCount(f))
                }
                basePdf = loaded
                insertPosText = (loaded.pageCount + 1).toString()
                customName = "${ImageStorageRepository.stripExtension(loaded.displayName)}_updated"
                results = emptyList()
            }
        }
    }
    val extraPdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    val f = ToolkitExportHelper.copyUriToTempFile(context, uri, "extra_add", "pdf")
                    PickedPdfFile(f, ToolkitExportHelper.queryDisplayName(context, uri, "extra.pdf"), PdfToolkitEngine.getPageCount(f))
                }
                extraPdf = loaded
            }
        }
    }
    val extraImgPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) {
        if (it.isNotEmpty()) extraImages = extraImages + it
    }

    ToolScaffold("Add Pages to PDF", "Insert edited images or PDF pages anywhere", onNavigateBack, snackbar) {
        ErrorBannerCard(message = error, onDismiss = { error = null })
        PdfPickerSection(basePdf, null) { basePicker.launch(arrayOf("application/pdf")) }

        basePdf?.let { pdf ->
            ToolSectionCard(title = "Pages to Insert", icon = Icons.Outlined.AddCircleOutline) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = { extraImgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Add Images") }
                    FilledTonalButton(
                        onClick = { extraPdfPicker.launch(arrayOf("application/pdf")) },
                        shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Add PDF") }
                }
                if (extraPdf != null) {
                    Text("PDF to insert: ${extraPdf!!.displayName} (${extraPdf!!.pageCount} pages)", style = MaterialTheme.typography.bodySmall)
                }
                if (extraImages.isNotEmpty()) {
                    Text("Images to insert (${extraImages.size}) — crop or rotate before adding:", style = MaterialTheme.typography.bodySmall)
                    extraImages.forEachIndexed { idx, imgUri ->
                        val name = remember(imgUri) { ToolkitExportHelper.queryDisplayName(context, imgUri, "Image ${idx + 1}") }
                        PdfEditableImageRow(
                            index = idx,
                            uri = imgUri,
                            label = "${idx + 1}. $name",
                            canMoveUp = idx > 0,
                            canMoveDown = idx < extraImages.lastIndex,
                            onEdit = { editingExtraIdx = idx },
                            onQuickRotate = {
                                scope.launch {
                                    val rotated = quickRotateImageUri(context, imgUri)
                                    if (rotated != null) {
                                        extraImages = extraImages.toMutableList().apply { set(idx, rotated) }
                                    }
                                }
                            },
                            onMoveUp = { extraImages = extraImages.toMutableList().apply { val x = removeAt(idx); add(idx - 1, x) } },
                            onMoveDown = { extraImages = extraImages.toMutableList().apply { val x = removeAt(idx); add(idx + 1, x) } },
                            onRemove = { extraImages = extraImages.toMutableList().apply { removeAt(idx) } }
                        )
                    }
                }
                val addEditIdx = editingExtraIdx
                if (addEditIdx != null && addEditIdx in extraImages.indices) {
                    QuickImageEditDialog(
                        sourceUri = extraImages[addEditIdx],
                        title = "Edit & Crop Inserted Image ${addEditIdx + 1}",
                        onDismiss = { editingExtraIdx = null },
                        onApplied = { editedUri ->
                            editingExtraIdx = null
                            extraImages = extraImages.toMutableList().apply { set(addEditIdx, editedUri) }
                        }
                    )
                }
                OutlinedTextField(
                    value = insertPosText,
                    onValueChange = { insertPosText = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text("Insert at page position (1 to ${pdf.pageCount + 1})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customName, onValueChange = { customName = it },
                    label = { Text("Output filename") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }

            Button(
                onClick = {
                    if (extraPdf == null && extraImages.isEmpty()) {
                        error = "Add at least one image or PDF to insert."
                        return@Button
                    }
                    scope.launch {
                        processing = true; error = null
                        try {
                            val pos = insertPosText.toIntOrNull() ?: (pdf.pageCount + 1)
                            val out = withContext(Dispatchers.IO) {
                                PdfToolkitEngine.addPagesToPdf(context, pdf.file, extraPdf?.file, extraImages, pos, customName)
                            }
                            results = listOf(out)
                        } catch (e: Exception) { error = e.message ?: "Failed to insert pages." }
                        finally { processing = false }
                    }
                },
                enabled = !processing, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) { Text("Insert Pages & Build PDF") }
        }
        if (processing) ProcessingBanner("Updating PDF…")
        UnifiedExportCard(results, snackbar)
    }
}

// ---------------------------------------------------------------------------
// 7. REMOVE PAGES
// ---------------------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RemovePagesPdfScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var picked by remember { mutableStateOf<PickedPdfFile?>(null) }
    var selectedToRemove by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var customName by remember { mutableStateOf("") }
    var processing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    val f = ToolkitExportHelper.copyUriToTempFile(context, uri, "rm_pdf", "pdf")
                    PickedPdfFile(f, ToolkitExportHelper.queryDisplayName(context, uri, "doc.pdf"), PdfToolkitEngine.getPageCount(f))
                }
                picked = loaded; selectedToRemove = emptySet(); results = emptyList()
                customName = "${ImageStorageRepository.stripExtension(loaded.displayName)}_trimmed"
            }
        }
    }

    ToolScaffold("Remove PDF Pages", "Tap pages to delete from PDF", onNavigateBack, snackbar) {
        ErrorBannerCard(message = error, onDismiss = { error = null })
        PdfPickerSection(picked, null) { picker.launch(arrayOf("application/pdf")) }

        picked?.let { pdf ->
            ToolSectionCard(title = "Tap Pages to Remove (${selectedToRemove.size} selected)", icon = Icons.Outlined.DeleteOutline) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0 until pdf.pageCount) {
                        val marked = i in selectedToRemove
                        FilterChip(
                            selected = marked,
                            onClick = {
                                selectedToRemove = if (marked) selectedToRemove - i else selectedToRemove + i
                            },
                            label = { Text("Page ${i + 1}") }
                        )
                    }
                }
                OutlinedTextField(
                    value = customName, onValueChange = { customName = it },
                    label = { Text("Output filename") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
            Button(
                onClick = {
                    if (selectedToRemove.isEmpty()) { error = "Select at least one page to remove."; return@Button }
                    scope.launch {
                        processing = true; error = null
                        try {
                            val out = withContext(Dispatchers.IO) {
                                PdfToolkitEngine.removePages(context, pdf.file, selectedToRemove, customName)
                            }
                            results = listOf(out)
                        } catch (e: Exception) { error = e.message ?: "Failed to remove pages." }
                        finally { processing = false }
                    }
                },
                enabled = !processing, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) { Text("Remove ${selectedToRemove.size} Page(s)") }
        }
        if (processing) ProcessingBanner("Rebuilding PDF…")
        UnifiedExportCard(results, snackbar)
    }
}

// ---------------------------------------------------------------------------
// 8. REORDER PAGES
// ---------------------------------------------------------------------------
@Composable
fun ReorderPagesPdfScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var picked by remember { mutableStateOf<PickedPdfFile?>(null) }
    var pageOrder by remember { mutableStateOf<List<Int>>(emptyList()) }
    var customName by remember { mutableStateOf("") }
    var processing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    val f = ToolkitExportHelper.copyUriToTempFile(context, uri, "reord_pdf", "pdf")
                    PickedPdfFile(f, ToolkitExportHelper.queryDisplayName(context, uri, "doc.pdf"), PdfToolkitEngine.getPageCount(f))
                }
                picked = loaded
                pageOrder = (0 until loaded.pageCount).toList()
                customName = "${ImageStorageRepository.stripExtension(loaded.displayName)}_reordered"
                results = emptyList()
            }
        }
    }

    ToolScaffold("Reorder PDF Pages", "Arrange pages in custom sequence", onNavigateBack, snackbar) {
        ErrorBannerCard(message = error, onDismiss = { error = null })
        PdfPickerSection(picked, null) { picker.launch(arrayOf("application/pdf")) }

        picked?.let { pdf ->
            ToolSectionCard(title = "Page Sequence", icon = Icons.Outlined.SwapVert) {
                FilledTonalButton(
                    onClick = { pageOrder = pageOrder.reversed() },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Reverse All Pages") }

                pageOrder.forEachIndexed { pos, origIdx ->
                    ReorderableItemRow(
                        label = "Position ${pos + 1}  ←  Original Page ${origIdx + 1}",
                        canMoveUp = pos > 0,
                        canMoveDown = pos < pageOrder.lastIndex,
                        onMoveUp = { pageOrder = pageOrder.toMutableList().apply { val x = removeAt(pos); add(pos - 1, x) } },
                        onMoveDown = { pageOrder = pageOrder.toMutableList().apply { val x = removeAt(pos); add(pos + 1, x) } },
                        onRemove = null
                    )
                }
                OutlinedTextField(
                    value = customName, onValueChange = { customName = it },
                    label = { Text("Output filename") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
            Button(
                onClick = {
                    scope.launch {
                        processing = true; error = null
                        try {
                            val out = withContext(Dispatchers.IO) {
                                PdfToolkitEngine.reorderPages(context, pdf.file, pageOrder, customName)
                            }
                            results = listOf(out)
                        } catch (e: Exception) { error = e.message ?: "Failed to reorder pages." }
                        finally { processing = false }
                    }
                },
                enabled = !processing, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) { Text("Save Reordered PDF") }
        }
        if (processing) ProcessingBanner("Reordering pages…")
        UnifiedExportCard(results, snackbar)
    }
}

// ---------------------------------------------------------------------------
// 9. ROTATE PDF PAGES
// ---------------------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RotatePdfScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var picked by remember { mutableStateOf<PickedPdfFile?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var selectedPages by remember { mutableStateOf<Set<Int>>(emptySet()) } // empty = all
    var degrees by remember { mutableIntStateOf(90) }
    var customName by remember { mutableStateOf("") }
    var processing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val (loaded, bmp) = withContext(Dispatchers.IO) {
                    val f = ToolkitExportHelper.copyUriToTempFile(context, uri, "rot_pdf", "pdf")
                    val c = PdfToolkitEngine.getPageCount(f)
                    PickedPdfFile(f, ToolkitExportHelper.queryDisplayName(context, uri, "doc.pdf"), c) to
                        PdfToolkitEngine.renderPageBitmap(f, 0, 720)
                }
                picked = loaded; selectedPages = emptySet(); results = emptyList()
                customName = "${ImageStorageRepository.stripExtension(loaded.displayName)}_rotated"
                preview = bmp
            }
        }
    }

    ToolScaffold("Rotate PDF Pages", "Rotate all or selected pages", onNavigateBack, snackbar) {
        ErrorBannerCard(message = error, onDismiss = { error = null })
        PdfPickerSection(picked, preview) { picker.launch(arrayOf("application/pdf")) }

        picked?.let { pdf ->
            ToolSectionCard(title = "Rotation Angle", icon = Icons.Outlined.Rotate90DegreesCw) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(90, 180, 270).forEach { deg ->
                        FilterChip(selected = degrees == deg, onClick = { degrees = deg }, label = { Text("${deg}° CW") })
                    }
                }
                Text("Select specific pages (leave none selected to rotate all):", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in 0 until pdf.pageCount) {
                        val sel = i in selectedPages
                        FilterChip(
                            selected = sel,
                            onClick = { selectedPages = if (sel) selectedPages - i else selectedPages + i },
                            label = { Text("P${i + 1}") }
                        )
                    }
                }
                OutlinedTextField(
                    value = customName, onValueChange = { customName = it },
                    label = { Text("Output filename") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
            Button(
                onClick = {
                    scope.launch {
                        processing = true; error = null
                        try {
                            val out = withContext(Dispatchers.IO) {
                                PdfToolkitEngine.rotatePdfPages(context, pdf.file, selectedPages, degrees, customName)
                            }
                            results = listOf(out)
                        } catch (e: Exception) { error = e.message ?: "Rotation failed." }
                        finally { processing = false }
                    }
                },
                enabled = !processing, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) { Text("Rotate PDF (${degrees}°)") }
        }
        if (processing) ProcessingBanner("Rotating PDF pages…")
        UnifiedExportCard(results, snackbar)
    }
}

// ---------------------------------------------------------------------------
// 11. PDF METADATA VIEWER
// ---------------------------------------------------------------------------
@Composable
fun PdfMetadataScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var info by remember { mutableStateOf<PdfMetadataInfo?>(null) }
    var processing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                processing = true; error = null
                try {
                    info = withContext(Dispatchers.IO) {
                        val f = ToolkitExportHelper.copyUriToTempFile(context, uri, "meta_pdf", "pdf")
                        val n = ToolkitExportHelper.queryDisplayName(context, uri, "document.pdf")
                        PdfToolkitEngine.readPdfMetadata(context, f, n)
                    }
                } catch (e: Exception) { error = e.message ?: "Unable to read PDF metadata." }
                finally { processing = false }
            }
        }
    }

    ToolScaffold("PDF Metadata Viewer", "Inspect document info & properties", onNavigateBack, snackbar) {
        ErrorBannerCard(message = error, onDismiss = { error = null })
        ToolSectionCard(title = "Select PDF", icon = Icons.Outlined.Info) {
            Button(
                onClick = { picker.launch(arrayOf("application/pdf")) },
                shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("Choose PDF File") }
        }
        if (processing) ProcessingBanner("Inspecting PDF metadata…")

        info?.let { m ->
            val rows = listOf(
                "Filename" to m.fileName,
                "File Size" to ImageStorageRepository.formatFileSize(m.fileSizeBytes),
                "Pages" to m.pageCount.toString(),
                "PDF Version" to m.pdfVersion,
                "Encrypted" to if (m.isEncrypted) "Yes" else "No",
                "Title" to m.title,
                "Author" to m.author,
                "Subject" to m.subject,
                "Keywords" to m.keywords,
                "Creator" to m.creator,
                "Producer" to m.producer,
                "Created" to m.creationDate,
                "Modified" to m.modificationDate
            )
            ToolSectionCard(title = "Document Properties", icon = Icons.Outlined.PictureAsPdf) {
                rows.forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = v,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                FilledTonalButton(
                    onClick = {
                        val summary = rows.joinToString("\n") { "${it.first}: ${it.second}" }
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("PDF Metadata", summary))
                        scope.launch { snackbar.showSnackbar("Metadata copied to clipboard") }
                    },
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.ContentCopy, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy All Metadata")
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 12. PAGE NUMBERING
// ---------------------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageNumberingPdfScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var picked by remember { mutableStateOf<PickedPdfFile?>(null) }
    var position by remember { mutableStateOf(PageNumberPosition.BOTTOM_CENTER) }
    var format by remember { mutableStateOf(PageNumberFormat.PAGE_X_OF_Y) }
    var customName by remember { mutableStateOf("") }
    var processing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    val f = ToolkitExportHelper.copyUriToTempFile(context, uri, "num_pdf", "pdf")
                    PickedPdfFile(f, ToolkitExportHelper.queryDisplayName(context, uri, "doc.pdf"), PdfToolkitEngine.getPageCount(f))
                }
                picked = loaded; results = emptyList()
                customName = "${ImageStorageRepository.stripExtension(loaded.displayName)}_numbered"
            }
        }
    }

    ToolScaffold("Page Numbering", "Stamp page numbers onto PDF", onNavigateBack, snackbar) {
        ErrorBannerCard(message = error, onDismiss = { error = null })
        PdfPickerSection(picked, null) { picker.launch(arrayOf("application/pdf")) }

        picked?.let { pdf ->
            ToolSectionCard(title = "Numbering Style", icon = Icons.Outlined.FormatListNumbered) {
                Text("Position", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PageNumberPosition.entries.forEach { pos ->
                        FilterChip(selected = position == pos, onClick = { position = pos }, label = { Text(pos.label) })
                    }
                }
                Text("Format", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PageNumberFormat.entries.forEach { fmt ->
                        FilterChip(selected = format == fmt, onClick = { format = fmt }, label = { Text(fmt.label) })
                    }
                }
                OutlinedTextField(
                    value = customName, onValueChange = { customName = it },
                    label = { Text("Output filename") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
            Button(
                onClick = {
                    scope.launch {
                        processing = true; error = null
                        try {
                            val out = withContext(Dispatchers.IO) {
                                PdfToolkitEngine.addPageNumbers(context, pdf.file, position, format, 11f, customName)
                            }
                            results = listOf(out)
                        } catch (e: Exception) { error = e.message ?: "Failed to add page numbers." }
                        finally { processing = false }
                    }
                },
                enabled = !processing, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) { Text("Add Page Numbers") }
        }
        if (processing) ProcessingBanner("Stamping page numbers…")
        UnifiedExportCard(results, snackbar)
    }
}

// ---------------------------------------------------------------------------
// 13. PDF PASSWORD PROTECTION
// ---------------------------------------------------------------------------
@Composable
fun ProtectPdfScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var picked by remember { mutableStateOf<PickedPdfFile?>(null) }
    var userPassword by remember { mutableStateOf("") }
    var ownerPassword by remember { mutableStateOf("") }
    var allowPrinting by remember { mutableStateOf(true) }
    var allowCopying by remember { mutableStateOf(false) }
    var customName by remember { mutableStateOf("") }
    var processing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<ExportableFile>>(emptyList()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val loaded = withContext(Dispatchers.IO) {
                    val f = ToolkitExportHelper.copyUriToTempFile(context, uri, "lock_pdf", "pdf")
                    PickedPdfFile(f, ToolkitExportHelper.queryDisplayName(context, uri, "doc.pdf"), PdfToolkitEngine.getPageCount(f))
                }
                picked = loaded; results = emptyList()
                customName = "${ImageStorageRepository.stripExtension(loaded.displayName)}_protected"
            }
        }
    }

    ToolScaffold("PDF Password Protect", "Encrypt PDF with 128-bit password", onNavigateBack, snackbar) {
        ErrorBannerCard(message = error, onDismiss = { error = null })
        PdfPickerSection(picked, null) { picker.launch(arrayOf("application/pdf")) }

        picked?.let { pdf ->
            ToolSectionCard(title = "Encryption Settings", icon = Icons.Outlined.Lock) {
                OutlinedTextField(
                    value = userPassword, onValueChange = { userPassword = it },
                    label = { Text("Open Password (required)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = ownerPassword, onValueChange = { ownerPassword = it },
                    label = { Text("Owner Password (optional)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Allow printing", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = allowPrinting, onCheckedChange = { allowPrinting = it })
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Allow copying text", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = allowCopying, onCheckedChange = { allowCopying = it })
                }
                OutlinedTextField(
                    value = customName, onValueChange = { customName = it },
                    label = { Text("Output filename") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
            Button(
                onClick = {
                    if (userPassword.isBlank()) { error = "Please enter an open password."; return@Button }
                    scope.launch {
                        processing = true; error = null
                        try {
                            val out = withContext(Dispatchers.IO) {
                                PdfToolkitEngine.protectPdfWithPassword(
                                    context, pdf.file, userPassword, ownerPassword, allowPrinting, allowCopying, customName
                                )
                            }
                            results = listOf(out)
                        } catch (e: Exception) { error = e.message ?: "Failed to encrypt PDF." }
                        finally { processing = false }
                    }
                },
                enabled = !processing, shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Encrypt & Save PDF")
            }
        }
        if (processing) ProcessingBanner("Encrypting PDF…")
        UnifiedExportCard(results, snackbar)
    }
}

@Composable
internal fun ReorderableItemRow(
    label: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: (() -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Outlined.ArrowUpward, "Move up", Modifier.size(18.dp))
            }
            IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Outlined.ArrowDownward, "Move down", Modifier.size(18.dp))
            }
            if (onRemove != null) {
                IconButton(onClick = onRemove, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.DeleteOutline, "Remove", Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun PdfEditableImageRow(
    index: Int,
    uri: Uri,
    label: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onQuickRotate: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    var thumb by remember(uri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(uri) {
        thumb = withContext(Dispatchers.IO) {
            runCatching { ImageToolkitEngine.decodeBoundedBitmap(context, uri, 160) }.getOrNull()
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val bmp = thumb
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Page ${index + 1} thumbnail",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(onClick = onRemove, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.DeleteOutline, "Remove page ${index + 1}", Modifier.size(18.dp))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalButton(
                    onClick = onEdit,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(40.dp)
                ) {
                    Icon(Icons.Outlined.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Edit & Crop", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
                IconButton(onClick = onQuickRotate, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.Rotate90DegreesCw, "Rotate page ${index + 1} 90 degrees", Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.ArrowUpward, "Move up", Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.ArrowDownward, "Move down", Modifier.size(18.dp))
                }
            }
        }
    }
}

