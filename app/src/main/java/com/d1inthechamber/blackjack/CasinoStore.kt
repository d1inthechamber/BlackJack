package com.d1inthechamber.blackjack

import android.content.Context
import android.util.AtomicFile
import java.io.*
import java.util.concurrent.Executors
import java.util.concurrent.Future

internal class CasinoState:Serializable {
    var slots=SlotsGame()
    var solitaire=SolitaireGame()
    var poker=PokerGame()
    var lastGame="BLACKJACK"
}
internal data class CasinoArchive(val version:Int=1,val blackjack:SavedGame,val casino:CasinoState):Serializable
internal data class CasinoSession(val archive:CasinoArchive,val craps:CrapsGame,val profile:FloorProfile?=null):Serializable {
    companion object { private const val serialVersionUID=1L }
}
internal class CasinoStore(context:Context) {
    private val file=AtomicFile(File(context.filesDir,"casino-chaos-v1.bin"))
    private val sessionFile=AtomicFile(File(context.filesDir,"casino-chaos-session-v2.bin"))
    // One writer per process. Never give a live mutable deck or hand to a worker.
    // Explicit reads and lifecycle stops drain the queue, including across Activity recreation.
    companion object {
        private val writer = Executors.newSingleThreadExecutor()
        @Volatile private var latest: Future<*>? = null
        fun flush() { latest?.get() }
    }
    fun loadSession():CasinoSession?=try {
        flush()
        sessionFile.openRead().use { ObjectInputStream(it).use { it.readObject() as CasinoSession } }
            .also { require(it.archive.version==1);it.archive.blackjack.restore() }
    }catch(_:Exception){null}
    fun load():CasinoArchive?=loadSession()?.archive ?: try { file.openRead().use { ObjectInputStream(it).use{it.readObject() as CasinoArchive} }.also{require(it.version==1);it.blackjack.restore()} } catch(_:Exception){null}
    fun save(game:BlackjackState,casino:CasinoState,craps:CrapsGame?=null,profile:FloorProfile?=null){
        val archive=CasinoArchive(blackjack=game.savedGame(),casino=casino)
        val target=if(craps==null)file else sessionFile
        val saved=if(craps==null)archive else CasinoSession(archive,craps,profile)
        val bytes=ByteArrayOutputStream().also{ObjectOutputStream(it).use{out->out.writeObject(saved)}}.toByteArray()
        latest = writer.submit {
            try {
                val out=target.startWrite()
                try { out.write(bytes); target.finishWrite(out) }
                catch(e:IOException){ target.failWrite(out); throw e }
            } catch (e:IOException) {
                android.util.Log.e("CasinoStore","Unable to save session. Previous atomic save retained.",e)
            }
        }
    }
}
