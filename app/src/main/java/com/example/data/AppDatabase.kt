package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

// ==========================================
// 1. ENTITIES
// ==========================================

@Entity(tableName = "chat_messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val sender: String, // "user" or "ai"
    val message: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_assessments")
data class UserAssessment(
    @PrimaryKey val id: Int = 1, // Store a single user profile / assessment
    val fullName: String = "",
    val phone: String = "",
    val gpaSsc: String = "",
    val gpaHsc: String = "",
    val degreeName: String = "", // e.g., "HSC", "Bachelor's"
    val languageExam: String = "IELTS", // "IELTS", "TOEFL", "PTE", "Duolingo", "None"
    val languageScore: String = "",
    val preferredCountry: String = "USA",
    val preferredIntake: String = "Fall 2026",
    val budgetLevel: String = "Medium", // "Low", "Medium", "High"
    val chosenTier: String = "Free" // "Free", "Standard", "Vanguard"
)

@Entity(tableName = "document_statuses")
data class DocumentStatus(
    @PrimaryKey val name: String, // e.g., "Passport", "Academic Transcripts", "IELTS Certificate", "SOP", "Bank Solvency", "LORs"
    val status: String, // "Not Started", "In Progress", "Uploaded", "Verified"
    val notes: String = "",
    val fileName: String = "", // Simulated uploaded file name
    val lastUpdated: Long = System.currentTimeMillis()
)

// ==========================================
// 2. DAOS
// ==========================================

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun getAllMessages(): Flow<List<ChatMessage>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessage)

    @Query("DELETE FROM chat_messages")
    suspend fun clearHistory()
}

@Dao
interface AssessmentDao {
    @Query("SELECT * FROM user_assessments WHERE id = 1 LIMIT 1")
    fun getAssessmentFlow(): Flow<UserAssessment?>

    @Query("SELECT * FROM user_assessments WHERE id = 1 LIMIT 1")
    suspend fun getAssessmentDirect(): UserAssessment?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAssessment(assessment: UserAssessment)
}

@Dao
interface DocumentDao {
    @Query("SELECT * FROM document_statuses ORDER BY name ASC")
    fun getAllDocuments(): Flow<List<DocumentStatus>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDocument(doc: DocumentStatus)

    @Query("SELECT * FROM document_statuses WHERE name = :name LIMIT 1")
    suspend fun getDocumentByName(name: String): DocumentStatus?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(docs: List<DocumentStatus>)
}

// ==========================================
// 3. DATABASE
// ==========================================

@Database(
    entities = [ChatMessage::class, UserAssessment::class, DocumentStatus::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun assessmentDao(): AssessmentDao
    abstract fun documentDao(): DocumentDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "earth_solutions_db"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
