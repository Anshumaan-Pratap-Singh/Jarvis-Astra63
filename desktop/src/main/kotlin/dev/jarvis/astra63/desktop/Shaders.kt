package dev.jarvis.astra63.desktop

/**
 * Microsoft's newer compiler for the graphics card, which the language models run faster with. Windows only finds it when it
 * is loaded already. Without it they use the older one that comes with Windows. Returns whether it is there.
 */
internal fun loadShaderCompiler(): Boolean = onWindows && try {
    listOf("dxil", "dxcompiler").all { name -> library(name)?.let { System.load(it.path) } != null }
} catch (_: LinkageError) {
    false
}
