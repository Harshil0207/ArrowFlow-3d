package dev.arrowflow.data

import android.content.Context
import dev.arrowflow.domain.Wallet
import dev.arrowflow.domain.Mode
import dev.arrowflow.domain.ModeStats
import dev.arrowflow.domain.Item
import dev.arrowflow.domain.Piece
import dev.arrowflow.domain.Attempt
import dev.arrowflow.domain.Award
import dev.arrowflow.domain.rules
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dev.arrowflow.domain.CampaignProgress
import dev.arrowflow.domain.ProgressionRepository
import dev.arrowflow.domain.Record
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.campaign by preferencesDataStore("campaign")

class CampaignStore(private val store: DataStore<Preferences>) : ProgressionRepository {
    constructor(context: Context) : this(context.applicationContext.campaign)

    private val key=stringPreferencesKey("records_v1")
    private fun read(prefs: Preferences): CampaignProgress {
        val value=prefs[key] ?: return CampaignProgress()
        try {
            return CampaignProgress(value.split(';').map { row ->
                val fields=row.split(',').map(String::toInt)
                require(fields.size==3)
                Record(fields[0],fields[1],fields[2])
            })
        } catch (e: IllegalArgumentException) {
            throw IOException("Invalid campaign record",e)
        }
    }
    override val progress=store.data.map(::read)
    private val legacyStats = stringPreferencesKey("wallet_v1")
    private val stats = stringPreferencesKey("wallet_v2")
    private val eventAttempts = stringPreferencesKey("event_attempts_v1")
    private val activeAttempt = stringPreferencesKey("active_attempt_v1")
    private val awards = stringPreferencesKey("awards_v1")
    private val stars = stringPreferencesKey("stars_v1")
    private val dailyResults = stringPreferencesKey("daily_records_v1")
    private val challenges = stringPreferencesKey("challenges_v2")
    private val inventory=stringPreferencesKey("boosters_v1")
    private fun modeKey(mode:Mode)=stringPreferencesKey("mode_${mode.name}_v1")
    private val shape = stringPreferencesKey("piece_v1")
    private fun wallet(p: Preferences): Wallet {
        val old = read(p).records.mapIndexed { index, record -> index+1 to rules.stars(record) }.toMap()
        val raw = p[stats] ?: p[legacyStats] ?: run {
            if (p[awards]!=null || p[stars]!=null || p[dailyResults]!=null)
                throw IOException("Missing wallet with existing progression")
            return Wallet(ratings = old)
        }
        try {
            val columns = raw.split(',').map(String::toLong)
            // Old saves prefixed the statistics with global lives and a deadline.
            val v=if(p[stats]==null) {
                require(columns.size==11 && columns[0] in 0..Int.MAX_VALUE.toLong() && columns[1]>=0)
                columns.drop(2)
            } else columns
            require(v.size==9 && v[3]>=0 && v[4]>=0 && v[5]>=0 && v[8]>=0)
            for (i in listOf(0,2,6,7)) require(v[i] in 0L..Int.MAX_VALUE.toLong())
            require(v[6]<=v[7])
            if (v[1]!=Long.MIN_VALUE) java.time.LocalDate.ofEpochDay(v[1])
            val ledger = p[awards].orEmpty().split(';').filter { it.isNotEmpty() }.map {
                val a = it.split(',')
                require(a.size in 4..5 && a[0].isNotBlank())
                Award(a[0],a[1].toLong(),a[2].toInt(),a[3].toInt(),a.getOrNull(4)).also { award ->
                    java.time.LocalDate.ofEpochDay(award.day)
                    require(award.hints>=0 && (award.coins>=0 || Item.entries.any { item ->
                        award.key.startsWith("Shop ${item.name} #") && award.coins == -item.price }))
                }
            }
            val scores = p[stars].orEmpty().split(';').filter { it.isNotEmpty() }
            val ratings = scores.associate {
                require(it.count { c -> c==':' }==1)
                it.substringBefore(':').toInt() to it.substringAfter(':').toInt()
            }
            val rows = p[dailyResults].orEmpty().split(';').filter(String::isNotEmpty)
            val daily = rows.associate {
                require(it.count { c -> c==',' }==3)
                val (day, errors, hints, undos) = it.split(',')
                java.time.LocalDate.ofEpochDay(day.toLong())
                day.toLong() to Record(errors.toInt(), hints.toInt(), undos.toInt())
            }
            require(ratings.size==scores.size && daily.size==rows.size)
            require(ledger.distinctBy { it.key }.size == ledger.size)
            require(ratings.all { (level, score) -> level in old && score in 1..3 })
            val extra=p[challenges].orEmpty().split(';').filter(String::isNotEmpty)
            val results=extra.associate {
                val fields=it.split(',')
                require(fields.size==4)
                fields[0] to Record(fields[1].toInt(),fields[2].toInt(),fields[3].toInt())
            }
            require(results.size==extra.size)
            val attempt=p[activeAttempt]?.let { runCatching { Attempt.decode(it) }.getOrNull() }
            require(ledger.sumOf { it.coins.toLong() }>=0)
            val stock=(p[inventory]?:"0,0,0").split(',').map(String::toInt)
            require(stock.size==3 && stock.all { it>=0 })
            val modes=Mode.entries.mapNotNull { mode->p[modeKey(mode)]?.let { mode to ModeStats.decode(it) } }.toMap()
            return Wallet(v[0].toInt(),v[1],v[2].toInt(),v[3],v[4],v[5],
                v[6].toInt(),v[7].toInt(),v[8],ledger,old + ratings,daily,results,Piece.Classic,attempt,stock[0],stock[1],stock[2],modes,
                p[eventAttempts].orEmpty().split(";").mapNotNull { encoded ->
                    runCatching { Attempt.decode(encoded) }.getOrNull()
                }.associateBy { it.puzzle })
        } catch (e: RuntimeException) { throw IOException("Invalid progression data",e) }
    }
    override val rewards = store.data.map(::wallet)
    override suspend fun update(change: (Wallet)->Wallet) {
        store.edit { p ->
            val before = wallet(p)
            val after = change(before)
            if (before != after) write(p,after)
        }
    }
    private fun write(p: MutablePreferences, w: Wallet) {
        p.remove(shape)
        p[inventory]=listOf(w.shields,w.erasers,w.revives).joinToString(",")
        for(mode in Mode.entries) w.modes[mode]?.let { p[modeKey(mode)]=it.encode() } ?: p.remove(modeKey(mode))
        p[challenges]=w.challengeBest.entries.joinToString(";") { (key,r) ->
            "$key,${r.mistakes},${r.hints},${r.undos}"
        }
        p[dailyResults] = w.dailyBest.entries.joinToString(";") { (day,r) ->
            "$day,${r.mistakes},${r.hints},${r.undos}"
        }
        p.remove(legacyStats)
        p[eventAttempts]=w.eventSaves.values.joinToString(";") { it.encode() }
        if(w.attempt==null) p.remove(activeAttempt) else p[activeAttempt]=w.attempt.encode()
        p[stats] = listOf(w.hints,w.lastLogin,w.streak,w.escapes,w.errors,
            w.used,w.run,w.longest,w.playedMs).joinToString(",")
        p[awards] = w.ledger.joinToString(";") { "${it.key},${it.day},${it.coins},${it.hints}"+(it.extra?.let { label->",$label" } ?: "") }
        p[stars] = w.ratings.entries.joinToString(";") { "${it.key}:${it.value}" }
    }
    override suspend fun clear(number: Int, record: Record) = finish(number,record,dev.arrowflow.domain.today(),false)
    override suspend fun finish(number: Int, record: Record, day: Long, daily: Boolean) {
        store.edit { prefs ->
            val updated=wallet(prefs).finish(number,record,day,daily)
            val id=if(daily) "daily-$day-${number-100}" else "flow-$number"
            write(prefs,if(updated.attempt?.puzzle==id) updated.copy(attempt=null) else updated)
            if (daily) return@edit
            prefs[key]=read(prefs).clear(number,record).records.joinToString(";") {
                "${it.mistakes},${it.hints},${it.undos}"
            }
        }
    }
}
