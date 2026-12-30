package dev.arrowflow.app

import android.os.Bundle
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.luminance
import androidx.core.view.WindowCompat
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dev.arrowflow.core.enableLightBars
import androidx.activity.viewModels
import androidx.compose.runtime.*
import androidx.lifecycle.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.*
import dev.arrowflow.domain.*
import dev.arrowflow.core.*
import dev.arrowflow.feature.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.IOException

class FlowModel(private val prefs: Preferences, private val store: ProgressionRepository,
                checkpoint: ProgressRepository?) : ViewModel() {
    val errors = MutableStateFlow<String?>(null)
    private fun report(error: Throwable) {
        Log.e("ArrowFlow", "Local storage unavailable", error)
        errors.value = "Local storage unavailable. Changes may not be saved."
    }
    val levels: LevelRepository = dev.arrowflow.data.Campaign()
    val introSeen = MutableStateFlow<Boolean?>(null)
    init {
        viewModelScope.launch {
            introSeen.value = try { prefs.introSeen.first() } catch (e: IOException) {
                report(e)
                true
            }
        }
    }
    fun finishIntro() {
        viewModelScope.launch {
            try { prefs.finishIntro() } catch (e: IOException) { report(e) }
            introSeen.value = true
        }
    }
    private fun <T> Flow<T>.withStorageRetry() = retryWhen { error, attempt ->
        if (error !is IOException) return@retryWhen false
        if (attempt == 0L) report(error)
        kotlinx.coroutines.delay(2000)
        true
    }
    val player = store.progress.withStorageRetry()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    init {
        // Room is an optional projection. Only DataStore can grant progress.
        if (checkpoint != null) viewModelScope.launch {
            store.progress.withStorageRetry().map { it.unlocked }.distinctUntilChanged().collect {
                try { checkpoint.save(PlayerProgress(it)) }
                catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Log.w("ArrowFlow","Could not refresh level checkpoint",e)
                }
            }
        }
    }
    val wallet = store.rewards.withStorageRetry().stateIn(viewModelScope,SharingStarted.Eagerly,null)

    fun change(operation: (Wallet)->Wallet) {
        viewModelScope.launch {
            try { store.update(operation) } catch (e: IOException) { report(e) }
        }
    }
    fun event(cue:Cue?, attempt:Attempt) {
        val day=today()
        // Commit the attempt and any associated wallet mutation in the same edit.
        change { before ->
            val after=when(cue) {
                Cue.INVALID -> before.invalid()
                Cue.COMMITTED -> before.success(day)
                Cue.ERASE -> if(before.erasers>0) before.copy(erasers=before.erasers-1,run=0) else return@change before
                Cue.SHIELD -> if(before.shields>0) before.invalid().copy(shields=before.shields-1) else return@change before
                Cue.REVIVE -> if(before.revives>0) before.copy(revives=before.revives-1) else return@change before
                Cue.HINT -> before.spendHint()
                Cue.UNDO,Cue.RESTART -> before.copy(run=0)
                else -> before
            }
            if(attempt.puzzle.startsWith("event-")) after.saveEvent(attempt,day) else after.copy(attempt=attempt)
        }
    }
    fun complete(number: Int, result: dev.arrowflow.domain.Record, daily: Long?) {
        viewModelScope.launch {
            try { store.finish(number,result,daily ?: today(),daily != null) } catch (e: IOException) { report(e) }
        }
    }
    val effects=prefs.effects.withStorageRetry().stateIn(viewModelScope,SharingStarted.Eagerly,Effects(false,false,true))
    fun effects(value:Effects) {
        viewModelScope.launch {
            try { prefs.effects(value) } catch (e:IOException) { report(e) }
        }
    }
    val graphics = prefs.graphics.withStorageRetry().stateIn(viewModelScope,SharingStarted.Eagerly,GraphicsQuality.Auto)
    fun graphics(value: GraphicsQuality) {
        viewModelScope.launch {
            try { prefs.graphics(value) } catch (e: IOException) { report(e) }
        }
    }
}

