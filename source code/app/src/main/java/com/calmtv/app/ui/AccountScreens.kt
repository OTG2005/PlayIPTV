package com.calmtv.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.calmtv.app.CalmApp
import com.calmtv.app.data.Account
import com.calmtv.app.data.Repository
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountsScreen(activeId: String?, onBack: () -> Unit, onAdd: () -> Unit, onEdit: (String) -> Unit) {
    val store = CalmApp.instance.store
    val accounts by store.accounts.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf<Account?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Playlists") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(accounts, key = { it.id }) { acc ->
                val active = acc.id == activeId
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().clickable {
                        scope.launch { store.setActive(acc.id) }
                        onBack()
                    },
                ) {
                    Row(Modifier.padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (active) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null,
                            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(acc.name, style = MaterialTheme.typography.titleMedium)
                            Text("${acc.username} · ${acc.server.substringAfter("://")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                acc.expires?.let { "Expires " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it * 1000)) } ?: "No expiry date",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onEdit(acc.id) }) { Icon(Icons.Rounded.Edit, "Edit") }
                        IconButton(onClick = { confirmDelete = acc }) { Icon(Icons.Rounded.DeleteOutline, "Remove") }
                    }
                }
            }
            item {
                TextButton(onClick = onAdd, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Icon(Icons.Rounded.Add, null); Spacer(Modifier.size(8.dp)); Text("Add a playlist")
                }
            }
        }
    }

    confirmDelete?.let { acc ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Remove ${acc.name}?") },
            text = { Text("Its favorites and watch progress on this phone are removed too.") },
            confirmButton = {
                TextButton(onClick = { scope.launch { store.removeAccount(acc.id) }; confirmDelete = null }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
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

    Column(
        Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.padding(top = 8.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
        } else {
            Spacer(Modifier.height(56.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(if (existing == null) "Add your playlist" else "Edit playlist", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Enter the Xtream Codes details from your IPTV provider.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 24.dp),
        )

        val fieldMod = Modifier.fillMaxWidth().padding(bottom = 12.dp)
        val shape = MaterialTheme.shapes.medium
        OutlinedTextField(
            server, { server = it }, label = { Text("Server link") }, placeholder = { Text("http://example.com:8080") },
            singleLine = true, shape = shape, modifier = fieldMod,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
        )
        OutlinedTextField(
            username, { username = it }, label = { Text("Username") }, singleLine = true, shape = shape, modifier = fieldMod,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
        )
        OutlinedTextField(
            password, { password = it }, label = { Text("Password") }, singleLine = true, shape = shape, modifier = fieldMod,
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Next),
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, if (showPassword) "Hide password" else "Show password")
                }
            },
        )
        OutlinedTextField(
            name, { name = it }, label = { Text("Name (optional)") }, placeholder = { Text("Living room") },
            singleLine = true, shape = shape, modifier = fieldMod,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )

        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 12.dp))
        }

        Button(
            onClick = ::submit,
            enabled = !busy && server.isNotBlank(),
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
            else Text(if (existing == null) "Sign in" else "Save")
        }
        Text(
            "Tip: you can paste your full M3U link (get.php?username=…&password=…) into the server field.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp, bottom = 32.dp),
        )
    }
}
