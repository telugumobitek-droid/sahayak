package com.sahayak.ai.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        AgentEntity::class,
        MemoryEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        ScheduledTaskEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SahayakDatabase : RoomDatabase() {
    abstract fun agentDao(): AgentDao
    abstract fun memoryDao(): MemoryDao
    abstract fun chatDao(): ChatDao
    abstract fun scheduledTaskDao(): ScheduledTaskDao

    companion object {
        @Volatile
        private var INSTANCE: SahayakDatabase? = null

        fun getInstance(context: Context): SahayakDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SahayakDatabase::class.java,
                    "sahayak.db"
                )
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                val instance = getInstance(context)
                                if (instance.agentDao().count() == 0) {
                                    val agentId = instance.agentDao().insert(
                                        AgentEntity(
                                            name = "Sahayak",
                                            role = "General AI Assistant",
                                            instructions = "You are Sahayak, a helpful, concise, privacy-first AI assistant running completely offline on the user's Android phone. Answer clearly and accurately.",
                                            avatarColorHex = "#F59E0B"
                                        )
                                    )
                                    instance.chatDao().insertConversation(
                                        ConversationEntity(
                                            agentId = agentId,
                                            title = "Main Chat"
                                        )
                                    )
                                }
                            }
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
