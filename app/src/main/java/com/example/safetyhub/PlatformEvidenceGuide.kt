package com.example.safetyhub

import androidx.annotation.StringRes
import com.example.R
import java.text.SimpleDateFormat
import java.util.Locale

enum class FieldStability(@StringRes val badgeRes: Int) {
    STABLE(R.string.stability_badge_stable),
    CAN_CHANGE(R.string.stability_badge_can_change)
}

enum class PlatformFieldKey {
    STABLE_ID,
    PHONE_INTL,
    CURRENT_USERNAME,
    WHATSAPP_USERNAME,
    DISPLAY_NAME,
    PROFILE_LINK,
    MESSAGE_OR_POST_LINKS,
    GROUP_NAME,
    GROUP_LINK,
    IG_BIO_AND_FOLLOWERS,
    SMS_CARRIER,
    SMS_CALL_TIMESTAMP
}

data class GuidedPlatformField(
    val key: PlatformFieldKey,
    @StringRes val labelRes: Int,
    @StringRes val howToFindRes: Int,
    val stability: FieldStability
)

data class PlatformGuidanceSpec(
    val platform: IncidentPlatform,
    val fields: List<GuidedPlatformField>,
    @StringRes val warningBannerRes: Int? = null,
    @StringRes val extraExportNoteRes: Int? = null,
    val isWeakerEvidencePlatform: Boolean = false
)

enum class EvidenceStrengthLevel(@StringRes val labelRes: Int) {
    STRONG(R.string.evidence_strength_strong),
    MEDIUM(R.string.evidence_strength_medium),
    WEAK(R.string.evidence_strength_weak)
}

data class EvidenceStrengthAssessment(
    val level: EvidenceStrengthLevel,
    val score: Int,
    @StringRes val tipResList: List<Int>,
    @StringRes val disclaimerRes: Int = R.string.evidence_strength_disclaimer
)

data class TimelineGroupKey(
    val key: String,
    val displayLabel: String,
    val isStableIdentifier: Boolean,
    val platform: IncidentPlatform
)

data class IncidentTimelineGroup(
    val groupKey: TimelineGroupKey,
    val incidents: List<IncidentRecordView>,
    val totalOccurrences: Int,
    val recentWindowOccurrences: Int,
    val patternThresholdMet: Boolean,
    val latestTimestampMs: Long
)

data class TimelinePatternSummary(
    val patternDetected: Boolean,
    val maxMatchingCount: Int,
    val windowDays: Long = PlatformEvidenceGuide.PATTERN_WINDOW_DAYS,
    val matchedLabel: String? = null
)

object PlatformEvidenceGuide {

    const val PATTERN_REPEAT_THRESHOLD = 3
    const val PATTERN_WINDOW_DAYS = 14L
    const val PATTERN_WINDOW_MS = PATTERN_WINDOW_DAYS * 24L * 60L * 60L * 1000L

