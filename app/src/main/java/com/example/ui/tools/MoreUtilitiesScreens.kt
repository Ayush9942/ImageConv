package com.example.ui.tools

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TextSnippet
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ExportableFile
import com.example.data.ImageStorageRepository
import com.example.data.OutputFormat
import com.example.data.ToolkitExportHelper
import com.example.tools.image.ImageToolkitEngine
import com.example.tools.utilities.MoreUtilitiesEngine
import com.example.tools.utilities.SampledColorInfo
import com.example.ui.components.ProcessingBanner
import com.example.ui.components.QuickImageEditDialog
import com.example.ui.components.ToolScaffold
import com.example.ui.components.ToolSectionCard
import com.example.ui.components.UnifiedExportCard
import com.example.ui.components.WrapRow
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassButton
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassIconButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

// =========================================================================
// 1. OCR TEXT EXTRACTOR (Images & PDFs via On-Device ML Kit)
// =========================================================================
@Composable
fun OcrExtractorScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }

    var sourceLabel by remember { mutableStateOf<String?>(null) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var showQuickEditor by remember { mutableStateOf(false) }
    var extractedText by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var exportName by remember { mutableStateOf("ImageConv_OCR") }
    var exportFile by remember { mutableStateOf<ExportableFile?>(null) }

    val runImageOcr: (Uri, String?) -> Unit = { uri, labelOverride ->
        selectedImageUri = uri
        scope.launch {
            busy = true
            progress = 0.2f
            exportFile = null
            sourceLabel = labelOverride ?: ToolkitExportHelper.queryDisplayName(context, uri, "Image")
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val (bmp, _) = ImageToolkitEngine.decodeFullBitmap(context, uri, maxDimension = 2200)
                    try {
                        MoreUtilitiesEngine.extractTextFromBitmap(bmp)
                    } finally {
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
            }
            busy = false
            res.onSuccess { text ->
                extractedText = text.ifBlank { "" }
                if (text.isBlank()) {
                    snackbar.showSnackbar("No readable text found in this image.")
                }
            }.onFailure {
                snackbar.showSnackbar(it.message ?: "OCR failed.")
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runImageOcr(uri, null)
        }
    }

    val pdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                progress = 0f
                exportFile = null
                sourceLabel = ToolkitExportHelper.queryDisplayName(context, uri, "Document.pdf")
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val tempPdf = ToolkitExportHelper.copyUriToTempFile(context, uri, "ocr_pdf", "pdf")
                        MoreUtilitiesEngine.extractTextFromPdf(tempPdf) { p ->
                            progress = p
                        }
                    }
                }
                busy = false
                res.onSuccess { extractedText = it }
                    .onFailure { snackbar.showSnackbar(it.message ?: "PDF OCR failed.") }
            }
        }
    }

    ToolScaffold(
        title = "OCR Text Extractor",
        subtitle = "Extract selectable text from images & PDFs offline",
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbar
    ) {
        if (busy) {
            ProcessingBanner(
                message = "Recognizing text on device…",
                progress = if (progress > 0f) progress else null
            )
        }

        ToolSectionCard(title = "Select Source", icon = Icons.Outlined.DocumentScanner) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("ocr_pick_image_button")
                ) {
                    Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("From Image")
                }
                FilledTonalButton(
                    onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("ocr_pick_pdf_button")
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("From PDF")
                }
            }
            sourceLabel?.let {
                Text(
                    text = "Source: $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selectedImageUri != null) {
                OutlinedButton(
                    onClick = { showQuickEditor = true },
                    enabled = !busy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp).testTag("ocr_crop_rescan_button")
                ) {
                    Icon(Icons.Outlined.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Crop / Enhance & Re-scan Image")
                }
            }
        }

        val ocrEditUri = selectedImageUri
        if (showQuickEditor && ocrEditUri != null) {
            QuickImageEditDialog(
                sourceUri = ocrEditUri,
                title = "Crop & Enhance for OCR",
                onDismiss = { showQuickEditor = false },
                onApplied = { editedUri ->
                    showQuickEditor = false
                    runImageOcr(editedUri, "${sourceLabel ?: "Image"} (cropped)")
                }
            )
        }

        if (extractedText.isNotBlank()) {
            val words = extractedText.trim().split("\\s+".toRegex()).count { it.isNotEmpty() }
            ToolSectionCard(title = "Extracted Text", icon = Icons.AutoMirrored.Outlined.TextSnippet) {
                Text(
                    text = "$words words  •  ${extractedText.length} characters",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = extractedText,
                    onValueChange = { extractedText = it },
                    minLines = 6,
                    maxLines = 14,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ocr_result_field")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            clipboard.setText(AnnotatedString(extractedText))
                            scope.launch { snackbar.showSnackbar("Copied extracted text") }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy All")
                    }
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                val saved = withContext(Dispatchers.IO) {
                                    runCatching {
                                        MoreUtilitiesEngine.saveTextToExportFile(
                                            context = context,
                                            text = extractedText,
                                            baseName = exportName
                                        )
                                    }
                                }
                                saved.onSuccess { exportFile = it }
                                    .onFailure { snackbar.showSnackbar(it.message ?: "Export failed.") }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export .TXT")
                    }
                }

                OutlinedTextField(
                    value = exportName,
                    onValueChange = { exportName = it },
                    label = { Text("Text Filename") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        exportFile?.let {
            UnifiedExportCard(
                items = listOf(it),
                snackbarHostState = snackbar,
                headline = "Extracted text file ready"
            )
        }
    }
}

