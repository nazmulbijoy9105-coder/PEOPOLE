package com.example.data

import android.content.Context
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext

class MainRepository(private val context: Context) {
    private val db = AppDatabase.getDatabase(context)
    private val chatDao = db.chatDao()
    private val assessmentDao = db.assessmentDao()
    private val documentDao = db.documentDao()

    val chatMessages: Flow<List<ChatMessage>> = chatDao.getAllMessages()
    val userAssessment: Flow<UserAssessment?> = assessmentDao.getAssessmentFlow()
    val documents: Flow<List<DocumentStatus>> = documentDao.getAllDocuments()

    suspend fun saveAssessment(assessment: UserAssessment) = withContext(Dispatchers.IO) {
        assessmentDao.saveAssessment(assessment)
    }

    suspend fun saveDocument(doc: DocumentStatus) = withContext(Dispatchers.IO) {
        documentDao.saveDocument(doc)
    }

    suspend fun clearChat() = withContext(Dispatchers.IO) {
        chatDao.clearHistory()
    }

    suspend fun addMessage(sender: String, text: String) = withContext(Dispatchers.IO) {
        chatDao.insertMessage(ChatMessage(sender = sender, message = text))
    }

    suspend fun initDefaultDocuments() = withContext(Dispatchers.IO) {
        val currentDocs = documentDao.getAllDocuments().first()
        if (currentDocs.isEmpty()) {
            val defaults = listOf(
                DocumentStatus("Passport Information Page", "Not Started", "Must be valid for at least 12 months with empty visa pages."),
                DocumentStatus("Academic Certificates", "Not Started", "Official HSC/SSC/Bachelor certificate and transcripts."),
                DocumentStatus("English Language Test", "Not Started", "Official IELTS / TOEFL / PTE score card."),
                DocumentStatus("Statement of Purpose (SOP)", "Not Started", "Personal statement answering why, where, and what you study."),
                DocumentStatus("Sponsor Bank Solvency", "Not Started", "Bank statement of sponsor showing sufficient tuition and living funds."),
                DocumentStatus("Letters of Recommendation (LOR)", "Not Started", "Two reference letters from college professors or employers.")
            )
            documentDao.insertAll(defaults)
        }
    }

    suspend fun queryGemini(userPrompt: String): String = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext "Gemini API Key is not configured. Please use the Secrets panel in Google AI Studio to set your GEMINI_API_KEY."
        }

        // Fetch latest assessment profile to give contextual answer
        val profile = assessmentDao.getAssessmentDirect()
        val contextPrompt = if (profile != null) {
            """
            User Profile:
            - Student Name: ${profile.fullName}
            - Phone: ${profile.phone}
            - Academic Stage: ${profile.degreeName}
            - GPA SSC/HSC: ${profile.gpaSsc} / ${profile.gpaHsc}
            - Language Score: ${profile.languageExam} (${profile.languageScore})
            - Target Destination: ${profile.preferredCountry}
            - Preferred Intake: ${profile.preferredIntake}
            - Financial Budget: ${profile.budgetLevel}
            - Chosen Service Level: ${profile.chosenTier}
            """.trimIndent()
        } else {
            "No profile created yet."
        }

        val systemMessage = """
            You are the expert AI consultant for "Earth Solutions Visa Zone" (Earth Solutions ECG) in Panthapath, Dhaka, Bangladesh.
            Your role is to guide Bangladeshi students wanting to pursue high education abroad (USA, UK, Canada, Australia, Germany, Japan, Malaysia, Sweden, etc.).
            
            Provide highly scannable, practical, and customized responses using bullet points.
            
            Include our direct WhatsApp link/phone: +880 1535-778111 and office address (Panthapath, Dhaka) when giving consultancy.
            
            Our consultation packages are:
            - FREE: Basic counseling, document tracking, profile checking.
            - STANDARD: Dedicated WhatsApp shortlisting group, university search, visa checklist assistance, mock visa interview.
            - VANGUARD ELITE: Full comprehensive end-to-end file processing, premium SOP feedback, prompt portal tracking, scholarship search.
            
            Current student's context:
            $contextPrompt
            
            Be extremely encouraging, call them by name if known, explain visa conditions (like work permits, study visas, tuition ranges) clearly, and always offer an easy path to contact Earth Solutions consultants directly!
        """.trimIndent()

        val historyList = chatMessages.first()
        val apiContents = mutableListOf<GeminiContent>()

        // Take last 6 messages to stay within token limits & avoid lag
        val recentHistory = historyList.takeLast(6)
        recentHistory.forEach { msg ->
            apiContents.add(
                GeminiContent(
                    parts = listOf(GeminiPart(text = msg.message)),
                    role = if (msg.sender == "user") "user" else "model"
                )
            )
        }

        // Add user prompt
        apiContents.add(
            GeminiContent(
                parts = listOf(GeminiPart(text = userPrompt)),
                role = "user"
            )
        )

        val request = GeminiRequest(
            contents = apiContents,
            systemInstruction = GeminiContent(parts = listOf(GeminiPart(text = systemMessage)))
        )

        try {
            val response = RetrofitClient.service.generateContent(apiKey, request)
            response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text 
                ?: "Thank you for asking! I couldn't generate a text response, but please message our counselors on WhatsApp (+880 1535-778111) for immediate help."
        } catch (e: Exception) {
            "AI Assistant is currently offline. Details: ${e.message}. Please connect on WhatsApp (+880 1535-778111) or visit our Panthapath, Dhaka office!"
        }
    }
}
