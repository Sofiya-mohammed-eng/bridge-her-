package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.ai.LanguagePreference
import com.example.ai.RiskLevel
import com.example.ai.TextThreatResult
import com.example.ai.ThreatCategory
import com.example.ai.litert.MultilingualThreatEngine
import com.example.media.BitmapBlurUtils
import com.example.media.MediaAnalysisResult
import com.example.media.ScanMediaType
import com.example.ui.i18n.appStr
import com.example.ui.theme.DeepNavySurface
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RiskHighColor
import com.example.ui.theme.RiskHighContainer
import com.example.ui.theme.RiskHighOnContainer
import com.example.ui.theme.SubtleLavender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Policy state computed from [MultilingualThreatEngine] & visual safety analysis results
 * controlling whether the Privacy Shield blur overlay + CPU pre-blurred preview are active.
 */
data class PrivacyShieldState(
    val isShieldActive: Boolean,
    val shouldApplyGaussianBlur: Boolean,
    val blurRadius: Dp,
    val effectiveRiskLevel: RiskLevel,
    val threatCategoryLabel: String,
    val detectedLanguageLabel: String,
    val isHighRisk: Boolean,
    val reasonSummary: String
)

object PrivacyShieldEvaluator {

    fun evaluate(
        mediaType: ScanMediaType,
        mediaAnalysisResult: MediaAnalysisResult? = null,
        threatResult: TextThreatResult? = mediaAnalysisResult?.textThreatResult,
        alertRiskLevel: RiskLevel? = null,
        alertCategoryLabel: String? = null,
        alertDetectedLanguage: String? = null,
        rawTextForEngine: String? = null,
        multilingualThreatEngine: MultilingualThreatEngine? = null,
        languagePreference: LanguagePreference = LanguagePreference.AUTO,
        isExplicitlyShown: Boolean = false,
        isIgnored: Boolean = false
    ): PrivacyShieldState {
        val evaluatedThreatResult: TextThreatResult? = threatResult
            ?: if (!rawTextForEngine.isNullOrBlank() && multilingualThreatEngine != null) {
                runCatching {
                    multilingualThreatEngine.analyze(
                        rawText = rawTextForEngine,
                        languagePreference = languagePreference
                    )
                }.getOrNull()
            } else {
                null
            }

        val candidates = listOfNotNull(
            mediaAnalysisResult?.riskLevel,
            evaluatedThreatResult?.riskLevel,
            alertRiskLevel
        )
        val effectiveRisk = candidates.maxByOrNull { it.priority } ?: RiskLevel.LOW
        val isHighRisk = effectiveRisk == RiskLevel.HIGH || effectiveRisk == RiskLevel.CRITICAL

        val isMediaPreview = mediaType == ScanMediaType.IMAGE ||
            mediaType == ScanMediaType.SCREENSHOT ||
            mediaType == ScanMediaType.VIDEO

        val flaggedByVisualOrMultilingual = isHighRisk ||
            mediaAnalysisResult?.shouldBlurPreview == true ||
            (isMediaPreview && effectiveRisk != RiskLevel.LOW) ||
            evaluatedThreatResult?.isPotentiallyHarmful == true

        val userDismissedShield = isExplicitlyShown || isIgnored
        val shouldBlur = !userDismissedShield && flaggedByVisualOrMultilingual

        val blurRadius = when {
            !shouldBlur -> 0.dp
            isHighRisk -> 32.dp
            else -> 24.dp
        }

        val categoryLabel = when {
            evaluatedThreatResult != null && evaluatedThreatResult.category != ThreatCategory.SAFE ->
                evaluatedThreatResult.category.displayName
            mediaAnalysisResult != null && mediaAnalysisResult.threatCategory != ThreatCategory.SAFE ->
                mediaAnalysisResult.threatCategory.displayName
            !alertCategoryLabel.isNullOrBlank() -> alertCategoryLabel
            else -> ThreatCategory.SAFE.displayName
        }

        val languageLabel = evaluatedThreatResult?.languageDetection?.displayLabel
            ?: alertDetectedLanguage
            ?: if (isMediaPreview) "On-Device Visual + Multilingual AI" else "Multilingual AI"

        val reason = when {
            effectiveRisk == RiskLevel.CRITICAL ->
                "Critical-risk content flagged by SafeHer AI. Preview blurred for your protection."
            isHighRisk ->
                "High-risk content flagged by SafeHer AI. Preview blurred for your protection."
            shouldBlur ->
                "Potentially harmful content hidden behind Privacy Shield."
            else -> "Preview visible."
        }

        return PrivacyShieldState(
            isShieldActive = shouldBlur,
            shouldApplyGaussianBlur = shouldBlur,
            blurRadius = blurRadius,
            effectiveRiskLevel = effectiveRisk,
            threatCategoryLabel = categoryLabel,
            detectedLanguageLabel = languageLabel,
            isHighRisk = isHighRisk,
            reasonSummary = reason
        )
    }

