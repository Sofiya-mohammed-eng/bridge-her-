package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SecurityAlertDao {
    @Query("SELECT * FROM security_alerts ORDER BY createdAt DESC")
    fun observeAllAlerts(): Flow<List<SecurityAlertEntity>>

    @Query("SELECT * FROM security_alerts WHERE id = :id LIMIT 1")
    suspend fun getAlertById(id: Long): SecurityAlertEntity?

    @Query("SELECT COUNT(*) FROM security_alerts WHERE userFeedbackStatus != 'FALSE_POSITIVE'")
    fun observeThreatCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlert(alert: SecurityAlertEntity): Long

    @Query("UPDATE security_alerts SET userFeedbackStatus = :status WHERE id = :id")
    suspend fun updateFeedbackStatus(id: Long, status: String)

    @Query("DELETE FROM security_alerts WHERE createdAt < :cutoffTimestamp")
    suspend fun deleteAlertsOlderThan(cutoffTimestamp: Long)

    @Query("DELETE FROM security_alerts")
    suspend fun clearAllAlerts()
}

@Dao
interface EvidenceDao {
    @Query("SELECT * FROM evidence_records ORDER BY createdAt DESC")
    fun observeAllEvidence(): Flow<List<EvidenceRecordEntity>>

    @Query("SELECT * FROM evidence_records ORDER BY createdAt DESC")
    suspend fun getAllOnce(): List<EvidenceRecordEntity>

    @Query("SELECT * FROM evidence_records WHERE id = :id LIMIT 1")
    suspend fun getEvidenceById(id: String): EvidenceRecordEntity?

    @Query("SELECT * FROM evidence_records WHERE expiresAt IS NOT NULL AND expiresAt <= :now")
    suspend fun getExpiredEvidence(now: Long): List<EvidenceRecordEntity>

    @Query("SELECT COUNT(*) FROM evidence_records")
    fun observeEvidenceCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvidence(record: EvidenceRecordEntity)

    @Query("DELETE FROM evidence_records WHERE id = :id")
    suspend fun deleteEvidenceById(id: String)

    @Query("DELETE FROM evidence_records")
    suspend fun clearAllEvidence()
}

@Dao
interface AppIntegrationDao {
    @Query("SELECT * FROM app_integrations ORDER BY appName ASC")
    fun observeAllIntegrations(): Flow<List<AppIntegrationEntity>>

    @Query("SELECT * FROM app_integrations")
    suspend fun getAllIntegrationsOnce(): List<AppIntegrationEntity>

    @Query("SELECT * FROM app_integrations WHERE packageName = :packageName LIMIT 1")
    suspend fun getIntegration(packageName: String): AppIntegrationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(integrations: List<AppIntegrationEntity>)

    @Query("UPDATE app_integrations SET isEnabled = :enabled WHERE packageName = :packageName")
    suspend fun setIntegrationEnabled(packageName: String, enabled: Boolean)

    @Query("UPDATE app_integrations SET lastScannedAt = :timestamp WHERE packageName = :packageName")
    suspend fun updateLastScanned(packageName: String, timestamp: Long)
}

@Dao
interface IncidentRecordDao {
    @Query("SELECT * FROM incident_records ORDER BY incidentDate DESC, incidentTime DESC, createdAt DESC")
    fun observeAllIncidents(): Flow<List<IncidentRecordEntity>>

    @Query("SELECT * FROM incident_records ORDER BY incidentDate DESC, incidentTime DESC, createdAt DESC")
    suspend fun getAllOnce(): List<IncidentRecordEntity>

    @Query("SELECT * FROM incident_records WHERE id = :id LIMIT 1")
    suspend fun getIncidentById(id: Long): IncidentRecordEntity?

    @Query("SELECT COUNT(*) FROM incident_records")
    fun observeIncidentCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertIncident(entity: IncidentRecordEntity): Long

    @Update
    suspend fun updateIncident(entity: IncidentRecordEntity)

    @Query("DELETE FROM incident_records WHERE id = :id")
    suspend fun deleteIncidentById(id: Long)

    @Query("DELETE FROM incident_records")
    suspend fun clearAllIncidents()
}

@Dao
interface IncidentAttachmentDao {
    @Query("SELECT * FROM incident_attachments ORDER BY createdAt ASC")
    fun observeAllAttachments(): Flow<List<IncidentAttachmentEntity>>

    @Query("SELECT * FROM incident_attachments WHERE incidentId = :incidentId ORDER BY createdAt ASC")
    suspend fun getByIncidentId(incidentId: Long): List<IncidentAttachmentEntity>

    @Query("SELECT * FROM incident_attachments ORDER BY createdAt ASC")
    suspend fun getAllOnce(): List<IncidentAttachmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttachment(entity: IncidentAttachmentEntity): Long

    @Query("DELETE FROM incident_attachments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM incident_attachments WHERE incidentId = :incidentId")
    suspend fun deleteByIncidentId(incidentId: Long)

    @Query("DELETE FROM incident_attachments")
    suspend fun clearAll()
}

