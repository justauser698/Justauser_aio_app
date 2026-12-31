package com.example.evilboiapp

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.example.evilboiapp.ui.theme.EvilboiappTheme

private const val PREFS_NAME = "app_prefs"
private const val KEY_DARK_MODE = "dark_mode"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedDark = if (prefs.contains(KEY_DARK_MODE)) {
            prefs.getBoolean(KEY_DARK_MODE, false)
        } else {
            null
        }
        if (savedDark != null) {
            val targetNightMask = if (savedDark) {
                Configuration.UI_MODE_NIGHT_YES
            } else {
                Configuration.UI_MODE_NIGHT_NO
            }
            val currentNightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            if (currentNightMask != targetNightMask) {
                applyAppNightMode(savedDark)
            }
            syncSiteThemeCookies(savedDark)
            applySystemBarTheme(savedDark)
        } else {
            enableEdgeToEdge()
        }
        setContent {
            val systemDark = isSystemInDarkTheme()
            var isDark by remember { mutableStateOf(savedDark ?: systemDark) }

            LaunchedEffect(isDark) {
                applySystemBarTheme(isDark)
            }

            EvilboiappTheme(darkTheme = isDark) {
                EvilboiappApp(
                    isDark = isDark,
                    onThemeChange = { selectedDark ->
                        if (selectedDark != isDark) {
                            prefs.edit().putBoolean(KEY_DARK_MODE, selectedDark).apply()
                            syncSiteThemeCookies(selectedDark)
                            isDark = selectedDark
                            applySystemBarTheme(selectedDark)
                            val targetNightMask = if (selectedDark) {
                                Configuration.UI_MODE_NIGHT_YES
                            } else {
                                Configuration.UI_MODE_NIGHT_NO
                            }
                            val currentNightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                            applyAppNightMode(selectedDark)
                            if (currentNightMask == targetNightMask) {
                                recreate()
                            }
                        }
                    }
                )
            }
        }
    }

    private fun applyAppNightMode(isDark: Boolean) {
        val uiModeManager = getSystemService(UiModeManager::class.java)
        val targetMode = if (isDark) {
            UiModeManager.MODE_NIGHT_YES
        } else {
            UiModeManager.MODE_NIGHT_NO
        }
        uiModeManager?.setApplicationNightMode(targetMode)
    }

    private fun applySystemBarTheme(isDark: Boolean) {
        enableEdgeToEdge(
            statusBarStyle = if (isDark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            },
            navigationBarStyle = if (isDark) {
                SystemBarStyle.dark(Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
            }
        )
    }
}

