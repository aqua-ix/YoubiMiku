package companion.database

import androidx.room.*

@Entity(indices = [Index(value = ["characterId", "id"])])
data class Message(
    val characterId: String,
    val mine: Boolean,
    val body: String,
    @PrimaryKey(autoGenerate = true) val id: Long = 0
)

@Entity
data class Progress(@PrimaryKey val characterId: String, val points: Int, val day: String, val talks: Int)

// Exists only between the destination commit and cleanup of the source database.
@Entity
data class PendingCleanup(@PrimaryKey val source: String, val characterId: String)

data class HistoryCount(val characterId: String, val total: Int)

@Dao
abstract class CompanionDao {
    @Query("SELECT * FROM Message WHERE characterId = :characterId ORDER BY id")
    abstract suspend fun history(characterId: String): List<Message>

    @Query("SELECT * FROM Progress WHERE characterId = :characterId")
    abstract suspend fun progress(characterId: String): Progress?

    @Query("SELECT characterId, COUNT(*) AS total FROM Message GROUP BY characterId")
    abstract suspend fun counts(): List<HistoryCount>

    @Query("DELETE FROM Message")
    abstract suspend fun clearAll()

    @Query("DELETE FROM Message WHERE characterId = :characterId")
    abstract suspend fun clear(characterId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM PendingCleanup WHERE source = :source)")
    abstract suspend fun pending(source: String): Boolean

    @Query("DELETE FROM PendingCleanup WHERE source = :source")
    abstract suspend fun finish(source: String)

    @Insert protected abstract suspend fun mark(value: PendingCleanup)
    @Insert protected abstract suspend fun insertMessages(rows: List<Message>)
    @Upsert protected abstract suspend fun save(value: Progress)

    @Transaction
    open suspend fun append(messages: List<Message>, progress: Progress) {
        require(messages.isNotEmpty() && messages.all { it.characterId == progress.characterId })
        insertMessages(messages)
        save(progress)
    }

    @Transaction
    open suspend fun importOnce(source: String, characterId: String, rows: List<Message>) {
        if (pending(source)) return
        require(rows.all { it.characterId == characterId })
        insertMessages(rows)
        mark(PendingCleanup(source, characterId))
    }
}

@Database(entities = [Message::class, Progress::class, PendingCleanup::class], version = 1)
@ConstructedBy(CompanionDatabaseConstructor::class)
abstract class CompanionDatabase : RoomDatabase() {
    abstract fun dao(): CompanionDao
}

@Suppress("KotlinNoActualForExpect")
expect object CompanionDatabaseConstructor : RoomDatabaseConstructor<CompanionDatabase> {
    override fun initialize(): CompanionDatabase
}