    fun parseRiskLevel(label: String?): RiskLevel = when (label?.trim()?.uppercase()) {
        "CRITICAL" -> RiskLevel.CRITICAL
        "HIGH" -> RiskLevel.HIGH
        "MEDIUM" -> RiskLevel.MEDIUM
        else -> RiskLevel.LOW
    }
}

/**
 * Privacy Shield overlay component powered by [MultilingualThreatEngine] & LiteRT visual analysis.
 * Automatically renders a CPU pre-blurred preview + Gaussian blur on flagged images, screenshots,
 * videos, and harmful messages until the user explicitly taps 'Show anyway' or 'Ignore'.
 */
@Composable
fun PrivacyShieldOverlay(
    shieldState: PrivacyShieldState,
    onShowClick: () -> Unit,
    onIgnoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    languagePreference: LanguagePreference = LanguagePreference.AUTO,
    isAnalyzing: Boolean = false,
    onRehideClick: (() -> Unit)? = null,
    testTagPrefix: String = "privacy_shield",
    content: @Composable BoxScope.() -> Unit
) {
    val targetBlur = when {
        isAnalyzing -> 24.dp
        shieldState.shouldApplyGaussianBlur -> shieldState.blurRadius
        else -> 0.dp
    }
    val animatedBlur by animateDpAsState(
        targetValue = targetBlur,
        animationSpec = spring(),
        label = "privacyShieldGaussianBlur"
    )

    val isOverlayVisible = isAnalyzing || shieldState.isShieldActive
    val highRiskBorder = if (shieldState.isHighRisk && shieldState.isShieldActive) {
        RiskHighColor.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    val titleText = when {
        isAnalyzing -> appStr(R.string.shield_analyzing)
        else -> appStr(R.string.shield_potentially_harmful_category, shieldState.threatCategoryLabel)
    }

    val showLabel = appStr(R.string.shield_show_anyway)
    val ignoreLabel = appStr(R.string.shield_ignore)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_container"),
        shape = RoundedCornerShape(16.dp),
        color = MidnightNavy,
        border = BorderStroke(1.2.dp, highRiskBorder)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 204.dp)
                .clip(RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .then(
                        if (animatedBlur > 0.dp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.blur(
                                radius = animatedBlur,
                                edgeTreatment = BlurredEdgeTreatment.Rectangle
                            )
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center,
                content = content
            )

            // Scrim veil ensures readability and extra privacy across all API levels (24-36)
            val scrimAlpha = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0.68f else 0.88f

            AnimatedVisibility(
                visible = isOverlayVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.matchParentSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    DeepNavySurface.copy(alpha = scrimAlpha),
                                    MidnightNavy.copy(alpha = (scrimAlpha + 0.12f).coerceAtMost(0.96f))
                                )
                            )
                        )
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (shieldState.isHighRisk) RiskHighContainer
                                        else ElectricViolet.copy(alpha = 0.25f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (shieldState.isHighRisk) Icons.Outlined.GppMaybe else Icons.Filled.Shield,
                                    contentDescription = "Privacy Shield",
                                    tint = if (shieldState.isHighRisk) RiskHighOnContainer else SubtleLavender,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            if (!isAnalyzing) {
                                RiskLevelBadge(riskLevel = shieldState.effectiveRiskLevel.displayName)
                            }
                        }

                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Text(
                            text = if (isAnalyzing) {
                                appStr(R.string.shield_running_subtitle)
                            } else {
                                "${shieldState.threatCategoryLabel} • ${shieldState.detectedLanguageLabel}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (shieldState.isHighRisk) Color(0xFFFCA5A5) else SubtleLavender,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        if (!isAnalyzing) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                            ) {
                                Button(
                                    onClick = onShowClick,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricViolet,
                                        contentColor = PureWhite
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .testTag("${testTagPrefix}_show_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Visibility,
                                        contentDescription = showLabel,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = showLabel,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = onIgnoreClick,
                                    border = BorderStroke(1.dp, SubtleLavender.copy(alpha = 0.6f)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .height(48.dp)
                                        .testTag("${testTagPrefix}_ignore_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.VisibilityOff,
                                        contentDescription = ignoreLabel,
                                        tint = PureWhite,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = ignoreLabel,
                                        color = PureWhite,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!isOverlayVisible && onRehideClick != null &&
                (shieldState.isHighRisk || shieldState.effectiveRiskLevel != RiskLevel.LOW)
            ) {
                Surface(
                    onClick = onRehideClick,
                    shape = RoundedCornerShape(20.dp),
                    color = MidnightNavy.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, SubtleLavender.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}_rehide_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = "Re-enable Privacy Shield",
                            tint = SubtleLavender,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = appStr(R.string.shield_hide),
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite
                        )
                    }
                }
            }
        }
    }
}

