package com.hencalo.data.remote

import android.net.Uri
import android.os.Bundle
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.Firebase
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.analytics
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestore
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage
import com.hencalo.data.local.ActivityLogEntity
import com.hencalo.data.local.AiUserMemoryEntity
import com.hencalo.data.local.FoodMemoryEntity
import com.hencalo.data.local.MealEntryEntity
import com.hencalo.data.local.MealItemEntity
import com.hencalo.data.local.UserProfileEntity
import com.hencalo.data.local.WeightLogEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class CloudAccountState(
    val uid: String? = null,
    val email: String? = null,
    val isAnonymous: Boolean = true,
    val lastSyncMs: Long? = null,
    val isSyncing: Boolean = false,
)

data class CloudBackupSnapshot(
    val profile: UserProfileEntity?,
    val meals: List<MealEntryEntity>,
    val weights: List<WeightLogEntity>,
    val activities: List<ActivityLogEntity>,
    val aiMemory: AiUserMemoryEntity?,
    val foodMemories: List<FoodMemoryEntity>,
    val linkedFamilyId: String? = null,
)

class FirebaseSyncManager {

    private val auth: FirebaseAuth by lazy { Firebase.auth }
    private val firestore: FirebaseFirestore by lazy { Firebase.firestore }
    private val storage: FirebaseStorage by lazy { Firebase.storage }
    private val analytics: FirebaseAnalytics by lazy { Firebase.analytics }

    private val _accountState = MutableStateFlow(CloudAccountState())
    val accountState: StateFlow<CloudAccountState> = _accountState.asStateFlow()

    private val _familyState = MutableStateFlow(FamilyGroupState())
    val familyState: StateFlow<FamilyGroupState> = _familyState.asStateFlow()

    private var familyDocListener: ListenerRegistration? = null
    private var familyMembersListener: ListenerRegistration? = null
    private var familyEventsListener: ListenerRegistration? = null
    private var listeningFamilyId: String? = null
    private var onIncomingFamilyEvents: ((List<SharedFamilyEvent>) -> Unit)? = null

    init {
        refreshAccountState()
    }

    fun setIncomingFamilyEventsHandler(handler: (List<SharedFamilyEvent>) -> Unit) {
        onIncomingFamilyEvents = handler
    }

    fun refreshAccountState() {
        val user = auth.currentUser
        _accountState.value = _accountState.value.copy(
            uid = user?.uid,
            email = user?.email,
            isAnonymous = user?.isAnonymous ?: true,
        )
        _familyState.value = _familyState.value.copy(currentUid = user?.uid)
    }

    suspend fun ensureSignedIn(): String? {
        auth.currentUser?.let {
            refreshAccountState()
            return it.uid
        }
        return runCatching {
            val res = auth.signInAnonymously().awaitResult()
            refreshAccountState()
            res.user?.uid
        }.onFailure { err ->
            Log.w(TAG, "Anonymous sign-in skipped (offline or unavailable): ${err.message}")
        }.getOrNull()
    }

    suspend fun linkOrCreateEmailAccount(email: String, password: String): Result<String> {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.length < 6) {
            return Result.failure(IllegalArgumentException("Email không hợp lệ hoặc mật khẩu phải từ 6 ký tự trở lên."))
        }
        return runCatching {
            val current = auth.currentUser
            if (current != null && current.isAnonymous) {
                val credential = EmailAuthProvider.getCredential(cleanEmail, password)
                current.linkWithCredential(credential).awaitResult()
            } else {
                auth.createUserWithEmailAndPassword(cleanEmail, password).awaitResult()
            }
            refreshAccountState()
            auth.currentUser?.uid ?: throw IllegalStateException("Không lấy được UID sau khi đăng ký.")
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<String> {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.length < 6) {
            return Result.failure(IllegalArgumentException("Vui lòng nhập email và mật khẩu (>= 6 ký tự)."))
        }
        return runCatching {
            detachFamilyListeners()
            auth.signInWithEmailAndPassword(cleanEmail, password).awaitResult()
            refreshAccountState()
            auth.currentUser?.uid ?: throw IllegalStateException("Đăng nhập thành công nhưng thiếu UID.")
        }
    }

    suspend fun signOutToGuest(): Result<Unit> = runCatching {
        detachFamilyListeners()
        _familyState.value = FamilyGroupState()
        auth.signOut()
        ensureSignedIn()
    }

    // ==================== USER PRIVATE DATA SYNC ====================

