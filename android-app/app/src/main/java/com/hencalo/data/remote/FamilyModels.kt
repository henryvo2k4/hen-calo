package com.hencalo.data.remote

import kotlin.random.Random

data class FamilyMember(
    val uid: String,
    val name: String,
    val email: String? = null,
    val weightKg: Double = 65.0,
    val role: String = "MEMBER", // OWNER | MEMBER
    val joinedAtMs: Long = 0L,
)

data class FamilyGroupState(
    val familyId: String? = null,
    val familyName: String? = null,
    val createdByUid: String? = null,
    val currentUid: String? = null,
    val members: List<FamilyMember> = emptyList(),
    val isLoading: Boolean = false,
    val isSyncing: Boolean = false,
    val lastSyncedMs: Long? = null,
) {
    val isInFamily: Boolean get() = !familyId.isNullOrBlank()

    val otherMembers: List<FamilyMember>
        get() = members.filter { it.uid != currentUid }

    val isCurrentUserOwner: Boolean
        get() = !currentUid.isNullOrBlank() && currentUid == createdByUid
}

data class SharedMealItemPayload(
    val name: String,
    val portionDescription: String,
    val grams: Int,
    val calories: Int,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double,
)

data class SharedFamilyEvent(
    val eventId: String,
    val familyId: String,
    val eventType: String, // MEAL | ACTIVITY
    val senderUid: String,
    val senderName: String,
    val targetUids: List<String>,
    val dateKey: String,
    val createdAtMs: Long,
    val title: String,
    // Meal fields
    val mealSlot: String? = null,
    val totalCalories: Int? = null,
    val proteinG: Double? = null,
    val carbsG: Double? = null,
    val fatG: Double? = null,
    val fiberG: Double? = null,
    val source: String? = null,
    val coachNote: String? = null,
    val photoRemoteUrl: String? = null,
    val photoThumbBase64: String? = null,
    val items: List<SharedMealItemPayload> = emptyList(),
    // Activity fields
    val activityType: String? = null,
    val durationMinutes: Int? = null,
    val caloriesBurned: Int? = null,
    val distanceKm: Double? = null,
)

object FamilyInviteCodeHelper {
    // Excludes visually ambiguous characters (0, O, 1, I, L)
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val CODE_LENGTH = 6

    fun generate(random: Random = Random.Default): String =
        buildString(CODE_LENGTH) {
            repeat(CODE_LENGTH) {
                append(ALPHABET[random.nextInt(ALPHABET.length)])
            }
        }

    fun normalize(raw: String): String =
        raw.trim().uppercase().filter { it.isLetterOrDigit() }

    fun isValidFormat(raw: String): Boolean {
        val norm = normalize(raw)
        return norm.length in 4..12 && norm.all { it.isLetterOrDigit() }
    }
}
