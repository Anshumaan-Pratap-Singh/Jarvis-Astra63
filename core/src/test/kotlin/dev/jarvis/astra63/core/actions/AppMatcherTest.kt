package dev.jarvis.astra63.core.actions

import org.junit.Assert.assertEquals
import org.junit.Test

class AppMatcherTest {
    private val apps = listOf(
        "Spotify", "WhatsApp", "WhatsApp Business", "YouTube", "YouTube Music", "Google Maps", "Chrome", "Gmail", "Netflix", "TikTok",
        "Instagram", "Messages", "Messenger", "Camera", "Calendar", "Calculator", "Clock", "Notes", "Notion", "Monzo", "BBC News",
        "BBC Sounds", "Sleep as Android", "Microsoft Teams", "Settings", "Duolingo", "X", "Pokémon GO", "1Password",
    ).map { InstalledApp(it, "app." + it.lowercase().replace(" ", ".")) }

    private fun find(name: String, among: List<InstalledApp> = apps) = when (val match = matchApp(name, among)) {
        is AppMatch.One -> match.app.name
        is AppMatch.Ask -> "ask " + match.apps.joinToString { it.name }
        AppMatch.None -> "none"
    }

    @Test fun opensTheRightApp() {
        for ((spoken, expected) in listOf(
            "spotify" to "Spotify", "whatsapp" to "WhatsApp", "whats app" to "WhatsApp", "whats up" to "WhatsApp", "you tube" to "YouTube",
            "youtube music" to "YouTube Music", "maps" to "Google Maps", "google maps" to "Google Maps", "google chrome" to "Chrome",
            "g mail" to "Gmail", "net flicks" to "Netflix", "tick tock" to "TikTok", "insta gram" to "Instagram", "messages" to "Messages",
            "calendar" to "Calendar", "calender" to "Calendar", "teams" to "Microsoft Teams", "duo lingo" to "Duolingo", "x" to "X",
            "pokemon go" to "Pokémon GO", "one password" to "1Password", "bbc news" to "BBC News", "spot if i" to "Spotify",
        )) assertEquals(spoken, expected, find(spoken))
    }

    @Test fun asksInsteadOfOpeningANearMiss() {
        assertEquals("ask Monzo", find("mono"))
        assertEquals("ask Sleep as Android", find("sleep"))
        assertEquals("ask BBC News, BBC Sounds", find("bbc"))
        assertEquals("ask YouTube Music", find("youtube", apps.filter { it.name != "YouTube" }))
        assertEquals("ask WhatsApp Business", find("whatsapp", apps.filter { it.name != "WhatsApp" }))
    }

    @Test fun findsNothingForAnAppThatIsNotThere() {
        for (name in listOf("tinder", "signal", "photoshop", "a", "", "bank", "disney plus")) assertEquals(name, "none", find(name))
    }

    @Test fun asksWhenTwoAppsShareAName() {
        val two = listOf(InstalledApp("Calendar", "com.google.android.calendar"), InstalledApp("Calendar", "com.xiaomi.calendar"))
        assertEquals("ask Calendar, Calendar", find("calendar", two))
    }
}