    fun guidanceFor(platform: IncidentPlatform): PlatformGuidanceSpec = when (platform) {
        IncidentPlatform.TELEGRAM -> PlatformGuidanceSpec(
            platform = platform,
            warningBannerRes = R.string.guide_tg_bot_warning,
            extraExportNoteRes = R.string.guide_tg_export_note,
            fields = listOf(
                GuidedPlatformField(
                    key = PlatformFieldKey.STABLE_ID,
                    labelRes = R.string.suspect_field_tg_id,
                    howToFindRes = R.string.howto_tg_numeric_id,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.PHONE_INTL,
                    labelRes = R.string.suspect_field_phone_intl,
                    howToFindRes = R.string.howto_tg_phone,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.MESSAGE_OR_POST_LINKS,
                    labelRes = R.string.suspect_field_tg_message_link,
                    howToFindRes = R.string.howto_tg_message_link,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.CURRENT_USERNAME,
                    labelRes = R.string.suspect_current_handle,
                    howToFindRes = R.string.howto_tg_username,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.DISPLAY_NAME,
                    labelRes = R.string.suspect_field_display_name,
                    howToFindRes = R.string.howto_tg_display_name,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.PROFILE_LINK,
                    labelRes = R.string.suspect_field_profile_link,
                    howToFindRes = R.string.howto_tg_profile_link,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.GROUP_NAME,
                    labelRes = R.string.suspect_field_group_name,
                    howToFindRes = R.string.howto_tg_group_name,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.GROUP_LINK,
                    labelRes = R.string.suspect_field_group_link,
                    howToFindRes = R.string.howto_tg_group_link,
                    stability = FieldStability.CAN_CHANGE
                )
            )
        )

        IncidentPlatform.WHATSAPP -> PlatformGuidanceSpec(
            platform = platform,
            extraExportNoteRes = R.string.guide_wa_export_note,
            fields = listOf(
                GuidedPlatformField(
                    key = PlatformFieldKey.PHONE_INTL,
                    labelRes = R.string.suspect_field_phone_intl,
                    howToFindRes = R.string.howto_wa_phone,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.DISPLAY_NAME,
                    labelRes = R.string.suspect_field_wa_profile_name,
                    howToFindRes = R.string.howto_wa_profile_name,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.WHATSAPP_USERNAME,
                    labelRes = R.string.suspect_field_wa_username,
                    howToFindRes = R.string.howto_wa_username,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.GROUP_NAME,
                    labelRes = R.string.suspect_field_group_name,
                    howToFindRes = R.string.howto_wa_group_name,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.GROUP_LINK,
                    labelRes = R.string.suspect_field_group_link,
                    howToFindRes = R.string.howto_wa_group_link,
                    stability = FieldStability.CAN_CHANGE
                )
            )
        )

        IncidentPlatform.FACEBOOK -> PlatformGuidanceSpec(
            platform = platform,
            extraExportNoteRes = R.string.guide_fb_messenger_note,
            fields = listOf(
                GuidedPlatformField(
                    key = PlatformFieldKey.STABLE_ID,
                    labelRes = R.string.suspect_field_fb_id,
                    howToFindRes = R.string.howto_fb_numeric_id,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.MESSAGE_OR_POST_LINKS,
                    labelRes = R.string.suspect_field_fb_permalinks,
                    howToFindRes = R.string.howto_fb_permalinks,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.PROFILE_LINK,
                    labelRes = R.string.suspect_field_fb_profile_link,
                    howToFindRes = R.string.howto_fb_profile_link,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.CURRENT_USERNAME,
                    labelRes = R.string.suspect_field_fb_custom_url,
                    howToFindRes = R.string.howto_fb_custom_url,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.DISPLAY_NAME,
                    labelRes = R.string.suspect_field_display_name,
                    howToFindRes = R.string.howto_fb_display_name,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.GROUP_NAME,
                    labelRes = R.string.suspect_field_group_name,
                    howToFindRes = R.string.howto_fb_group_name,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.GROUP_LINK,
                    labelRes = R.string.suspect_field_group_link,
                    howToFindRes = R.string.howto_fb_group_link,
                    stability = FieldStability.CAN_CHANGE
                )
            )
        )

        IncidentPlatform.INSTAGRAM -> PlatformGuidanceSpec(
            platform = platform,
            extraExportNoteRes = R.string.guide_ig_about_note,
            fields = listOf(
                GuidedPlatformField(
                    key = PlatformFieldKey.STABLE_ID,
                    labelRes = R.string.suspect_field_ig_id,
                    howToFindRes = R.string.howto_ig_numeric_id,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.MESSAGE_OR_POST_LINKS,
                    labelRes = R.string.suspect_field_post_permalinks,
                    howToFindRes = R.string.howto_ig_post_links,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.PROFILE_LINK,
                    labelRes = R.string.suspect_field_profile_link,
                    howToFindRes = R.string.howto_ig_profile_link,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.CURRENT_USERNAME,
                    labelRes = R.string.suspect_current_handle,
                    howToFindRes = R.string.howto_ig_username,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.IG_BIO_AND_FOLLOWERS,
                    labelRes = R.string.suspect_field_ig_bio_followers,
                    howToFindRes = R.string.howto_ig_bio_about,
                    stability = FieldStability.CAN_CHANGE
                )
            )
        )

        IncidentPlatform.TIKTOK -> PlatformGuidanceSpec(
            platform = platform,
            warningBannerRes = R.string.guide_tiktok_weaker_warning,
            isWeakerEvidencePlatform = true,
            fields = listOf(
                GuidedPlatformField(
                    key = PlatformFieldKey.STABLE_ID,
                    labelRes = R.string.suspect_field_tt_id,
                    howToFindRes = R.string.howto_tt_numeric_id,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.MESSAGE_OR_POST_LINKS,
                    labelRes = R.string.suspect_field_video_links,
                    howToFindRes = R.string.howto_tt_video_links,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.PROFILE_LINK,
                    labelRes = R.string.suspect_field_tiktok_share_link,
                    howToFindRes = R.string.howto_tt_profile_link,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.CURRENT_USERNAME,
                    labelRes = R.string.suspect_current_handle,
                    howToFindRes = R.string.howto_tt_username,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.DISPLAY_NAME,
                    labelRes = R.string.suspect_field_display_name,
                    howToFindRes = R.string.howto_tt_display_name,
                    stability = FieldStability.CAN_CHANGE
                )
            )
        )

        IncidentPlatform.SMS_CALLS -> PlatformGuidanceSpec(
            platform = platform,
            extraExportNoteRes = R.string.guide_sms_calllog_note,
            fields = listOf(
                GuidedPlatformField(
                    key = PlatformFieldKey.PHONE_INTL,
                    labelRes = R.string.suspect_field_phone_intl,
                    howToFindRes = R.string.howto_sms_phone,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.SMS_CALL_TIMESTAMP,
                    labelRes = R.string.suspect_field_sms_call_time,
                    howToFindRes = R.string.howto_sms_timestamp,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.SMS_CARRIER,
                    labelRes = R.string.suspect_field_sms_carrier,
                    howToFindRes = R.string.howto_sms_carrier,
                    stability = FieldStability.CAN_CHANGE
                )
            )
        )

        IncidentPlatform.OTHER -> PlatformGuidanceSpec(
            platform = platform,
            fields = listOf(
                GuidedPlatformField(
                    key = PlatformFieldKey.STABLE_ID,
                    labelRes = R.string.suspect_field_other_id,
                    howToFindRes = R.string.howto_other_id,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.PHONE_INTL,
                    labelRes = R.string.suspect_field_phone_intl,
                    howToFindRes = R.string.howto_other_phone,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.MESSAGE_OR_POST_LINKS,
                    labelRes = R.string.suspect_field_post_message_links,
                    howToFindRes = R.string.howto_other_links,
                    stability = FieldStability.STABLE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.CURRENT_USERNAME,
                    labelRes = R.string.suspect_current_handle,
                    howToFindRes = R.string.howto_other_username,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.DISPLAY_NAME,
                    labelRes = R.string.suspect_field_display_name,
                    howToFindRes = R.string.howto_other_display,
                    stability = FieldStability.CAN_CHANGE
                ),
                GuidedPlatformField(
                    key = PlatformFieldKey.PROFILE_LINK,
                    labelRes = R.string.suspect_field_profile_link,
                    howToFindRes = R.string.howto_other_links,
                    stability = FieldStability.CAN_CHANGE
                )
            )
        )
    }