// =========================================================================
// 2. BASE64 IMAGE CONVERTER (Image ↔ Base64)
// =========================================================================
@Composable
fun Base64ConverterScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }

    var encodeMode by remember { mutableStateOf(true) }
    var includeDataUri by remember { mutableStateOf(true) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var encodedSourceLabel by remember { mutableStateOf<String?>(null) }
    var showQuickEditor by remember { mutableStateOf(false) }
    var encodedText by remember { mutableStateOf("") }
    var rawBytesSize by remember { mutableLongStateOf(0L) }
    var encodedExport by remember { mutableStateOf<ExportableFile?>(null) }

    var base64Input by remember { mutableStateOf("") }
    var uploadedDecodeFileName by remember { mutableStateOf<String?>(null) }
    var uploadedDecodeBytes by remember { mutableLongStateOf(0L) }
    var largeUploadedBase64 by remember { mutableStateOf<String?>(null) }
    var decodedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var decodeFormat by remember { mutableStateOf(OutputFormat.PNG) }
    var decodeName by remember { mutableStateOf("ImageConv_Base64") }
    var decodedExport by remember { mutableStateOf<ExportableFile?>(null) }
    var busy by remember { mutableStateOf(false) }

    val encodeImageUri: (Uri) -> Unit = { uri ->
        selectedImageUri = uri
        encodedSourceLabel = null
        scope.launch {
            busy = true
            encodedExport = null
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    MoreUtilitiesEngine.encodeImageUriToBase64(context, uri, includeDataUri)
                }
            }
            busy = false
            res.onSuccess { (b64, size) ->
                encodedText = b64
                rawBytesSize = size
            }.onFailure {
                snackbar.showSnackbar(it.message ?: "Encoding failed.")
            }
        }
    }

    val encodeTextFileUri: (Uri) -> Unit = { uri ->
        selectedImageUri = null
        scope.launch {
            busy = true
            encodedExport = null
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    MoreUtilitiesEngine.encodeTextFileUriToBase64(context, uri, includeDataUri)
                }
            }
            busy = false
            res.onSuccess { uploaded ->
                encodedSourceLabel = uploaded.fileName
                encodedText = uploaded.content
                rawBytesSize = uploaded.byteSize
            }.onFailure {
                snackbar.showSnackbar(it.message ?: "Unable to encode text file.")
            }
        }
    }

    val decodeBase64Text: (String) -> Unit = { payload ->
        scope.launch {
            busy = true
            decodedExport = null
            val res = withContext(Dispatchers.Default) {
                runCatching { MoreUtilitiesEngine.decodeBase64ToBitmap(payload) }
            }
            busy = false
            res.onSuccess { decodedBitmap = it }
                .onFailure { snackbar.showSnackbar(it.message ?: "Decode failed.") }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            encodeImageUri(uri)
        }
    }

    val encodeTextFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            encodeTextFileUri(uri)
        }
    }

    val decodeTextFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                decodedExport = null
                val readRes = withContext(Dispatchers.IO) {
                    runCatching { MoreUtilitiesEngine.readTextFileFromUri(context, uri) }
                }
                busy = false
                readRes.onSuccess { uploaded ->
                    uploadedDecodeFileName = uploaded.fileName
                    uploadedDecodeBytes = uploaded.byteSize
                    if (uploaded.content.length <= 25_000) {
                        largeUploadedBase64 = null
                        base64Input = uploaded.content
                    } else {
                        // Keep multi-megabyte Base64 text out of TextField to prevent UI stutter
                        largeUploadedBase64 = uploaded.content
                        base64Input = ""
                    }
                    decodeName = ImageStorageRepository.stripExtension(uploaded.fileName)
                        .ifBlank { "ImageConv_Base64" }
                    decodeBase64Text(uploaded.content)
                }.onFailure {
                    snackbar.showSnackbar(it.message ?: "Unable to read text file.")
                }
            }
        }
    }

    ToolScaffold(
        title = "Base64 Image Converter",
        subtitle = "Encode images to Base64 or decode Base64 to images",
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbar
    ) {
        if (busy) ProcessingBanner(message = "Processing Base64 data…")

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilterChip(
                selected = encodeMode,
                onClick = { encodeMode = true },
                label = { Text("Image → Base64") },
                modifier = Modifier.weight(1f)
            )
            FilterChip(
                selected = !encodeMode,
                onClick = { encodeMode = false },
                label = { Text("Base64 → Image") },
                modifier = Modifier.weight(1f)
            )
        }

        if (encodeMode) {
            ToolSectionCard(title = "Encode Image to Base64", icon = Icons.Outlined.Code) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Include Data URI Prefix", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Adds data:image/...;base64, header for HTML/CSS",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = includeDataUri, onCheckedChange = { includeDataUri = it })
                }

                Button(
                    onClick = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("base64_pick_image_button")
                ) {
                    Icon(Icons.Outlined.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pick Image to Encode")
                }

                OutlinedButton(
                    onClick = {
                        encodeTextFilePicker.launch(arrayOf("text/plain", "text/*"))
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("base64_encode_upload_txt_button")
                ) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Upload .TXT File to Encode")
                }

                if (selectedImageUri != null) {
                    OutlinedButton(
                        onClick = { showQuickEditor = true },
                        enabled = !busy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("base64_edit_crop_button")
                    ) {
                        Icon(Icons.Outlined.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Edit & Crop Image Before Encoding")
                    }
                }

                val b64EditUri = selectedImageUri
                if (showQuickEditor && b64EditUri != null) {
                    QuickImageEditDialog(
                        sourceUri = b64EditUri,
                        title = "Edit & Crop for Base64",
                        onDismiss = { showQuickEditor = false },
                        onApplied = { editedUri ->
                            showQuickEditor = false
                            encodeImageUri(editedUri)
                        }
                    )
                }

                if (encodedText.isNotEmpty()) {
                    val sourcePrefix = encodedSourceLabel?.let { "$it  •  " } ?: ""
                    Text(
                        text = "${sourcePrefix}Original: ${ImageStorageRepository.formatFileSize(rawBytesSize)}  •  Base64 length: ${encodedText.length} chars",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        SelectionContainer {
                            Text(
                                text = encodedText.take(600) + if (encodedText.length > 600) "…" else "",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                clipboard.setText(AnnotatedString(encodedText))
                                scope.launch { snackbar.showSnackbar("Copied Base64 string") }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy")
                        }
                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        runCatching {
                                            MoreUtilitiesEngine.saveTextToExportFile(
                                                context,
                                                encodedText,
                                                "ImageConv_Base64",
                                                "base64_out"
                                            )
                                        }
                                    }
                                    saved.onSuccess { encodedExport = it }
                                        .onFailure { snackbar.showSnackbar(it.message ?: "Save failed.") }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save .TXT")
                        }
                    }
                }
            }

            encodedExport?.let {
                UnifiedExportCard(
                    items = listOf(it),
                    snackbarHostState = snackbar,
                    headline = "Base64 text file ready"
                )
            }
        } else {
            ToolSectionCard(title = "Decode Base64 to Image", icon = Icons.Outlined.Image) {
                if (uploadedDecodeFileName != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = uploadedDecodeFileName.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val charLen = (largeUploadedBase64 ?: base64Input).length
                                Text(
                                    text = "${ImageStorageRepository.formatFileSize(uploadedDecodeBytes)}  •  $charLen chars",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = {
                                    uploadedDecodeFileName = null
                                    uploadedDecodeBytes = 0L
                                    largeUploadedBase64 = null
                                    base64Input = ""
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Clear,
                                    contentDescription = "Clear uploaded text file"
                                )
                            }
                        }
                    }
                }

                if (largeUploadedBase64 == null) {
                    OutlinedTextField(
                        value = base64Input,
                        onValueChange = {
                            base64Input = it
                            if (uploadedDecodeFileName != null) {
                                uploadedDecodeFileName = null
                                uploadedDecodeBytes = 0L
                            }
                        },
                        label = { Text("Paste Base64 or Data URI") },
                        minLines = 4,
                        maxLines = 8,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("base64_input_field")
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = largeUploadedBase64.orEmpty().take(320) + "…",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val pasted = clipboard.getText()?.text.orEmpty()
                            if (pasted.isNotBlank()) {
                                largeUploadedBase64 = null
                                uploadedDecodeFileName = null
                                uploadedDecodeBytes = 0L
                                base64Input = pasted
                            } else {
                                scope.launch { snackbar.showSnackbar("Clipboard is empty.") }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Paste")
                    }
                    OutlinedButton(
                        onClick = {
                            decodeTextFilePicker.launch(arrayOf("text/plain", "text/*"))
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("base64_decode_upload_txt_button")
                    ) {
                        Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Upload .TXT")
                    }
                }

                val activeDecodePayload = largeUploadedBase64 ?: base64Input
                Button(
                    onClick = { decodeBase64Text(activeDecodePayload) },
                    enabled = activeDecodePayload.isNotBlank() && !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("base64_decode_button")
                ) {
                    Text("Decode Image")
                }

                decodedBitmap?.let { bmp ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Decoded Base64 image preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                        )
                    }
                    Text(
                        text = "${bmp.width} × ${bmp.height} px",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    WrapRow(horizontalSpacing = 8.dp, verticalSpacing = 8.dp) {
                        listOf(OutputFormat.PNG, OutputFormat.JPG, OutputFormat.WEBP).forEach { fmt ->
                            FilterChip(
                                selected = decodeFormat == fmt,
                                onClick = { decodeFormat = fmt },
                                label = { Text(fmt.displayName) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = decodeName,
                        onValueChange = { decodeName = it },
                        label = { Text("Output Filename") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            scope.launch {
                                busy = true
                                val res = withContext(Dispatchers.IO) {
                                    runCatching {
                                        MoreUtilitiesEngine.saveBitmapAsExportable(
                                            context = context,
                                            bitmap = bmp,
                                            format = decodeFormat,
                                            baseName = decodeName,
                                            subfolder = "base64_img"
                                        )
                                    }
                                }
                                busy = false
                                res.onSuccess { decodedExport = it }
                                    .onFailure { snackbar.showSnackbar(it.message ?: "Export failed.") }
                            }
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text("Prepare ${decodeFormat.displayName} for Export")
                    }
                }
            }

            decodedExport?.let {
                UnifiedExportCard(
                    items = listOf(it),
                    snackbarHostState = snackbar,
                    headline = "Decoded image ready"
                )
            }
        }
    }
}

// =========================================================================
// 3. COLOR PICKER (Interactive Pixel Sampler & Dominant Palette)
// =========================================================================
@Composable
fun ColorPickerScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val density = LocalDensity.current

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var crosshairNorm by remember { mutableStateOf(Offset(0.5f, 0.5f)) }
    var sampledColor by remember { mutableStateOf<SampledColorInfo?>(null) }
    var palette by remember { mutableStateOf<List<SampledColorInfo>>(emptyList()) }
    var fullScreenSampler by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        val (bmp, _) = ImageToolkitEngine.decodeFullBitmap(context, uri, maxDimension = 1600)
                        val centerPixel = bmp.getPixel(bmp.width / 2, bmp.height / 2)
                        val dom = MoreUtilitiesEngine.extractDominantPalette(bmp, 6)
                        Triple(bmp, MoreUtilitiesEngine.describeColor(centerPixel), dom)
                    }
                }
                res.onSuccess { (bmp, centerColor, dom) ->
                    bitmap = bmp
                    crosshairNorm = Offset(0.5f, 0.5f)
                    sampledColor = centerColor
                    palette = dom
                }.onFailure {
                    snackbar.showSnackbar(it.message ?: "Could not load image.")
                }
            }
        }
    }

    ToolScaffold(
        title = "Color Picker",
        subtitle = "Tap or drag on any image to sample HEX, RGB & HSL",
        onNavigateBack = onNavigateBack,
        snackbarHostState = snackbar
    ) {
        ToolSectionCard(title = "Select Image", icon = Icons.Outlined.Colorize) {
            Button(
                onClick = {
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("color_picker_select_button")
            ) {
                Icon(Icons.Outlined.Image, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (bitmap == null) "Pick Image" else "Change Image")
            }
        }

        bitmap?.let { bmp ->
            ToolSectionCard(title = "Tap or Drag to Sample Pixel", icon = Icons.Outlined.Colorize) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF10131C),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                ) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                        val bmpW = bmp.width.coerceAtLeast(1).toFloat()
                        val bmpH = bmp.height.coerceAtLeast(1).toFloat()
                        val fitScale = min(boxW / bmpW, boxH / bmpH)
                        val drawW = bmpW * fitScale
                        val drawH = bmpH * fitScale
                        val offX = (boxW - drawW) / 2f
                        val offY = (boxH - drawH) / 2f

                        val sampleAt: (Offset) -> Unit = { pos ->
                            val nx = ((pos.x - offX) / drawW).coerceIn(0f, 1f)
                            val ny = ((pos.y - offY) / drawH).coerceIn(0f, 1f)
                            crosshairNorm = Offset(nx, ny)
                            val px = (nx * (bmp.width - 1)).roundToInt().coerceIn(0, bmp.width - 1)
                            val py = (ny * (bmp.height - 1)).roundToInt().coerceIn(0, bmp.height - 1)
                            sampledColor = MoreUtilitiesEngine.describeColor(bmp.getPixel(px, py))
                        }

                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Image for pixel color sampling",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(bmp, drawW, drawH, offX, offY) {
                                    detectTapGestures { offset -> sampleAt(offset) }
                                }
                                .pointerInput(bmp, drawW, drawH, offX, offY) {
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        sampleAt(change.position)
                                    }
                                }
                        ) {
                            val cx = offX + crosshairNorm.x * drawW
                            val cy = offY + crosshairNorm.y * drawH
                            val swatch = sampledColor?.colorInt?.let { Color(it) } ?: Color.White
                            drawCircle(color = Color.Black.copy(alpha = 0.7f), radius = 26f, center = Offset(cx, cy), style = Stroke(width = 6f))
                            drawCircle(color = Color.White, radius = 22f, center = Offset(cx, cy), style = Stroke(width = 5f))
                            drawCircle(color = swatch, radius = 14f, center = Offset(cx, cy))
                        }

                        LiquidGlassIconButton(
                            onClick = { fullScreenSampler = true },
                            backdrop = null,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .testTag("color_picker_fullscreen_button")
                        ) {
                            Icon(
                                Icons.Outlined.Fullscreen,
                                contentDescription = "Sample pixels full screen",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            sampledColor?.let { info ->
                ToolSectionCard(title = "Sampled Color", icon = Icons.Outlined.Palette) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(info.colorInt))
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            ColorValueRow("HEX", info.hex) {
                                clipboard.setText(AnnotatedString(info.hex))
                                scope.launch { snackbar.showSnackbar("Copied ${info.hex}") }
                            }
                            ColorValueRow("RGB", info.rgbLabel) {
                                clipboard.setText(AnnotatedString(info.rgbLabel))
                                scope.launch { snackbar.showSnackbar("Copied ${info.rgbLabel}") }
                            }
                            ColorValueRow("HSL", info.hslLabel) {
                                clipboard.setText(AnnotatedString(info.hslLabel))
                                scope.launch { snackbar.showSnackbar("Copied ${info.hslLabel}") }
                            }
                        }
                    }
                }
            }

            if (palette.isNotEmpty()) {
                ToolSectionCard(title = "Dominant Palette (Tap to Copy)", icon = Icons.Outlined.Palette) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        palette.forEach { item ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        sampledColor = item
                                        clipboard.setText(AnnotatedString(item.hex))
                                        scope.launch { snackbar.showSnackbar("Copied ${item.hex}") }
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(item.colorInt))
                                )
                                Text(
                                    text = item.hex,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val fsBmp = bitmap
    if (fullScreenSampler && fsBmp != null && !fsBmp.isRecycled) {
        Dialog(
            onDismissRequest = { fullScreenSampler = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF060911))
                    .testTag("color_picker_fullscreen_dialog")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassIconButton(
                        onClick = { fullScreenSampler = false },
                        backdrop = null
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Exit full screen sampler", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = "Full-Screen Eyedropper",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                ) {
                    val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                    val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                    val bmpW = fsBmp.width.coerceAtLeast(1).toFloat()
                    val bmpH = fsBmp.height.coerceAtLeast(1).toFloat()
                    val fitScale = min(boxW / bmpW, boxH / bmpH)
                    val drawW = bmpW * fitScale
                    val drawH = bmpH * fitScale
                    val offX = (boxW - drawW) / 2f
                    val offY = (boxH - drawH) / 2f

                    val sampleAt: (Offset) -> Unit = { pos ->
                        val nx = ((pos.x - offX) / drawW).coerceIn(0f, 1f)
                        val ny = ((pos.y - offY) / drawH).coerceIn(0f, 1f)
                        crosshairNorm = Offset(nx, ny)
                        val px = (nx * (fsBmp.width - 1)).roundToInt().coerceIn(0, fsBmp.width - 1)
                        val py = (ny * (fsBmp.height - 1)).roundToInt().coerceIn(0, fsBmp.height - 1)
                        sampledColor = MoreUtilitiesEngine.describeColor(fsBmp.getPixel(px, py))
                    }

                    Image(
                        bitmap = fsBmp.asImageBitmap(),
                        contentDescription = "Full screen image for color sampling",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(fsBmp, drawW, drawH, offX, offY) {
                                detectTapGestures { offset -> sampleAt(offset) }
                            }
                            .pointerInput(fsBmp, drawW, drawH, offX, offY) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    sampleAt(change.position)
                                }
                            }
                    ) {
                        val cx = offX + crosshairNorm.x * drawW
                        val cy = offY + crosshairNorm.y * drawH
                        val swatch = sampledColor?.colorInt?.let { Color(it) } ?: Color.White
                        drawCircle(color = Color.Black.copy(alpha = 0.75f), radius = 32f, center = Offset(cx, cy), style = Stroke(width = 7f))
                        drawCircle(color = Color.White, radius = 26f, center = Offset(cx, cy), style = Stroke(width = 5f))
                        drawCircle(color = swatch, radius = 16f, center = Offset(cx, cy))
                    }
                }

                sampledColor?.let { info ->
                    LiquidGlassCard(
                        cornerRadius = 22.dp,
                        tone = GlassTone.Elevated,
                        backdrop = null,
                        contentPadding = PaddingValues(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(info.colorInt))
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = info.hex,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White
                                )
                                Text(
                                    text = "${info.rgbLabel}  •  ${info.hslLabel}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1
                                )
                            }
                            LiquidGlassButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(info.hex))
                                    scope.launch { snackbar.showSnackbar("Copied ${info.hex}") }
                                },
                                tone = GlassTone.Cobalt,
                                cornerRadius = 14.dp,
                                backdrop = null,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorValueRow(
    label: String,
    value: String,
    onCopy: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "$label: $value",
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Medium
            )
        )
        IconButton(onClick = onCopy, modifier = Modifier.size(34.dp)) {
            Icon(
                Icons.Outlined.ContentCopy,
                contentDescription = "Copy $label",
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
