package com.habitly.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import com.habitly.app.backup.Backup
import com.habitly.app.domain.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Entity(tableName = "app_state") data class StateRow(@PrimaryKey val id: Int = 1, val payload: String)
@Dao interface StateDao {
    @Query("SELECT * FROM app_state WHERE id = 1") suspend fun read(): StateRow?
    @Query("SELECT * FROM app_state WHERE id = 1") fun observe(): kotlinx.coroutines.flow.Flow<StateRow?>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun write(row: StateRow)
}
@Database(entities = [StateRow::class], version = 1, exportSchema = false)
abstract class HabitDatabase : RoomDatabase() { abstract fun state(): StateDao }
private val Context.settingsCache by preferencesDataStore("appearance")

/** One small offline aggregate: all financial/calendar changes commit in one SQLite transaction.
 * The append-only audit ledger and immutable historical snapshots are part of that same commit.
 */
class Repository(private val context: Context) {
    private val db = Room.databaseBuilder(context, HabitDatabase::class.java, "habitly.db").build()
    private fun parse(row: StateRow?) = row?.let { Backup.upgrade(Backup.json.decodeFromString(AppState.serializer(), it.payload)) } ?: AppState.fresh(LocalDate.now())
    val states = db.state().observe().map { parse(it) }.flowOn(Dispatchers.Default)
    val appearance = context.settingsCache.data.map { it[stringPreferencesKey("theme")] ?: "light" }
    suspend fun read(): AppState = withContext(Dispatchers.IO) { parse(db.state().read()) }
    fun timerTime() = TimerTime(System.currentTimeMillis(), android.os.SystemClock.elapsedRealtime(),
        android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1))
    suspend fun mutate(block: (AppState) -> AppState): AppState = db.withTransaction {
        val row = db.state().read()
        val old = parse(row)
        val next = block(Engine.settleTimer(old, timerTime(), LocalDate.now(), java.time.ZoneId.systemDefault()))
        check(next.balance >= 0)
        val payload = Backup.encode(next)
        if (row?.payload != payload) db.state().write(StateRow(payload = payload))
        next
    }
    suspend fun refresh() = mutate { Engine.advance(it, LocalDate.now()) }
    suspend fun preferences(p: Preferences) {
        mutate { it.copy(preferences = p) }
        context.settingsCache.edit { it[stringPreferencesKey("theme")] = p.theme }
    }
    suspend fun replace(s: AppState) {
        withContext(Dispatchers.Default) { Backup.validate(s) }
        db.withTransaction { db.state().write(StateRow(payload = Backup.encode(s))) }
        context.settingsCache.edit { it[stringPreferencesKey("theme")] = s.preferences.theme }
    }
}
