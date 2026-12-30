package dev.arrowflow.feature

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import dev.arrowflow.core.*
import dev.arrowflow.domain.LevelDefinition
import dev.arrowflow.domain.Mode
import dev.arrowflow.domain.stats
import dev.arrowflow.domain.timeLimit
import dev.arrowflow.domain.clockText
import dev.arrowflow.domain.Item
import dev.arrowflow.domain.Record
import dev.arrowflow.domain.Wallet
import dev.arrowflow.domain.LEVEL_LIVES
import dev.arrowflow.domain.Attempt
import dev.arrowflow.domain.ClearedPath
import dev.arrowflow.domain.Piece
import dev.arrowflow.input.LineMap
import dev.arrowflow.engine.FreePaths
import dev.arrowflow.engine.Special
import dev.arrowflow.engine.reverseExit
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.font.FontWeight
import dev.arrowflow.renderer.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LoadedBoard(val definition: LevelDefinition,val layoutVersion:Int=if(definition.id.startsWith("daily-")) 6 else dev.arrowflow.domain.campaignLayout(definition.level.number),val mode:Mode?=null,advanced:Boolean=false) {
    val session = dev.arrowflow.engine.PuzzleSession(definition.level,advanced)
    val initialMoves = session.availableMoves().toSet()
}

class GameModel(loaded:LoadedBoard, private val saved:SavedStateHandle, wallet:Wallet=Wallet()) : ViewModel() {
    val level=loaded.definition.level
    private val puzzle=loaded.definition.id
    val layoutVersion=loaded.layoutVersion
    val initialMoves=loaded.initialMoves
    val mode=loaded.mode
    private val limit=timeLimit(level.board.arrows.size)
    var elapsed by mutableLongStateOf(0)
        private set
    private var bonus by mutableLongStateOf(0)
    private var chain=0
    val timeLeft get()=(limit+bonus-elapsed).coerceAtLeast(0)
    fun tick(ms:Long) {
        if(mode!=Mode.Sprint || !resumed || frame.paused || frame.lives==0 || frame.remaining==0 || ms<=0) return
        val old=elapsed
        elapsed+=ms
        if(timeLeft==0L) update { timeout() }
        else if(old/2000!=elapsed/2000) checkpoint(null)
    }
    var events:Feedback?=null
    var progression:(Cue?,Attempt)->Unit={_,_->}
    var result=Record(0,0,0)
        private set
    private var halfwaySeen=false
    var halfwayPopup by mutableStateOf(false)
        private set
    fun dismissHalfway() { halfwayPopup=false }
    private var mutation:Cue?=null
    private val game=PlayController(level,LEVEL_LIVES,loaded.session) { cue ->
        when(cue) {
            Cue.PRESS,Cue.ESCAPE,Cue.CLEARED -> Unit
            else -> mutation=cue
        }
        events?.emit(cue)
    }
    init {
        game.mode=mode
        val stats=mode?.let { wallet.stats(it) }
        if(mode==Mode.Survival) game.restore(intArrayOf(),stats!!.hearts,false)
        val restored=saved.get<String>("attempt")?.let { runCatching { Attempt.decode(it) }.getOrNull() }
            ?: if(mode==null) wallet.attempt else stats?.attempt
        if(restored!=null && restored.puzzle==puzzle && restored.layoutVersion==layoutVersion &&
            game.restore(restored.history.map { it.id }.toIntArray(),restored.lives,restored.paused,restored.hint,restored.erased,restored.shield && wallet.shields>0)) {
            elapsed=restored.elapsed
            bonus=restored.bonus
            chain=restored.chain
            result=restored.result
            halfwaySeen=restored.halfwaySeen || restored.history.size*2>=level.board.arrows.size
        }
    }
    var frame by mutableStateOf(game.frame)
        private set
    var resumed by mutableStateOf(false)
        private set
    fun active(value:Boolean) {
        if(!value && resumed && mode==Mode.Sprint && frame.remaining>0) checkpoint(null)
        resumed=value
        update { lifecycle(value) }
    }
    private fun checkpoint(cue:Cue?) {
        val state=frame
        val attempt=Attempt(puzzle,result,state.removed.map { ClearedPath(it,Piece.Classic) },
            state.hint.takeUnless { state.tutorial },state.paused,Piece.Classic,layoutVersion,halfwaySeen,state.lives,game.erased,elapsed,bonus,chain,state.shielding,state.specials!=null)
        saved["attempt"]=attempt.encode()
        progression(cue,attempt)
    }
    fun update(change:PlayController.()->Unit) {
        val before=frame
        mutation=null
        game.change()
        val next=game.frame
        val cue=mutation
        if(next.paused || next.lives==0 || next.remaining==0 || cue==Cue.UNDO) dismissHalfway()
        if(cue==Cue.COMMITTED && mode==Mode.Sprint && !before.autoFinishing) {
            chain++
            if(chain%5==0) bonus+=3000
        }
        if(cue==Cue.INVALID || cue==Cue.UNDO || cue==Cue.RESTART) chain=0
        when(cue) {
            Cue.COMMITTED,Cue.ERASE -> if(!halfwaySeen && next.remaining>0 && next.removed.size>=next.remaining) {
                halfwaySeen=true
                halfwayPopup=true
            }
            Cue.INVALID,Cue.SHIELD -> result=result.copy(mistakes=result.mistakes+1)
            Cue.HINT -> result=result.copy(hints=result.hints+1)
            Cue.UNDO -> {
                result=result.copy(undos=result.undos+1)
            }
            Cue.RESTART -> {
                elapsed=0
                bonus=0
                halfwaySeen=false
                dismissHalfway()
                result=Record(0,0,0)
            }
            else -> Unit
        }
        if(cue==Cue.ERASE) result=result.copy(hints=result.hints+1)
        frame=next
        if(cue!=null || before.paused!=next.paused ||
            (before.hint!=null && !before.tutorial && next.hint==null)) checkpoint(cue)
    }
}

