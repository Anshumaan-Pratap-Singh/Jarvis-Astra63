package dev.jarvis.astra63.droid.util

internal class SparseArray<T> {
    private val all = HashMap<Int, T>()
    operator fun get(key: Int): T? = all[key]
    fun put(key: Int, value: T) {
        all[key] = value
    }
}