    suspend fun syncProfile(profile: UserProfileEntity) {
        val uid = ensureSignedIn() ?: return
        runCatching {
            val data = hashMapOf<String, Any?>(
                "uid" to uid,
                "name" to profile.name,
                "age" to profile.age,
                "gender" to profile.gender,
                "heightCm" to profile.heightCm,
                "weightKg" to profile.weightKg,
                "targetWeightKg" to profile.targetWeightKg,
                "bodyFatPercent" to profile.bodyFatPercent,
                "activityLevel" to profile.activityLevel,
                "goal" to profile.goal,
                "bmr" to profile.bmr,
                "tdee" to profile.tdee,
                "targetCalories" to profile.targetCalories,
                "proteinGrams" to profile.proteinGrams,
                "carbsGrams" to profile.carbsGrams,
                "fatGrams" to profile.fatGrams,
                "fiberGrams" to profile.fiberGrams,
                "waterMl" to profile.waterMl,
                "expectedWeeklyChangeKg" to profile.expectedWeeklyChangeKg,
                "bmi" to profile.bmi,
                "bmiCategory" to profile.bmiCategory,
                "updatedAtMs" to profile.updatedAtMs,
            )
            firestore.collection("users").document(uid)
                .collection("profile").document("main")
                .set(data, SetOptions.merge())
                .awaitResult()
            markSynced()
        }.onFailure { Log.w(TAG, "syncProfile failed: ${it.message}") }
    }

    suspend fun syncMeal(meal: MealEntryEntity) {
        val uid = ensureSignedIn() ?: return
        runCatching {
            val docId = "${meal.dateKey}_${meal.createdAtMs}"
            val data = hashMapOf<String, Any?>(
                "uid" to uid,
                "dateKey" to meal.dateKey,
                "mealSlot" to meal.mealSlot,
                "title" to meal.title,
                "totalCalories" to meal.totalCalories,
                "proteinG" to meal.proteinG,
                "carbsG" to meal.carbsG,
                "fatG" to meal.fatG,
                "fiberG" to meal.fiberG,
                "source" to meal.source,
                "coachNote" to meal.coachNote,
                "photoRemoteUrl" to meal.photoRemoteUrl,
                "sharedByName" to meal.sharedByName,
                "createdAtMs" to meal.createdAtMs,
            )
            firestore.collection("users").document(uid)
                .collection("meals").document(docId)
                .set(data, SetOptions.merge())
                .awaitResult()
            markSynced()
        }.onFailure { Log.w(TAG, "syncMeal failed: ${it.message}") }
    }

    suspend fun uploadMealPhoto(localFile: File, dateKey: String, createdAtMs: Long): String? {
        if (!localFile.exists()) return null
        val uid = ensureSignedIn() ?: return null
        return runCatching {
            val ref = storage.reference
                .child("users/$uid/meal_photos/${dateKey}_$createdAtMs.jpg")
            ref.putFile(Uri.fromFile(localFile)).awaitResult()
            val url = ref.downloadUrl.awaitResult().toString()
            markSynced()
            url
        }.onFailure { err ->
            Log.w(TAG, "uploadMealPhoto skipped/failed (Storage may not be enabled yet): ${err.message}")
        }.getOrNull()
    }

    suspend fun uploadFamilyMealPhoto(
        familyId: String,
        localFile: File,
        dateKey: String,
        createdAtMs: Long,
    ): String? {
        if (!localFile.exists()) return null
        ensureSignedIn() ?: return null
        return runCatching {
            val ref = storage.reference
                .child("families/$familyId/meal_photos/${dateKey}_$createdAtMs.jpg")
            ref.putFile(Uri.fromFile(localFile)).awaitResult()
            ref.downloadUrl.awaitResult().toString()
        }.onFailure { err ->
            Log.w(TAG, "uploadFamilyMealPhoto skipped/failed: ${err.message}")
        }.getOrNull()
    }

    suspend fun downloadMealPhoto(remoteUrl: String, destFile: File): Boolean {
        if (remoteUrl.isBlank()) return false
        return runCatching {
            destFile.parentFile?.mkdirs()
            val ref = storage.getReferenceFromUrl(remoteUrl)
            ref.getFile(destFile).awaitResult()
            destFile.exists() && destFile.length() > 0L
        }.onFailure { err ->
            Log.w(TAG, "downloadMealPhoto failed: ${err.message}")
        }.getOrDefault(false)
    }

    suspend fun deleteMeal(dateKey: String, createdAtMs: Long) {
        val uid = ensureSignedIn() ?: return
        runCatching {
            firestore.collection("users").document(uid)
                .collection("meals").document("${dateKey}_$createdAtMs")
                .delete()
                .awaitResult()
            runCatching {
                storage.reference
                    .child("users/$uid/meal_photos/${dateKey}_$createdAtMs.jpg")
                    .delete()
                    .awaitResult()
            }
            markSynced()
        }.onFailure { Log.w(TAG, "deleteMeal failed: ${it.message}") }
    }

    suspend fun syncWeight(weight: WeightLogEntity) {
        val uid = ensureSignedIn() ?: return
        runCatching {
            val docId = "${weight.dateKey}_${weight.createdAtMs}"
            val data = hashMapOf<String, Any?>(
                "uid" to uid,
                "dateKey" to weight.dateKey,
                "weightKg" to weight.weightKg,
                "createdAtMs" to weight.createdAtMs,
            )
            firestore.collection("users").document(uid)
                .collection("weights").document(docId)
                .set(data, SetOptions.merge())
                .awaitResult()
            markSynced()
        }.onFailure { Log.w(TAG, "syncWeight failed: ${it.message}") }
    }

