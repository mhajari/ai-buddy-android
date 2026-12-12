package com.aibuddy.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Base64

class PcToolsTest {
    private val shortcuts = listOf(
        "Spotify", "Uninstall Spotify", "Microsoft Word", "Word Viewer Help", "WhatsApp", "Google Chrome",
    )

    @Test fun exactNameWins() = assertEquals("Spotify", PcTools.bestMatch("spotify", shortcuts) { it })

    @Test fun prefixMatch() = assertEquals("WhatsApp", PcTools.bestMatch("whats", shortcuts) { it })

    @Test fun containsMatchPrefersShortest() = assertEquals("Microsoft Word", PcTools.bestMatch("word", shortcuts) { it })

    @Test fun skipsUninstallers() = assertNull(PcTools.bestMatch("uninstall", shortcuts) { it })

    @Test fun noMatch() = assertNull(PcTools.bestMatch("photoshop", shortcuts) { it })

    @Test fun findsShortcutFiles() {
        val dir = Files.createTempDirectory("startmenu").toFile()
        File(dir, "Spotify").mkdirs()
        File(dir, "Spotify/Spotify.lnk").writeText("x")
        File(dir, "notes.txt").writeText("x")
        assertEquals("Spotify.lnk", PcTools.findStartMenuShortcut("spotify", listOf(dir))?.name)
        dir.deleteRecursively()
    }

    @Test fun describesDurations() {
        assertEquals("5 minutes", PcTools.describe(300))
        assertEquals("1 hour 30 seconds", PcTools.describe(3630))
    }

    @Test fun knownAppsCoverBasics() {
        assertTrue(PcTools.KNOWN_APPS.containsKey("calculator"))
        assertTrue(PcTools.KNOWN_APPS.containsKey("notepad"))
    }
}

class GoogleApiTest {
    @Test fun readsDesktopClientFile() {
        val f = Files.createTempFile("client", ".json").toFile()
        f.writeText("""{"installed":{"client_id":"abc.apps.googleusercontent.com","client_secret":"s3cret"}}""")
        assertEquals("abc.apps.googleusercontent.com" to "s3cret", GoogleApi.readClientFile(f))
        f.delete()
    }

    @Test fun emailFromIdToken() {
        val payload = Base64.getUrlEncoder().withoutPadding().encodeToString("""{"email":"me@example.com"}""".toByteArray())
        assertEquals("me@example.com", GoogleApi.emailFromIdToken("h.$payload.sig"))
        assertNull(GoogleApi.emailFromIdToken("garbage"))
    }

    @Test fun unescapesSnippets() = assertEquals("Tom's \"deal\" & more", unescapeHtml("Tom&#39;s &quot;deal&quot; &amp; more"))
}

class DesktopPrefsTest {
    @Test fun savesAndReloads() {
        val f = File(Files.createTempDirectory("prefs").toFile(), "settings.properties")
        DesktopPrefs(f).apply { apiKey = " key123 "; quality = "quick"; handsFree = false }
        val again = DesktopPrefs(f)
        assertEquals("key123", again.apiKey)
        assertEquals("quick", again.quality)
        assertEquals(false, again.handsFree)
        assertEquals(DesktopPrefs.DEFAULT_MODEL, again.model)
    }
}