    /**
     * Builds a clean WhatsApp wa.me/<digits> deep link from an international phone number.
     * Returns null if there are fewer than 8 digits.
     */
    fun buildWaMeLink(rawPhone: String): String? {
        val digits = rawPhone.filter { it.isDigit() }
        if (digits.length < 8 || digits.length > 15) return null
        return "https://wa.me/$digits"
    }

    /**
     * Extracts a Facebook numeric profile ID from URLs like
     * https://www.facebook.com/profile.php?id=100012345678901 or m.facebook.com/profile.php?id=...
     */
    fun extractFacebookNumericId(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return null
        val profileParam = Regex("[?&]id=(\\d{6,22})").find(trimmed)?.groupValues?.getOrNull(1)
        if (!profileParam.isNullOrBlank()) return profileParam
        val slashNumeric = Regex("facebook\\.com/(\\d{8,22})(?:[/?#]|$)", RegexOption.IGNORE_CASE)
            .find(trimmed)?.groupValues?.getOrNull(1)
        return slashNumeric
    }

    fun normalizePhoneDigits(raw: String): String =
        raw.filter { it.isDigit() }.let { if (it.length >= 7) "+$it" else "" }

    fun normalizeUsername(raw: String): String =
        raw.trim().removePrefix("@").lowercase(Locale.US)

