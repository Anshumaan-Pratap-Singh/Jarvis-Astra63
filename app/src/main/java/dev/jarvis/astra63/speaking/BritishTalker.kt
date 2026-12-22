package dev.jarvis.astra63.speaking

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.os.Message
import android.os.Messenger
import android.os.ParcelFileDescriptor
import android.os.RemoteException
import android.util.Log
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.speaking.BritishSpeaker
import dev.jarvis.astra63.core.speaking.SpeechReader
import dev.jarvis.astra63.core.speaking.Utterance
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The voice works on this phone but can't keep up with speech. */
internal class TooSlow(val pace: Float) : Exception("Speech is made at $pace times real time")

/** Jarvis's own voice, which [BritishVoiceService] runs in another process. */
internal class BritishTalker private constructor(
    private val context: Context, private val model: File, private val speaker: BritishSpeaker, private val speed: Float,
    private val gpu: Boolean,
) : Talker {
    override val name = "Jarvis’s own voice, ${speaker.name}"
    override val british = true

    /** How many seconds of speech it makes in one second. */
    var pace = 0f
        private set

    private val service = CompletableDeferred<IBinder>()

    /** False once its process has gone. */
    @Volatile var alive = true
        private set

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            service.complete(binder)
        }

        // Android would start the service again by itself, but then the voice would have to load in the middle of a reply.
        override fun onServiceDisconnected(name: ComponentName) = close()
    }

    override fun suits(speaker: BritishSpeaker?, speed: Float) = alive && speaker == this.speaker && speed == this.speed

    override fun make(text: String): Flow<Utterance> = ask(text)

    /** Loads the voice if needed and says [text], if there is any. Fails with [PartFailure] if the other process dies. */
    private fun ask(text: String?): Flow<Utterance> = callbackFlow {
        val (from, to) = ParcelFileDescriptor.createPipe()
        val sound = DataInputStream(ParcelFileDescriptor.AutoCloseInputStream(from).buffered())
        try {
            Messenger(service.await()).send(Message.obtain().apply {
                data = Bundle().apply {
                    putParcelable(BritishVoiceService.PIPE, to)
                    putString(BritishVoiceService.MODEL, model.absolutePath)
                    putString(BritishVoiceService.SPEAKER, speaker.id)
                    putFloat(BritishVoiceService.SPEED, speed)
                    putBoolean(BritishVoiceService.GPU, gpu)
                    putString(BritishVoiceService.TEXT, text)
                }
            })
        } catch (_: RemoteException) {
            close(PartFailure(STOPPED))
        } finally {
            to.close()
        }
        launch(Dispatchers.IO) {
            try {
                val reader = SpeechReader(sound)
                pace = reader.ready()
                while (true) trySendBlocking(reader.next() ?: break)
                close()
            } catch (_: IOException) {
                // The pipe also closes when nobody needs the rest.
                if (isActive) {
                    this@BritishTalker.close()
                    close(PartFailure(STOPPED))
                }
            }
        }
        awaitClose { sound.close() }
    }

    override fun close() {
        if (!alive) return
        alive = false
        context.unbindService(connection)
    }

    companion object {
        /** The language model uses the same chip while it writes, so a voice that only just keeps up would stutter. */
        private const val SLOWEST = 1.5f

        private const val START_LIMIT_MS = 120_000L
        private const val STOPPED = "Jarvis’s own voice stopped working. The reply is on your screen."

        /** Loads the voice, which takes a few seconds, so do it before the first reply. */
        suspend fun start(context: Context, model: File, speaker: BritishSpeaker, speed: Float): BritishTalker {
            var problem: Exception? = null
            // Some phones can't run it on the graphics chip. A crash there leaves the processor to try, in a new process.
            for (gpu in listOf(true, false)) {
                val talker = BritishTalker(context, model, speaker, speed, gpu)
                try {
                    val intent = Intent(context, BritishVoiceService::class.java)
                    if (!context.bindService(intent, talker.connection, Context.BIND_AUTO_CREATE or Context.BIND_IMPORTANT)) throw PartFailure(STOPPED)
                    withTimeoutOrNull(START_LIMIT_MS) { talker.ask(null).collect {}; true } ?: throw PartFailure(STOPPED)
                    Log.i("JarvisVoice", "British voice on the ${if (gpu) "GPU" else "CPU"}: ${talker.pace} times real time")
                    if (talker.pace < SLOWEST) throw TooSlow(talker.pace)
                    return talker
                } catch (error: Throwable) {
                    talker.close()
                    if (error !is PartFailure && error !is TooSlow) throw error
                    // Being slow says more to the owner than a crash on the other chip.
                    if (problem !is TooSlow) problem = error as Exception
                }
            }
            throw problem!!
        }
    }
}
