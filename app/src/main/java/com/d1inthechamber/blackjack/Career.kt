package com.d1inthechamber.blackjack

import java.io.Serializable

internal val floorGames = listOf("BLACKJACK", "POKER", "SLOTS", "CRAPS", "SOLITAIRE")

internal data class Challenge(val game: String, val target: Int, val label: String, val winsOnly: Boolean = true)

// The same fixed pay tables, shoes, dice and decks are used in both modes.
internal val tour = listOf(
    listOf(Challenge("BLACKJACK", 2, "Win 2 blackjack rounds")),
    listOf(Challenge("SLOTS", 4, "Spin the reels 4 times", false), Challenge("CRAPS", 1, "Win a street craps hand")),
    listOf(Challenge("POKER", 1, "Win a poker hand"), Challenge("BLACKJACK", 2, "Win 2 blackjack rounds")),
    listOf(Challenge("SOLITAIRE", 8, "Reveal 8 hidden cards in one deal", false), Challenge("CRAPS", 2, "Win 2 street craps hands")),
    listOf(Challenge("POKER", 2, "Win 2 poker hands"), Challenge("SLOTS", 5, "Spin the reels 5 times", false)),
    listOf(Challenge("BLACKJACK", 3, "Win 3 blackjack rounds"), Challenge("POKER", 2, "Win 2 poker hands")),
    listOf(Challenge("POKER", 3, "Win 3 poker hands"), Challenge("CRAPS", 2, "Win 2 street craps hands"),
        Challenge("SOLITAIRE", 12, "Reveal 12 hidden cards in one deal", false))
)

internal data class TableRecord(
    val rounds: Int = 0, val wins: Int = 0, val draws: Int = 0,
    val streak: Int = 0, val longest: Int = 0,
    val bestWin: Double = 0.0, val balanceChange: Double = 0.0, val fewestMoves: Int = 0
) : Serializable {
    fun add(net: Double, abandoned: Boolean, moves: Int): TableRecord {
        val win = net > 0
        val next = if (win) streak + 1 else 0
        return copy(rounds = rounds + 1, wins = wins + if (win) 1 else 0,
            draws = draws + if (net == 0.0 && !abandoned) 1 else 0,
            streak = next, longest = maxOf(longest, next), bestWin = maxOf(bestWin, net),
            balanceChange = balanceChange + net,
            fewestMoves = if (win && moves > 0 && (fewestMoves == 0 || moves < fewestMoves)) moves else fewestMoves)
    }
    companion object { private const val serialVersionUID = 1L }
}

internal data class FloorProfile(
    val tables: Map<String, TableRecord> = emptyMap(),
    val active: Boolean = false, val stage: Int = 0,
    val marks: Map<String, Int> = emptyMap(), val freeRoom: String = "vegas"
) : Serializable {
    val goals get() = tour[stage]
    val cleared get() = goals.all { count(it) >= it.target }
    val champion get() = stage == tour.lastIndex && cleared
    fun count(goal: Challenge) = marks[goal.game] ?: 0
    fun advance(): FloorProfile = if (active && cleared && !champion)
        copy(stage = stage + 1, marks = emptyMap()) else this

    private fun credit(game: String, win: Boolean, revealed: Int = 0): FloorProfile {
        if (!active) return this
        val goal = goals.firstOrNull { it.game == game } ?: return this
        if (goal.winsOnly && !win) return this
        val before = count(goal)
        // Keep the best single-deal total. Undo and moving the same card twice cannot farm progress.
        val after = if (game == "SOLITAIRE") maxOf(before, revealed) else before + 1
        if (before >= goal.target || before == after) return this
        return copy(marks = marks + (game to minOf(goal.target, after)))
    }
    fun reveal(visible: Int) = credit("SOLITAIRE", false, visible)
    fun result(game: String, net: Double, abandoned: Boolean = false, moves: Int = 0): FloorProfile {
        val updated = (tables[game] ?: TableRecord()).add(net, abandoned, moves)
        val book = copy(tables = tables + (game to updated))
        return if (game == "SOLITAIRE") book else book.credit(game, net > 0)
    }
    companion object { private const val serialVersionUID = 1L }
}
