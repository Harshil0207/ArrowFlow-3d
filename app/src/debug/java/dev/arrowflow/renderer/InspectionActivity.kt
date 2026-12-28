package dev.arrowflow.renderer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import dev.arrowflow.data.Campaign
import dev.arrowflow.domain.GameBoard
import dev.arrowflow.domain.Piece
import dev.arrowflow.domain.*
import dev.arrowflow.feature.Board
import dev.arrowflow.feature.LoadedBoard
import dev.arrowflow.core.FlowTheme
import dev.arrowflow.core.enableLightBars
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import dev.arrowflow.data.SampleLevels
import dev.arrowflow.domain.ArrowState

/** ADB-only inspection entry. Does not open or update the player's session. */
class InspectionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = intent.getIntExtra("level",2)
        if(intent.hasExtra("ink")) {
            enableLightBars()
            val number=intent.getIntExtra("ink",101)
            val shape=Piece.entries.firstOrNull { it.name==intent.getStringExtra("piece") } ?: Piece.Classic
            setContent {
                val puzzle by produceState<LoadedBoard?>(null,number) {
                    value=withContext(Dispatchers.Default) { Campaign().find(number)?.let(::LoadedBoard) }
                }
                FlowTheme {
                    puzzle?.let {
                        Board(it,Wallet(piece=shape),{_,_->},{},{},{finish()},{_,_->},null,null)
                    }
                }
            }
            return
        }
        if(intent.hasExtra("stress")) {
            val number=intent.getIntExtra("stress",101)
            val shape=Piece.entries.firstOrNull { it.name==intent.getStringExtra("piece") } ?: Piece.Classic
            val quality=dev.arrowflow.domain.GraphicsQuality.entries.firstOrNull {
                it.name==intent.getStringExtra("quality")
            } ?: dev.arrowflow.domain.GraphicsQuality.Auto
            setContent {
                val meter=remember { FrameMeter() }
                val board by produceState<GameBoard?>(null,number) {
                    value=withContext(Dispatchers.Default) { Campaign().load(number)?.board }
                }
                CompositionLocalProvider(LocalMeter provides meter,LocalQuality provides quality) {
                    board?.let { BoardViewport(it,Modifier.fillMaxSize(),piece=shape) }
                }
            }
            return
        }
        if (intent.hasExtra("campaign") || intent.hasExtra("seed") || intent.hasExtra("dailySlot")) {
            val seed=if (intent.hasExtra("seed")) intent.getLongExtra("seed",0L) else null
            val slot=intent.getIntExtra("dailySlot",0)
            val day=intent.getLongExtra("day",java.time.LocalDate.now(java.time.ZoneOffset.UTC).toEpochDay())
            setContent { FlowTheme { CampaignInspector(intent.getIntExtra("campaign",1),seed,slot,day) } }
            return
        }
        val source = requireNotNull(SampleLevels.load(layout) ?: SampleLevels.load(2)).board
        val board = if (intent.getBooleanExtra("states",false)) source.copy(
            arrows = source.arrows.map {
                when (it.id) {
                    1 -> it.copy(state = ArrowState.MOVING)
                    3 -> it.copy(state = ArrowState.REMOVED)
                    else -> it
                }
            }) else source
        setContent {
            val meter = remember { if (intent.getBooleanExtra("benchmark",false)) FrameMeter() else null }
            val quality=dev.arrowflow.domain.GraphicsQuality.entries.firstOrNull {
                it.name == intent.getStringExtra("quality")
            } ?: dev.arrowflow.domain.GraphicsQuality.Auto
            CompositionLocalProvider(LocalMeter provides meter, LocalQuality provides quality) {
                BoardViewport(board,Modifier.fillMaxSize(),intent.getIntExtra("selected",-1))
            }
        }
    }
}
