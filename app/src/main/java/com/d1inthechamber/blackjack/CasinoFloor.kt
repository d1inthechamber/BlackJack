package com.d1inthechamber.blackjack

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

private val ivory = Color(0xFFFFF0CC)
private val midnight = Color(0xFF130E13)
private val plaque = RoundedCornerShape(8.dp)

@Composable
internal fun CasinoFloor(model: BlackjackViewModel, enter: (String) -> Unit, open: (String) -> Unit,
                         fresh: () -> Unit) {
    val room = model.room
    val profile = model.profile
    val locked = model.game.inRound || model.game.shuffling
    val revision = model.revision
    val last = if (locked) "BLACKJACK" else model.casino.lastGame
    RoomMusic(room, model.settings.music)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Image(painterResource(room.background), null, Modifier.fillMaxSize(), contentScale=ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            listOf(midnight.copy(alpha=.80f), Color.Black.copy(alpha=.15f), midnight.copy(alpha=.93f)))))
        val wide = maxWidth >= 620.dp && maxWidth > maxHeight * 1.25f
        val wideHeight = (maxHeight - 20.dp).coerceIn(300.dp, 455.dp)
        val columns: @Composable ColumnScope.() -> Unit = {
            LobbySign(room)
            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween,
                verticalAlignment=Alignment.CenterVertically) {
                Text(room.title.uppercase(), color=ivory, fontSize=13.sp, fontWeight=FontWeight.Bold)
                Text(formatChips(model.game.bankroll) + " CHIPS", color=room.accent, fontSize=13.sp, fontWeight=FontWeight.Black)
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FloorLink("CAREER", Modifier.weight(1f), profile.active) { open("CAREER") }
                FloorLink("STATS", Modifier.weight(1f)) { open("STATS") }
            }
            if (profile.active) {
                Column(Modifier.fillMaxWidth().clip(plaque).background(midnight.copy(alpha=.9f))
                    .clickable { open("CAREER") }.padding(10.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text(when {
                        profile.champion -> "★ CASINO CHAMPION  ·  7 / 7"
                        profile.cleared -> "ROOM CLEARED  ·  VISIT NEXT ROOM  ›"
                        else -> "ROOM ${profile.stage+1} / 7  ·  CAREER"
                    },color=room.accent,fontSize=12.sp,fontWeight=FontWeight.Black)
                    if (!profile.cleared) profile.goals.forEach { goal ->
                        Text("${profile.count(goal)}/${goal.target}    ${goal.label}",color=ivory,fontSize=12.sp)
                    }
                }
            }
            if (locked) Text("Your blackjack hand is waiting. Finish it to switch tables.", color=ivory, fontSize=13.sp)
            Button(onClick={ enter(last) },enabled=model.hasSaved, shape=plaque,
                modifier=Modifier.fillMaxWidth().heightIn(min=48.dp),
                colors=ButtonDefaults.buttonColors(contentColor=midnight)) {
                Text("CONTINUE",fontWeight=FontWeight.Black)
                if (model.hasSaved) Text("   ·   " + last.lowercase().replaceFirstChar { it.uppercase() },fontSize=13.sp)
            }
        }
        Column(Modifier.align(Alignment.TopCenter).widthIn(max=940.dp).fillMaxSize()
            .verticalScroll(rememberScrollState()).padding(horizontal=17.dp,vertical=10.dp),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if (wide) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.spacedBy(16.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(.45f),verticalArrangement=Arrangement.spacedBy(10.dp),content=columns)
                    FloorScene(room,locked,enter,Modifier.weight(.55f),wideHeight)
                }
            } else {
                Column(Modifier.widthIn(max=570.dp).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp),content=columns)
                FloorScene(room,locked,enter,Modifier.widthIn(max=570.dp).fillMaxWidth())
            }
            if (model.casino.poker.seated) Text("Poker table  ·  ${model.casino.poker.seats[0].stack} chips seated",
                color=ivory,fontSize=12.sp)
            if (model.game.bankroll < 10 && !locked) Button(onClick={model.refill()}) { Text("REFILL • 1,000 FREE CHIPS") }
            Text("Virtual chips only  ·  Free refills  ·  No purchases", color=Color(0xFFDDCDB6), fontSize=12.sp)
            TextButton(onClick=fresh) { Text("START NEW GAME",fontSize=12.sp) }
        }
    }
}

