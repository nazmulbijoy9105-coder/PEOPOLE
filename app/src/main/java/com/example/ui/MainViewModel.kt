package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    val repository = MainRepository(application)

    // Observables
    val chatMessages: StateFlow<List<ChatMessage>> = repository.chatMessages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userAssessment: StateFlow<UserAssessment?> = repository.userAssessment
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val documents: StateFlow<List<DocumentStatus>> = repository.documents
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // UI States
    private val _isChatLoading = MutableStateFlow(false)
    val isChatLoading = _isChatLoading.asStateFlow()

    private val _callbackRequestSent = MutableStateFlow(false)
    val callbackRequestSent = _callbackRequestSent.asStateFlow()

    init {
        viewModelScope.launch {
            repository.initDefaultDocuments()
            val messages = repository.chatMessages.first()
            if (messages.isEmpty()) {
                repository.addMessage(
                    sender = "ai",
                    text = "Hello! Welcome to **Earth Solutions Visa Zone**! 🌍🎓\n\nI am your dedicated AI Study Abroad Consultant. Whether you are aiming for the **USA**, **UK**, **Canada**, **Australia**, or **Germany**, I can provide comprehensive advice on:\n\n• Admission criteria & CGPA/IELTS requirements\n• Funding, scholarships, and block accounts\n• Complete visa checklist & secure file processing\n\nTo begin, please fill out our **Visa Eligibility Calculator** on the 'Assessment' tab, or just ask me anything below!"
                )
            }
        }
    }

    fun sendMessage(text: String) {
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.addMessage("user", text)
            _isChatLoading.value = true
            val aiResponse = repository.queryGemini(text)
            repository.addMessage("ai", aiResponse)
            _isChatLoading.value = false
        }
    }

    fun clearChat() {
        viewModelScope.launch {
            repository.clearChat()
            repository.addMessage(
                sender = "ai",
                text = "Chat history has been reset. How can I help you today? Ask me about study visa requirements! 🤝"
            )
        }
    }

    fun saveAssessment(assessment: UserAssessment) {
        viewModelScope.launch {
            repository.saveAssessment(assessment)
            
            // Log submission in chat
            repository.addMessage(
                sender = "user",
                text = "Completed eligibility assessment for ${assessment.preferredCountry}. IELTS: ${assessment.languageScore}, Target: ${assessment.preferredIntake}."
            )
            
            _isChatLoading.value = true
            val prompt = """
                Hi! I just finished entering my study profile:
                - Name: ${assessment.fullName}
                - Academic Stage: ${assessment.degreeName}
                - SSC GPA: ${assessment.gpaSsc}, HSC/Univ GPA: ${assessment.gpaHsc}
                - Language Score: ${assessment.languageExam} (${assessment.languageScore})
                - Target: ${assessment.preferredCountry}
                - Preferred Service: ${assessment.chosenTier}
                
                Could you please analyze my eligibility for ${assessment.preferredCountry}, and give me 3 specific recommendations for my application?
            """.trimIndent()
            
            val response = repository.queryGemini(prompt)
            repository.addMessage("ai", response)
            _isChatLoading.value = false
        }
    }

    fun updateDocumentStatus(name: String, status: String, notes: String, fileName: String = "") {
        viewModelScope.launch {
            val doc = DocumentStatus(
                name = name,
                status = status,
                notes = notes,
                fileName = fileName,
                lastUpdated = System.currentTimeMillis()
            )
            repository.saveDocument(doc)
        }
    }

    fun sendCallbackRequest(fullName: String, phone: String, message: String) {
        viewModelScope.launch {
            _callbackRequestSent.value = true
            
            // Save profile details
            val current = repository.userAssessment.first() ?: UserAssessment()
            repository.saveAssessment(
                current.copy(fullName = fullName, phone = phone)
            )
            
            repository.addMessage("user", "Requested consultation callback. Contact: $phone.")
            
            _isChatLoading.value = true
            val prompt = "Hi, my name is $fullName, phone number is $phone. I requested a call back regarding study abroad: $message. Please acknowledge and summarize what standard/vanguard assistance we will get!"
            val response = repository.queryGemini(prompt)
            repository.addMessage("ai", response)
            _isChatLoading.value = false
        }
    }

    fun resetCallbackRequest() {
        _callbackRequestSent.value = false
    }
}