/**
 * Renders either a CPU pre-blurred preview Bitmap (never unblurred while shielded on any API 24-36)
 * or an OOM-safe downsampled image/video thumbnail once explicitly unlocked by the user.
 */
@Composable
fun LocalMediaThumbnailPreview(
    uri: Uri?,
    mediaType: ScanMediaType,
    fallbackText: String = "",
    isShielded: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var preBlurredBitmap by remember(uri, mediaType, isShielded) { mutableStateOf<Bitmap?>(null) }
    var videoBitmap by remember(uri, mediaType) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(uri, mediaType, isShielded) {
        if (uri == null) {
            preBlurredBitmap = null
            videoBitmap = null
            return@LaunchedEffect
        }
        when (mediaType) {
            ScanMediaType.VIDEO -> {
                val frame = extractVideoThumbnailSafely(context, uri)
                videoBitmap = frame
                preBlurredBitmap = if (isShielded && frame != null) {
                    withContext(Dispatchers.Default) {
                        BitmapBlurUtils.blurBitmapDownsampled(frame, targetSampleMaxDim = 96, radius = 10)
                    }
                } else null
            }
            ScanMediaType.IMAGE, ScanMediaType.SCREENSHOT -> {
                videoBitmap = null
                preBlurredBitmap = if (isShielded) {
                    withContext(Dispatchers.IO) {
                        BitmapBlurUtils.loadBlurredPreviewFromUri(context, uri, isVideo = false).second
                    }
                } else null
            }
            else -> {
                videoBitmap = null
                preBlurredBitmap = null
            }
        }
    }

    when {
        isShielded && preBlurredBitmap != null -> {
            Image(
                bitmap = preBlurredBitmap!!.asImageBitmap(),
                contentDescription = "Pre-blurred safety preview",
                contentScale = ContentScale.Crop,
                modifier = modifier.fillMaxSize()
            )
        }
        !isShielded && uri != null && mediaType == ScanMediaType.VIDEO && videoBitmap != null -> {
            Image(
                bitmap = videoBitmap!!.asImageBitmap(),
                contentDescription = "Local video keyframe preview",
                contentScale = ContentScale.Crop,
                modifier = modifier.fillMaxSize()
            )
        }
        !isShielded && uri != null && mediaType in setOf(ScanMediaType.IMAGE, ScanMediaType.SCREENSHOT) -> {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(uri)
                    .size(1024, 1024)
                    .crossfade(true)
                    .build(),
                contentDescription = "Local media preview",
                contentScale = ContentScale.Crop,
                modifier = modifier.fillMaxSize()
            )
        }
        uri != null && (mediaType == ScanMediaType.VIDEO || mediaType == ScanMediaType.IMAGE || mediaType == ScanMediaType.SCREENSHOT) -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF1E2235), Color(0xFF10131E))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isShielded) appStr(R.string.shield_active) else "Media Ready",
                    style = MaterialTheme.typography.labelLarge,
                    color = SubtleLavender
                )
            }
        }
        !isShielded && fallbackText.isNotBlank() -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(Color(0xFF141821))
                    .padding(16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = fallbackText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = PureWhite,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        else -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(DeepNavySurface)
            )
        }
    }
}

private suspend fun extractVideoThumbnailSafely(context: Context, uri: Uri): Bitmap? =
    withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val raw = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return@withContext null
            val maxSide = maxOf(raw.width, raw.height)
            if (maxSide > 720) {
                val scale = 720f / maxSide.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== raw) raw.recycle()
                scaled
            } else {
                raw
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
