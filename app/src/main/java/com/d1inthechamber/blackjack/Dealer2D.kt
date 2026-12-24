package com.d1inthechamber.blackjack

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.Alignment
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.*

internal enum class DealerMood { IDLE, ANGRY, SMUG, LAUGH }
internal fun dealerMood(net:Double?)=when { net==null->DealerMood.IDLE;net>0->DealerMood.ANGRY;net<0->DealerMood.LAUGH;else->DealerMood.SMUG }
internal fun dealingPose(p:Float,right:Boolean)=when {p<0f->0;p<.18f->1;p<.38f->2;p<.55f->3;p<.73f->if(right)5 else 4;else->0}
internal fun dealerSheet(room:RoomStyle)=when(room) {
    RoomStyle.VEGAS->R.drawable.poses_vegas;RoomStyle.CARNIVAL->R.drawable.poses_carnival
    RoomStyle.EGYPT->R.drawable.poses_egypt;RoomStyle.IRON->R.drawable.poses_iron
    RoomStyle.WEST->R.drawable.poses_west;RoomStyle.PUNK->R.drawable.poses_punk;RoomStyle.GREEN->R.drawable.poses_green
}

/** Existing atlas poses: 6/7 clenched fists, 8/9 crossed arms, 10/11 laughing. */
internal class DealerReaction(val beatMillis: Long, val poses: List<Int>)

private class DealerTiming(val beatMillis: Long, val angry: List<Int>, val smug: List<Int>, val laugh: List<Int>)

// Repeated poses are deliberate holds. The pharaoh pauses for effect while the punk snaps back.
private val dealerTimings = mapOf(
    RoomStyle.VEGAS to DealerTiming(235, listOf(6,7,7,6), listOf(8,9), listOf(8,10,11,10,8)),
    RoomStyle.CARNIVAL to DealerTiming(170, listOf(6,7,6,7,6), listOf(8,9,8), listOf(10,11,10,11,10,11,10,9)),
    RoomStyle.EGYPT to DealerTiming(340, listOf(6,6,7), listOf(9,8), listOf(9,10,11,8)),
    RoomStyle.IRON to DealerTiming(250, listOf(7,6,7), listOf(8,8,9), listOf(11,10,11,9)),
    RoomStyle.WEST to DealerTiming(280, listOf(6,7,6), listOf(9,9,8), listOf(9,10,11,10,8)),
    RoomStyle.PUNK to DealerTiming(145, listOf(7,6,7,6,7,6), listOf(9,8,9), listOf(10,11,10,11,10,11,8)),
    RoomStyle.GREEN to DealerTiming(210, listOf(7,6,6,7), listOf(8,9,8,9), listOf(10,11,11,10,9))
)

internal fun dealerReaction(room: RoomStyle, mood: DealerMood): DealerReaction {
    val timing = dealerTimings.getValue(room)
    return DealerReaction(timing.beatMillis, when (mood) {
        DealerMood.IDLE -> listOf(0)
        DealerMood.ANGRY -> timing.angry
        DealerMood.SMUG -> timing.smug
        DealerMood.LAUGH -> timing.laugh
    })
}
// Decode/key once off the UI thread. No SurfaceView, GL context, or permanent frame loop.
internal fun decodeDealer(context:android.content.Context,room:RoomStyle):ImageBitmap {
    val source=checkNotNull(BitmapFactory.decodeResource(context.resources,dealerSheet(room),BitmapFactory.Options().apply{inScaled=false}))
    val pixels=IntArray(source.width*source.height);source.getPixels(pixels,0,source.width,0,0,source.width,source.height)
    for(i in pixels.indices) {
        val c=pixels[i];val r=(c ushr 16)and 255;var g=(c ushr 8)and 255;val b=c and 255
        val green=g-max(r,b)
        val alpha=if(green>35) ((1f-((green-35)/50f).coerceIn(0f,1f))*255).toInt() else 255
        if(green>35)g=min(g,max(r,b)+12)
        pixels[i]=(alpha shl 24) or (r shl 16) or (g shl 8) or b
    }
    val bitmap=Bitmap.createBitmap(pixels,source.width,source.height,Bitmap.Config.ARGB_8888);source.recycle();return bitmap.asImageBitmap()
}

