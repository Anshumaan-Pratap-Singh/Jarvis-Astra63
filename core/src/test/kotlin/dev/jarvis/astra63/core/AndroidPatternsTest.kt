package dev.jarvis.astra63.core

import java.io.File
import java.lang.reflect.Modifier
import java.util.Base64
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Android's pattern engine is stricter than Java's, so a pattern can pass every test here and crash the app. This loads
 * every class and writes its patterns to build/patterns.txt, for .github/scripts/check-patterns.py to try with Android's engine.
 */
class AndroidPatternsTest {
    private val patterns = LinkedHashSet<String>()

    @Test fun writesEveryPatternDown() {
        val classes = File(PartFailure::class.java.protectionDomain.codeSource.location.toURI())
        val names = classes.walk().filter { it.extension == "class" }.map { it.relativeTo(classes).path.removeSuffix(".class").replace(File.separatorChar, '.') }.toList()
        for (name in names) {
            val type = Class.forName(name)
            for (field in type.declaredFields.filter { Modifier.isStatic(it.modifiers) && !it.isSynthetic }) {
                field.isAccessible = true
                collect(field.get(null), 0)
            }
        }
        assertTrue("Only ${patterns.size} patterns in ${names.size} classes", patterns.size > 100)
        if (File("build").isDirectory) File("build/patterns.txt").writeText(patterns.joinToString("\n", postfix = "\n"))
    }

    private fun collect(value: Any?, depth: Int) {
        if (value == null || depth > 6) return
        when (value) {
            is Regex -> value.toPattern().let { patterns += "${it.flags()} ${Base64.getEncoder().encodeToString(it.pattern().toByteArray())}" }
            is Map<*, *> -> value.forEach { (key, item) -> collect(key, depth + 1); collect(item, depth + 1) }
            is Iterable<*> -> value.forEach { collect(it, depth + 1) }
            is Array<*> -> value.forEach { collect(it, depth + 1) }
            is Pair<*, *> -> { collect(value.first, depth + 1); collect(value.second, depth + 1) }
            else -> if (value.javaClass.name.startsWith("dev.jarvis")) {
                for (field in value.javaClass.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.type.isPrimitive }) {
                    field.isAccessible = true
                    collect(field.get(value), depth + 1)
                }
            }
        }
    }
}
