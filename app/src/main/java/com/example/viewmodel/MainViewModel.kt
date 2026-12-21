package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.ADMIN_EMAIL
import com.example.data.AetherRepository
import com.example.data.AiEngine
import com.example.data.AiModelOption
import com.example.data.Announcement
import com.example.data.AttachedDoc
import com.example.data.ChatMessage
import com.example.data.Conversation
import com.example.data.Coupon
import com.example.data.CreditLog
import com.example.data.GeneratedImageRecord
import com.example.data.GiftGrant
import com.example.data.PaymentRequest
import com.example.data.PlanTier
import com.example.data.QuizQuestion
import com.example.data.StoryboardShot
import com.example.data.UserProfile
import com.example.util.FileHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "MainViewModel"

sealed interface StudioImageState {
    data object Idle : StudioImageState
    data object Loading : StudioImageState
    data class Success(val bitmap: Bitmap, val prompt: String, val savedPath: String) : StudioImageState
    data class Error(val message: String) : StudioImageState
}

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val appContext: Context,
    private val repository: AetherRepository,
    private val aiEngine: AiEngine
) : ViewModel() {

    val currentUserEmail: String
        get() = Firebase.auth.currentUser?.email?.lowercase().orEmpty()

    val isAdminUser: Boolean
        get() = Firebase.auth.currentUser?.let {
            it.email.equals(ADMIN_EMAIL, ignoreCase = true) && it.isEmailVerified
        } == true

    private fun <T> Flow<T>.safeCatch(fallback: T, tag: String): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.e(TAG, "Stream error ($tag): ${(firestoreError ?: error).message}")
        emit(fallback)
    }

    val userProfile: StateFlow<UserProfile?> = repository.observeUserProfile()
        .safeCatch(null, "profile")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val conversations: StateFlow<List<Conversation>> = repository.observeConversations()
        .safeCatch(emptyList(), "conversations")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val generatedImages: StateFlow<List<GeneratedImageRecord>> = repository.observeGeneratedImages()
        .safeCatch(emptyList(), "images")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val creditLogs: StateFlow<List<CreditLog>> = repository.observeCreditLogs()
        .safeCatch(emptyList(), "creditLogs")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val announcements: StateFlow<List<Announcement>> = repository.observeAnnouncements()
        .safeCatch(emptyList(), "announcements")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val myPaymentRequests: StateFlow<List<PaymentRequest>> = repository.observeMyPaymentRequests()
        .safeCatch(emptyList(), "myPayments")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val pendingGifts: StateFlow<List<GiftGrant>> = repository.observeMyGiftGrants()
        .safeCatch(emptyList(), "pendingGifts")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Admin live streams (only active for verified admin email)
    val adminUsers: StateFlow<List<UserProfile>> =
        if (isAdminUser) {
            repository.observeAllUsersAdmin()
                .safeCatch(emptyList(), "adminUsers")
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
        } else MutableStateFlow(emptyList())

    val adminPayments: StateFlow<List<PaymentRequest>> =
        if (isAdminUser) {
            repository.observeAllPaymentsAdmin()
                .safeCatch(emptyList(), "adminPayments")
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
        } else MutableStateFlow(emptyList())

    val adminGifts: StateFlow<List<GiftGrant>> =
        if (isAdminUser) {
            repository.observeAllGiftsAdmin()
                .safeCatch(emptyList(), "adminGifts")
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
        } else MutableStateFlow(emptyList())

    val adminCoupons: StateFlow<List<Coupon>> =
        if (isAdminUser) {
            repository.observeAllCouponsAdmin()
                .safeCatch(emptyList(), "adminCoupons")
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())
        } else MutableStateFlow(emptyList())

    // --- COUPON STATE ---
    private val _appliedCoupon = MutableStateFlow<Coupon?>(null)
    val appliedCoupon: StateFlow<Coupon?> = _appliedCoupon.asStateFlow()

    private val _couponStatus = MutableStateFlow<String?>(null)
    val couponStatus: StateFlow<String?> = _couponStatus.asStateFlow()

    private val _isCheckingCoupon = MutableStateFlow(false)
    val isCheckingCoupon: StateFlow<Boolean> = _isCheckingCoupon.asStateFlow()

    // --- GLOBAL FEEDBACK ---
    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun notifyFeatureLocked(message: String) {
        postBanner(message)
    }

    private fun postBanner(message: String) {
        _statusBanner.value = message
    }

    // --- CHAT STATE ---
    private val _activeConvId = MutableStateFlow<String?>(null)
    val activeConvId: StateFlow<String?> = _activeConvId.asStateFlow()

    val activeMessages: StateFlow<List<ChatMessage>> = _activeConvId
        .flatMapLatest { convId ->
            if (convId == null) flowOf(emptyList())
            else repository.observeMessages(convId).safeCatch(emptyList(), "messages")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedModel = MutableStateFlow(AiModelOption.HYDROGEN)
    val selectedModel: StateFlow<AiModelOption> = _selectedModel.asStateFlow()

    private val _languageMode = MutableStateFlow("English")
    val languageMode: StateFlow<String> = _languageMode.asStateFlow()

    private val _chatAttachment = MutableStateFlow<AttachedDoc?>(null)
    val chatAttachment: StateFlow<AttachedDoc?> = _chatAttachment.asStateFlow()

    private val _isChatStreaming = MutableStateFlow(false)
    val isChatStreaming: StateFlow<Boolean> = _isChatStreaming.asStateFlow()

    private val _streamingReplyText = MutableStateFlow("")
    val streamingReplyText: StateFlow<String> = _streamingReplyText.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private var chatJob: Job? = null

    // --- STUDIO IMAGE STATE ---
    private val _studioImageState = MutableStateFlow<StudioImageState>(StudioImageState.Idle)
    val studioImageState: StateFlow<StudioImageState> = _studioImageState.asStateFlow()

    private val _studioRefBitmap = MutableStateFlow<Bitmap?>(null)
    val studioRefBitmap: StateFlow<Bitmap?> = _studioRefBitmap.asStateFlow()

    // --- VIDEO STORYBOARD STATE ---
    private val _storyboardShots = MutableStateFlow<List<StoryboardShot>>(emptyList())
    val storyboardShots: StateFlow<List<StoryboardShot>> = _storyboardShots.asStateFlow()

    private val _isStoryboardLoading = MutableStateFlow(false)
    val isStoryboardLoading: StateFlow<Boolean> = _isStoryboardLoading.asStateFlow()

    private val _storyboardError = MutableStateFlow<String?>(null)
    val storyboardError: StateFlow<String?> = _storyboardError.asStateFlow()

    // --- CODE ASSISTANT STATE ---
    private val _codeOutput = MutableStateFlow("")
    val codeOutput: StateFlow<String> = _codeOutput.asStateFlow()

    private val _isCodeLoading = MutableStateFlow(false)
    val isCodeLoading: StateFlow<Boolean> = _isCodeLoading.asStateFlow()

    private val _codeError = MutableStateFlow<String?>(null)
    val codeError: StateFlow<String?> = _codeError.asStateFlow()

    private var codeJob: Job? = null

    // --- DOCS ASSISTANT STATE ---
    private val _attachedDocs = MutableStateFlow<List<AttachedDoc>>(emptyList())
    val attachedDocs: StateFlow<List<AttachedDoc>> = _attachedDocs.asStateFlow()

    private val _docsOutput = MutableStateFlow("")
    val docsOutput: StateFlow<String> = _docsOutput.asStateFlow()

    private val _docsQuiz = MutableStateFlow<List<QuizQuestion>>(emptyList())
    val docsQuiz: StateFlow<List<QuizQuestion>> = _docsQuiz.asStateFlow()

    private val _isDocsLoading = MutableStateFlow(false)
    val isDocsLoading: StateFlow<Boolean> = _isDocsLoading.asStateFlow()

    private val _docsError = MutableStateFlow<String?>(null)
    val docsError: StateFlow<String?> = _docsError.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile()
                .onFailure { postBanner("Profile sync issue: ${it.localizedMessage}") }
        }
        viewModelScope.launch {
            userProfile.collect { profile ->
                if (profile != null && !profile.canUseModel(_selectedModel.value)) {
                    _selectedModel.value = AiModelOption.FLASH_LITE
                }
            }
        }
    }

    // --- CHAT ACTIONS ---

    fun selectModel(option: AiModelOption) {
        val profile = userProfile.value
        if (profile != null && !profile.canUseModel(option)) {
            postBanner("Upgrade to Starter or higher to unlock ${option.label}.")
            return
        }
        _selectedModel.value = option
    }

    fun selectLanguage(lang: String) {
        _languageMode.value = lang
    }

    fun setChatAttachment(doc: AttachedDoc?) {
        _chatAttachment.value = doc
    }

    fun selectConversation(convId: String?) {
        _activeConvId.value = convId
        _chatError.value = null
    }

    fun startNewChat() {
        _activeConvId.value = null
        _streamingReplyText.value = ""
        _chatError.value = null
    }

    fun renameConversation(convId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameConversation(convId, newTitle)
                .onSuccess { postBanner("Conversation renamed.") }
                .onFailure { postBanner(it.localizedMessage ?: "Rename failed.") }
        }
    }

    fun deleteConversation(convId: String) {
        viewModelScope.launch {
            repository.deleteConversation(convId)
                .onSuccess {
                    if (_activeConvId.value == convId) _activeConvId.value = null
                    postBanner("Conversation deleted.")
                }
                .onFailure { postBanner(it.localizedMessage ?: "Delete failed.") }
        }
    }

    fun stopChatGeneration() {
        chatJob?.cancel()
        chatJob = null
        _isChatStreaming.value = false
    }

    fun sendChatMessage(rawPrompt: String) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() || _isChatStreaming.value) return
        val profile = userProfile.value ?: run {
            _chatError.value = "Loading your profile… please try again in a moment."
            return
        }
        if (profile.chatsUsed >= profile.effectiveChatLimit) {
            _chatError.value = if (profile.isPlanExpired) {
                "Your ${profile.tier.displayName} plan expired. Renew in Hub or use Free limits (${profile.effectiveChatLimit} chats/month)."
            } else {
                "Monthly chat limit reached (${profile.effectiveChatLimit}). Upgrade your plan in Hub."
            }
            return
        }

        val attachment = _chatAttachment.value
        val modelOpt = if (profile.canUseModel(_selectedModel.value)) _selectedModel.value else AiModelOption.FLASH_LITE
        if (modelOpt != _selectedModel.value) _selectedModel.value = modelOpt
        val historySnapshot = activeMessages.value
        _chatAttachment.value = null
        _chatError.value = null
        _isChatStreaming.value = true
        _streamingReplyText.value = ""

        chatJob = viewModelScope.launch {
            try {
                var convId = _activeConvId.value
                val isFirst = convId == null
                if (convId == null) {
                    val created = repository.createConversation(
                        title = prompt.take(48),
                        modelId = modelOpt.id
                    )
                    convId = created.getOrElse {
                        _chatError.value = it.localizedMessage ?: "Could not create chat."
                        return@launch
                    }
                    _activeConvId.value = convId
                }

                val currentCount = if (isFirst) 0L else historySnapshot.size.toLong()
                repository.addMessage(
                    convId = convId,
                    role = "user",
                    text = prompt,
                    modelId = modelOpt.id,
                    attachmentLabel = attachment?.name,
                    newTitleIfFirst = if (isFirst) prompt.take(48) else null,
                    currentCount = currentCount
                )

                val reply = aiEngine.streamChat(
                    modelOption = modelOpt,
                    history = historySnapshot,
                    userPrompt = prompt,
                    languageMode = _languageMode.value,
                    attachment = attachment,
                    onChunk = { partial -> _streamingReplyText.value = partial }
                )

                if (reply.isNotBlank()) {
                    repository.addMessage(
                        convId = convId,
                        role = "model",
                        text = reply,
                        modelId = modelOpt.id,
                        attachmentLabel = null,
                        newTitleIfFirst = null,
                        currentCount = currentCount + 1L
                    )
                    repository.incrementUsage("chat", profile)
                } else {
                    _chatError.value = "Model returned an empty response."
                }
            } catch (e: TimeoutCancellationException) {
                _chatError.value = "Response timed out. Please try again."
            } catch (e: CancellationException) {
                val partial = _streamingReplyText.value
                val convId = _activeConvId.value
                if (partial.isNotBlank() && convId != null) {
                    repository.addMessage(
                        convId = convId,
                        role = "model",
                        text = "$partial\n\n_(Generation stopped)_",
                        modelId = modelOpt.id,
                        attachmentLabel = null,
                        newTitleIfFirst = null,
                        currentCount = historySnapshot.size.toLong() + 1L
                    )
                }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat failed", e)
                _chatError.value = e.localizedMessage ?: "AI chat failed. Check connection or App Check."
            } finally {
                _isChatStreaming.value = false
                _streamingReplyText.value = ""
            }
        }
    }

    fun regenerateLastResponse() {
        val lastUser = activeMessages.value.lastOrNull { it.role == "user" } ?: return
        sendChatMessage(lastUser.text)
    }

    // --- IMAGE STUDIO ---

    fun setStudioReferenceBitmap(bitmap: Bitmap?) {
        _studioRefBitmap.value = bitmap
    }

    fun generateStudioImage(
        prompt: String,
        style: String,
        aspectRatio: String,
        resolution: String,
        mode: String
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            _studioImageState.value = StudioImageState.Error("Enter a prompt to generate an image.")
            return
        }
        val profile = userProfile.value ?: run {
            _studioImageState.value = StudioImageState.Error("Profile is still loading.")
            return
        }
        if (profile.imagesUsed >= profile.effectiveImageLimit) {
            _studioImageState.value = StudioImageState.Error(
                if (profile.isPlanExpired) {
                    "Your ${profile.tier.displayName} plan expired. Renew in Hub to keep generating."
                } else {
                    "Monthly image limit reached (${profile.effectiveImageLimit}). Upgrade in Hub."
                }
            )
            return
        }
        if (resolution == "2K" && !profile.canUse2K) {
            _studioImageState.value = StudioImageState.Error("2K Ultra resolution requires the Ultra plan. Switch to 1K or upgrade in Hub.")
            return
        }
        val refBmp = if (mode != "Text-to-Image") _studioRefBitmap.value else null
        if (mode != "Text-to-Image" && refBmp == null) {
            _studioImageState.value = StudioImageState.Error("Pick a source image first for $mode mode.")
            return
        }

        viewModelScope.launch {
            _studioImageState.value = StudioImageState.Loading
            try {
                val bitmap = aiEngine.generateImage(
                    prompt = cleanPrompt,
                    style = style,
                    aspectRatioLabel = aspectRatio,
                    resolutionLabel = resolution,
                    mode = mode,
                    referenceBitmap = refBmp
                )
                val savedPath = FileHelper.saveImageInternal(appContext, bitmap)
                repository.saveGeneratedImageRecord(cleanPrompt, style, aspectRatio, resolution, mode, savedPath)
                repository.incrementUsage("image", profile)
                _studioImageState.value = StudioImageState.Success(bitmap, cleanPrompt, savedPath)
            } catch (e: TimeoutCancellationException) {
                _studioImageState.value = StudioImageState.Error("Image generation timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _studioImageState.value = StudioImageState.Error(
                    e.localizedMessage ?: "Image generation failed. Verify Blaze plan / App Check status."
                )
            }
        }
    }

    fun saveBitmapToGallery(bitmap: Bitmap, prompt: String) {
        val result = FileHelper.saveImageToGallery(appContext, bitmap, prompt)
        result.onSuccess { name -> postBanner("Saved to Pictures/AetherAI/$name") }
            .onFailure { postBanner("Failed to save image: ${it.localizedMessage}") }
    }

    // --- VIDEO STORYBOARD PLANNER ---

    fun generateVideoStoryboard(prompt: String, style: String, durationSeconds: Int, aspectRatio: String) {
        val clean = prompt.trim()
        if (clean.isEmpty()) {
            _storyboardError.value = "Describe your video scene first."
            return
        }
        val profile = userProfile.value ?: run {
            _storyboardError.value = "Profile is still loading. Please try again."
            return
        }
        if (profile.videosUsed >= profile.effectiveVideoLimit) {
            _storyboardError.value = if (profile.isPlanExpired) {
                "Your ${profile.tier.displayName} plan expired. Renew in Hub to generate storyboards."
            } else {
                "Monthly video storyboard limit reached (${profile.effectiveVideoLimit}). Upgrade in Hub."
            }
            return
        }
        viewModelScope.launch {
            _isStoryboardLoading.value = true
            _storyboardError.value = null
            try {
                val shots = aiEngine.generateStoryboard(clean, style, durationSeconds, aspectRatio)
                _storyboardShots.value = shots
                repository.incrementUsage("video", profile)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Storyboard failed", e)
                _storyboardError.value = e.localizedMessage ?: "Storyboard generation failed."
            } finally {
                _isStoryboardLoading.value = false
            }
        }
    }

    // --- CODE ASSISTANT ---

    fun stopCodeGeneration() {
        codeJob?.cancel()
        _isCodeLoading.value = false
    }

    fun runCodeAssistant(language: String, mode: String, input: String) {
        if (input.isBlank()) {
            _codeError.value = "Enter a coding prompt or paste code first."
            return
        }
        val profile = userProfile.value ?: run {
            _codeError.value = "Profile is still loading. Please try again."
            return
        }
        if (profile.chatsUsed >= profile.effectiveChatLimit) {
            _codeError.value = if (profile.isPlanExpired) {
                "Your ${profile.tier.displayName} plan expired. Renew in Hub to continue coding with AI."
            } else {
                "Monthly AI turn limit reached (${profile.effectiveChatLimit}). Upgrade in Hub."
            }
            return
        }
        _codeError.value = null
        _codeOutput.value = ""
        _isCodeLoading.value = true
        codeJob = viewModelScope.launch {
            try {
                val result = aiEngine.streamCodeAssistant(language, mode, input.trim()) { partial ->
                    _codeOutput.value = partial
                }
                if (result.isBlank()) _codeError.value = "Empty response returned."
                else repository.incrementUsage("chat", profile)
            } catch (e: TimeoutCancellationException) {
                _codeError.value = "Request timed out. Please retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Code assistant error", e)
                _codeError.value = e.localizedMessage ?: "Code assistant failed."
            } finally {
                _isCodeLoading.value = false
            }
        }
    }

    // --- DOCS ASSISTANT ---

    fun addDocument(doc: AttachedDoc) {
        _attachedDocs.value = (_attachedDocs.value + doc).distinctBy { it.name }.take(5)
    }

    fun removeDocument(name: String) {
        _attachedDocs.value = _attachedDocs.value.filterNot { it.name == name }
    }

    fun runDocsTask(task: String, customQuestion: String = "") {
        val docs = _attachedDocs.value
        if (docs.isEmpty()) {
            _docsError.value = "Upload at least one PDF or TXT file first."
            return
        }
        val profile = userProfile.value ?: run {
            _docsError.value = "Profile is still loading. Please try again."
            return
        }
        if (profile.chatsUsed >= profile.effectiveChatLimit) {
            _docsError.value = if (profile.isPlanExpired) {
                "Your ${profile.tier.displayName} plan expired. Renew in Hub to analyze documents."
            } else {
                "Monthly AI turn limit reached (${profile.effectiveChatLimit}). Upgrade in Hub."
            }
            return
        }
        viewModelScope.launch {
            _isDocsLoading.value = true
            _docsError.value = null
            if (task == "Generate Quiz") _docsQuiz.value = emptyList() else _docsOutput.value = ""
            try {
                if (task == "Generate Quiz") {
                    _docsQuiz.value = aiEngine.generateDocumentQuiz(docs)
                } else {
                    val out = aiEngine.streamDocumentTask(docs, task, customQuestion) { partial ->
                        _docsOutput.value = partial
                    }
                    if (out.isBlank()) _docsError.value = "Empty analysis returned."
                }
                repository.incrementUsage("chat", profile)
            } catch (e: TimeoutCancellationException) {
                _docsError.value = "Analysis timed out. Please try a shorter document or retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Docs task failed", e)
                _docsError.value = e.localizedMessage ?: "Document analysis failed."
            } finally {
                _isDocsLoading.value = false
            }
        }
    }

    // --- HUB, COINS, UPI, GIFTS ---

    fun claimDailyCoins() {
        val profile = userProfile.value ?: return
        viewModelScope.launch {
            repository.claimDailyCoins(profile)
                .onSuccess { postBanner("+10 Virtual Coins added to your wallet!") }
                .onFailure { postBanner(it.localizedMessage ?: "Could not claim coins.") }
        }
    }

    fun updateDisplayName(name: String) {
        viewModelScope.launch {
            repository.updateDisplayName(name)
                .onSuccess { postBanner("Display name updated.") }
                .onFailure { postBanner(it.localizedMessage ?: "Update failed.") }
        }
    }

    fun applyCoupon(rawCode: String) {
        val clean = rawCode.trim().uppercase()
        if (clean.isEmpty()) {
            _couponStatus.value = "Enter a coupon code first."
            return
        }
        viewModelScope.launch {
            _isCheckingCoupon.value = true
            _couponStatus.value = null
            repository.validateCoupon(clean)
                .onSuccess { coupon ->
                    _appliedCoupon.value = coupon
                    _couponStatus.value = "${coupon.code} applied — ${coupon.discountPercent}% off!"
                }
                .onFailure { err ->
                    _appliedCoupon.value = null
                    _couponStatus.value = err.localizedMessage ?: "Invalid coupon."
                }
            _isCheckingCoupon.value = false
        }
    }

    fun clearCoupon() {
        _appliedCoupon.value = null
        _couponStatus.value = null
    }

    fun submitUpiPayment(plan: PlanTier, utr: String, coupon: Coupon? = _appliedCoupon.value) {
        val profile = userProfile.value ?: return
        viewModelScope.launch {
            repository.submitUpiPaymentRequest(profile, plan, utr, coupon)
                .onSuccess {
                    clearCoupon()
                    val couponSuffix = if (coupon != null) " with ${coupon.code}" else ""
                    postBanner("Payment submitted$couponSuffix for admin verification (UTR: ${utr.trim().uppercase()}).")
                }
                .onFailure { postBanner(it.localizedMessage ?: "Submission failed.") }
        }
    }

    fun claimGift(gift: GiftGrant) {
        viewModelScope.launch {
            repository.claimGiftGrant(gift)
                .onSuccess { postBanner("🎉 Free ${PlanTier.fromRaw(gift.plan).displayName} plan activated!") }
                .onFailure { postBanner(it.localizedMessage ?: "Could not claim gift.") }
        }
    }

    // --- ADMIN CONTROLS ---

    fun adminGiftToUser(user: UserProfile, plan: PlanTier, durationDays: Long, note: String) {
        viewModelScope.launch {
            repository.adminGiftSubscriptionToUser(user, plan, durationDays, note)
                .onSuccess { postBanner("Gifted free ${plan.displayName} plan (${durationDays}d) to ${user.email}!") }
                .onFailure { postBanner(it.localizedMessage ?: "Gift failed.") }
        }
    }

    fun adminGiftByEmail(email: String, plan: PlanTier, durationDays: Long, note: String) {
        viewModelScope.launch {
            repository.adminGiftSubscriptionByEmail(email, plan, durationDays, note)
                .onSuccess { postBanner("Gift issued to $email for free ${plan.displayName} (${durationDays}d)!") }
                .onFailure { postBanner(it.localizedMessage ?: "Gift failed.") }
        }
    }

    fun adminRevokeGift(giftId: String) {
        viewModelScope.launch {
            repository.adminRevokeGift(giftId)
                .onSuccess { postBanner("Gift revoked.") }
                .onFailure { postBanner(it.localizedMessage ?: "Revoke failed.") }
        }
    }

    fun adminSetPlan(user: UserProfile, plan: PlanTier) {
        viewModelScope.launch {
            repository.adminSetUserPlan(user, plan)
                .onSuccess { postBanner("Updated ${user.displayName} to ${plan.displayName}.") }
                .onFailure { postBanner(it.localizedMessage ?: "Update failed.") }
        }
    }

    fun adminAddCoins(user: UserProfile, delta: Long) {
        viewModelScope.launch {
            repository.adminAddCoins(user, delta)
                .onSuccess { postBanner("Adjusted ${user.displayName}'s coins by +$delta.") }
                .onFailure { postBanner(it.localizedMessage ?: "Coin adjustment failed.") }
        }
    }

    fun adminReviewPayment(payment: PaymentRequest, approve: Boolean, note: String) {
        viewModelScope.launch {
            repository.adminReviewPayment(payment, approve, note)
                .onSuccess {
                    val label = if (approve) "Approved & upgraded plan!" else "Payment rejected."
                    postBanner(label)
                }
                .onFailure { postBanner(it.localizedMessage ?: "Review failed.") }
        }
    }

    fun adminPublishAnnouncement(title: String, message: String) {
        if (title.isBlank() || message.isBlank()) {
            postBanner("Enter both title and message.")
            return
        }
        viewModelScope.launch {
            repository.adminPublishAnnouncement(title, message)
                .onSuccess { postBanner("Announcement published to all users.") }
                .onFailure { postBanner(it.localizedMessage ?: "Publish failed.") }
        }
    }

    fun adminDeleteAnnouncement(id: String) {
        viewModelScope.launch {
            repository.adminDeleteAnnouncement(id)
                .onSuccess { postBanner("Announcement deleted.") }
                .onFailure { postBanner(it.localizedMessage ?: "Delete failed.") }
        }
    }

    fun adminCreateCoupon(code: String, discountPercent: Long, maxUses: Long) {
        viewModelScope.launch {
            repository.adminCreateCoupon(code, discountPercent, maxUses)
                .onSuccess { postBanner("Coupon ${code.trim().uppercase()} created (${discountPercent}% off).") }
                .onFailure { postBanner(it.localizedMessage ?: "Could not create coupon.") }
        }
    }

    fun adminToggleCoupon(code: String, active: Boolean) {
        viewModelScope.launch {
            repository.adminToggleCoupon(code, active)
                .onSuccess { postBanner("Coupon $code ${if (active) "activated" else "paused"}.") }
                .onFailure { postBanner(it.localizedMessage ?: "Coupon update failed.") }
        }
    }

    fun adminDeleteCoupon(code: String) {
        viewModelScope.launch {
            repository.adminDeleteCoupon(code)
                .onSuccess { postBanner("Coupon $code deleted.") }
                .onFailure { postBanner(it.localizedMessage ?: "Coupon delete failed.") }
        }
    }

    companion object {
        fun provideFactory(context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val appCtx = context.applicationContext
                MainViewModel(
                    appContext = appCtx,
                    repository = AetherRepository(appCtx),
                    aiEngine = AiEngine()
                )
            }
        }
    }
}