@Composable
private fun FloorLink(label:String,modifier:Modifier,selected:Boolean=false,click:()->Unit) {
    val gold=LocalRoomStyle.current.accent
    Surface(onClick=click,modifier=modifier.heightIn(min=46.dp),shape=plaque,
        color=if(selected)gold else midnight.copy(alpha=.9f),
        border=BorderStroke(1.dp,gold.copy(alpha=.8f))) {
        Box(contentAlignment=Alignment.Center) {
            Text(label,fontSize=13.sp,fontWeight=FontWeight.Black,letterSpacing=1.4.sp,color=if(selected)midnight else ivory)
        }
    }
}

@Composable
private fun LobbySign(room:RoomStyle) {
    val shimmer = if (LocalCasinoSettings.current.ambience) {
        val transition=rememberInfiniteTransition(label="marquee")
        transition.animateFloat(0f,1f,infiniteRepeatable(tween(1900,easing=LinearEasing)), label="lights")
    } else remember { mutableFloatStateOf(.6f) }
    Box(Modifier.fillMaxWidth().heightIn(min=66.dp).background(
        Brush.verticalGradient(listOf(Color(0xFF551E20),Color(0xFF271016))),RoundedCornerShape(26.dp))
        .border(1.dp,room.accent,RoundedCornerShape(26.dp)),contentAlignment=Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val n=(size.width/14.dp.toPx()).toInt().coerceAtLeast(8)
            for (i in 1 until n) {
                val level=.65f+.35f*cos(2f*PI.toFloat()*(shimmer.value-i*.08f))
                for (y in listOf(8.dp.toPx(),size.height-8.dp.toPx())) {
                    val pos=Offset(size.width*i/n,y)
                    drawCircle(room.accent.copy(alpha=level*.35f),4.dp.toPx(),pos)
                    drawCircle(ivory.copy(alpha=level),1.7.dp.toPx(),pos)
                }
            }
        }
        Text("CASINO CHAOS",color=ivory,fontFamily=FontFamily.Serif,fontWeight=FontWeight.Black,
            fontSize=26.sp,letterSpacing=1.6.sp,textAlign=TextAlign.Center,
            modifier=Modifier.padding(horizontal=10.dp,vertical=14.dp).testTag("casino-title"))
    }
}

@Composable
private fun FloorScene(room:RoomStyle,locked:Boolean,enter:(String)->Unit,modifier:Modifier,wideHeight:Dp?=null) {
    val context=LocalContext.current
    var host by remember(room) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(room) { host=withContext(Dispatchers.Default){decodeDealer(context,room)} }
    BoxWithConstraints(modifier.testTag("casino-floor")) {
        val sceneWidth = maxWidth
        val sceneHeight = wideHeight ?: (sceneWidth*1.06f).coerceIn(340.dp,455.dp)
        val hostSize = sceneHeight*.29f
        Box(Modifier.fillMaxWidth().height(sceneHeight)) {
            Canvas(Modifier.align(Alignment.TopCenter).size(hostSize)) {
                host?.let { drawDealerPose(it,room,0,0f,size.width) }
            }
            // Tables fan out from the host towards the rail. Whole illustrated surfaces are targets.
            val locations=listOf(
                Triple("BLACKJACK", .5f, .20f), Triple("SLOTS", .24f, .42f),
                Triple("POKER", .76f, .42f), Triple("SOLITAIRE", .24f, .72f), Triple("CRAPS", .76f, .72f))
            locations.forEach { (name, x, y) ->
                val enabled=!locked || name=="BLACKJACK"
                val w = sceneWidth * (if(name=="BLACKJACK") .54f else .47f)
                val h = sceneHeight * (if (name=="BLACKJACK") .215f else .27f)
                Box(Modifier.offset((sceneWidth*x-w/2),sceneHeight*y).size(w,h)
                    .graphicsLayer { alpha=if(enabled)1f else .45f }
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(enabled=enabled,role=Role.Button) { enter(name) }) {
                    MiniTable(name,room)
                }
            }
        }
    }
}

