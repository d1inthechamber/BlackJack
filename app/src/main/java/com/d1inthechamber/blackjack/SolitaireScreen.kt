package com.d1inthechamber.blackjack

import androidx.compose.foundation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

@Composable
internal fun SolitaireScreen(model: BlackjackViewModel, onBack: () -> Unit) {
    val g = model.casino.solitaire
    val revision = model.revision
    val audio=LocalCasinoAudio.current
    val leftHanded=model.settings.leftHanded
    val compact=LocalConfiguration.current.screenHeightDp<480
    val targets = remember(g) { mutableMapOf<Int, Rect>() }
    val drag = remember(g) { SolitaireDragState() }
    var selected by remember(g) { mutableStateOf<SolitairePick?>(null) }
    var advice by remember(g, revision) { mutableStateOf<SolitaireAdvice?>(null) }
    var continuation by remember(g) { mutableStateOf<Pair<SolitaireSnapshot, List<SolitaireStep>>?>(null) }
    var showHint by remember(g, revision) { mutableStateOf(false) }
    val nextStep = advice?.steps?.firstOrNull()
    val hint = if (showHint) nextStep as? SolitaireStep.Move else null
    val highlightStock = showHint && nextStep == SolitaireStep.Stock
    var note by remember(g) { mutableStateOf("") }
    var newGame by remember { mutableStateOf(false) }
    var drawChoice by remember { mutableIntStateOf(g.drawCount) }
    var help by remember { mutableStateOf(false) }
    var finishing by remember(g) { mutableStateOf(false) }
    val progress = advice?.progress
    val checking = advice == null
    var noMoves by remember(g) { mutableStateOf(false) }
    var warned by remember(g) { mutableStateOf(false) }
    val stuck=progress==SolitaireProgress.BLOCKED&&!g.won
    val celebration=remember(g) { Animatable(if(g.won)1f else 0f) }
    var hadWon by remember(g) { mutableStateOf(g.won) }
    LaunchedEffect(g,revision) {
        val snapshot = g.snapshot()
        val remaining = continuation?.takeIf { it.first == snapshot }?.second
        val result = if (!remaining.isNullOrEmpty()) SolitaireAdvice(SolitaireProgress.AVAILABLE, remaining)
            else withContext(Dispatchers.Default) { solitaireAdvice(snapshot, g.drawCount) }
        advice = result
        if (result.progress == SolitaireProgress.BLOCKED && !warned) {
            warned=true;noMoves=true;audio?.play(CasinoSound.LOSE)
        } else if(result.progress==SolitaireProgress.AVAILABLE)warned=false
    }
    LaunchedEffect(g,g.won) {
        if(g.won&&!hadWon) {
            hadWon=true
            audio?.play(CasinoSound.WIN)
            celebration.snapTo(0f)
            celebration.animateTo(1f,tween(1900,easing=LinearEasing))
        }
    }
    fun reward() { if (g.won && !g.rewarded) { g.rewarded = true; model.game.bankroll += 100 } }
    // Keep the rest of a useful reversal or draw sequence only while the
    // player follows it. A different board (including Undo) gets a fresh search.
    fun continued(step: SolitaireStep) {
        val steps = advice?.steps.orEmpty()
        continuation = if (steps.size > 1 && steps.first() == step) g.snapshot() to steps.drop(1) else null
        selected = null
        showHint = false
        note = ""
    }
    fun undo() {
        model.change { g.undo() }
        continuation = null
        selected = null
        showHint = false
        note = ""
        audio?.play(CasinoSound.CARD)
    }
    fun move(pick: SolitairePick, dest: Int) {
        if (finishing) return
        model.change {
            if (g.move(pick, dest)) { audio?.play(if(dest>=7) CasinoSound.CARD_PLACE else CasinoSound.CARD);continued(SolitaireStep.Move(pick, dest)); reward() }
            else {audio?.play(CasinoSound.INVALID,.3f);note = if(dest>=7) "Foundations build up by suit, starting with an ace." else "Use the opposite colour, one rank higher. Empty columns take kings."}
        }
    }
    fun select(p: SolitairePick) {
        if (finishing) return
        audio?.play(CasinoSound.TAP,.55f)
        if (hint != null && p == hint.pick) { move(p, hint.dest); return }
        val previous = selected
        if (previous != null && previous.pile != p.pile) { move(previous, p.pile); return }
        val dest = ((7..10).toList() + (0..6).toList()).firstOrNull {
            g.legal(p, it) && !(it < 7 && g.columns[it].isEmpty() && p.pile in 0..6 && p.index == 0)
        }
        if (dest != null) move(p, dest) else { selected = if (selected == p) null else p; showHint = false }
    }
    fun draw() {
        if (!finishing) model.change {
            val recycle = g.stock.isEmpty()
            if (g.draw()) {
                continued(SolitaireStep.Stock)
                audio?.play(if (recycle) CasinoSound.SHUFFLE else CasinoSound.CARD_DRAW)
            }
        }
    }
    LaunchedEffect(finishing) {
        if (finishing) {
            while (!g.won) {
                val next = g.nextFoundationMove() ?: break
                model.change { g.move(next.first, next.second); reward() };audio?.play(CasinoSound.CARD,.3f)
                delay(100)
            }
            finishing = false
        }
    }
    TableRoom(model, "SOLITAIRE", onBack, { help = true }) {
        // Observe mutations inside this composable content lambda, including controls.
        val screenRevision = model.revision
        val status=when {
            g.won -> "Table cleared! +100 chips. Start a new deal."
            checking -> "Checking available moves…"
            stuck -> "No moves can advance this deal. Undo or start a new deal."
            note.isNotEmpty() -> note
            progress==SolitaireProgress.UNKNOWN -> "No clear progress found. Try Hint or Undo; this deal may be blocked."
            nextStep is SolitaireStep.Move -> "Move available. Tap a card, drag a stack, or use Hint."
            g.stock.isNotEmpty() -> "Draw from the stock to reach a playable card."
            else -> "Recycle the stock to reach a playable card."
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
            Text("DRAW ${g.drawCount} · ${g.moves} MOVES", color=model.room.accent, fontSize=11.sp, modifier=if(compact) Modifier.width(125.dp) else Modifier.weight(1f))
            if(compact) Text(status,color=Color.White,fontSize=11.sp,modifier=Modifier.weight(1f)
                .semantics { liveRegion=LiveRegionMode.Polite }.testTag(if(stuck) "solitaire-stuck" else "solitaire-status"))
            TextButton(onClick={model.settings.set("leftHanded",!leftHanded);selected=null;showHint=false;note=""},
                modifier=Modifier.testTag("sol-handedness"), contentPadding=PaddingValues(horizontal=8.dp)) {
                Text(if(leftHanded) "LEFT HAND" else "RIGHT HAND", fontSize=11.sp)
            }
        }
        if(!compact) Surface(color=if(stuck) Color(0xFF49251E) else Color(0xDD18231D), shape=RoundedCornerShape(8.dp),
            modifier=Modifier.fillMaxWidth().semantics { liveRegion=LiveRegionMode.Polite }
                .testTag(if(stuck) "solitaire-stuck" else "solitaire-status")) {
            Text(status,color=Color.White,fontSize=12.sp,modifier=Modifier.padding(8.dp))
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).testTag("solitaire-table")) {
            // This board is subcomposed: observe the saved-state revision here as well.
            val board = remember(g, model.revision) { g.snapshot() }
            TableFelt(Modifier.fillMaxSize())
            val gap = 4.dp
            val inset = 10.dp
            val cardW = minOf(64.dp,(maxWidth - inset * 2 - gap * 6) / 7,(maxHeight - 40.dp) / 3.4f)
            val cardH = cardW * 1.42f
            val boardWidth = cardW * 7 + gap * 6
            val left = (maxWidth - boardWidth) / 2
            val top = 14.dp
            val tableauY = top + cardH + 18.dp
            val available = maxHeight - tableauY - 12.dp
            fun topX(slot:Int)=left+(cardW+gap)*(if(leftHanded) 6-slot else slot)
            fun outlined(p: SolitairePick) = p == selected || p == hint?.pick
            fun border(on: Boolean) = if (on) Modifier.border(2.dp, model.room.accent, RoundedCornerShape(5.dp)) else Modifier
            Box(Modifier.offset(topX(6), top).size(cardW, cardH).testTag("sol-stock").then(border(highlightStock))
                .semantics { contentDescription = if (board.stock.isEmpty()) "Recycle stock" else "Draw ${g.drawCount}; ${board.stock.size} cards left" }
                .clickable(enabled = !finishing && !g.won) { draw() }) {
                if (board.stock.isNotEmpty()) CardView("?", cardW, cardH) else SolitaireSlot("↻", cardW, cardH)
                if (board.stock.isNotEmpty()) Text("${board.stock.size}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomCenter).background(Color.Black.copy(alpha = .8f), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp))
            }
            val fanCount = if (g.drawCount == 3) minOf(3, board.waste.size) else minOf(1, board.waste.size)
            if (fanCount == 0) Box(Modifier.offset(topX(5), top)) { SolitaireSlot("", cardW, cardH) }
            board.waste.takeLast(fanCount).forEachIndexed { i, card ->
                val p = SolitairePick(-1, board.waste.size - fanCount + i)
                val topCard = i == fanCount - 1
                Box(Modifier.offset(topX(5) + cardW * (.40f * (fanCount-1-i)) * (if(leftHanded) 1f else -1f), top)
                    .zIndex(if (drag.pick?.pile == -1) 40f else i.toFloat())
                    .testTag("sol-waste-$i")
                    .solitaireDrag(drag, topCard && !finishing, p, targets) { move(p, it) }
                    .then(border(outlined(p))).clickable(enabled = topCard && !finishing) { select(p) }) {
                    CardView(card.toString(), cardW, cardH)
                }
            }
            repeat(4) { f ->
                val p = SolitairePick(f + 7, board.foundations[f].lastIndex)
                Box(Modifier.offset(topX(f), top).size(cardW, cardH)
                    .zIndex(if (drag.pick?.pile == f + 7) 40f else 0f).testTag("sol-foundation-$f")
                    .onGloballyPositioned { targets[f + 7] = it.boundsInRoot() }
                    .solitaireDrag(drag, board.foundations[f].isNotEmpty() && !finishing, p, targets) { move(p, it) }
                    .then(border(outlined(p) || hint?.dest == f + 7)).clickable(enabled = !finishing) {
                        audio?.play(CasinoSound.TAP,.55f)
                        if (hint != null && hint.pick == p) move(p, hint.dest)
                        else selected?.let { move(it, f + 7) } ?: run { if (board.foundations[f].isNotEmpty()) selected = p }
                    }) {
                    if(g.won) SolitaireSlot("A",cardW,cardH)
                    else board.foundations[f].lastOrNull()?.let { CardView(it.toString(), cardW, cardH) } ?: SolitaireSlot("A", cardW, cardH)
                }
            }
            repeat(7) { c ->
                val pile = board.columns[c]
                val down = board.hidden[c]
                // Reflow every column from its actual card count, keeping its bottom card in view.
                val downIdeal = minOf(11.dp, cardH * .12f)
                val upIdeal = minOf(29.dp, cardH * .30f)
                val desired = downIdeal * down + upIdeal * maxOf(0, pile.size - down - 1)
                val compress = if (desired.value > 0) ((available - cardH).value / desired.value).coerceIn(.18f, 1f) else 1f
                val downStep = downIdeal * compress
                val upStep = upIdeal * compress
                Box(Modifier.offset(left + (cardW + gap) * c, tableauY).width(cardW).height(available)
                    .zIndex(if (drag.pick?.pile == c) 50f else 0f).testTag("sol-column-$c")
                    .onGloballyPositioned { targets[c] = it.boundsInRoot() }
                    .then(border(hint?.dest == c))) {
                    if (pile.isEmpty()) Box(Modifier.clickable(enabled = !finishing) { selected?.let { move(it, c) } }) { SolitaireSlot("K", cardW, cardH) }
                    pile.forEachIndexed { i, card ->
                        val p = SolitairePick(c, i)
                        val y = downStep * minOf(i, down) + upStep * maxOf(0, i - down)
                        Box(Modifier.offset(y = y).testTag("sol-card-$c-$i")
                            .solitaireDrag(drag, i >= down && !finishing, p, targets) { move(p, it) }
                            .then(border(outlined(p))).clickable(enabled = i >= down && !finishing) { select(p) }) {
                            CardView(if (i < down) "?" else card.toString(), cardW, cardH)
                        }
                    }
                }
            }
            if(g.won) {
                val stackX=(maxWidth-cardW)/2
                val stackY=maxHeight*.43f
                Box(Modifier.fillMaxSize().testTag("sol-win-stack").semantics {
                    contentDescription="All 52 cards gathering into one winning stack"
                    stateDescription=if(celebration.value<1f)"Collecting" else "Stacked"
                }) {
                    board.foundations.forEachIndexed { f,cards -> cards.forEachIndexed { n,card ->
                        val index=n*4+f
                        val t=FastOutSlowInEasing.transform(((celebration.value-index*.005f)/.72f).coerceIn(0f,1f))
                        val startX=topX(f)
                        val endX=stackX+0.6.dp*(index%3)
                        val endY=stackY+0.5.dp*(index%6)
                        Box(Modifier.offset(startX+(endX-startX)*t,top+(endY-top)*t-cardH*(sin(t*PI).toFloat()*.65f))
                            .graphicsLayer { rotationZ=(1f-t)*(f-1.5f)*12f }) {
                            CardView(if(t>.85f)"?" else card.toString(),cardW,cardH)
                        }
                    } }
                    Text("YOU WIN!",color=model.room.accent,fontWeight=FontWeight.Black,fontSize=25.sp,
                        modifier=Modifier.align(Alignment.Center).offset(y=cardH+32.dp))
                }
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides if(leftHanded) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth().height(52.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { undo() }, enabled = g.canUndo && !finishing, modifier = Modifier.weight(1f).testTag("sol-undo"), contentPadding = PaddingValues(0.dp)) { Text("↶ UNDO", fontSize = 11.sp) }
            TextButton(onClick = {
                audio?.play(CasinoSound.CLICK)
                showHint = true
                selected = (nextStep as? SolitaireStep.Move)?.pick
                note = when (nextStep) {
                    is SolitaireStep.Move -> {
                        val card = g.cards(nextStep.pick).firstOrNull()
                        val target = if (nextStep.dest < 7) "column ${nextStep.dest + 1}" else "the highlighted foundation"
                        val reason = when {
                            nextStep.pick.pile >= 7 -> " to open a move"
                            nextStep.pick.pile in 0..6 && nextStep.pick.index > 0 &&
                                g.hidden[nextStep.pick.pile] == nextStep.pick.index -> " to uncover a card"
                            else -> ""
                        }
                        "Move $card to $target$reason."
                    }
                    SolitaireStep.Stock -> if (g.stock.isEmpty()) "Tap RECYCLE, then draw from the stock."
                        else "Tap DRAW to reach a playable card."
                    null -> if (stuck) "No moves remain. Undo or start a new deal." else "No clear hint found. Try Undo."
                }
            }, enabled = !checking && !g.won && !finishing, modifier = Modifier.weight(1f).testTag("sol-hint"), contentPadding = PaddingValues(0.dp)) { Text("◇ HINT", fontSize = 11.sp) }
            TextButton(onClick = { audio?.play(CasinoSound.CLICK);drawChoice = g.drawCount; newGame = true }, enabled = !finishing, modifier = Modifier.weight(1f).testTag("sol-new"), contentPadding = PaddingValues(0.dp)) { Text("+ NEW", fontSize = 11.sp) }
            if (g.canAutoFinish && !g.won) Button(onClick = { finishing = true }, enabled = !finishing, modifier = Modifier.weight(1.2f).testTag("sol-finish"), contentPadding = PaddingValues(0.dp)) { Text("FINISH", fontSize = 11.sp) }
            else Button(onClick = { draw() },enabled=!finishing&&!g.won,modifier=Modifier.weight(1.2f).testTag("sol-draw").then(if (highlightStock) Modifier.border(2.dp, model.room.accent, ButtonDefaults.shape) else Modifier),contentPadding=PaddingValues(0.dp)) { Text(if(g.stock.isEmpty())"RECYCLE" else "DRAW",fontSize=11.sp) }
        }
    }
    }
    if(noMoves)AlertDialog(onDismissRequest={noMoves=false},modifier=Modifier.testTag("sol-no-moves-dialog"),
        title={Text("No moves left")},text={Text("No remaining move can reveal a card or advance this deal. Undo a move or start a new deal.")},
        confirmButton={TextButton(onClick={noMoves=false;drawChoice=g.drawCount;newGame=true}){Text("NEW DEAL")}},
        dismissButton={TextButton(onClick={noMoves=false;if(g.canUndo) undo()}){Text(if(g.canUndo)"UNDO" else "CLOSE")}})
    if (newGame) AlertDialog(onDismissRequest = { newGame = false }, title = { Text("New deal?") }, text = {
        Column {
            Text("Replace this layout?")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1, 3).forEach { n -> FilterChip(selected = n == drawChoice, onClick = { drawChoice = n }, label = { Text("DRAW $n") }) }
            }
        }
    }, confirmButton = { TextButton(onClick = { model.change { model.casino.solitaire = SolitaireGame(drawChoice) };audio?.play(CasinoSound.SHUFFLE); newGame = false }) { Text("DEAL NEW") } },
        dismissButton = { TextButton(onClick = { newGame = false }) { Text("CANCEL") } })
    if (help) AlertDialog(onDismissRequest = { help = false }, title = { Text("Klondike") }, text = {
        Text("Tap a card for a legal move, or drag a card and every card below it to another pile.\n\nBuild down in alternating colours. Empty columns take kings. The four top piles build up from ace to king by suit. Use DRAW or tap the stock. Tap LEFT HAND / RIGHT HAND above the table to switch sides; your choice is saved. RECYCLE returns the waste to the stock.\n\nUndo reverses a move. Hint highlights a move or the stock. Tap the highlighted card to follow the hint. New lets you choose draw-one or draw-three. Finish appears when every remaining card is exposed. A completed deal awards 100 virtual chips once.")
    }, confirmButton = { TextButton(onClick = { help = false }) { Text("CLOSE") } })
}

