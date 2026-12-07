package com.cefrspeakingcoach.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.cefrspeakingcoach.app.ui.theme.CEFRSpeakingCoachTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class SessionStore(context: Context) {
    // Respaldo: este archivo esta en la lista de INCLUSION de
    // backup_rules.xml y de las dos secciones de data_extraction_rules.xml.
    // Unas prefs NUEVAS hay que agregarlas ahi tambien, o no se respaldan
    // y nadie se entera hasta que alguien restaure.
    private val prefs = context.getSharedPreferences("cefr_sessions", Context.MODE_PRIVATE)

    fun saveSession(session: PracticeSession) {
        val sessions = getSessions().toMutableList()
        if (sessions.any { it.id == session.id }) return

        sessions.add(0, session)

        val arr = JSONArray()
        sessions.take(300).forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("createdAt", s.createdAt)
                    put("level", s.level)
                    put("category", s.category)
                    put("prompt", s.prompt)
                    put("transcript", s.transcript)
                    put("spokenSeconds", s.spokenSeconds)
                    put("wordCount", s.wordCount)
                    put("wpm", s.wpm)
                    put("fillerCount", s.fillerCount)
                    put("ai", s.ai?.toJson())
                }
            )
        }

        prefs.edit().putString("sessions_json", arr.toString()).apply()
    }

    fun replaceAll(sessions: List<PracticeSession>) {
        val arr = JSONArray()
        sessions.take(300).forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("createdAt", s.createdAt)
                    put("level", s.level)
                    put("category", s.category)
                    put("prompt", s.prompt)
                    put("transcript", s.transcript)
                    put("spokenSeconds", s.spokenSeconds)
                    put("wordCount", s.wordCount)
                    put("wpm", s.wpm)
                    put("fillerCount", s.fillerCount)
                    put("ai", s.ai?.toJson())
                }
            )
        }
        prefs.edit().putString("sessions_json", arr.toString()).apply()
    }

    fun getSessions(): List<PracticeSession> {
        val raw = prefs.getString("sessions_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        PracticeSession(
                            id = o.getString("id"),
                            createdAt = o.getLong("createdAt"),
                            level = o.getString("level"),
                            category = o.getString("category"),
                            prompt = o.getString("prompt"),
                            transcript = o.getString("transcript"),
                            spokenSeconds = o.getInt("spokenSeconds"),
                            wordCount = o.getInt("wordCount"),
                            wpm = o.getInt("wpm"),
                            fillerCount = o.optInt("fillerCount", 0),
                            ai = o.optJSONObject("ai")?.toAiFeedback()
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

private fun AiFeedback.toJson(): JSONObject {
    return JSONObject().apply {
        put("overall", overall)
        put("cefr_level_estimate", cefr_level_estimate)
        put(
            "scores",
            JSONObject().apply {
                put("fluency", scores.fluency)
                put("grammar", scores.grammar)
                put("vocabulary", scores.vocabulary)
                put("coherence", scores.coherence)
            }
        )
        put("strengths", JSONArray(strengths))
        put("improvements", JSONArray(improvements))
        put("corrected_version", corrected_version)
    }
}

private fun JSONObject.toAiFeedback(): AiFeedback {
    val scoresObj = getJSONObject("scores")
    return AiFeedback(
        overall = getInt("overall"),
        cefr_level_estimate = getString("cefr_level_estimate"),
        scores = AiScores(
            fluency = scoresObj.getInt("fluency"),
            grammar = scoresObj.getInt("grammar"),
            vocabulary = scoresObj.getInt("vocabulary"),
            coherence = scoresObj.getInt("coherence")
        ),
        strengths = optJSONArray("strengths")?.let { arr ->
            List(arr.length()) { i -> arr.getString(i) }
        } ?: emptyList(),
        improvements = optJSONArray("improvements")?.let { arr ->
            List(arr.length()) { i -> arr.getString(i) }
        } ?: emptyList(),
        corrected_version = optString("corrected_version", "")
    )
}

/**
 * Capa B del reconocimiento en las sesiones por nivel: reiniciar el reconocedor
 * y acumular cuando el motor cierra la frase por su cuenta.
 *
 * EN TRUE, y medido, no supuesto. La capa A sola no alcanza: en un Samsung, con
 * las tres ventanas de silencio puestas, una pausa de 3 segundos cerraba la
 * frase igual ("my best friend is Daniel", final COMPLETED a los pocos
 * segundos). El motor de ese telefono ignora los extras, que es el caso conocido
 * y la razon por la que esta capa existe.
 *
 * Con esto en true la captura dura hasta que el alumno pulsa detener o se acaba
 * el tiempo. El tiempo hablado se ancla una sola vez en beginCapture(), y el
 * texto se ensambla con merge por prefijo y dedup, asi que los reinicios no
 * descuadran ni el WPM ni la transcripcion.
 *
 * Ver la nota sobre reconocimiento de voz en GUIA_PASOS.md.
 */
private const val SESSION_RESTART_ON_FINALIZE = true

class MainActivity : ComponentActivity() {
    private lateinit var settingsStore: AppSettingsStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsStore = AppSettingsStore(applicationContext)

        setContent {
            val settings by settingsStore.settings.collectAsState()
            val darkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            CEFRSpeakingCoachTheme(darkTheme = darkTheme) {
                MaterialTheme(
                    colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()
                ) {
                    MainScreen(settingsStore = settingsStore)
                }
            }
        }
    }
}

@Composable
fun MainScreen(
    settingsStore: AppSettingsStore
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionStore = remember { SessionStore(context) }
    val reminderManager = remember { DailyReminderManager(context) }
    val promptStore = remember { PromptStore(context) }
    val languageStore = remember { UiLanguageStore(context) }

    val settings by settingsStore.settings.collectAsState()

    var currentScreen by remember { mutableStateOf(DrawerScreen.HOME) }

    // El idioma de las pantallas de ajustes vive aqui y no dentro de cada una,
    // porque la barra superior del drawer tambien tiene que seguirlo. Con el
    // estado metido en la pantalla, la barra se quedaba en ingles encima de un
    // titulo en espanol.
    var uiLanguage by remember { mutableStateOf(languageStore.language) }
    val onUiLanguageChange: (UiLanguage) -> Unit = { next ->
        uiLanguage = next
        languageStore.language = next
    }

    var selectedLevel by remember { mutableStateOf("A1") }
    var selectedHistorySession by remember { mutableStateOf<PracticeSession?>(null) }
    var savedPromptsLevelFilter by remember { mutableStateOf("All") }

    var selectedCategory by remember { mutableStateOf(promptStore.getSelectedCategory(selectedLevel)) }
    var currentPrompt by remember { mutableStateOf<PromptItem?>(null) }
    var savedPromptsVersion by remember { mutableIntStateOf(0) }

    var isRecording by remember { mutableStateOf(false) }
    var isEvaluating by remember { mutableStateOf(false) }
    var isRefreshingPrompt by remember { mutableStateOf(false) }

    // Una transcripcion se evalua UNA vez. Sin esto, cada toque extra
    // guardaba otra sesion identica en el historial: el id sale de
    // System.currentTimeMillis(), asi que el dedup de SessionStore —que
    // compara por id— no disparaba nunca. Y dos copias del mismo discurso
    // desvian el promedio de Progress y el criterio que elige Practice Plan.
    var alreadyEvaluated by remember { mutableStateOf(false) }

    // Se pidio detener y se esta esperando el ultimo final del motor. El
    // microfono ya esta cerrado pero el texto todavia puede crecer, asi que
    // evaluar aqui seria evaluar una transcripcion a medias.
    var isFinishingCapture by remember { mutableStateOf(false) }

    // Quien pidio detener: el temporizador o el alumno. Antes el final de la
    // captura era sincrono y el "Time's up" se escribia despues; ahora llega
    // por onEnded, asi que el motivo hay que recordarlo.
    var stoppedByTimeout by remember { mutableStateOf(false) }

    // El motor confirmo que abrio el microfono en esta captura. Hasta que lo
    // haga, la pantalla dice "Starting...", no "Listening...".
    var engineReady by remember { mutableStateOf(false) }
    var transcript by remember { mutableStateOf("") }
    var liveTranscript by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<AiFeedback?>(null) }
    var aiError by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf("Ready") }

    var spokenSeconds by remember { mutableIntStateOf(0) }
    var totalSeconds by remember { mutableIntStateOf(60) }
    var timeLeft by remember { mutableIntStateOf(60) }

    var recordingStartMs by remember { mutableLongStateOf(0L) }
    var sessions by remember { mutableStateOf(sessionStore.getSessions()) }

    var activeRecordToken by remember { mutableIntStateOf(0) }
    var evaluationJob by remember { mutableStateOf<Job?>(null) }

    val savedPrompts = remember(savedPromptsVersion) {
        promptStore.getFavoritePrompts()
    }

    val speechCapture = remember(context) {
        SpeechCapture(
            context = context,
            restartOnFinalize = SESSION_RESTART_ON_FINALIZE,
            onTextChanged = { texto ->
                // Los dos, siempre. analyzeSpeech usa transcript y solo cae a
                // liveTranscript si esta vacio; el reconocedor viejo escribia
                // transcript una sola vez, con el PRIMER parcial, asi que un
                // final vacio dejaba al alumno con nota por sus primeras
                // palabras. Manteniendo los dos al dia, eso no puede pasar.
                transcript = texto
                liveTranscript = texto
            },
            onListeningChanged = { escuchando ->
                // Solo el primer READY de la captura. Los reinicios de la capa
                // B tambien pasan por aqui, y con el hueco ya en el orden de los
                // 200 ms cambiar el texto en cada uno seria un parpadeo cada
                // pocos segundos. El hueco de cada reinicio sigue quedando en la
                // traza, que es donde se mide.
                if (escuchando && !engineReady) {
                    engineReady = true
                    if (isRecording) statusText = "Listening..."
                }
            },
            onFinishingChanged = { esperando -> isFinishingCapture = esperando },
            onEnded = { resultado ->
                // El microfono esta cerrado. La pantalla tiene que reflejarlo:
                // sin esto el boton seguiria en modo grabacion y el temporizador
                // corriendo, y el alumno hablaria a la nada.
                isRecording = false
                spokenSeconds = ((SystemClock.elapsedRealtime() - recordingStartMs) / 1000L)
                    .toInt().coerceAtLeast(0)
                timeLeft = (totalSeconds - spokenSeconds).coerceAtLeast(0)

                if (resultado.hasText) {
                    transcript = resultado.text
                    liveTranscript = resultado.text
                }

                statusText = when (resultado.end) {
                    SpeechCaptureEnd.STOPPED ->
                        if (stoppedByTimeout) "Time's up" else "Stopped"

                    // Hubo pausa larga PERO hay texto: no es un fallo, es un
                    // turno que se cerro. Decirle "no se detecto voz" a alguien
                    // que acaba de hablar es la otra forma de mentir.
                    SpeechCaptureEnd.SILENCE ->
                        if (resultado.hasText) "Long pause - turn ended. Evaluate, or record again."
                        else "No speech detected"

                    SpeechCaptureEnd.FAILED ->
                        if (resultado.hasText) "Microphone stopped - your words were kept."
                        else "Microphone error"

                    SpeechCaptureEnd.COMPLETED ->
                        if (resultado.hasText) "Finished. Evaluate, or record again."
                        else "No speech detected"
                }
            }
        )
    }

    DisposableEffect(speechCapture) {
        onDispose { speechCapture.release() }
    }

    fun durationForLevel(level: String): Int {
        return when (level) {
            "A1" -> 60
            "A2" -> 75
            "B1" -> 90
            "B2" -> 105
            "C1" -> 120
            "C2" -> 135
            else -> 60
        }
    }

    fun nextLocalPrompt(level: String, category: String): PromptItem {
        val prompt = PromptRepository.getRandomPrompt(
            level = level,
            category = category.takeUnless { it == "All" },
            excludedIds = promptStore.getRecentPromptIds(level).toSet()
        )
        promptStore.pushRecentPrompt(level, prompt.id)
        return prompt
    }

    fun clearSessionDataPreservePrompt() {
        speechCapture.cancel()
        speechCapture.clear()

        evaluationJob?.cancel()
        evaluationJob = null

        isRecording = false
        isEvaluating = false
        isRefreshingPrompt = false
        alreadyEvaluated = false
        isFinishingCapture = false
        stoppedByTimeout = false
        engineReady = false
        transcript = ""
        liveTranscript = ""
        spokenSeconds = 0
        timeLeft = totalSeconds
        feedback = null
        aiError = null
        statusText = "Ready"
    }

    fun stopRecordingNow() {
        if (!isRecording) return
        // No tocamos isRecording ni el estado aqui: stop() termina la captura y
        // onEnded deja la pantalla coherente, por el mismo camino que cualquier
        // otro final. Un solo sitio donde se apaga la grabacion.
        speechCapture.stop()
    }

    LaunchedEffect(isRecording, activeRecordToken) {
        if (isRecording) {
            while (isRecording && timeLeft > 0) {
                delay(200)
                val elapsedSec = ((SystemClock.elapsedRealtime() - recordingStartMs) / 1000L).toInt()
                spokenSeconds = elapsedSec.coerceAtLeast(0)
                timeLeft = (totalSeconds - elapsedSec).coerceAtLeast(0)

                if (timeLeft <= 0 && isRecording) {
                    // Mismo camino que el boton: stop() espera el final y
                    // onEnded deja la pantalla coherente. El "Time's up" lo
                    // pone onEnded, porque ahora llega despues.
                    stoppedByTimeout = true
                    speechCapture.stop()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        totalSeconds = durationForLevel(selectedLevel)
        val available = PromptRepository.getCategories(selectedLevel)
        val savedCategory = promptStore.getSelectedCategory(selectedLevel)
        selectedCategory = if (savedCategory in available) savedCategory else "All"

        if (currentPrompt == null) {
            currentPrompt = nextLocalPrompt(selectedLevel, selectedCategory)
        }
    }

    fun beginCapture() {
        activeRecordToken += 1
        transcript = ""
        liveTranscript = ""
        feedback = null
        aiError = null
        alreadyEvaluated = false
        isFinishingCapture = false
        stoppedByTimeout = false
        engineReady = false
        spokenSeconds = 0
        timeLeft = totalSeconds
        // Se marca UNA vez, al empezar. Con la capa B encendida el reconocedor
        // se reinicia por dentro varias veces, pero esto no se mueve, asi que
        // "Spoken" sigue contando desde el principio y el WPM sale sobre el
        // tiempo real de la sesion.
        recordingStartMs = SystemClock.elapsedRealtime()
        isRecording = true
        // No "Listening..." todavia: el motor aun no ha abierto el microfono.
        // Decirlo antes de tiempo es invitar al alumno a hablarle a un microfono
        // cerrado, y esas primeras palabras no las recupera nadie.
        statusText = "Starting..."
        speechCapture.start()
    }

    val recordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginCapture()
        } else {
            aiError = "Microphone permission denied."
            statusText = "Permission denied"
        }
    }

    fun toggleRecording() {
        if (isRecording) {
            stopRecordingNow()
            return
        }

        val permissionCheck =
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)

        if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
            beginCapture()
        } else {
            recordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun analyzeSpeech(saveToHistory: Boolean = true) {
        val finalTranscript = (transcript.ifBlank { liveTranscript }).trim()
        if (finalTranscript.isBlank() || isEvaluating || isRefreshingPrompt) {
            if (finalTranscript.isBlank()) {
                aiError = "Please record some speech first."
            }
            return
        }

        isEvaluating = true
        aiError = null
        // La nota anterior se va ANTES de pedir la nueva. Si esta evaluacion
        // falla o se cancela, la pantalla no puede quedar mostrando una
        // calificacion que no corresponde a esta transcripcion.
        feedback = null
        statusText = "Evaluating..."

        evaluationJob?.cancel()
        evaluationJob = scope.launch {
            try {
                val words = finalTranscript.split("\\s+".toRegex()).filter { it.isNotBlank() }
                val wordCount = words.size
                val calculatedWpm = if (spokenSeconds > 0) (wordCount * 60 / spokenSeconds) else 0

                val result = FirebaseAiGateway.evaluateSpeaking(
                    targetLevel = currentPrompt?.level ?: selectedLevel,
                    prompt = currentPrompt?.text ?: "",
                    transcript = finalTranscript,
                    wpm = calculatedWpm,
                    spokenSeconds = spokenSeconds
                )

                feedback = result
                statusText = "Evaluation complete"
                alreadyEvaluated = true

                // isEvaluating NO se apaga aqui. Debajo hay un guardado en
                // Firestore que suspende, y apagarlo antes reactivaba el boton
                // Evaluate mientras este mismo trabajo seguia vivo: el siguiente
                // toque lo cancelaba y salia "StandaloneCoroutine was
                // cancelled". Se apaga en el finally, cuando de verdad termino.
                val session = PracticeSession(
                    id = System.currentTimeMillis().toString(),
                    createdAt = System.currentTimeMillis(),
                    level = currentPrompt?.level ?: selectedLevel,
                    category = currentPrompt?.category ?: selectedCategory,
                    prompt = currentPrompt?.text ?: "",
                    transcript = finalTranscript,
                    spokenSeconds = spokenSeconds,
                    wordCount = wordCount,
                    wpm = calculatedWpm,
                    fillerCount = 0,
                    ai = result
                )

                // Primero lo local, que es sincrono y no puede colgarse.
                // La calibracion no guarda: sus pruebas no son practica del
                // alumno y ensuciarian el historial y las medias de Progress.
                if (saveToHistory) {
                    sessionStore.saveSession(session)
                    sessions = sessionStore.getSessions()
                }
                return@launch
            } catch (e: CancellationException) {
                // Cancelar es una operacion normal, no un fallo. Relanzarla es
                // lo que exige la concurrencia estructurada; atraparla como una
                // excepcion mas es lo que ponia un error rojo en pantalla.
                throw e
            } catch (e: Exception) {
                aiError = e.message ?: "Analysis failed"
                statusText = "Evaluation failed"
            } finally {
                isEvaluating = false

                // Solo si el handle sigue apuntando a ESTE trabajo. Un trabajo
                // cancelado termina despues de que el siguiente ya se registro,
                // y sin esta comprobacion borraria el handle del nuevo.
                if (evaluationJob === coroutineContext[Job]) {
                    evaluationJob = null
                }
            }
        }
    }

    /**
     * SOLO DEBUG. Evalua un texto pegado a mano, sin pasar por el reconocedor.
     *
     * Existe porque medir el evaluador con la voz no se puede: dos lecturas del
     * mismo texto dan transcripciones distintas, asi que al cambiar algo del
     * prompt no hay forma de saber si la nota cambio por el cambio o por la
     * grabacion. Con la entrada fija, una variable a la vez vuelve a significar
     * algo.
     *
     * Va por el MISMO camino que una evaluacion real — mismo prompt, mismo
     * modelo, misma corrutina — porque lo que se quiere medir es el evaluador
     * tal como lo llama la app. Lo unico que cambia es que no se guarda.
     */
    fun runCalibration(text: String, seconds: Int) {
        if (isRecording || isEvaluating || isRefreshingPrompt) return
        transcript = text.trim()
        liveTranscript = ""
        spokenSeconds = seconds
        feedback = null
        alreadyEvaluated = false
        analyzeSpeech(saveToHistory = false)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && settings.dailyReminderEnabled) {
            reminderManager.scheduleDailyReminder(settings.reminderHour, settings.reminderMinute)
        }
    }

    LaunchedEffect(settings.dailyReminderEnabled, settings.reminderHour, settings.reminderMinute) {
        if (settings.dailyReminderEnabled) {
            if (reminderManager.hasNotificationPermission()) {
                reminderManager.scheduleDailyReminder(settings.reminderHour, settings.reminderMinute)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            reminderManager.cancelDailyReminder()
        }
    }

    AppDrawerShell(
        selectedScreen = currentScreen,
        onScreenChange = {
            currentScreen = it
            if (it != DrawerScreen.HISTORY) {
                selectedHistorySession = null
            }
        },
        uiLanguage = uiLanguage,
        homeContent = {
            HomeScreenV2(
                selectedLevel = selectedLevel,
                onLevelChange = { level ->
                    selectedLevel = level
                    val available = PromptRepository.getCategories(level)
                    val savedCategory = promptStore.getSelectedCategory(level)
                    selectedCategory = if (savedCategory in available) savedCategory else "All"
                    totalSeconds = durationForLevel(level)
                    currentPrompt = nextLocalPrompt(level, selectedCategory)
                    clearSessionDataPreservePrompt()
                },
                onStart = {
                    if (currentPrompt == null) {
                        currentPrompt = nextLocalPrompt(selectedLevel, selectedCategory)
                    }
                    clearSessionDataPreservePrompt()
                    currentScreen = DrawerScreen.SESSION
                }
            )
        },
        sessionContent = {
            val finalTranscript = transcript.ifBlank { liveTranscript }.trim()
            val words = finalTranscript.split("\\s+".toRegex()).filter { it.isNotBlank() }
            val wordCount = wordCount(words)
            val calculatedWpm = if (spokenSeconds > 0) (wordCount * 60 / spokenSeconds) else 0
            val categories = PromptRepository.getCategories(selectedLevel)

            SessionScreen(
                state = SessionScreenState(
                    level = currentPrompt?.level ?: selectedLevel,
                    promptCategory = currentPrompt?.category ?: selectedCategory,
                    promptText = currentPrompt?.text ?: "No prompt available.",
                    totalSeconds = totalSeconds,
                    timeLeft = timeLeft,
                    isRecording = isRecording,
                    isFinishingCapture = isFinishingCapture,
                    statusText = statusText,
                    liveTranscript = liveTranscript,
                    finalTranscript = finalTranscript,
                    spokenSeconds = spokenSeconds,
                    wordCount = wordCount,
                    wpm = calculatedWpm,
                    aiLoading = isEvaluating,
                    promptRefreshLoading = isRefreshingPrompt,
                    aiError = aiError,
                    aiResult = feedback,
                    canEvaluate = finalTranscript.isNotBlank() && !isRecording &&
                        !isFinishingCapture && !isEvaluating && !isRefreshingPrompt &&
                        !alreadyEvaluated,
                    alreadyEvaluated = alreadyEvaluated,
                    engineLabel = "Default",
                    speechDetected = liveTranscript.isNotBlank(),
                    availableCategories = categories,
                    selectedCategory = selectedCategory,
                    isFavoritePrompt = currentPrompt?.let { promptStore.isFavorite(it) } == true
                ),
                onToggleRecording = { toggleRecording() },
                onEvaluate = { analyzeSpeech() },
                onCalibrate = { texto, segundos -> runCalibration(texto, segundos) },
                onNewPrompt = {
                    // Misma guarda que onSelectCategory y onRefreshPromptAi. Sin
                    // ella, cambiar de prompt a media evaluacion la cancelaba.
                    if (!isRecording && !isEvaluating && !isRefreshingPrompt) {
                        currentPrompt = nextLocalPrompt(selectedLevel, selectedCategory)
                        clearSessionDataPreservePrompt()
                    }
                },
                onRefreshPromptAi = {
                    if (!isEvaluating && !isRefreshingPrompt) {
                        scope.launch {
                            isRefreshingPrompt = true
                            aiError = null
                            statusText = "Refreshing prompt..."
                            try {
                                val prompts = FirebaseAiGateway.generatePromptBank(selectedLevel, 1)
                                val aiPrompt = prompts.firstOrNull()?.let { prompt ->
                                    val stableId = "ai_${selectedLevel}_${prompt.text.hashCode()}"
                                    prompt.copy(
                                        id = stableId,
                                        level = selectedLevel,
                                        category = prompt.category.ifBlank { selectedCategory },
                                        source = PromptSource.AI
                                    )
                                }

                                currentPrompt = if (aiPrompt != null) {
                                    promptStore.pushRecentPrompt(selectedLevel, aiPrompt.id)
                                    aiPrompt
                                } else {
                                    nextLocalPrompt(selectedLevel, selectedCategory)
                                }
                                clearSessionDataPreservePrompt()
                            } catch (_: Exception) {
                                currentPrompt = nextLocalPrompt(selectedLevel, selectedCategory)
                                clearSessionDataPreservePrompt()
                            } finally {
                                isRefreshingPrompt = false
                                statusText = "Ready"
                            }
                        }
                    }
                },
                onBack = {
                    stopRecordingNow()
                    currentScreen = DrawerScreen.HOME
                },
                onOpenHistory = { currentScreen = DrawerScreen.HISTORY },
                onOpenProgress = { currentScreen = DrawerScreen.PROGRESS },
                onSelectCategory = { category ->
                    if (!isRecording && !isEvaluating && !isRefreshingPrompt) {
                        selectedCategory = category
                        promptStore.setSelectedCategory(selectedLevel, category)
                        currentPrompt = nextLocalPrompt(selectedLevel, category)
                        clearSessionDataPreservePrompt()
                    }
                },
                onToggleFavorite = {
                    currentPrompt?.let { prompt ->
                        promptStore.toggleFavorite(prompt)
                        savedPromptsVersion += 1
                    }
                }
            )
        },
        aiConversationContent = {
            AIConversationScreen()
        },
        historyContent = {
            if (selectedHistorySession == null) {
                HistoryScreen(
                    sessions = sessions,
                    onOpenSession = { session ->
                        selectedHistorySession = session
                    }
                )
            } else {
                HistoryDetailScreen(session = selectedHistorySession)
            }
        },
        progressContent = {
            ProgressScreen(sessions = sessions)
        },
        practicePlanContent = {
            PracticePlanScreen(
                sessions = sessions,
                selectedLevel = selectedLevel,
                onStartNextSession = {
                    if (currentPrompt == null) {
                        currentPrompt = nextLocalPrompt(selectedLevel, selectedCategory)
                    }
                    clearSessionDataPreservePrompt()
                    currentScreen = DrawerScreen.SESSION
                }
            )
        },
        savedPromptsContent = {
            SavedPromptsScreen(
                prompts = savedPrompts,
                selectedLevelFilter = savedPromptsLevelFilter,
                onLevelFilterChange = { savedPromptsLevelFilter = it },
                onUsePrompt = { prompt ->
                    selectedLevel = prompt.level
                    totalSeconds = durationForLevel(prompt.level)

                    val available = PromptRepository.getCategories(prompt.level)
                    val nextCategory = if (prompt.category in available) prompt.category else "All"
                    selectedCategory = nextCategory
                    promptStore.setSelectedCategory(prompt.level, nextCategory)

                    currentPrompt = prompt
                    clearSessionDataPreservePrompt()
                    currentScreen = DrawerScreen.SESSION
                },
                onRemovePrompt = { prompt ->
                    promptStore.removeFavorite(prompt.id)
                    savedPromptsVersion += 1
                }
            )
        },
        coachVoiceContent = {
            CoachVoiceScreen(
                language = uiLanguage,
                onLanguageChange = onUiLanguageChange
            )
        },
        auditionContent = {
            SpeakerAuditionScreen()
        },
        settingsContent = {
            SettingsScreen(
                settings = settings,
                onThemeModeChange = { settingsStore.setThemeMode(it) },
                onDailyReminderChange = { enabled ->
                    settingsStore.setDailyReminderEnabled(enabled)

                    if (enabled) {
                        if (reminderManager.hasNotificationPermission()) {
                            reminderManager.scheduleDailyReminder(
                                settings.reminderHour,
                                settings.reminderMinute
                            )
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    } else {
                        reminderManager.cancelDailyReminder()
                    }
                },
                onReminderTimeChange = { hour, minute ->
                    settingsStore.setReminderTime(hour, minute)

                    if (settings.dailyReminderEnabled && reminderManager.hasNotificationPermission()) {
                        reminderManager.scheduleDailyReminder(hour, minute)
                    }
                },
                onNotificationsGranted = {
                    // Vuelve de los ajustes de Android con el permiso dado.
                    // El LaunchedEffect de arriba no se entera, porque ni el
                    // interruptor ni la hora cambiaron.
                    if (settings.dailyReminderEnabled) {
                        reminderManager.scheduleDailyReminder(
                            settings.reminderHour,
                            settings.reminderMinute
                        )
                    }
                },
                language = uiLanguage,
                onLanguageChange = onUiLanguageChange
            )
        },
        aboutContent = {
            AboutScreen(
                language = uiLanguage,
                onLanguageChange = onUiLanguageChange
            )
        }
    )
}

private fun wordCount(words: List<String>): Int = words.size