@Composable
private fun BoxScope.MiniTable(name:String,room:RoomStyle) {
    val felt = when (name) {
        "BLACKJACK" -> Color(0xFF237957)
        "SLOTS" -> Color(0xFF922C2B)
        "POKER" -> Color(0xFF763358)
        "CRAPS" -> Color(0xFF524038)
        else -> Color(0xFF235475)
    }
    Canvas(Modifier.fillMaxSize()) {
        val size0 = Size(size.width, size.height*.85f)
        val inset=6.dp.toPx()
        drawOval(Color.Black.copy(alpha=.7f),Offset(0f,inset),size0)
        drawOval(Brush.verticalGradient(listOf(room.accent,Color(0xFF451F11),Color(0xFF94663D))),Offset.Zero,size0)
        val inner = Size(size0.width-2*inset,size0.height-2*inset)
        drawOval(Brush.radialGradient(listOf(felt,midnight),radius=size.width*.65f),Offset(inset,inset),inner)
        drawOval(room.accent.copy(alpha=.74f),Offset(inset,inset),inner,style=Stroke(1.dp.toPx()))
    }
    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().fillMaxHeight(.68f),contentAlignment=Alignment.Center) {
        when(name) {
            "SLOTS" -> Row(Modifier.background(midnight,plaque).border(1.dp,room.accent,plaque).padding(4.dp)) {
                repeat(3) { SlotEmblem(4,room,Modifier.size(26.dp)) }
            }
            "CRAPS" -> Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                listOf(5,2).forEach { face ->
                    Canvas(Modifier.size(30.dp).rotate(if(face==5)-12f else 13f)) {
                        drawRoundRect(ivory,cornerRadius=androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
                        for (i in 0 until face) {
                            val x=listOf(.25f,.75f,.25f,.75f,.5f)[i]
                            val y=listOf(.25f,.75f,.75f,.25f,.5f)[i]
                            drawCircle(midnight,size.width*.077f,Offset(x*size.width,y*size.height))
                        }
                    }
                }
            }
            else -> {
                val faces=when(name) {
                    "BLACKJACK" -> listOf("A♠","K♥")
                    "POKER" -> listOf("A♥","A♣","A♦")
                    else -> listOf("?", "Q♣", "J♦", "10♠")
                }
                faces.forEachIndexed { i, face ->
                    val shift=i-(faces.size-1)/2f
                    Box(Modifier.offset(x=(shift*20).dp,y=(abs(shift)*3).dp).rotate(shift*13f)) {
                        CardView(face,30.dp,42.dp)
                    }
                }
            }
        }
    }
    Text(name,color=ivory,fontSize=13.sp,fontWeight=FontWeight.Black,letterSpacing=.6.sp,
        modifier=Modifier.align(Alignment.BottomCenter).background(midnight,plaque)
            .border(1.dp,room.accent,plaque).padding(horizontal=10.dp,vertical=6.dp))
}