@Dao
interface SuspectIdentityDao {
    @Query("SELECT * FROM suspect_identities ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<SuspectIdentityEntity>>

    @Query("SELECT * FROM suspect_identities ORDER BY updatedAt DESC")
    suspend fun getAllOnce(): List<SuspectIdentityEntity>

    @Query("SELECT * FROM suspect_identities WHERE incidentId = :incidentId LIMIT 1")
    suspend fun getByIncidentId(incidentId: Long): SuspectIdentityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SuspectIdentityEntity): Long

    @Query("DELETE FROM suspect_identities WHERE incidentId = :incidentId")
    suspend fun deleteByIncidentId(incidentId: Long)

    @Query("DELETE FROM suspect_identities")
    suspend fun clearAll()
}

@Dao
interface StalkingTrackerDao {
    @Query("SELECT * FROM stalking_tracker_entries ORDER BY timestampMs DESC, createdAt DESC")
    fun observeAllEntries(): Flow<List<StalkingTrackerEntity>>

    @Query("SELECT * FROM stalking_tracker_entries ORDER BY timestampMs DESC, createdAt DESC")
    suspend fun getAllOnce(): List<StalkingTrackerEntity>

    @Query("SELECT * FROM stalking_tracker_entries WHERE id = :id LIMIT 1")
    suspend fun getEntryById(id: Long): StalkingTrackerEntity?

    @Query("SELECT COUNT(*) FROM stalking_tracker_entries")
    fun observeEntryCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entity: StalkingTrackerEntity): Long

    @Query("UPDATE stalking_tracker_entries SET convertedIncidentId = :incidentId WHERE id = :entryId")
    suspend fun markConvertedToIncident(entryId: Long, incidentId: Long)

    @Query("DELETE FROM stalking_tracker_entries WHERE id = :id")
    suspend fun deleteEntryById(id: Long)

    @Query("DELETE FROM stalking_tracker_entries")
    suspend fun clearAllEntries()
}

@Dao
interface AllowListDao {
    @Query("SELECT * FROM allow_list_entries ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<AllowListEntryEntity>>

    @Query("SELECT * FROM allow_list_entries")
    suspend fun getAllOnce(): List<AllowListEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: AllowListEntryEntity): Long

    @Query("DELETE FROM allow_list_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM allow_list_entries")
    suspend fun clearAll()
}

@Dao
interface ProtectionHealthDao {
    @Query("SELECT * FROM protection_health_events ORDER BY routeKey ASC")
    fun observeAll(): Flow<List<ProtectionHealthEventEntity>>

    @Query("SELECT * FROM protection_health_events")
    suspend fun getAllOnce(): List<ProtectionHealthEventEntity>

    @Query("SELECT * FROM protection_health_events WHERE routeKey = :routeKey LIMIT 1")
    suspend fun getByRoute(routeKey: String): ProtectionHealthEventEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(event: ProtectionHealthEventEntity)

    @Query("DELETE FROM protection_health_events")
    suspend fun clearAll()
}

@Dao
interface SuppressedRuleDao {
    @Query("SELECT * FROM suppressed_rules ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<SuppressedRuleEntity>>

    @Query("SELECT * FROM suppressed_rules")
    suspend fun getAllOnce(): List<SuppressedRuleEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM suppressed_rules WHERE ruleKey = :ruleKey)")
    suspend fun existsByKey(ruleKey: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SuppressedRuleEntity)

    @Query("DELETE FROM suppressed_rules WHERE ruleKey = :ruleKey")
    suspend fun deleteByKey(ruleKey: String)

    @Query("DELETE FROM suppressed_rules")
    suspend fun clearAll()
}

@Dao
interface HabitTrackerDao {
    @Query("SELECT * FROM habit_items ORDER BY createdAt ASC")
    fun observeAllHabits(): Flow<List<HabitItemEntity>>

    @Query("SELECT * FROM habit_items ORDER BY createdAt ASC")
    suspend fun getAllHabitsOnce(): List<HabitItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabit(habit: HabitItemEntity): Long

    @Query("DELETE FROM habit_items WHERE id = :habitId")
    suspend fun deleteHabit(habitId: Long)

    @Query("SELECT * FROM habit_checkins ORDER BY dateIso DESC")
    fun observeAllCheckins(): Flow<List<HabitCheckinEntity>>

    @Query("SELECT * FROM habit_checkins WHERE habitId = :habitId AND dateIso = :dateIso LIMIT 1")
    suspend fun getCheckinForDay(habitId: Long, dateIso: String): HabitCheckinEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCheckin(checkin: HabitCheckinEntity): Long

    @Query("DELETE FROM habit_checkins WHERE habitId = :habitId AND dateIso = :dateIso")
    suspend fun deleteCheckinForDay(habitId: Long, dateIso: String)

    @Query("DELETE FROM habit_checkins")
    suspend fun clearAllCheckins()

    @Query("DELETE FROM habit_items")
    suspend fun clearAllHabits()
}


