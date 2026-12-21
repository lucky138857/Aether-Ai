package com.example.data

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

const val ADMIN_EMAIL = "luckykumar222637@gmail.com"
const val MERCHANT_UPI_ID = "anurag.k008@ptyes"
const val MERCHANT_UPI_NAME = "Aether AI"

enum class PlanTier(
    val displayName: String,
    val priceInr: Int,
    val imageLimit: Long,
    val videoLimit: Long,
    val chatLimit: Long,
    val badge: String,
    val perks: List<String>
) {
    FREE(
        displayName = "Free",
        priceInr = 0,
        imageLimit = 10,
        videoLimit = 5,
        chatLimit = 100,
        badge = "Starter",
        perks = listOf(
            "10 AI images / month",
            "5 video storyboards / month",
            "100 AI chat turns / month",
            "Basic Gemini model",
            "Fair-use policy applies"
        )
    ),
    STARTER(
        displayName = "Starter",
        priceInr = 199,
        imageLimit = 50,
        videoLimit = 10,
        chatLimit = 500,
        badge = "Value",
        perks = listOf(
            "50 AI images / month",
            "10 video storyboards / month",
            "500 AI chat turns / month",
            "Standard Gemini models",
            "PDF & document Q&A",
            "Ad-free workspace"
        )
    ),
    PRO(
        displayName = "Pro",
        priceInr = 499,
        imageLimit = 200,
        videoLimit = 25,
        chatLimit = 2000,
        badge = "Popular",
        perks = listOf(
            "200 AI images / month",
            "25 video storyboards / month",
            "2,000 AI chat turns / month",
            "Flagship Gemini 4 Hydrogen",
            "Advanced coding studio",
            "Voice input & TTS replies",
            "Priority queue"
        )
    ),
    ULTRA(
        displayName = "Ultra",
        priceInr = 999,
        imageLimit = 500,
        videoLimit = 50,
        chatLimit = 10000,
        badge = "Studio",
        perks = listOf(
            "500 AI images / month",
            "50 video storyboards / month",
            "10,000 AI chat turns / month",
            "All premium AI models",
            "Deep document quizzes",
            "Priority generation",
            "Early feature access"
        )
    );

    companion object {
        fun fromRaw(raw: String?): PlanTier =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FREE
    }
}

enum class AiModelOption(
    val id: String,
    val label: String,
    val shortLabel: String,
    val description: String
) {
    HYDROGEN(
        id = "gemini-4-hydrogen",
        label = "Gemini 4 Hydrogen",
        shortLabel = "Hydrogen",
        description = "Flagship reasoning, coding & multimodal"
    ),
    FLASH_LITE(
        id = "gemini-3.5-flash-lite",
        label = "Gemini 3.5 Flash-Lite",
        shortLabel = "Flash-Lite",
        description = "Ultra-fast responses & quick drafts"
    );

    companion object {
        fun fromId(id: String?): AiModelOption =
            entries.firstOrNull { it.id == id } ?: HYDROGEN
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val plan: String = "FREE",
    val planStatus: String = "active",
    val giftedBy: String? = null,
    val giftNote: String? = null,
    val giftExpiresAt: String? = null,
    val giftGrantId: String? = null,
    val imagesUsed: Long = 0L,
    val imageLimit: Long = 10L,
    val videosUsed: Long = 0L,
    val videoLimit: Long = 5L,
    val chatsUsed: Long = 0L,
    val chatLimit: Long = 100L,
    val coins: Long = 50L,
    val dailyClaimDate: String = "",
    val role: String = "user",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val tier: PlanTier get() = PlanTier.fromRaw(plan)

    val daysRemaining: Long?
        get() {
            val expStr = giftExpiresAt?.takeIf { it.isNotBlank() } ?: return null
            return try {
                val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                val today = fmt.parse(fmt.format(Date())) ?: return null
                val exp = fmt.parse(expStr) ?: return null
                TimeUnit.MILLISECONDS.toDays(exp.time - today.time)
            } catch (_: Exception) {
                null
            }
        }

    val isPlanExpired: Boolean
        get() {
            val rem = daysRemaining ?: return false
            return tier != PlanTier.FREE && rem < 0L
        }

    val effectiveTier: PlanTier
        get() = if (isPlanExpired) PlanTier.FREE else tier

    val effectiveImageLimit: Long
        get() = if (isPlanExpired) PlanTier.FREE.imageLimit else imageLimit

    val effectiveVideoLimit: Long
        get() = if (isPlanExpired) PlanTier.FREE.videoLimit else videoLimit

    val effectiveChatLimit: Long
        get() = if (isPlanExpired) PlanTier.FREE.chatLimit else chatLimit

    val remainingImages: Long get() = (effectiveImageLimit - imagesUsed).coerceAtLeast(0L)
    val remainingVideos: Long get() = (effectiveVideoLimit - videosUsed).coerceAtLeast(0L)
    val remainingChats: Long get() = (effectiveChatLimit - chatsUsed).coerceAtLeast(0L)

    fun canUseModel(option: AiModelOption): Boolean =
        when (option) {
            AiModelOption.FLASH_LITE -> true
            AiModelOption.HYDROGEN -> effectiveTier != PlanTier.FREE
        }

    val canUse2K: Boolean get() = effectiveTier == PlanTier.ULTRA
    val canUseVoice: Boolean get() = effectiveTier == PlanTier.PRO || effectiveTier == PlanTier.ULTRA
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Chat",
    val modelId: String = AiModelOption.HYDROGEN.id,
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val attachmentLabel: String? = null,
    val modelId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GeneratedImageRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val prompt: String = "",
    val style: String = "Photorealistic",
    val aspectRatio: String = "1:1",
    val resolution: String = "1K",
    val mode: String = "text-to-image",
    val localPath: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CreditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val kind: String = "coin",
    val delta: Long = 0L,
    val reason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val requestedPlan: String = "PRO",
    val amountInr: Long = 499L,
    val originalAmountInr: Long? = null,
    val couponCode: String? = null,
    val upiId: String = MERCHANT_UPI_ID,
    val utrNumber: String = "",
    val status: String = "pending",
    val adminNote: String? = null,
    val reviewedBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Coupon(
    @DocumentId val id: String = "",
    val code: String = "",
    val discountPercent: Long = 10L,
    val maxUses: Long = 100L,
    val usedCount: Long = 0L,
    val active: Boolean = true,
    val createdBy: String = ADMIN_EMAIL,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun discountedPrice(plan: PlanTier): Long {
        val base = plan.priceInr.toLong()
        return base - ((base * discountPercent) / 100L)
    }
}

@Keep
@IgnoreExtraProperties
data class GiftGrant(
    @DocumentId val id: String = "",
    val recipientEmail: String = "",
    val recipientUid: String? = null,
    val recipientName: String? = null,
    val plan: String = "PRO",
    val durationDays: Long = 30L,
    val expiresAt: String = "",
    val note: String? = null,
    val giftedBy: String = ADMIN_EMAIL,
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val createdBy: String = ADMIN_EMAIL,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class StoryboardShot(
    val shotNumber: Int,
    val timeRange: String,
    val visualPrompt: String,
    val cameraMove: String,
    val voiceover: String
)

data class AttachedDoc(
    val name: String,
    val mimeType: String,
    val textContent: String? = null,
    val pdfBytes: ByteArray? = null,
    val bitmap: Bitmap? = null
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