@Composable
internal fun CareerPage(model:BlackjackViewModel, back:()->Unit, play:(String)->Unit) {
    val p=model.profile
    val room=RoomStyle.entries[p.stage]
    CasinoFrame(model,"CAREER",back) {
        Text(if(p.champion)"★ CASINO CHAMPION" else "ROOM ${p.stage+1} OF 7",color=room.accent,
            letterSpacing=2.sp,fontSize=12.sp,fontWeight=FontWeight.Black)
        Surface(Modifier.fillMaxWidth(),shape=RoundedCornerShape(16.dp),color=midnight,border=BorderStroke(1.dp,room.accent)) {
            Column {
                Box(Modifier.fillMaxWidth().height(110.dp)) {
                    Image(painterResource(room.background),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,midnight))))
                    Text(room.title,Modifier.align(Alignment.BottomStart).padding(14.dp),color=ivory,fontSize=24.sp,fontFamily=FontFamily.Serif,fontWeight=FontWeight.Bold)
                }
                Column(Modifier.padding(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    for (goal in p.goals) {
                        val n=p.count(goal)
                        val enabled=p.active && n < goal.target && (goal.game=="BLACKJACK" || (!model.game.inRound && !model.game.shuffling))
                        Column(Modifier.fillMaxWidth().clickable(enabled=enabled) { play(goal.game) }
                            .heightIn(min=46.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text(goal.label,Modifier.weight(1f),fontSize=14.sp,color=ivory)
                                Text(if(n==goal.target)"✓" else "$n / ${goal.target}" + if(enabled)"   ›" else "",color=room.accent,fontWeight=FontWeight.Black)
                            }
                            Box(Modifier.fillMaxWidth().height(4.dp).background(Color(0xFF48393A))) {
                                Box(Modifier.fillMaxWidth(n.toFloat()/goal.target).fillMaxHeight().background(room.accent))
                            }
                        }
                    }
                }
            }
        }
        if (!model.canChangeMode) Text("Finish the open hand in blackjack, poker or craps before switching modes.",color=ivory,fontSize=13.sp)
        if (p.active && p.cleared && !p.champion) {
            Button(onClick={ model.nextVenue() },enabled=model.canChangeMode,modifier=Modifier.fillMaxWidth().testTag("next-room")) {
                Text("ENTER " + RoomStyle.entries[p.stage+1].title.uppercase())
            }
        }
        if (p.active && !p.cleared) Text("Tap an unfinished goal to play.",fontSize=14.sp,color=ivory)
        OutlinedButton(onClick={ model.toggleCareer(); back() }, enabled=model.canChangeMode,
            modifier=Modifier.fillMaxWidth().testTag("career-switch")) {
            Text(when { p.active -> "RETURN TO FREE PLAY"
                p.stage==0 && p.marks.isEmpty() -> "START CAREER"
                else -> "RESUME CAREER" })
        }
        Text("Career and free play share your chips and saved tables. Goals advance only in career. Poker opponents get tougher as you move up. The odds and payouts stay the same.",
            color=ivory,fontSize=13.sp)
        Text("THE SEVEN ROOMS",color=room.accent,fontWeight=FontWeight.Bold,letterSpacing=1.sp,fontSize=13.sp)
        RoomStyle.entries.forEachIndexed { index,r ->
            val earned=index < p.stage || index==p.stage && p.cleared
            Row(Modifier.fillMaxWidth().background(midnight.copy(alpha=.8f),plaque).padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
                Image(painterResource(r.background),null,Modifier.size(58.dp,38.dp).clip(plaque),contentScale=ContentScale.Crop)
                Text(r.title,Modifier.weight(1f).padding(horizontal=10.dp),color=ivory,fontSize=14.sp)
                Text(when { earned -> "CLEARED"; index==p.stage -> "CURRENT"; else -> "ROOM ${index+1}" },
                    color=if(earned || index==p.stage)r.accent else Color.LightGray,fontSize=11.sp,fontWeight=FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun StatsPage(model:BlackjackViewModel, back:()->Unit) {
    val tables=model.profile.tables
    val gold=model.room.accent
    CasinoFrame(model,"PLAYER STATS",back) {
        val rounds=tables.values.sumOf { it.rounds }
        val wins=tables.values.sumOf { it.wins }
        Text("$rounds ${if(rounds==1) "round" else "rounds"}  ·  $wins ${if(wins==1) "win" else "wins"}",
            color=gold,fontSize=18.sp,fontWeight=FontWeight.Bold,modifier=Modifier.testTag("stats-totals"))
        Text("Both modes count. A win means a positive net result. A split blackjack round counts once.",color=ivory,fontSize=13.sp)
        floorGames.forEach { game ->
            val r=tables[game] ?: TableRecord()
            Column(Modifier.fillMaxWidth().background(midnight.copy(alpha=.95f),plaque)
                .border(1.dp,gold.copy(alpha=.45f),plaque).padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(game,Modifier.weight(1f),fontSize=17.sp,color=gold,fontWeight=FontWeight.Black)
                    Text(if(r.rounds==0)"No rounds yet" else "${(100.0*r.wins/r.rounds).roundToInt()}% wins",color=ivory,fontSize=14.sp)
                }
                Text("${r.wins} wins    ${r.rounds-r.wins-r.draws} losses    ${r.draws} even",fontSize=13.sp,color=ivory)
                Text("Win streak  ${r.streak}     Best streak  ${r.longest}",fontSize=13.sp,color=ivory)
                Text("Biggest win  ${formatChips(r.bestWin)}     Net  ${if(r.balanceChange>0)"+" else ""}${formatChips(r.balanceChange)}",fontSize=13.sp,color=ivory)
                if(game=="SOLITAIRE") Text("Fewest moves  " + (r.fewestMoves.takeIf { it>0 }?.toString() ?: "—"),color=gold,fontSize=13.sp)
            }
        }
        Text("Records start with v3.8. Net chips exclude buy-ins, cash-outs and refills. Replacing a played, unfinished solitaire deal counts as a loss.",fontSize=12.sp,color=ivory)
    }
}
