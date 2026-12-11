package com.acpdk.obdnex.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class WindowTest {

    @Test
    fun keepsTheLastItemsUpToTheLimit() {
        var window = Window.of(emptyList<Int>(), 3)
        (1..10).forEach { window += it }
        assertEquals(listOf(8, 9, 10), window)
    }

    @Test
    fun startsFromTheEndOfAList() {
        assertEquals(listOf(3, 4), Window.of(listOf(1, 2, 3, 4), 2))
    }

    @Test
    fun anEarlierWindowNeverChanges() {
        val first = Window.of(listOf(1, 2), 4)
        val second = first + 3
        val branch = first + 9
        assertEquals(listOf(1, 2), first)
        assertEquals(listOf(1, 2, 3), second)
        assertEquals(listOf(1, 2, 9), branch)
        assertEquals(listOf(1, 2, 3, 4), second + 4)
    }

    @Test
    fun staysCorrectAcrossManyCopies() {
        var window = Window.of(emptyList<Int>(), 5)
        val held = mutableListOf<Pair<Window<Int>, List<Int>>>()
        (1..1000).forEach {
            window += it
            if (it % 97 == 0) held += window to window.toList()
        }
        assertEquals((996..1000).toList(), window)
        held.forEach { (kept, seen) -> assertEquals(seen, kept) }
    }

    @Test
    fun rejectsIndexesOutsideTheWindow() {
        val window = Window.of(listOf(1, 2, 3), 2)
        assertFailsWith<IndexOutOfBoundsException> { window[2] }
        assertFailsWith<IndexOutOfBoundsException> { window[-1] }
    }

    @Test
    fun searchesAndSlicesLikeAList() {
        val window = Window.of((1..10).toList(), 6)
        assertEquals(2, window.binarySearch(7))
        assertEquals(listOf(7, 8), window.subList(2, 4))
        assertEquals(listOf(9, 10), window.takeLastWhile { it > 8 })
    }

    @Test
    fun aWindowIsReusedAndAListCopied() {
        val window = Window.of(listOf(1, 2), 3)
        assertSame(window, window.window(3))
        assertEquals(listOf(2), window.window(1))
        assertEquals(listOf(2, 3), listOf(1, 2, 3).window(2))
    }
}
