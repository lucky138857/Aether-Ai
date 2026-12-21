package com.example.data

import android.content.Context
import com.example.R
import com.example.util.OperationType
import com.example.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class AetherRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun requireAdmin(): String {
        val user = auth.currentUser
            ?: throw IllegalStateException("Admin must be signed in.")
        if (!user.email.equals(ADMIN_EMAIL, ignoreCase = true) || !user.isEmailVerified) {
            throw SecurityException("Admin access restricted to $ADMIN_EMAIL.")
        }
        return user.email!!.lowercase(Locale.US)
    }

    private fun todayIso(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun expiryIso(durationDays: Long): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, durationDays.coerceIn(1, 3650).toInt())
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    private fun <T> Flow<T>.handleStreamError(op: OperationType, path: String, expectedUid: String): Flow<T> =
        catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
                handleFirestoreError(exceptionToLog, op, path)
            }
            throw error
        }

    // --- USER PROFILE & INITIALIZATION ---

    suspend fun ensureUserProfile(): Result<UserProfile> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val profile = snap.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                    ?: throw IllegalStateException("Unable to decode user profile")
                Result.success(profile)
            } else {
                val email = (user.email ?: "unknown@gmail.com").lowercase(Locale.US)
                val name = (user.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore("@")).take(120)
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "email" to email,
                    "displayName" to name,
                    "photoUrl" to user.photoUrl?.toString()?.take(600),
                    "plan" to PlanTier.FREE.name,
                    "planStatus" to "active",
                    "imagesUsed" to 0L,
                    "imageLimit" to PlanTier.FREE.imageLimit,
                    "videosUsed" to 0L,
                    "videoLimit" to PlanTier.FREE.videoLimit,
                    "chatsUsed" to 0L,
                    "chatLimit" to PlanTier.FREE.chatLimit,
                    "coins" to 50L,
                    "dailyClaimDate" to "",
                    "role" to "user",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
                val logRef = docRef.collection("creditLogs").document()
                logRef.set(
                    mapOf(
                        "userId" to uid,
                        "kind" to "coin",
                        "delta" to 50L,
                        "reason" to "Welcome bonus coins",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                val created = docRef.get().await().toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                    ?: UserProfile(id = uid, userId = uid, email = email, displayName = name)
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid).snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE) }
                .handleStreamError(OperationType.GET, path, uid)
        )
    }

    suspend fun updateDisplayName(newName: String): Result<Unit> {
        val cleaned = newName.trim().take(120)
        if (cleaned.isEmpty()) return Result.failure(IllegalArgumentException("Name cannot be empty"))
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            db.collection("users").document(uid).update(
                mapOf("displayName" to cleaned, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun claimDailyCoins(currentProfile: UserProfile): Result<Unit> {
        val today = todayIso()
        if (currentProfile.dailyClaimDate == today) {
            return Result.failure(IllegalStateException("Daily reward already claimed today."))
        }
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val userRef = db.collection("users").document(uid)
            val logRef = userRef.collection("creditLogs").document()
            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "coins" to FieldValue.increment(10L),
                    "dailyClaimDate" to today,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                logRef,
                mapOf(
                    "userId" to uid,
                    "kind" to "coin",
                    "delta" to 10L,
                    "reason" to "Daily login reward ($today)",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun incrementUsage(kind: String, currentProfile: UserProfile): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val userRef = db.collection("users").document(uid)
            val field: String
            val logKind: String
            val reason: String
            when (kind) {
                "image" -> {
                    if (currentProfile.imagesUsed >= currentProfile.effectiveImageLimit) {
                        return Result.failure(IllegalStateException("Monthly image limit reached (${currentProfile.effectiveImageLimit}). Upgrade your plan to continue."))
                    }
                    field = "imagesUsed"
                    logKind = "image_credit"
                    reason = "AI Image Studio generation"
                }
                "video" -> {
                    if (currentProfile.videosUsed >= currentProfile.effectiveVideoLimit) {
                        return Result.failure(IllegalStateException("Monthly video storyboard limit reached (${currentProfile.effectiveVideoLimit}). Upgrade your plan to continue."))
                    }
                    field = "videosUsed"
                    logKind = "video_credit"
                    reason = "AI Video Storyboard plan"
                }
                else -> {
                    if (currentProfile.chatsUsed >= currentProfile.effectiveChatLimit) {
                        return Result.failure(IllegalStateException("Monthly chat limit reached (${currentProfile.effectiveChatLimit}). Upgrade your plan to continue."))
                    }
                    field = "chatsUsed"
                    logKind = "coin"
                    reason = "AI Chat turn"
                }
            }
            userRef.update(
                mapOf(field to FieldValue.increment(1L), "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            if (kind != "chat") {
                userRef.collection("creditLogs").document().set(
                    mapOf(
                        "userId" to uid,
                        "kind" to logKind,
                        "delta" to -1L,
                        "reason" to reason,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- CONVERSATIONS & MESSAGES ---

    fun observeConversations(): Flow<List<Conversation>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/conversations"
        emitAll(
            db.collection("users").document(uid).collection("conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(Conversation::class.java, ServerTimestampBehavior.ESTIMATE) }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    fun observeMessages(convId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/conversations/$convId/messages"
        emitAll(
            db.collection("users").document(uid).collection("conversations")
                .document(convId).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(ChatMessage::class.java, ServerTimestampBehavior.ESTIMATE) }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    suspend fun createConversation(title: String, modelId: String): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/conversations"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("conversations").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "title" to title.trim().ifBlank { "New Chat" }.take(160),
                    "modelId" to modelId.take(80),
                    "lastMessagePreview" to "",
                    "messageCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun renameConversation(convId: String, newTitle: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/conversations/$convId"
        return try {
            val uid = requireUserId()
            val cleaned = newTitle.trim().take(160)
            require(cleaned.isNotEmpty()) { "Title cannot be empty" }
            val ref = db.collection("users").document(uid).collection("conversations").document(convId)
            path = ref.path
            ref.update(mapOf("title" to cleaned, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConversation(convId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/conversations/$convId"
        return try {
            val uid = requireUserId()
            val convRef = db.collection("users").document(uid).collection("conversations").document(convId)
            path = convRef.path
            val msgs = convRef.collection("messages").get().await()
            val batch = db.batch()
            for (doc in msgs.documents) batch.delete(doc.reference)
            batch.delete(convRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        convId: String,
        role: String,
        text: String,
        modelId: String?,
        attachmentLabel: String?,
        newTitleIfFirst: String?,
        currentCount: Long
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/conversations/$convId/messages"
        return try {
            val uid = requireUserId()
            val convRef = db.collection("users").document(uid).collection("conversations").document(convId)
            val msgRef = convRef.collection("messages").document()
            path = msgRef.path
            val safeText = text.trim().take(39500).ifBlank { "(empty)" }
            val msgPayload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "role" to role,
                "text" to safeText,
                "modelId" to modelId?.take(80),
                "attachmentLabel" to attachmentLabel?.take(200),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            val preview = safeText.replace("\n", " ").take(120)
            val convUpdate = mutableMapOf<String, Any?>(
                "lastMessagePreview" to preview,
                "messageCount" to (currentCount + 1L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newTitleIfFirst != null) {
                convUpdate["title"] = newTitleIfFirst.trim().take(80).ifBlank { "New Chat" }
            }
            if (modelId != null) {
                convUpdate["modelId"] = modelId.take(80)
            }
            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(convRef, convUpdate.filterValues { it != null })
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- GENERATED IMAGE HISTORY ---

    fun observeGeneratedImages(): Flow<List<GeneratedImageRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/generatedImages"
        emitAll(
            db.collection("users").document(uid).collection("generatedImages")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(GeneratedImageRecord::class.java, ServerTimestampBehavior.ESTIMATE) }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    suspend fun saveGeneratedImageRecord(
        prompt: String,
        style: String,
        aspectRatio: String,
        resolution: String,
        mode: String,
        localPath: String
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/generatedImages"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("generatedImages").document()
            path = ref.path
            ref.set(
                mapOf(
                    "userId" to uid,
                    "prompt" to prompt.trim().take(2000),
                    "style" to style.take(80),
                    "aspectRatio" to aspectRatio.take(20),
                    "resolution" to resolution.take(20),
                    "mode" to mode.take(40),
                    "localPath" to localPath.take(500),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- CREDIT LOGS & ANNOUNCEMENTS ---

    fun observeCreditLogs(): Flow<List<CreditLog>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/creditLogs"
        emitAll(
            db.collection("users").document(uid).collection("creditLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(40)
                .snapshots()
                .map { snap -> snap.toObjects(CreditLog::class.java, ServerTimestampBehavior.ESTIMATE) }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    fun observeAnnouncements(): Flow<List<Announcement>> = flow {
        val uid = requireUserId()
        val path = "announcements"
        emitAll(
            db.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(10)
                .snapshots()
                .map { snap -> snap.toObjects(Announcement::class.java, ServerTimestampBehavior.ESTIMATE) }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    // --- USER PAYMENT REQUESTS (UPI: anurag.k008@ptyes) ---

    fun observeMyPaymentRequests(): Flow<List<PaymentRequest>> = flow {
        val uid = requireUserId()
        val path = "paymentRequests"
        emitAll(
            db.collection(path)
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRequest::class.java, ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    suspend fun validateCoupon(rawCode: String): Result<Coupon> {
        val code = rawCode.trim().uppercase(Locale.US)
        if (!code.matches(Regex("^[A-Z0-9_\\-]{3,32}$"))) {
            return Result.failure(IllegalArgumentException("Invalid coupon format."))
        }
        val path = "coupons/$code"
        return try {
            requireUserId()
            val snap = db.collection("coupons").document(code).get().await()
            if (!snap.exists()) return Result.failure(IllegalArgumentException("Coupon code not found."))
            val coupon = snap.toObject(Coupon::class.java, ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Unable to read coupon."))
            if (!coupon.active) return Result.failure(IllegalStateException("This coupon is paused."))
            if (coupon.usedCount >= coupon.maxUses) return Result.failure(IllegalStateException("This coupon has reached its limit."))
            Result.success(coupon)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun submitUpiPaymentRequest(
        profile: UserProfile,
        requestedPlan: PlanTier,
        utrNumber: String,
        appliedCoupon: Coupon? = null
    ): Result<Unit> {
        val cleanUtr = utrNumber.trim().uppercase(Locale.US)
        if (requestedPlan == PlanTier.FREE) {
            return Result.failure(IllegalArgumentException("Select a paid plan."))
        }
        if (cleanUtr.length < 6 || cleanUtr.length > 40) {
            return Result.failure(IllegalArgumentException("Enter a valid 6–40 character UTR / reference number."))
        }
        var path = "paymentRequests"
        return try {
            val uid = requireUserId()
            val ref = db.collection("paymentRequests").document()
            path = ref.path
            val baseAmount = requestedPlan.priceInr.toLong()
            val finalAmount = appliedCoupon?.discountedPrice(requestedPlan) ?: baseAmount
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "userEmail" to profile.email.lowercase(Locale.US),
                "userName" to profile.displayName.take(120),
                "requestedPlan" to requestedPlan.name,
                "amountInr" to finalAmount,
                "originalAmountInr" to if (appliedCoupon != null) baseAmount else null,
                "couponCode" to appliedCoupon?.code,
                "upiId" to MERCHANT_UPI_ID,
                "utrNumber" to cleanUtr,
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(ref, payload)
            if (appliedCoupon != null) {
                val couponRef = db.collection("coupons").document(appliedCoupon.code)
                batch.update(
                    couponRef,
                    mapOf(
                        "usedCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- USER PENDING GIFT GRANTS (FREE SUBSCRIPTION GIFTS) ---

    fun observeMyGiftGrants(): Flow<List<GiftGrant>> = flow {
        val user = auth.currentUser ?: throw IllegalStateException("Not signed in")
        val uid = user.uid
        val email = (user.email ?: "").lowercase(Locale.US)
        if (email.isBlank() || !user.isEmailVerified) {
            emit(emptyList())
            return@flow
        }
        val path = "giftGrants"
        emitAll(
            db.collection(path)
                .whereEqualTo("recipientEmail", email)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GiftGrant::class.java, ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status == "pending" }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    suspend fun claimGiftGrant(gift: GiftGrant): Result<Unit> {
        var path = "giftGrants/${gift.id}"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Not signed in")
            val uid = user.uid
            val tier = PlanTier.fromRaw(gift.plan)
            require(tier != PlanTier.FREE) { "Invalid gift plan" }
            val giftRef = db.collection("giftGrants").document(gift.id)
            val userRef = db.collection("users").document(uid)
            val logRef = userRef.collection("creditLogs").document()
            val userUpdates = mutableMapOf<String, Any?>(
                "plan" to tier.name,
                "planStatus" to "gifted",
                "imageLimit" to tier.imageLimit,
                "videoLimit" to tier.videoLimit,
                "chatLimit" to tier.chatLimit,
                "imagesUsed" to 0L,
                "videosUsed" to 0L,
                "chatsUsed" to 0L,
                "giftedBy" to gift.giftedBy,
                "giftNote" to gift.note?.take(300),
                "giftExpiresAt" to gift.expiresAt.take(40),
                "giftGrantId" to gift.id,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            val giftUpdates = mutableMapOf<String, Any?>(
                "status" to "claimed",
                "recipientUid" to uid,
                "recipientName" to (user.displayName?.take(120) ?: user.email?.substringBefore("@")),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            val batch = db.batch()
            batch.update(giftRef, giftUpdates)
            batch.update(userRef, userUpdates)
            batch.set(
                logRef,
                mapOf(
                    "userId" to uid,
                    "kind" to "gift",
                    "delta" to tier.imageLimit,
                    "reason" to "Claimed free ${tier.displayName} gift from ${gift.giftedBy} (valid until ${gift.expiresAt})",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- ADMIN PANEL OPERATIONS (Strictly luckykumar222637@gmail.com) ---

    fun observeAllUsersAdmin(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        requireAdmin()
        val path = "users"
        emitAll(
            db.collection(path).snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    fun observeAllPaymentsAdmin(): Flow<List<PaymentRequest>> = flow {
        val uid = requireUserId()
        requireAdmin()
        val path = "paymentRequests"
        emitAll(
            db.collection(path).snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRequest::class.java, ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    fun observeAllGiftsAdmin(): Flow<List<GiftGrant>> = flow {
        val uid = requireUserId()
        requireAdmin()
        val path = "giftGrants"
        emitAll(
            db.collection(path).snapshots()
                .map { snap ->
                    snap.toObjects(GiftGrant::class.java, ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    suspend fun adminGiftSubscriptionToUser(
        targetUser: UserProfile,
        plan: PlanTier,
        durationDays: Long,
        note: String
    ): Result<Unit> {
        var path = "users/${targetUser.userId}"
        return try {
            val adminEmail = requireAdmin()
            require(plan != PlanTier.FREE) { "Choose STARTER, PRO, or ULTRA to gift." }
            val expires = expiryIso(durationDays)
            val userRef = db.collection("users").document(targetUser.userId)
            val giftRef = db.collection("giftGrants").document()
            val logRef = userRef.collection("creditLogs").document()
            val safeNote = note.trim().take(300)
            val userUpdate = mutableMapOf<String, Any?>(
                "plan" to plan.name,
                "planStatus" to "gifted",
                "imageLimit" to plan.imageLimit,
                "videoLimit" to plan.videoLimit,
                "chatLimit" to plan.chatLimit,
                "imagesUsed" to 0L,
                "videosUsed" to 0L,
                "chatsUsed" to 0L,
                "giftedBy" to adminEmail,
                "giftExpiresAt" to expires,
                "giftGrantId" to giftRef.id,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeNote.isNotEmpty()) userUpdate["giftNote"] = safeNote

            val giftPayload = mutableMapOf<String, Any?>(
                "recipientEmail" to targetUser.email.lowercase(Locale.US),
                "recipientUid" to targetUser.userId,
                "recipientName" to targetUser.displayName.take(120),
                "plan" to plan.name,
                "durationDays" to durationDays.coerceIn(1L, 3650L),
                "expiresAt" to expires,
                "note" to safeNote.ifEmpty { null },
                "giftedBy" to adminEmail,
                "status" to "claimed",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.update(userRef, userUpdate)
            batch.set(giftRef, giftPayload)
            batch.set(
                logRef,
                mapOf(
                    "userId" to targetUser.userId,
                    "kind" to "gift",
                    "delta" to plan.imageLimit,
                    "reason" to "Free ${plan.displayName} plan gifted by admin ($durationDays days)",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminGiftSubscriptionByEmail(
        recipientEmail: String,
        plan: PlanTier,
        durationDays: Long,
        note: String
    ): Result<Unit> {
        val cleanEmail = recipientEmail.trim().lowercase(Locale.US)
        if (!cleanEmail.contains("@") || cleanEmail.length < 5) {
            return Result.failure(IllegalArgumentException("Enter a valid Gmail/email address."))
        }
        if (plan == PlanTier.FREE) {
            return Result.failure(IllegalArgumentException("Select STARTER, PRO, or ULTRA to gift."))
        }
        var path = "giftGrants"
        return try {
            val adminEmail = requireAdmin()
            // Check if user already exists in Firestore so we can activate immediately!
            val existingUsers = db.collection("users")
                .whereEqualTo("email", cleanEmail)
                .limit(1)
                .get()
                .await()
            val matched = existingUsers.documents.firstOrNull()
                ?.toObject(UserProfile::class.java, ServerTimestampBehavior.ESTIMATE)
            if (matched != null && matched.userId.isNotBlank()) {
                return adminGiftSubscriptionToUser(matched, plan, durationDays, note)
            }

            val ref = db.collection("giftGrants").document()
            path = ref.path
            val expires = expiryIso(durationDays)
            val payload = mutableMapOf<String, Any?>(
                "recipientEmail" to cleanEmail,
                "plan" to plan.name,
                "durationDays" to durationDays.coerceIn(1L, 3650L),
                "expiresAt" to expires,
                "note" to note.trim().take(300).ifEmpty { null },
                "giftedBy" to adminEmail,
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminRevokeGift(giftId: String): Result<Unit> {
        var path = "giftGrants/$giftId"
        return try {
            requireAdmin()
            db.collection("giftGrants").document(giftId).update(
                mapOf("status" to "revoked", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSetUserPlan(targetUser: UserProfile, plan: PlanTier): Result<Unit> {
        var path = "users/${targetUser.userId}"
        return try {
            requireAdmin()
            val userRef = db.collection("users").document(targetUser.userId)
            val logRef = userRef.collection("creditLogs").document()
            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "plan" to plan.name,
                    "planStatus" to "active",
                    "imageLimit" to plan.imageLimit,
                    "videoLimit" to plan.videoLimit,
                    "chatLimit" to plan.chatLimit,
                    "imagesUsed" to 0L,
                    "videosUsed" to 0L,
                    "chatsUsed" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                logRef,
                mapOf(
                    "userId" to targetUser.userId,
                    "kind" to "plan_upgrade",
                    "delta" to plan.imageLimit,
                    "reason" to "Admin set plan to ${plan.displayName}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminAddCoins(targetUser: UserProfile, delta: Long): Result<Unit> {
        var path = "users/${targetUser.userId}"
        return try {
            requireAdmin()
            val userRef = db.collection("users").document(targetUser.userId)
            val logRef = userRef.collection("creditLogs").document()
            val batch = db.batch()
            batch.update(
                userRef,
                mapOf(
                    "coins" to (targetUser.coins + delta).coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                logRef,
                mapOf(
                    "userId" to targetUser.userId,
                    "kind" to "coin",
                    "delta" to delta,
                    "reason" to "Admin coin adjustment",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminReviewPayment(
        payment: PaymentRequest,
        approve: Boolean,
        adminNote: String
    ): Result<Unit> {
        val path = "paymentRequests/${payment.id}"
        return try {
            val adminEmail = requireAdmin()
            val paymentRef = db.collection("paymentRequests").document(payment.id)
            val status = if (approve) "approved" else "rejected"
            val payUpdates = mutableMapOf<String, Any?>(
                "status" to status,
                "reviewedBy" to adminEmail,
                "adminNote" to adminNote.trim().take(300).ifEmpty { null },
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.runTransaction { tx ->
                val snap = tx.get(paymentRef)
                val currentStatus = snap.getString("status")
                if (currentStatus != "pending") {
                    throw IllegalStateException("This payment was already $currentStatus.")
                }
                tx.update(paymentRef, payUpdates)
                if (approve) {
                    val tier = PlanTier.fromRaw(payment.requestedPlan)
                    val userRef = db.collection("users").document(payment.userId)
                    val logRef = userRef.collection("creditLogs").document()
                    tx.update(
                        userRef,
                        mapOf(
                            "plan" to tier.name,
                            "planStatus" to "active",
                            "imageLimit" to tier.imageLimit,
                            "videoLimit" to tier.videoLimit,
                            "chatLimit" to tier.chatLimit,
                            "imagesUsed" to 0L,
                            "videosUsed" to 0L,
                            "chatsUsed" to 0L,
                            "giftExpiresAt" to expiryIso(30L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.set(
                        logRef,
                        mapOf(
                            "userId" to payment.userId,
                            "kind" to "plan_upgrade",
                            "delta" to tier.imageLimit,
                            "reason" to "UPI verified (UTR ${payment.utrNumber}) — ${tier.displayName} active 30d",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- ADMIN COUPONS ---

    fun observeAllCouponsAdmin(): Flow<List<Coupon>> = flow {
        val uid = requireUserId()
        requireAdmin()
        val path = "coupons"
        emitAll(
            db.collection(path).snapshots()
                .map { snap ->
                    snap.toObjects(Coupon::class.java, ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    suspend fun adminCreateCoupon(code: String, discountPercent: Long, maxUses: Long): Result<Unit> {
        val cleanCode = code.trim().uppercase(Locale.US)
        if (!cleanCode.matches(Regex("^[A-Z0-9_\\-]{3,32}$"))) {
            return Result.failure(IllegalArgumentException("Use 3–32 uppercase letters/digits (e.g. WELCOME20)."))
        }
        val path = "coupons/$cleanCode"
        return try {
            val adminEmail = requireAdmin()
            db.collection("coupons").document(cleanCode).set(
                mapOf(
                    "code" to cleanCode,
                    "discountPercent" to discountPercent.coerceIn(1L, 90L),
                    "maxUses" to maxUses.coerceIn(1L, 100000L),
                    "usedCount" to 0L,
                    "active" to true,
                    "createdBy" to adminEmail,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminToggleCoupon(code: String, active: Boolean): Result<Unit> {
        val path = "coupons/$code"
        return try {
            requireAdmin()
            db.collection("coupons").document(code).update(
                mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteCoupon(code: String): Result<Unit> {
        val path = "coupons/$code"
        return try {
            requireAdmin()
            db.collection("coupons").document(code).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun adminPublishAnnouncement(title: String, message: String): Result<Unit> {
        var path = "announcements"
        return try {
            val adminEmail = requireAdmin()
            val ref = db.collection("announcements").document()
            path = ref.path
            ref.set(
                mapOf(
                    "title" to title.trim().take(120),
                    "message" to message.trim().take(1000),
                    "createdBy" to adminEmail,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteAnnouncement(id: String): Result<Unit> {
        var path = "announcements/$id"
        return try {
            requireAdmin()
            db.collection("announcements").document(id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
