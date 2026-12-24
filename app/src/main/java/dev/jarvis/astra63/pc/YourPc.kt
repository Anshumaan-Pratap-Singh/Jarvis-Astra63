package dev.jarvis.astra63.pc

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.provider.Settings
import android.util.Base64
import computer.iroh.IrohAndroid
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.link.ComputerNote
import dev.jarvis.astra63.core.link.LinkBroken
import dev.jarvis.astra63.core.link.PairedComputer
import dev.jarvis.astra63.core.link.Pc
import dev.jarvis.astra63.core.link.PhoneSide
import dev.jarvis.astra63.core.link.Reach
import dev.jarvis.astra63.core.sharing.Sharing
import dev.jarvis.astra63.link.Device
import dev.jarvis.astra63.link.newDeviceKey
import dev.jarvis.astra63.settings.LockedText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The owner's PC, whose language model Jarvis thinks with while it is there. The way to it is only open while the owner can
 * see Jarvis, and until the owner has a PC, this phone isn't on that network at all.
 */
internal class YourPc(private val context: Context, private val sharing: () -> Sharing) {
    private val saved = context.getSharedPreferences("pc", Context.MODE_PRIVATE)
    private val computer = LockedComputer(LockedText(saved, "computer", "pc_computer"))
    private val key = LockedText(saved, "key", "pc_key")
    private var device: Device? = null

    val side = PhoneSide(phoneName(context), Reach { place -> withContext(Dispatchers.IO) { device().reach(place) } }, computer)

    @Synchronized private fun device() = device ?: try {
        // iroh asks Android about the networks through this.
        IrohAndroid.installAndroidContext(context.applicationContext)
        Device(myKey()).also { device = it }
    } catch (missing: LinkageError) {
        throw LinkBroken("This phone can’t start the connection.", missing)
    }

    private fun myKey(): ByteArray {
        key.read()?.let { return Base64.decode(it, Base64.NO_WRAP) }
        val made = newDeviceKey()
        if (!key.write(Base64.encodeToString(made, Base64.NO_WRAP))) throw PartFailure("This phone couldn’t store its key for your PC safely, so nothing was changed.")
        return made
    }

    private var keeping: Job? = null
    private var going: Job? = null

    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = moved()
        override fun onLost(network: Network) = moved()
    }
    private var scope: CoroutineScope? = null

    private fun moved() {
        val device = synchronized(this) { device } ?: return
        scope?.launch {
            device.moved()
            side.look()
        }
    }

    /** Looks for the PC, now and as long as the owner is here. Call it on the main thread, like [disappear]. */
    fun appear(scope: CoroutineScope) {
        this.scope = scope
        going?.cancel()
        going = null
        if (keeping?.isActive == true) return side.look()
        keeping = scope.launch(Dispatchers.IO) {
            val networks = context.getSystemService(ConnectivityManager::class.java)
            networks.registerDefaultNetworkCallback(network)
            val sharing = launch { side.state.collectLatest { share(it) } }
            try {
                side.keep()
            } finally {
                sharing.cancel()
                networks.unregisterNetworkCallback(network)
                withContext(NonCancellable) { synchronized(this@YourPc) { device.also { device = null } }?.close() }
            }
        }
    }

    /** While the owner shares the memory with other AIs, the PC gets a key of its own, and then both have one memory. */
    private suspend fun share(pc: Pc) {
        val has = (pc as? Pc.Here)?.memory ?: return
        while (true) {
            val sharing = sharing()
            if (sharing.isOn && (has.isEmpty() || sharing.pcKeyId != has)) try {
                sharing.letPcIn(side::giveMemory)
                side.look()
                sharing.sync()
            } catch (_: PartFailure) {
                // The server or the PC can't be reached. The next time may do.
            }
            delay(SHARE_AGAIN_MS)
        }
    }

    /** Lets go of the PC a little later, so that an answer can end and a short look elsewhere costs nothing. */
    fun disappear(scope: CoroutineScope) {
        going?.cancel()
        going = scope.launch {
            delay(STAYS_MS)
            keeping?.cancelAndJoin()
        }
    }

    private companion object {
        const val STAYS_MS = 90_000L
        const val SHARE_AGAIN_MS = 30_000L
    }
}

/** What the owner calls this phone, for the list on the PC. */
private fun phoneName(context: Context) =
    Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() } ?: Build.MODEL ?: "Phone"

/** Whoever has this can find the PC, though not get in, so it is stored encrypted. */
private class LockedComputer(private val locked: LockedText) : ComputerNote {
    private var known: PairedComputer? = null
    private var asked = false

    @Synchronized override fun read(): PairedComputer? {
        if (!asked) {
            known = locked.read()?.split('\n', limit = 2)?.takeIf { it.size == 2 }?.let { (place, name) -> PairedComputer(place, name) }
            asked = true
        }
        return known
    }

    @Synchronized override fun write(computer: PairedComputer?) {
        if (computer == null) locked.remove()
        else if (!locked.write("${computer.place}\n${computer.name}")) throw PartFailure("This phone couldn’t store the way to your PC safely, so nothing was changed.")
        known = computer
        asked = true
    }
}