    suspend fun syncActivity(activity: ActivityLogEntity) {
        val uid = ensureSignedIn() ?: return
        runCatching {
            val docId = "${activity.dateKey}_${activity.createdAtMs}"
            val data = hashMapOf<String, Any?>(
                "uid" to uid,
                "dateKey" to activity.dateKey,
                "activityType" to activity.activityType,
                "title" to activity.title,
                "durationMinutes" to activity.durationMinutes,
                "caloriesBurned" to activity.caloriesBurned,
                "distanceKm" to activity.distanceKm,
                "sharedByName" to activity.sharedByName,
                "createdAtMs" to activity.createdAtMs,
            )
            firestore.collection("users").document(uid)
                .collection("activities").document(docId)
                .set(data, SetOptions.merge())
                .awaitResult()
            markSynced()
        }.onFailure { Log.w(TAG, "syncActivity failed: ${it.message}") }
    }

    suspend fun deleteActivity(dateKey: String, createdAtMs: Long) {
        val uid = ensureSignedIn() ?: return
        runCatching {
            firestore.collection("users").document(uid)
                .collection("activities").document("${dateKey}_$createdAtMs")
                .delete()
                .awaitResult()
            markSynced()
        }.onFailure { Log.w(TAG, "deleteActivity failed: ${it.message}") }
    }

    suspend fun syncAiUserMemory(mem: AiUserMemoryEntity) {
        val uid = ensureSignedIn() ?: return
        runCatching {
            val data = hashMapOf<String, Any?>(
                "uid" to uid,
                "dietaryNotes" to mem.dietaryNotes,
                "learnedSummary" to mem.learnedSummary,
                "scanBiasRatio" to mem.scanBiasRatio,
                "scanFeedbackCount" to mem.scanFeedbackCount,
                "updatedAtMs" to mem.updatedAtMs,
            )
            firestore.collection("users").document(uid)
                .collection("ai_memory").document("main")
                .set(data, SetOptions.merge())
                .awaitResult()
            markSynced()
        }.onFailure { Log.w(TAG, "syncAiUserMemory failed: ${it.message}") }
    }

    suspend fun syncFoodMemory(food: FoodMemoryEntity) {
        val uid = ensureSignedIn() ?: return
        runCatching {
            val safeKey = food.normalizedName.replace("/", "_").take(100)
            val data = hashMapOf<String, Any?>(
                "uid" to uid,
                "normalizedName" to food.normalizedName,
                "displayName" to food.displayName,
                "preferredGrams" to food.preferredGrams,
                "preferredCalories" to food.preferredCalories,
                "preferredProteinG" to food.preferredProteinG,
                "preferredCarbsG" to food.preferredCarbsG,
                "preferredFatG" to food.preferredFatG,
                "avgMultiplier" to food.avgMultiplier,
                "frequencyCount" to food.frequencyCount,
                "lastEatenMs" to food.lastEatenMs,
            )
            firestore.collection("users").document(uid)
                .collection("food_memories").document(safeKey)
                .set(data, SetOptions.merge())
                .awaitResult()
            markSynced()
        }.onFailure { Log.w(TAG, "syncFoodMemory failed: ${it.message}") }
    }

    // ==================== FAMILY GROUP & SHARED SYNC ====================

    suspend fun loadLinkedFamilyId(): String? {
        val uid = ensureSignedIn() ?: return null
        return runCatching {
            val snap = firestore.collection("users").document(uid)
                .collection("family_link").document("main")
                .get()
                .awaitResult()
            snap.getString("familyId")?.trim()?.uppercase()?.ifBlank { null }
        }.onFailure { err ->
            Log.w(TAG, "loadLinkedFamilyId failed: ${err.message}")
        }.getOrNull()
    }

