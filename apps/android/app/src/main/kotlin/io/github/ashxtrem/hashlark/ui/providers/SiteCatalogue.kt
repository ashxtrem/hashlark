// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ashxtrem.hashlark.ui.providers

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.net.toUri
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import io.github.ashxtrem.hashlark.core.Category
import io.github.ashxtrem.hashlark.core.ProviderSource
import io.github.ashxtrem.hashlark.core.ProviderView

internal fun webAddress(text: String): Uri? = text.trim().toUri().takeIf {
    it.scheme in listOf("https", "http") && !it.host.isNullOrBlank() && it.userInfo == null
}

internal fun setupLink(type: String, url: String?, ids: Set<String>): String =
    Uri.Builder().scheme("hashlark").authority(type).apply {
        url?.let { appendQueryParameter("url", it) }
        ids.forEach { appendQueryParameter("id", it) }
    }.build().toString()

internal fun siteMatches(site: ProviderView, query: String): Boolean {
    val text = query.trim().lowercase()
    if ('.' !in text) return text in site.name.lowercase() || text in site.id.lowercase() ||
        site.categories.any { text in it.label.lowercase() }
    val host = (webAddress(text) ?: webAddress("https://$text"))?.host?.removePrefix("www.") ?: return false
    val links = when (val source = site.source) {
        is ProviderSource.Definition -> source.links
        is ProviderSource.Torznab -> listOf(source.url)
        else -> if (site.id == "internet-archive") listOf("https://archive.org") else emptyList()
    }
    return links.any { webAddress(it)?.host?.lowercase()?.removePrefix("www.") == host }
}

internal fun feedUrl(value: String): String? {
    val uri = webAddress(value) ?: return null
    if (uri.queryParameterNames.any { it != "apikey" }) return null
    val path = uri.path.orEmpty().trimEnd('/')
    val builder = uri.buildUpon().clearQuery().fragment(null)
    if (uri.port == 9117 && path.isEmpty()) builder.path("/api/v2.0/indexers/all/results/torznab/api")
    else if (path.endsWith("/torznab")) builder.path("$path/api")
    return builder.build().toString()
}

