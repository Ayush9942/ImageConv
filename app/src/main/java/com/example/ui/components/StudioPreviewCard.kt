package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ImageStorageRepository
import com.example.data.OutputFormat
import com.example.data.SelectedImageInfo
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassButton
import com.example.ui.glass.LiquidGlassCard
import com.example.ui.glass.LiquidGlassIconButton
import com.example.ui.glass.isDarkGlassTheme
import com.example.ui.theme.CheckerDarkA
import com.example.ui.theme.CheckerDarkB
import com.example.ui.theme.CheckerLightA
import com.example.ui.theme.CheckerLightB
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.ceil

@Composable
fun StudioPreviewCard(
    imageInfo: SelectedImageInfo,
    selectedOutputFormat: OutputFormat,
    onPickFromGallery: () -> Unit,
    onBrowseFiles: () -> Unit,
    onClearSelection: () -> Unit,
    onEditImage: (() -> Unit)? = null,
    onQuickRotate: (() -> Unit)? = null,
    onFullScreenPreview: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val showWhiteMattePreview = imageInfo.hasTransparency && !selectedOutputFormat.supportsTransparency
    val isDark = isDarkGlassTheme()
    val imageBitmap = remember(imageInfo.previewBitmap) {
        imageInfo.previewBitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("image_preview_card"),
        cornerRadius = 26.dp,
        tone = if (showWhiteMattePreview) GlassTone.Amber else GlassTone.Neutral,
        elevatedShadow = true
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top bar inside preview card: source format + glass quick replace/clear actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = imageInfo.detectedFormat.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("detected_format_badge")
                        )
                    }
                    Text(
                        text = imageInfo.displayName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    LiquidGlassIconButton(
                        onClick = onPickFromGallery,
                        modifier = Modifier.testTag("replace_gallery_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = stringResource(R.string.pick_gallery),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    LiquidGlassIconButton(
                        onClick = onBrowseFiles,
                        modifier = Modifier.testTag("replace_files_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOpen,
                            contentDescription = stringResource(R.string.browse_files),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    LiquidGlassIconButton(
                        onClick = onClearSelection,
                        modifier = Modifier.testTag("clear_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.clear_image),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Image viewport with live checkerboard / white-matte transparency preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .height(260.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .then(
                        if (onFullScreenPreview != null) {
                            Modifier.clickable(onClick = onFullScreenPreview)
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (showWhiteMattePreview) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White)
                    )
                } else {
                    CheckerboardBackdrop(
                        isDark = isDark,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (imageBitmap != null) {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = stringResource(R.string.preview_image_cd),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp)
                    )
                }

                if (onFullScreenPreview != null) {
                    LiquidGlassIconButton(
                        onClick = onFullScreenPreview,
                        backdrop = null,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .testTag("converter_fullscreen_preview_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Fullscreen,
                            contentDescription = "Full screen preview",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (showWhiteMattePreview) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "White backdrop preview",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Inline Quick Edit & Crop bar directly inside the Format Converter preview
            if (onEditImage != null || onQuickRotate != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onEditImage != null) {
                        LiquidGlassButton(
                            onClick = onEditImage,
                            tone = GlassTone.Cobalt,
                            cornerRadius = 14.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("converter_edit_crop_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Crop,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Edit & Crop",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1
                            )
                        }
                    }
                    if (onQuickRotate != null) {
                        LiquidGlassButton(
                            onClick = onQuickRotate,
                            tone = GlassTone.Neutral,
                            cornerRadius = 14.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("converter_quick_rotate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Rotate90DegreesCw,
                                contentDescription = "Rotate 90 degrees",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Rotate 90°",
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Technical metadata footer
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetadataPill(
                    icon = Icons.Rounded.AspectRatio,
                    text = imageInfo.dimensionsLabel,
                    modifier = Modifier.weight(1f, fill = false)
                )
                MetadataPill(
                    icon = Icons.Rounded.Storage,
                    text = ImageStorageRepository.formatFileSize(imageInfo.sizeBytes)
                )
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (imageInfo.hasTransparency) {
                        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.22f)
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.45f)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Gradient,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = if (imageInfo.hasTransparency) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Text(
                            text = stringResource(
                                if (imageInfo.hasTransparency) R.string.transparent_badge else R.string.opaque_badge
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (imageInfo.hasTransparency) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetadataPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CheckerboardBackdrop(
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val colorA = if (isDark) CheckerDarkA else CheckerLightA
    val colorB = if (isDark) CheckerDarkB else CheckerLightB

    Canvas(modifier = modifier) {
        val tileSize = 12.dp.toPx()
        val cols = ceil(size.width / tileSize).toInt()
        val rows = ceil(size.height / tileSize).toInt()
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                val color = if ((row + col) % 2 == 0) colorA else colorB
                drawRect(
                    color = color,
                    topLeft = Offset(col * tileSize, row * tileSize),
                    size = Size(tileSize, tileSize)
                )
            }
        }
    }
}