@Composable fun Board(loaded: LoadedBoard, wallet: Wallet, event: (Cue?,Attempt)->Unit,
                      played: (Long)->Unit, settings: () -> Unit, back: () -> Unit,
                      complete: (Int,Record)->Unit, best: Record?, next: (() -> Unit)?,buy:((Item)->Unit)?=null,newRun:()->Unit={}) {
    val definition=loaded.definition
    val level=if(loaded.mode==Mode.Survival) definition.id.substringAfterLast("-").toInt() else definition.level.number
    val festival=definition.id.startsWith("event-")
    val goal=if(festival || definition.id.startsWith("daily-")) dev.arrowflow.domain.challenges[level-101] else null

    var guides by rememberSaveable(level) { mutableStateOf(false) }
    val mode=loaded.mode
    val stats=mode?.let { wallet.stats(it) }
    val classic=mode==null && goal==null
    var boosters by remember { mutableStateOf(false) }
    val label=if(festival) definition.title else if (goal!=null) "Daily ${goal.slot}" else "Level $level"
    val milestone=goal==null && (definition.level.number%10==0 && loaded.layoutVersion>=3 || loaded.layoutVersion==8)


    val model = viewModel<GameModel>(key="board-${definition.id}", factory=viewModelFactory {
        initializer { GameModel(loaded,createSavedStateHandle(),wallet) }
    })
    SideEffect { model.progression=event }
    val chosen=Piece.Classic
    var awardStart by rememberSaveable { mutableIntStateOf(wallet.ledger.size) }
    val currentWallet by rememberUpdatedState(wallet)
    val view = LocalView.current
    val feedback=LocalFeedback.current
    val reduced=LocalEffects.current.reduced
    LifecycleResumeEffect(model,view) {
        model.active(true)
        model.events = Feedback { cue ->
            if (cue == Cue.RESTART) awardStart = currentWallet.ledger.size
            feedback(view,cue)
        }
        onPauseOrDispose {
            model.events=null
            model.active(false)
        }
    }
    val state by remember(model) { derivedStateOf { model.frame.copy(fraction=0f) } }
    val action=state.action
    val ticking=mode==Mode.Sprint && model.resumed && !state.paused && state.lives>0 && state.remaining>0
    LaunchedEffect(model,ticking) {
        if(ticking) {
            var last=android.os.SystemClock.elapsedRealtime()
            while(true) {
                kotlinx.coroutines.delay(100)
                val now=android.os.SystemClock.elapsedRealtime()
                model.tick(now-last)
                last=now
            }
        }
    }
    LaunchedEffect(model,state.autoFinishing,action,model.resumed) {
        if(state.autoFinishing && action==null && model.resumed) model.update { finishStep() }
    }
    LaunchedEffect(action,model.resumed,state.paused,reduced) {
        if (action==null || !model.resumed || state.paused) return@LaunchedEffect
        if (reduced || kotlin.coroutines.coroutineContext[MotionDurationScale]?.scaleFactor == 0f) {
            model.update { advance(action,action.duration) }
            return@LaunchedEffect
        }
        var previous=withFrameNanos { it }
        while (model.frame.action===action && model.frame.fraction<1f) {
            val time=withFrameNanos { it }
            model.update { advance(action,(time-previous).coerceAtMost(80_000_000L)) }
            previous=time
        }
    }
    val done=state.remaining==0
    val achieved=goal?.met(model.result) ?: true
    LaunchedEffect(model,done) { if (done && achieved) complete(level,model.result) }
    TrackPlaytime(model.resumed && !state.paused && !done && state.lives>0, played)
    val lost=state.lives==0 && action==null
    BackHandler(enabled=!state.paused && !lost && !done) { model.update { pause(true) } }
    val palette=MaterialTheme.colorScheme
    val heading = @Composable {
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            Text(label,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold,color=Color.Black)
            if(mode!=null) Text(mode.title,style=MaterialTheme.typography.labelMedium,color=palette.primary)
            else if(milestone) Text(definition.title,color=palette.primary,style=MaterialTheme.typography.labelMedium)
        }
    }
    val hearts = @Composable { if(mode==Mode.Zen) Text("∞ Lives",color=Color(0xff007467),fontWeight=FontWeight.Bold) else Hearts(state.lives) }
    val count = @Composable {
        Surface(shape=androidx.compose.foundation.shape.RoundedCornerShape(11.dp),
            color=Color(0xffeff2f7),contentColor=Color(0xff505c72)) {
            Row(Modifier.padding(horizontal=13.dp,vertical=7.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Text("➤",Modifier.graphicsLayer { rotationZ=-45f }.clearAndSetSemantics {},fontSize=17.sp)
                Text("${state.remaining}",Modifier.clearAndSetSemantics {
                    text=androidx.compose.ui.text.AnnotatedString("${state.remaining} left")
                },style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
            }
        }
    }
    val difficulty = @Composable {
        Surface(shape=Panel,color=palette.surfaceVariant) {
            Text(definition.level.difficulty.name.lowercase().replaceFirstChar { it.uppercase() },
                Modifier.padding(horizontal=11.dp,vertical=5.dp),style=MaterialTheme.typography.labelMedium)
        }
    }
    val camera=remember(model) { BoardCamera() }
    LaunchedEffect(model.halfwayPopup) {
        if(model.halfwayPopup) {
            kotlinx.coroutines.delay(1750)
            model.dismissHalfway()
        }
    }
    val progress = @Composable {
        FlowRow(Modifier.fillMaxWidth(),itemVerticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.weight(1f).widthIn(min=80.dp)) { ClearProgress(state.progress,stats?.combo ?: wallet.run) }
            if(mode==Mode.Sprint) Text(clockText(model.timeLeft),color=if(model.timeLeft<=10000)Color.Red else palette.primary,
                fontWeight=FontWeight.Bold,modifier=Modifier.padding(5.dp))
            if(classic && buy!=null) {
                TextButton(onClick={
                    if(state.erasing) model.update { toggleEraser() } else boosters=true
                },enabled=!state.locked && !state.autoFinishing) {
                    val shieldLabel: @Composable (Boolean)->Unit = { armed ->
                        Text(if(state.erasing) "Cancel eraser" else if(armed)"Shield on" else "Boosters")
                    }
                    if(reduced) shieldLabel(state.shielding)
                    else androidx.compose.animation.AnimatedContent(state.shielding,label="Shield") { shieldLabel(it) }
                }
            }
        }
    }
    val controls = @Composable {
        if(!state.erasing && (state.autoFinishing || state.canFinish)) {
            Button(onClick={ model.update { if(frame.autoFinishing) stopFinish() else finishStep() } },
                contentPadding=PaddingValues(horizontal=10.dp),modifier=Modifier.heightIn(min=48.dp)) {
                Text(if(state.autoFinishing) "Stop" else "Finish",fontWeight=FontWeight.Bold)
            }
        }
        RoundControl("Hint",model.resumed && !state.locked && !state.erasing && state.hint==null && (wallet.hints>0 || classic && buy!=null),wallet.hints) {
            if(wallet.hints>0) model.update { hint() } else boosters=true
        }
        if(state.removed.isNotEmpty() || level>=9) RoundControl("Undo",state.removed.isNotEmpty() && !state.locked) { model.update { undo() } }
        if(level>=7) RoundControl("Ruler",selected=guides) { guides=!guides }
    }
    val layer=remember(model) { FlightLayer() }
    val playback=remember(model,model.resumed) { Playback { token -> model.update { presented(token) } } }
    Box(Modifier.fillMaxSize()) {
    Surface(color=Color.White,contentColor=Color(0xff10182e)) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal=10.dp,vertical=4.dp)) {
            if(maxWidth>maxHeight && maxWidth>460.dp) {
                Row(Modifier.fillMaxSize(),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.widthIn(max=116.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement=Arrangement.spacedBy(12.dp),
                        horizontalAlignment=Alignment.CenterHorizontally) {
                        Tool("‹",if(mode!=null)"Back to modes" else "Back to levels",back)
                        heading()
                        hearts()
                        count()
                        progress()
                        difficulty()
                        ZoomButtons(camera)
                    }
                    Box(Modifier.weight(1f).fillMaxHeight()) { GameSurface(model,chosen,goal?.objective,layer,playback,guides,camera) }
                    Column(Modifier.width(76.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement=Arrangement.spacedBy(14.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        Tool("⚙︎","Settings",settings)
                        Tool("Ⅱ","Pause") { model.update { pause(true) } }
                        controls()
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
                    Column(Modifier.widthIn(max=640.dp).fillMaxWidth()) {
                        Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                            Box(Modifier.align(Alignment.CenterStart)) { Tool("‹",if(mode!=null)"Back to modes" else "Back to levels",back) }
                            heading()
                            Row(Modifier.align(Alignment.CenterEnd)) {
                                Tool("Ⅱ","Pause") { model.update { pause(true) } }
                                Tool("⚙︎","Settings",settings)
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal=7.dp,vertical=5.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { count() }
                            hearts()
                            Box(Modifier.weight(1f),contentAlignment=Alignment.CenterEnd) { ZoomButtons(camera) }
                        }
                        progress()
                    }
                    Box(Modifier.weight(1f).widthIn(max=880.dp).fillMaxWidth()) { GameSurface(model,chosen,goal?.objective,layer,playback,guides,camera) }
                    Row(Modifier.padding(top=8.dp,bottom=14.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(if(state.autoFinishing || state.canFinish) 4.dp else 26.dp)) { controls() }
                }
            }
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible=model.halfwayPopup && model.resumed,
        modifier=Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top=165.dp),
        enter=if(reduced) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.fadeIn()+androidx.compose.animation.scaleIn(initialScale=.88f),
        exit=if(reduced) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.fadeOut()
    ) {
        Surface(shape=androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            color=Color(0xff164fba),contentColor=Color.White,shadowElevation=4.dp) {
            Text("Halfway there!", Modifier.padding(horizontal=22.dp,vertical=10.dp).semantics {
                liveRegion=LiveRegionMode.Polite
            },style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
        }
    }
    FlightOverlay(layer,Modifier.matchParentSize(),playback) { model.frame }
    }
    if(boosters && buy!=null && !done && !lost) {
        AlertDialog(onDismissRequest={ boosters=false },title={ Text("Boosters · ${wallet.balance} coins") },text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("Erasers count as hints. A shield saves a heart, but a blocked move still counts as an error.")
                if(wallet.hints==0) {
                    Offer(Item.Hint,wallet,buy)
                    VideoOffer(wallet,dev.arrowflow.domain.AdBonus.Hint)
                }
                if(wallet.erasers>0) Button({
                    model.update { toggleEraser() }
                    boosters=false
                },Modifier.fillMaxWidth()) { Text("Use eraser · ${wallet.erasers}") }
                else Offer(Item.Eraser,wallet,buy)
                if(wallet.shields>0) OutlinedButton({
                    model.update { toggleShield() }
                    boosters=false
                },Modifier.fillMaxWidth()) { Text(if(state.shielding)"Turn shield off" else "Arm shield · ${wallet.shields}") }
                else Offer(Item.Shield,wallet,buy)
            }
        },confirmButton={ TextButton({boosters=false}) { Text("Close") } })
    }
    if (state.paused && !done && !lost) {
        PauseCard(label,definition.title,definition.level.difficulty.name.lowercase().replaceFirstChar { it.uppercase() },
            goal?.objective,best?.let { "Best · ${it.summary()}" },
            { model.update { pause(false) } },{ model.update { restart() } },back,mode!=null)
    } else if(done && mode!=null) {
        AlertDialog(onDismissRequest=back,title={Text("${mode.title} · Level $level cleared")},text={
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(model.result.summary())
                if(mode==Mode.Survival) Text("Hearts remaining · ${state.lives}    Best run · ${stats?.bestRun}")
                if(mode==Mode.Sprint) {
                    Text("Time ${clockText(model.elapsed)} · Best ${clockText(stats?.times?.get(level) ?: model.elapsed)}")
                    if(wallet.ledger.drop(awardStart).any { it.key=="Fast clear $level" }) Text("+15 coins")
                }
            }
        },confirmButton={ Button({next?.invoke()},enabled=stats?.stage==level+1) {Text("Next level")} },
            dismissButton={Row {
                if(mode==Mode.Sprint) TextButton({ model.update { restart() } },enabled=stats?.stage==level+1) { Text("Replay") }
                TextButton(back){Text("Modes")}
            }})
    } else if (done && achieved) {
        VictoryCard(label,definition.title,definition.level.difficulty.name.lowercase().replaceFirstChar { it.uppercase() },
            goal?.objective,model.result,best,wallet.ledger.drop(awardStart).filter { it.coins>=0 },next,
            replay={ model.update { restart() } },leave=back)
    } else if (done || lost) {
        val title=when { done->"Try again";mode==Mode.Survival->"Run over"; mode==Mode.Sprint && model.timeLeft==0L->"Time is up";else->"Out of lives" }
        AlertDialog(onDismissRequest=back,
            containerColor=palette.surface,
            title={ Text(title,style=MaterialTheme.typography.titleLarge) },
            text={
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text("${definition.title} · ${definition.level.difficulty.name.lowercase().replaceFirstChar { it.uppercase() }}")
                    if(done && !achieved) {
                        Text("Board cleared. Try again to meet the goal and earn the reward.")
                        Text(model.result.summary())
                    }
                    if(goal!=null) Text(goal.objective)
                    if(lost && mode==Mode.Survival) Text("${level-1} puzzles cleared · Best run ${stats?.bestRun}")
                    else if(lost) Text("Retry this puzzle with three fresh lives.")
                    if(lost && classic && buy!=null) {
                        VideoOffer(wallet,dev.arrowflow.domain.AdBonus.Revive) { model.update { revive() } }
                        if(wallet.revives>0) OutlinedButton({ model.update { revive() } }) {Text("Revive · ${wallet.revives} owned")}
                        else Offer(Item.Revive,wallet,buy)
                    }
                    if (best!=null) Text("Best · "+best.summary(),style=MaterialTheme.typography.bodySmall)
                }
            }, confirmButton={
                if (done && next!=null) Button(next,enabled=best!=null) { Text("Next level") }
                else if(mode==Mode.Survival) Button(newRun,enabled=stats?.hearts==0) { Text("New run") }
                else Button({ model.update { restart() } }) {
                    Text(if(lost) "Retry" else "Play again")
                }
            }, dismissButton={
                Row {
                    TextButton(back) { Text(if(mode!=null)"Modes" else if(goal==null) "Levels" else "Challenges") }
                    if (done && next!=null) TextButton({ model.update { restart() } }) { Text("Replay") }
                }
            })
    }
}

