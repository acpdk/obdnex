package com.acpdk.obdnex.core

/**
 * The last [limit] items of a series, as an immutable list that grows by one item in constant time.
 *
 * Appending writes into a shared array when nobody has appended after this window yet; otherwise, or when the array
 * is full, the kept items are copied to a new one. A window never sees items added after it, so every window stays
 * the same list for as long as it is held. Reads take no lock: use a window from one thread, or hand it over safely,
 * as a StateFlow does.
 */
class Window<T> private constructor(private val store: Store<T>, private val from: Int, private val until: Int, val limit: Int) :
    AbstractList<T>(), RandomAccess {

    private class Store<T>(capacity: Int) {
        val items = arrayOfNulls<Any?>(capacity)
        var filled = 0
    }

    override val size get() = until - from

    @Suppress("UNCHECKED_CAST")
    override fun get(index: Int): T {
        if (index !in 0 until size) throw IndexOutOfBoundsException("Index $index, size $size")
        return store.items[from + index] as T
    }

    operator fun plus(item: T): Window<T> {
        val start = maxOf(from, until + 1 - limit)
        synchronized(store) {
            if (until == store.filled && until < store.items.size) {
                store.items[until] = item
                store.filled++
                return Window(store, start, until + 1, limit)
            }
        }
        val kept = until - start
        val fresh = Store<T>(limit * 2)
        System.arraycopy(store.items, start, fresh.items, 0, kept)
        fresh.items[kept] = item
        fresh.filled = kept + 1
        return Window(fresh, 0, kept + 1, limit)
    }

    companion object {
        /** A window of at most [limit] items, holding the last ones of [items]. */
        fun <T> of(items: List<T>, limit: Int): Window<T> {
            require(limit > 0) { "limit must be positive" }
            val kept = items.takeLast(limit)
            val store = Store<T>(limit * 2)
            kept.forEachIndexed { index, item -> store.items[index] = item }
            store.filled = kept.size
            return Window(store, 0, kept.size, limit)
        }
    }
}

/** This list as a window of at most [limit] items, without a copy when it already is one. */
@Suppress("UNCHECKED_CAST")
fun <T> List<T>.window(limit: Int): Window<T> = (this as? Window<T>)?.takeIf { it.limit == limit } ?: Window.of(this, limit)
