package dev.arrowflow.domain

import kotlinx.coroutines.flow.Flow

data class Record(val mistakes: Int, val hints: Int, val undos: Int) : Comparable<Record> {
    init { require(minOf(mistakes,hints,undos)>=0) }
    override fun compareTo(other: Record) =
        compareValuesBy(this,other,Record::mistakes,Record::hints,Record::undos)
}

// The prefix invariant makes skipped unlocks unrepresentable.
data class CampaignProgress(val records: List<Record> = emptyList()) {
    val unlocked get() = records.size+1

    fun clear(number: Int, record: Record): CampaignProgress {
        require(number in 1..unlocked)
        val old=records.getOrNull(number-1)
        if (old==null) return CampaignProgress(records+record)
        return if (record>=old) this else CampaignProgress(records.mapIndexed { index,best ->
            if (index==number-1) record else best
        })
    }
}

interface CampaignProgressRepository {
    val progress: Flow<CampaignProgress>
    suspend fun clear(number: Int, record: Record)
}
