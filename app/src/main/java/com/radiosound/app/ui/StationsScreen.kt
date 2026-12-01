@file:OptIn(ExperimentalMaterial3Api::class)

package com.radiosound.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.radiosound.app.art.LogoLoader
import com.radiosound.app.data.Chip
import com.radiosound.app.data.FavoritesStore
import com.radiosound.app.data.Station
import com.radiosound.app.data.StationCatalog
import com.radiosound.app.data.StationList
import com.radiosound.app.playback.PlayerConnection
import com.radiosound.app.playback.PlayerUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Ultima emisora a la que se llevo la lista: se recuerda aunque la pantalla se cierre y se vuelva a abrir. */
private object ListFocus {
    var lastId: String? = null
}

/** El logo de una emisora con el tamano que de el modificador; si falta la imagen, sus iniciales. */
@Composable
fun StationLogo(station: Station?, modifier: Modifier, corner: Dp = 10.dp) {
    val ctx = LocalContext.current.applicationContext
    val combo = LocalCombo.current
    val id = station?.id
    val bmp by produceState(initialValue = id?.let { LogoLoader.peek(it) }, id) {
        // Al cambiar de emisora en el mismo sitio (mini reproductor, «Sonando») hay que soltar el logo anterior.
        value = id?.let { LogoLoader.peek(it) }
        if (id != null && value == null && !LogoLoader.knownMissing(id)) {
            value = withContext(Dispatchers.IO) { LogoLoader.load(ctx, id) }
        }
    }
    Box(
        modifier.clip(RoundedCornerShape(corner)).background(if (bmp != null) Color.White else combo.surface2),
        contentAlignment = Alignment.Center,
    ) {
        val b = bmp
        when {
            b != null -> Image(b.asImageBitmap(), station?.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            station != null -> Text(station.initials, color = combo.ink, fontWeight = FontWeight.Bold)
            else -> Icon(Icons.Rounded.Radio, null, tint = combo.textMuted, modifier = Modifier.fillMaxSize(0.5f))
        }
    }
}

@Composable
fun StationsScreen(
    ui: PlayerUi,
    listState: LazyListState,
    focusSignal: Int,
    onOpenNow: () -> Unit,
    onPinWidget: () -> Unit,
    onMinimize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val combo = LocalCombo.current
    val focus = LocalFocusManager.current
    val catalog = remember { StationCatalog.get(ctx) }
    val favs by FavoritesStore.keys.collectAsState()
    var chip by rememberSaveable { mutableStateOf(Chip.TODAS.name) }
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    val current = Chip.valueOf(chip)
    val visible = remember(catalog, favs, current, query) { StationList.visible(catalog, favs, current, query) }

    // Una emisora nueva entre las favoritas sube a la cabeza de la lista. Si estabas arriba del todo, la lista conserva
    // el sitio (la que estaba primera pasa a ser la segunda) y la nueva quedaria escondida: se sube para que se vea.
    var prevFavCount by remember { mutableIntStateOf(favs.size) }
    LaunchedEffect(favs) {
        val added = favs.size - prevFavCount
        if (added > 0 && listState.firstVisibleItemIndex <= added) listState.animateScrollToItem(0)
        prevFavCount = favs.size
    }

    // Cuando pasa a sonar otra emisora (la tocas, la cambias con siguiente / anterior, el widget, los auriculares...),
    // la lista se desplaza y la pone en pantalla, en el centro. Si ya se ve entera, no se mueve nada.
    LaunchedEffect(ui.stationId) {
        val id = ui.stationId ?: return@LaunchedEffect
        if (id == ListFocus.lastId) return@LaunchedEffect // la misma de antes (p. ej. al volver de «Sonando»)
        ListFocus.lastId = id
        val index = visible.indexOfFirst { it.id == id }
        if (index < 0) return@LaunchedEffect
        // Se espera a que la lista tenga sus filas pintadas para saber que se ve y cuanto mide una fila.
        withTimeoutOrNull(600) { snapshotFlow { listState.layoutInfo.visibleItemsInfo.isNotEmpty() }.first { it } }
        val info = listState.layoutInfo
        val row = info.visibleItemsInfo.firstOrNull { it.index == index }
        val inView = row != null && row.offset >= 0 && row.offset + row.size <= info.viewportEndOffset
        if (!inView) {
            val size = row?.size ?: info.visibleItemsInfo.firstOrNull()?.size ?: 0
            listState.animateScrollToItem(index, -((info.viewportSize.height - size) / 2).coerceAtLeast(0))
        }
    }

    // Al venir del logo del widget: se enseña todo y se baja hasta la emisora que suena.
    LaunchedEffect(focusSignal) {
        if (focusSignal > 0) {
            chip = Chip.TODAS.name
            query = ""
            val i = StationList.visible(catalog, favs, Chip.TODAS, "").indexOfFirst { it.id == ui.stationId }
            if (i >= 0) listState.scrollToItem(i)
        }
    }

    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("RadioSound", maxLines = 1, fontWeight = FontWeight.SemiBold) },
            actions = {
                // Minimizar: la app desaparece y quedan el escritorio y el widget; la radio sigue sonando.
                IconButton(onClick = onMinimize) { Icon(Icons.Rounded.Minimize, "Minimizar la app", tint = combo.ink) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Más opciones") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Añadir widget al escritorio") },
                            onClick = { menu = false; onPinWidget() },
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            singleLine = true,
            placeholder = { Text("Buscar emisora", color = combo.textMuted) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = combo.textMuted) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Borrar la búsqueda", tint = combo.textMuted) }
                }
            },
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = combo.ink,
                cursorColor = combo.ink,
                unfocusedBorderColor = combo.border,
            ),
        )

        val chipColors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = combo.primary.copy(alpha = 0.28f),
            selectedLabelColor = combo.ink,
            selectedLeadingIconColor = combo.ink,
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Chip.entries.forEach { c ->
                FilterChip(
                    selected = current == c,
                    onClick = { chip = c.name },
                    label = { Text(c.label) },
                    leadingIcon = if (c == Chip.FAVORITAS) {
                        { Icon(Icons.Rounded.Favorite, null, Modifier.size(18.dp)) }
                    } else null,
                    colors = chipColors,
                )
            }
        }

        if (visible.isEmpty()) {
            EmptyMessage(
                when {
                    current == Chip.FAVORITAS && query.isBlank() -> "Aún no tienes emisoras favoritas.\nToca el corazón de una emisora para guardarla aquí."
                    else -> "No he encontrado ninguna emisora."
                },
            )
        } else {
            // La lista de siguiente / anterior es la del filtro elegido (Todas, Música...), NO la de la busqueda: buscar es solo
            // una forma de encontrar una emisora, y con una busqueda de un resultado «siguiente» no tendria adonde ir.
            val queue = remember(catalog, favs, current) { StationList.visible(catalog, favs, current, "").map { it.id } }
            LazyColumn(Modifier.fillMaxSize(), state = listState) {
                items(visible, key = { it.id }) { s ->
                    val isCurrent = ui.stationId == s.id
                    StationRow(
                        station = s,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && ui.showPause,
                        isFavorite = s.id in favs,
                        onPlay = {
                            focus.clearFocus()
                            if (isCurrent && ui.showPause) onOpenNow() else PlayerConnection.playStation(s.id, queue)
                        },
                        onFavorite = { FavoritesStore.toggle(ctx, s.id) },
                        modifier = Modifier.animateItem(),
                    )
                }
                item(key = "fin") { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun EmptyMessage(text: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Rounded.Radio, null, Modifier.size(56.dp), tint = LocalCombo.current.ink)
        Spacer(Modifier.height(16.dp))
        Text(text, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Una emisora: su logo, su nombre y de donde es; el corazon hueco la hace favorita (sube a la cabeza de la lista). */
@Composable
private fun StationRow(
    station: Station,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val combo = LocalCombo.current
    Row(
        modifier.fillMaxWidth().clickable(onClick = onPlay).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StationLogo(station, Modifier.size(52.dp), corner = 12.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                station.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 16.sp,
                color = if (isCurrent) combo.ink else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
            )
            Text(station.subtitle, color = combo.textMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (isPlaying) Icon(Icons.Rounded.GraphicEq, "Sonando", tint = combo.ink, modifier = Modifier.padding(end = 4.dp))
        IconButton(onClick = onFavorite) {
            Icon(
                if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                if (isFavorite) "Quitar de favoritas" else "Marcar como favorita",
                tint = if (isFavorite) combo.ink else combo.textMuted,
            )
        }
    }
}
