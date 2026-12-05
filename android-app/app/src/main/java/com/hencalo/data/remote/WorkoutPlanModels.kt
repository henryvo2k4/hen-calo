package com.hencalo.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class AiWorkoutPlan(
    val title: String,
    val summary: String = "",
    @SerialName("activity_type")
    val activityType: String = "WEIGHT_TRAINING",
    @SerialName("estimated_minutes")
    val estimatedMinutes: Int = 30,
    @SerialName("coach_tip")
    val coachTip: String = "",
    val exercises: List<WorkoutExercise> = emptyList(),
)

@Serializable
data class WorkoutExercise(
    val name: String,
    val sets: Int = 3,
    @SerialName("reps_or_duration")
    val repsOrDuration: String = "12 reps",
    @SerialName("rest_seconds")
    val restSeconds: Int = 45,
    @SerialName("muscle_group")
    val muscleGroup: String = "",
    val note: String = "",
)

object WorkoutPlanParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parse(rawResponse: String): Result<AiWorkoutPlan> = runCatching {
        val cleaned = extractJsonObject(rawResponse)
        val plan = json.decodeFromString<AiWorkoutPlan>(cleaned)
        require(plan.exercises.isNotEmpty()) { "AI chưa trả về bài tập cụ thể. Hãy thử lại." }
        plan.copy(
            estimatedMinutes = plan.estimatedMinutes.coerceIn(5, 180),
            exercises = plan.exercises.map { ex ->
                ex.copy(
                    sets = ex.sets.coerceIn(1, 10),
                    restSeconds = ex.restSeconds.coerceIn(15, 240),
                )
            },
        )
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1)
        }
        return trimmed
    }
}