class MainActivity : ComponentActivity() {
    private val model by viewModels<FlowModel> {
        val app = application as FlowApp
        viewModelFactory { initializer { FlowModel(app.preferences, dev.arrowflow.data.CampaignStore(app), app.repository) } }
    }

    private val videos by lazy {
        RewardVideos(this) { bonus,id ->
            val day=today()
            model.change { it.earnVideo(bonus,id,day) }
        }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableLightBars()
        // Keep the vector in place until the matching Compose frame is ready.
        if (android.os.Build.VERSION.SDK_INT >= 31) splashScreen.setOnExitAnimationListener { it.remove() }
        setContent {
            FlowTheme {
                val wallet by model.wallet.collectAsStateWithLifecycle()
                val error by model.errors.collectAsStateWithLifecycle()
                LaunchReveal(savedInstanceState==null,wallet!=null || error!=null) { GameContent(wallet,error) }
            }
        }
    }

    @Composable private fun GameContent(wallet:Wallet?,error:String?) {
        val seen by model.introSeen.collectAsStateWithLifecycle()
        val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
        val nav = rememberNavController()
        SideEffect {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = light
                isAppearanceLightNavigationBars = light
            }
        }
        LaunchedEffect(seen) { if (seen==false) model.finishIntro() }
        
        val settings = { nav.navigate("settings") { launchSingleTop = true } }
        val account = wallet ?: run {
            error?.let { StorageError(it) { finish() } }
            return
        }
        val quality by model.graphics.collectAsStateWithLifecycle()
        val clock = rememberClock()
        val buy:(Item)->Unit={ item ->
            val revision=account.ledger.size
            model.change { it.buy(item,revision,today()) }
        }
        val options by model.effects.collectAsStateWithLifecycle()
        CompositionLocalProvider(LocalVideos provides videos) {
        GameEffects(options) {
        NavHost(nav, "levels") {
            composable("shop") { Shop(account,buy) { nav.popBackStack() } }
            composable("modes") {
                var starting by remember { mutableStateOf(false) }
                LaunchedEffect(starting,account.stats(Mode.Survival).hearts) {
                    if(starting && account.stats(Mode.Survival).hearts==3) {
                        starting=false
                        nav.navigate("play/Survival/1") { launchSingleTop=true }
                    }
                }
                Modes(account,{ nav.popBackStack() }) { kind ->
                    val stage=account.stats(kind)
                    if(kind==Mode.Survival && stage.hearts==0) {
                        starting=true
                        model.change { it.newSurvival() }
                    } else nav.navigate("play/${kind.name}/${stage.stage}") { launchSingleTop=true }
                }
            }
            composable("play/{mode}/{stage}") { entry ->
                val kind=Mode.valueOf(requireNotNull(entry.arguments?.getString("mode")))
                val stage=requireNotNull(entry.arguments?.getString("stage")).toInt()
                val leave:()->Unit={ nav.popBackStack("modes",false) }
                fun open(n:Int) {
                    nav.navigate("play/${kind.name}/$n") { popUpTo("modes");launchSingleTop=true }
                }
                var restarting by remember { mutableStateOf(false) }
                LaunchedEffect(restarting,account.stats(kind).hearts) {
                    if(restarting && account.stats(kind).hearts==3) {
                        restarting=false
                        nav.navigate("play/Survival/1") { popUpTo("modes") }
                    }
                }
                val loaded by produceState<LoadedBoard?>(null,kind,stage) {
                    value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        val n=if(kind==Mode.Survival) dev.arrowflow.data.SurvivalOrder.level(stage) else stage
                        val source=requireNotNull(model.levels.find(n))
                        LoadedBoard(source.copy(id="${kind.name}-$stage"),mode=kind)
                    }
                }
                val puzzle=loaded ?: return@composable
                Board(puzzle,account,{ cue,a ->
                    val size=puzzle.definition.level.board.arrows.size
                    model.change { w -> w.modeMove(kind,a,size,today(),escape=cue==Cue.COMMITTED,
                        invalid=cue==Cue.INVALID,hint=cue==Cue.HINT,reset=cue==Cue.UNDO || cue==Cue.RESTART) }
                },{},settings,leave,{_,_->},null,{ open(stage+1) },newRun={
                    restarting=true
                    model.change { it.newSurvival() }
                })
            }
            composable("days") {
                val day=utcDay(clock.value)
                DailyList(day,account,{ nav.popBackStack() },eventsPage={nav.navigate("events") { launchSingleTop=true }}) { slot ->
                    if(day==today()) nav.navigate("board/d${day}_$slot") { launchSingleTop=true }
                }
            }
            composable("events") {
                EventList(utcDay(clock.value),account,{nav.popBackStack()}) { stage ->
                    nav.navigate("festival/${stage.id}") { launchSingleTop=true }
                }
            }
            composable("festival/{id}") { entry ->
                val id=entry.arguments?.getString("id")
                val stage=events(utcDay(clock.value)).find { it.id==id }
                if(stage==null) {
                    LaunchedEffect(id) { nav.popBackStack() }
                    return@composable
                }
                val loaded by produceState<LoadedBoard?>(null,stage) {
                    value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                        LoadedBoard(stage.puzzle(),6)
                    }
                }
                val board=loaded ?: return@composable
                CompositionLocalProvider(dev.arrowflow.renderer.LocalQuality provides quality) {
                    Board(board,account.copy(attempt=account.eventSaves[stage.id]),model::event,
                        { elapsed -> model.change { it.copy(playedMs=it.playedMs+elapsed) } },
                        settings,{nav.popBackStack()},{ _,result ->
                            model.change { it.finishEvent(stage,result,today()) }
                        },null,null,buy=buy)
                }
            }
            composable("chapters") {
                val progress by model.player.collectAsStateWithLifecycle()
                ChapterList(progress ?: CampaignProgress(),{ nav.popBackStack() }) { chapter ->
                    nav.previousBackStackEntry?.savedStateHandle?.set("chapter",chapter)
                    nav.popBackStack()
                }
            }
            composable("rewards") {
                val progress by model.player.collectAsStateWithLifecycle()
                Journal(account,progress ?: CampaignProgress(),clock.value,
                { val day = today()
                    model.change { it.login(day) } },
                    { nav.navigate("days") { launchSingleTop = true } },
                    { nav.popBackStack() },{ goal ->
                        val shown=utcDay(clock.value)
                        model.change { it.collect(goal,shown,today()) }
                    })
            }
            composable("levels") { home ->
                val player by model.player.collectAsStateWithLifecycle()
                val progress=player ?: return@composable
                val selected by home.savedStateHandle.getStateFlow("chapter",0).collectAsStateWithLifecycle()
                val chapter=if(selected in 1..chapterOf(progress.unlocked)) selected else chapterOf(progress.unlocked)
                val start=chapterStart(chapter)
                key(chapter) {
                    Levels((start until start+CHAPTER_SIZE).toList(),progress.unlocked,progress.records.size,
                        settings,{ nav.navigate("rewards") { launchSingleTop=true } },
                        { id ->
                            if(id==progress.unlocked) home.savedStateHandle["chapter"]=0
                            nav.navigate("board/$id") { launchSingleTop=true }
                        },{ route -> nav.navigate(route) { launchSingleTop=true } },account,utcDay(clock.value))
                }
            }
            composable("board/{id}") { entry ->
                val id=requireNotNull(entry.arguments?.getString("id"))
                val daily=if (id.startsWith("d")) id.drop(1).substringBefore('_').toLong() else null
                val slot=id.substringAfter('_',"1").toInt()
                val number=if (daily == null) id.toInt() else 100+slot
                if(daily!=null && daily!=utcDay(clock.value)) {
                    LaunchedEffect(id) { nav.popBackStack() }
                    return@composable
                }
                val player by model.player.collectAsStateWithLifecycle()
                val progress=player ?: return@composable
                val back: () -> Unit = { nav.popBackStack() }
                if (daily == null && number !in 1..progress.unlocked) {
                    LaunchedEffect(number) { back() }
                    return@composable
                }
                val definition by produceState<LoadedBoard?>(null, id) {
                    try {
                        value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            val key=if(daily==null) "flow-$number" else "daily-$daily-$slot"
                            val saved=account.attempt
                            if(saved?.puzzle==key && saved.layoutVersion==1)
                                LoadedBoard(dev.arrowflow.data.LegacyLayouts.load(number,daily,slot),1)
                            else if(saved?.puzzle==key && saved.layoutVersion==2)
                                LoadedBoard(if(daily!=null) DailyPuzzle.create(daily,slot) else dev.arrowflow.data.LegacyLayouts.previous(number),2)
                            else if(saved?.puzzle==key && saved.layoutVersion==6 && daily==null &&
                                dev.arrowflow.domain.silhouetteLevel(number) &&
                                (saved.history.isNotEmpty() || saved.lives<3 || saved.result.hints>0 || saved.result.undos>0 || saved.hint!=null))
                                LoadedBoard(requireNotNull(dev.arrowflow.data.LegacyLayouts.layout6.find(number)),6)
                            else if(saved?.puzzle==key && saved.layoutVersion==6 && daily==null && number in 1..3 &&
                                (saved.history.isNotEmpty() || saved.lives<3 || saved.result.hints>0 || saved.result.undos>0 || saved.hint!=null))
                                LoadedBoard(requireNotNull(dev.arrowflow.data.LegacyLayouts.layout5.find(number)),6)
                            else if(saved?.puzzle==key && saved.layoutVersion==5 && (saved.history.isNotEmpty() || saved.lives<3 || saved.result.hints>0 || saved.result.undos>0 || saved.hint!=null || daily!=null))
                                LoadedBoard(if(daily!=null) DailyPuzzle.create(daily,slot) else requireNotNull(dev.arrowflow.data.LegacyLayouts.layout5.find(number)),5)
                            else if(saved?.puzzle==key && saved.layoutVersion==4 && (saved.history.isNotEmpty() || saved.lives<3 || saved.result.hints>0 || saved.result.undos>0 || saved.hint!=null || daily!=null))
                                LoadedBoard(if(daily!=null) DailyPuzzle.create(daily,slot) else dev.arrowflow.data.LegacyLayouts.layout4(number),4)
                            else if(saved?.puzzle==key && saved.layoutVersion==3)
                                LoadedBoard(if(daily!=null) DailyPuzzle.create(daily,slot) else dev.arrowflow.data.LegacyLayouts.phase13(number),3)
                            else LoadedBoard(if (daily != null) DailyPuzzle.create(daily,slot) else requireNotNull(model.levels.find(number)),advanced=daily==null && number>=15 && (saved?.puzzle!=key || saved.advanced || saved.history.isEmpty()))
                        }
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        Log.e("ArrowFlow","Level $number unavailable",e)
                        model.errors.value="Level $number could not be loaded."
                        back()
                    }
                }
                val loaded = definition ?: return@composable
                CompositionLocalProvider(dev.arrowflow.renderer.LocalQuality provides quality) {
                    Board(loaded, account,model::event,
                        { elapsed -> model.change { it.copy(playedMs=it.playedMs+elapsed) } },
                        settings,{
                            model.change { if(it.attempt?.puzzle==loaded.definition.id) it.copy(attempt=null) else it }
                            back()
                        },{ n,r -> if(daily==null || daily==today()) model.complete(n,r,daily) },
                        if (daily == null) progress.records.getOrNull(number-1) else account.best(daily,challenges[slot-1]),
                        if (daily!=null || number==model.levels.count) null else ({
                            nav.navigate("board/${number+1}") { popUpTo("levels"); launchSingleTop=true }
                        }),buy=buy)
                }
            }
            dialog("settings") { Settings(quality,model::graphics,model::effects) { nav.popBackStack() } }
        }
        val destination by nav.currentBackStackEntryAsState()
        key(destination) {
            RewardNotice(account,destination?.destination?.route=="board/{id}")
        }
        }
        }
        error?.let { StorageError(it) { model.errors.value = null } }
    }
}