    fun assessStrength(
        platform: IncidentPlatform,
        category: IncidentCategory,
        suspectDraft: SuspectIdentityDraftInput,
        fallbackPhone: String,
        fallbackUsername: String,
        fallbackProfileUrl: String,
        relevantUrls: String,
        preservedMessage: String,
        description: String,
        attachmentCount: Int,
        hasLegacyScreenshot: Boolean,
        hasProfileScreenshot: Boolean,
        hasChatExport: Boolean
    ): EvidenceStrengthAssessment {
        var score = 0
        val tips = mutableListOf<Int>()

        val hasPhone = suspectDraft.phoneNumberIntl.isNonBlank() || fallbackPhone.isNotBlank()
        val extractedFbId = if (platform == IncidentPlatform.FACEBOOK) {
            extractFacebookNumericId(suspectDraft.profileOrShareLink.value.ifBlank { fallbackProfileUrl })
        } else null
        val hasStableId = suspectDraft.stableNumericIdOrProfileId.isNonBlank() || !extractedFbId.isNullOrBlank()
        val hasHandle = suspectDraft.currentUsername.isNonBlank() ||
            fallbackUsername.isNotBlank() ||
            suspectDraft.whatsappUsernameIfShown.isNonBlank()
        val hasProfileOrPostLink = suspectDraft.profileOrShareLink.isNonBlank() ||
            suspectDraft.messageOrPostLinks.isNonBlank() ||
            fallbackProfileUrl.isNotBlank() ||
            relevantUrls.isNotBlank()
        val totalMedia = attachmentCount +
            (if (hasLegacyScreenshot) 1 else 0) +
            (if (hasProfileScreenshot) 1 else 0)

        if (hasStableId) score += 35
        if (hasPhone) score += 35
        if (hasChatExport || suspectDraft.chatExportAttached) score += 25
        if (totalMedia > 0) score += 15
        if (hasProfileOrPostLink) score += 10
        if (suspectDraft.handleHistory.isNotEmpty()) score += 10
        if (hasHandle) score += 5
        if (preservedMessage.isNotBlank() || description.trim().length >= 15) score += 10

        // Platform-specific adjustments & actionable tips
        if (!hasPhone && !hasStableId) {
            tips.add(R.string.evidence_tip_add_stable_id)
        }
        if (category != IncidentCategory.NON_CONSENSUAL_SHARING && totalMedia == 0) {
            tips.add(R.string.evidence_tip_add_screenshots)
        }
        if ((platform == IncidentPlatform.TELEGRAM || platform == IncidentPlatform.WHATSAPP) &&
            !hasChatExport && !suspectDraft.chatExportAttached
        ) {
            tips.add(R.string.evidence_tip_add_chat_export)
        }
        if (platform == IncidentPlatform.INSTAGRAM && !suspectDraft.instagramAboutScreenshotCaptured) {
            tips.add(R.string.evidence_tip_ig_about_account)
        }
        if (platform == IncidentPlatform.TIKTOK && !hasPhone && !hasStableId) {
            tips.add(R.string.evidence_tip_tiktok_weaker)
            score = minOf(score, 65)
        }
        if (tips.isEmpty() && !hasProfileOrPostLink) {
            tips.add(R.string.evidence_tip_add_links)
        }

        val level = when {
            score >= 60 && (hasStableId || hasPhone || hasChatExport || suspectDraft.chatExportAttached) ->
                EvidenceStrengthLevel.STRONG
            score >= 30 -> EvidenceStrengthLevel.MEDIUM
            else -> EvidenceStrengthLevel.WEAK
        }

        return EvidenceStrengthAssessment(
            level = level,
            score = score.coerceIn(0, 100),
            tipResList = tips.take(2)
        )
    }

    fun assessStrength(inc: IncidentRecordView): EvidenceStrengthAssessment {
        val p = inc.suspectIdentity?.payload
        val draft = inc.suspectIdentity?.let(SuspectIdentityDraftInput::fromView)
            ?: SuspectIdentityDraftInput(platform = inc.platform)
        val hasExport = p?.chatExportAttached == true ||
            inc.attachments.any { it.attachmentKind == AttachmentKind.CHAT_EXPORT }
        return assessStrength(
            platform = inc.platform,
            category = inc.category,
            suspectDraft = draft,
            fallbackPhone = inc.details.phone,
            fallbackUsername = inc.details.suspectUsername,
            fallbackProfileUrl = inc.details.profileUrl,
            relevantUrls = inc.details.relevantUrls,
            preservedMessage = inc.details.preservedOriginalMessage,
            description = inc.details.description,
            attachmentCount = inc.attachments.size,
            hasLegacyScreenshot = inc.hasNonIntimateScreenshot,
            hasProfileScreenshot = inc.suspectIdentity?.hasProfileScreenshot == true,
            hasChatExport = hasExport
        )
    }

