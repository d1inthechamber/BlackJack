package com.d1inthechamber.blackjack

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.sin

@Composable
fun TableEventOverlay(game: BlackjackState) {
    val room = LocalRoomStyle.current
    val animate = LocalCasinoSettings.current.ambience
    var visible by remember(game) { mutableStateOf(false) }
    var headline by remember(game) { mutableStateOf("") }
    var net by remember(game) { mutableStateOf("") }
    var quote by remember(game) { mutableStateOf("") }
    LaunchedEffect(game, game.roundNumber, game.finished, game.shuffling, room) {
        visible = false
        if (game.finished && !game.shuffling) {
            val summary = game.lastRound ?: return@LaunchedEffect
            headline = roundHeadline(summary).uppercase()
            net = roundNetLabel(summary)
            quote = dealerLine(room, summary, game.roundNumber)
            visible = true
            delay(2900)
            visible = false
        }
    }
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        AnimatedVisibility(visible,
            enter=if (animate) slideInHorizontally(tween(320),initialOffsetX={-it})+fadeIn(tween(170)) else EnterTransition.None,
            exit=if (animate) fadeOut(tween(180)) else ExitTransition.None) {
            Column(Modifier.fillMaxWidth().background(Color(0xF0201810))
                .border(1.dp,room.accent).padding(vertical=12.dp,horizontal=12.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment=Alignment.CenterHorizontally) {
                Text(net,color=room.accent,fontSize=21.sp,fontWeight=FontWeight.Black,textAlign=TextAlign.Center)
                Text(headline,color=Color.White,fontSize=13.sp,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center)
                Text("“$quote”",color=Color(0xFFE7DAC5),fontSize=14.sp,fontStyle=FontStyle.Italic,textAlign=TextAlign.Center)
            }
        }
        if(game.shuffling) {
            val phase by rememberInfiniteTransition(label="shuffle").animateFloat(0f,6.2832f,
                infiniteRepeatable(tween(650),repeatMode=RepeatMode.Restart),label="riffle")
            Column(Modifier.fillMaxWidth().background(Color(0xEB17130E)).padding(22.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Box(Modifier.size(240.dp,135.dp),contentAlignment=Alignment.Center) {
                    repeat(8) { i ->
                        val side=if(i%2==0) -1 else 1
                        val wave=sin(phase+i*.4f)
                        Box(Modifier.offset(x=(side*(35+wave*25)+i*2).dp,y=(i*2-wave*8).dp)
                            .rotate(side*(8+wave*12))) { CardView("?",64.dp,90.dp) }
                    }
                }
                Text("SHUFFLING THE SHOE",color=Color(0xFFE1CB91),fontWeight=FontWeight.Bold)
                Text("Six decks. A fresh start.",color=Color(0xFFBEB29A),fontSize=12.sp)
            }
        }
    }
}
