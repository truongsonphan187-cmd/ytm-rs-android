package dev.son.ytmmobile

import java.net.URI
import org.json.JSONArray

object MusicPage {
    const val HOME = "https://music.youtube.com/"
    const val SIGN_IN = "https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F"
    private val videoId = Regex("[a-zA-Z0-9_-]{11}")

    fun radioUrl(seed: String?) = if (seed != null && videoId.matches(seed))
        "${HOME}watch?v=$seed&list=RDAMVM$seed" else HOME
    private val allowed = setOf("music.youtube.com","accounts.google.com","accounts.youtube.com",
        "consent.google.com","consent.youtube.com","www.youtube.com")

    fun host(url: String?): String? {
        val uri = runCatching { URI(url ?: return null) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.port != -1 || uri.rawUserInfo != null || '\\' in url.orEmpty()) return null
        return uri.host?.takeIf { it in allowed && uri.rawAuthority == it }
    }

    // evaluateJavascript returns a JSON array directly. Never trust URLs supplied by the page.
    fun songs(raw: String): List<Song> {
        if (raw.length > 300000) return emptyList()
        val rows = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until minOf(rows.length(),200)) {
                val row = rows.optJSONArray(i) ?: continue
                val id = row.optString(0)
                val title = row.optString(1).trim().take(256)
                if (!videoId.matches(id) || title.isBlank()) continue
                val artist = row.optString(2).trim().lineSequence().first().substringBefore(" • ").take(200)
                add(Song(id,title,artist,"https://i.ytimg.com/vi/$id/hqdefault.jpg"))
            }
        }
    }

    // Only visible song elements in the current page, never a login form or browser storage.
    const val READ = """
        (() => {
          if (location.origin !== 'https://music.youtube.com') return [];
          const inQueue = location.pathname === '/watch';
          const rows = inQueue ? document.querySelectorAll('a[href*="watch?"]')
             : document.querySelectorAll('ytmusic-responsive-list-item-renderer,ytmusic-two-row-item-renderer');
          const records = [];
          const visited = new Set();
          for (const node of rows) {
            if (!node.getClientRects().length) continue;
            const link = inQueue ? node : node.querySelector('a[href*="watch?"]');
            const row = inQueue ? (node.closest('ytmusic-player-queue-item,ytmusic-player-queue-item-renderer') || node.parentElement) : node;
            if (visited.has(row) || !link || link.origin !== location.origin || link.pathname !== '/watch') continue;
            const id = new URL(link.href).searchParams.get('v');
            const text = sel => row.querySelector(sel)?.textContent?.trim() || '';
            const title = link.getAttribute('aria-label') || text('.song-title') || text('.title') || link.textContent.trim();
            if (!id || !title) continue;
            visited.add(row);
            records.push([id,title.slice(0,256),(text('.byline') || text('.subtitle') || text('.secondary-flex-columns') || row.innerText.split('\n')[1] || '').slice(0,200)]);
            if (records.length >= 200) break;
          }
          return records;
        })()
    """
}
