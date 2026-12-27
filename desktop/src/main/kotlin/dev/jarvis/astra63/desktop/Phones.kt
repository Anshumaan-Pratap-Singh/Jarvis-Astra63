package dev.jarvis.astra63.desktop

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.reflect.TypeToken
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.core.link.ComputerSide
import dev.jarvis.astra63.core.link.LinkBroken
import dev.jarvis.astra63.core.link.PairedPhone
import dev.jarvis.astra63.core.link.PairingDesk
import dev.jarvis.astra63.core.link.PhoneBook
import dev.jarvis.astra63.core.link.Thinker
import dev.jarvis.astra63.link.Device
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class PhonesState(
    val phones: List<PairedPhone> = emptyList(),
    /** What the phone has to read, while a new one may come in. */
    val code: String? = null,
    val opening: Boolean = false,
    /** Other devices can find this PC. */
    val reachable: Boolean = false,
    val working: Int = 0,
    val problem: String? = null,
)

/** The phones that may use this PC's language model and have images made, and nothing else on it. */
internal class Phones(private val jarvis: Jarvis, private val scope: CoroutineScope, private val alone: Boolean = false, port: Int = PORT) {
    private val settings = jarvis.settings
    private val device by lazy { Device(jarvis.deviceKey(), port, alone) }
    private val desk = PairingDesk()
    private val current = MutableStateFlow(PhonesState(read()))
    val state = current.asStateFlow()
    private var closing: Job? = null

    private val book = object : PhoneBook {
        override fun all() = current.value.phones

        override fun add(phone: PairedPhone) {
            change { phones -> phones.filter { it.id != phone.id } + phone }
            current.update { it.copy(code = null) }
        }
    }

    val name: String = settings.getString(NAME, null) ?: try {
        InetAddress.getLocalHost().hostName.takeIf { it.isNotBlank() && it != "localhost" }
    } catch (_: UnknownHostException) {
        null
    } ?: "Your PC"

    private val side = ComputerSide(name, jarvis.brain, ::thinker, book, desk, place = { device.placeNow() }, working = { many -> current.update { it.copy(working = many) } }, memory = jarvis.oneMemory, easel = jarvis.painting)

    private fun thinker() = (jarvis.brain.state.value as? BrainState.Ready).let { Thinker(it?.model?.name, it != null, it?.model?.sees == true) }

    private var serving: Job? = null

    /** The PC is only on the network at all once the owner has wanted to connect a phone. */
    fun start() {
        if (current.value.phones.isNotEmpty()) serve()
    }

    private fun serve() {
        if (serving?.isActive == true) return
        serving = scope.launch(Dispatchers.IO) {
            var wait = 2_000L
            while (true) {
                try {
                    launch { current.update { it.copy(reachable = true, problem = null) } }
                    device.serve(side)
                } catch (_: LinkBroken) {
                    current.update { it.copy(reachable = false, problem = "I can’t get on the network. I keep trying.") }
                }
                device.close()
                delay(wait)
                wait = (wait * 2).coerceAtMost(60_000)
            }
        }
    }

    /** Shows a new code for ten minutes. */
    fun invite() {
        if (current.value.opening) return
        current.update { it.copy(opening = true, problem = null) }
        serve()
        closing?.cancel()
        closing = scope.launch(Dispatchers.IO) {
            try {
                val code = desk.open(device.place())
                current.update { it.copy(code = "$code", opening = false) }
                delay(PairingDesk.GOOD_MS)
            } catch (_: LinkBroken) {
                current.update { it.copy(problem = "I can’t get on the network. Check your internet connection and try again.") }
            } finally {
                current.update { it.copy(opening = false, code = null) }
                desk.close()
            }
        }
    }

    fun uninvite() {
        closing?.cancel()
    }

    /** From its next question on this phone gets nothing any more. */
    fun remove(phone: PairedPhone) {
        change { phones -> phones - phone }
        scope.launch { jarvis.oneMemory.left(phone.id) }
    }

    private fun change(how: (List<PairedPhone>) -> List<PairedPhone>) = synchronized(this) {
        current.update { it.copy(phones = how(it.phones)) }
        settings.edit().putString(PHONES, Gson().toJson(current.value.phones)).apply()
    }

    private fun read(): List<PairedPhone> = try {
        settings.getString(PHONES, null)?.let { Gson().fromJson<List<PairedPhone>?>(it, object : TypeToken<List<PairedPhone>>() {}.type) }.orEmpty()
    } catch (_: JsonParseException) {
        emptyList()
    }

    private companion object {
        const val PHONES = "phones"
        const val NAME = "pc_name"
        const val PORT = 47_631
    }
}

/** This PC's own key, made on first use and locked with the owner's Windows account. */
private fun Jarvis.deviceKey(): ByteArray {
    settings.getString("device_key", null)?.let { saved -> unlocked(Base64.getDecoder().decode(saved)) }?.takeIf { it.size == 32 }?.let { return it }
    return dev.jarvis.astra63.link.newDeviceKey().also { settings.edit().putString("device_key", Base64.getEncoder().encodeToString(locked(it))).apply() }
}
