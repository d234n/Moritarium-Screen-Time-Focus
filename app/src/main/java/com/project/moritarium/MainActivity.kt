package com.project.moritarium

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.handleDeeplinks
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.launch

val NunitoFont = FontFamily(
    Font(R.font.nunito_regular, FontWeight.Normal),
    Font(R.font.nunito_bold, FontWeight.Bold)
)

val DefaultTypography = Typography()
val CustomTypography = Typography(
    displayLarge = DefaultTypography.displayLarge.copy(fontFamily = NunitoFont),
    displayMedium = DefaultTypography.displayMedium.copy(fontFamily = NunitoFont),
    displaySmall = DefaultTypography.displaySmall.copy(fontFamily = NunitoFont),
    headlineLarge = DefaultTypography.headlineLarge.copy(fontFamily = NunitoFont),
    headlineMedium = DefaultTypography.headlineMedium.copy(fontFamily = NunitoFont),
    headlineSmall = DefaultTypography.headlineSmall.copy(fontFamily = NunitoFont),
    titleLarge = DefaultTypography.titleLarge.copy(fontFamily = NunitoFont),
    titleMedium = DefaultTypography.titleMedium.copy(fontFamily = NunitoFont),
    titleSmall = DefaultTypography.titleSmall.copy(fontFamily = NunitoFont),
    bodyLarge = DefaultTypography.bodyLarge.copy(fontFamily = NunitoFont),
    bodyMedium = DefaultTypography.bodyMedium.copy(fontFamily = NunitoFont),
    bodySmall = DefaultTypography.bodySmall.copy(fontFamily = NunitoFont),
    labelLarge = DefaultTypography.labelLarge.copy(fontFamily = NunitoFont),
    labelMedium = DefaultTypography.labelMedium.copy(fontFamily = NunitoFont),
    labelSmall = DefaultTypography.labelSmall.copy(fontFamily = NunitoFont)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SupabaseManager.client.handleDeeplinks(intent)
        enableEdgeToEdge()

        setContent {
            val sessionStatus by SupabaseManager.client.auth.sessionStatus.collectAsState()
            var currentUserProfile by remember { mutableStateOf<UserProfile?>(null) }
            var isCheckingProfile by remember { mutableStateOf(true) }
            var networkError by remember { mutableStateOf<String?>(null) }
            var retryCount by remember { mutableIntStateOf(0) }
            val coroutineScope = rememberCoroutineScope()

            var isDarkTheme by remember { mutableStateOf(false) }
            var isEnglish by remember { mutableStateOf(false) }
            val context = LocalContext.current
            val prefs = remember { context.getSharedPreferences("AppPrefs", Context.MODE_PRIVATE) }

            var globalProfileImageUri by remember {
                val savedUri = prefs.getString("profile_uri", null)
                mutableStateOf(if (savedUri != null) Uri.parse(savedUri) else null)
            }
            var dailyLimitMinutes by remember { mutableStateOf(prefs.getInt("daily_limit_minutes", 240)) }

            LaunchedEffect(sessionStatus, retryCount) {
                when (sessionStatus) {
                    is SessionStatus.Authenticated -> {
                        isCheckingProfile = true
                        networkError = null
                        try {
                            val authUser = SupabaseManager.client.auth.currentUserOrNull()
                            if (authUser != null) {
                                val profile = SupabaseManager.client.from("users")
                                    .select { filter { eq("auth_id", authUser.id) } }
                                    .decodeSingleOrNull<UserProfile>()

                                currentUserProfile = profile
                                if (profile != null) {
                                    isDarkTheme = profile.isDarkTheme
                                    isEnglish = profile.isEnglish
                                    prefs.edit().putString("current_username", profile.username).apply()
                                    val serviceIntent = Intent(context, ShieldBlockerService::class.java)
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                        context.startForegroundService(serviceIntent)
                                    } else {
                                        context.startService(serviceIntent)
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            networkError = if (isEnglish) {
                                "No internet connection. Please check your network and try again."
                            } else {
                                "Tidak ada koneksi internet. Moritarium membutuhkan internet untuk menyinkronkan datamu."
                            }
                        } finally {
                            isCheckingProfile = false
                        }
                    }
                    is SessionStatus.NotAuthenticated -> {
                        currentUserProfile = null
                        networkError = null
                        isCheckingProfile = false
                    }
                    else -> {
                        isCheckingProfile = true
                    }
                }
            }
            val view = LocalView.current
            if (!view.isInEditMode) {
                SideEffect {
                    val window = (view.context as ComponentActivity).window
                    WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDarkTheme
                }
            }

            MaterialTheme(
                colorScheme = if (isDarkTheme) darkColorScheme() else lightColorScheme(),
                typography = CustomTypography
            ) {
                when {
                    isCheckingProfile -> {
                        Box(Modifier.fillMaxSize().background(BgLight), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = BrandColor)
                        }
                    }
                    networkError != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(if (isDarkTheme) BgDark else BgLight)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = if (isEnglish) "You're Offline" else "Kamu Sedang Offline",
                                color = if (isDarkTheme) Color.White else ColorDarkGray,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = networkError!!,
                                color = ColorGray,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(24.dp))
                            Button(
                                onClick = { retryCount++ },
                                colors = ButtonDefaults.buttonColors(containerColor = BrandColor)
                            ) {
                                Text(if (isEnglish) "Try Again" else "Coba Lagi", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    sessionStatus is SessionStatus.NotAuthenticated -> {
                        AuthScreen(onAuthSuccess = { })
                    }
                    currentUserProfile == null -> {
                        UsernameSetupScreen(onProfileCreated = { createdProfile ->
                            currentUserProfile = createdProfile
                            isDarkTheme = createdProfile.isDarkTheme
                            isEnglish = createdProfile.isEnglish
                            prefs.edit().putString("current_username", createdProfile.username).apply()
                            val serviceIntent = Intent(context, ShieldBlockerService::class.java)
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                                context.startForegroundService(serviceIntent)
                            } else {
                                context.startService(serviceIntent)
                            }
                        })
                    }
                    else -> {
                        val profile = currentUserProfile!!
                        val navController = rememberNavController()
                        Scaffold(
                            bottomBar = { CustomBottomNavBar(navController = navController, isDarkTheme = isDarkTheme) }
                        ) { innerPadding ->
                            NavHost(
                                navController = navController,
                                startDestination = "dashboard",
                                modifier = Modifier.padding(innerPadding)
                            ) {
                                composable("dashboard") {
                                    DashboardScreen(
                                        isDarkTheme = isDarkTheme,
                                        isEnglish = isEnglish,
                                        username = profile.username,
                                        authId = profile.authId,
                                        totalTrees = profile.totalTrees,
                                        avatarUrl = profile.avatarUrl,
                                        profileImageUri = globalProfileImageUri,
                                        dailyLimitMinutes = dailyLimitMinutes,
                                        onAvatarUploaded = { newUrl ->
                                            currentUserProfile = profile.copy(avatarUrl = newUrl)
                                        },
                                        onProfileImageChange = { uri ->
                                            globalProfileImageUri = uri
                                            prefs.edit().putString("profile_uri", uri.toString()).apply()
                                        },
                                        onProfileClick = { navController.navigate("profile") },
                                        onStreakClick = { navController.navigate("streak") }
                                    )
                                }
                                composable("blocker") {
                                    AntiDistractionScreen(
                                        isDarkTheme = isDarkTheme,
                                        isEnglish = isEnglish,
                                        username = profile.username,
                                        isStrictModeActive = profile.isStrictMode,
                                        onStrictModeChange = { newStrictState ->
                                            currentUserProfile = profile.copy(isStrictMode = newStrictState)
                                        }
                                    )
                                }
                                composable("shield") {
                                    ShieldScreen(
                                        isDarkTheme = isDarkTheme,
                                        isEnglish = isEnglish,
                                        username = profile.username,
                                        isStrictModeActive = profile.isStrictMode
                                    )
                                }
                                composable("shop") {
                                    ShopScreen(
                                        isDarkTheme = isDarkTheme,
                                        isEnglish = isEnglish,
                                        username = profile.username,
                                        currentTotalTrees = profile.totalTrees,
                                        onTreeAdded = { updatedTotal ->
                                            currentUserProfile = profile.copy(totalTrees = updatedTotal)
                                        }
                                    )
                                }
                                composable("streak") {
                                    StreakScreen(
                                        isDarkTheme = isDarkTheme,
                                        isEnglish = isEnglish,
                                        username = profile.username,
                                        totalTrees = profile.totalTrees,
                                        onTotalTreesUpdated = { updatedTotal ->
                                            currentUserProfile = profile.copy(totalTrees = updatedTotal)
                                        },
                                        onBackClick = { navController.popBackStack() }
                                    )
                                }
                                composable("profile") {
                                    ProfileScreen(
                                        isDarkTheme = isDarkTheme,
                                        isEnglish = isEnglish,
                                        onThemeChange = { newTheme ->
                                            isDarkTheme = newTheme
                                            coroutineScope.launch {
                                                try {
                                                    SupabaseManager.client.from("users").update({
                                                        set("is_dark_theme", newTheme)
                                                    }) { filter { eq("username", profile.username) } }
                                                } catch (_: Exception) { }
                                            }
                                        },
                                        onLanguageChange = { newLang ->
                                            isEnglish = newLang
                                            coroutineScope.launch {
                                                try {
                                                    SupabaseManager.client.from("users").update({
                                                        set("is_english", newLang)
                                                    }) { filter { eq("username", profile.username) } }
                                                } catch (_: Exception) { }
                                            }
                                        },
                                        avatarUrl = profile.avatarUrl,
                                        profileImageUri = globalProfileImageUri,
                                        userName = profile.displayName,
                                        userHandle = "@${profile.username}",
                                        authId = profile.authId,
                                        totalTrees = profile.totalTrees,
                                        onUpdateProfile = { newName, newHandle ->
                                            val cleanUsername = newHandle.removePrefix("@").trim()
                                            coroutineScope.launch {
                                                try {
                                                    SupabaseManager.client.from("users").update({
                                                        set("display_name", newName)
                                                        set("username", cleanUsername)
                                                    }) { filter { eq("username", profile.username) } }
                                                    prefs.edit().putString("current_username", cleanUsername).apply()
                                                    currentUserProfile = profile.copy(
                                                        displayName = newName,
                                                        username = cleanUsername
                                                    )
                                                } catch (_: Exception) { }
                                            }
                                        },
                                        onAvatarUploaded = { newUrl ->
                                            currentUserProfile = profile.copy(avatarUrl = newUrl)
                                        },
                                        onProfileImageChange = { uri ->
                                            globalProfileImageUri = uri
                                            prefs.edit().putString("profile_uri", uri.toString()).apply()
                                        },
                                        onBackClick = { navController.popBackStack() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        SupabaseManager.client.handleDeeplinks(intent)
    }
}

@Composable
fun CustomBottomNavBar(navController: NavHostController, isDarkTheme: Boolean) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val bgColor = if (isDarkTheme) Color(0xFF1E2128) else Color.White
    val navItemModifier = Modifier.padding(vertical = 4.dp)
    val itemColors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent)

    NavigationBar(containerColor = bgColor, tonalElevation = 0.dp, modifier = Modifier.height(65.dp)) {
        val homeSelected = currentRoute == "dashboard"
        NavigationBarItem(
            icon = {
                Icon(
                    painterResource(id = R.drawable.home),
                    "Home",
                    tint = Color.Unspecified,
                    modifier = Modifier.size(26.dp).alpha(if (homeSelected) 1f else 0.5f)
                )
            },
            selected = homeSelected,
            onClick = { navigateToTab(navController, "dashboard") },
            modifier = navItemModifier,
            colors = itemColors
        )
        val blockerSelected = currentRoute == "blocker"
        NavigationBarItem(
            icon = {
                Icon(
                    painterResource(id = if (blockerSelected) R.drawable.lock_closed else R.drawable.lock_open),
                    "Blocker",
                    tint = Color.Unspecified,
                    modifier = Modifier.size(26.dp).alpha(if (blockerSelected) 1f else 0.5f)
                )
            },
            selected = blockerSelected,
            onClick = { navigateToTab(navController, "blocker") },
            modifier = navItemModifier,
            colors = itemColors
        )
        val shieldSelected = currentRoute == "shield"
        NavigationBarItem(
            icon = {
                Icon(
                    painterResource(id = R.drawable.shield),
                    "Shield",
                    tint = Color.Unspecified,
                    modifier = Modifier.size(26.dp).alpha(if (shieldSelected) 1f else 0.5f)
                )
            },
            selected = shieldSelected,
            onClick = { navigateToTab(navController, "shield") },
            modifier = navItemModifier,
            colors = itemColors
        )
        val shopSelected = currentRoute == "shop"
        NavigationBarItem(
            icon = {
                Icon(
                    painterResource(id = R.drawable.store),
                    "Shop",
                    tint = Color.Unspecified,
                    modifier = Modifier.size(26.dp).alpha(if (shopSelected) 1f else 0.5f)
                )
            },
            selected = shopSelected,
            onClick = { navigateToTab(navController, "shop") },
            modifier = navItemModifier,
            colors = itemColors
        )
    }
}

fun navigateToTab(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun PlaceholderScreen(title: String, isDarkTheme: Boolean) {
    val bgColor = if (isDarkTheme) Color(0xFF112233) else Color(0xFFFFFFFF)
    val textColor = if (isDarkTheme) Color.White else Color(0xFF343434)
    Box(modifier = Modifier.fillMaxSize().background(bgColor), contentAlignment = Alignment.Center) {
        Text(text = title, color = textColor, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}