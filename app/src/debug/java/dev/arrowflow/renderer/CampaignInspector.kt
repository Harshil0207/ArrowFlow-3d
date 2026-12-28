package dev.arrowflow.renderer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.arrowflow.data.Campaign
import dev.arrowflow.domain.*
import dev.arrowflow.engine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun CampaignInspector(number: Int, seed: Long?, slot:Int, day:Long) {
    val checked by produceState<Result<Pair<LevelDefinition,Evaluation>>?>(null,number,seed,slot,day) {
        value=withContext(Dispatchers.Default) {
            runCatching {
                val definition=if(slot!=0) DailyPuzzle.create(day,slot)
                    else if (seed==null) requireNotNull(Campaign().find(number)) { "Choose a positive level" }
                    else requireNotNull(SeededGenerator.generate(GenerationSpec(seed))) { "Search exhausted" }
                definition to LevelAnalysis.verify(definition)
            }
        }
    }
    Surface {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(12.dp)) {
            val result=checked
            if (result==null) Text("Validating…")
            else if (result.isFailure) Text("Rejected · ${result.exceptionOrNull()?.message}")
            else {
                val (d,e)=result.getOrThrow()
                var step by remember(d) { mutableIntStateOf(0) }
                val r=e.rating
                Text("${d.id} · ${d.title}",style=MaterialTheme.typography.titleLarge)
                Text("${d.level.difficulty} · score ${r.score.toInt()} (${r.estimated}) · depth ${r.depth} · ${r.edges} edges")
                val id=d.solution[step]
                val target=when {
                    slot!=0 -> DifficultyTarget.daily(challenges[slot-1])
                    seed==null -> DifficultyTarget.campaign(number)
                    else -> null
                }
                Text("Solver verified · ${r.count} arrows · ${r.choices} opening moves")
                Text("Utilisation ${(r.utilisation*100).toInt()}% · ${r.length} steps · ${r.turns} bends")
                if(target!=null) Text("Target · ${target.count} arrows · depth ${target.depth} · ${target.starts} openings")
                if(seed!=null) BoardViewport(d.level.board,Modifier.fillMaxWidth().height(340.dp),id)
                else BoxWithConstraints(Modifier.fillMaxWidth().height(340.dp)) {
                    val density=androidx.compose.ui.platform.LocalDensity.current.density
                    val map=remember(d,constraints,density) {
                        dev.arrowflow.input.LineMap(d.level.board,constraints.maxWidth,constraints.maxHeight,density,masked=slot==0 && number%10==0)
                    }
                    val frame=remember(d,step) {
                        dev.arrowflow.feature.PlayFrame(d.solution.take(step).toSet(),emptySet(),3,
                            null,id,null,0f,false,false,d.solution.size-step)
                    }
                    InkBoard(map,Modifier.matchParentSize()) { frame }
                }
                Row {
                    TextButton({ step-- },enabled=step>0) { Text("Previous") }
                    TextButton({ step++ },enabled=step<d.solution.lastIndex) { Text("Next") }
                }
                Text("Step ${step+1} · arrow $id · initially needs ${e.graph.blockers[id]}")
                Text("Solution  "+d.solution.joinToString(" → "))
                Text("Arrow → initial blockers",style=MaterialTheme.typography.titleMedium)
                for ((a,b) in e.graph.blockers) Text("$a → "+b.joinToString().ifEmpty { "free" })
            }
        }
    }
}
