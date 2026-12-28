package dev.arrowflow.feature

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.view.View
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.arrowflow.R
import dev.arrowflow.domain.Effects

internal fun soundFor(cue:Cue?):Int? = when(cue) {
    Cue.ESCAPE, Cue.ERASE -> R.raw.glide
    Cue.INVALID, Cue.SHIELD, Cue.TIMEOUT -> R.raw.knock
    Cue.HINT, Cue.ARM -> R.raw.spark
    Cue.UNDO, Cue.RESTART -> R.raw.rewind
    Cue.CLEARED -> R.raw.bloom
    Cue.REVIVE, null -> R.raw.reward
    Cue.COMMITTED, Cue.PRESS -> null
}

private class Clips(context:Context) {
    private val pool=SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val ready=mutableSetOf<Int>()
    init {
        pool.setOnLoadCompleteListener { _,sample,status -> if(status==0) ready.add(sample) }
    }
    private val samples=(Cue.entries.mapNotNull(::soundFor)+R.raw.reward).distinct()
        .associateWith { pool.load(context,it,1) }
    fun play(cue:Cue?) {
        val id=samples[soundFor(cue) ?: return] ?: return
        if(id in ready) pool.play(id,.56f,.56f,1,0,1f)
    }
    fun close() {
        pool.setOnLoadCompleteListener(null)
        pool.release()
    }
}

internal val LocalEffects=compositionLocalOf { Effects() }
internal val LocalFeedback=staticCompositionLocalOf<(View,Cue?)->Unit> { { view,cue -> view.gameFeedback(cue) } }

@Composable internal fun GameEffects(options:Effects,content:@Composable ()->Unit) {
    val context=LocalContext.current
    val prefs by rememberUpdatedState(options)
    val player=remember { mutableStateOf<Clips?>(null) }
    LifecycleResumeEffect(context,options.sound) {
        if(options.sound) player.value=Clips(context.applicationContext)
        onPauseOrDispose {
            player.value?.close()
            player.value=null
        }
    }
    val emit=remember<(View,Cue?)->Unit> {
        { view,cue ->
            if(prefs.haptics) view.gameFeedback(cue,click=false)
            if(prefs.sound) player.value?.play(cue)
        }
    }
    CompositionLocalProvider(LocalEffects provides options,LocalFeedback provides emit,content=content)
}