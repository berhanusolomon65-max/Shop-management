package com.example.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.ShopRepository
import com.example.data.UiState
import com.example.util.AppLabels
import com.example.util.EthiopianCalendar
import com.example.util.ExportResult
import com.example.util.ReportExporter
import com.example.viewmodel.ShopViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

private const val ROUTE_PROFILE_SETTINGS = "profile_settings"

private enum class MainTab(
    val route: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    SALE("sale", Icons.Filled.PointOfSale, Icons.Outlined.PointOfSale),
    STOCK("stock", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
    CREDIT("credit", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    REPORT("report", Icons.Filled.Assessment, Icons.Outlined.Assessment),
    ACTIVITY("activity", Icons.Filled.Groups, Icons.Outlined.Groups)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopLedgerApp(
    currentUserId: String,
    userDisplayName: String,
    isDarkTheme: Boolean = false,
    onToggleTheme: () -> Unit = {},
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val signedInEmail = remember(currentUserId) { Firebase.auth.currentUser?.email }

    val viewModel: ShopViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ShopViewModel(ShopRepository(db), app.applicationContext, currentUserId, userDisplayName, signedInEmail)
            }
        }
    )

    val isBootstrapping by viewModel.isBootstrapping.collectAsStateWithLifecycle()
    val isCheckingSession by viewModel.isCheckingSession.collectAsStateWithLifecycle()
    val isSessionUnlocked by viewModel.isSessionUnlocked.collectAsStateWithLifecycle()
    val sessionPrefs by viewModel.sessionPrefs.collectAsStateWithLifecycle()
    val loginError by viewModel.loginError.collectAsStateWithLifecycle()
    val lastActivityMillis by viewModel.lastActivityMillis.collectAsStateWithLifecycle()
    val bootstrapError by viewModel.bootstrapError.collectAsStateWithLifecycle()
    val userProfileUi by viewModel.userProfileState.collectAsStateWithLifecycle()
    val shopUi by viewModel.shopState.collectAsStateWithLifecycle()
    val locationsUi by viewModel.locationsState.collectAsStateWithLifecycle()
    val itemsUi by viewModel.itemsState.collectAsStateWithLifecycle()
    val salesUi by viewModel.salesState.collectAsStateWithLifecycle()
    val creditsUi by viewModel.creditsState.collectAsStateWithLifecycle()
    val workersUi by viewModel.workersState.collectAsStateWithLifecycle()
    val tasksUi by viewModel.tasksState.collectAsStateWithLifecycle()
    val attendanceUi by viewModel.attendanceState.collectAsStateWithLifecycle()
    val activitiesUi by viewModel.activitiesState.collectAsStateWithLifecycle()

    val staffSession by viewModel.staffSession.collectAsStateWithLifecycle()
    val isAmharic by viewModel.isAmharic.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val labels = remember(isAmharic) { AppLabels(isAmharic) }
    val snackbarHostState = remember { SnackbarHostState() }
    var lastExportResult by remember { mutableStateOf<ExportResult?>(null) }

    var showStaffSwitchDialog by remember { mutableStateOf(false) }
    var showJoinShopDialog by remember { mutableStateOf(false) }
    var openTeamSignal by remember { mutableStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.checkAutoLogoutExpiration()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(context, isSessionUnlocked) {
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                    viewModel.onScreenTurnedOff()
                }
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LaunchedEffect(isSessionUnlocked, sessionPrefs.autoLogoutMinutes) {
        val timeoutMin = sessionPrefs.autoLogoutMinutes
        if (isSessionUnlocked && timeoutMin > 0) {
            val timeoutMs = timeoutMin * 60_000L
            while (true) {
                val elapsed = System.currentTimeMillis() - viewModel.lastActivityMillis.value
                val remaining = timeoutMs - elapsed
                if (remaining <= 0L) {
                    viewModel.checkAutoLogoutExpiration()
                    break
                }
                delay(remaining.coerceAtMost(5_000L).coerceAtLeast(250L))
            }
        }
    }

    LaunchedEffect(snackbarMsg) {
        snackbarMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    if (isBootstrapping || isCheckingSession) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Syncing ShopLedger workspace...", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        return
    }

    if (bootstrapError != null) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Could not connect to ShopLedger", style = MaterialTheme.typography.titleLarge)
                    Text(bootstrapError ?: "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.bootstrap() }) { Text("Retry") }
                        Button(onClick = { signOutUser(credentialManager, scope, onSignedOut) }) { Text("Sign Out") }
                    }
                }
            }
        }
        return
    }

    val userProfile = (userProfileUi as? UiState.Success)?.data
    val shop = (shopUi as? UiState.Success)?.data
    val locations = (locationsUi as? UiState.Success)?.data ?: emptyList()
    val items = (itemsUi as? UiState.Success)?.data ?: emptyList()
    val sales = (salesUi as? UiState.Success)?.data ?: emptyList()
    val credits = (creditsUi as? UiState.Success)?.data ?: emptyList()
    val workers = (workersUi as? UiState.Success)?.data ?: emptyList()
    val tasks = (tasksUi as? UiState.Success)?.data ?: emptyList()
    val attendance = (attendanceUi as? UiState.Success)?.data ?: emptyList()
    val activities = (activitiesUi as? UiState.Success)?.data ?: emptyList()

    if (!isSessionUnlocked) {
        StaffLoginGateScreen(
            shop = shop,
            userProfile = userProfile,
            currentUserId = currentUserId,
            signedInEmail = signedInEmail,
            savedIdentifier = sessionPrefs.savedIdentifier,
            savedRememberMe = sessionPrefs.rememberMe,
            isAmharic = isAmharic,
            isDarkTheme = isDarkTheme,
            isBusy = isBusy,
            loginError = loginError,
            onToggleTheme = onToggleTheme,
            onToggleLanguage = { viewModel.toggleLanguage() },
            onClearError = { viewModel.clearLoginError() },
            onLogin = { idInput, pwInput, remember ->
                viewModel.loginWithCredentials(
                    identifierRaw = idInput,
                    password = pwInput,
                    rememberMe = remember,
                    shop = shop,
                    workers = workers,
                    userProfile = userProfile
                )
            },
            onOpenJoinShop = { showJoinShopDialog = true },
            onSwitchGoogleAccount = {
                viewModel.lockAppSession(clearRemembered = true)
                signOutUser(credentialManager, scope, onSignedOut)
            }
        )

        if (showJoinShopDialog) {
            JoinShopDialog(
                isAmharic = isAmharic,
                isBusy = isBusy,
                defaultEmail = signedInEmail ?: "",
                onDismiss = { showJoinShopDialog = false },
                onJoin = { code, emailOrUser, pass ->
                    viewModel.joinShopWithInvite(code, emailOrUser, pass) { ok ->
                        if (ok) showJoinShopDialog = false
                    }
                }
            )
        }
        return
    }

    val firstStreamError = listOf(shopUi, locationsUi, itemsUi, salesUi, creditsUi)
        .filterIsInstance<UiState.Error>()
        .firstOrNull()?.message

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: MainTab.SALE.route
    val isProfileSettingsRoute = currentRoute == ROUTE_PROFILE_SETTINGS

    fun openProfileSettings() {
        if (currentRoute != ROUTE_PROFILE_SETTINGS) {
            navController.navigate(ROUTE_PROFILE_SETTINGS) {
                launchSingleTop = true
            }
        }
    }

    fun labelForTab(tab: MainTab): String = when (tab) {
        MainTab.SALE -> labels.tabSale
        MainTab.STOCK -> labels.tabStock
        MainTab.CREDIT -> labels.tabCredit
        MainTab.REPORT -> labels.tabReport
        MainTab.ACTIVITY -> if (staffSession.isAdminSession) labels.tabActivity else if (isAmharic) "ቅንብር" else "Settings"
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(isSessionUnlocked) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        viewModel.recordUserInteraction()
                    }
                }
            }
    ) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        if (isProfileSettingsRoute) {
                            IconButton(
                                onClick = { navController.popBackStack() },
                                modifier = Modifier.testTag("profile_back_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back"
                                )
                            }
                        }
                    },
                    title = {
                        if (isProfileSettingsRoute) {
                            Column {
                                Text(
                                    text = if (isAmharic) "የመለያ ቅንብሮች (Profile Settings)" else "Profile Settings",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${staffSession.actorName} • ${if (staffSession.isAdminSession) labels.adminLabel else labels.workerLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Column {
                                Text(
                                    text = shop?.name ?: "ShopLedger",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${EthiopianCalendar.formatDate(EthiopianCalendar.today(), isAmharic)} • ${staffSession.actorName} • ${if (isAmharic) "ቀጥታ ሲንክ" else "Live"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        if (!isProfileSettingsRoute && staffSession.isAccessEnabled) {
                            IconButton(
                                onClick = { openProfileSettings() },
                                modifier = Modifier.testTag("open_profile_settings_button")
                            ) {
                                Icon(
                                    Icons.Default.AccountCircle,
                                    contentDescription = "Profile Settings"
                                )
                            }
                        }
                        Surface(
                            color = if (staffSession.isAdminSession) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            onClick = { showStaffSwitchDialog = true },
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Badge, contentDescription = "Switch staff", modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (staffSession.isAdminSession) labels.adminLabel else labels.workerLabel,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        IconButton(
                            onClick = onToggleTheme,
                            modifier = Modifier.testTag("theme_toggle_button")
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = if (isDarkTheme) "Switch to Light Mode" else "Switch to Dark Mode"
                            )
                        }
                        IconButton(
                            onClick = { viewModel.toggleLanguage() },
                            modifier = Modifier.testTag("language_toggle_button")
                        ) {
                            Icon(Icons.Default.Translate, contentDescription = "Toggle Amharic / English")
                        }
                        IconButton(
                            onClick = { viewModel.lockAppSession() },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Logout to Login Screen")
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail && !isProfileSettingsRoute) {
                    NavigationBar {
                        MainTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (currentRoute != tab.route) {
                                        navController.navigate(tab.route) {
                                            popUpTo(MainTab.SALE.route) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = labelForTab(tab)
                                    )
                                },
                                label = { Text(labelForTab(tab), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && !isProfileSettingsRoute) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        Spacer(Modifier.size(12.dp))
                        MainTab.entries.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (currentRoute != tab.route) {
                                        navController.navigate(tab.route) {
                                            popUpTo(MainTab.SALE.route) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = {
                                    Icon(
                                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = labelForTab(tab)
                                    )
                                },
                                label = { Text(labelForTab(tab)) }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    if (firstStreamError != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = firstStreamError,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (shop == null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else if (!staffSession.isAccessEnabled) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = if (isAmharic) "አክሰስዎ ተዘግቷል (Access OFF)" else "Access Turned OFF",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Text(
                                        text = if (isAmharic) {
                                            "አድሚን የዚህን ሰራተኛ አካውንት አክሰስ OFF አድርጎታል። ለመጠቀም አድሚን ON እንዲያደርግልዎ ይጠይቁ።"
                                        } else {
                                            "Admin has disabled access for this worker account. Ask your Admin to turn your access ON."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { showStaffSwitchDialog = true }) {
                                            Text(if (isAmharic) "በሌላ አካውንት ግባ" else "Switch Staff / PIN")
                                        }
                                        OutlinedButton(onClick = { signOutUser(credentialManager, scope, onSignedOut) }) {
                                            Text(if (isAmharic) "ውጣ" else "Sign Out")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        NavHost(
                            navController = navController,
                            startDestination = MainTab.SALE.route,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(MainTab.SALE.route) {
                                SaleScreen(
                                    shop = shop,
                                    locations = locations,
                                    items = items,
                                    sales = sales,
                                    staffSession = staffSession,
                                    labels = labels,
                                    isBusy = isBusy,
                                    showJoinBanner = shop.ownerId == currentUserId && items.isEmpty() && workers.isEmpty(),
                                    onOpenJoinShop = { showJoinShopDialog = true },
                                    onRecordSale = { item, locType, qty, price, method, cust, done ->
                                        viewModel.recordSale(shop, item, locType, qty, price, method, cust, done)
                                    },
                                    onDeleteSale = { viewModel.deleteSale(shop, it) }
                                )
                            }
                            composable(MainTab.STOCK.route) {
                                StockScreen(
                                    shop = shop,
                                    locations = locations,
                                    items = items,
                                    staffSession = staffSession,
                                    labels = labels,
                                    isBusy = isBusy,
                                    onAddLocation = { name, type, desc, done ->
                                        viewModel.addLocation(shop, name, type, desc, done)
                                    },
                                    onDeleteLocation = { viewModel.deleteLocation(shop, it) },
                                    onAddItem = { loc, name, brand, cat, qty, cost, sell, low, done ->
                                        viewModel.addItem(shop, loc, name, brand, cat, qty, cost, sell, low, done)
                                    },
                                    onUpdateItem = { item, name, brand, qty, cost, sell, low, done ->
                                        viewModel.updateItem(shop, item, name, brand, qty, cost, sell, low, done)
                                    },
                                    onDeleteItem = { viewModel.deleteItem(shop, it) },
                                    onTransferItem = { src, target, existing, qty, done ->
                                        viewModel.transferItem(shop, src, target, existing, qty, done)
                                    }
                                )
                            }
                            composable(MainTab.CREDIT.route) {
                                CreditScreen(
                                    shop = shop,
                                    credits = credits,
                                    staffSession = staffSession,
                                    labels = labels,
                                    isBusy = isBusy,
                                    onAddCredit = { dir, person, item, qty, total, paid, notes, epochMillis, done ->
                                        viewModel.addCredit(shop, dir, person, item, qty, total, paid, notes, epochMillis, done)
                                    },
                                    onRecordPayment = { rec, amt, done ->
                                        viewModel.recordCreditPayment(shop, rec, amt, done)
                                    },
                                    onAddMoreCredit = { rec, addQty, addAmount, note, done ->
                                        viewModel.addMoreToCredit(shop, rec, addQty, addAmount, note, done)
                                    },
                                    onDeleteCredit = { viewModel.deleteCredit(shop, it) },
                                    onExportDone = { lastExportResult = it },
                                    onExportError = { viewModel.showMessage(it) }
                                )
                            }
                            composable(MainTab.REPORT.route) {
                                if (staffSession.canViewReports) {
                                    ReportScreen(
                                        shop = shop,
                                        items = items,
                                        sales = sales,
                                        credits = credits,
                                        labels = labels,
                                        onExportDone = { lastExportResult = it },
                                        onExportError = { viewModel.showMessage(it) }
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize().padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(24.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    Icons.Default.Lock,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.size(36.dp)
                                                )
                                                Text(
                                                    text = if (isAmharic) "ሪፖርት እና ማውረድ ተዘግቷል" else "Reports & Exports Restricted",
                                                    style = MaterialTheme.typography.titleMedium
                                                )
                                                Text(
                                                    text = if (isAmharic) {
                                                        "አድሚን የሪፖርት አክሰስ OFF አድርጎታል።"
                                                    } else {
                                                        "Admin has turned OFF report & export access for your account."
                                                    },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            composable(MainTab.ACTIVITY.route) {
                                ActivityTeamScreen(
                                    shop = shop,
                                    activities = activities,
                                    tasks = tasks,
                                    attendance = attendance,
                                    workers = workers,
                                    staffSession = staffSession,
                                    labels = labels,
                                    isBusy = isBusy,
                                    isDarkTheme = isDarkTheme,
                                    onToggleTheme = onToggleTheme,
                                    openTeamSignal = openTeamSignal,
                                    onOpenProfileSettings = { openProfileSettings() },
                                    onOpenStaffSwitch = { showStaffSwitchDialog = true },
                                    onOpenJoinShop = { showJoinShopDialog = true },
                                    onUpdateShopSettings = { name, pin ->
                                        viewModel.updateShopSettings(shop, name, pin)
                                    },
                                    onAddWorker = { fullName, user, email, pass, role, phone, onInv ->
                                        viewModel.addWorker(shop, fullName, user, email, pass, role, phone, onInv)
                                    },
                                    onToggleWorkerStatus = { viewModel.toggleWorkerStatus(shop, it) },
                                    onUpdateWorkerPermissions = { w, updated ->
                                        viewModel.updateWorkerPermissions(shop, w, updated)
                                    },
                                    onDeleteWorker = { viewModel.deleteWorker(shop, it) },
                                    onGenerateInvite = { w, onCode -> viewModel.generateInvite(shop, w, onCode) },
                                    onAssignTask = { title, desc, w, prio, due, done ->
                                        viewModel.assignTask(shop, title, desc, w, prio, due, done)
                                    },
                                    onUpdateTaskStatus = { task, status ->
                                        viewModel.updateTaskStatus(shop, task, status)
                                    },
                                    onDeleteTask = { viewModel.deleteTask(shop, it) },
                                    onClockIn = { viewModel.clockIn(shop, it) },
                                    onClockOut = { viewModel.clockOut(shop, it) }
                                )
                            }
                            composable(ROUTE_PROFILE_SETTINGS) {
                                ProfileSettingsScreen(
                                    shop = shop,
                                    userProfile = userProfile,
                                    signedInEmail = signedInEmail,
                                    workers = workers,
                                    staffSession = staffSession,
                                    labels = labels,
                                    isDarkTheme = isDarkTheme,
                                    isBusy = isBusy,
                                    autoLogoutMinutes = sessionPrefs.autoLogoutMinutes,
                                    lockOnScreenOff = sessionPrefs.lockOnScreenOff,
                                    onToggleTheme = onToggleTheme,
                                    onToggleLanguage = { viewModel.toggleLanguage() },
                                    onSetAutoLogoutMinutes = { viewModel.setAutoLogoutMinutes(it) },
                                    onSetLockOnScreenOff = { viewModel.setLockOnScreenOff(it) },
                                    onSaveAdminProfile = { name, email, phone, newPass, onDone ->
                                        viewModel.updateAdminProfile(shop, name, email, phone, newPass, onDone)
                                    },
                                    onSaveWorkerProfile = { w, fullName, user, email, phone, newPass, onDone ->
                                        viewModel.updateOwnWorkerProfile(shop, w, fullName, user, email, phone, newPass, onDone)
                                    },
                                    onToggleWorkerStatus = { viewModel.toggleWorkerStatus(shop, it) },
                                    onUpdateWorkerPermissions = { w, updated ->
                                        viewModel.updateWorkerPermissions(shop, w, updated)
                                    },
                                    onDeleteWorker = { viewModel.deleteWorker(shop, it) },
                                    onGenerateInvite = { w, onCode -> viewModel.generateInvite(shop, w, onCode) },
                                    onResetAllShopData = { includeWorkers, onDone ->
                                        viewModel.resetAllShopData(shop, includeWorkers, onDone)
                                    },
                                    onLockToLoginScreen = { viewModel.lockAppSession() },
                                    onOpenStaffSwitch = { showStaffSwitchDialog = true },
                                    onOpenJoinShop = { showJoinShopDialog = true },
                                    onManageWorkers = {
                                        openTeamSignal++
                                        navController.navigate(MainTab.ACTIVITY.route) {
                                            popUpTo(MainTab.SALE.route) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    onSignOut = {
                                        viewModel.lockAppSession(clearRemembered = true)
                                        signOutUser(credentialManager, scope, onSignedOut)
                                    },
                                    onBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStaffSwitchDialog) {
        StaffSwitchDialog(
            shop = shop,
            currentSession = staffSession,
            workers = workers,
            isAmharic = isAmharic,
            onDismiss = { showStaffSwitchDialog = false },
            onSwitchAdmin = { pin -> viewModel.switchToAdmin(pin, shop) },
            onSwitchWorker = { user, pass -> viewModel.switchToWorker(user, pass, workers) },
            onOpenJoinShop = { showJoinShopDialog = true }
        )
    }

    if (showJoinShopDialog) {
        val signedInEmail = remember { Firebase.auth.currentUser?.email ?: "" }
        JoinShopDialog(
            isAmharic = isAmharic,
            isBusy = isBusy,
            defaultEmail = signedInEmail,
            onDismiss = { showJoinShopDialog = false },
            onJoin = { code, emailOrUser, pass ->
                viewModel.joinShopWithInvite(code, emailOrUser, pass) { ok ->
                    if (ok) showJoinShopDialog = false
                }
            }
        )
    }

    lastExportResult?.let { exportRes ->
        val locationNote = if (exportRes.savedToDownloads) {
            "Downloads/ShopLedger/${exportRes.fileName}"
        } else {
            exportRes.fileName
        }
        AlertDialog(
            onDismissRequest = { lastExportResult = null },
            title = { Text(if (isAmharic) "ፋይሉ ተቀምጧል" else "File Saved") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isAmharic) "ፋይሉ በተሳካ ሁኔታ ተቀምጧል:" else "Saved successfully:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = locationNote,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            ReportExporter.shareExport(context, exportRes)
                            lastExportResult = null
                        }
                    ) {
                        Text(if (isAmharic) "አጋራ (Share)" else "Share")
                    }
                    Button(
                        onClick = {
                            ReportExporter.openOrShareExport(context, exportRes)
                            lastExportResult = null
                        }
                    ) {
                        Text(if (isAmharic) "ክፈት (Open)" else "Open")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { lastExportResult = null }) {
                    Text(if (isAmharic) "ዝጋ" else "Close")
                }
            }
        )
    }
}
