package dev.arrowflow

import android.content.Context
import androidx.activity.compose.setContent
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import dev.arrowflow.core.FlowTheme
import android.view.View
import android.view.HapticFeedbackConstants
import android.view.SoundEffectConstants
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.arrowflow.app.MainActivity
import dev.arrowflow.data.*
import dev.arrowflow.domain.*
import dev.arrowflow.feature.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch as launchClaim
import org.junit.Assert.*
import dev.arrowflow.domain.earnVideo
import dev.arrowflow.domain.AdBonus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTest {
    @Test fun flightCrossesBoardAndLeavesNoMarks() {
        val level=requireNotNull(Campaign().find(1)).level
        val bitmap=android.graphics.Bitmap.createBitmap(640,900,android.graphics.Bitmap.Config.ARGB_8888)
        val canvas=android.graphics.Canvas(bitmap)
        val pixels=IntArray(640*900)
        fun painted(rows:Int):Boolean {
            bitmap.getPixels(pixels,0,640,0,0,640,rows)
            return (0 until 640*rows).any { pixels[it]!=0 }
        }
        for(piece in Piece.entries) {
            val game=PlayController(level,3)
            val map=dev.arrowflow.input.LineMap(dev.arrowflow.engine.FreePaths.design(level,piece),540,300,1f,piece)
            val ink=dev.arrowflow.renderer.Ink(map)
            val bounds=dev.arrowflow.renderer.FlightBounds(50f,300f,1f,640f,900f)
            assertTrue(game.press(2))
            game.release(2)
            val token=requireNotNull(game.frame.action)
            bitmap.eraseColor(0)
            ink.escape(canvas,game.frame.copy(fraction=.6f),-1,bounds)
            assertTrue(piece.name,painted(300))
            bitmap.eraseColor(0)
            game.advance(token,token.duration)
            ink.escape(canvas,game.frame,-1,bounds)
            assertFalse(piece.name,painted(900))
            assertTrue(game.frame.removed.isEmpty())
            assertTrue(game.presented(token))
            assertFalse(game.presented(token))
            assertTrue(1 in game.frame.available)
            ink.draw(canvas,game.frame,-1,-1)
            val route=map.routes.getValue(2)
            val x=route[route.size-2]
            val y=route.last()
            assertNull(map.hit(x,y,game.frame.removed))
            // Compare with a board that never contained the escaped piece.
            val clean=map.board.copy(arrows=map.board.arrows.filterNot { it.id==2 })
            val reference=android.graphics.Bitmap.createBitmap(640,900,android.graphics.Bitmap.Config.ARGB_8888)
            val cleanMap=dev.arrowflow.input.LineMap(clean,540,300,1f,piece)
            dev.arrowflow.renderer.Ink(cleanMap).draw(android.graphics.Canvas(reference),
                game.frame.copy(removed=emptySet()),-1,-1)
            assertTrue("Residual marks for $piece",bitmap.sameAs(reference))
            reference.recycle()
            game.undo()
            assertTrue(game.frame.removed.isEmpty())
            assertEquals(2,map.hit(x,y,game.frame.removed)?.id)
        }
        bitmap.recycle()
    }
    @get:Rule val ui = createEmptyComposeRule()
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext.also {
        check(it.packageName=="dev.arrowflow.qa")
    }
    private fun await(matcher: SemanticsMatcher) {
        ui.waitUntil(20000) { ui.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun text(value: String) = ui.onNodeWithText(value).also { await(hasText(value)) }
    private fun label(value: String) = ui.onNodeWithContentDescription(value).also { await(hasContentDescription(value)) }
    private fun launch(block: (ActivityScenario<MainActivity>)->Unit) {
        val store=CampaignStore(context)
        runBlocking {
            store.update { it.copy(attempt=null,hints=3) }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            text("Levels").assertIsDisplayed()
            // The first frame can arrive before the initial DataStore write finishes.
            val settings=SettingsStore(context)
            ui.waitUntil(10000) { runBlocking { settings.introSeen.first() } }
            block(scenario)
        }
    }
    private fun arrow(id: Int) {
        val board=label("Puzzle board")
        ui.waitUntil(15000) {
            board.fetchSemanticsNode().config.getOrElse(SemanticsActions.CustomActions) { emptyList() }
                .any { it.label.contains(" $id,") }
        }
        val action=board.fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label.contains(" $id,") }
        ui.runOnIdle { assertTrue(action.action()) }
    }

    @Test fun boostersAndShopSurviveRecreation() = launch { scenario ->
        val store=CampaignStore(context)
        runBlocking {
            store.update { w->w.copy(shields=0,erasers=1,revives=1,ledger=w.ledger+Award("Test ${w.ledger.size}",today(),100)) }
        }
        text("Shop").performClick()
        val before=runBlocking { store.rewards.first() }
        text("60 coins").performScrollTo().performClick()
        ui.waitUntil(6000) { runBlocking { store.rewards.first().shields==1 } }
        scenario.recreate()
        runBlocking { assertEquals(before.balance-60,store.rewards.first().balance) }
        Espresso.pressBack()
        label("Level 1").performScrollTo().performClick()
        text("Boosters").performClick()
        text("Arm shield · 1").performScrollTo().performClick()
        arrow(1)
        label("3 lives").assertExists()
        text("Boosters").performClick()
        text("Use eraser · 1").performScrollTo().performClick()
        arrow(1)
        text("8 left").assertIsDisplayed()
        scenario.recreate()
        text("8 left").assertIsDisplayed()
        text("Undo").performClick()
        repeat(3){arrow(1)}
        text("Revive · 1 owned").performClick()
        label("1 life").assertExists()
        scenario.recreate()
        label("1 life").assertExists()
        runBlocking {
            val w=store.rewards.first()
            assertEquals(0,w.erasers+w.shields+w.revives)
        }
    }

    @Test fun modeNavigationAndSurvivalCarry() = launch { scenario ->
        val store=CampaignStore(context)
        runBlocking { store.update { it.copy(modes=emptyMap()) } }
        val classic=runBlocking { store.progress.first() }
        text("Modes").performClick()
        text("Start Zen").performScrollTo().performClick()
        repeat(4){arrow(1)}
        text("∞ Lives").assertIsDisplayed()
        arrow(2)
        label("Back to modes").performClick()
        text("Resume Zen").performScrollTo().performClick()
        text("8 left").assertIsDisplayed()
        label("Back to modes").performClick()
        text("Start Time Attack").performScrollTo().performClick()
        text("9 left").assertIsDisplayed()
        label("Pause").performClick()
        scenario.recreate()
        text("Resume").performClick()
        arrow(2)
        label("Back to modes").performClick()
        text("Start Survival").performScrollTo().performClick()
        arrow(1)
        requireNotNull(Campaign().find(1)).solution.forEach { arrow(it) }
        text("Next level").performClick()
        text("Level 2").assertIsDisplayed()
        label("2 lives").assertExists()
        scenario.recreate()
        label("2 lives").assertExists()
        runBlocking {
            val w=store.rewards.first()
            assertEquals(4,w.stats(Mode.Zen).errors)
            assertEquals(1,w.stats(Mode.Sprint).moves)
            assertEquals(1,w.stats(Mode.Survival).bestRun)
            assertEquals(classic,store.progress.first())
        }
        val blocked=dev.arrowflow.engine.PuzzleSession(Campaign().load(2)!!).let { session ->
            session.board.arrows.first { it.id !in session.availableMoves() }.id
        }
        repeat(2) { arrow(blocked) }
        text("Run over").assertIsDisplayed()
        await(hasText("New run") and isEnabled())
        text("New run").performClick()
        text("Level 1").assertIsDisplayed()
        label("3 lives").assertExists()
    }

    @Test fun sprintTimeAndRestoration() {
        ui.runOnUiThread {
            val state=SavedStateHandle()
            val def=Campaign().find(1)!!.copy(id="Sprint-1")
            fun game()=GameModel(LoadedBoard(def,mode=Mode.Sprint),state)
            val g=game()
            g.active(true)
            g.tick(4000)
            g.update { pause(true) }
            g.tick(90000)
            assertEquals(38000L,g.timeLeft)
            g.update { pause(false) }
            def.solution.take(5).forEach { id ->
                g.update { press(id);release(id) }
                val token=requireNotNull(g.frame.action)
                g.update { advance(token,token.duration);presented(token) }
            }
            val restored=game()
            assertEquals(41000L,restored.timeLeft)
            restored.tick(42000)
            assertEquals(41000L,restored.timeLeft)
            restored.active(true)
            restored.tick(41000)
            assertTrue(restored.frame.locked)
            assertEquals(0,restored.frame.lives)
            restored.update { restart() }
            assertEquals(42000L,restored.timeLeft)
            assertEquals(3,restored.frame.lives)
        }
    }

    @Test fun missionCollectionSurvivesRecreation() = launch { scenario ->
        val store=CampaignStore(context)
        val day=today()
        val goal=Goal.Trail
        runBlocking {
            store.update { w ->
                val rows=w.ledger.filterNot { it.key==goal.key(day) || it.key.startsWith("Level QA") }
                w.copy(ledger=rows+(1..5).map { Award("Level QA$it",day,0) })
            }
        }
        val before=runBlocking { store.rewards.first().balance }
        text("Rewards").performClick()
        val list=ui.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText("Collect 50 coins"))
        ui.onAllNodesWithText("Collect 50 coins")[0].performClick()
        ui.waitUntil(5000) { runBlocking { store.rewards.first().has(goal.key(day)) } }
        scenario.recreate()
        runBlocking {
            coroutineScope { repeat(8) { launchClaim { store.update { it.collect(goal,day,day) } } } }
            val w=store.rewards.first()
            assertEquals(before+50,w.balance)
            assertEquals(1,w.ledger.count { it.key==goal.key(day) })
        }
    }

    @Test fun homeSettingsAndRecreation() = launch { scenario ->
        label("Level 100").assertIsNotEnabled()
        label("Settings").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        text("Graphics").assertIsDisplayed()
        ui.onNodeWithText("Appearance").assertDoesNotExist()
        text("Economy").performScrollTo().performClick()
        text("Privacy policy").performScrollTo().performClick()
        await(hasText("harshilgohil2703@gmail.com", substring = true))
        text("Close").performClick()
        text("Done").performScrollTo().performClick()
        scenario.recreate()
        label("Settings").performClick()
        text("Graphics").assertIsDisplayed()
        ui.onNodeWithText("Dark").assertDoesNotExist()
        text("Economy").assertIsSelected()
        Espresso.pressBack()
        text("Rewards").performClick()
        text("Your record").performScrollTo().assertIsDisplayed()
        Espresso.pressBack()
        text("Levels").assertIsDisplayed()
    }

    @Test fun seasonalResume() = launch { scenario ->
        val stage=dev.arrowflow.domain.events(today()).first()
        val store=CampaignStore(context)
        runBlocking { store.update { it.copy(eventSaves=emptyMap()) } }
        text("Daily").performClick()
        text("Seasonal events").performClick()
        text(stage.title).performClick()
        val remaining=stage.goal.arrows-1
        arrow(stage.puzzle().solution.first())
        text("$remaining left").assertIsDisplayed()
        ui.waitUntil(6000) {
            runBlocking { store.rewards.first().eventSaves[stage.id]?.history?.size==1 }
        }
        label("Back to levels").performClick()
        scenario.recreate()
        text("Resume ›").performClick()
        text("$remaining left").assertIsDisplayed()
        assertNull(runBlocking { store.rewards.first().attempt })
    }

    @Test fun chapterAndDailyNavigation() = launch { scenario ->
        text("Chapters").performClick()
        text("Locked · Clear level 100").performScrollTo().assertIsDisplayed()
        Espresso.pressBack()
        scenario.recreate()
        text("Daily").assertIsDisplayed()
        ui.onNodeWithText("Arrows").assertDoesNotExist()
        text("Daily").performClick()
        text("01").assertIsDisplayed()
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("10"))
        text("10").performClick()
        text("Daily 10").assertIsDisplayed()
        text("48 left").assertIsDisplayed()
        val groups=listOf("Arrows 1 to 24","Arrows 25 to 48")
        val actions=groups.flatMap {
            label(it).fetchSemanticsNode().config[SemanticsActions.CustomActions].also { list ->
                assertTrue(list.size in 1..32)
            }
        }
        assertEquals(48,actions.map { it.label }.distinct().size)
        val automation=InstrumentationRegistry.getInstrumentation().uiAutomation
        fun containsGroup(node:android.view.accessibility.AccessibilityNodeInfo):Boolean {
            if(node.contentDescription?.toString()=="Arrows 25 to 48") return true
            return (0 until node.childCount).any { node.getChild(it)?.let(::containsGroup)==true }
        }
        ui.waitUntil(10000) {
            val root=automation.rootInActiveWindow
            root!=null && root.packageName?.toString()==context.packageName && containsGroup(root)
        }
        label("Pause").performClick()
        text("Paused").assertIsDisplayed()
        ui.onNodeWithText("This puzzle").assertDoesNotExist()
        text("Resume").performClick()
        label("Puzzle board").assertIsDisplayed()
    }

    @Test fun touchPauseRestoreUndoWinAndAdvance() = launch { scenario ->
        label("Level 1").performClick()
        label("Puzzle board").performTouchInput {
            val map=dev.arrowflow.input.LineMap(requireNotNull(Campaign().load(1)).board,width,height,1f)
            val path=map.routes.getValue(2)
            val point=Offset(path[path.size-2],path.last())
            click(point)
            click(point)
        }
        text("8 left").assertIsDisplayed()
        label("3 lives").assertExists()
        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.moveToState(Lifecycle.State.RESUMED)
        scenario.recreate()
        text("8 left").assertIsDisplayed()
        label("Pause").performClick()
        text("Resume").performClick()
        text("Undo").performClick()
        text("9 left").assertIsDisplayed()
        arrow(2)
        text("8 left")
        requireNotNull(Campaign().find(1)).solution.drop(1).forEach { arrow(it) }
        text("Level 1 cleared").assertIsDisplayed()
        label("3 of 3 stars").assertIsDisplayed()
        await(hasText("Next level") and isEnabled())
        text("Next level").performClick()
        text("Level 2").assertIsDisplayed()
        await(hasText("Hint · 3") and isEnabled())
        label("Puzzle board").assertIsDisplayed()
        text("Hint · 3").performTouchInput { click() }
        text("Hint · 2").assertIsNotEnabled()
        scenario.recreate()
        text("Hint · 2").assertIsNotEnabled()
        label("Pause").performClick()
        text("Restart").performClick()
        text("Hint · 2").assertIsEnabled()
    }

    @Test fun comboResetAndUndoProgress() = launch {
        label("Level 1").performClick()
        val moves=requireNotNull(Campaign().find(1)).solution
        moves.take(3).forEach { arrow(it) }
        val combo=hasContentDescription("correct moves in a row",substring=true)
        await(combo)
        text("Undo").performClick()
        text("7 left").assertIsDisplayed()
        ui.onNode(combo).assertDoesNotExist()
        assertEquals(2/9f,label("Level progress").fetchSemanticsNode().config[
            androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo].current,0f)
        label("Pause").performClick()
        text("Restart").performClick()
        moves.take(3).forEach { arrow(it) }
        label("3 correct moves in a row").assertIsDisplayed()
        val session=dev.arrowflow.engine.PuzzleSession(requireNotNull(Campaign().load(1)))
        moves.take(3).forEach { id ->
            assertTrue(session.commit(session.select(id) as dev.arrowflow.engine.MoveResult.Escape))
        }
        arrow(moves.drop(3).first { it !in session.availableMoves() })
        label("2 lives").assertExists()
        ui.onNode(combo).assertDoesNotExist()
        text("6 left").assertIsDisplayed()
    }

    @Test fun stopAndResumeMultiArrowFinish() = launch { scenario ->
        val def=requireNotNull(Campaign().find(9))
        val blockers=dev.arrowflow.engine.ArrowEngine.dependencies(def.level.board).blockers.values.flatten().toSet()
        val last=def.solution.filterNot { it in blockers }.take(3)
        assertEquals(3,last.size)
        val history=def.solution.filterNot { it in last }.map { ClearedPath(it,Piece.Classic) }
        val wallet=Wallet(attempt=Attempt(def.id,dev.arrowflow.domain.Record(0,0,0),history,null,false,Piece.Classic))
        val loaded=LoadedBoard(def)
        val commits=mutableListOf<Int>()
        scenario.onActivity { activity ->
            activity.setContent {
                FlowTheme {
                    Board(loaded,wallet,{ cue,attempt ->
                        if(cue==Cue.COMMITTED) commits.add(attempt.history.last().id)
                    },{},{},{},{_,_->},null,null)
                }
            }
        }
        text("3 left").assertIsDisplayed()
        text("Finish").assertIsEnabled()
        ui.mainClock.autoAdvance=false
        try {
            ui.onNodeWithText("Finish").performClick()
            ui.mainClock.advanceTimeBy(80)
            ui.onNodeWithText("Stop").performClick()
        } finally {
            ui.mainClock.autoAdvance=true
        }
        text("2 left").assertIsDisplayed()
        text("Finish").performClick()
        text("Level 9 cleared").assertIsDisplayed()
        assertEquals(3,commits.size)
        assertEquals(last.toSet(),commits.toSet())
    }

    @Test fun progressComboAndFinish() = launch {
        label("Level 1").performClick()
        fun progress()=label("Level progress").fetchSemanticsNode().config[
            androidx.compose.ui.semantics.SemanticsProperties.ProgressBarRangeInfo].current
        assertEquals(0f,progress(),0f)
        ui.onNodeWithText("Finish").assertDoesNotExist()
        val definition=requireNotNull(Campaign().find(1))
        val session=dev.arrowflow.engine.PuzzleSession(definition.level)
        for(id in definition.solution) {
            if(session.remaining==session.availableMoves().size) break
            arrow(id)
            assertTrue(session.commit(session.select(id) as dev.arrowflow.engine.MoveResult.Escape))
        }
        text("Finish").assertIsEnabled()
        assertEquals((9-session.remaining)/9f,progress(),0f)
        await(hasContentDescription("correct moves in a row",substring=true))
        text("Finish").performClick()
        text("Level 1 cleared").assertIsDisplayed()
        label("3 of 3 stars").assertIsDisplayed()
    }

    @Test fun zoomAndHalfway() = launch { scenario ->
        label("Level 1").performClick()
        val board=label("Puzzle board")
        label("Zoom out").performClick()
        board.assert(hasStateDescription("80% zoom"))
        label("Zoom in").performClick()
        label("Zoom in").performClick()
        board.assert(hasStateDescription("125% zoom"))
        label("Zoom in").performClick()
        board.performTouchInput { pinch(center-Offset(40f,0f),center+Offset(40f,0f),
            center-Offset(12f,0f),center+Offset(12f,0f)) }
        label("3 lives").assertExists()
        text("9 left").assertIsDisplayed()
        val moves=requireNotNull(Campaign().find(1)).solution
        moves.take(4).forEach { arrow(it) }
        ui.onNodeWithText("Halfway there!").assertDoesNotExist()
        arrow(moves[4])
        text("Halfway there!").assertIsDisplayed()
        text("Undo").performClick()
        scenario.recreate()
        arrow(moves[4])
        text("4 left").assertIsDisplayed()
        ui.onNodeWithText("Halfway there!").assertDoesNotExist()
        label("Pause").performClick()
        text("Restart").performClick()
        moves.take(5).forEach { arrow(it) }
        text("Halfway there!").assertIsDisplayed()
    }

    @Test fun linkedTutorialEscapeAndUndo() = launch { scenario ->
        val def=requireNotNull(Campaign().find(50))
        val loaded=LoadedBoard(def,advanced=true)
        val board=def.level.board
        val id=loaded.session.rules!!.pair.keys.first()
        val solver=dev.arrowflow.engine.PuzzleSession(def.level,true)
        scenario.onActivity { activity ->
            activity.setContent {
                FlowTheme { Board(loaded,Wallet(),{_,_->},{},{},{},{_,_->},null,null) }
            }
        }
        text("New arrow").assertIsDisplayed()
        text("Play").performClick()
        do {
            val next=if(id in solver.availableMoves()) id else solver.hint()!!
            label("Puzzle board").performTouchInput {
                val path=dev.arrowflow.input.LineMap(board,width,height,1f).routes.getValue(next)
                click(Offset(path[path.size-2],path.last()))
            }
            solver.commit(solver.select(next) as dev.arrowflow.engine.MoveResult.Escape)
            text("${solver.remaining} left").assertIsDisplayed()
        } while(next!=id)
        text("Undo").performClick()
        text("${solver.remaining+2} left").assertIsDisplayed()
    }

    @Test fun levelTenAcceptsConsecutiveTouches() = launch { scenario ->
        val def=requireNotNull(Campaign().find(10))
        val loaded=LoadedBoard(def)
        val board=dev.arrowflow.engine.FreePaths.campaign(def.level)
        scenario.onActivity { activity ->
            activity.setContent {
                FlowTheme {
                    Board(loaded,Wallet(),{_,_->},{},{},{},{_,_->},null,null)
                }
            }
        }
        def.solution.forEachIndexed { index,id ->
            label("Puzzle board").performTouchInput {
                val map=dev.arrowflow.input.LineMap(board,width,height,1f)
                val path=map.routes.getValue(id)
                click(Offset(path[path.size-2],path.last()))
            }
            if(index<def.solution.lastIndex) {
                text("${def.solution.size-index-1} left").assertIsDisplayed()
                text("Undo").assertIsEnabled()
            }
        }
        text("Level 10 cleared").assertIsDisplayed()
    }
    @Test fun densePathTapEscapesAndUndoes() = launch { scenario ->
        val def=requireNotNull(Campaign().find(301))
        val piece=dev.arrowflow.domain.Piece.Classic
        val board=dev.arrowflow.engine.FreePaths.campaign(def.level)
        val id=def.solution.first()
        val loaded=LoadedBoard(def)
        scenario.onActivity { activity ->
            activity.setContent {
                FlowTheme {
                    dev.arrowflow.feature.Board(loaded,dev.arrowflow.domain.Wallet(piece=Piece.Heart),
                        {_,_->},{},{},{},{_,_->},null,null)
                }
            }
        }
        label("Puzzle board").performTouchInput {
            val map=dev.arrowflow.input.LineMap(board,width,height,1f,piece)
            val p=map.routes.getValue(id)
            click(Offset(p[p.size-2],p.last()))
        }
        text("${def.solution.size-1} left").assertIsDisplayed()
        label("3 lives").assertExists()
        text("Undo").performClick()
        text("${def.solution.size} left").assertIsDisplayed()
    }

    @Test fun blockedLossImmediateRetryAndNextLevel() = launch { scenario ->
        val store=CampaignStore(context)
        val errors=runBlocking { store.rewards.first().errors }
        label("Level 1").performClick()
        label("3 lives").assertExists()
        arrow(1)
        label("2 lives").assertExists()
        scenario.recreate()
        label("2 lives").assertExists()
        arrow(1)
        label("1 life").assertExists()
        arrow(1)
        text("Out of lives").assertIsDisplayed()
        scenario.recreate()
        text("Retry").performClick()
        label("3 lives").assertExists()
        text("9 left").assertIsDisplayed()
        arrow(1)
        label("2 lives").assertExists()
        arrow(2)
        text("8 left").assertIsDisplayed()
        label("2 lives").assertExists()
        requireNotNull(Campaign().find(1)).solution.drop(1).forEach { arrow(it) }
        label("2 of 3 stars").assertIsDisplayed()
        await(hasText("Next level") and isEnabled())
        text("Next level").performClick()
        text("Level 2").assertIsDisplayed()
        label("3 lives").assertExists()
        runBlocking { assertEquals(errors+4,store.rewards.first().errors) }
    }

    @Test fun roomCheckpointOnDisk() {
        val name="qa-checkpoint.db"
        fun open()=Room.databaseBuilder(context,FlowDatabase::class.java,name).build()
        runBlocking {
            val db=open()
            try {
                val repo=LocalProgress(db.saves())
                repo.save(PlayerProgress(2))
                repo.save(PlayerProgress(73))
            } finally { db.close() }
            val reopened=open()
            try { assertEquals(PlayerProgress(73),LocalProgress(reopened.saves()).progress.first()) }
            finally { reopened.close() }
        }
    }

    @Test fun offlineDailyClaimIsDurableAndUnique() = launch {
        val permissions=context.packageManager.getPackageInfo(context.packageName,
            android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        // Optional ads require network access. The daily claim itself must work with radios off.
        assertTrue(android.Manifest.permission.INTERNET in permissions)
        assertEquals("ca-app-pub-3940256099942544/5224354917", BuildConfig.REVIVE_UNIT)
        assertEquals(BuildConfig.REVIVE_UNIT, BuildConfig.HINT_UNIT)
        val store=CampaignStore(context)
        val before=runBlocking { store.rewards.first() }
        text("Rewards").performClick()
        if (before.lastLogin<today()) {
            await(hasText("Claim ",substring=true))
            ui.onNodeWithText("Claim ",substring=true).performClick()
        }
        await(hasText("Claimed",substring=true))
        runBlocking {
            store.update { it.login(today()) }
            val after=CampaignStore(context).rewards.first()
            assertEquals(1,after.ledger.count { it.key=="Login ${today()}" })
            assertEquals(before.login(today()).balance,after.balance)
        }
        ui.onNodeWithText("Daily puzzle",substring=true).performScrollTo().performClick()
        text("01").performClick()
        label("Puzzle board").assertIsDisplayed()
        text("12 left").assertIsDisplayed()
    }

    @Test fun savedStateRestoresCommittedMovesOnly() {
        ui.runOnUiThread {
            val state=SavedStateHandle()
            fun load()=GameModel(LoadedBoard(requireNotNull(Campaign().find(1))),state)
            val first=load()
            first.update { press(2); release(2) }
            assertNotNull(first.frame.action)
            assertEquals(9,load().frame.remaining)
            val action=requireNotNull(first.frame.action)
            first.update { advance(action,action.duration); presented(action); pause(true) }
            val restored=load()
            assertEquals(8,restored.frame.remaining)
            assertTrue(restored.frame.paused)
        }
    }

    @Test fun effectsPersistAndReducedMotionFinishes() = launch { scenario ->
        val settings=SettingsStore(context)
        val initial=runBlocking { settings.effects.first() }
        try {
            runBlocking { settings.effects(dev.arrowflow.domain.Effects()) }
            label("Settings").performClick()
            listOf("Sound effects","Haptic feedback","Reduce motion").forEach {
                text(it).performScrollTo().performClick()
            }
            val quiet=dev.arrowflow.domain.Effects(false,false,true)
            ui.waitUntil(6000) { runBlocking { settings.effects.first()==quiet } }
            text("Done").performScrollTo().performClick()
            scenario.recreate()
            assertEquals(quiet,runBlocking { settings.effects.first() })
            label("Level 1").performClick()
            Campaign().find(1)!!.solution.forEach { arrow(it) }
            text("Level 1 cleared").assertIsDisplayed()
        } finally {
            runBlocking { settings.effects(initial) }
        }
    }

    @Test fun soundAssetsAndRouting() {
        assertNull(dev.arrowflow.feature.soundFor(Cue.COMMITTED))
        assertNull(dev.arrowflow.feature.soundFor(Cue.PRESS))
        val ids=listOf(Cue.ESCAPE,Cue.INVALID,Cue.HINT,Cue.UNDO,Cue.CLEARED,null)
            .map { requireNotNull(dev.arrowflow.feature.soundFor(it)) }
        assertEquals(6,ids.distinct().size)
        ids.forEach { id ->
            val data=context.resources.openRawResource(id).use { it.readBytes() }
            assertEquals("RIFF",String(data,0,4,Charsets.US_ASCII))
            assertEquals("WAVE",String(data,8,4,Charsets.US_ASCII))
            assertTrue(data.size in 4000..40000)
        }
    }

    @Test fun concurrentVideoCreditsSurviveReload() {
        val store=CampaignStore(context)
        val receipt=java.util.UUID.randomUUID().toString()
        runBlocking {
            val before=store.rewards.first()
            kotlinx.coroutines.coroutineScope {
                repeat(8) {
                    launchClaim { store.update { it.earnVideo(AdBonus.Revive,receipt,today()) } }
                }
            }
            val saved=CampaignStore(context).rewards.first()
            assertEquals(before.revives+1,saved.revives)
            assertEquals(before.hints,saved.hints)
            assertEquals(before.balance,saved.balance)
            assertEquals(1,saved.ledger.count { it.key.endsWith(receipt) })
        }
    }

    @Test fun feedbackRespectsCueRouting() {
        ui.runOnUiThread {
            val sounds=mutableListOf<Int>()
            val taps=mutableListOf<Int>()
            val view=object: View(context) {
                override fun playSoundEffect(soundConstant: Int) { sounds.add(soundConstant) }
                override fun performHapticFeedback(feedbackConstant: Int): Boolean = taps.add(feedbackConstant)
            }
            listOf(Cue.INVALID,Cue.PRESS,Cue.ESCAPE,Cue.HINT,Cue.COMMITTED,Cue.ERASE,null).forEach { view.gameFeedback(it) }
            assertEquals(List(2) { SoundEffectConstants.CLICK },sounds)
            val touch=if(android.os.Build.VERSION.SDK_INT>=30) HapticFeedbackConstants.GESTURE_START else HapticFeedbackConstants.VIRTUAL_KEY
            assertEquals(listOf(HapticFeedbackConstants.LONG_PRESS,touch)+List(2) { HapticFeedbackConstants.KEYBOARD_TAP },taps)
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun compactLargeTextAndWideLayouts() = launch { scenario ->
        for ((w,h,scale) in listOf(Triple(320,640,1.6f),Triple(800,360,1f),Triple(600,960,1.3f))) {
            scenario.onActivity { activity ->
                activity.setContent {
                    DeviceConfigurationOverride(
                        DeviceConfigurationOverride.ForcedSize(DpSize(w.dp,h.dp)) then
                            DeviceConfigurationOverride.FontScale(scale)
                    ) {
                        FlowTheme {
                            Levels((1..100).toList(),1,0,{},{},{})
                        }
                    }
                }
            }
            ui.waitForIdle()
            label("Settings").performScrollTo().assertIsDisplayed().assertWidthIsAtLeast(48.dp)
            text("Rewards").performScrollTo().assertIsDisplayed()
            label("Level 1").performScrollTo().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            label("Level 100").performScrollTo().assertIsDisplayed().assertIsNotEnabled()
        }
    }

    @Test fun levelInkContrast() {
        fun contrast(ink: Color, paper: Color) {
            val x=ink.compositeOver(paper).luminance()
            val y=paper.luminance()
            assertTrue((maxOf(x,y)+.05f)/(minOf(x,y)+.05f)>=4.5f)
        }
        contrast(Color(0xff142233).copy(alpha=.68f),Color.White)
        contrast(Color(0xfff6faff).copy(alpha=.68f),Color(0xff121923))
        contrast(Color(0xff1855df),Color.White)
        contrast(Color(0xff90baff),Color(0xff121923))
    }
}