@PreviewScreenSizes
@Composable
fun EvilboiappApp(
    isDark: Boolean = isSystemInDarkTheme(),
    onThemeChange: (Boolean) -> Unit = {}
) {
    var currentDestination by rememberSaveable { mutableStateOf(AppDestinations.WEB) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    // Store the current URL for the browser bar
    val currentUrls = remember { mutableStateMapOf<AppDestinations, String>().apply {
        AppDestinations.entries.forEach { put(it, it.url) }
    } }
    
    var canGoBack by remember { mutableStateOf(false) }

    // Create and remember WebViews for each tab
    val webViews = remember {
        syncSiteThemeCookies(isDark)
        AppDestinations.entries.associateWith { destination ->
            WebView(context).apply {
                // Re-enable hardware acceleration (critical for video playback like Reels/YouTube)
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                
                // Enable full cookie support for logins
                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(true)
                cookieManager.setAcceptThirdPartyCookies(this, true)
                
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        cookieManager.flush()
                        url?.let { currentUrls[destination] = it }
                        if (destination == currentDestination) {
                            canGoBack = view?.canGoBack() == true
                        }
                    }

                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val url = request?.url?.toString() ?: return false
                        if (!url.startsWith("http://") && !url.startsWith("https://")) {
                            try {
                                val intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                                if (intent != null) {
                                    val fallbackUrl = intent.getStringExtra("browser_fallback_url")
                                    if (fallbackUrl != null) {
                                        view?.loadUrl(fallbackUrl)
                                        return true
                                    }
                                    if (context.packageManager.resolveActivity(intent, 0) != null) {
                                        context.startActivity(intent)
                                        return true
                                    }
                                }
                            } catch (_: Exception) {}
                            return true
                        }
                        return false
                    }
                }
                webChromeClient = WebChromeClient()
                @Suppress("SetJavaScriptEnabled")
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

                    loadWithOverviewMode = true
                    useWideViewPort = true
                    javaScriptCanOpenWindowsAutomatically = true
                    setSupportMultipleWindows(false) // Better stability for Instagram/YouTube

                    // Chrome-like User Agent that triggers dark mode on Google, YouTube, and Instagram
                    // Added a specific version and platform that Google Search honors for dark mode
                    // Also it dosent matter that is andrioid 13 it will work on older versions also
                    // noinspection SpellCheckingInspection
                    userAgentString = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
                }
                applyTheme(isDark)
                loadUrl(destination.url)
            }
        }
    }

    val activeWebView = webViews[currentDestination]

    // Handle physical back button
    BackHandler(enabled = showSettings || canGoBack) {
        if (showSettings) {
            showSettings = false
        } else {
            activeWebView?.goBack()
        }
    }

    LaunchedEffect(currentDestination) {
        canGoBack = activeWebView?.canGoBack() == true
    }

    // Sync theme settings and refresh browser when it changes after initial creation
    var isFirstThemeEffect by remember { mutableStateOf(true) }
    LaunchedEffect(isDark) {
        if (isFirstThemeEffect) {
            isFirstThemeEffect = false
            return@LaunchedEffect
        }
        syncSiteThemeCookies(isDark)
        webViews.values.forEach { webView ->
            webView.applyTheme(isDark)
            webView.post {
                try { webView.clearCache(true) } catch (_: Exception) {}
                try { webView.reload() } catch (_: Exception) {}
            }
        }
    }

    Scaffold(
        topBar = {
            if (showSettings) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showSettings = false }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { activeWebView?.goBack() },
                        enabled = canGoBack
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }

                    // URL Bar
                    var textState by remember(currentUrls[currentDestination]) {
                        mutableStateOf(currentUrls[currentDestination] ?: "")
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        BasicTextField(
                            value = textState,
                            onValueChange = { textState = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = TextStyle(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 14.sp
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    val finalUrl = if (!textState.startsWith("http")) {
                                        "https://$textState"
                                    } else textState
                                    activeWebView?.loadUrl(finalUrl)
                                    focusManager.clearFocus()
                                }
                            )
                        )
                        if (textState.isEmpty()) {
                            Text("Enter URL", color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), fontSize = 14.sp)
                        }
                    }

                    IconButton(onClick = { activeWebView?.post {
                        syncSiteThemeCookies(isDark)
                        try { activeWebView.applyTheme(isDark) } catch (_: Exception) {}
                        try { activeWebView.clearCache(true) } catch (_: Exception) {}
                        try { activeWebView.reload() } catch (_: Exception) {}
                    } }) {
                        Icon(Icons.Default.Refresh, "Reload")
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar {
                AppDestinations.entries.forEach { destination ->
                    NavigationBarItem(
                        icon = { Icon(painterResource(destination.icon), destination.label) },
                        label = { Text(destination.label) },
                        selected = !showSettings && destination == currentDestination,
                        onClick = {
                            showSettings = false
                            currentDestination = destination
                        }
                    )
                }
                Box(contentAlignment = Alignment.Center) {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Settings") },
                            leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                showSettings = true
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            if (showSettings) {
                SettingsScreen(
                    isDark = isDark,
                    onSelectTheme = { selectedDark ->
                        if (selectedDark != isDark) {
                            webViews.values.forEach { webView ->
                                try { webView.clearCache(true) } catch (_: Exception) {}
                            }
                            syncSiteThemeCookies(selectedDark)
                            onThemeChange(selectedDark)
                        }
                    }
                )
            } else {
                webViews.forEach { (destination, webView) ->
                    if (destination == currentDestination) {
                        AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    isDark: Boolean,
    onSelectTheme: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(vertical = 8.dp)
    ) {
        Text(
            text = "Appearance",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )

        ThemeOptionRow(
            title = "Light Mode",
            selected = !isDark,
            onClick = { onSelectTheme(false) }
        )

        ThemeOptionRow(
            title = "Dark Mode",
            selected = isDark,
            onClick = { onSelectTheme(true) }
        )

        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp))

        Spacer(modifier = Modifier.weight(1f))

        Text(
            text = "justauser app 2026-2026",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 24.dp)
        )
    }
}

@Composable
private fun ThemeOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun WebView.applyTheme(isDark: Boolean) {
    // Force background color to prevent theme bleeding
    setBackgroundColor(if (isDark) Color.BLACK else Color.WHITE)

    // Use safe calls and guards so this runs on API 31..37 (and other runtimes)
    try {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, isDark)
        }
    } catch (_: Throwable) { /* best-effort */ }

    try {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            @Suppress("DEPRECATION")
            val forceDark = if (isDark) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
            @Suppress("DEPRECATION")
            WebSettingsCompat.setForceDark(settings, forceDark)
        }
    } catch (_: Throwable) { /* best-effort */ }

    try {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK_STRATEGY)) {
            @Suppress("DEPRECATION")
            val strategy = WebSettingsCompat.DARK_STRATEGY_PREFER_WEB_THEME_OVER_USER_AGENT_DARKENING
            @Suppress("DEPRECATION")
            WebSettingsCompat.setForceDarkStrategy(settings, strategy)
        }
    } catch (_: Throwable) { /* best-effort */ }
}

