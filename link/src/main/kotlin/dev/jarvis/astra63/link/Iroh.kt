package dev.jarvis.astra63.link

import computer.iroh.BiStream
import computer.iroh.Connection
import computer.iroh.Endpoint
import computer.iroh.EndpointOptions
import computer.iroh.EndpointTicket
import computer.iroh.IrohException
import computer.iroh.Preset
import computer.iroh.SecretKey
import computer.iroh.presetMinimal
import computer.iroh.presetN0
import dev.jarvis.astra63.core.link.ComputerSide
import dev.jarvis.astra63.core.link.LINK_PROTOCOL
import dev.jarvis.astra63.core.link.Line
import dev.jarvis.astra63.core.link.LinkBroken
import dev.jarvis.astra63.core.link.Reach
import dev.jarvis.astra63.core.link.Way
import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

private val protocol = LINK_PROTOCOL.toByteArray()

/** Who a device is. Whoever has these bytes can pretend to be it, so they are kept where only Jarvis can read them. */
fun newDeviceKey() = ByteArray(32).also(SecureRandom()::nextBytes)

/** iroh reports its own faults, and the bridge to it can fail in ways that it doesn't name. */
private suspend fun <T> tried(what: suspend () -> T): T = try {
    what()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (gone: LinkBroken) {
    throw gone
} catch (failure: Exception) {
    throw LinkBroken("The connection broke.", failure)
} catch (missing: LinkageError) {
    throw LinkBroken("This device can’t start the connection.", missing)
}

private class IrohLine(private val both: BiStream) : Line, AutoCloseable {
    private val sending = both.send()
    private val receiving = both.recv()

    override suspend fun send(bytes: ByteArray) = tried { sending.writeAll(bytes) }

    override suspend fun receive(many: Int): ByteArray? = tried {
        val got = ByteArrayOutputStream(many.coerceAtMost(LARGEST_STEP))
        while (got.size() < many) {
            val step = receiving.read((many - got.size()).coerceAtMost(LARGEST_STEP).toUInt())
            if (step.isEmpty()) if (got.size() == 0) return@tried null else throw LinkBroken("The connection ended too early.")
            got.write(step)
        }
        got.toByteArray()
    }

    override suspend fun finish() = tried { sending.finish() }

    override suspend fun drop() {
        for (end in listOf<suspend () -> Unit>({ sending.reset(1uL) }, { receiving.stop(1uL) })) {
            try {
                // iroh waits for a write that is still going on, which may never end.
                withTimeoutOrNull(1_000) { end() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // It had already ended.
            }
        }
    }

    /** Frees what iroh keeps for it. The way, and with it the port, stays in use until then. */
    override fun close() {
        sending.close()
        receiving.close()
        both.close()
    }

    private companion object {
        const val LARGEST_STEP = 256 * 1024
    }
}

private class IrohWay(private val connection: Connection) : Way {
    override suspend fun line(): Line = tried { IrohLine(connection.openBi()) }
    override suspend fun ended() {
        tried { connection.closed() }
    }

    override suspend fun close() {
        try {
            // The second one frees it. Until then the network stays in use.
            connection.use { it.close(0, ByteArray(0)) }
        } catch (_: Exception) {
            // It had already ended.
        }
    }
}

/**
 * One device on the network. The two find each other with the help of servers that number 0, who make iroh, run for
 * everybody. Those see that two devices talk and how much, but not what: everything is encrypted between the two.
 *
 * @param key From [newDeviceKey], the same every time.
 * @param port Where to listen for other devices, or 0 for anywhere. A fixed one is found again while the internet is down.
 * @param alone Without any servers, for tests.
 */
class Device(private val key: ByteArray, private val port: Int = 0, private val alone: Boolean = false) : Reach {
    private val lock = Mutex()
    private var open: Endpoint? = null

    private suspend fun endpoint(): Endpoint = lock.withLock {
        open?.takeIf { !it.isClosed() } ?: tried {
            // The port stays taken for a moment after Jarvis was closed.
            repeat(if (port == 0) 0 else TRIES) {
                try {
                    return@tried bind(port)
                } catch (_: IrohException) {
                    delay(RETRY_MS)
                }
            }
            bind(0)
        }.also { open = it }
    }

    private suspend fun bind(port: Int): Endpoint {
        val preset: Preset = if (alone) presetMinimal() else presetN0()
        return Endpoint.bind(EndpointOptions(preset = preset, bindAddr = if (port == 0) null else "0.0.0.0:$port", secretKey = key, alpns = listOf(protocol)))
    }

    /** What the other device needs to find this one. Throws [LinkBroken]. */
    suspend fun place(): String {
        val here = endpoint()
        // Once a server knows this device, others find it from anywhere. Without the internet only the home network is left.
        if (!alone) withTimeoutOrNull(ONLINE_MS) { tried { here.online() } }
        return tried { EndpointTicket.fromAddr(here.addr()).toString() }
    }

    /** The same without waiting, or null while this device isn't on the network. */
    fun placeNow(): String? = try {
        open?.let { EndpointTicket.fromAddr(it.addr()).toString() }
    } catch (_: Exception) {
        null
    }

    override suspend fun reach(place: String): Way {
        val here = endpoint()
        return tried { IrohWay(here.connect(EndpointTicket.fromString(place).endpointAddr(), protocol)) }
    }

    /** The phone has moved to another network. */
    suspend fun moved() {
        try {
            lock.withLock { open }?.networkChange()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The next question finds out.
        }
    }

    /** Lets other devices ask [side] until this is cancelled. Throws [LinkBroken] when the network can't be used. */
    suspend fun serve(side: ComputerSide): Unit = coroutineScope {
        val here = endpoint()
        // One phone that fails must not end the others.
        val each = CoroutineScope(coroutineContext + SupervisorJob(coroutineContext.job))
        while (true) {
            val coming = tried { here.acceptNext() } ?: throw LinkBroken("The connection was closed.")
            each.launch {
                try {
                    val connection = withTimeoutOrNull(HELLO_MS) { tried { coming.accept().connect() } } ?: return@launch
                    try {
                        connection.setMaxConcurrentBiStreams(MOST_LINES)
                        connection.setMaxConcurrentUniStreams(0uL)
                        val from = connection.remoteId().toString()
                        while (true) {
                            val line = tried { IrohLine(connection.acceptBi()) }
                            launch { line.use { side.serve(from, it) } }
                        }
                    } finally {
                        IrohWay(connection).close()
                    }
                } catch (_: LinkBroken) {
                    // The phone has gone.
                }
            }
        }
    }

    suspend fun close() = lock.withLock {
        val old = open ?: return@withLock
        open = null
        try {
            old.use { it.shutdown() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // It had already ended.
        }
    }

    companion object {
        private const val ONLINE_MS = 10_000L
        private const val TRIES = 10
        private const val RETRY_MS = 300L
        private const val HELLO_MS = 15_000L
        private const val MOST_LINES = 8uL

        /** The name that this key goes by on the network. */
        fun idOf(key: ByteArray): String = SecretKey.fromBytes(key).public().toString()
    }
}
