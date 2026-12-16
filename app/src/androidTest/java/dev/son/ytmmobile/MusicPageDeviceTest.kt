package dev.son.ytmmobile

import android.app.Activity
import android.content.Intent
import android.util.Log
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.Button
import androidx.core.view.descendants
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.Assume.assumeTrue

/** Opt in on a disposable, signed-out emulator only. Never log URLs, IDs or titles. */
class MusicPageDeviceTest {
    private fun scenario(seed: String?): ActivityScenario<MusicWebActivity> {
        assumeTrue(InstrumentationRegistry.getArguments().getString("guestTest") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return ActivityScenario.launchActivityForResult(
            Intent(context,MusicWebActivity::class.java).putExtra("seed",seed))
    }

    private fun read(page: ActivityScenario<MusicWebActivity>, js: String): String {
        val result = LinkedBlockingQueue<String>()
        page.onActivity {
            val web = (it.window.decorView as ViewGroup).descendants.filterIsInstance<WebView>().single()
            web.evaluateJavascript(js) { value -> result.offer(value ?: "null") }
        }
        return result.poll(5,TimeUnit.SECONDS) ?: error("WebView timeout")
    }

    private fun importList(seed: String?): List<String> = scenario(seed).use { page ->
        val deadline = System.currentTimeMillis()+35000
        var songs = emptyList<Song>()
        var unchanged = 0
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(800)
            val next = MusicPage.songs(read(page,MusicPage.READ))
            unchanged = if (next.size >= 10 && next == songs) unchanged+1 else 0
            songs = next
            if (unchanged >= 3) break
        }
        assertTrue("No songs on page",songs.size >= 10)
        val links = read(page,"""Array.from(document.links).filter(a =>
            a.pathname==='/watch' && a.getClientRects().length && a.hostname==='music.youtube.com'
            ).map(a => new URL(a.href).searchParams.get('v')).filter(Boolean)""")
        val anchors = JSONArray(links)
        val reference = List(anchors.length()) { anchors.getString(it) }.distinct()
        assertTrue(reference.size >= 10)
        val expected = songs.map { it.id }
        assertEquals("Ordered links",true,reference.take(10) == expected.distinct().take(10))
        page.onActivity {
            val action = (it.window.decorView as ViewGroup).descendants.filterIsInstance<Button>().last()
            assertTrue(action.isEnabled)
            action.performClick()
        }
        val response = page.result
        assertEquals(Activity.RESULT_OK,response.resultCode)
        val received = MusicPage.songs(response.resultData?.getStringExtra("songs").orEmpty()).map { it.id }
        assertTrue("List changed during import (${expected.size} -> ${received.size})",expected == received)
        Log.i("RadioCheck","Visible top 10 matched. Imported ${received.size} entries in order.")
        received
    }

    @Test fun home() { importList(null) }

    @Test fun radio() {
        for ((index,seed) in listOf("B45PFGE9xKE","lYBUbBu4W08").withIndex()) {
            val web = importList(seed).filterNot { it == seed }.distinct().take(20)
            val baseline = DesktopGuest.next(seed).filterNot { it == seed }.distinct().take(20)
            assertEquals(20,web.size)
            assertEquals(20,baseline.size)
            Log.i("RadioCheck","Seed $index web vs desktop guest: overlap=${web.intersect(baseline.toSet()).size}/20 sameRank=${web.zip(baseline).count { it.first == it.second }}/20")
        }
    }
}