private class BoardCamera {
    var map by mutableStateOf<LineMap?>(null)
    var zoom by mutableFloatStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)
    fun adjust(factor:Float,shift:Offset=Offset.Zero,center:Offset=Offset.Unspecified) {
        val target=map ?: return
        val next=(zoom*factor).coerceIn(.65f,target.maxZoom)
        val half=Offset(target.width*.5f,target.height*.5f)
        val focus=if(center==Offset.Unspecified) Offset.Zero else center-half
        val limit=half*(next-1f).coerceAtLeast(0f)
        val moved=focus+(pan-focus)*(next/zoom)+shift
        pan=Offset(moved.x.coerceIn(-limit.x,limit.x),moved.y.coerceIn(-limit.y,limit.y))
        zoom=next
    }
}

@Composable private fun ZoomButtons(camera:BoardCamera) {
    Row {
        for(inward in listOf(false,true)) {
            val label=if(inward) "Zoom in" else "Zoom out"
            IconButton(onClick={ camera.adjust(if(inward) 1.25f else .8f) },
                enabled=camera.map!=null && if(inward) camera.zoom<camera.map!!.maxZoom else camera.zoom>.65f,
                modifier=Modifier.semantics { contentDescription=label }) {
                Text(if(inward) "+" else "−",Modifier.clearAndSetSemantics {},fontSize=25.sp,
                    color=MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable private fun GameSurface(model: GameModel,piece:Piece,objective:String?,layer:FlightLayer,playback:Playback,guides:Boolean,camera:BoardCamera) {
    val board by key(model,piece) {
        produceState<dev.arrowflow.domain.GameBoard?>(null) {
            value=withContext(Dispatchers.Default) {
                if(model.frame.specials!=null) model.level.board
                else if(model.layoutVersion>=3 && objective==null) FreePaths.campaign(model.level)
                else FreePaths.design(model.level,piece)
            }
        }
    }
    val drawing=board ?: return
    val state by remember(model) { derivedStateOf { model.frame.copy(fraction=0f) } }
    val zoom=camera.zoom
    val pan=camera.pan
    val rules=state.specials
    val kinds=rules?.marked?.values?.distinct().orEmpty()
    var intro by rememberSaveable(model.level.number) { mutableStateOf(
        state.removed.isEmpty() && (kinds.any { it.start==model.level.number } || model.level.number==100)) }
    if(intro && rules!=null) AlertDialog(onDismissRequest={intro=false},
        title={Text(if(kinds.size>1) "Master puzzle" else "New arrow")},
        text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            kinds.forEach { kind ->
                val instant=LocalEffects.current.reduced
                androidx.compose.animation.AnimatedVisibility(visibleState=remember(instant) {
                    androidx.compose.animation.core.MutableTransitionState(instant).apply { targetState=true }
                }) { Text(kind.tip,color=Color(kind.tint),fontWeight=FontWeight.SemiBold) }
            }
        }},confirmButton={TextButton({intro=false}) {Text("Play")}})
    val instruction=when {
        state.erasing -> "Tap an arrow to erase it"
        state.action?.blocker!=null -> "Blocked by arrow ${state.action?.blocker}"
        state.hint!=null -> {
            val arrow=drawing.arrows.first { it.id==state.hint }.let { if(it.id in state.flipped) it.reverseExit() else it }
            "Blue arrow · ${arrow.direction.name.lowercase()}"
        }
        rules!=null -> rules.marked.entries.firstOrNull { it.key !in state.removed && (it.value!=Special.Key && it.value!=Special.Ice || rules.gates[it.key]?.any { p->p !in state.removed }==true) }?.value?.tip
        else -> objective
    }
    BoxWithConstraints(Modifier.fillMaxSize(),contentAlignment=Alignment.Center) {
        val guide=if(objective!=null || rules!=null) 44.dp else 18.dp
        if(instruction!=null) Text(instruction,Modifier.align(Alignment.TopCenter).semantics {
            liveRegion=LiveRegionMode.Polite
        },style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.primary)
        BoxWithConstraints(Modifier.fillMaxSize().padding(top=guide,bottom=12.dp).clipToBounds()) {
        val width=constraints.maxWidth
        val height=constraints.maxHeight
        if(width<=0 || height<=0) return@BoxWithConstraints
        val density=LocalDensity.current.density
        val target=remember(drawing,width,height,density,piece,model) {
            LineMap(drawing,width,height,density,piece,masked=objective==null && ((model.layoutVersion>=3 && model.level.number%10==0) || (model.layoutVersion>=4 && model.level.number==8)),heartGrid=model.level.number==8 &&
                piece==Piece.Classic && drawing.width==25 && drawing.height==25,
                silhouette=if(model.layoutVersion==8) dev.arrowflow.engine.Woven.mask(model.level.number) else null)
        }
        val transform=rememberTransformableState { center:Offset,factor:Float,shift:Offset,_:Float ->
            camera.adjust(factor,shift,center)
        }
        SideEffect {
            camera.map=target
            layer.zoom=zoom
            layer.shift=pan+Offset(width*(1-zoom)/2,height*(1-zoom)/2)
        }
        Box(Modifier.matchParentSize().onGloballyPositioned { layer.origin=it.positionInRoot() }
            .transformable(transform,enabled=state.action==null)) {
        Box(Modifier.matchParentSize().graphicsLayer {
            scaleX=zoom;scaleY=zoom;translationX=pan.x;translationY=pan.y
        }) {
        InkBoard(target,Modifier.matchParentSize(),playback,layer,guides) { model.frame }
        val board=drawing
        // Android exposes 32 custom action IDs per accessibility node. Keep
        // stable spatial groups as pieces leave so focus doesn't jump to new IDs.
        val groups=remember(board) { board.arrows.chunked(24) }
        fun actions(arrows:List<dev.arrowflow.domain.Arrow>) =
            if(state.locked) emptyList() else arrows.filterNot { it.id in state.removed }.map { a ->
                val prefix=if(a.id==state.hint) "Suggested arrow" else "Arrow"
                CustomAccessibilityAction("$prefix ${a.id}, ${rules?.marked?.get(a.id)?.name.orEmpty()} ${(if(a.id in state.flipped) a.reverseExit() else a).direction.name.lowercase()}") {
                    model.update { if(press(a.id)) release(a.id) }
                    true
                }
            }
        Box(Modifier.matchParentSize().pointerInput(target,model.resumed,state.paused) {
            awaitEachGesture {
                val down=awaitFirstDown(requireUnconsumed=false)
                val position=down.position
                val id=target.hit(position.x,position.y,model.frame.removed)?.id ?: return@awaitEachGesture
                var accepted=false
                model.update { accepted=press(id) }
                if (!accepted) return@awaitEachGesture

                try {
                    while (true) {
                        val point=awaitPointerEvent().changes.singleOrNull() ?: break
                        if (point.id!=down.id || point.isConsumed ||
                            (point.position-position).getDistance()>viewConfiguration.touchSlop) break

                        if (!point.pressed) {
                            val hit=target.hit(point.position.x,point.position.y,model.frame.removed)
                            val tail=hit?.takeIf { rules?.marked?.get(it.id)==Special.Double }?.let {
                                fun distance(c:dev.arrowflow.domain.Cell)=
                                    (point.position-Offset(target.x(c),target.y(c))).getDistanceSquared()
                                distance(it.path.first())<distance(it.path.last())
                            }
                            model.update { release(hit?.id,tail) }
                            break
                        }
                    }
                } finally { model.update { cancelPress() } }
            }
        }.semantics {
            contentDescription="Puzzle board"
            stateDescription="${(zoom*100+.5f).toInt()}% zoom"
            if(groups.size==1) customActions=actions(groups.single())
        }) {
            if(groups.size>1) Column(Modifier.fillMaxSize()) {
                for(group in groups) {
                    val availableActions=actions(group)
                    Box(Modifier.fillMaxWidth().weight(group.size.toFloat()).semantics {
                        if(availableActions.isNotEmpty()) {
                            contentDescription="Arrows ${group.first().id} to ${group.last().id}"
                            customActions=availableActions
                        }
                    })
                }
            }
        }
        }
        }
        }
    }
}
