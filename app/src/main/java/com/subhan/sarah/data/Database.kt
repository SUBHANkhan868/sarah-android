package com.subhan.sarah.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** role = "user" | "assistant" | "system" (system = errors / notices, never sent to Gemini). */
@Entity(tableName = "messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

/** A durable fact Sarah remembers about Subhan (preferences, people, routines...). */
@Entity(tableName = "memory", indices = [Index(value = ["key"], unique = true)])
data class MemoryFact(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val key: String,
    val value: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM (SELECT * FROM messages ORDER BY id DESC LIMIT 300) ORDER BY id ASC")
    fun observeAll(): Flow<List<ChatMessage>>

    @Query("SELECT * FROM (SELECT * FROM messages WHERE role != 'system' ORDER BY id DESC LIMIT :limit) ORDER BY id ASC")
    suspend fun recent(limit: Int): List<ChatMessage>

    @Insert
    suspend fun insert(message: ChatMessage): Long

    @Query("DELETE FROM messages")
    suspend fun clear()
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<MemoryFact>>

    @Query("SELECT * FROM memory ORDER BY updatedAt DESC")
    suspend fun all(): List<MemoryFact>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(fact: MemoryFact)

    @Query("DELETE FROM memory WHERE `key` = :key")
    suspend fun deleteByKey(key: String)

    @Query("DELETE FROM memory WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM memory")
    suspend fun clear()
}

@Database(entities = [ChatMessage::class, MemoryFact::class], version = 1, exportSchema = false)
abstract class SarahDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun memoryDao(): MemoryDao

    companion object {
        fun build(context: Context): SarahDatabase =
            Room.databaseBuilder(context.applicationContext, SarahDatabase::class.java, "sarah.db").build()
    }
}

class SarahRepository(db: SarahDatabase) {
    private val chat = db.chatDao()
    private val memory = db.memoryDao()

    fun observeMessages(): Flow<List<ChatMessage>> = chat.observeAll()
    suspend fun addMessage(role: String, text: String) = chat.insert(ChatMessage(role = role, text = text))
    suspend fun recentMessages(limit: Int = 30): List<ChatMessage> = chat.recent(limit)
    suspend fun clearChat() = chat.clear()

    fun observeMemory(): Flow<List<MemoryFact>> = memory.observeAll()
    suspend fun allMemory(): List<MemoryFact> = memory.all()

    suspend fun remember(key: String, value: String) {
        val k = normalizeKey(key)
        if (k.isBlank() || value.isBlank()) return
        memory.upsert(MemoryFact(key = k, value = value.trim()))
    }

    suspend fun forget(key: String) = memory.deleteByKey(normalizeKey(key))
    suspend fun deleteMemory(id: Long) = memory.deleteById(id)
    suspend fun clearMemory() = memory.clear()

    private fun normalizeKey(key: String): String =
        key.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
}
