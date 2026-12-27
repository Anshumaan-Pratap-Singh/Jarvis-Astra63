package dev.jarvis.astra63.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.decodeToImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import dev.jarvis.astra63.droid.LocalContext
import dev.jarvis.astra63.droid.util.Log
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.visual.LocalKeeping
import java.awt.Dimension
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDropEvent
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import javax.swing.JOptionPane
import kotlin.system.exitProcess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay

/**
 * Where everything of Jarvis's lies on this PC: the models, the chat, what he remembers and the phones. On Windows it must not be
 * the folder "Jarvis", because the installer puts the app there and empties it before each new version.
 */
private fun home(): File {
    val user = File(System.getProperty("user.home"))
    return when {
        onWindows -> {
            val all = File(System.getenv("LOCALAPPDATA") ?: File(user, "AppData/Local").path)
            File(all, "Jarvis Data").also { moveOut(File(all, "Jarvis"), it) }
        }
        System.getProperty("os.name").startsWith("Mac") -> File(user, "Library/Application Support/Jarvis")
        else -> File(System.getenv("XDG_DATA_HOME") ?: File(user, ".local/share").path, "jarvis")
    }
}

/** Until 0.5.1 his things lay among the app's own files. Takes over what is still there. */
internal fun moveOut(old: File, new: File) {
    if (new.exists()) return
    val his = old.listFiles().orEmpty().filter { it.name in setOf("models", "chat", "settings.json") }
    if (his.isEmpty()) return
    new.mkdirs()
    for (file in old.listFiles().orEmpty()) {
        if (file.name !in setOf("app", "runtime", "Jarvis.exe", "Jarvis.ico", ".package", "open", "problems.txt")) file.renameTo(File(new, file.name))
    }
}

/** Two of him would write into the same files. Held until the app ends. */
@Suppress("unused") private var alone: FileLock? = null

private fun onlyOne(folder: File): Boolean = try {
    folder.mkdirs()
    alone = RandomAccessFile(File(folder, "open"), "rw").channel.tryLock()
    alone != null
} catch (_: IOException) {
    true
}

/** Tells the one who is open already that the owner wants to see him. */
private const val SHOW = "show"

/** A window that has been there for this long will stay. */
private const val OPEN_AFTER_MS = 10_000L

fun main(arguments: Array<String>) {
    if (arguments.firstOrNull() == "check") exitProcess(check(arguments.drop(1)))
    val folder = home()
    if (!onlyOne(folder)) {
        File(folder, SHOW).writeText("")
        return
    }
    val start = Start(folder, System.getProperty("jpackage.app-version") ?: "unpacked")
    // The next start would write over what the last one left.
    if (start.died) File(folder, "problems.txt").let { if (it.isFile) it.copyTo(File(folder, "problems-before.txt"), overwrite = true) }
    Log.file = File(folder, "problems.txt")
    Thread.setDefaultUncaughtExceptionHandler { thread, failure -> Log.w(thread.name, "Something went wrong", failure) }
    if (start.died) {
        val app = System.getProperty("jpackage.app-path")?.let { File(it).parentFile }
        Log.w("Start", "The last start didn't get to a window. ${crashReport(listOfNotNull(app, File("").absoluteFile, File(System.getProperty("java.io.tmpdir")))) ?: "Java left no report."}")
    }
    if (start.careful > 0) System.setProperty("skiko.renderApi", "SOFTWARE")
    try {
        open(folder, start)
    } catch (failure: Throwable) {
        // Without this he would just not appear, and the owner couldn't know why.
        Log.w("Start", "Saraswati couldn't open", failure)
        JOptionPane.showMessageDialog(null, "Saraswati couldn’t open: ${failure.message ?: failure.javaClass.simpleName}\n\nMore about it is in ${Log.file}", "Saraswati", JOptionPane.ERROR_MESSAGE)
        exitProcess(1)
    }
    exitProcess(0)
}

private fun open(folder: File, start: Start) {
    Log.i("Start", "Version ${System.getProperty("jpackage.app-version")}, without: ${start.careful}")
    useOwnLibraries()
    Log.i("Start", "Libraries are there")
    Log.i("Start", "Java ${System.getProperty("java.version")} on ${System.getProperty("os.name")} ${System.getProperty("os.version")}, shader compiler: ${loadShaderCompiler()}")
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val jarvis = Jarvis(folder, scope)
    Log.i("Start", "He is there")
    val phones = Phones(jarvis, scope).apply { start() }
    Log.i("Start", "The phones are looked after")
    val stage = Stage(draws = start.careful < 2, jarvis.talking)
    application {
        var visible by remember { mutableStateOf(true) }
        val icon = remember { BitmapPainter(Persona::class.java.getResourceAsStream("/icon.png")!!.use { it.readBytes() }.decodeToImageBitmap()) }
        fun leave() {
            start.opened()
            stage.close()
            exitApplication()
        }
        // The window can be closed and Jarvis still answers the phone.
        Tray(icon, tooltip = "Saraswati", onAction = { visible = true }) {
            Item("Open Saraswati") { visible = true }
            Item("Quit") { leave() }
        }
        val state = rememberWindowState(size = DpSize(1240.dp, 840.dp), position = WindowPosition(Alignment.Center))
        LaunchedEffect(Unit) {
            val asked = File(folder, SHOW)
            while (true) {
                if (asked.delete()) {
                    visible = true
                    state.isMinimized = false
                }
                delay(500)
            }
        }
        Window({ if (phones.state.value.phones.isEmpty()) leave() else visible = false }, state, visible, "Saraswati", icon) {
            LaunchedEffect(Unit) {
                Log.i("Start", "The window is open, drawn with ${window.renderApi}")
                delay(OPEN_AFTER_MS)
                Log.i("Start", "Everything runs")
                start.opened()
            }
            val keeping = remember { PcKeeping(jarvis.painting.images) }
            LaunchedEffect(visible, state.isMinimized) {
                stage.hidden = !visible || state.isMinimized
                jarvis.hide(stage.hidden)
            }
            DisposableEffect(window) {
                window.minimumSize = Dimension(940, 640)
                window.contentPane.dropTarget = DropTarget(window.contentPane, Drops(jarvis))
                onDispose { window.contentPane.dropTarget = null }
            }
            CompositionLocalProvider(LocalContext provides jarvis.context, LocalKeeping provides keeping) {
                Screen(jarvis, phones, stage, { chosen(window)?.let(jarvis::attach) }, { text -> Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null) })
            }
        }
    }
}

/** The owner picks one file in the window that Windows itself has for that. */
private fun chosen(over: Frame): File? = FileDialog(over, "Give Saraswati a file", FileDialog.LOAD).run {
    file = if (onWindows) (PHOTOS + "pdf" + TEXTS).joinToString(";") { "*.$it" } else null
    isVisible = true
    files.firstOrNull()
}

/** A file that the owner drops on the window. */
private class Drops(private val jarvis: Jarvis) : DropTargetAdapter() {
    override fun drop(event: DropTargetDropEvent) {
        if (!event.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) return event.rejectDrop()
        event.acceptDrop(DnDConstants.ACTION_COPY)
        val file = try {
            (event.transferable.getTransferData(DataFlavor.javaFileListFlavor) as List<*>).firstOrNull() as? File
        } catch (_: IOException) {
            null
        }
        event.dropComplete(file != null)
        file?.let(jarvis::attach)
    }
}
