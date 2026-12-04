package com.example.safetyhub

import com.example.data.local.StalkingTrackerDao
import com.example.data.local.StalkingTrackerEntity
import com.example.security.KeystoreCryptoManager
import com.example.security.VaultKeyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

data class StalkingTrackerEntryView(
    val id: Long,
    val timestampMs: Long,
    val dateLabel: String,
    val timeLabel: String,
    val platform: IncidentPlatform,
    val username: String,
    val normalizedUsername: String,
    val description: String,
    val contactedBefore: Boolean,
    val usedAnotherAccount: Boolean,
    val convertedIncidentId: Long?,
    val createdAt: Long
)

data class StalkingPatternSummary(
    val patternDetected: Boolean,
    val matchingCount: Int,
    val windowDays: Long,
    val matchedIdentifier: String?
)

/**
 * Evaluates local Cyberstalking Incident Tracker entries using a transparent,
 * documented threshold rule without claiming a crime occurred or labeling anyone a stalker.
 */
object StalkingPatternAnalyzer {
    /**
     * Pattern indicator threshold: 3 or more recorded unwanted contact entries
     * within a rolling 14-day window (for the same username OR linked/alternate-account contact).
     */
    const val PATTERN_REPEAT_THRESHOLD = 3
    const val PATTERN_WINDOW_DAYS = 14L
    const val PATTERN_WINDOW_MS = PATTERN_WINDOW_DAYS * 24L * 60L * 60L * 1000L

    fun normalizeUsername(raw: String): String =
        raw.trim().removePrefix("@").lowercase(Locale.US)

    fun evaluate(
        entries: List<StalkingTrackerEntryView>,
        referenceNowMs: Long = entries.maxOfOrNull { it.timestampMs } ?: System.currentTimeMillis()
    ): StalkingPatternSummary {
        if (entries.isEmpty()) {
            return StalkingPatternSummary(
                patternDetected = false,
                matchingCount = 0,
                windowDays = PATTERN_WINDOW_DAYS,
                matchedIdentifier = null
            )
        }

        val windowStart = referenceNowMs - PATTERN_WINDOW_MS
        val recent = entries.filter { it.timestampMs in windowStart..referenceNowMs }

        // Check 1: same normalized username appears >= PATTERN_REPEAT_THRESHOLD times in window
        val byUsername = recent
            .filter { it.normalizedUsername.isNotBlank() }
            .groupBy { it.normalizedUsername }
            .maxByOrNull { it.value.size }

        if (byUsername != null && byUsername.value.size >= PATTERN_REPEAT_THRESHOLD) {
            return StalkingPatternSummary(
                patternDetected = true,
                matchingCount = byUsername.value.size,
                windowDays = PATTERN_WINDOW_DAYS,
                matchedIdentifier = byUsername.value.first().username
            )
        }

        // Check 2: repeated unwanted / alternate-account contact flags >= PATTERN_REPEAT_THRESHOLD in window
        val linkedRepeatEntries = recent.filter { it.contactedBefore || it.usedAnotherAccount }
        if (linkedRepeatEntries.size >= PATTERN_REPEAT_THRESHOLD) {
            return StalkingPatternSummary(
                patternDetected = true,
                matchingCount = linkedRepeatEntries.size,
                windowDays = PATTERN_WINDOW_DAYS,
                matchedIdentifier = linkedRepeatEntries.firstOrNull { it.username.isNotBlank() }?.username
            )
        }

        return StalkingPatternSummary(
            patternDetected = false,
            matchingCount = maxOf(byUsername?.value?.size ?: 0, linkedRepeatEntries.size),
            windowDays = PATTERN_WINDOW_DAYS,
            matchedIdentifier = null
        )
    }

    fun sortNewestFirst(entries: List<StalkingTrackerEntryView>): List<StalkingTrackerEntryView> =
        entries.sortedWith(
            compareByDescending<StalkingTrackerEntryView> { it.timestampMs }
                .thenByDescending { it.createdAt }
        )
}