@Composable
internal fun DealerStage(game:BlackjackState,animated:Boolean,flights:CardFlights,modifier:Modifier) {
    val room=LocalRoomStyle.current;val context=LocalContext.current
    var sheet by remember(room){mutableStateOf<ImageBitmap?>(null)}
    LaunchedEffect(room){sheet=withContext(Dispatchers.Default){decodeDealer(context,room)}}
    val back=remember(room) { room.cardBack?.let { ImageBitmap.imageResource(context.resources,it) } }
    var reactionFrame by remember(room) { mutableIntStateOf(0) }
    val mood=if(game.finished&&!game.shuffling)dealerMood(game.lastRound?.net) else DealerMood.IDLE
    LaunchedEffect(room,mood,animated,game.roundNumber,flights.pending) {
        reactionFrame=0
        if (animated && !flights.pending && mood != DealerMood.IDLE) {
            val reaction = dealerReaction(room, mood)
            reaction.poses.forEachIndexed { index, pose ->
                if (index > 0) delay(reaction.beatMillis)
                reactionFrame = pose
            }
        }
    }
    var shuffleTime by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(game.shuffling,animated){shuffleTime=0f;if(game.shuffling&&animated)while(true){delay(40);shuffleTime+=.18f}}
    val phase=flights.gestureProgress
    val frame=if(phase>=0f)dealingPose(phase,flights.pushRight) else if(game.shuffling&&animated)2 else reactionFrame
    val state=if(phase>=0f)"Dealing" else mood.name.lowercase().replaceFirstChar { it.uppercase() }
    BoxWithConstraints(modifier.testTag("cartoon-dealer").semantics { stateDescription=state;contentDescription="${room.host}, seated cartoon dealer" }
        .onGloballyPositioned { flights.dealerBounds=it.boundsInRoot() }) {
        val density=LocalDensity.current
        val width=with(density){maxWidth.toPx()};val height=with(density){maxHeight.toPx()}
        val side=min(height-with(density){32.dp.toPx()},width*.76f).coerceAtLeast(1f)
        val left=(width-side)/2f
        val cw=max(side*.31f,with(density){44.dp.toPx()})
        val shoe=Offset(left+side*.28f,side*.94f)
        SideEffect{flights.spriteLocal=Rect(left,0f,left+side,side)}
        Canvas(Modifier.fillMaxSize()) {
            // Chair and torso go behind the table; hands are layered back over the felt.
            drawRoundRect(Color(0xFF21151A),Offset(left+side*.17f,side*.32f),Size(side*.66f,side*.70f),androidx.compose.ui.geometry.CornerRadius(side*.18f),style=androidx.compose.ui.graphics.drawscope.Fill)
            drawRoundRect(room.accent.copy(alpha=.35f),Offset(left+side*.17f,side*.32f),Size(side*.66f,side*.70f),androidx.compose.ui.geometry.CornerRadius(side*.18f),style=Stroke(2.dp.toPx()))
            fun sprite(){sheet?.let{drawDealerPose(it,room,frame,left,side)}}
            val tableY=side*.84f
            val tablePath=Path().apply{moveTo(0f,tableY+16.dp.toPx());quadraticBezierTo(width*.5f,tableY-13.dp.toPx(),width,tableY+16.dp.toPx());lineTo(width,height);lineTo(0f,height);close()}
            drawPath(tablePath,Brush.verticalGradient(listOf(Color(0xFF28402E),Color(0xFF0B211A)),startY=tableY,endY=height))
            val rail=Path().apply{moveTo(0f,tableY+16.dp.toPx());quadraticBezierTo(width*.5f,tableY-13.dp.toPx(),width,tableY+16.dp.toPx())}
            drawPath(rail,Color(0xFF37251D),style=Stroke(9.dp.toPx()))
            drawPath(rail,room.accent.copy(alpha=.65f),style=Stroke(1.2.dp.toPx()))
            sprite()
            // Low, solid shoe: sloping top, exposed paper edges and a dark output lip.
            val sx=shoe.x-cw*.55f;val sy=shoe.y-cw*.22f
            drawOval(Color.Black.copy(alpha=.45f),Offset(sx-cw*.10f,sy+cw*.35f),Size(cw*1.35f,cw*.25f))
            val base=Path().apply{moveTo(sx,sy+cw*.15f);lineTo(sx+cw,sy);lineTo(sx+cw*1.12f,sy+cw*.53f);lineTo(sx+cw*.12f,sy+cw*.67f);close()}
            drawPath(base,Color(0xFF3A231C));drawPath(base,room.accent,style=Stroke(1.5.dp.toPx()))
            repeat(10){i->val shift=if(game.shuffling&&animated)sin(shuffleTime+i*.7f)*cw*.09f else 0f
                val y=sy+cw*.16f+i*cw*.032f
                drawLine(Color(0xFFEBE3CD),Offset(sx+cw*.10f+shift,y+cw*.09f),Offset(sx+cw*.97f+shift,y),1.1.dp.toPx())}
            val deckTop=Offset(sx+cw*.09f,sy+cw*.015f)
            val deckSize=Size(cw*.86f,cw*.30f)
            drawRoundRect(Color(0xFFF0E8CF),deckTop-Offset(2f,2f),Size(deckSize.width+4f,deckSize.height+4f),androidx.compose.ui.geometry.CornerRadius(3f))
            if(back!=null)drawImage(back,srcSize=IntSize(back.width,back.height),dstOffset=IntOffset(deckTop.x.roundToInt(),deckTop.y.roundToInt()),dstSize=IntSize(deckSize.width.roundToInt(),deckSize.height.roundToInt()))
            else {
                drawRoundRect(Color(0xFF163758),deckTop,deckSize,androidx.compose.ui.geometry.CornerRadius(3f))
                drawRoundRect(room.accent.copy(alpha=.7f),deckTop+Offset(cw*.08f,cw*.04f),Size(cw*.70f,cw*.22f),androidx.compose.ui.geometry.CornerRadius(2f),style=Stroke(1.dp.toPx()))
                val diamond=Path().apply{moveTo(shoe.x,sy+cw*.06f);lineTo(shoe.x+cw*.08f,sy+cw*.15f);lineTo(shoe.x,sy+cw*.24f);lineTo(shoe.x-cw*.08f,sy+cw*.15f);close()};drawPath(diamond,room.accent)
            }
            drawLine(Color(0xFF100F12),Offset(sx+cw*.16f,sy+cw*.53f),Offset(sx+cw*1.02f,sy+cw*.40f),cw*.065f)
            if(phase in .38f.. .68f){
                val hand=flights.localHand(phase)
                if(back!=null)drawImage(back,srcSize=IntSize(back.width,back.height),dstOffset=IntOffset((hand.x-cw*.39f).roundToInt(),(hand.y-cw*.20f).roundToInt()),dstSize=IntSize((cw*.78f).roundToInt(),(cw*.40f).roundToInt()))
                else drawRect(Color(0xFF163758),hand-Offset(cw*.39f,cw*.20f),Size(cw*.78f,cw*.40f))
            }
            // Keep every finger intact. The artwork's waist baseline meets the felt;
            // the back rail disappears behind the torso and the shoe remains under the hand.
            if(phase in .18f.. .55f) clipRect(left=shoe.x-cw*.55f,top=shoe.y-cw*.38f,right=shoe.x+cw*.55f,bottom=shoe.y-cw*.05f){sprite()}
            drawLine(room.accent.copy(alpha=.5f),Offset(0f,height-1.dp.toPx()),Offset(width,height-1.dp.toPx()),2.dp.toPx())
        }
        Box(Modifier.offset {IntOffset((shoe.x-cw*.60f).roundToInt(),(shoe.y-cw*.60f).roundToInt())}
            .size(with(density){(cw*1.4f).toDp()},with(density){(cw*1.25f).toDp()})
            .testTag("visible-shoe").semantics{contentDescription="Physical six-deck shoe on table, ${game.deckRemaining} cards"})
        Text(if(game.shuffling)"SHUFFLING…" else "SHOE ${game.deckRemaining}",color=room.accent,fontSize=10.sp,
            modifier=Modifier.offset { IntOffset((shoe.x+cw*.70f).roundToInt(),min(shoe.y+cw*.15f,height-with(density){25.dp.toPx()}).roundToInt()) }.background(Color.Black.copy(alpha=.7f),RoundedCornerShape(4.dp)).padding(horizontal=5.dp,vertical=2.dp))
    }
}

internal fun DrawScope.drawDealerPose(atlas:ImageBitmap,room:RoomStyle,frame:Int,left:Float,side:Float){
    val rows=when(room){RoomStyle.CARNIVAL->intArrayOf(0,356,702,1086);RoomStyle.PUNK->intArrayOf(0,362,716,1086);RoomStyle.IRON->intArrayOf(0,358,712,1086);RoomStyle.EGYPT->intArrayOf(0,366,728,1086);RoomStyle.GREEN->intArrayOf(0,362,724,1086);else->intArrayOf(0,364,723,1086)}
    val row=frame/4;val sy=(rows[row]*atlas.height/1086f).roundToInt();val ey=(rows[row+1]*atlas.height/1086f).roundToInt();val w=atlas.width/4
    drawImage(atlas,srcOffset=IntOffset((frame%4)*w,sy),srcSize=IntSize(w,ey-sy),dstOffset=IntOffset(left.roundToInt(),0),dstSize=IntSize(side.roundToInt(),side.roundToInt()),filterQuality=FilterQuality.Medium)
}
