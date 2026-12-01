package com.radiosound.app

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.radiosound.app.data.FavoritesStore
import com.radiosound.app.data.Prefs
import com.radiosound.app.eq.EqualizerController
import com.radiosound.app.playback.PlayerConnection
import com.radiosound.app.ui.ColorsScreen
import com.radiosound.app.ui.EqualizerScreen
import com.radiosound.app.ui.LocalCombo
import com.radiosound.app.ui.MiniPlayer
import com.radiosound.app.ui.NowPlayingScreen
import com.radiosound.app.ui.StationsScreen
import com.radiosound.app.ui.ThemeStore
import com.radiosound.app.ui.toScheme
import com.radiosound.app.widget.RadioWidgetProvider

class MainActivity : ComponentActivity() {
    /** Sube cada vez que llega la orden «enseña la lista» (pulsar el logo del widget). */
    private var openSignal by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeStore.init(this)
        FavoritesStore.init(this)
        EqualizerController.init(this)
        PlayerConnection.connect(this)
        handleIntent(intent)

        setContent {
            val combo by ThemeStore.combo.collectAsState()
            val transparency by ThemeStore.appTransparency.collectAsState()
            DisposableEffect(combo.dark) {
                val transparent = android.graphics.Color.TRANSPARENT
                val style = if (combo.dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            MaterialTheme(colorScheme = combo.toScheme(1f - transparency / 100f)) {
                CompositionLocalProvider(LocalCombo provides combo) {
                    AppRoot(openSignal, ::pinWidget, ::minimize)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(i: Intent?) {
        if (i?.action == ACTION_OPEN_LIST) openSignal++
    }

    /** Minimizar: la app se va a segundo plano y se ve el escritorio con el widget; la radio sigue sonando. */
    private fun minimize() {
        moveTaskToBack(true)
    }

    /** Pide a Android que ponga el widget en el escritorio (el sistema pregunta donde). */
    private fun pinWidget() {
        val mgr = AppWidgetManager.getInstance(this)
        if (mgr.isRequestPinAppWidgetSupported) {
            mgr.requestPinAppWidget(ComponentName(this, RadioWidgetProvider::class.java), null, null)
        } else {
            Toast.makeText(
                this, "Mantén pulsado el escritorio > Widgets > RadioSound para añadirlo.", Toast.LENGTH_LONG,
            ).show()
        }
    }

    companion object {
        const val ACTION_OPEN_LIST = "com.radiosound.app.ABRIR_LISTA"
    }
}

@Composable
private fun AppRoot(openSignal: Int, pinWidget: () -> Unit, minimize: () -> Unit) {
    val ctx = LocalContext.current
    val combo = LocalCombo.current
    val ui by PlayerConnection.ui.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showNow by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // ---- Permiso de avisos (Android 13+): la notificacion con los mandos. Se pide una sola vez. ----
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        val p = Prefs.of(ctx)
        if (Build.VERSION.SDK_INT >= 33 && !p.getBoolean("avisos_pedidos", false) &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            p.edit().putBoolean("avisos_pedidos", true).apply()
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // ---- Pulsar el logo del widget: la lista, en la emisora que suena ----
    LaunchedEffect(openSignal) {
        if (openSignal > 0) {
            tab = 0
            showNow = false
        }
    }

    if (showNow) {
        NowPlayingScreen(ui, onMinimize = minimize) { showNow = false }
        return
    }

    // «Atras» en Ecualizador o Colores vuelve a la lista (antes cerraba la app).
    BackHandler(enabled = tab != 0) { tab = 0 }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Column {
                if (ui.hasMedia) MiniPlayer(ui) { showNow = true }
                NavigationBar {
                    val colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = combo.ink,
                        selectedTextColor = combo.ink,
                        indicatorColor = combo.primary.copy(alpha = 0.25f),
                        unselectedIconColor = combo.textMuted,
                        unselectedTextColor = combo.textMuted,
                    )
                    NavigationBarItem(
                        selected = tab == 0, onClick = { tab = 0 }, colors = colors,
                        icon = { Icon(Icons.Rounded.Radio, null) }, label = { Text("Emisoras") },
                    )
                    NavigationBarItem(
                        selected = tab == 1, onClick = { tab = 1 }, colors = colors,
                        icon = { Icon(Icons.Rounded.Equalizer, null) }, label = { Text("Ecualizador") },
                    )
                    NavigationBarItem(
                        selected = tab == 2, onClick = { tab = 2 }, colors = colors,
                        icon = { Icon(Icons.Rounded.Palette, null) }, label = { Text("Colores") },
                    )
                }
            }
        },
    ) { padding ->
        val body = Modifier.padding(padding)
        when (tab) {
            0 -> StationsScreen(
                ui, listState, openSignal,
                onOpenNow = { showNow = true },
                onPinWidget = pinWidget,
                onMinimize = minimize,
                modifier = body,
            )
            1 -> EqualizerScreen({ tab = 0 }, body)
            else -> ColorsScreen({ tab = 0 }, body)
        }
    }
}
