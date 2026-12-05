package com.hencalo.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutPlanParserTest {

    @Test
    fun parsesFencedJsonAndClampsBounds() {
        val raw = """
            ```json
            {
              "title": "Full Body Fat Burn",
              "summary": "Buổi tập đốt mỡ toàn thân không cần dụng cụ",
              "activity_type": "HIIT",
              "estimated_minutes": 300,
              "coach_tip": "Khởi động kỹ khớp vai và gối 5 phút.",
              "exercises": [
                {
                  "name": "Bodyweight Squat",
                  "sets": 15,
                  "reps_or_duration": "15 reps",
                  "rest_seconds": 5,
                  "muscle_group": "Legs",
                  "note": "Giữ lưng thẳng"
                }
              ]
            }
            ```
        """.trimIndent()

        val result = WorkoutPlanParser.parse(raw)
        assertTrue(result.isSuccess)
        val plan = result.getOrThrow()
        assertEquals("Full Body Fat Burn", plan.title)
        assertEquals(180, plan.estimatedMinutes)
        assertEquals(1, plan.exercises.size)
        assertEquals(10, plan.exercises.first().sets)
        assertEquals(15, plan.exercises.first().restSeconds)
    }

    @Test
    fun rejectsPlanWithNoExercises() {
        val raw = """{"title": "Empty", "exercises": []}"""
        val result = WorkoutPlanParser.parse(raw)
        assertTrue(result.isFailure)
    }
}
