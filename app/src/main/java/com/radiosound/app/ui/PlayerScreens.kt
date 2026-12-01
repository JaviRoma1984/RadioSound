package com.radiosound.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.radiosound.app.data.FavoritesStore
import com.radiosound.app.data.StationCatalog
import com.radiosound.app.playback.PlayerConnection
import com.radiosound.app.playback.PlayerUi

/** Lo que dice debajo del nombre: la cancion que anuncia la emisora, o el estado de la conexion. */
private fun statusLine(ui: PlayerUi): String = when {
    ui.error -> "No se puede sintonizar ahora"
    ui.connecting -> "Conectando…"
    ui.song.isNotBlank() -> ui.song
    ui.showPause -> "En directo"
    else -> "En pausa"
}

/** Barra pequena de abajo: logo, nombre, lo que suena y los mandos principales. Pulsarla abre la pantalla completa. */
@Composable
fun MiniPlayer(ui: PlayerUi, onOpen: () -> Unit) {
    val combo = LocalCombo.current
    val ctx = LocalContext.current
    val station = remember(ui.stationId) { StationCatalog.byId(ctx, ui.stationId) }
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            // Una radio en directo no tiene progreso: solo se anima la raya mientras conecta.
            if (ui.connecting) {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = combo.ink, trackColor = combo.border)
            } else {
                Box(Modifier.fillMaxWidth().height(2.dp).background(if (ui.showPause) combo.ink else combo.border))
            }
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StationLogo(station, Modifier.size(42.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(ui.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    Text(
                        statusLine(ui), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (ui.error) combo.danger else combo.textMuted, fontSize = 12.sp,
                    )
                }
                // Anterior · play/pausa (el mas grande) · siguiente
                IconButton(onClick = { PlayerConnection.previous() }, Modifier.size(46.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, "Emisora anterior", Modifier.size(30.dp))
                }
                IconButton(onClick = { PlayerConnection.togglePlayPause() }, Modifier.size(54.dp)) {
                    Icon(
                        if (ui.showPause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (ui.showPause) "Pausa" else "Play", Modifier.size(40.dp), tint = combo.ink,
                    )
                }
                IconButton(onClick = { PlayerConnection.next() }, Modifier.size(46.dp)) {
                    Icon(Icons.Rounded.SkipNext, "Emisora siguiente", Modifier.size(30.dp))
                }
            }
        }
    }
}

/** Pantalla completa de «Sonando». */
@Composable
fun NowPlayingScreen(ui: PlayerUi, onMinimize: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val combo = LocalCombo.current
    val favs by FavoritesStore.keys.collectAsState()
    val station = remember(ui.stationId) { StationCatalog.byId(ctx, ui.stationId) }

    BackHandler(onBack = onClose)

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.KeyboardArrowDown, "Cerrar", Modifier.size(32.dp)) }
                Text("Sonando", Modifier.weight(1f), textAlign = TextAlign.Center, color = combo.textMuted, fontSize = 14.sp)
                IconButton(onClick = onMinimize) { Icon(Icons.Rounded.Minimize, "Minimizar la app", tint = combo.ink) }
            }
            Spacer(Modifier.height(12.dp))
            StationLogo(station, Modifier.fillMaxWidth(0.78f).aspectRatio(1f), corner = 28.dp)
            Spacer(Modifier.height(24.dp))
            Text(
                ui.name, fontSize = 26.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (station != null) {
                Text(station.subtitle, color = combo.textMuted, fontSize = 14.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                when {
                    ui.error -> Text(statusLine(ui), color = combo.danger, fontSize = 15.sp, textAlign = TextAlign.Center)
                    ui.connecting -> {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = combo.ink)
                        Spacer(Modifier.width(10.dp))
                        Text("Conectando…", color = combo.textMuted, fontSize = 15.sp)
                    }
                    ui.showPause -> {
                        Box(Modifier.size(10.dp).background(Color(0xFFE53935), CircleShape))
                        Spacer(Modifier.width(8.dp))
                        Text("EN DIRECTO", color = combo.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    }
                    else -> Text("En pausa", color = combo.textMuted, fontSize = 15.sp)
                }
            }
            // Lo que anuncia la emisora (artista - titulo), si lo emite.
            if (ui.song.isNotBlank() && !ui.error && !ui.connecting) {
                Text(
                    ui.song, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, textAlign = TextAlign.Center,
                    maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (ui.error) {
                Text(
                    "Comprueba la conexión o prueba otra emisora.", color = combo.textMuted, fontSize = 13.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                // Corazon: favorita (sube a la cabeza de la lista).
                val fav = station != null && station.id in favs
                IconButton(onClick = { station?.let { FavoritesStore.toggle(ctx, it.id) } }, enabled = station != null) {
                    Icon(
                        if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        if (fav) "Quitar de favoritas" else "Marcar como favorita",
                        Modifier.size(28.dp),
                        tint = if (fav) combo.ink else combo.textMuted,
                    )
                }
                IconButton(onClick = { PlayerConnection.previous() }, Modifier.size(60.dp)) {
                    Icon(Icons.Rounded.SkipPrevious, "Emisora anterior", Modifier.size(42.dp))
                }
                Box(
                    Modifier.size(80.dp).background(combo.primary, CircleShape).clickable { PlayerConnection.togglePlayPause() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (ui.showPause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (ui.showPause) "Pausa" else "Play", Modifier.size(48.dp), tint = combo.onPrimary,
                    )
                }
                IconButton(onClick = { PlayerConnection.next() }, Modifier.size(60.dp)) {
                    Icon(Icons.Rounded.SkipNext, "Emisora siguiente", Modifier.size(42.dp))
                }
                // Web de la emisora.
                IconButton(
                    onClick = {
                        station?.web?.takeIf { it.isNotBlank() }?.let {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                    enabled = station != null,
                ) {
                    Icon(Icons.Rounded.Language, "Abrir la web de la emisora", Modifier.size(28.dp), tint = combo.textMuted)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                if (ui.count > 0) "Emisora ${ui.index + 1} de ${ui.count} de la lista" else "",
                color = combo.textMuted, fontSize = 12.sp,
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}
