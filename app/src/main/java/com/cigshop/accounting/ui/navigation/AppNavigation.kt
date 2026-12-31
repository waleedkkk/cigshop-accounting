package com.cigshop.accounting.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PeopleAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import com.cigshop.accounting.core.subscription.FeatureFlagManager
import com.cigshop.accounting.ui.components.DisabledFeatureOverlay
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cigshop.accounting.core.preferences.UserPreferencesRepository
import com.cigshop.accounting.core.auth.CurrentUser
import com.cigshop.accounting.core.auth.AuthStartState
import com.cigshop.accounting.core.auth.UserAccountStore
import com.cigshop.accounting.core.sync.CloudSyncManager
import com.cigshop.accounting.core.sync.SupabaseSyncService
import com.cigshop.accounting.feature.dashboard.DashboardScreen
import com.cigshop.accounting.feature.expenses.ExpensesScreen
import com.cigshop.accounting.feature.inventory.InventoryScreen
import com.cigshop.accounting.feature.invoice.InvoiceScreen
import com.cigshop.accounting.feature.parties.PartiesScreen
import com.cigshop.accounting.feature.parties.PartyStatementScreen
import com.cigshop.accounting.feature.login.LoginScreen
import com.cigshop.accounting.feature.reports.ReportsScreen
import com.cigshop.accounting.feature.search.SearchScreen
import com.cigshop.accounting.feature.settings.SettingsScreen
import com.cigshop.accounting.feature.transactions.TransactionsScreen
import com.cigshop.accounting.ui.navigation.partyStatementRoute
import com.cigshop.accounting.ui.navigation.invoiceRoute
import com.cigshop.accounting.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.cigshop.accounting.feature.pin.PinLockScreen
import com.cigshop.accounting.feature.pin.BiometricLockScreen
import com.cigshop.accounting.feature.settings.SettingsStore
import com.cigshop.accounting.feature.auditlog.AuditLogScreen
import com.cigshop.accounting.core.sync.ConnectivityObserver
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

private data class NavItem(val screen: Screen, val icon: ImageVector, val featureKey: String? = null)

private val bottomNavItems = listOf(
    NavItem(Screen.Dashboard, Icons.Default.Home),
    NavItem(Screen.Transactions, Icons.AutoMirrored.Filled.ReceiptLong),
    NavItem(Screen.Expenses, Icons.Default.Payments, "expenses"),
    NavItem(Screen.Parties, Icons.Default.PeopleAlt),
    NavItem(Screen.Inventory, Icons.Default.Inventory2),
)

