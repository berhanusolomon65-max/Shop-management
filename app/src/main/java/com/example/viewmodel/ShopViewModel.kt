package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AccountStatus
import com.example.data.ActivityLog
import com.example.data.ApprovalStatus
import com.example.data.AttendanceRecord
import com.example.data.CreditDirection
import com.example.data.CreditRecord
import com.example.data.InventoryItem
import com.example.data.LocationType
import com.example.data.PaymentMethod
import com.example.data.SaleRecord
import com.example.data.Shop
import com.example.data.ShopRepository
import com.example.data.StaffSession
import com.example.data.StockLocation
import com.example.data.TaskPriority
import com.example.data.TaskStatus
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.WorkerAccount
import com.example.data.WorkerTask
import com.example.util.AppSessionPrefs
import com.example.util.NotificationHelper
import com.example.util.SecurityUtils
import com.example.util.SessionPreferenceStore
import com.example.util.formatEtb
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ShopViewModel(
    private val repository: ShopRepository,
    private val appContext: Context,
    private val currentUserId: String,
    private val userDisplayName: String,
    private val signedInEmail: String? = null
) : ViewModel() {

    private val _activeShopId = MutableStateFlow<String?>(null)
    val activeShopId: StateFlow<String?> = _activeShopId.asStateFlow()

    private val _bootstrapError = MutableStateFlow<String?>(null)
    val bootstrapError: StateFlow<String?> = _bootstrapError.asStateFlow()

    private val _isBootstrapping = MutableStateFlow(true)
    val isBootstrapping: StateFlow<Boolean> = _isBootstrapping.asStateFlow()

    private val _staffSession = MutableStateFlow<StaffSession>(
        StaffSession.Admin(currentUserId, userDisplayName.ifBlank { "Admin" })
    )
    val staffSession: StateFlow<StaffSession> = _staffSession.asStateFlow()

    private val _isAmharic = MutableStateFlow(false)
    val isAmharic: StateFlow<Boolean> = _isAmharic.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _sessionPrefs = MutableStateFlow(AppSessionPrefs())
    val sessionPrefs: StateFlow<AppSessionPrefs> = _sessionPrefs.asStateFlow()

    private val _isCheckingSession = MutableStateFlow(true)
    val isCheckingSession: StateFlow<Boolean> = _isCheckingSession.asStateFlow()

    private val _isSessionUnlocked = MutableStateFlow(false)
    val isSessionUnlocked: StateFlow<Boolean> = _isSessionUnlocked.asStateFlow()

    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()

    private val _lastActivityMillis = MutableStateFlow(System.currentTimeMillis())
    val lastActivityMillis: StateFlow<Long> = _lastActivityMillis.asStateFlow()
    private var lastPersistedActivityMillis = 0L

    private fun <T> observeShopScoped(
        label: String,
        streamFactory: (String) -> Flow<T>
    ): StateFlow<UiState<T>> {
        return _activeShopId
            .filterNotNull()
            .flatMapLatest { shopId -> streamFactory(shopId) }
            .map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = UiState.Loading
            )
    }

    val userProfileState: StateFlow<UiState<UserProfile?>> = _activeShopId
        .filterNotNull()
        .flatMapLatest { repository.observeUserProfile(currentUserId) }
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing userProfile", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load user profile"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    val shopState: StateFlow<UiState<Shop?>> = observeShopScoped("shop") { repository.observeShop(it) }
    val locationsState: StateFlow<UiState<List<StockLocation>>> = observeShopScoped("locations") { repository.observeLocations(it) }
    val itemsState: StateFlow<UiState<List<InventoryItem>>> = observeShopScoped("items") { repository.observeItems(it) }
    val salesState: StateFlow<UiState<List<SaleRecord>>> = observeShopScoped("sales") { repository.observeSales(it) }
    val creditsState: StateFlow<UiState<List<CreditRecord>>> = observeShopScoped("credits") { repository.observeCredits(it) }
    val workersState: StateFlow<UiState<List<WorkerAccount>>> = observeShopScoped("workers") { repository.observeWorkers(it) }
    val tasksState: StateFlow<UiState<List<WorkerTask>>> = observeShopScoped("tasks") { repository.observeTasks(it) }
    val attendanceState: StateFlow<UiState<List<AttendanceRecord>>> = observeShopScoped("attendance") { repository.observeAttendance(it) }
    val activitiesState: StateFlow<UiState<List<ActivityLog>>> = shopState
        .flatMapLatest { sState ->
            val shop = (sState as? UiState.Success)?.data
            if (shop != null && currentUserId in shop.effectiveAdminUids) {
                repository.observeActivities(shop.id, shop.ownerId, currentUserId)
                    .map<List<ActivityLog>, UiState<List<ActivityLog>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing activities", rootError)
                        emit(UiState.Error(rootError.message ?: "Failed to load activities"))
                    }
            } else {
                kotlinx.coroutines.flow.flowOf(UiState.Success(emptyList()))
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = UiState.Loading
        )

    private var preferredWorkerId: String? = null
    private var lastRestoredRoleApplied = false
    private var seededActivityShopId: String? = null
    private val knownActivityIds = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            val initialPrefs = SessionPreferenceStore.getPrefs(appContext)
            _sessionPrefs.value = initialPrefs
            val autoUnlock = SessionPreferenceStore.shouldAutoUnlockOnLaunch(initialPrefs)
            if (autoUnlock) {
                _isSessionUnlocked.value = true
                _lastActivityMillis.value = System.currentTimeMillis()
                if (initialPrefs.savedRoleType == SessionPreferenceStore.ROLE_WORKER && initialPrefs.savedWorkerId.isNotBlank()) {
                    preferredWorkerId = initialPrefs.savedWorkerId
                }
            } else {
                _isSessionUnlocked.value = false
            }
            _isCheckingSession.value = false

            SessionPreferenceStore.observePrefs(appContext).collect { prefs ->
                _sessionPrefs.value = prefs
            }
        }

        bootstrap()
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(shopState, workersState, userProfileState) { sState, wState, uState ->
                val shop = (sState as? UiState.Success)?.data
                val workers = (wState as? UiState.Success)?.data ?: emptyList()
                val profile = (uState as? UiState.Success)?.data
                Triple(shop, workers, profile)
            }.collect { (shop, workers, profile) ->
                if (shop != null) {
                    if (shop.ownerId == currentUserId &&
                        (shop.memberUids.size > 1 || shop.effectiveAdminUids.size > 1)
                    ) {
                        repository.syncMemberUidsAcrossShop(shop)
                    }
                    // Apply Remember Me saved role once workers/shop have loaded on startup
                    if (!lastRestoredRoleApplied && _isSessionUnlocked.value) {
                        val saved = _sessionPrefs.value
                        if (saved.rememberMe && saved.savedRoleType == SessionPreferenceStore.ROLE_WORKER && saved.savedWorkerId.isNotBlank()) {
                            val w = workers.firstOrNull { it.id == saved.savedWorkerId }
                            if (w != null) {
                                _staffSession.value = StaffSession.Worker(w)
                                lastRestoredRoleApplied = true
                            }
                        } else if (saved.rememberMe && saved.savedRoleType == SessionPreferenceStore.ROLE_ADMIN && shop.ownerId == currentUserId) {
                            val adminName = profile?.displayName?.takeIf { it.isNotBlank() } ?: userDisplayName.ifBlank { "Admin" }
                            _staffSession.value = StaffSession.Admin(currentUserId, adminName)
                            lastRestoredRoleApplied = true
                        }
                    }

                    // Ensure non-owner Google accounts never show up as Admin, and refresh active worker permissions live
                    if (shop.ownerId != currentUserId) {
                        val matched = preferredWorkerId?.let { wid ->
                            workers.firstOrNull { it.id == wid }
                        } ?: workers.firstOrNull { it.linkedUid == currentUserId }
                        if (matched != null) {
                            _staffSession.value = StaffSession.Worker(matched)
                        } else if (_staffSession.value is StaffSession.Admin) {
                            _staffSession.value = StaffSession.Worker(
                                WorkerAccount(
                                    id = currentUserId,
                                    shopId = shop.id,
                                    ownerId = shop.ownerId,
                                    fullName = userDisplayName.ifBlank { "Worker" },
                                    username = "worker"
                                )
                            )
                        }
                    } else {
                        val currentSession = _staffSession.value
                        if (currentSession is StaffSession.Worker) {
                            workers.firstOrNull { it.id == currentSession.worker.id }?.let { fresh ->
                                _staffSession.value = StaffSession.Worker(fresh)
                            }
                        } else if (currentSession is StaffSession.Admin && profile != null) {
                            val latestName = profile.displayName.trim()
                            if (latestName.isNotEmpty() && latestName != currentSession.displayName) {
                                _staffSession.value = currentSession.copy(displayName = latestName)
                            }
                        }
                    }
                }
            }
        }

        // Trigger OS notification bar alerts for newly arriving pending worker activities
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(shopState, activitiesState, staffSession) { sState, aState, session ->
                Triple(sState, aState, session)
            }.collect { (sState, aState, session) ->
                val shop = (sState as? UiState.Success)?.data ?: return@collect
                val acts = (aState as? UiState.Success)?.data ?: return@collect
                if (seededActivityShopId != shop.id) {
                    knownActivityIds.clear()
                    knownActivityIds.addAll(acts.map { it.id })
                    seededActivityShopId = shop.id
                } else {
                    val fresh = acts.filter { it.id !in knownActivityIds }
                    if (fresh.isNotEmpty()) {
                        knownActivityIds.addAll(fresh.map { it.id })
                        if (session.isAdminSession) {
                            fresh.filter {
                                it.parsedApprovalStatus == ApprovalStatus.PENDING &&
                                    it.actorId != session.actorId
                            }.forEach { log ->
                                val amountText = if (log.amount > 0.0) formatEtb(log.amount, _isAmharic.value) else null
                                NotificationHelper.showWorkerActivityNotification(
                                    context = appContext,
                                    activityId = log.id,
                                    actorName = log.actorName,
                                    summary = log.summary,
                                    amountText = amountText,
                                    isAmharic = _isAmharic.value
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun bootstrap() {
        viewModelScope.launch {
            _isBootstrapping.value = true
            _bootstrapError.value = null
            repository.bootstrapOrLoadShop(userDisplayName).fold(
                onSuccess = { state ->
                    if (preferredWorkerId == null) {
                        preferredWorkerId = state.activeWorkerId
                    }
                    _activeShopId.value = state.shopId
                    _isBootstrapping.value = false
                },
                onFailure = { err ->
                    _bootstrapError.value = err.localizedMessage ?: "Failed to initialize shop workspace"
                    _isBootstrapping.value = false
                }
            )
        }
    }

    fun clearLoginError() {
        _loginError.value = null
    }

    fun loginWithCredentials(
        identifierRaw: String,
        password: String,
        rememberMe: Boolean,
        shop: Shop?,
        workers: List<WorkerAccount>,
        userProfile: UserProfile?
    ) {
        val cleanId = identifierRaw.trim()
        if (cleanId.isEmpty() || password.isEmpty()) {
            _loginError.value = if (_isAmharic.value) {
                "እባክዎ ኢሜይል/ስም/Username እና ፓስዎርድ ያስገቡ"
            } else {
                "Please enter your email/name/username and password"
            }
            return
        }

        val inputHash = SecurityUtils.sha256(password)
        val inputDigits = cleanId.filter(Char::isDigit)

        // 1. Check matching Worker in current shop first (matches username, email, fullName, or phone)
        val candidateWorkers = workers.filter {
            it.username.trim().equals(cleanId, ignoreCase = true) ||
                (it.email?.trim()?.equals(cleanId, ignoreCase = true) == true) ||
                it.fullName.trim().equals(cleanId, ignoreCase = true) ||
                (inputDigits.length >= 6 && it.phone?.filter(Char::isDigit) == inputDigits)
        }
        val matchedWorker = candidateWorkers.firstOrNull { it.passcodeHash == inputHash }
            ?: candidateWorkers.firstOrNull()

        if (matchedWorker != null) {
            if (inputHash != matchedWorker.passcodeHash) {
                _loginError.value = if (_isAmharic.value) "የሰራተኛው ፓስዎርድ የተሳሳተ ነው" else "Incorrect password"
                return
            }
            if (matchedWorker.parsedStatus == AccountStatus.INACTIVE) {
                _loginError.value = if (_isAmharic.value) {
                    "ይህ የሰራተኛ አካውንት በአድሚን ተዘግቷል (Access OFF)"
                } else {
                    "This worker account is currently turned OFF by Admin"
                }
                return
            }
            viewModelScope.launch {
                val now = System.currentTimeMillis()
                preferredWorkerId = matchedWorker.id
                _staffSession.value = StaffSession.Worker(matchedWorker)
                _lastActivityMillis.value = now
                SessionPreferenceStore.saveUnlockedSession(
                    context = appContext,
                    rememberMe = rememberMe,
                    identifier = cleanId,
                    roleType = SessionPreferenceStore.ROLE_WORKER,
                    workerId = matchedWorker.id,
                    nowMillis = now
                )
                lastRestoredRoleApplied = true
                _loginError.value = null
                _isSessionUnlocked.value = true
            }
            return
        }

        // 2. Check Admin owner login (but first check remote email invite if this is a brand-new empty shop)
        if (shop != null && shop.ownerId == currentUserId) {
            val adminIdentifiers = listOfNotNull(
                userProfile?.email,
                signedInEmail,
                userProfile?.displayName,
                userDisplayName,
                "admin"
            ).map { it.trim().lowercase() }.filter { it.isNotEmpty() }

            if (cleanId.lowercase() in adminIdentifiers) {
                val adminName = userProfile?.displayName?.takeIf { it.isNotBlank() } ?: userDisplayName.ifBlank { "Admin" }
                val adminSession = StaffSession.Admin(currentUserId, adminName)

                if (shop.adminPinHash.isBlank()) {
                    if (password.length < 4) {
                        _loginError.value = if (_isAmharic.value) {
                            "የአድሚን ፓስዎርድ ቢያንስ 4 ፊደል ወይም ቁጥር መሆን አለበት"
                        } else {
                            "Admin password must be at least 4 characters"
                        }
                        return
                    }
                    viewModelScope.launch {
                        _isBusy.value = true
                        // If a worker/co-admin signed in on a fresh device, check if their email has a shop invite first
                        if (workers.isEmpty() && cleanId.contains("@")) {
                            val joined = repository.tryJoinEmailInviteIfMatches(cleanId, password, userDisplayName)
                            if (joined != null) {
                                val w = joined.worker
                                if (w != null && w.parsedStatus == AccountStatus.INACTIVE) {
                                    _isBusy.value = false
                                    _loginError.value = if (_isAmharic.value) {
                                        "ይህ የሰራተኛ አካውንት በአድሚን ተዘግቷል (Access OFF)"
                                    } else {
                                        "Your worker account is currently turned OFF by Admin"
                                    }
                                    return@launch
                                }
                                val now = System.currentTimeMillis()
                                preferredWorkerId = w?.id
                                w?.let { _staffSession.value = StaffSession.Worker(it) }
                                _activeShopId.value = joined.shopId
                                _lastActivityMillis.value = now
                                SessionPreferenceStore.saveUnlockedSession(
                                    context = appContext,
                                    rememberMe = rememberMe,
                                    identifier = cleanId,
                                    roleType = SessionPreferenceStore.ROLE_WORKER,
                                    workerId = w?.id.orEmpty(),
                                    nowMillis = now
                                )
                                lastRestoredRoleApplied = true
                                _isBusy.value = false
                                _loginError.value = null
                                _isSessionUnlocked.value = true
                                return@launch
                            }
                        }

                        val emailToSave = cleanId.takeIf { it.contains("@") } ?: userProfile?.email ?: signedInEmail
                        repository.updateAdminAccountProfile(
                            shop = shop,
                            displayName = adminName,
                            email = emailToSave,
                            phone = userProfile?.phone,
                            newPassword = password,
                            actor = adminSession
                        ).fold(
                            onSuccess = {
                                val now = System.currentTimeMillis()
                                _staffSession.value = adminSession
                                _lastActivityMillis.value = now
                                SessionPreferenceStore.saveUnlockedSession(
                                    context = appContext,
                                    rememberMe = rememberMe,
                                    identifier = cleanId,
                                    roleType = SessionPreferenceStore.ROLE_ADMIN,
                                    workerId = "",
                                    nowMillis = now
                                )
                                lastRestoredRoleApplied = true
                                _isBusy.value = false
                                _loginError.value = null
                                _isSessionUnlocked.value = true
                                _snackbarMessage.value = if (_isAmharic.value) {
                                    "የአድሚን ፓስዎርድ ተቀምጦ ገብተዋል"
                                } else {
                                    "Admin password saved & logged in"
                                }
                            },
                            onFailure = { err ->
                                _isBusy.value = false
                                _loginError.value = err.localizedMessage ?: "Failed to save Admin password"
                            }
                        )
                    }
                    return
                } else {
                    if (inputHash != shop.adminPinHash) {
                        _loginError.value = if (_isAmharic.value) {
                            "የአድሚን ፓስዎርድ የተሳሳተ ነው"
                        } else {
                            "Incorrect Admin password"
                        }
                        return
                    }
                    viewModelScope.launch {
                        val now = System.currentTimeMillis()
                        _staffSession.value = adminSession
                        _lastActivityMillis.value = now
                        SessionPreferenceStore.saveUnlockedSession(
                            context = appContext,
                            rememberMe = rememberMe,
                            identifier = cleanId,
                            roleType = SessionPreferenceStore.ROLE_ADMIN,
                            workerId = "",
                            nowMillis = now
                        )
                        lastRestoredRoleApplied = true
                        _loginError.value = null
                        _isSessionUnlocked.value = true
                    }
                    return
                }
            }
        }

        // 3. Remote worker device or new phone login via email invite lookup online
        if (cleanId.contains("@")) {
            viewModelScope.launch {
                _isBusy.value = true
                repository.joinShopWithInvite("", cleanId, password, userDisplayName).fold(
                    onSuccess = { res ->
                        val w = res.worker
                        if (w != null && w.parsedStatus == AccountStatus.INACTIVE) {
                            _isBusy.value = false
                            _loginError.value = if (_isAmharic.value) {
                                "ይህ የሰራተኛ አካውንት በአድሚን ተዘግቷል (Access OFF)"
                            } else {
                                "Your worker account is currently turned OFF by Admin"
                            }
                            return@fold
                        }
                        val now = System.currentTimeMillis()
                        preferredWorkerId = w?.id
                        w?.let { _staffSession.value = StaffSession.Worker(it) }
                        _activeShopId.value = res.shopId
                        _lastActivityMillis.value = now
                        SessionPreferenceStore.saveUnlockedSession(
                            context = appContext,
                            rememberMe = rememberMe,
                            identifier = cleanId,
                            roleType = SessionPreferenceStore.ROLE_WORKER,
                            workerId = w?.id.orEmpty(),
                            nowMillis = now
                        )
                        lastRestoredRoleApplied = true
                        _isBusy.value = false
                        _loginError.value = null
                        _isSessionUnlocked.value = true
                    },
                    onFailure = { err ->
                        _isBusy.value = false
                        _loginError.value = err.localizedMessage ?: if (_isAmharic.value) {
                            "ኢሜይል ወይም ፓስዎርድ ትክክል አይደለም"
                        } else {
                            "Email or password did not match"
                        }
                    }
                )
            }
        } else {
            _loginError.value = if (_isAmharic.value) {
                "የሚመሳሰል መለያ አልተገኘም። ስምዎን፣ ኢሜይልዎን ወይም Invite Code ይጠቀሙ።"
            } else {
                "Account not found. Check your Name/Email/Username or use Join Shop with Invite Code."
            }
        }
    }

    fun lockAppSession(expired: Boolean = false, clearRemembered: Boolean = false) {
        viewModelScope.launch {
            _isSessionUnlocked.value = false
            SessionPreferenceStore.lockSession(appContext, clearRemembered = clearRemembered)
            if (expired) {
                _loginError.value = if (_isAmharic.value) {
                    "ስልኩ ስለተዘጋ ወይም የመቆለፊያ ሰዓቱ ስለደረሰ አፑ ተቆልፏል። እባክዎ እንደገና ይግቡ።"
                } else {
                    "App auto-locked for security. Please sign in again."
                }
            }
        }
    }

    fun setAutoLogoutMinutes(minutes: Int) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            _lastActivityMillis.value = now
            lastPersistedActivityMillis = now
            SessionPreferenceStore.setAutoLogoutMinutes(appContext, minutes, now)
            _snackbarMessage.value = if (_isAmharic.value) {
                "አውቶማቲክ መቆለፊያ: ${SessionPreferenceStore.formatAutoLogoutOption(minutes, true)}"
            } else {
                "Auto-lock set: ${SessionPreferenceStore.formatAutoLogoutOption(minutes, false)}"
            }
        }
    }

    fun setLockOnScreenOff(enabled: Boolean) {
        viewModelScope.launch {
            SessionPreferenceStore.setLockOnScreenOff(appContext, enabled)
            _snackbarMessage.value = if (_isAmharic.value) {
                if (enabled) "ስክሪን ሲጠፋ ወዲያው መቆለፊያ በርቷል" else "ስክሪን ሲጠፋ ወዲያው መቆለፊያ ጠፍቷል"
            } else {
                if (enabled) "Lock on screen off enabled" else "Lock on screen off disabled"
            }
        }
    }

    fun onScreenTurnedOff() {
        if (_isSessionUnlocked.value && _sessionPrefs.value.lockOnScreenOff) {
            lockAppSession(expired = true)
        }
    }

    fun recordUserInteraction() {
        val now = System.currentTimeMillis()
        if (now - _lastActivityMillis.value >= 2_000L) {
            _lastActivityMillis.value = now
        }
        if (now - lastPersistedActivityMillis >= 10_000L) {
            lastPersistedActivityMillis = now
            viewModelScope.launch {
                SessionPreferenceStore.updateActivityTimestamp(appContext, now)
            }
        }
    }

    fun checkAutoLogoutExpiration() {
        if (!_isSessionUnlocked.value) return
        val timeoutMin = _sessionPrefs.value.autoLogoutMinutes
        if (SessionPreferenceStore.isSessionExpired(timeoutMin, _lastActivityMillis.value, System.currentTimeMillis())) {
            lockAppSession(expired = true)
        }
    }

    fun toggleLanguage() {
        _isAmharic.value = !_isAmharic.value
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun switchToAdmin(password: String, shop: Shop?): Boolean {
        if (shop == null) return false
        if (shop.ownerId != currentUserId) {
            _snackbarMessage.value = if (_isAmharic.value) {
                "የአድሚን መለያ መክፈት የሚችለው የሱቁ ባለቤት ብቻ ነው"
            } else {
                "Only the shop owner Google account can unlock Admin mode"
            }
            return false
        }
        val pwHash = shop.adminPinHash
        if (pwHash.isNotBlank() && SecurityUtils.sha256(password) != pwHash) {
            _snackbarMessage.value = if (_isAmharic.value) {
                "የአድሚን ፓስዎርድ የተሳሳተ ነው"
            } else {
                "Incorrect Admin password"
            }
            return false
        }
        val profileName = (userProfileState.value as? UiState.Success)?.data?.displayName?.takeIf { it.isNotBlank() }
            ?: userDisplayName.ifBlank { "Admin" }
        _staffSession.value = StaffSession.Admin(currentUserId, profileName)
        _snackbarMessage.value = if (_isAmharic.value) "ወደ አድሚን ተቀይሯል" else "Switched to Admin"
        return true
    }

    fun switchToWorker(identifier: String, password: String, workers: List<WorkerAccount>): Boolean {
        val clean = identifier.trim()
        val inputHash = SecurityUtils.sha256(password)
        val candidates = workers.filter {
            (it.username.trim().equals(clean, ignoreCase = true) ||
                (it.email?.trim()?.equals(clean, ignoreCase = true) == true) ||
                it.fullName.trim().equals(clean, ignoreCase = true)) &&
                it.parsedStatus == AccountStatus.ACTIVE
        }
        val match = candidates.firstOrNull { it.passcodeHash == inputHash } ?: candidates.firstOrNull()
        if (match == null) {
            _snackbarMessage.value = if (_isAmharic.value) {
                "ንቁ የሰራተኛ ስም፣ ኢሜይል ወይም Username አልተገኘም"
            } else {
                "Active worker name, email, or username not found"
            }
            return false
        }
        if (inputHash != match.passcodeHash) {
            _snackbarMessage.value = if (_isAmharic.value) "የሰራተኛው ፓስዎርድ የተሳሳተ ነው" else "Incorrect worker password"
            return false
        }
        _staffSession.value = StaffSession.Worker(match)
        _snackbarMessage.value = if (_isAmharic.value) "እንደ ${match.fullName} ገብተዋል" else "Logged in as ${match.fullName}"
        return true
    }

    fun joinShopWithInvite(inviteCode: String, username: String, password: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.joinShopWithInvite(inviteCode, username, password, userDisplayName).fold(
                onSuccess = { res ->
                    preferredWorkerId = res.worker?.id
                    res.worker?.let { _staffSession.value = StaffSession.Worker(it) }
                    _activeShopId.value = res.shopId
                    val now = System.currentTimeMillis()
                    _lastActivityMillis.value = now
                    SessionPreferenceStore.saveUnlockedSession(
                        context = appContext,
                        rememberMe = _sessionPrefs.value.rememberMe,
                        identifier = username.trim(),
                        roleType = SessionPreferenceStore.ROLE_WORKER,
                        workerId = res.worker?.id.orEmpty(),
                        nowMillis = now
                    )
                    _isSessionUnlocked.value = true
                    _loginError.value = null
                    _isBusy.value = false
                    _snackbarMessage.value = "Joined shop workspace as ${res.worker?.fullName ?: username}!"
                    onDone(true)
                },
                onFailure = { err ->
                    _isBusy.value = false
                    _snackbarMessage.value = err.localizedMessage ?: "Could not join shop"
                    onDone(false)
                }
            )
        }
    }

    fun updateShopSettings(shop: Shop, name: String, adminPin: String?, onDone: () -> Unit = {}) {
        runMutation("Settings saved", onDone) {
            repository.updateShopSettings(shop, name, adminPin)
        }
    }

    fun updateAdminProfile(
        shop: Shop,
        displayName: String,
        email: String?,
        phone: String?,
        newPassword: String?,
        onDone: () -> Unit = {}
    ) {
        val session = _staffSession.value
        val successMsg = if (_isAmharic.value) {
            "የአድሚን መገለጫ እና ፓስዎርድ ተቀምጧል"
        } else {
            "Admin profile & password saved"
        }
        runMutation(successMsg, {
            if (session is StaffSession.Admin) {
                val cleanName = displayName.trim()
                if (cleanName.isNotEmpty()) {
                    _staffSession.value = session.copy(displayName = cleanName)
                }
            }
            onDone()
        }) {
            repository.updateAdminAccountProfile(shop, displayName, email, phone, newPassword, session)
        }
    }

    fun verifyAndResetShopData(
        shop: Shop,
        userProfile: UserProfile?,
        emailInput: String,
        passwordInput: String,
        includeWorkers: Boolean,
        onError: (String) -> Unit,
        onDone: () -> Unit
    ) {
        if (shop.ownerId != currentUserId || _staffSession.value !is StaffSession.Admin) {
            onError(
                if (_isAmharic.value) "የሱቅ መረጃን ማጽዳት የሚችለው ዋናው ባለቤት ብቻ ነው"
                else "Only the primary Shop Owner can reset shop data"
            )
            return
        }
        val cleanEmail = emailInput.trim().lowercase()
        val cleanPass = passwordInput
        if (cleanEmail.isBlank() || cleanPass.isBlank()) {
            onError(
                if (_isAmharic.value) "እባክዎ ኢሜይልዎን እና የአድሚን ፓስዎርድዎን ያስገቡ"
                else "Please enter both your Email and Admin Password"
            )
            return
        }
        val knownOwnerEmails = listOfNotNull(userProfile?.email, signedInEmail)
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
        val emailMatches = if (knownOwnerEmails.isNotEmpty()) {
            cleanEmail in knownOwnerEmails
        } else {
            cleanEmail.contains("@")
        }
        if (!emailMatches) {
            onError(
                if (_isAmharic.value) "ያስገቡት ኢሜይል ከባለቤቱ ኢሜይል ጋር አይመሳሰልም"
                else "Email does not match the Shop Owner email"
            )
            return
        }
        if (shop.adminPinHash.isBlank()) {
            onError(
                if (_isAmharic.value) "መጀመሪያ በ Profile Settings ውስጥ የአድሚን ፓስዎርድ ያስቀምጡ"
                else "Set an Admin Password in Profile Settings before resetting data"
            )
            return
        }
        if (SecurityUtils.sha256(cleanPass) != shop.adminPinHash) {
            onError(
                if (_isAmharic.value) "የአድሚን ፓስዎርድ የተሳሳተ ነው"
                else "Incorrect Admin Password"
            )
            return
        }
        val msg = if (_isAmharic.value) {
            "ሁሉም የሱቅ መረጃ ተሰርዟል! አዲስ መጀመር ይችላሉ።"
        } else {
            "All shop data has been reset! Ready for a clean start."
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.resetAllShopData(shop, includeWorkers, _staffSession.value).fold(
                onSuccess = {
                    _isBusy.value = false
                    _snackbarMessage.value = msg
                    onDone()
                },
                onFailure = { err ->
                    _isBusy.value = false
                    onError(err.localizedMessage ?: "Reset failed")
                }
            )
        }
    }

    fun addLocation(shop: Shop, name: String, type: LocationType, description: String?, onDone: () -> Unit = {}) {
        runMutation("Location '$name' added", onDone) {
            repository.addLocation(shop, name, type, description, _staffSession.value)
        }
    }

    fun deleteLocation(shop: Shop, location: StockLocation) {
        runMutation("Deleted '${location.name}'") {
            repository.deleteLocation(shop, location, _staffSession.value)
        }
    }

    fun addItem(
        shop: Shop,
        location: StockLocation,
        name: String,
        brand: String?,
        category: String?,
        quantity: Long,
        costPrice: Double,
        defaultSellingPrice: Double,
        lowStockThreshold: Long,
        onDone: () -> Unit = {}
    ) {
        runMutation("Added '$name' to ${location.name}", onDone) {
            repository.addItem(
                shop, location, name, brand, category,
                quantity, costPrice, defaultSellingPrice, lowStockThreshold,
                _staffSession.value
            )
        }
    }

    fun updateItem(
        shop: Shop,
        item: InventoryItem,
        name: String,
        brand: String?,
        quantity: Long,
        costPrice: Double,
        defaultSellingPrice: Double,
        lowStockThreshold: Long,
        onDone: () -> Unit = {}
    ) {
        runMutation("Updated '${name}'", onDone) {
            repository.updateItem(
                shop, item, name, brand, quantity, costPrice,
                defaultSellingPrice, lowStockThreshold, _staffSession.value
            )
        }
    }

    fun deleteItem(shop: Shop, item: InventoryItem) {
        runMutation("Deleted '${item.name}'") {
            repository.deleteItem(shop, item, _staffSession.value)
        }
    }

    fun transferItem(
        shop: Shop,
        sourceItem: InventoryItem,
        targetLocation: StockLocation,
        existingTargetItem: InventoryItem?,
        qty: Long,
        onDone: () -> Unit = {}
    ) {
        runMutation("Transferred $qty × ${sourceItem.name} to ${targetLocation.name}", onDone) {
            repository.transferItem(shop, sourceItem, targetLocation, existingTargetItem, qty, _staffSession.value)
        }
    }

    fun recordSale(
        shop: Shop,
        item: InventoryItem,
        locationType: LocationType,
        quantity: Long,
        unitSellingPrice: Double,
        paymentMethod: PaymentMethod,
        customerNameOptional: String?,
        onDone: () -> Unit = {}
    ) {
        val successText = if (_isAmharic.value) {
            "ሽያጭ ተመዝግቧል! ($quantity × ${item.name})"
        } else {
            "Sale recorded! ($quantity × ${item.name})"
        }
        runMutation(successText, onDone) {
            repository.recordSale(
                shop, item, locationType, quantity,
                unitSellingPrice, paymentMethod, customerNameOptional,
                _staffSession.value
            )
        }
    }

    fun deleteSale(shop: Shop, sale: SaleRecord) {
        runMutation("Sale record deleted") {
            repository.deleteSale(shop, sale, _staffSession.value)
        }
    }

    fun addCredit(
        shop: Shop,
        direction: CreditDirection,
        personName: String,
        itemName: String,
        quantity: Long,
        totalAmount: Double,
        paidAmount: Double,
        notes: String?,
        creditEpochMillis: Long = System.currentTimeMillis(),
        onDone: () -> Unit = {}
    ) {
        runMutation("Credit saved for $personName", onDone) {
            repository.addCredit(
                shop, direction, personName, itemName,
                quantity, totalAmount, paidAmount, notes,
                _staffSession.value, creditEpochMillis
            )
        }
    }

    fun recordCreditPayment(shop: Shop, credit: CreditRecord, amount: Double, onDone: () -> Unit = {}) {
        runMutation("Payment recorded for ${credit.personName}", onDone) {
            repository.recordCreditPayment(shop, credit, amount, _staffSession.value)
        }
    }

    fun addMoreToCredit(
        shop: Shop,
        credit: CreditRecord,
        addQuantity: Long,
        addAmount: Double,
        note: String?,
        onDone: () -> Unit = {}
    ) {
        runMutation("Added more credit for ${credit.personName}", onDone) {
            repository.addMoreToCredit(shop, credit, addQuantity, addAmount, note, _staffSession.value)
        }
    }

    fun deleteCredit(shop: Shop, credit: CreditRecord) {
        runMutation("Credit deleted") {
            repository.deleteCredit(shop, credit, _staffSession.value)
        }
    }

    fun addWorker(
        shop: Shop,
        fullName: String,
        username: String,
        email: String?,
        password: String,
        roleTitle: String,
        phone: String?,
        grantAdmin: Boolean = false,
        onInviteCreated: (String) -> Unit,
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.addWorker(
                shop = shop,
                fullName = fullName,
                username = username,
                email = email,
                password = password,
                roleTitle = roleTitle,
                phone = phone,
                actor = _staffSession.value,
                grantAdmin = grantAdmin
            ).fold(
                onSuccess = { code ->
                    _isBusy.value = false
                    _snackbarMessage.value = if (_isAmharic.value) {
                        "አካውንቱ ተፈጥሯል! Invite Code: $code"
                    } else {
                        "Worker created! Invite code: $code"
                    }
                    onInviteCreated(code)
                },
                onFailure = { err ->
                    _isBusy.value = false
                    val msg = err.localizedMessage ?: "Failed to create worker account"
                    _snackbarMessage.value = msg
                    onError(msg)
                }
            )
        }
    }

    fun grantAdminByEmail(
        shop: Shop,
        email: String,
        fullName: String?,
        password: String?,
        workers: List<WorkerAccount>,
        onDone: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.grantAdminByEmail(shop, email, fullName, password, workers, _staffSession.value).fold(
                onSuccess = { code ->
                    _isBusy.value = false
                    _snackbarMessage.value = if (_isAmharic.value) {
                        "የአድሚን ፍቃድ ለ $email ተሰጥቷል"
                    } else {
                        "Admin privilege granted for $email"
                    }
                    onDone(code)
                },
                onFailure = { err ->
                    _isBusy.value = false
                    val msg = err.localizedMessage ?: "Could not grant Admin privilege"
                    _snackbarMessage.value = msg
                    onError(msg)
                }
            )
        }
    }

    fun setWorkerAdminAccess(shop: Shop, worker: WorkerAccount, enableAdmin: Boolean) {
        val msg = if (enableAdmin) {
            if (_isAmharic.value) "ለ${worker.fullName} የአድሚን ፍቃድ ተሰጥቷል" else "Granted Admin privilege to ${worker.fullName}"
        } else {
            if (_isAmharic.value) "ከ${worker.fullName} የአድሚን ፍቃድ ተነስቷል" else "Removed Admin privilege from ${worker.fullName}"
        }
        runMutation(msg) {
            repository.setWorkerAdminAccess(shop, worker, enableAdmin, _staffSession.value)
        }
    }

    fun reviewActivity(shop: Shop, activity: ActivityLog, accept: Boolean) {
        val msg = if (accept) {
            if (_isAmharic.value) "ተግባሩ ተቀባይነት አግኝቷል (Accepted)" else "Worker action accepted"
        } else {
            if (_isAmharic.value) "ተግባሩ ተቀባይነት አላገኘም — እቃው እና ገንዘቡ ተመልሷል (Disaccepted)" else "Disaccepted & reverted stock/money changes"
        }
        runMutation(msg) {
            repository.reviewActivity(shop, activity, accept, _staffSession.value)
        }
    }

    fun toggleWorkerStatus(shop: Shop, worker: WorkerAccount) {
        runMutation("Updated ${worker.fullName} access") {
            repository.toggleWorkerStatus(shop, worker, _staffSession.value)
        }
    }

    fun updateWorkerPermissions(shop: Shop, worker: WorkerAccount, updated: WorkerAccount) {
        runMutation("Updated permissions for ${worker.fullName}") {
            repository.updateWorkerPermissions(shop, worker, updated, _staffSession.value)
        }
    }

    fun updateOwnWorkerProfile(
        shop: Shop,
        worker: WorkerAccount,
        fullName: String,
        username: String,
        email: String?,
        phone: String?,
        newPassword: String?,
        onDone: () -> Unit = {}
    ) {
        val msg = if (_isAmharic.value) "የመለያ ቅንብር ተቀምጧል" else "Profile settings saved"
        runMutation(msg, onDone) {
            repository.updateOwnWorkerProfile(
                shop, worker, fullName, username, email, phone, newPassword, _staffSession.value
            )
        }
    }

    fun deleteWorker(shop: Shop, worker: WorkerAccount) {
        runMutation("Deleted worker ${worker.fullName}") {
            repository.deleteWorker(shop, worker, _staffSession.value)
        }
    }

    fun generateInvite(shop: Shop, worker: WorkerAccount, onCode: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.generateWorkerInvite(shop, worker, _staffSession.value).fold(
                onSuccess = { code ->
                    _isBusy.value = false
                    onCode(code)
                },
                onFailure = { err ->
                    _isBusy.value = false
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to generate invite"
                }
            )
        }
    }

    fun assignTask(
        shop: Shop,
        title: String,
        description: String?,
        worker: WorkerAccount,
        priority: TaskPriority,
        dueEpochMillis: Long,
        onDone: () -> Unit = {}
    ) {
        runMutation("Task assigned to ${worker.fullName}", onDone) {
            repository.assignTask(shop, title, description, worker, priority, dueEpochMillis, _staffSession.value)
        }
    }

    fun updateTaskStatus(shop: Shop, task: WorkerTask, status: TaskStatus) {
        runMutation("Task updated to ${status.name}") {
            repository.updateTaskStatus(shop, task, status, _staffSession.value)
        }
    }

    fun deleteTask(shop: Shop, task: WorkerTask) {
        runMutation("Task deleted") {
            repository.deleteTask(shop, task, _staffSession.value)
        }
    }

    fun clockIn(shop: Shop, note: String?) {
        runMutation("Clocked in") {
            repository.clockIn(shop, note, _staffSession.value)
        }
    }

    fun clockOut(shop: Shop, record: AttendanceRecord) {
        runMutation("Clocked out") {
            repository.clockOut(shop, record, _staffSession.value)
        }
    }

    private fun runMutation(
        successMsg: String,
        onDone: () -> Unit = {},
        block: suspend () -> Result<Unit>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            block().fold(
                onSuccess = {
                    _isBusy.value = false
                    _snackbarMessage.value = successMsg
                    onDone()
                },
                onFailure = { err ->
                    _isBusy.value = false
                    _snackbarMessage.value = err.localizedMessage ?: "Operation failed"
                }
            )
        }
    }

    private companion object {
        const val TAG = "ShopViewModel"
    }
}
