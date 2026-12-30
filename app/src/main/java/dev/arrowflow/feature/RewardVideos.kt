package dev.arrowflow.feature

import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import com.google.android.gms.ads.*
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.*
import dev.arrowflow.BuildConfig
import dev.arrowflow.domain.AdBonus
import dev.arrowflow.domain.VideoTicket
import dev.arrowflow.domain.Wallet
import dev.arrowflow.domain.adAvailable
import dev.arrowflow.domain.today
import kotlinx.coroutines.*

val LocalVideos=staticCompositionLocalOf<RewardVideos?> { null }

class RewardVideos(private val host:ComponentActivity,private val credit:(AdBonus,String)->Unit) {
    private val consent=UserMessagingPlatform.getConsentInformation(host)
    private var checked=false
    private var pending:VideoTicket?=null
    private var timer:Job?=null
    private var presenting=false
    var busy by mutableStateOf(false)
        private set
    var privacyRequired by mutableStateOf(false)
        private set

    private fun active()=host.lifecycle.currentState==Lifecycle.State.RESUMED && !host.isFinishing
    private fun message(text:String)=Toast.makeText(host.applicationContext,text,Toast.LENGTH_SHORT).show()
    private fun privacyState(){
        privacyRequired=consent.privacyOptionsRequirementStatus==ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }
    fun privacy(){
        if(!active() || busy)return
        UserMessagingPlatform.showPrivacyOptionsForm(host) {
            if(it!=null) message("Privacy choices unavailable. Please try again.")
            privacyState()
        }
    }
    private fun end(ticket:VideoTicket,notice:String?=null){
        if(pending!==ticket)return
        ticket.close()
        pending=null
        timer?.cancel()
        busy=false
        presenting=false
        if(notice!=null)message(notice)
    }
    fun cancel(ticket:VideoTicket){
        if(!presenting)end(ticket)
    }
    fun request(ticket:VideoTicket){
        if(!active() || busy || ticket.closed)return
        busy=true
        pending=ticket
        if(checked && consent.canRequestAds()){ load(ticket);return }
        consent.requestConsentInfoUpdate(host,ConsentRequestParameters.Builder().build(),{
            privacyState()
            if(pending!==ticket || !active()) { end(ticket);return@requestConsentInfoUpdate }
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(host){ error->
                privacyState()
                if(pending===ticket){
                    checked=error==null && consent.canRequestAds()
                    if(checked)load(ticket) else end(ticket,"Ad unavailable. You can keep playing offline.")
                }
            }
        },{ end(ticket,"Could not check ad privacy settings. Try again online.") })
    }

    private fun load(ticket:VideoTicket){
        timer=host.lifecycleScope.launch {
            delay(20000)
            end(ticket,"Ad timed out. Try again later.")
        }
        host.lifecycleScope.launch {
            withContext(Dispatchers.IO){ MobileAds.initialize(host.applicationContext) }
            if(pending!==ticket)return@launch
            val unit=if(ticket.bonus==AdBonus.Revive) BuildConfig.REVIVE_UNIT else BuildConfig.HINT_UNIT
            RewardedAd.load(host,unit,AdRequest.Builder().build(),object:RewardedAdLoadCallback(){
                override fun onAdFailedToLoad(error:LoadAdError){
                    if(BuildConfig.DEBUG)android.util.Log.d("ArrowAds","Load failed: "+error.code)
                    end(ticket,"No ad available right now. Try again later.")
                }
                override fun onAdLoaded(ad:RewardedAd){
                    if(pending!==ticket)return
                    timer?.cancel()
                    if(!active() || !consent.canRequestAds()){end(ticket);return}
                    presenting=true
                    ad.fullScreenContentCallback=object:FullScreenContentCallback(){
                        override fun onAdFailedToShowFullScreenContent(error:AdError){
                            end(ticket,"Could not show the ad. Try again later.")
                        }
                        override fun onAdDismissedFullScreenContent(){
                            end(ticket,if(ticket.earned)null else "Video closed before the reward was earned.")
                        }
                    }
                    ad.show(host){ ticket.reward(credit) }
                }
            })
        }
    }
}

@Composable fun VideoOffer(wallet:Wallet,bonus:AdBonus,onRevive:()->Unit={}) {
    val videos=LocalVideos.current ?: return
    var ticket by remember { mutableStateOf<VideoTicket?>(null) }
    val id=ticket?.id
    val received=id!=null && wallet.has("Video $bonus $id")
    val current by rememberUpdatedState(onRevive)
    val owner=androidx.lifecycle.compose.LocalLifecycleOwner.current
    LaunchedEffect(received,videos.busy){
        if(received && !videos.busy){
            ticket=null
            if(bonus==AdBonus.Revive && wallet.revives>0) {
                owner.lifecycle.withResumed { current() }
            }
        }
    }
    DisposableEffect(videos,ticket){
        val requested=ticket
        onDispose { requested?.let(videos::cancel) }
    }
    val available=wallet.adAvailable(bonus,today())
    OutlinedButton(onClick={
        val next=VideoTicket(bonus)
        ticket=next
        videos.request(next)
    },modifier=Modifier.fillMaxWidth(),enabled=available && !videos.busy){
        Text(when {
            videos.busy -> "Loading ad…"
            !available -> "Daily ad limit reached"
            else -> "Watch an ad for "+bonus.description
        })
    }
}