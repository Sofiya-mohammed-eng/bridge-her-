package com.example.safetyhub

import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import com.example.R

data class CrisisHotline(
    val id: String,
    @StringRes val nameRes: Int,
    @StringRes val descriptionRes: Int,
    @StringRes val typeOfHelpRes: Int,
    val phoneNumber: String,
    val isTollFree: Boolean = false,
    @StringRes val languagesRes: Int,
    @StringRes val dialButtonLabelRes: Int,
    val lastVerified: String = "",
    val verified: Boolean = false
)

data class HelpOrganization(
    val id: String,
    @StringRes val nameRes: Int,
    @StringRes val descriptionRes: Int,
    @StringRes val typeOfHelpRes: Int,
    val phoneNumber: String? = null,
    val websiteUrl: String? = null,
    @StringRes val languagesRes: Int? = null,
    @StringRes val howToPrepareRes: Int? = null,
    val lastVerified: String = "",
    val verified: Boolean = false,
    @StringRes val contactNoteRes: Int? = null,
    val linkedHotline: String? = null,
    @StringRes val linkedHotlineDialLabelRes: Int? = null
) {
    // Backward compatibility aliases for existing code and tests
    val roleRes: Int get() = descriptionRes
    val assistanceRes: Int get() = typeOfHelpRes
}

/**
 * Single easily editable local directory of Ethiopian cybersecurity, law enforcement,
 * and safeguarding resources.
 *
 * - Phone calls strictly use [Intent.ACTION_DIAL] (never CALL_PHONE).
 * - Websites strictly use [Intent.ACTION_VIEW] and note in UI that this leaves SafeHer.
 */
object EthiopiaHelpDirectory {

    val crisisHotlines: List<CrisisHotline> = listOf(
        CrisisHotline(
            id = "crisis_gbv",
            nameRes = R.string.crisis_gbv_name,
            descriptionRes = R.string.crisis_gbv_desc,
            typeOfHelpRes = R.string.crisis_gbv_assist,
            phoneNumber = "7711",
            isTollFree = true,
            languagesRes = R.string.crisis_gbv_languages,
            dialButtonLabelRes = R.string.crisis_gbv_dial_btn,
            lastVerified = "",
            verified = false
        ),
        CrisisHotline(
            id = "crisis_police",
            nameRes = R.string.crisis_police_name,
            descriptionRes = R.string.crisis_police_desc,
            typeOfHelpRes = R.string.crisis_police_assist,
            phoneNumber = "991",
            isTollFree = false,
            languagesRes = R.string.crisis_police_languages,
            dialButtonLabelRes = R.string.crisis_police_dial_btn,
            lastVerified = "",
            verified = false
        )
    )

    val organizations: List<HelpOrganization> = listOf(
        HelpOrganization(
            id = "ethio_cert",
            nameRes = R.string.help_org_ethiocert_name,
            descriptionRes = R.string.help_org_ethiocert_desc,
            typeOfHelpRes = R.string.help_org_ethiocert_assist,
            phoneNumber = "933",
            websiteUrl = "https://www.ethiocert.gov.et/",
            languagesRes = R.string.help_org_ethiocert_languages,
            howToPrepareRes = R.string.help_org_ethiocert_prepare,
            lastVerified = "",
            verified = false,
            contactNoteRes = R.string.help_org_ethiocert_note
        ),
        HelpOrganization(
            id = "insa",
            nameRes = R.string.help_org_insa_name,
            descriptionRes = R.string.help_org_insa_desc,
            typeOfHelpRes = R.string.help_org_insa_assist,
            phoneNumber = null,
            websiteUrl = "https://insa.gov.et/",
            languagesRes = R.string.help_org_insa_languages,
            howToPrepareRes = R.string.help_org_insa_prepare,
            lastVerified = "",
            verified = false,
            contactNoteRes = R.string.help_org_insa_note
        ),
        HelpOrganization(
            id = "federal_police",
            nameRes = R.string.help_org_police_name,
            descriptionRes = R.string.help_org_police_desc,
            typeOfHelpRes = R.string.help_org_police_assist,
            phoneNumber = "991",
            websiteUrl = null,
            languagesRes = R.string.help_org_police_languages,
            howToPrepareRes = R.string.help_org_police_prepare,
            lastVerified = "",
            verified = false,
            contactNoteRes = R.string.help_org_police_note
        ),
        HelpOrganization(
            id = "hiwot_ethiopia",
            nameRes = R.string.help_org_hiwot_name,
            descriptionRes = R.string.help_org_hiwot_desc,
            typeOfHelpRes = R.string.help_org_hiwot_assist,
            phoneNumber = null,
            websiteUrl = "https://hiwotet.org/",
            languagesRes = R.string.help_org_hiwot_languages,
            howToPrepareRes = R.string.help_org_hiwot_prepare,
            lastVerified = "",
            verified = false,
            contactNoteRes = R.string.help_org_hiwot_note
        ),
        HelpOrganization(
            id = "ewla",
            nameRes = R.string.help_org_ewla_name,
            descriptionRes = R.string.help_org_ewla_desc,
            typeOfHelpRes = R.string.help_org_ewla_assist,
            phoneNumber = null,
            websiteUrl = null,
            languagesRes = R.string.help_org_ewla_languages,
            howToPrepareRes = R.string.help_org_ewla_prepare,
            lastVerified = "",
            verified = false,
            contactNoteRes = R.string.help_org_ewla_note,
            linkedHotline = "7711",
            linkedHotlineDialLabelRes = R.string.help_org_ewla_call_7711_btn
        )
    )

    val prepareBeforeReportingSteps: List<Int> = listOf(
        R.string.help_prepare_step_1,
        R.string.help_prepare_step_2,
        R.string.help_prepare_step_3,
        R.string.help_prepare_step_4
    )

    val reportingSteps: List<Int> = listOf(
        R.string.help_report_step_1,
        R.string.help_report_step_2,
        R.string.help_report_step_3
    )

    fun normalizeDialUriString(phoneNumber: String): String {
        val sanitized = phoneNumber.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        return "tel:$sanitized"
    }

    fun normalizeBrowserUrl(url: String): String {
        val trimmed = url.trim()
        return if (trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun buildDialIntent(phoneNumber: String): Intent =
        Intent(Intent.ACTION_DIAL, Uri.parse(normalizeDialUriString(phoneNumber)))

    fun buildBrowserIntent(url: String): Intent =
        Intent(Intent.ACTION_VIEW, Uri.parse(normalizeBrowserUrl(url)))
}
