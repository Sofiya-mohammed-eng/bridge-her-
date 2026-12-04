package com.example.safetyhub

import androidx.annotation.StringRes
import com.example.R

data class PlatformReportingGuide(
    val platformId: String,
    @StringRes val nameRes: Int,
    @StringRes val stepsRes: Int
)

/**
 * Single editable data file holding Private Content Protection (NCII) resources,
 * external help URLs, and StopNCII.org participating platform notes.
 *
 * All external URLs open ONLY on explicit user tap via Intent.ACTION_VIEW with
 * a clear notice that the user is leaving SafeHer for their web browser.
 */
object PrivateContentResources {

    const val STOPNCII_URL = "https://stopncii.org"

    // VERIFY_BEFORE_RELEASE: Confirm official NCMEC Take It Down portal URL for under-18 intimate content removal
    const val TAKE_IT_DOWN_URL = "https://takeitdown.ncmec.org"

    // VERIFY_BEFORE_RELEASE: Confirm current Google Search non-consensual intimate image removal help page URL
    const val GOOGLE_REMOVAL_HELP_URL = "https://support.google.com/websearch/answer/6302812"

    // VERIFY_BEFORE_RELEASE: Re-verify StopNCII participating partner list before production release
    const val PARTNER_LIST_CHECKED_DATE = "2026-12-01"

    /**
     * Participating partners from checked StopNCII.org list (editable in this single file).
     * Explicitly omits Telegram and WhatsApp, which are called out separately in [notOnCheckedPartnerList].
     */
    val stopNciiParticipatingPlatforms: List<String> = listOf(
        "Facebook",
        "Instagram",
        "Threads",
        "TikTok",
        "Snap (Snapchat)",
        "Reddit",
        "Bing",
        "OnlyFans",
        "Pornhub",
        "Bumble"
    )

    val notOnCheckedPartnerList: List<String> = listOf(
        "Telegram",
        "WhatsApp"
    )

    val platformReportingGuides: List<PlatformReportingGuide> = listOf(
        PlatformReportingGuide(
            platformId = "facebook",
            nameRes = R.string.platform_facebook,
            stepsRes = R.string.pcp_report_steps_facebook
        ),
        PlatformReportingGuide(
            platformId = "instagram",
            nameRes = R.string.platform_instagram,
            stepsRes = R.string.pcp_report_steps_instagram
        ),
        PlatformReportingGuide(
            platformId = "tiktok",
            nameRes = R.string.platform_tiktok,
            stepsRes = R.string.pcp_report_steps_tiktok
        ),
        PlatformReportingGuide(
            platformId = "telegram",
            nameRes = R.string.platform_telegram,
            stepsRes = R.string.pcp_report_steps_telegram
        )
    )
}
