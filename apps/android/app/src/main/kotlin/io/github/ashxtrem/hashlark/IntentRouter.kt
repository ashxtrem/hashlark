// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.ashxtrem.hashlark

import android.content.Intent
import android.net.Uri
import io.github.ashxtrem.hashlark.core.AddSource
import io.github.ashxtrem.hashlark.core.SearchIntent
import io.github.ashxtrem.hashlark.core.SearchQuery
import io.github.ashxtrem.hashlark.ui.AppEvent
import io.github.ashxtrem.hashlark.ui.Destination

/**
 * Turns the intents the app accepts into what the UI should do:
 *
 * - share text or an IMDb link (`ACTION_SEND`) and the text-selection menu
 *   (`ACTION_PROCESS_TEXT`) start a search;
 * - `hashlark://search?q=...` starts a search, `hashlark://repo?url=...` asks
 *   to add a repository (the user still has to confirm its signing key);
 * - a `.yml` file offers to add a provider definition (after a check);
 * - a `magnet:` link or a `.torrent` file goes to the built-in torrent client;
 * - the launcher shortcuts open a screen.
 */
object IntentRouter {
    const val ACTION_NEW_SEARCH = "io.github.ashxtrem.hashlark.action.NEW_SEARCH"
    const val ACTION_FAVORITES = "io.github.ashxtrem.hashlark.action.FAVORITES"
    const val ACTION_HISTORY = "io.github.ashxtrem.hashlark.action.HISTORY"

    /** Largest definition file that is read. */
    const val MAX_DEFINITION_BYTES = 200_000

    const val TORRENT_MIME_TYPE = "application/x-bittorrent"

    /**
     * @param readText reads the text behind a `content:` or `file:` Uri (`null` when it cannot be read).
     * @param readTorrent reads the bytes of a `.torrent` file (`null` when it cannot be read or is too big).
     */
    fun route(
        intent: Intent,
        readText: (Uri) -> String?,
        readTorrent: (Uri) -> ByteArray? = { null },
    ): AppEvent? = when (intent.action) {
        ACTION_NEW_SEARCH -> AppEvent.Navigate(Destination.Search)
        ACTION_FAVORITES -> AppEvent.Navigate(Destination.Favorites)
        ACTION_HISTORY -> AppEvent.Navigate(Destination.History)
        Intent.ACTION_SEND -> {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            val url = Regex("""(?:https?|hashlark)://[^\s]+""").find(text)?.value
            val query = SearchIntent.fromSharedText(text)
            if (url != null && query?.imdbId == null && !url.startsWith("hashlark://search")) {
                AppEvent.ImportSites(url)
            } else searchOf(text)
        }
        Intent.ACTION_PROCESS_TEXT -> searchOf(intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString())
        Intent.ACTION_VIEW -> intent.data?.let { fromUri(it, intent.type, readText, readTorrent) }
        else -> null
    }

    private fun searchOf(text: String?): AppEvent? =
        SearchIntent.fromSharedText(text)?.let { AppEvent.RunSearch(it) }

    private fun fromUri(
        uri: Uri,
        mimeType: String?,
        readText: (Uri) -> String?,
        readTorrent: (Uri) -> ByteArray?,
    ): AppEvent? {
        if (uri.scheme.equals("magnet", ignoreCase = true)) {
            return AppEvent.AddTorrent(AddSource.Magnet(uri.toString()))
        }
        if (uri.scheme == "hashlark") {
            return when (uri.host) {
                "sites", "feed" -> AppEvent.ImportSites(uri.toString())
                "repo" -> uri.getQueryParameter("url")?.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                    ?.let { AppEvent.ImportRepo(it, uri.getQueryParameters("id").toSet()) }
                "search" -> uri.getQueryParameter("q")
                    ?.let { SearchIntent.fromSharedText(it) }
                    ?.let { AppEvent.RunSearch(it) }
                else -> null
            }
        }
        if (uri.scheme == "content" || uri.scheme == "file") {
            if (isTorrentFile(uri, mimeType)) {
                val bytes = readTorrent(uri)?.takeIf { it.isNotEmpty() } ?: return null
                return AppEvent.AddTorrent(AddSource.Torrent(java.util.Base64.getEncoder().encodeToString(bytes)))
            }
            val yaml = readText(uri)?.takeIf { it.isNotBlank() } ?: return null
            return AppEvent.ImportDefinition(yaml, uri.lastPathSegment)
        }
        return null
    }

    /** Whether a `content:` or `file:` Uri is a `.torrent` file, by its type or its name. */
    fun isTorrentFile(uri: Uri, mimeType: String?): Boolean =
        mimeType.equals(TORRENT_MIME_TYPE, ignoreCase = true) ||
            uri.lastPathSegment?.endsWith(".torrent", ignoreCase = true) == true

    /** A `hashlark://search` link for a query, used by launcher shortcuts. */
    fun searchUri(query: SearchQuery): Uri = Uri.Builder()
        .scheme("hashlark")
        .authority("search")
        .appendQueryParameter("q", query.text.ifBlank { query.imdbId.orEmpty() })
        .build()
}