    suspend fun createFamily(
        familyName: String,
        memberName: String,
        weightKg: Double,
    ): Result<String> {
        val cleanName = familyName.trim().take(60)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Vui lòng nhập tên nhóm gia đình."))
        }
        val uid = ensureSignedIn()
            ?: return Result.failure(IllegalStateException("Chưa kết nối được tới Firebase Auth."))
        return runCatching {
            _familyState.value = _familyState.value.copy(isLoading = true)
            try {
                // Generate an unused 6-char invite code
                var code = FamilyInviteCodeHelper.generate()
                repeat(5) {
                    val exists = firestore.collection("families").document(code).get().awaitResult().exists()
                    if (!exists) return@repeat
                    code = FamilyInviteCodeHelper.generate()
                }
                val now = System.currentTimeMillis()
                val familyData = hashMapOf(
                    "familyId" to code,
                    "name" to cleanName,
                    "createdByUid" to uid,
                    "memberUids" to listOf(uid),
                    "createdAtMs" to now,
                    "updatedAtMs" to now,
                )
                firestore.collection("families").document(code)
                    .set(familyData)
                    .awaitResult()

                val safeMemberName = memberName.trim().ifBlank { "Thành viên" }.take(60)
                val memberData = hashMapOf<String, Any?>(
                    "uid" to uid,
                    "name" to safeMemberName,
                    "email" to auth.currentUser?.email,
                    "weightKg" to weightKg.coerceIn(25.0, 300.0),
                    "role" to "OWNER",
                    "joinedAtMs" to now,
                    "updatedAtMs" to now,
                )
                firestore.collection("families").document(code)
                    .collection("members").document(uid)
                    .set(memberData)
                    .awaitResult()

                saveFamilyLinkDoc(uid, code, now)
                attachFamilyListeners(code)
                code
            } finally {
                _familyState.value = _familyState.value.copy(isLoading = false)
            }
        }
    }

    suspend fun joinFamily(
        inviteCodeRaw: String,
        memberName: String,
        weightKg: Double,
    ): Result<String> {
        val code = FamilyInviteCodeHelper.normalize(inviteCodeRaw)
        if (!FamilyInviteCodeHelper.isValidFormat(code)) {
            return Result.failure(IllegalArgumentException("Mã mời gia đình không hợp lệ (cần 6 ký tự)."))
        }
        val uid = ensureSignedIn()
            ?: return Result.failure(IllegalStateException("Chưa kết nối được tới Firebase Auth."))
        return runCatching {
            _familyState.value = _familyState.value.copy(isLoading = true)
            try {
                val familyRef = firestore.collection("families").document(code)
                val snap = familyRef.get().awaitResult()
                if (!snap.exists()) {
                    throw IllegalArgumentException("Không tìm thấy gia đình với mã '$code'. Hãy kiểm tra lại mã mời.")
                }
                @Suppress("UNCHECKED_CAST")
                val currentMembers = (snap.get("memberUids") as? List<String>).orEmpty()
                if (uid !in currentMembers && currentMembers.size >= 12) {
                    throw IllegalStateException("Nhóm gia đình đã đạt tối đa 12 thành viên.")
                }
                val now = System.currentTimeMillis()
                if (uid !in currentMembers) {
                    val updatedUids = (currentMembers + uid).distinct()
                    familyRef.update(
                        mapOf(
                            "memberUids" to updatedUids,
                            "updatedAtMs" to now,
                        )
                    ).awaitResult()
                }
                val isOwner = snap.getString("createdByUid") == uid
                val safeMemberName = memberName.trim().ifBlank { "Thành viên" }.take(60)
                val memberData = hashMapOf<String, Any?>(
                    "uid" to uid,
                    "name" to safeMemberName,
                    "email" to auth.currentUser?.email,
                    "weightKg" to weightKg.coerceIn(25.0, 300.0),
                    "role" to if (isOwner) "OWNER" else "MEMBER",
                    "joinedAtMs" to now,
                    "updatedAtMs" to now,
                )
                familyRef.collection("members").document(uid)
                    .set(memberData, SetOptions.merge())
                    .awaitResult()

                saveFamilyLinkDoc(uid, code, now)
                attachFamilyListeners(code)
                snap.getString("name") ?: code
            } finally {
                _familyState.value = _familyState.value.copy(isLoading = false)
            }
        }
    }

    suspend fun updateMyFamilyMemberProfile(name: String, weightKg: Double) {
        val familyId = _familyState.value.familyId ?: return
        val uid = ensureSignedIn() ?: return
        runCatching {
            val now = System.currentTimeMillis()
            val memberRef = firestore.collection("families").document(familyId)
                .collection("members").document(uid)
            val existing = memberRef.get().awaitResult()
            val role = existing.getString("role") ?: if (_familyState.value.isCurrentUserOwner) "OWNER" else "MEMBER"
            val joinedAt = existing.getLong("joinedAtMs") ?: now
            val data = hashMapOf<String, Any?>(
                "uid" to uid,
                "name" to name.trim().ifBlank { "Thành viên" }.take(60),
                "email" to auth.currentUser?.email,
                "weightKg" to weightKg.coerceIn(25.0, 300.0),
                "role" to role,
                "joinedAtMs" to joinedAt,
                "updatedAtMs" to now,
            )
            memberRef.set(data, SetOptions.merge()).awaitResult()
        }.onFailure { Log.w(TAG, "updateMyFamilyMemberProfile failed: ${it.message}") }
    }

    suspend fun leaveFamily(): Result<Unit> {
        val familyId = _familyState.value.familyId ?: return Result.success(Unit)
        val uid = ensureSignedIn()
            ?: return Result.failure(IllegalStateException("Chưa kết nối được tới Firebase Auth."))
        return runCatching {
            _familyState.value = _familyState.value.copy(isLoading = true)
            try {
                val familyRef = firestore.collection("families").document(familyId)
                val snap = familyRef.get().awaitResult()
                runCatching {
                    familyRef.collection("members").document(uid).delete().awaitResult()
                }
                if (snap.exists()) {
                    @Suppress("UNCHECKED_CAST")
                    val currentMembers = (snap.get("memberUids") as? List<String>).orEmpty()
                    val remaining = currentMembers.filterNot { it == uid }
                    if (remaining.isEmpty()) {
                        runCatching { familyRef.delete().awaitResult() }
                    } else {
                        runCatching {
                            familyRef.update(
                                mapOf(
                                    "memberUids" to FieldValue.arrayRemove(uid),
                                    "updatedAtMs" to System.currentTimeMillis(),
                                )
                            ).awaitResult()
                        }
                    }
                }
                runCatching {
                    firestore.collection("users").document(uid)
                        .collection("family_link").document("main")
                        .delete()
                        .awaitResult()
                }
                detachFamilyListeners()
                _familyState.value = FamilyGroupState(currentUid = uid)
            } finally {
                _familyState.value = _familyState.value.copy(isLoading = false)
            }
        }
    }

    fun attachFamilyListeners(familyId: String) {
        val cleanId = familyId.trim().uppercase()
        val uid = auth.currentUser?.uid ?: return
        if (cleanId.isBlank()) return
        if (listeningFamilyId == cleanId && familyDocListener != null) {
            _familyState.value = _familyState.value.copy(currentUid = uid)
            return
        }
        detachFamilyListeners()
        listeningFamilyId = cleanId
        _familyState.value = _familyState.value.copy(
            familyId = cleanId,
            currentUid = uid,
        )

        val familyRef = firestore.collection("families").document(cleanId)

        familyDocListener = familyRef.addSnapshotListener { snap, err ->
            if (err != null) {
                Log.w(TAG, "familyDocListener error: ${err.message}")
                return@addSnapshotListener
            }
            if (snap == null || !snap.exists()) {
                _familyState.value = FamilyGroupState(currentUid = uid)
                return@addSnapshotListener
            }
            _familyState.value = _familyState.value.copy(
                familyId = cleanId,
                familyName = snap.getString("name") ?: cleanId,
                createdByUid = snap.getString("createdByUid"),
                currentUid = uid,
                lastSyncedMs = System.currentTimeMillis(),
            )
        }

        familyMembersListener = familyRef.collection("members")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "familyMembersListener error: ${err.message}")
                    return@addSnapshotListener
                }
                val parsed = snap?.documents.orEmpty().mapNotNull { doc ->
                    val memberUid = doc.getString("uid") ?: return@mapNotNull null
                    FamilyMember(
                        uid = memberUid,
                        name = doc.getString("name") ?: "Thành viên",
                        email = doc.getString("email"),
                        weightKg = doc.getDouble("weightKg") ?: 65.0,
                        role = doc.getString("role") ?: "MEMBER",
                        joinedAtMs = doc.getLong("joinedAtMs") ?: 0L,
                    )
                }.sortedWith(
                    compareByDescending<FamilyMember> { it.uid == uid }
                        .thenByDescending { it.role == "OWNER" }
                        .thenBy { it.joinedAtMs }
                )
                _familyState.value = _familyState.value.copy(
                    members = parsed,
                    currentUid = uid,
                    lastSyncedMs = System.currentTimeMillis(),
                )
            }

        familyEventsListener = familyRef.collection("shared_events")
            .whereArrayContains("targetUids", uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "familyEventsListener error: ${err.message}")
                    return@addSnapshotListener
                }
                val events = snap?.documents.orEmpty().mapNotNull { parseSharedEvent(it) }
                if (events.isNotEmpty()) {
                    _familyState.value = _familyState.value.copy(lastSyncedMs = System.currentTimeMillis())
                    onIncomingFamilyEvents?.invoke(events)
                }
            }
    }

    fun detachFamilyListeners() {
        familyDocListener?.remove()
        familyMembersListener?.remove()
        familyEventsListener?.remove()
        familyDocListener = null
        familyMembersListener = null
        familyEventsListener = null
        listeningFamilyId = null
    }

    suspend fun publishSharedMealEvent(
        targetUids: List<String>,
        senderName: String,
        meal: MealEntryEntity,
        items: List<MealItemEntity>,
        familyPhotoRemoteUrl: String?,
        photoThumbBase64: String?,
    ): Result<Int> {
        val familyId = _familyState.value.familyId
            ?: return Result.failure(IllegalStateException("Bạn chưa tham gia nhóm gia đình."))
        val uid = ensureSignedIn()
            ?: return Result.failure(IllegalStateException("Chưa kết nối được tới Firebase Auth."))
        val cleanTargets = targetUids.filter { it.isNotBlank() && it != uid }.distinct()
        if (cleanTargets.isEmpty()) return Result.success(0)

        return runCatching {
            val eventId = "meal_${meal.dateKey}_${meal.createdAtMs}_${UUID.randomUUID().toString().take(6)}"
            val itemMaps = items.take(30).map { item ->
                hashMapOf(
                    "name" to item.name,
                    "portionDescription" to item.portionDescription,
                    "grams" to item.grams,
                    "calories" to item.calories,
                    "proteinG" to item.proteinG,
                    "carbsG" to item.carbsG,
                    "fatG" to item.fatG,
                    "fiberG" to item.fiberG,
                )
            }
            val payload = hashMapOf<String, Any?>(
                "eventId" to eventId,
                "familyId" to familyId,
                "eventType" to "MEAL",
                "senderUid" to uid,
                "senderName" to senderName.trim().ifBlank { "Gia đình" }.take(60),
                "targetUids" to cleanTargets,
                "dateKey" to meal.dateKey,
                "createdAtMs" to meal.createdAtMs,
                "mealSlot" to meal.mealSlot,
                "title" to meal.title.take(150),
                "totalCalories" to meal.totalCalories,
                "proteinG" to meal.proteinG,
                "carbsG" to meal.carbsG,
                "fatG" to meal.fatG,
                "fiberG" to meal.fiberG,
                "source" to meal.source,
                "coachNote" to meal.coachNote?.take(600),
                "photoRemoteUrl" to familyPhotoRemoteUrl,
                "photoThumbBase64" to photoThumbBase64,
                "items" to itemMaps,
            )
            firestore.collection("families").document(familyId)
                .collection("shared_events").document(eventId)
                .set(payload)
                .awaitResult()
            _familyState.value = _familyState.value.copy(lastSyncedMs = System.currentTimeMillis())
            cleanTargets.size
        }
    }

    suspend fun publishSharedActivityEvent(
        targetUids: List<String>,
        senderName: String,
        activity: ActivityLogEntity,
    ): Result<Int> {
        val familyId = _familyState.value.familyId
            ?: return Result.failure(IllegalStateException("Bạn chưa tham gia nhóm gia đình."))
        val uid = ensureSignedIn()
            ?: return Result.failure(IllegalStateException("Chưa kết nối được tới Firebase Auth."))
        val cleanTargets = targetUids.filter { it.isNotBlank() && it != uid }.distinct()
        if (cleanTargets.isEmpty()) return Result.success(0)

        return runCatching {
            val eventId = "act_${activity.dateKey}_${activity.createdAtMs}_${UUID.randomUUID().toString().take(6)}"
            val payload = hashMapOf<String, Any?>(
                "eventId" to eventId,
                "familyId" to familyId,
                "eventType" to "ACTIVITY",
                "senderUid" to uid,
                "senderName" to senderName.trim().ifBlank { "Gia đình" }.take(60),
                "targetUids" to cleanTargets,
                "dateKey" to activity.dateKey,
                "createdAtMs" to activity.createdAtMs,
                "title" to activity.title.take(150),
                "activityType" to activity.activityType,
                "durationMinutes" to activity.durationMinutes,
                "caloriesBurned" to activity.caloriesBurned,
                "distanceKm" to activity.distanceKm,
            )
            firestore.collection("families").document(familyId)
                .collection("shared_events").document(eventId)
                .set(payload)
                .awaitResult()
            _familyState.value = _familyState.value.copy(lastSyncedMs = System.currentTimeMillis())
            cleanTargets.size
        }
    }

    suspend fun pullPendingFamilyEventsOnce(): Result<List<SharedFamilyEvent>> {
        val familyId = _familyState.value.familyId
            ?: return Result.failure(IllegalStateException("Chưa tham gia nhóm gia đình."))
        val uid = ensureSignedIn()
            ?: return Result.failure(IllegalStateException("Chưa kết nối được tới Firebase Auth."))
        return runCatching {
            _familyState.value = _familyState.value.copy(isSyncing = true)
            try {
                val snap = firestore.collection("families").document(familyId)
                    .collection("shared_events")
                    .whereArrayContains("targetUids", uid)
                    .get()
                    .awaitResult()
                _familyState.value = _familyState.value.copy(lastSyncedMs = System.currentTimeMillis())
                snap.documents.mapNotNull { parseSharedEvent(it) }
            } finally {
                _familyState.value = _familyState.value.copy(isSyncing = false)
            }
        }
    }

    private suspend fun saveFamilyLinkDoc(uid: String, familyId: String, now: Long) {
        val data = hashMapOf(
            "uid" to uid,
            "familyId" to familyId,
            "updatedAtMs" to now,
        )
        firestore.collection("users").document(uid)
            .collection("family_link").document("main")
            .set(data, SetOptions.merge())
            .awaitResult()
    }

    private fun parseSharedEvent(doc: DocumentSnapshot): SharedFamilyEvent? {
        val eventId = doc.getString("eventId") ?: doc.id
        val familyId = doc.getString("familyId") ?: return null
        val eventType = doc.getString("eventType") ?: return null
        val senderUid = doc.getString("senderUid") ?: return null
        val senderName = doc.getString("senderName") ?: "Gia đình"
        @Suppress("UNCHECKED_CAST")
        val targetUids = (doc.get("targetUids") as? List<String>).orEmpty()
        val dateKey = doc.getString("dateKey") ?: return null
        val createdAtMs = doc.getLong("createdAtMs") ?: return null
        val title = doc.getString("title") ?: return null

        @Suppress("UNCHECKED_CAST")
        val rawItems = (doc.get("items") as? List<Map<String, Any?>>).orEmpty()
        val items = rawItems.mapNotNull { m ->
            val name = m["name"] as? String ?: return@mapNotNull null
            SharedMealItemPayload(
                name = name,
                portionDescription = (m["portionDescription"] as? String).orEmpty(),
                grams = (m["grams"] as? Number)?.toInt() ?: 0,
                calories = (m["calories"] as? Number)?.toInt() ?: 0,
                proteinG = (m["proteinG"] as? Number)?.toDouble() ?: 0.0,
                carbsG = (m["carbsG"] as? Number)?.toDouble() ?: 0.0,
                fatG = (m["fatG"] as? Number)?.toDouble() ?: 0.0,
                fiberG = (m["fiberG"] as? Number)?.toDouble() ?: 0.0,
            )
        }

        return SharedFamilyEvent(
            eventId = eventId,
            familyId = familyId,
            eventType = eventType,
            senderUid = senderUid,
            senderName = senderName,
            targetUids = targetUids,
            dateKey = dateKey,
            createdAtMs = createdAtMs,
            title = title,
            mealSlot = doc.getString("mealSlot"),
            totalCalories = doc.getLong("totalCalories")?.toInt(),
            proteinG = doc.getDouble("proteinG"),
            carbsG = doc.getDouble("carbsG"),
            fatG = doc.getDouble("fatG"),
            fiberG = doc.getDouble("fiberG"),
            source = doc.getString("source"),
            coachNote = doc.getString("coachNote"),
            photoRemoteUrl = doc.getString("photoRemoteUrl"),
            photoThumbBase64 = doc.getString("photoThumbBase64"),
            items = items,
            activityType = doc.getString("activityType"),
            durationMinutes = doc.getLong("durationMinutes")?.toInt(),
            caloriesBurned = doc.getLong("caloriesBurned")?.toInt(),
            distanceKm = doc.getDouble("distanceKm"),
        )
    }

    // ==================== CLOUD BACKUP RESTORE ====================

    suspend fun pullBackupFromCloud(): Result<CloudBackupSnapshot> = runCatching {
        _accountState.value = _accountState.value.copy(isSyncing = true)
        try {
            val uid = ensureSignedIn()
                ?: throw IllegalStateException("Chưa kết nối được tới Firebase Auth.")
            val userDoc = firestore.collection("users").document(uid)

            val profileSnap = userDoc.collection("profile").document("main").get().awaitResult()
            val profile = if (profileSnap.exists()) {
                UserProfileEntity(
                    id = 1,
                    name = profileSnap.getString("name") ?: "Bạn",
                    age = (profileSnap.getLong("age") ?: 25L).toInt(),
                    gender = profileSnap.getString("gender") ?: "MALE",
                    heightCm = profileSnap.getDouble("heightCm") ?: 170.0,
                    weightKg = profileSnap.getDouble("weightKg") ?: 65.0,
                    targetWeightKg = profileSnap.getDouble("targetWeightKg") ?: 62.0,
                    bodyFatPercent = profileSnap.getDouble("bodyFatPercent"),
                    activityLevel = profileSnap.getString("activityLevel") ?: "MODERATE",
                    goal = profileSnap.getString("goal") ?: "CUT",
                    bmr = profileSnap.getDouble("bmr") ?: 1600.0,
                    tdee = profileSnap.getDouble("tdee") ?: 2200.0,
                    targetCalories = (profileSnap.getLong("targetCalories") ?: 1800L).toInt(),
                    proteinGrams = (profileSnap.getLong("proteinGrams") ?: 130L).toInt(),
                    carbsGrams = (profileSnap.getLong("carbsGrams") ?: 180L).toInt(),
                    fatGrams = (profileSnap.getLong("fatGrams") ?: 55L).toInt(),
                    fiberGrams = (profileSnap.getLong("fiberGrams") ?: 28L).toInt(),
                    waterMl = (profileSnap.getLong("waterMl") ?: 2200L).toInt(),
                    expectedWeeklyChangeKg = profileSnap.getDouble("expectedWeeklyChangeKg") ?: -0.4,
                    bmi = profileSnap.getDouble("bmi") ?: 22.0,
                    bmiCategory = profileSnap.getString("bmiCategory") ?: "Bình thường",
                    updatedAtMs = profileSnap.getLong("updatedAtMs") ?: System.currentTimeMillis(),
                )
            } else null

            val meals = userDoc.collection("meals").get().awaitResult().documents.mapNotNull { doc ->
                val dateKey = doc.getString("dateKey") ?: return@mapNotNull null
                val createdAt = doc.getLong("createdAtMs") ?: return@mapNotNull null
                MealEntryEntity(
                    dateKey = dateKey,
                    mealSlot = doc.getString("mealSlot") ?: "LUNCH",
                    title = doc.getString("title") ?: "Bữa ăn",
                    totalCalories = (doc.getLong("totalCalories") ?: 0L).toInt(),
                    proteinG = doc.getDouble("proteinG") ?: 0.0,
                    carbsG = doc.getDouble("carbsG") ?: 0.0,
                    fatG = doc.getDouble("fatG") ?: 0.0,
                    fiberG = doc.getDouble("fiberG") ?: 0.0,
                    source = doc.getString("source") ?: "CATALOG",
                    coachNote = doc.getString("coachNote"),
                    photoRemoteUrl = doc.getString("photoRemoteUrl"),
                    sharedByName = doc.getString("sharedByName"),
                    createdAtMs = createdAt,
                )
            }

            val weights = userDoc.collection("weights").get().awaitResult().documents.mapNotNull { doc ->
                val dateKey = doc.getString("dateKey") ?: return@mapNotNull null
                val weightKg = doc.getDouble("weightKg") ?: return@mapNotNull null
                val createdAt = doc.getLong("createdAtMs") ?: return@mapNotNull null
                WeightLogEntity(dateKey = dateKey, weightKg = weightKg, createdAtMs = createdAt)
            }

            val activities = userDoc.collection("activities").get().awaitResult().documents.mapNotNull { doc ->
                val dateKey = doc.getString("dateKey") ?: return@mapNotNull null
                val createdAt = doc.getLong("createdAtMs") ?: return@mapNotNull null
                ActivityLogEntity(
                    dateKey = dateKey,
                    activityType = doc.getString("activityType") ?: "RUNNING",
                    title = doc.getString("title") ?: "Vận động",
                    durationMinutes = (doc.getLong("durationMinutes") ?: 30L).toInt(),
                    caloriesBurned = (doc.getLong("caloriesBurned") ?: 0L).toInt(),
                    distanceKm = doc.getDouble("distanceKm"),
                    sharedByName = doc.getString("sharedByName"),
                    createdAtMs = createdAt,
                )
            }

            val aiMemSnap = userDoc.collection("ai_memory").document("main").get().awaitResult()
            val aiMem = if (aiMemSnap.exists()) {
                AiUserMemoryEntity(
                    id = 1,
                    dietaryNotes = aiMemSnap.getString("dietaryNotes") ?: "",
                    learnedSummary = aiMemSnap.getString("learnedSummary") ?: "",
                    scanBiasRatio = aiMemSnap.getDouble("scanBiasRatio") ?: 1.0,
                    scanFeedbackCount = (aiMemSnap.getLong("scanFeedbackCount") ?: 0L).toInt(),
                    updatedAtMs = aiMemSnap.getLong("updatedAtMs") ?: System.currentTimeMillis(),
                )
            } else null

            val foodMemories = userDoc.collection("food_memories").get().awaitResult().documents.mapNotNull { doc ->
                val norm = doc.getString("normalizedName") ?: return@mapNotNull null
                FoodMemoryEntity(
                    normalizedName = norm,
                    displayName = doc.getString("displayName") ?: norm,
                    preferredGrams = (doc.getLong("preferredGrams") ?: 100L).toInt(),
                    preferredCalories = (doc.getLong("preferredCalories") ?: 0L).toInt(),
                    preferredProteinG = doc.getDouble("preferredProteinG") ?: 0.0,
                    preferredCarbsG = doc.getDouble("preferredCarbsG") ?: 0.0,
                    preferredFatG = doc.getDouble("preferredFatG") ?: 0.0,
                    avgMultiplier = doc.getDouble("avgMultiplier") ?: 1.0,
                    frequencyCount = (doc.getLong("frequencyCount") ?: 1L).toInt(),
                    lastEatenMs = doc.getLong("lastEatenMs") ?: System.currentTimeMillis(),
                )
            }

            val linkedFamilyId = runCatching {
                userDoc.collection("family_link").document("main").get().awaitResult()
                    .getString("familyId")?.trim()?.uppercase()?.ifBlank { null }
            }.getOrNull()

            markSynced()
            CloudBackupSnapshot(profile, meals, weights, activities, aiMem, foodMemories, linkedFamilyId)
        } finally {
            _accountState.value = _accountState.value.copy(isSyncing = false)
        }
    }

    fun setSyncing(syncing: Boolean) {
        _accountState.value = _accountState.value.copy(isSyncing = syncing)
    }

    fun markSynced() {
        _accountState.value = _accountState.value.copy(lastSyncMs = System.currentTimeMillis())
    }

    fun logMealEvent(source: String, calories: Int) {
        runCatching {
            val bundle = Bundle().apply {
                putString("meal_source", source)
                putInt("calories", calories)
            }
            analytics.logEvent("hencalo_meal_logged", bundle)
        }
    }

    fun logAiScanEvent(itemCount: Int) {
        runCatching {
            val bundle = Bundle().apply {
                putInt("item_count", itemCount)
            }
            analytics.logEvent("hencalo_ai_scan_completed", bundle)
        }
    }

    fun logWorkoutEvent(activityType: String, calories: Int) {
        runCatching {
            val bundle = Bundle().apply {
                putString("activity_type", activityType)
                putInt("calories_burned", calories)
            }
            analytics.logEvent("hencalo_workout_logged", bundle)
        }
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { exc ->
            if (cont.isActive) cont.resumeWithException(exc)
        }
    }

    companion object {
        private const val TAG = "FirebaseSyncManager"
    }
}
