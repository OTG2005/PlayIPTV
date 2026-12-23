package com.calmtv.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.calmtv.app.CalmApp
import com.calmtv.app.data.Account
import com.calmtv.app.data.CatalogCount
import com.calmtv.app.data.Kind
import com.calmtv.app.data.Labels
import com.calmtv.app.data.Look
import com.calmtv.app.data.Repository
import com.calmtv.app.data.Texture
import com.calmtv.app.data.ThemeMode
import com.calmtv.app.ui.theme.Velvet
import com.calmtv.app.ui.theme.VelvetIcons
import com.calmtv.app.ui.theme.tabular
import com.calmtv.app.ui.theme.velvetWallpaper
import kotlinx.coroutines.launch
import java.io.IOException
import java.text.DateFormat
import java.util.Date

private sealed interface Link {
    data object Checking : Link
    data object Connected : Link
    data class Down(val label: String) : Link
}

/** Playlists, background and theme. */
@Composable
fun HubPage(repo: Repository, look: Look, counts: Map<Kind, CatalogCount>, bottom: Dp, actions: HomeActions) {
    val store = CalmApp.instance.store
    val saved by store.accounts.collectAsStateWithLifecycle(null)
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf<Account?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    // "Connected" means the server accepted this login just now.
    val link by produceState<Link>(Link.Checking, attempt) {
        value = Link.Checking
        value = try {
            val r = repo.api.login()
            if (r.ok) Link.Connected else Link.Down("Signed out")
        } catch (_: IOException) {
            Link.Down("Offline")
        }
    }
    // Sizes of all three catalogs. Loads one after the other, because big ones are heavy.
    var counting by remember { mutableStateOf(true) }
    LaunchedEffect(attempt) {
        counting = true
        Kind.entries.forEach { refreshCount(repo, it, force = attempt > 0) }
        counting = false
    }

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Hub & Settings") { PrimaryButton("Add", actions.addAccount, icon = VelvetIcons.Plus) }
        val accounts = saved ?: return@Column // a moment later; drawn too early, the list would open below the playlists
        LazyColumn(
            contentPadding = dockPadding(bottom), verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize(),
        ) {
            val width = Modifier.widthIn(max = 640.dp).fillMaxWidth()
            // The playlist in use comes first.
            items(accounts.sortedBy { it.id != repo.account.id }, key = { it.id }) { acc ->
                val active = acc.id == repo.account.id
                PlaylistCard(
                    acc, if (active) link else null, if (active) counts else emptyMap(), counting, width,
                    onRetry = { attempt++ },
                    onUse = { scope.launch { store.setActive(acc.id) } },
                    onEdit = { actions.editAccount(acc.id) },
                    onRemove = { confirmDelete = acc },
                )
            }
            item(key = "texture") { TexturePicker(look.texture, width) { scope.launch { store.setTexture(it) } } }
            item(key = "theme") { ThemePicker(look.mode, width) { scope.launch { store.setThemeMode(it) } } }
        }
    }

    confirmDelete?.let { acc ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Remove ${acc.name}?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Its favorites and watch progress on this phone are removed too.") },
            confirmButton = {
                TextButton(onClick = { scope.launch { store.removeAccount(acc.id) }; confirmDelete = null }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel", color = Velvet.colors.text) } },
        )
    }
}

@Composable
private fun PlaylistCard(
    acc: Account, link: Link?, counts: Map<Kind, CatalogCount>, counting: Boolean, modifier: Modifier,
    onRetry: () -> Unit, onUse: () -> Unit, onEdit: () -> Unit, onRemove: () -> Unit,
) {
    val c = Velvet.colors
    val active = link != null
    VelvetCard(
        modifier, elevated = active, selected = active, shape = MaterialTheme.shapes.large, borderWidth = if (active) 1.5.dp else 1.dp,
        onClick = if (active) null else onUse,
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(acc.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp))
                when (link) {
                    null -> Tag("Switch", c.button, c.text)
                    Link.Checking -> Tag("Checking…", c.button, c.muted)
                    Link.Connected -> Tag("Connected", c.liveSoft, c.liveText, dot = c.live)
                    is Link.Down -> Tag("${link.label} · Retry", c.accentSoft, c.accentSoftText, Modifier.clickable(role = Role.Button, onClick = onRetry), dot = c.accent)
                }
            }
            if (active) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Kind.LIVE to "Live", Kind.MOVIE to "VOD", Kind.SERIES to "Series").forEach { (kind, label) ->
                    Column(
                        Modifier.weight(1f).clip(MaterialTheme.shapes.small).background(c.well).padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // A dash, not a zero, when the server couldn't tell.
                        Text(counts[kind]?.let { Labels.number(it.total) } ?: if (counting) "…" else "–", style = MaterialTheme.typography.titleSmall.tabular())
                        Text(label, style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${acc.username} · ${acc.server.substringAfter("://")}", style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        acc.expires?.let { "Expires " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it * 1000)) } ?: "No expiry date",
                        style = MaterialTheme.typography.bodySmall, color = c.muted,
                    )
                }
                HeaderButton(VelvetIcons.Edit, "Edit ${acc.name}", onClick = onEdit)
                HeaderButton(VelvetIcons.Trash, "Remove ${acc.name}", Modifier.padding(start = 6.dp), onClick = onRemove)
            }
        }
    }
}