@Composable
private fun SolitaireSlot(text: String, width: Dp, height: Dp) {
    Box(Modifier.size(width, height).border(1.dp, Color.White.copy(alpha = .22f), RoundedCornerShape(5.dp)).background(Color.Black.copy(alpha = .10f), RoundedCornerShape(5.dp)), contentAlignment = Alignment.Center) {
        Text(text, color = Color.White.copy(alpha = .30f), fontSize = 24.sp)
    }
}

private class SolitaireDragState {
    var pick by mutableStateOf<SolitairePick?>(null)
    var shift by mutableStateOf(Offset.Zero)
}

@Composable
private fun Modifier.solitaireDrag(state: SolitaireDragState, enabled: Boolean, pick: SolitairePick,
    targets: Map<Int, Rect>, onDrop: (Int) -> Unit): Modifier {
    var origin by remember { mutableStateOf(Offset.Zero) }
    var dragOrigin by remember { mutableStateOf(Offset.Zero) }
    val drop by rememberUpdatedState(onDrop)
    val audio=LocalCasinoAudio.current
    val follows = state.pick?.let { it.pile == pick.pile && pick.index >= it.index } == true
    return onGloballyPositioned { origin = it.boundsInRoot().topLeft }
        .zIndex(if (follows) 30f else 0f)
        .graphicsLayer { translationX = if (follows) state.shift.x else 0f; translationY = if (follows) state.shift.y else 0f; shadowElevation = if (follows) 12.dp.toPx() else 0f }
        .pointerInput(enabled, pick) { if (enabled) detectDragGestures(
            onDragStart = { audio?.play(CasinoSound.TAP);dragOrigin = origin; state.pick = pick; state.shift = Offset.Zero },
            onDragEnd = {
                val point = dragOrigin + state.shift + Offset(size.width / 2f, size.height / 2f)
                targets.entries.firstOrNull { it.key != pick.pile && it.value.contains(point) }?.let { drop(it.key) }
                state.shift = Offset.Zero; state.pick = null
            },
            onDragCancel = { state.shift = Offset.Zero; state.pick = null },
            onDrag = { change, amount -> change.consume(); state.shift += amount }) }
}
