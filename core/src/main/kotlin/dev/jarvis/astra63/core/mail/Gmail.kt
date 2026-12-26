package dev.jarvis.astra63.core.mail

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.knowledge.Refused
import dev.jarvis.astra63.core.knowledge.Web
import dev.jarvis.astra63.core.knowledge.articleParagraphs
import dev.jarvis.astra63.core.knowledge.decodeEntities
import dev.jarvis.astra63.core.knowledge.objects
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Base64
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Gmail, through Google's own interface and with a permission that only allows reading. Every request is a GET, and
 * Google refuses anything else for this permission.
 *
 * @param token What Google gave the owner's phone to prove who asks. Asked again, with true, when the old one ran out.
 */
class Gmail(private val signedIn: () -> Boolean, connect: (URL) -> HttpURLConnection, private val token: suspend (Boolean) -> String) : Mailbox {
    override val open get() = signedIn()
    private val web = Web(connect, "PersonalAssistant/1.0 (Android app)", depth = 16)
    private val zone get() = ZoneId.systemDefault()

    override suspend fun find(search: Search, most: Int): Found = coroutineScope {
        val query = URLEncoder.encode(search.asGmail(), "UTF-8")
        val reply = get("messages?maxResults=$COUNTED&q=$query")
        val ids = reply["messages"].objects().mapNotNull { it["id"] as? String }
        val letters = ids.take(most).map { async { letter(get("messages/$it?format=metadata&metadataHeaders=From&metadataHeaders=Subject")) } }.awaitAll()
        Found(letters.filterNotNull().sortedByDescending { it.at }, ids.size.takeIf { reply["nextPageToken"] == null })
    }

    override suspend fun read(letter: Letter): Letter {
        val message = get("messages/${letter.id}?format=full")
        val payload = message["payload"] as? Map<*, *>
        val plain = payload?.text("text/plain")
        val text = plain?.takeIf { it.isNotBlank() } ?: payload?.text("text/html")?.let { articleParagraphs(it).joinToString("\n\n") }
        // Google's own first words, for an email that is only a picture or can't be taken apart.
        return letter.copy(text = text?.takeIf { it.isNotBlank() } ?: decodeEntities(message["snippet"] as? String ?: ""))
    }

    private suspend fun get(path: String): Map<*, *> {
        repeat(2) { again ->
            try {
                return web.ask("$ADDRESS/$path", mapOf("Authorization" to "Bearer ${token(again > 0)}"))
            } catch (refused: Refused) {
                when {
                    refused.status == 401 && again == 0 -> Unit
                    refused.status == 403 -> throw PartFailure("Google won’t let me read your emails yet. Switch Gmail on for this app in Settings, under Email. If you just did, wait a few minutes.")
                    refused.status == 401 -> throw PartFailure("Google didn’t let me read your emails. Sign in again in Settings, under Email.")
                    refused.status == 429 -> throw PartFailure("Google asks me to wait before I look at your emails again. Try again in a minute.")
                    else -> throw PartFailure("Gmail didn’t answer properly. Try again in a minute.")
                }
            }
        }
        throw PartFailure("Google didn’t let me read your emails. Sign in again in Settings, under Email.")
    }

    private fun letter(message: Map<*, *>): Letter? {
        val payload = message["payload"] as? Map<*, *>
        fun header(name: String) = payload?.get("headers").objects().firstOrNull { (it["name"] as? String).equals(name, ignoreCase = true) }?.get("value") as? String
        val at = (message["internalDate"] as? String)?.toLongOrNull() ?: return null
        return Letter(
            message["id"] as? String ?: return null, header("From").orEmpty(), header("Subject").orEmpty(), ZonedDateTime.ofInstant(Instant.ofEpochMilli(at), zone),
            unread = "UNREAD" in (message["labelIds"] as? List<*>).orEmpty(),
        )
    }

    /** The first part of this [kind], however deep it lies. Attachments are never read. */
    private fun Map<*, *>.text(kind: String): String? {
        if ((get("filename") as? String).orEmpty().isNotEmpty()) return null
        if ((get("mimeType") as? String).equals(kind, ignoreCase = true)) {
            val data = (get("body") as? Map<*, *>)?.get("data") as? String ?: return null
            val type = get("headers").objects().firstOrNull { (it["name"] as? String).equals("Content-Type", ignoreCase = true) }?.get("value") as? String
            return try {
                String(Base64.getUrlDecoder().decode(data.trimEnd('=')), charset(type))
            } catch (_: IllegalArgumentException) {
                null
            }
        }
        return get("parts").objects().firstNotNullOfOrNull { it.text(kind) }
    }

    private fun charset(type: String?): Charset = try {
        Charset.forName(CHARSET.find(type.orEmpty())?.groupValues?.get(1) ?: "UTF-8")
    } catch (_: IllegalArgumentException) {
        Charsets.UTF_8
    }

    private companion object {
        const val ADDRESS = "https://gmail.googleapis.com/gmail/v1/users/me"

        /** Nobody needs to know whether there are 51 or 60. */
        const val COUNTED = 50
        val CHARSET = Regex("""(?i)charset="?([\w.:-]+)""")
    }
}

/** What people type into Gmail's own search. */
internal fun Search.asGmail(): String = buildList {
    if (from != null || words != null) add("in:anywhere -in:spam -in:trash -in:sent") else add("in:inbox -category:promotions -category:social")
    if (unread) add("is:unread")
    from?.let { add("from:(${it.plain()})") }
    words?.let { add("(${it.plain()})") }
    since?.let { add("after:${it.toEpochSecond()}") }
    until?.let { add("before:${it.toEpochSecond()}") }
}.joinToString(" ")

/** Words only, so that nothing in them is taken for one of Gmail's own commands. */
private fun String.plain() = Regex("""[\p{L}\p{N}'’@._+-]+""").findAll(this).map { it.value.trimStart('-', '+') }.filter { it.isNotEmpty() }.joinToString(" ")