@Composable
internal fun SiteCatalogue(
    sites: List<ProviderView>,
    vm: ProvidersViewModel,
    repos: ReposViewModel,
    incoming: String?,
    onDismiss: () -> Unit,
    onAdded: (ProviderView) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf<Category?>(null) }
    var selected by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var pack by rememberSaveable { mutableStateOf<String?>(null) }
    var feed by remember { mutableStateOf<String?>(null) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var qr by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    val packs by repos.repos.collectAsStateWithLifecycle()
    val testing by vm.testing.collectAsStateWithLifecycle()
    val reports by vm.reports.collectAsStateWithLifecycle()
    val busy by vm.saving.collectAsStateWithLifecycle()
    val shown = sites.filter { (filter == null || it.categories.isEmpty() || filter in it.categories) && siteMatches(it, query) }

    fun accept(value: String) {
        if (value.length > 8192) { message = "This link is too long."; return }
        val link = value.trim().toUri()
        val setup = link.scheme == "hashlark" && link.isHierarchical
        val type = if (setup) link.host else null
        val url = if (setup) link.getQueryParameter("url").orEmpty() else value
        val uri = webAddress(url)
        val ids = if (setup) link.getQueryParameters("id") else emptyList()
        filter = null
        query = ""
        selected = emptyList()
        message = ""
        when {
            type == "sites" && ids.isNotEmpty() -> {
                selected = ids.distinct()
                message = "Review the shared selection. Missing sites need their site pack first."
            }
            uri == null -> message = "Use a website address or a Hashlark link."
            type == "repo" || uri.lastPathSegment == "index.json" -> pack = value
            type == "feed" || uri.port == 9117 || uri.path.orEmpty().contains("/torznab") ||
                Regex("/[0-9]+/api/?$").containsMatchIn(uri.path.orEmpty()) -> feed = url
            else -> query = uri.host.orEmpty()
        }
    }

    val scan = rememberLauncherForActivityResult(ScanContract()) { it.contents?.let(::accept) }
    LaunchedEffect(incoming) { if (incoming != null) accept(incoming) }
    if (advanced || feed != null) {
        AddProviderDialog(vm, onDismiss = { advanced = false; feed = null }, onAdded = {
            onAdded(it)
            onDismiss()
        }, initialFeed = feed, definition = advanced)
        return
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 620.dp).fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Add search sites", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onDismiss) { Text("Done") }
                }
                OutlinedTextField(query, {
                    if (it.startsWith("hashlark://") || (it.length > query.length + 4 && webAddress(it) != null)) accept(it)
                    else query = it
                }, label = { Text("Site name or website address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(filter == null, { filter = null }, label = { Text("All") })
                    Category.entries.forEach { c -> FilterChip(filter == c, { filter = c }, label = { Text(c.label) }) }
                }
                LazyColumn(Modifier.weight(1f)) {
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { pack = "" }) { Text("Add pack") }
                            TextButton(onClick = {
                                scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                    .setOrientationLocked(false).setPrompt("Scan a Hashlark setup code").setBeepEnabled(false))
                            }) { Text("Scan QR") }
                            TextButton(onClick = {
                                val share = sites.filter { if (selected.isEmpty()) it.enabled else it.id in selected }
                                val first = share.firstOrNull()?.source
                                val repo = (first as? ProviderSource.Definition)?.repoId
                                val same = repo != null && repo != "builtin" && share.all { (it.source as? ProviderSource.Definition)?.repoId == repo }
                                val endpoint = (first as? ProviderSource.Torznab)?.url?.takeIf { share.size == 1 }
                                val url = endpoint ?: packs?.firstOrNull { same && it.id == repo }?.url
                                val public = url?.let(::webAddress)
                                when {
                                    share.isEmpty() -> message = "Select sites first."
                                    url != null && (public == null || public.query != null || public.fragment != null) ->
                                        message = "Only public addresses without passwords or keys can be shared."
                                    endpoint != null -> qr = setupLink("feed", endpoint, emptySet())
                                    else -> qr = setupLink(if (url != null) "repo" else "sites", url, share.map { it.id }.toSet())
                                }
                            }) { Text("Share QR") }
                        }
                        if (message.isNotEmpty()) Text(message)
                        if (shown.isEmpty()) Text("No match. Add a site pack or connect a server that supports this site.")
                    }
                    items(shown, key = { it.id }) { site ->
                        val checked = site.id in selected
                        Row(Modifier.fillMaxWidth().toggleable(checked, enabled = !busy, role = Role.Checkbox) {
                            selected = if (it) selected + site.id else selected - site.id
                        }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked, onCheckedChange = null)
                            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                                Text(site.name)
                                Text(when {
                                    site.id in testing -> "Checking…"
                                    reports[site.id]?.ok == false -> "Check site settings"
                                    reports[site.id]?.ok == true -> "Connected"
                                    else -> site.categories.joinToString { it.label }.ifBlank { "All categories" }
                                }, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(if (site.enabled) "On" else "Off")
                        }
                        HorizontalDivider()
                    }
                    item {
                        OutlinedButton(onClick = { feed = "" }, modifier = Modifier.fillMaxWidth()) { Text("Connect Jackett or Prowlarr") }
                        TextButton(onClick = { advanced = true }) { Text("Advanced • Import a definition") }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { selected = if (selected.isEmpty()) shown.map { it.id } else emptyList() }) {
                        Text(if (selected.isEmpty()) "Select all" else "Clear")
                    }
                    val available = sites.map { it.id }.intersect(selected.toSet())
                    Button(onClick = { vm.enable(available); selected = emptyList() }, enabled = !busy && available.isNotEmpty()) {
                        Text("Enable and test (" + available.size + ")")
                    }
                }
            }
        }
    }
    pack?.let { value ->
        val raw = value.trim().toUri()
        val link = raw.scheme == "hashlark" && raw.host == "repo"
        val url = if (link) raw.getQueryParameter("url").orEmpty() else value.trim()
        AlertDialog(onDismissRequest = { pack = null }, title = { Text("Add site pack") },
            text = { OutlinedTextField(value, { pack = it }, label = { Text("Paste a site pack link") }) },
            confirmButton = { TextButton(enabled = webAddress(url) != null, onClick = {
                val ids = if (link) raw.getQueryParameters("id").toSet() else emptySet()
                val known = packs?.firstOrNull { it.url == url }
                if (known != null) {
                    selected = ArrayList(sites.filter { (it.source as? ProviderSource.Definition)?.repoId == known.id && (ids.isEmpty() || it.id in ids) }.map { it.id })
                    pack = null
                    message = "Pack already installed. Review the selected sites."
                } else {
                    repos.requestAdd(url, ids)
                    onDismiss()
                }
            }) { Text("Review sites") } },
            dismissButton = { TextButton(onClick = { pack = null }) { Text("Cancel") } })
    }
    qr?.let { link ->
        val context = LocalContext.current
        val image = remember(link) { runCatching { BarcodeEncoder().encodeBitmap(link, BarcodeFormat.QR_CODE, 720, 720).asImageBitmap() }.getOrNull() }
        AlertDialog(onDismissRequest = { qr = null }, title = { Text("Share setup") },
            text = { Column {
                if (image != null) Image(image, "Setup QR code", Modifier.fillMaxWidth().aspectRatio(1f))
                else Text("Too many sites for a code. Share the link instead.")
                Text("Includes site IDs or a server address. Enter your API key on the other device.")
            } },
            confirmButton = { TextButton(onClick = {
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link), "Share setup"))
            }) { Text("Share link") } },
            dismissButton = { TextButton(onClick = { qr = null }) { Text("Done") } })
    }
}
