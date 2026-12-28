package dev.arrowflow.data

import androidx.room.*
import dev.arrowflow.domain.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity
data class Save(@PrimaryKey val slot: Int = 1, val level: Int)

@Dao
interface SaveDao {
    @Query("SELECT * FROM Save WHERE slot = 1")
    fun observe(): Flow<Save?>
    @Upsert suspend fun write(save: Save)
}

@Database(entities = [Save::class], version = 1, exportSchema = false)
abstract class FlowDatabase : RoomDatabase() {
    abstract fun saves(): SaveDao
}

class LocalProgress(private val dao: SaveDao) : ProgressRepository {
    override val progress = dao.observe().map { PlayerProgress(it?.level ?: 1) }
    override suspend fun save(progress: PlayerProgress) = dao.write(Save(level = progress.level))
}