package com.example.data.local

import android.content.Context
import androidx.room.*
import com.example.data.DefaultRoutineData
import com.example.model.GeneratedRoutine
import com.example.model.RoutineAppState
import com.example.model.RoutineDraft
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Entity(tableName = "app_state")
data class AppStateEntity(
    @PrimaryKey val id: Int = 1,
    val stateJson: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "routine_drafts")
data class DraftEntity(
    @PrimaryKey val id: String,
    val name: String,
    val savedAt: String,
    val routineJson: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface RoutineDao {
    @Query("SELECT * FROM app_state WHERE id = 1")
    fun observeState(): Flow<AppStateEntity?>

    @Query("SELECT * FROM app_state WHERE id = 1")
    suspend fun getStateOnce(): AppStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertState(entity: AppStateEntity)

    @Query("SELECT * FROM routine_drafts ORDER BY createdAt ASC")
    fun observeDrafts(): Flow<List<DraftEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDraft(draft: DraftEntity)

    @Query("DELETE FROM routine_drafts WHERE id = :id")
    suspend fun deleteDraftById(id: String)

    @Query("DELETE FROM routine_drafts")
    suspend fun clearDrafts()
}

@Database(entities = [AppStateEntity::class, DraftEntity::class], version = 1, exportSchema = false)
abstract class RoutineDatabase : RoomDatabase() {
    abstract fun routineDao(): RoutineDao

    companion object {
        @Volatile
        private var INSTANCE: RoutineDatabase? = null

        fun getInstance(context: Context): RoutineDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RoutineDatabase::class.java,
                    "madrasa_routine_v3.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class RoutineRepository(private val dao: RoutineDao) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val stateAdapter = moshi.adapter(RoutineAppState::class.java)
    private val routineAdapter = moshi.adapter(GeneratedRoutine::class.java)

    val stateFlow: Flow<RoutineAppState> = dao.observeState().map { entity ->
        if (entity == null) {
            DefaultRoutineData.createDefaultState()
        } else {
            runCatching { stateAdapter.fromJson(entity.stateJson) }
                .getOrNull()
                ?.let { sanitizeState(it) }
                ?: DefaultRoutineData.createDefaultState()
        }
    }

    val draftsFlow: Flow<List<RoutineDraft>> = dao.observeDrafts().map { list ->
        list.mapNotNull { entity ->
            runCatching { routineAdapter.fromJson(entity.routineJson) }.getOrNull()?.let { r ->
                RoutineDraft(id = entity.id, name = entity.name, savedAt = entity.savedAt, routine = r)
            }
        }
    }

    suspend fun ensureInitialized() = withContext(Dispatchers.IO) {
        if (dao.getStateOnce() == null) {
            saveState(DefaultRoutineData.createDefaultState())
        }
    }

    suspend fun saveState(state: RoutineAppState) = withContext(Dispatchers.IO) {
        val json = stateAdapter.toJson(state)
        dao.upsertState(AppStateEntity(id = 1, stateJson = json, updatedAt = System.currentTimeMillis()))
    }

    suspend fun saveDraft(draft: RoutineDraft, existingIds: List<String>) = withContext(Dispatchers.IO) {
        if (existingIds.size >= 6) {
            dao.deleteDraftById(existingIds.first())
        }
        val json = routineAdapter.toJson(draft.routine)
        dao.insertDraft(DraftEntity(id = draft.id, name = draft.name, savedAt = draft.savedAt, routineJson = json))
    }

    suspend fun deleteDraft(id: String) = withContext(Dispatchers.IO) {
        dao.deleteDraftById(id)
    }

    suspend fun clearDrafts() = withContext(Dispatchers.IO) {
        dao.clearDrafts()
    }

    fun exportBackupJson(state: RoutineAppState, drafts: List<RoutineDraft>): String {
        val full = state.copy(
            settings = state.settings.copy(lastBackupAt = System.currentTimeMillis()),
            drafts = drafts
        )
        return stateAdapter.indent("  ").toJson(full)
    }

    suspend fun importBackupJson(json: String): Result<RoutineAppState> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = stateAdapter.fromJson(json) ?: error("অকার্যকর ব্যাকআপ ফাইল")
            val sanitized = sanitizeState(parsed)
            saveState(sanitized.copy(drafts = emptyList()))
            dao.clearDrafts()
            sanitized.drafts.take(6).forEach { d ->
                dao.insertDraft(DraftEntity(id = d.id, name = d.name, savedAt = d.savedAt, routineJson = routineAdapter.toJson(d.routine)))
            }
            sanitized
        }
    }

    private fun sanitizeState(parsed: RoutineAppState): RoutineAppState {
        val def = DefaultRoutineData.createDefaultState()
        val profiles = parsed.settings.profiles.ifEmpty { def.settings.profiles }
        val classes = parsed.classes.ifEmpty { def.classes }
        val teachers = parsed.teachers.ifEmpty { def.teachers }
        val selected = if (classes.any { it.id == parsed.selectedAssignClass }) parsed.selectedAssignClass else classes.first().id
        return parsed.copy(
            settings = parsed.settings.copy(profiles = profiles),
            classes = classes,
            teachers = teachers,
            selectedAssignClass = selected
        )
    }
}
