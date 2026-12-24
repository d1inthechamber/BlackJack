package com.d1inthechamber.blackjack

internal enum class SolitaireProgress { AVAILABLE, BLOCKED, UNKNOWN }

internal sealed interface SolitaireStep {
    object Stock : SolitaireStep
    data class Move(val pick: SolitairePick, val dest: Int) : SolitaireStep
}

internal data class SolitaireAdvice(
    val progress: SolitaireProgress,
    val steps: List<SolitaireStep> = emptyList()
)

internal fun solitaireProgress(initial: SolitaireSnapshot, drawCount: Int, limit: Int = 2500) =
    solitaireAdvice(initial, drawCount, limit).progress

/** Retain the actual draw/recycle sequence. Only waste tops exposed in this
 * draw mode are reachable. Never reveal a future stock card in the UI. */
private fun reachableWaste(initial: SolitaireSnapshot, drawCount: Int): Map<Card, Pair<Int, Int>> {
    require(drawCount == 1 || drawCount == 3)
    val reachable = linkedMapOf<Card, Pair<Int, Int>>()
    var stock = initial.stock.toMutableList()
    val waste = initial.waste.toMutableList()
    val draws = mutableSetOf<Pair<List<Card>, List<Card>>>()
    var taps = 0
    while (draws.add(stock.toList() to waste.toList())) {
        waste.lastOrNull()?.let { reachable.getOrPut(it) { taps to waste.lastIndex } }
        if (stock.isEmpty()) {
            if (waste.isEmpty()) break
            stock = waste.reversed().toMutableList()
            waste.clear()
        } else repeat(minOf(drawCount, stock.size)) { waste.add(stock.removeAt(stock.lastIndex)) }
        taps++
    }
    return reachable
}

/** A hint must lead to a reveal, a foundation advance beyond the initial
 * position, or a playable waste card. Search the same graph for dead deals and
 * hints, without inspecting any face-down tableau card. */
internal fun solitaireAdvice(initial: SolitaireSnapshot, drawCount: Int, limit: Int = 2500): SolitaireAdvice {
    if (initial.foundations.sumOf { it.size } == 52) return SolitaireAdvice(SolitaireProgress.AVAILABLE)
    val baseline = initial.foundations.mapNotNull { it.lastOrNull() }.associate { it.suit to it.number }
    val reachable = reachableWaste(initial, drawCount)
    data class Board(
        val columns: List<List<Card>>,
        val foundations: List<List<Card>>,
        val path: List<SolitaireStep> = emptyList()
    ) {
        fun key() = columns.mapIndexed { i, c ->
            initial.hidden[i].toString() + ":" + c.drop(initial.hidden[i]).joinToString()
        }.sorted().joinToString("|") + "/" +
            foundations.map { it.lastOrNull()?.toString() ?: "" }.sorted().joinToString("|")
    }
    fun tableau(card: Card, pile: List<Card>) = pile.lastOrNull()?.let {
        it.red != card.red && it.number == card.number + 1
    } ?: (card.number == 13)
    fun foundation(card: Card, pile: List<Card>) = pile.lastOrNull()?.let {
        it.suit == card.suit && it.number + 1 == card.number
    } ?: (card.number == 1)
    val first = Board(initial.columns, initial.foundations)
    val queue = java.util.ArrayDeque<Board>()
    queue.add(first)
    val seen = mutableSetOf(first.key())
    var truncated = false
    while (queue.isNotEmpty()) {
        val board = queue.removeFirst()
        fun solution(step: SolitaireStep.Move) = SolitaireAdvice(SolitaireProgress.AVAILABLE, board.path + step)
        var advance: SolitaireStep.Move? = null
        val setup = mutableListOf<SolitaireStep.Move>()
        for (source in 0..10) {
            val pile = if (source < 7) board.columns[source] else board.foundations[source - 7]
            val start = if (source < 7) initial.hidden[source] else pile.lastIndex
            if (start < 0) continue
            for (index in start until pile.size) {
                val cards = pile.drop(index)
                if (cards.zipWithNext().any { (a, c) -> a.red == c.red || a.number != c.number + 1 }) continue
                val pick = SolitairePick(source, index)
                for (dest in 0..10) {
                    if (dest == source || (source >= 7 && dest >= 7)) continue
                    if (dest < 7) {
                        if (!tableau(cards.first(), board.columns[dest])) continue
                        if (board.columns[dest].isEmpty() && source < 7 && index == 0) continue
                    } else if (cards.size != 1 || !foundation(cards.first(), board.foundations[dest - 7])) continue
                    val move = SolitaireStep.Move(pick, dest)
                    // Prefer uncovering a card to immediately undoing a setup move.
                    if (source < 7 && start > 0 && index == start) return solution(move)
                    if (dest >= 7 && cards.first().number > (baseline[cards.first().suit] ?: 0)) {
                        if (advance == null) advance = move
                    } else setup.add(move)
                }
            }
        }
        advance?.let { return solution(it) }
        for ((card, draw) in reachable) {
            val f = board.foundations.indexOfFirst { foundation(card, it) }
            val dest = if (f >= 0) 7 + f else board.columns.indexOfFirst { tableau(card, it) }
            if (dest < 0) continue
            val (taps, index) = draw
            val move = SolitaireStep.Move(SolitairePick(-1, index), dest)
            return SolitaireAdvice(SolitaireProgress.AVAILABLE, board.path + List(taps) { SolitaireStep.Stock } + move)
        }
        for (move in setup) {
            val columns = board.columns.map { it.toMutableList() }
            val foundations = board.foundations.map { it.toMutableList() }
            fun pile(n: Int) = if (n < 7) columns[n] else foundations[n - 7]
            val source = pile(move.pick.pile)
            val cards = source.subList(move.pick.index, source.size)
            pile(move.dest).addAll(cards)
            cards.clear()
            val next = Board(columns, foundations, board.path + move)
            val key = next.key()
            if (key !in seen) {
                if (seen.size >= limit) truncated = true
                else { seen.add(key); queue.add(next) }
            }
        }
    }
    return SolitaireAdvice(if (truncated) SolitaireProgress.UNKNOWN else SolitaireProgress.BLOCKED)
}
