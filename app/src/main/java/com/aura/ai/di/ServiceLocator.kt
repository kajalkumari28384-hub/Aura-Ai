package com.aura.ai.di

import android.content.Context
import com.aura.ai.agent.ActionExecutor
import com.aura.ai.agent.AgentEngine
import com.aura.ai.agent.CancelBus
import com.aura.ai.agent.ConfirmationManager
import com.aura.ai.agent.LocalPlanner
import com.aura.ai.ai.AiRepository
import com.aura.ai.core.data.UserPrefs
import com.aura.ai.core.security.CredentialStore
import com.aura.ai.core.util.AppLogger
import com.aura.ai.data.db.AppDatabase
import com.aura.ai.data.repo.ChatRepository
import com.aura.ai.data.repo.DocumentsRepository
import com.aura.ai.data.repo.MemoryRepository
import com.aura.ai.data.repo.PromptRepository
import com.aura.ai.save.DocumentSaver
import com.aura.ai.voice.VoiceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Manual dependency container (no Hilt/Koin) — small, explicit, and easy to
 * audit. Everything is a process-wide singleton created once in [AuraApp].
 */
object ServiceLocator {

    private const val TAG = "ServiceLocator"

    lateinit var appContext: Context
        private set

    private var initialized = false
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var prefs: UserPrefs
        private set
    lateinit var credentials: CredentialStore
        private set
    lateinit var database: AppDatabase
        private set
    lateinit var aiRepository: AiRepository
        private set
    lateinit var documentSaver: DocumentSaver
        private set
    lateinit var documents: DocumentsRepository
        private set
    lateinit var chatRepository: ChatRepository
        private set
    lateinit var promptRepository: PromptRepository
        private set
    lateinit var memoryRepository: MemoryRepository
        private set
    lateinit var confirmationManager: ConfirmationManager
        private set
    lateinit var voiceManager: VoiceManager
        private set
    lateinit var actionExecutor: ActionExecutor
        private set
    lateinit var agentEngine: AgentEngine
        private set

    fun init(context: Context) {
        if (initialized) return
        val app = context.applicationContext
        appContext = app

        prefs = UserPrefs(app)
        credentials = CredentialStore(app)
        database = AppDatabase.get(app)
        aiRepository = AiRepository(prefs, credentials)
        documentSaver = DocumentSaver(app)
        documents = DocumentsRepository(app, database.documentDao())
        chatRepository = ChatRepository(app, database.chatDao(), prefs, documentSaver, documents)
        promptRepository = PromptRepository(database.promptDao())
        memoryRepository = MemoryRepository(database.memoryDao())
        confirmationManager = ConfirmationManager()
        voiceManager = VoiceManager(app, prefs, CancelBus)
        actionExecutor = ActionExecutor(
            context = app,
            cancelBus = CancelBus,
            confirmations = confirmationManager,
            documentSaver = documentSaver,
            documents = documents,
            prefs = prefs,
        )
        agentEngine = AgentEngine(
            ai = aiRepository,
            executor = actionExecutor,
            localPlanner = LocalPlanner(),
            prefs = prefs,
            voice = voiceManager,
        )

        // Voice utterances become agent instructions (voice mode).
        voiceManager.onUtterance = VoiceManager.UtteranceHandler { text ->
            AppLogger.i(TAG, "voice instruction: $text")
            agentEngine.submit(text, source = "voice")
        }

        // Resolve the active provider once at startup.
        appScope.launch {
            runCatching { aiRepository.refresh() }
                .onFailure { AppLogger.w(TAG, "provider refresh failed: ${it.message}") }
        }

        initialized = true
        AppLogger.i(TAG, "container initialised")
    }
}