    fun computeGroupKey(inc: IncidentRecordView): TimelineGroupKey {
        val p = inc.suspectIdentity?.payload
        val phoneRaw = p?.phoneNumberIntl?.value.orEmpty().ifBlank { inc.details.phone }
        val normalizedPhone = normalizePhoneDigits(phoneRaw)
        if (normalizedPhone.isNotBlank()) {
            return TimelineGroupKey(
                key = "PHONE:$normalizedPhone",
                displayLabel = phoneRaw.trim(),
                isStableIdentifier = true,
                platform = inc.platform
            )
        }

        val explicitStableId = p?.stableNumericIdOrProfileId?.value.orEmpty().trim()
        val fbId = if (inc.platform == IncidentPlatform.FACEBOOK) {
            extractFacebookNumericId(p?.profileOrShareLink?.value.orEmpty().ifBlank { inc.details.profileUrl })
        } else null
        val stableId = explicitStableId.ifBlank { fbId.orEmpty() }
        if (stableId.isNotBlank()) {
            return TimelineGroupKey(
                key = "ID:${inc.platform.storageKey}:${stableId.lowercase(Locale.US)}",
                displayLabel = "${inc.platform.storageKey} ID: $stableId",
                isStableIdentifier = true,
                platform = inc.platform
            )
        }

        val usernameRaw = p?.currentUsername?.value.orEmpty()
            .ifBlank { p?.whatsappUsernameIfShown?.value.orEmpty() }
            .ifBlank { inc.details.suspectUsername }
        val normUser = normalizeUsername(usernameRaw)
        if (normUser.isNotBlank()) {
            return TimelineGroupKey(
                key = "HANDLE:${inc.platform.storageKey}:$normUser",
                displayLabel = usernameRaw.trim(),
                isStableIdentifier = false,
                platform = inc.platform
            )
        }

        return TimelineGroupKey(
            key = "UNLINKED:${inc.incidentCode}",
            displayLabel = inc.incidentCode,
            isStableIdentifier = false,
            platform = inc.platform
        )
    }

    fun groupAndEvaluate(
        incidents: List<IncidentRecordView>,
        referenceNowMs: Long = incidents.maxOfOrNull { incidentTimestampMs(it) } ?: System.currentTimeMillis()
    ): List<IncidentTimelineGroup> {
        if (incidents.isEmpty()) return emptyList()
        val windowStart = referenceNowMs - PATTERN_WINDOW_MS

        return incidents
            .groupBy { computeGroupKey(it).key }
            .values
            .map { groupIncidents ->
                val sorted = IncidentAssistantRepository.sortChronologicallyNewestFirst(groupIncidents)
                val key = computeGroupKey(sorted.first())
                val totalOccurrences = sorted.sumOf { it.occurrenceCount.coerceAtLeast(1) }
                val recentOccurrences = sorted
                    .filter { incidentTimestampMs(it) in windowStart..referenceNowMs }
                    .sumOf { it.occurrenceCount.coerceAtLeast(1) }
                val hasRepeatedOrAltAccountMarker = sorted.any {
                    it.repeatedIncident || (it.suspectIdentity?.payload?.handleHistory?.isNotEmpty() == true)
                }
                val patternMet = recentOccurrences >= PATTERN_REPEAT_THRESHOLD ||
                    (sorted.size >= PATTERN_REPEAT_THRESHOLD && hasRepeatedOrAltAccountMarker)
                val latestTs = sorted.maxOfOrNull { incidentTimestampMs(it) } ?: 0L

                IncidentTimelineGroup(
                    groupKey = key,
                    incidents = sorted,
                    totalOccurrences = totalOccurrences,
                    recentWindowOccurrences = recentOccurrences,
                    patternThresholdMet = patternMet,
                    latestTimestampMs = latestTs
                )
            }
            .sortedByDescending { it.latestTimestampMs }
    }

    fun evaluateOverallPattern(groups: List<IncidentTimelineGroup>): TimelinePatternSummary {
        val triggered = groups.filter { it.patternThresholdMet }
        val topGroup = triggered.maxByOrNull { it.recentWindowOccurrences }
            ?: groups.maxByOrNull { it.recentWindowOccurrences }
        return TimelinePatternSummary(
            patternDetected = triggered.isNotEmpty(),
            maxMatchingCount = topGroup?.recentWindowOccurrences ?: 0,
            windowDays = PATTERN_WINDOW_DAYS,
            matchedLabel = triggered.firstOrNull()?.groupKey?.displayLabel
        )
    }

    fun incidentTimestampMs(inc: IncidentRecordView): Long {
        val combined = "${inc.incidentDate.trim()} ${inc.incidentTime.trim().ifBlank { "12:00" }}"
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(combined)?.time
        }.getOrNull() ?: inc.createdAt
    }
}