@Composable
private fun TexturePicker(selected: Texture, modifier: Modifier, onPick: (Texture) -> Unit) {
    val c = Velvet.colors
    VelvetCard(modifier, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(12.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth()) {
                SectionTitle("Background Texture", Modifier.weight(1f))
                Text(selected.label, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f).padding(start = 8.dp))
            }
            Texture.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { t ->
                        val on = t == selected
                        val shape = MaterialTheme.shapes.medium
                        Column(
                            Modifier.weight(1f).clip(shape).background(if (c.dark) c.well else c.card)
                                .border(if (on) 1.5.dp else 1.dp, if (on) c.accent else c.elevBorder, shape)
                                .selectable(on, role = Role.RadioButton) { onPick(t) }.padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(Modifier.fillMaxWidth().height(36.dp).clip(MaterialTheme.shapes.small).velvetWallpaper(t, c).border(1.dp, c.elevBorder, MaterialTheme.shapes.small))
                            Text(t.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemePicker(selected: ThemeMode, modifier: Modifier, onPick: (ThemeMode) -> Unit) {
    val c = Velvet.colors
    VelvetCard(modifier) {
        // With very large text the buttons move below the label.
        FlowRow(
            Modifier.padding(10.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            SectionTitle("Theme Mode", Modifier.weight(1f))
            ThemeMode.entries.forEach { m ->
                val on = m == selected
                Box(
                    Modifier.clip(MaterialTheme.shapes.small)
                        // The design marks the choice crimson on dark and near-black on light.
                        .background(if (!on) c.control else if (c.dark) c.accent else c.cta)
                        .selectable(on, role = Role.RadioButton) { onPick(m) }.padding(horizontal = 11.dp, vertical = 6.dp),
                ) { Text(m.label, style = MaterialTheme.typography.labelMedium, color = if (on) (if (c.dark) c.onAccent else c.onCta) else c.muted) }
            }
        }
    }
}

/** Add or edit an Xtream Codes login. Shown alone on first launch. */
@Composable
fun AccountEditor(existing: Account?, onBack: (() -> Unit)?, onSaved: () -> Unit) {
    val store = CalmApp.instance.store
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var server by rememberSaveable { mutableStateOf(existing?.server.orEmpty()) }
    var username by rememberSaveable { mutableStateOf(existing?.username.orEmpty()) }
    var password by rememberSaveable { mutableStateOf(existing?.password.orEmpty()) }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy) return
        busy = true; error = null
        scope.launch {
            try {
                val acc = Repository.signIn(name, server, username, password, existing?.id)
                store.saveAccount(acc, makeActive = true)
                onSaved()
            } catch (e: Exception) {
                error = e.message ?: "Couldn't sign in."
            } finally {
                busy = false
            }
        }
    }

    val c = Velvet.colors
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()).padding(horizontal = PagePadding),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            if (onBack != null) RoundGlassButton(VelvetIcons.Back, "Back", onBack, Modifier.padding(top = 12.dp))
            else {
                Spacer(Modifier.height(48.dp))
                Box(Modifier.size(52.dp).clip(MaterialTheme.shapes.large).background(c.accent), contentAlignment = Alignment.Center) {
                    Icon(VelvetIcons.Tv, null, Modifier.size(26.dp), tint = c.onAccent)
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(if (existing == null) "Add your playlist" else "Edit playlist", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Text(
                "Enter the Xtream Codes details from your IPTV provider.",
                style = MaterialTheme.typography.bodyMedium, color = c.muted, modifier = Modifier.padding(top = 4.dp, bottom = 18.dp),
            )

            VelvetCard(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val shape = MaterialTheme.shapes.medium
                    val colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = c.well, unfocusedContainerColor = c.well,
                        focusedBorderColor = c.accent, unfocusedBorderColor = c.buttonBorder,
                        focusedLabelColor = if (c.dark) c.resume else c.accent, unfocusedLabelColor = c.muted, cursorColor = c.accent,
                    )
                    val wide = Modifier.fillMaxWidth()
                    OutlinedTextField(
                        server, { server = it }, label = { Text("Server link") }, placeholder = { Text("http://example.com:8080") },
                        singleLine = true, shape = shape, colors = colors, modifier = wide,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    )
                    OutlinedTextField(
                        username, { username = it }, label = { Text("Username") }, singleLine = true, shape = shape, colors = colors, modifier = wide,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    )
                    OutlinedTextField(
                        password, { password = it }, label = { Text("Password") }, singleLine = true, shape = shape, colors = colors, modifier = wide,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(if (showPassword) VelvetIcons.EyeOff else VelvetIcons.Eye, if (showPassword) "Hide password" else "Show password", Modifier.size(20.dp), tint = c.muted)
                            }
                        },
                    )
                    OutlinedTextField(
                        name, { name = it }, label = { Text("Name (optional)") }, placeholder = { Text("Living room") },
                        singleLine = true, shape = shape, colors = colors, modifier = wide,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                    PrimaryButton(
                        if (existing == null) "Sign in" else "Save", ::submit, Modifier.fillMaxWidth().padding(top = 4.dp),
                        enabled = server.isNotBlank(), large = true, busy = busy,
                    )
                }
            }
            Text(
                "Tip: you can paste your full M3U link (get.php?username=…&password=…) into the server field.",
                style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp),
            )
        }
    }
}