class StalkingTrackerRepository(
    private val trackerDao: StalkingTrackerDao,
    private val cryptoManager: KeystoreCryptoManager = KeystoreCryptoManager(),
    private val vaultKeyManager: VaultKeyManager? = null
) {
    fun observeAllEntries(): Flow<List<StalkingTrackerEntryView>> =
        trackerDao.observeAllEntries().map { entities ->
            StalkingPatternAnalyzer.sortNewestFirst(entities.mapNotNull(::decryptEntity))
        }

    fun observeEntryCount(): Flow<Int> = trackerDao.observeEntryCount()

    suspend fun addEntry(
        dateLabel: String,
        timeLabel: String,
        platform: IncidentPlatform,
        username: String,
        description: String,
        contactedBefore: Boolean,
        usedAnotherAccount: Boolean
    ): Long = withContext(Dispatchers.IO) {
        val cleanDate = dateLabel.trim().ifBlank { currentLocalDateString() }
        val cleanTime = timeLabel.trim().ifBlank { currentLocalTimeString() }
        val parsedTs = parseDateTimeToMs(cleanDate, cleanTime)
        val plainBytes = description.trim().toByteArray(Charsets.UTF_8)
        val encrypted = vaultKeyManager?.encryptData(plainBytes) ?: cryptoManager.encrypt(plainBytes)
        val cipherBase64 = KeystoreCryptoManager.encodeBase64(encrypted.cipherText)

        val entity = StalkingTrackerEntity(
            timestampMs = parsedTs,
            dateLabel = cleanDate,
            timeLabel = cleanTime,
            platform = platform.storageKey,
            username = username.trim(),
            normalizedUsername = StalkingPatternAnalyzer.normalizeUsername(username),
            encryptedDescription = cipherBase64,
            descriptionIvHex = encrypted.ivHex(),
            contactedBefore = contactedBefore,
            usedAnotherAccount = usedAnotherAccount,
            convertedIncidentId = null,
            createdAt = System.currentTimeMillis(),
            cryptoVersion = if (vaultKeyManager != null) {
                VaultKeyManager.CRYPTO_VERSION_DEK
            } else {
                VaultKeyManager.CRYPTO_VERSION_LEGACY_KEK
            }
        )
        trackerDao.insertEntry(entity)
    }

    suspend fun markConvertedToIncident(entryId: Long, incidentId: Long) = withContext(Dispatchers.IO) {
        trackerDao.markConvertedToIncident(entryId, incidentId)
    }

    suspend fun deleteEntry(entryId: Long) = withContext(Dispatchers.IO) {
        trackerDao.deleteEntryById(entryId)
    }

    suspend fun clearAll() = withContext(Dispatchers.IO) {
        trackerDao.clearAllEntries()
    }

    fun buildIncidentDraftFromEntry(entry: StalkingTrackerEntryView): IncidentPrefillDraft {
        val extraNote = buildString {
            if (entry.contactedBefore) append("Previously contacted before. ")
            if (entry.usedAnotherAccount) append("Used another/alternate account.")
        }.trim()
        val capturedAtIso = "${entry.dateLabel}T${entry.timeLabel.ifBlank { "12:00" }}:00"
        val prefilledSuspect = if (entry.username.isNotBlank()) {
            SuspectIdentityDraftInput(
                platform = entry.platform,
                currentUsername = CapturedFieldValue(
                    value = entry.username,
                    howCaptured = CaptureMethod.TYPED.storageKey,
                    capturedAtIso = capturedAtIso
                ),
                callOrSmsTimestamp = if (entry.platform == IncidentPlatform.SMS_CALLS) {
                    CapturedFieldValue(
                        value = "${entry.dateLabel} ${entry.timeLabel}".trim(),
                        howCaptured = CaptureMethod.TYPED.storageKey,
                        capturedAtIso = capturedAtIso
                    )
                } else {
                    CapturedFieldValue()
                },
                preservationNotes = extraNote
            )
        } else {
            null
        }
        return IncidentPrefillDraft(
            category = IncidentCategory.CYBERSTALKING,
            platform = entry.platform,
            incidentDate = entry.dateLabel,
            incidentTime = entry.timeLabel,
            suspectUsername = entry.username,
            description = entry.description,
            evidenceNotes = extraNote,
            repeatedIncident = entry.contactedBefore || entry.usedAnotherAccount,
            sourceStalkingEntryId = entry.id,
            suspectIdentityDraft = prefilledSuspect
        )
    }

    fun decryptEntity(entity: StalkingTrackerEntity): StalkingTrackerEntryView? {
        val cipherBytes = runCatching {
            KeystoreCryptoManager.decodeBase64(entity.encryptedDescription)
        }.getOrNull() ?: return null
        val iv = KeystoreCryptoManager.hexToBytes(entity.descriptionIvHex)
        val desc = runCatching {
            val plain = vaultKeyManager?.decryptData(cipherBytes, iv, entity.cryptoVersion)
                ?: cryptoManager.decrypt(cipherBytes, iv)
            plain.toString(Charsets.UTF_8)
        }.getOrNull() ?: return null

        return StalkingTrackerEntryView(
            id = entity.id,
            timestampMs = entity.timestampMs,
            dateLabel = entity.dateLabel,
            timeLabel = entity.timeLabel,
            platform = IncidentPlatform.fromStorageKey(entity.platform),
            username = entity.username,
            normalizedUsername = entity.normalizedUsername,
            description = desc,
            contactedBefore = entity.contactedBefore,
            usedAnotherAccount = entity.usedAnotherAccount,
            convertedIncidentId = entity.convertedIncidentId,
            createdAt = entity.createdAt
        )
    }

    companion object {
        fun parseDateTimeToMs(dateLabel: String, timeLabel: String): Long {
            val combined = "${dateLabel.trim()} ${timeLabel.trim().ifBlank { "12:00" }}"
            return runCatching {
                SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).parse(combined)?.time
            }.getOrNull() ?: System.currentTimeMillis()
        }
    }
}
