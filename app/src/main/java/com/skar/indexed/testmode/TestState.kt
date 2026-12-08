package com.skar.indexed.testmode

import com.skar.indexed.data.TestCard
import kotlin.random.Random

/** One run through a set of cards. Marks are only ever added here, never removed. */
data class TestState(
    val cards: List<TestCard>,
    val index: Int = 0,
    val revealed: Boolean = false,
    val markedIds: Set<Long> = emptySet(),
) {
    val total: Int get() = cards.size
    val current: TestCard? get() = cards.getOrNull(index)
    val finished: Boolean get() = index >= cards.size
    val counterText: String get() = "${minOf(index + 1, total)} / $total"
}

fun startTest(cards: List<TestCard>, shuffle: Boolean, random: Random = Random.Default): TestState =
    TestState(if (shuffle) cards.shuffled(random) else cards)

fun TestState.toggleReveal(): TestState = if (finished) this else copy(revealed = !revealed)

fun TestState.next(): TestState = if (finished) this else copy(index = index + 1, revealed = false)

fun TestState.markStillLearning(): TestState {
    val id = current?.id ?: return this
    return copy(markedIds = markedIds + id).next()
}