private fun syncSiteThemeCookies(isDark: Boolean) {
    try {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)

        // Sync YouTube PREF cookie f6 dark-mode bit (0x400) while preserving all other PREF values.
        val ytUrl = "https://www.youtube.com"
        val existingCookies = cookieManager.getCookie(ytUrl)
        val prefValue = existingCookies
            ?.split(';')
            ?.map { it.trim() }
            ?.firstOrNull { it.startsWith("PREF=") }
            ?.removePrefix("PREF=")

        val params = linkedMapOf<String, String>()
        prefValue
            ?.split('&')
            ?.filter { it.contains('=') }
            ?.forEach { pair ->
                val key = pair.substringBefore('=')
                val value = pair.substringAfter('=')
                if (key.isNotEmpty()) {
                    params[key] = value
                }
            }

        val currentF6 = params["f6"]?.toLongOrNull(16) ?: 0L
        val updatedF6 = if (isDark) {
            currentF6 or 0x400L
        } else {
            currentF6 and 0x400L.inv()
        }

        if (updatedF6 != 0L) {
            params["f6"] = updatedF6.toString(16)
        } else {
            params.remove("f6")
        }

        val newPref = params.entries.joinToString("&") { "${it.key}=${it.value}" }
        if (newPref.isNotEmpty()) {
            cookieManager.setCookie(
                ytUrl,
                "PREF=$newPref; domain=.youtube.com; path=/; Secure; SameSite=Lax"
            )
        } else if (prefValue != null) {
            cookieManager.setCookie(
                ytUrl,
                "PREF=; domain=.youtube.com; path=/; Max-Age=0; Secure; SameSite=Lax"
            )
        }
        cookieManager.flush()
    } catch (_: Throwable) { /* best-effort */ }
}

enum class AppDestinations(
    val label: String,
    val icon: Int,
    val url: String,
) {
    WEB("Browser", R.drawable.ic_web, "https://www.google.com"),
    YOUTUBE("YouTube", R.drawable.ic_youtube, "https://www.youtube.com"),
    INSTAGRAM("Instagram", R.drawable.ic_instagram, "https://www.instagram.com"),
}