@Composable
fun AppNavigation(modifier: Modifier = Modifier, startState: AuthStartState = AuthStartState.HAS_USERS, onColorSchemeChange: (String) -> Unit = {}) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefsRepo = remember { UserPreferencesRepository(context.applicationContext) }
    var isAuthenticated by remember { mutableStateOf(false) }
    var authState by remember { mutableStateOf(startState) }
    var fabExpanded by remember { mutableStateOf(false) }

    // Check if PIN or biometric login should be shown directly (skip phone/password form)
    var pinEnabled by remember { mutableStateOf(false) }
    var biometricEnabled by remember { mutableStateOf(false) }
    var savedPin by remember { mutableStateOf("") }
    var savedPhone by remember { mutableStateOf("") }
    var savedPassword by remember { mutableStateOf("") }
    var prefsLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            pinEnabled = prefsRepo.pinEnabled.first()
            biometricEnabled = prefsRepo.biometricEnabled.first()
            savedPin = prefsRepo.pin.first()
            savedPhone = prefsRepo.rememberedPhone.first()
            savedPassword = prefsRepo.rememberedPassword.first()
        }
        prefsLoaded = true
    }

    val hasSavedCredentials = savedPhone.isNotEmpty() && savedPassword.isNotEmpty()
    val canPinLogin = pinEnabled && savedPin.isNotEmpty() && hasSavedCredentials
    val canBiometricLogin = biometricEnabled && hasSavedCredentials
    var isPinLocked by remember { mutableStateOf(false) }
    var usePinFallback by remember { mutableStateOf(false) }

    // Re-lock when app goes to background
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, canPinLogin, canBiometricLogin) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && (canPinLogin || canBiometricLogin)) {
                isPinLocked = true
                usePinFallback = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(prefsLoaded) {
        if (prefsLoaded && (canPinLogin || canBiometricLogin)) {
            isPinLocked = true
        }
    }

    // Auto-sync: immediate sync on login + periodic sync

    // If no local users AND we have a remembered phone, fetch only THAT tenant's users from Supabase.
    // We wait for prefsLoaded so savedPhone is available. Never fetch without a phone filter
    // (fetching without filter would mix users from different accounts).
    LaunchedEffect(prefsLoaded) {
        if (!prefsLoaded) return@LaunchedEffect
        if (UserAccountStore.users.isEmpty() && savedPhone.isNotBlank() &&
            com.cigshop.accounting.core.auth.AuthSessionManager.currentSession != null
        ) {
            withContext(Dispatchers.IO) {
                val result = SupabaseSyncService.fetchAllUsersBlocking(savedPhone)
                withContext(Dispatchers.Main) {
                    when {
                        result == null -> authState = AuthStartState.NEEDS_INTERNET
                        result.isNotEmpty() -> {
                            val valid = result.filter { (it.phone ?: "").isNotBlank() }
                            if (valid.isNotEmpty()) {
                                UserAccountStore.users.clear()
                                UserAccountStore.users.addAll(valid)
                                UserAccountStore.persist()
                                authState = AuthStartState.HAS_USERS
                            }
                        }
                        else -> { /* no users for this tenant — stay on login */ }
                    }
                }
            }
        }
    }

    LaunchedEffect(isAuthenticated, SettingsStore.autoSyncMinutes) {
        if (!isAuthenticated) return@LaunchedEffect
        if (!FeatureFlagManager.isEnabled("cloud_sync")) return@LaunchedEffect
        // Sync immediately on startup
        CloudSyncManager.sync(context)
        val intervalMinutes = SettingsStore.autoSyncMinutes
        if (intervalMinutes <= 0) return@LaunchedEffect
        while (true) {
            delay(intervalMinutes * 60 * 1000L)
            CloudSyncManager.sync(context)
        }
    }

    // Helper to auto-login with saved credentials
    fun doAutoLogin() {
        if (!isAuthenticated && hasSavedCredentials) {
            val user = UserAccountStore.findByCredentials(savedPhone.trim(), savedPassword)
            if (user != null) {
                CurrentUser.user = user
                isAuthenticated = true
                scope.launch {
                    if (com.cigshop.accounting.core.sync.SupabaseClient.isConfigured() &&
                        !com.cigshop.accounting.core.auth.AuthSessionManager.isLoggedIn
                    ) {
                        withContext(Dispatchers.IO) {
                            com.cigshop.accounting.core.auth.AuthSessionManager.loginBlocking(
                                savedPhone.trim(),
                                savedPassword
                            )
                        }
                    }
                    CloudSyncManager.sync(context)
                }
            }
        }
    }

    // PIN / Biometric Lock overlay — shown directly on app start and on resume
    if (isPinLocked) {
        if (usePinFallback && savedPin.isNotEmpty()) {
            // Fallback from biometric to PIN
            PinLockScreen(
                savedPin = savedPin,
                showBiometric = false,
                onUnlocked = {
                    isPinLocked = false
                    usePinFallback = false
                    doAutoLogin()
                }
            )
        } else if (canBiometricLogin && !canPinLogin) {
            // Biometric only (no PIN configured)
            BiometricLockScreen(
                context = context,
                onUnlocked = {
                    isPinLocked = false
                    doAutoLogin()
                },
                onFallbackToPin = if (savedPin.isNotEmpty()) {{
                    usePinFallback = true
                }} else {{
                    // No PIN set — skip lock entirely
                    isPinLocked = false
                    doAutoLogin()
                }}
            )
        } else if (canPinLogin) {
            // PIN screen (with optional biometric button)
            PinLockScreen(
                savedPin = savedPin,
                showBiometric = canBiometricLogin,
                context = if (canBiometricLogin) context else null,
                onUnlocked = {
                    isPinLocked = false
                    doAutoLogin()
                }
            )
        }
        return
    }

    Scaffold(
        modifier = modifier,
        floatingActionButton = {
            val navBackStack by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStack?.destination?.route ?: ""
            val hideFabRoutes = setOf(Screen.Support.route, Screen.Login.route, Screen.Invoice.route, Screen.QuickPos.route, Screen.Shifts.route, Screen.Checks.route, Screen.Stocktake.route, Screen.SmartAnalytics.route, Screen.InvoiceScanner.route)
            val fabActionIds = SettingsStore.fabActions.split(",").filter { it.isNotBlank() }.toSet()
            if (isAuthenticated && SettingsStore.fabEnabled && fabActionIds.isNotEmpty() && currentRoute !in hideFabRoutes && FeatureFlagManager.isEnabled("fab_actions")) {
                data class FabAction(val id: String, val icon: String, val color: Color, val route: String)
                val allFabActions = listOf(
                    FabAction("pos", "⚡", Color(0xFFE65100), Screen.QuickPos.route),
                    FabAction("sale", "💵", Color(0xFF2E7D32), "transactions?autoOpen=true&type=بيع"),
                    FabAction("purchase", "🛒", Color(0xFF1565C0), "transactions?autoOpen=true&type=شراء"),
                    FabAction("expense", "🧾", Color(0xFFC62828), "expenses?autoOpen=true"),
                    FabAction("product", "📦", Color(0xFF6A1B9A), "inventory?autoOpen=true"),
                    FabAction("party", "👤", Color(0xFFF9A825), "parties?autoOpen=true"),
                    FabAction("delivery", "🚚", Color(0xFFE65100), "delivery_form"),
                    FabAction("checks", "🧾", Color(0xFF1565C0), Screen.Checks.route),
                    FabAction("stocktake", "📋", Color(0xFF00897B), Screen.Stocktake.route)
                )
                val fabFeatureMap = mapOf(
                    "expense" to "expenses",
                    "delivery" to "deliveries",
                )
                val visibleActions = allFabActions.filter { action ->
                    action.id in fabActionIds &&
                    !FeatureFlagManager.isHidden(fabFeatureMap[action.id] ?: "fab_actions")
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AnimatedVisibility(
                        visible = fabExpanded,
                        enter = fadeIn(tween(200)) + slideInVertically(tween(250)) { it },
                        exit = fadeOut(tween(150)) + slideOutVertically(tween(200)) { it }
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            visibleActions.forEach { action ->
                                SmallFloatingActionButton(
                                    onClick = {
                                        fabExpanded = false
                                        navController.navigate(action.route) {
                                            launchSingleTop = true
                                        }
                                    },
                                    containerColor = action.color
                                ) {
                                    Text(action.icon, fontSize = 18.sp)
                                }
                            }
                        }
                    }

                    SmallFloatingActionButton(
                        onClick = { fabExpanded = !fabExpanded },
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    ) {
                        val rotation by animateFloatAsState(
                            targetValue = if (fabExpanded) 45f else 0f,
                            animationSpec = tween(200),
                            label = "fabRotation"
                        )
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "إجراء سريع",
                            modifier = Modifier.graphicsLayer { rotationZ = rotation }
                        )
                    }
                }
            }
        },
        bottomBar = {
            if (isAuthenticated) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    val navBackStackEntry by navController.currentBackStackEntryAsState()
                    val currentDestination = navBackStackEntry?.destination

                    bottomNavItems.filter { it.featureKey == null || !FeatureFlagManager.isHidden(it.featureKey) }.forEach { item ->
                        val currentRoute = currentDestination?.route ?: ""
                        val isSelected = currentRoute == item.screen.route ||
                                currentRoute.startsWith(item.screen.route + "?") ||
                                currentRoute.startsWith(item.screen.route + "/")

                        NavigationBarItem(
                            selected = isSelected,
                            onClick = {
                                fabExpanded = false
                                navController.navigate(item.screen.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = false
                                }
                            },
                            label = {
                                Text(
                                    text = item.screen.label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    maxLines = 1,
                                )
                            },
                            icon = {
                                val scale by animateFloatAsState(
                                    targetValue = if (isSelected) 1.15f else 1f,
                                    animationSpec = spring(
                                        stiffness = Spring.StiffnessMediumLow
                                    ),
                                    label = "navIconScale"
                                )
                                val offsetY by animateFloatAsState(
                                    targetValue = if (isSelected) -4f else 0f,
                                    animationSpec = spring(
                                        stiffness = Spring.StiffnessMediumLow
                                    ),
                                    label = "navIconOffset"
                                )
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.screen.label,
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationY = offsetY
                                    }
                                )
                            },
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        // Connectivity observer
        LaunchedEffect(Unit) { ConnectivityObserver.register(context) }
        val isOnline by ConnectivityObserver.isOnline.collectAsState()

        // Auto-sync on reconnection
        LaunchedEffect(isOnline) {
            if (isOnline) {
                delay(2000)
                CloudSyncManager.sync(context)
            }
        }

        // Deep link handling from notification taps
        LaunchedEffect(isAuthenticated) {
            if (isAuthenticated) {
                val deepLinkRoute = (context as? android.app.Activity)?.intent?.getStringExtra("deep_link_route")
                if (!deepLinkRoute.isNullOrBlank()) {
                    navController.navigate(deepLinkRoute) { launchSingleTop = true }
                    (context as? android.app.Activity)?.intent?.removeExtra("deep_link_route")
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        // Offline banner
        if (!isOnline) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.errorContainer
            ) {
                Text(
                    "📡 لا يوجد اتصال بالإنترنت — البيانات محفوظة محلياً",
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    textAlign = TextAlign.Center
                )
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = if (isAuthenticated) Screen.Dashboard.route else Screen.Login.route,
            enterTransition = { fadeIn(tween(300)) + slideInHorizontally(tween(300)) { it / 4 } },
            exitTransition = { fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { -it / 4 } },
            popEnterTransition = { fadeIn(tween(300)) + slideInHorizontally(tween(300)) { -it / 4 } },
            popExitTransition = { fadeOut(tween(200)) + slideOutHorizontally(tween(200)) { it / 4 } }
        ) {
            composable(Screen.Login.route) {
                LoginScreen(
                    authState = authState,
                    onAuthenticated = {
                        isAuthenticated = true
                        authState = AuthStartState.HAS_USERS
                        // Sync: push local then pull latest data on login
                        scope.launch { CloudSyncManager.sync(context) }
                        navController.navigate(Screen.Dashboard.route) {
                            popUpTo(Screen.Login.route) { inclusive = true }
                        }
                    },
                    onRetryInternet = {
                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            // Filter by saved phone to avoid mixing users from different accounts
                            val result = com.cigshop.accounting.core.sync.SupabaseSyncService.fetchAllUsersBlocking(savedPhone)
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                when {
                                    result == null -> { /* still no internet, stay */ }
                                    result.isNotEmpty() -> {
                                        val valid = result.filter { (it.phone ?: "").isNotBlank() }
                                        if (valid.isNotEmpty()) {
                                            UserAccountStore.users.clear()
                                            UserAccountStore.users.addAll(valid)
                                            UserAccountStore.persist()
                                            authState = AuthStartState.HAS_USERS
                                        } else {
                                            authState = AuthStartState.FIRST_SETUP
                                        }
                                    }
                                    else -> authState = AuthStartState.FIRST_SETUP
                                }
                            }
                        }
                    },
                    onPinSet = { }
                )
            }
            composable(Screen.Dashboard.route) {
                DashboardScreen(
                    onNavigate = { route ->
                        navController.navigate(route) {
                            launchSingleTop = true
                        }
                    }
                )
            }
            // Inventory with optional auto-open
            composable(
                route = "inventory?autoOpen={autoOpen}",
                arguments = listOf(
                    navArgument("autoOpen") { type = NavType.BoolType; defaultValue = false },
                )
            ) { backStackEntry ->
                val autoOpen = backStackEntry.arguments?.getBoolean("autoOpen") ?: false
                InventoryScreen(
                    autoOpenAdd = autoOpen,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            // Transactions with optional auto-open(single route with defaults)
            composable(
                route = "transactions?autoOpen={autoOpen}&type={type}&productId={productId}",
                arguments = listOf(
                    navArgument("autoOpen") { type = NavType.BoolType; defaultValue = false },
                    navArgument("type") { type = NavType.StringType; defaultValue = "" },
                    navArgument("productId") { type = NavType.StringType; defaultValue = "" },
                )
            ) { backStackEntry ->
                val autoOpen = backStackEntry.arguments?.getBoolean("autoOpen") ?: false
                val txType = backStackEntry.arguments?.getString("type") ?: ""
                val productId = backStackEntry.arguments?.getString("productId") ?: ""
                TransactionsScreen(autoOpenAdd = autoOpen, defaultType = txType, preselectedProductId = productId, onNavigateToInvoice = { txId ->
                    navController.navigate(invoiceRoute(txId))
                }, onNavigate = { route -> navController.navigate(route) })
            }

            // Expenses with optional auto-open (single route with defaults)
            composable(
                route = "expenses?autoOpen={autoOpen}",
                arguments = listOf(
                    navArgument("autoOpen") { type = NavType.BoolType; defaultValue = false },
                )
            ) { backStackEntry ->
                val autoOpen = backStackEntry.arguments?.getBoolean("autoOpen") ?: false
                when {
                    FeatureFlagManager.isHidden("expenses") -> {}
                    FeatureFlagManager.isDisabled("expenses") -> DisabledFeatureOverlay("المصروفات")
                    else -> ExpensesScreen(autoOpenAdd = autoOpen, onNavigate = { route ->
                        navController.navigate(route) {
                            launchSingleTop = true
                        }
                    })
                }
            }

            // Parties with optional auto-open
            composable(
                route = "parties?autoOpen={autoOpen}",
                arguments = listOf(
                    navArgument("autoOpen") { type = NavType.BoolType; defaultValue = false },
                )
            ) { backStackEntry ->
                val autoOpen = backStackEntry.arguments?.getBoolean("autoOpen") ?: false
                PartiesScreen(
                    autoOpenAdd = autoOpen,
                    onNavigate = { route -> navController.navigate(route) },
                    onNavigateToStatement = { partyName ->
                        navController.navigate(partyStatementRoute(partyName))
                    }
                )
            }

            composable(
                route = "party_statement?name={name}",
                arguments = listOf(
                    navArgument("name") { type = NavType.StringType; defaultValue = "" }
                )
            ) { backStackEntry ->
                val partyName = backStackEntry.arguments?.getString("name") ?: ""
                when {
                    FeatureFlagManager.isHidden("party_statements") -> { /* empty — hidden */ }
                    FeatureFlagManager.isDisabled("party_statements") -> DisabledFeatureOverlay("كشوف الحسابات")
                    else -> PartyStatementScreen(
                        partyName = partyName,
                        onBack = { navController.popBackStack() }
                    )
                }
            }

            composable(
                route = "invoice?txId={txId}",
                arguments = listOf(
                    navArgument("txId") { type = NavType.StringType; defaultValue = "" }
                )
            ) { backStackEntry ->
                val txId = backStackEntry.arguments?.getString("txId") ?: ""
                when {
                    FeatureFlagManager.isHidden("invoices") -> { /* empty — hidden */ }
                    FeatureFlagManager.isDisabled("invoices") -> DisabledFeatureOverlay("الفاتورة")
                    else -> InvoiceScreen(
                        txId = txId,
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    onThemeChange = { themeLabel ->
                        val mode = when (themeLabel) {
                            "فاتح" -> ThemeMode.LIGHT
                            "غامق" -> ThemeMode.DARK
                            else -> ThemeMode.SYSTEM
                        }
                        scope.launch { prefsRepo.setThemeMode(mode) }
                    },
                    onColorSchemeChange = { schemeName ->
                        onColorSchemeChange(schemeName)
                    },
                    onLogout = {
                        CurrentUser.logout()
                        isAuthenticated = false
                        navController.navigate(Screen.Login.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onNavigate = { route -> navController.navigate(route) }
                )
            }
            composable(Screen.Search.route) {
                when {
                    FeatureFlagManager.isHidden("search") -> { /* empty — hidden */ }
                    FeatureFlagManager.isDisabled("search") -> DisabledFeatureOverlay("البحث")
                    else -> SearchScreen(onNavigate = { route ->
                        navController.navigate(route) {
                            launchSingleTop = true
                        }
                    })
                }
            }
            composable(Screen.Reports.route) {
                when {
                    FeatureFlagManager.isHidden("reports") -> { /* empty — hidden */ }
                    FeatureFlagManager.isDisabled("reports") -> DisabledFeatureOverlay("التقارير")
                    else -> ReportsScreen(onNavigate = { route -> navController.navigate(route) })
                }
            }
            composable(Screen.Deliveries.route) {
                when {
                    FeatureFlagManager.isHidden("deliveries") -> { /* empty — hidden */ }
                    FeatureFlagManager.isDisabled("deliveries") -> DisabledFeatureOverlay("التوصيلات")
                    else -> com.cigshop.accounting.feature.delivery.DeliveriesScreen(
                        onNavigate = { route -> navController.navigate(route) }
                    )
                }
            }
            composable(
                "delivery_form?deliveryId={deliveryId}",
                arguments = listOf(navArgument("deliveryId") { type = NavType.StringType; nullable = true; defaultValue = null })
            ) { backStackEntry ->
                com.cigshop.accounting.feature.delivery.DeliveryFormScreen(
                    deliveryId = backStackEntry.arguments?.getString("deliveryId"),
                    onNavigate = { route -> navController.navigate(route) }
                )
            }
            composable(Screen.Support.route) {
                when {
                    FeatureFlagManager.isHidden("support") -> { /* empty — hidden */ }
                    FeatureFlagManager.isDisabled("support") -> DisabledFeatureOverlay("الدعم الفني")
                    else -> com.cigshop.accounting.feature.support.SupportScreen(
                        onBack = { navController.popBackStack() }
                    )
                }
            }
            composable(Screen.AuditLog.route) {
                AuditLogScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.QuickPos.route) {
                com.cigshop.accounting.feature.pos.QuickPosScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateToInvoice = { txId -> navController.navigate(invoiceRoute(txId)) },
                    onNavigate = { route -> navController.navigate(route) { launchSingleTop = true } }
                )
            }
            composable(Screen.Shifts.route) {
                com.cigshop.accounting.feature.shifts.ShiftsScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Screen.Checks.route) {
                com.cigshop.accounting.feature.checks.ChecksScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Screen.Stocktake.route) {
                com.cigshop.accounting.feature.inventory.StocktakeScreen(
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Screen.SmartAnalytics.route) {
                com.cigshop.accounting.feature.reports.SmartAnalyticsScreen(
                    onBack = { navController.popBackStack() },
                    onNavigate = { route -> navController.navigate(route) }
                )
            }
            composable(Screen.InvoiceScanner.route) {
                com.cigshop.accounting.feature.transactions.InvoiceScannerScreen(
                    onBack = { navController.popBackStack() },
                    onSavedInvoice = { txId ->
                        navController.navigate(invoiceRoute(txId)) {
                            popUpTo(Screen.InvoiceScanner.route) { inclusive = true }
                        }
                    }
                )
            }
        }
        // Scrim overlay to dismiss FAB when tapping outside
        if (fabExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.3f))
                    .clickable(
                        indication = null,
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                    ) { fabExpanded = false }
            )
        }
        }
        }
    }
}
