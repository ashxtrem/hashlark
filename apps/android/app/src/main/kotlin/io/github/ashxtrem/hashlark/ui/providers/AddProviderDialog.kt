// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ashxtrem.hashlark.ui.providers

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ashxtrem.hashlark.core.DefinitionCheck
import io.github.ashxtrem.hashlark.core.ProviderView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Adds a Torznab endpoint (Jackett, Prowlarr, Bitmagnet) or a provider definition. */
@Composable
fun AddProviderDialog(
    vm: ProvidersViewModel,
    onDismiss: () -> Unit,
    onAdded: (ProviderView) -> Unit,
    initialYaml: String = "",
    initialFeed: String? = null,
    definition: Boolean = false,
) {
    val importing = definition || initialYaml.isNotEmpty()
    var name by rememberSaveable { mutableStateOf("") }
    var url by remember { mutableStateOf(feedUrl(initialFeed.orEmpty()) ?: initialFeed.orEmpty()) }
    var apiKey by remember { mutableStateOf(webAddress(initialFeed.orEmpty())?.getQueryParameter("apikey").orEmpty()) }
    var yaml by rememberSaveable { mutableStateOf(initialYaml) }
    var check by remember { mutableStateOf<DefinitionCheck?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val saving by vm.saving.collectAsStateWithLifecycle()

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString(throwOnInvalidSequence = false) }
            }.getOrNull()?.let { yaml = it.take(MAX_YAML_CHARS) }
        }
    }

    // Check the definition a moment after typing stops.
    LaunchedEffect(yaml, importing) {
        check = null
        if (importing && yaml.isNotBlank()) {
            delay(400)
            check = vm.checkDefinition(yaml)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (!importing) "Connect a server" else "Advanced setup") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!importing) {
                    Text(
                        "Paste a feed link from Jackett or Prowlarr. For Jackett you can also use its address on port 9117.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(name, { name = it }, label = { Text("Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        url, { input ->
                            val parsed = webAddress(input)
                            val key = parsed?.getQueryParameter("apikey")
                            if (key != null && feedUrl(input) != null) {
                                apiKey = key
                                url = feedUrl(input).orEmpty()
                            } else url = input
                        },
                        label = { Text("Feed link") },
                        placeholder = { Text("http://192.168.1.10:9117/api/v2.0/indexers/all/results/torznab/") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        apiKey, { apiKey = it },
                        label = { Text("API key (optional)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        "Paste a provider definition (YAML), or pick a .yml file. Definitions are declarative; they run no code.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = { pickFile.launch(arrayOf("*/*")) }) { Text("Pick a file…") }
                    OutlinedTextField(
                        yaml, { yaml = it.take(MAX_YAML_CHARS) },
                        label = { Text("Definition") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 280.dp),
                    )
                    check?.let { result ->
                        if (result.ok) {
                            Text("Valid: ${result.name ?: result.id} (version ${result.version ?: 1})", color = io.github.ashxtrem.hashlark.ui.theme.LocalStatusColors.current.ok)
                        } else {
                            result.errors.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && if (!importing) feedUrl(url) != null else check?.ok == true,
                onClick = {
                    scope.launch {
                        val added = if (!importing) vm.addTorznab(
                            name.trim().ifBlank { webAddress(url)?.host ?: "My server" },
                            feedUrl(url) ?: return@launch, apiKey.ifBlank { null },
                        ) else vm.addDefinition(yaml)
                        if (added != null) {
                            onAdded(added)
                            onDismiss()
                        }
                    }
                },
            ) { Text("Add and test") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private const val MAX_YAML_CHARS = 200_000
