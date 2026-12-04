package com.example.security

import com.example.data.local.HabitCheckinEntity
import com.example.data.local.HabitItemEntity
import com.example.data.local.HabitTrackerDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class HabitWithStreakView(
    val habit: HabitItemEntity,
    val currentStreakDays: Int,
    val longestStreakDays: Int,
    val completedToday: Boolean,
    val completedDatesIso: Set<String>,
    val weeklyDoneCount: Int
)

class HabitStreakRepository(
    private val dao: HabitTrackerDao
) {
    fun observeHabitsWithStreaks(todayProvider: () -> String = { currentIsoDate() }): Flow<List<HabitWithStreakView>> {
        return combine(dao.observeAllHabits(), dao.observeAllCheckins()) { habits, checkins ->
            val todayIso = todayProvider()
            val datesByHabit = checkins.groupBy { it.habitId }
                .mapValues { (_, list) -> list.map { it.dateIso }.toSet() }

            habits.map { habit ->
                val dates = datesByHabit[habit.id].orEmpty()
                HabitWithStreakView(
                    habit = habit,
                    currentStreakDays = calculateCurrentStreak(dates, todayIso),
                    longestStreakDays = calculateLongestStreak(dates),
                    completedToday = dates.contains(todayIso),
                    completedDatesIso = dates,
                    weeklyDoneCount = countLast7Days(dates, todayIso)
                )
            }
        }
    }

    suspend fun seedDefaultHabitIfEmpty(defaultTitle: String) {
        if (dao.getAllHabitsOnce().isEmpty()) {
            val clean = defaultTitle.trim().ifBlank { "Daily hydration & walk" }
            dao.insertHabit(
                HabitItemEntity(
                    title = clean,
                    targetDaysPerWeek = 7,
                    createdAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun addHabit(title: String, targetDaysPerWeek: Int = 7): Long {
        val clean = title.trim()
        require(clean.isNotEmpty()) { "Habit title cannot be blank" }
        return dao.insertHabit(
            HabitItemEntity(
                title = clean.take(80),
                targetDaysPerWeek = targetDaysPerWeek.coerceIn(1, 7),
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun toggleCheckinForDay(habitId: Long, dateIso: String = currentIsoDate()): Boolean {
        val existing = dao.getCheckinForDay(habitId, dateIso)
        return if (existing != null) {
            dao.deleteCheckinForDay(habitId, dateIso)
            false
        } else {
            dao.insertCheckin(
                HabitCheckinEntity(
                    habitId = habitId,
                    dateIso = dateIso,
                    completedAtMs = System.currentTimeMillis()
                )
            )
            true
        }
    }

    suspend fun deleteHabit(habitId: Long) {
        dao.deleteHabit(habitId)
    }

    suspend fun clearAll() {
        dao.clearAllCheckins()
        dao.clearAllHabits()
    }

    companion object {
        fun currentIsoDate(nowMs: Long = System.currentTimeMillis()): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            return sdf.format(java.util.Date(nowMs))
        }

        fun previousIsoDate(dateIso: String, daysBack: Int = 1): String? {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            val parsed = runCatching { sdf.parse(dateIso) }.getOrNull() ?: return null
            val cal = Calendar.getInstance(Locale.US).apply {
                time = parsed
                add(Calendar.DAY_OF_YEAR, -daysBack)
            }
            return sdf.format(cal.time)
        }

        fun calculateCurrentStreak(completedDatesIso: Set<String>, todayIso: String = currentIsoDate()): Int {
            if (completedDatesIso.isEmpty()) return 0
            // Active streak counts backwards from today if done today, or yesterday if not logged yet today.
            val startDay = when {
                completedDatesIso.contains(todayIso) -> todayIso
                else -> {
                    val yesterday = previousIsoDate(todayIso, 1) ?: return 0
                    if (completedDatesIso.contains(yesterday)) yesterday else return 0
                }
            }
            var streak = 0
            var cursor: String? = startDay
            while (cursor != null && completedDatesIso.contains(cursor)) {
                streak++
                cursor = previousIsoDate(cursor, 1)
            }
            return streak
        }

        fun calculateLongestStreak(completedDatesIso: Set<String>): Int {
            if (completedDatesIso.isEmpty()) return 0
            val sorted = completedDatesIso.sorted()
            var best = 0
            var run = 0
            var prev: String? = null
            for (day in sorted) {
                run = if (prev != null && previousIsoDate(day, 1) == prev) {
                    run + 1
                } else {
                    1
                }
                if (run > best) best = run
                prev = day
            }
            return best
        }

        fun countLast7Days(completedDatesIso: Set<String>, todayIso: String = currentIsoDate()): Int {
            var count = 0
            for (offset in 0..6) {
                val day = previousIsoDate(todayIso, offset) ?: continue
                if (completedDatesIso.contains(day)) count++
            }
            return count
        }
    }
}
