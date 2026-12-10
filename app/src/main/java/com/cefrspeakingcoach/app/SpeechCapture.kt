package com.cefrspeakingcoach.app

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Por que termino una captura.
 *
 * Siempre llega exactamente uno de estos por captura. Es lo que permite que la
 * pantalla no se quede en modo grabacion con el microfono muerto.
 */
enum class SpeechCaptureEnd {
    /** El motor cerro la frase por su cuenta y trajo un final. */
    COMPLETED,

    /** Silencio prolongado: SPEECH_TIMEOUT o NO_MATCH. Puede haber texto igual. */
    SILENCE,

    /** La paro la app: el alumno toco el boton, o se acabo el tiempo. */
    STOPPED,

    /** Fallo de verdad: permiso, motor ocupado, red. */
    FAILED
}

/**
 * Resultado de una captura. [text] trae TODO lo capturado, tambien cuando
 * [end] no es COMPLETED: un silencio largo no borra lo que el alumno ya dijo.
 */
data class SpeechCaptureResult(
    val end: SpeechCaptureEnd,
    val text: String,
    val errorCode: Int? = null
) {
    val hasText: Boolean get() = text.isNotBlank()
}

/**
 * El reconocimiento de voz de la app, en un solo sitio.
 *
 * Antes habia dos: el de AIConversationScreen, con los arreglos, y el de
 * MainActivity, sin ellos — por eso las sesiones por nivel perdian la
 * transcripcion en cuanto el alumno hacia una pausa. Esto es aquel, extraido.
 *
 * Son dos capas, y estan separadas a proposito (ver el Anexo A de GUIA_PASOS.md):
 *
 *  A. **Ventanas de silencio.** Configuracion del intent. Tolera pausas de unos
 *     cuatro segundos dentro de una sola sesion de reconocimiento. Siempre
 *     activa. No reinicia nada.
 *
 *  B. **Reinicio con acumulacion.** [restartOnFinalize]. Cuando el motor cierra
 *     la frase igual, arranca otra sesion y sigue acumulando, asi la pausa puede
 *     durar lo que sea. Solo funciona sin perder ni duplicar texto gracias al
 *     merge por prefijo y al dedup de mas abajo: el reinicio ingenuo, sin esa
 *     capa, es lo que se descarto en su dia.
 *
 * La capa A la ignoran varios fabricantes. Si en un telefono concreto no
 * alcanza, B es el plan B y se enciende con una linea.
 *
 * @param restartOnFinalize capa B. Con false, cada final del motor termina la
 *   captura y lo dice por [onEnded] — el microfono esta muerto y la pantalla
 *   tiene que enterarse.
 * @param canRestart consultado antes de cada reinicio. Sirve para que la
 *   pantalla frene la capa B mientras el coach habla o piensa. Irrelevante con
 *   [restartOnFinalize] en false.
 * @param onTextChanged texto acumulado hasta ahora, para pintar en vivo.
 * @param onListeningChanged el microfono esta abierto o no. El true sale en
 *   `onReadyForSpeech`, no al pedir turno: entre una cosa y otra hay un hueco
 *   en el que la pantalla decia "escuchando" y el motor todavia no oia.
 * @param onFinishingChanged estamos esperando el ultimo final del motor
 *   despues de [stop]. Mientras esto es true el microfono ya esta cerrado pero
 *   la captura NO ha terminado: la pantalla tiene que decir "Processing" y no
 *   dejar evaluar todavia, porque el texto aun puede crecer.
 * @param onEnded la captura termino. Exactamente una vez por captura.
 */
class SpeechCapture(
    context: Context,
    private val restartOnFinalize: Boolean,
    private val canRestart: () -> Boolean = { true },
    private val onTextChanged: (String) -> Unit = {},
    private val onListeningChanged: (Boolean) -> Unit = {},
    private val onFinishingChanged: (Boolean) -> Unit = {},
    private val onEnded: (SpeechCaptureResult) -> Unit = {}
) {

    private val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
    private val handler = Handler(Looper.getMainLooper())

    private val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-US")
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)

        // CAPA A. Mas largas que los valores por defecto a proposito: un alumno
        // A1 o A2 se detiene a pensar a mitad de frase, y con las ventanas cortas
        // el motor cierra la frase — muchas veces con un final vacio — antes de
        // que termine de hablar.
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4000)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500)
    }

    /**
     * SONDA (solo debug). Sesion segmentada del API 33.
     *
     * No cambia el comportamiento de la app: es una medicion. Si el motor la
     * soporta, entrega el texto por tramos (`onSegmentResults`) SIN cerrar la
     * sesion, asi que no hay reinicio y no hay frontera donde perder palabras
     * — y las fronteras son donde estan todos los errores medidos.
     *
     * Si no la soporta, se comporta como siempre. La documentacion dice
     * literalmente que "segun el motor, puede no tener ningun efecto", que es
     * el mismo riesgo de las ventanas de silencio, y por eso la capa B se
     * queda donde esta pase lo que pase.
     *
     * EXTRA_SEGMENTED_SESSION no es un booleano: su valor es el NOMBRE de otro
     * extra, y ese extra define cuando termina la sesion. Con
     * MINIMUM_LENGTH_MILLIS pasa a significar cuanto dura la sesion entera, que
     * no es lo que significa en la capa A. Por eso la sonda lleva su propio
     * intent: en el de siempre ese extra vale 1500 ms y cerraria la sesion
     * segmentada a segundo y medio.
     */
    private val probeIntent: Intent by lazy {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-US")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(
                RecognizerIntent.EXTRA_SEGMENTED_SESSION,
                RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS
            )
            putExtra(
                RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,
                SEGMENTED_SESSION_LENGTH_MS
            )
        }
    }

    /** La sonda corre de verdad: solo en debug, solo con el interruptor, solo en API 33+. */
    private val probeOn: Boolean
        get() = BuildConfig.DEBUG && SEGMENTED_PROBE && Build.VERSION.SDK_INT >= 33

    /**
     * Llego al menos un `onSegmentResults`, o sea que el motor SI soporta la
     * sesion segmentada. Sin esta marca, una sonda que no hace nada se parece
     * a una sonda que funciona.
     */
    private var segmentedWorking = false

    /**
     * Que servicio de reconocimiento usa este telefono.
     *
     * El soporte de la sesion segmentada depende del motor, no de la version
     * de Android, asi que el veredicto de la sonda no se puede leer sin saber
     * sobre cual se midio.
     */
    private val recognitionService: String =
        runCatching {
            Settings.Secure.getString(context.contentResolver, "voice_recognition_service")
        }.getOrNull().orEmpty().ifBlank { "desconocido" }

    private val committedSegments = mutableListOf<String>()

    /**
     * El motor dijo `onEndOfSpeech` y el parcial pendiente es de esa frase ya
     * terminada. Se apaga sola en cuanto el pendiente se vacia.
     *
     * Hace falta por la capa B: despues de `onEndOfSpeech` el motor puede oir
     * una frase NUEVA sin cerrar la sesion. El primer parcial de esa frase
     * ("and", "my") no continua al pendiente, y la regla de "gana el ultimo"
     * borraba la frase anterior entera; luego el final llegaba vacio y el
     * rescate guardaba solo "and". Medido el 8-dic: 23 palabras de una vez
     * (A.1 de la guia, lectura A5).
     */
    private var utteranceEnded = false

    private var currentPartial = ""
        set(value) {
            field = value
            if (value.isBlank()) utteranceEnded = false
        }

    private var isCapturing = false
    private var stopRequested = false
    private var released = false

    /**
     * El motor tiene una sesion abierta ahora mismo.
     *
     * Distinto de [isCapturing]: entre dos sesiones de la capa B la captura
     * sigue viva pero el motor no. [stop] lo necesita para saber si hay un
     * final que esperar o no hay nadie a quien esperarle.
     */
    private var engineListening = false

    /**
     * Reintentos seguidos por ERROR_RECOGNIZER_BUSY.
     *
     * Con el reinicio sin retardo el motor puede no haber soltado todavia la
     * sesion anterior. Eso no es un fallo: es la carrera que el retardo fijo
     * estaba evitando a ciegas, y se paga solo cuando pasa.
     */
    private var busyRetries = 0

    // Solo para la traza de debug. No influye en el comportamiento.
    private var captureStartMs = 0L
    private var lastStartListeningMs = 0L
    private var sessionIndex = 0

    /**
     * Desde cuando nadie esta oyendo.
     *
     * Se mueve cuando la sesion que muere deja de oir, que es `onEndOfSpeech`
     * si llego y el `onError` si el motor se cayo sin pasar por ahi. Un BUSY
     * NO lo mueve: esa sesion nunca llego a oir, asi que el hueco que venia
     * corriendo sigue corriendo, y taparlo seria medirnos a la medida.
     */
    private var deafSinceMs = 0L

    /** onEndOfSpeech de la sesion en curso. 0 si todavia no llego. */
    private var sessionEndOfSpeechMs = 0L

    /** La sesion en curso llego a READY. Un BUSY muere antes de esto. */
    private var sessionReady = false

    /**
     * Traza del reconocimiento, SOLO en debug.
     *
     * Existe para poder distinguir dos fallos que desde fuera se ven igual: que
     * el motor no oyera unas palabras, o que el ensamblado se las comiera. Los
     * crudos de cada parcial y cada final responden lo primero; las lineas de
     * SEGMENTO responden lo segundo.
     *
     * El tiempo va relativo al inicio de la captura, que es lo que se puede
     * comparar con lo que uno recuerda haber dicho.
     */
    private fun trace(message: String) {
        if (!BuildConfig.DEBUG) return
        val t = if (captureStartMs == 0L) 0 else SystemClock.elapsedRealtime() - captureStartMs
        Log.d(TAG, "[%5d ms] %s".format(t, message))
    }

    /** Todo lo capturado en la captura en curso, ya limpio. */
    val text: String
        get() = normalizeTranscript(
            (committedSegments + currentPartial)
                .filter { it.isNotBlank() }
                .joinToString(" ")
        )

    // ---------------------------------------------------------------- control

    /** Empieza una captura nueva. Descarta lo de la captura anterior. */
    fun start() {
        if (released) return

        clear()
        isCapturing = true
        stopRequested = false
        onFinishingChanged(false)

        captureStartMs = SystemClock.elapsedRealtime()
        sessionIndex = 0
        deafSinceMs = 0L
        busyRetries = 0
        segmentedWorking = false
        trace("START captura (capa B ${if (restartOnFinalize) "ENCENDIDA" else "apagada"})")
        trace("motor: $recognitionService | sonda segmentada: ${if (probeOn) "ENCENDIDA" else "apagada"}")

        beginSession()
    }

    /**
     * El alumno (o el temporizador) termina la captura.
     *
     * **Pide el final, no lo tira.** Antes esto llamaba a `cancel()`, que le
     * dice al motor que descarte lo que tenga: las palabras dichas entre el
     * ultimo parcial y el toque del boton se perdian siempre. `stopListening()`
     * cierra el microfono pero deja que el motor entregue.
     *
     * Ese final no es instantaneo ni esta garantizado, asi que hay tope
     * ([STOP_TIMEOUT_MS]): si no llega, vale el ultimo parcial, que es lo que
     * se tenia antes. Peor caso, lo de antes; caso normal, algo mas.
     *
     * Mientras se espera, [onFinishingChanged] avisa para que la pantalla lo
     * diga. No es un detalle de presentacion: durante esa espera el texto
     * todavia puede crecer, y evaluar ahi seria evaluar una transcripcion a
     * medias.
     */
    fun stop() {
        if (released || !isCapturing || stopRequested) return

        stopRequested = true
        handler.removeCallbacksAndMessages(null)

        if (!engineListening) {
            // Estamos en el hueco entre dos sesiones de la capa B. No hay
            // sesion abierta, asi que no hay final que esperar: esperar el tope
            // entero seria un segundo y medio de "Processing" para nada.
            trace("STOP sin sesion abierta: no hay final que esperar")
            commitPendingPartial()
            onTextChanged(text)
            finish(SpeechCaptureEnd.STOPPED)
            return
        }

        trace("STOP pedido: stopListening, esperando el final (tope $STOP_TIMEOUT_MS ms)")
        onListeningChanged(false)
        onFinishingChanged(true)
        runCatching { recognizer.stopListening() }
        handler.postDelayed(stopTimeout, STOP_TIMEOUT_MS)
    }

    /**
     * El motor no entrego a tiempo. Vale el ultimo parcial.
     *
     * Ahora si `cancel()`: el motor ya tuvo su oportunidad y hay que soltarlo
     * antes de cerrar la captura.
     */
    private val stopTimeout = Runnable {
        if (!isCapturing) return@Runnable
        trace("STOP: el final no llego en $STOP_TIMEOUT_MS ms, vale el ultimo parcial")
        runCatching { recognizer.cancel() }
        commitPendingPartial()
        onTextChanged(text)
        finish(SpeechCaptureEnd.STOPPED)
    }

    /** Corta sin avisar a nadie. Para cambios de pantalla. */
    fun cancel() {
        if (released) return
        isCapturing = false
        stopRequested = false
        engineListening = false
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer.cancel() }
        onListeningChanged(false)
        onFinishingChanged(false)
    }

    fun release() {
        if (released) return
        released = true
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer.cancel() }
        runCatching { recognizer.destroy() }
    }

    fun clear() {
        committedSegments.clear()
        currentPartial = ""
        onTextChanged("")
    }

    // ---------------------------------------------------------------- interno

    private fun beginSession() {
        try {
            sessionIndex += 1
            sessionEndOfSpeechMs = 0L
            utteranceEnded = false
            sessionReady = false
            lastStartListeningMs = SystemClock.elapsedRealtime()
            trace("startListening #$sessionIndex")
            recognizer.startListening(if (probeOn) probeIntent else intent)
            engineListening = true
            // OJO: aqui NO se avisa que se esta escuchando. startListening()
            // solo pide turno; el motor tarda en abrir el microfono, y en ese
            // hueco la pantalla decia "Listening..." mientras el alumno ya
            // estaba hablando. El aviso sale en onReadyForSpeech.
        } catch (_: Exception) {
            engineListening = false
            onListeningChanged(false)
            finish(SpeechCaptureEnd.FAILED)
        }
    }

    /**
     * Fin de sesion del motor. Con capa B reinicia; sin ella, termina la captura
     * y lo reporta.
     *
     * Este es el punto que evita que la pantalla mienta: sin reinicio, el
     * microfono esta cerrado, y [onEnded] es la unica forma de que el boton
     * salga de modo grabacion y el temporizador se detenga.
     */
    private fun sessionFinished(end: SpeechCaptureEnd, errorCode: Int? = null) {
        engineListening = false
        if (!isCapturing) return

        // El final que pidio stop(). Llego antes del tope, que es el caso que
        // queremos: se termina por STOPPED, no por como lo haya llamado el
        // motor, porque quien termino la captura fue la app.
        if (stopRequested) {
            trace("fin de sesion del motor #$sessionIndex tras STOP: end=$end")
            finish(SpeechCaptureEnd.STOPPED, errorCode)
            return
        }

        val puedeReiniciar =
            restartOnFinalize &&
                !stopRequested &&
                end != SpeechCaptureEnd.FAILED &&
                canRestart()

        trace("fin de sesion del motor #$sessionIndex: end=$end reinicio=${if (puedeReiniciar) "SI" else "no"}")

        if (puedeReiniciar) {
            onListeningChanged(false)

            // Sin retardo. De los ~600 ms de ventana sorda que midio la traza,
            // 400 los ponia una constante nuestra: el alumno que seguia
            // hablando en ese hueco no lo oia nadie. Se vuelve por el Looper
            // (post, no llamada directa) porque reiniciar el motor desde dentro
            // de su propio callback es pedir problemas. Si el motor todavia no
            // solto la sesion anterior lo dira con BUSY, y ahi si se espera —
            // pero solo cuando de verdad haga falta, no en cada reinicio.
            handler.post {
                if (isCapturing && !stopRequested && canRestart()) beginSession()
            }
            return
        }

        finish(end, errorCode)
    }

    private fun finish(end: SpeechCaptureEnd, errorCode: Int? = null) {
        if (!isCapturing) return
        isCapturing = false
        engineListening = false
        handler.removeCallbacksAndMessages(null)
        onListeningChanged(false)
        onFinishingChanged(false)
        trace("FIN captura: end=$end sesiones=$sessionIndex texto=\"$text\"")
        onEnded(SpeechCaptureResult(end = end, text = text, errorCode = errorCode))
    }

    private fun commitPendingPartial() {
        val pending = currentPartial
        if (pending.isNotBlank()) {
            appendSegment(pending)
            currentPartial = ""
        }
    }

    private val listener = object : RecognitionListener {

        override fun onReadyForSpeech(params: Bundle?) {
            val ahora = SystemClock.elapsedRealtime()
            val arranque = ahora - lastStartListeningMs

            // La ventana sorda de verdad: desde que el motor dejo de escuchar
            // en la sesion anterior hasta que vuelve a estar listo. Lo que el
            // alumno diga en ese hueco no lo oye nadie.
            val hueco = if (deafSinceMs > 0L) ahora - deafSinceMs else -1L

            // Arranco bien: la racha de BUSY se acabo.
            busyRetries = 0
            sessionReady = true

            // Ahora si: el microfono esta abierto de verdad.
            onListeningChanged(true)

            trace(
                "READY #$sessionIndex (motor escuchando) arranque=${arranque}ms" +
                    (if (sessionIndex == 1) " <- Start->READY de la sesion 1" else "") +
                    if (hueco >= 0) " VENTANA SORDA=${hueco}ms" else ""
            )
        }

        override fun onBeginningOfSpeech() {
            trace("habla detectada #$sessionIndex")
        }

        override fun onRmsChanged(rmsdB: Float) = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            val ahora = SystemClock.elapsedRealtime()
            sessionEndOfSpeechMs = ahora
            deafSinceMs = ahora
            utteranceEnded = true
            trace("onEndOfSpeech #$sessionIndex (el motor dejo de escuchar)")
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit

        /**
         * SONDA. Un tramo de texto SIN cerrar la sesion (API 33+).
         *
         * Aqui esta la diferencia entera: el motor entrega y sigue oyendo, asi
         * que no hay reinicio, no hay ventana sorda y no hay frontera. Si esta
         * linea sale en la traza, la sesion segmentada funciona en este
         * telefono.
         */
        override fun onSegmentResults(segmentResults: Bundle) {
            val best = segmentResults
                .getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()

            segmentedWorking = true
            trace("SONDA tramo #$sessionIndex: \"$best\"${if (best.isBlank()) "  <-- VACIO" else ""}")

            if (best.isNotBlank()) appendSegment(best) else commitPendingPartial()

            currentPartial = ""
            onTextChanged(text)
            trace("acumulado: \"$text\"")
            // A proposito NO se llama a sessionFinished(): la sesion sigue viva.
        }

        /** SONDA. Aqui si termino la sesion segmentada. */
        override fun onEndOfSegmentedSession() {
            trace("SONDA fin de la sesion segmentada #$sessionIndex")
            commitPendingPartial()
            currentPartial = ""
            onTextChanged(text)
            sessionFinished(SpeechCaptureEnd.COMPLETED)
        }

        override fun onResults(results: Bundle?) {
            val best = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()

            trace("FINAL crudo #$sessionIndex: \"$best\"${if (best.isBlank()) "  <-- VACIO" else ""}")

            if (probeOn && !segmentedWorking) {
                // El motor contesto por el camino de siempre teniendo la sesion
                // segmentada puesta: no la soporta. Se registra explicitamente
                // porque, si no, no se distingue de que la sonda funcione.
                trace("SONDA: el motor IGNORO la sesion segmentada (llego onResults y nunca onSegmentResults)")
            }

            if (best.isNotBlank()) {
                appendSegment(best)
            } else {
                // Final vacio. El motor devuelve esto a menudo aunque las
                // palabras SI hayan llegado por onPartialResults. Sin este
                // rescate, cada segmento menos el ultimo se pierde en silencio:
                // es la causa real del "solo guarda el principio".
                commitPendingPartial()
            }

            currentPartial = ""
            onTextChanged(text)
            trace("acumulado: \"$text\"")
            sessionFinished(SpeechCaptureEnd.COMPLETED)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()

            trace("PARCIAL crudo #$sessionIndex: \"$partial\"")

            if (partial.isBlank()) return

            // Gana el ULTIMO parcial, no el primero. El reconocedor viejo de las
            // sesiones escribia solo el primero y ahi se quedaba, asi que con un
            // final vacio el alumno recibia nota por sus primeras palabras.
            val incoming = normalizeTranscript(partial)
            val anterior = currentPartial

            currentPartial = when {
                anterior.isBlank() -> incoming
                dedupKey(incoming).startsWith(dedupKey(anterior)) -> incoming
                dedupKey(anterior).startsWith(dedupKey(incoming)) -> anterior

                // Frase NUEVA en la misma sesion, no una correccion de la
                // anterior: se guarda la anterior antes de que la nueva la
                // pise. Como distinguirlas esta en [looksLikeRevision].
                utteranceEnded && !looksLikeRevision(anterior, incoming) -> {
                    trace("FRASE NUEVA #$sessionIndex: se guarda \"$anterior\" antes de pasar a \"$incoming\"")
                    appendSegment(anterior)
                    utteranceEnded = false
                    incoming
                }

                else -> incoming
            }

            onTextChanged(text)
        }

        override fun onError(error: Int) {
            trace("onError #$sessionIndex: ${errorName(error)} ($error)")

            // El motor se cayo sin pasar por onEndOfSpeech: el hueco sordo
            // empieza aqui. Si onEndOfSpeech ya habia llegado, el hueco empezo
            // antes y esta marca no se toca. Y si la sesion ni siquiera llego a
            // READY (el caso del BUSY) tampoco: nunca oyo nada, asi que el
            // hueco que venia corriendo no se reinicia.
            if (sessionReady && sessionEndOfSpeechMs == 0L) {
                deafSinceMs = SystemClock.elapsedRealtime()
            }

            when (error) {
                // Lo provocamos nosotros al cancelar o parar. Ojo: tras un
                // stopListening() algunos motores contestan esto en vez de
                // entregar, asi que el parcial en vuelo se compromete aqui
                // tambien. Comprometer un parcial que ya recibimos nunca puede
                // perder texto; no hacerlo si.
                SpeechRecognizer.ERROR_CLIENT -> {
                    commitPendingPartial()
                    onTextChanged(text)
                    sessionFinished(SpeechCaptureEnd.STOPPED, error)
                }

                // Silencio. NO es fatal en el sentido de que lo capturado se
                // conserva — pero el motor SI termino, asi que con la capa B
                // apagada la captura termina aqui y se reporta.
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    commitPendingPartial()
                    onTextChanged(text)
                    sessionFinished(SpeechCaptureEnd.SILENCE, error)
                }

                // El motor no habia soltado la sesion anterior. Es la carrera
                // que el retardo fijo evitaba a ciegas: se reintenta, y cada
                // reintento queda en la traza para poder ver cuantas veces pasa
                // de verdad. Con tope, que un ciclo infinito de reintentos es
                // otra forma de pantalla que miente.
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    if (isCapturing && !stopRequested && busyRetries < MAX_BUSY_RETRIES) {
                        busyRetries += 1
                        trace("BUSY #$busyRetries: el motor no solto la sesion, reintento en $BUSY_RETRY_DELAY_MS ms")
                        engineListening = false
                        onListeningChanged(false)
                        handler.postDelayed({
                            if (isCapturing && !stopRequested && canRestart()) beginSession()
                        }, BUSY_RETRY_DELAY_MS)
                    } else {
                        trace("BUSY: agotados los reintentos ($busyRetries), se termina la captura")
                        commitPendingPartial()
                        onTextChanged(text)
                        sessionFinished(SpeechCaptureEnd.FAILED, error)
                    }
                }

                else -> {
                    commitPendingPartial()
                    onTextChanged(text)
                    sessionFinished(SpeechCaptureEnd.FAILED, error)
                }
            }
        }
    }

    init {
        recognizer.setRecognitionListener(listener)
    }

    // ------------------------------------------------- ensamblado del texto

    /**
     * Agrega un segmento al acumulado, sin duplicar.
     *
     * Muchos motores de Android, al reiniciarse, devuelven la frase ENTERA
     * acumulada en cada sesion y no solo lo nuevo. Pegar a ciegas apila el
     * solape y la limpieza posterior lo colapsa a la ultima version — que es
     * exactamente el bug de "solo se queda el final" en discursos largos.
     */
    private fun appendSegment(segment: String) {
        val limpio = normalizeTranscript(segment)
        if (limpio.isBlank()) return

        val ultimo = committedSegments.lastOrNull()

        if (ultimo != null) {
            val anterior = dedupKey(ultimo)
            val entrante = dedupKey(limpio)

            if (anterior == entrante) {
                trace("SEGMENTO descartado (identico al anterior): \"$limpio\"")
                return
            }

            // Motor acumulativo: lo nuevo contiene a lo viejo como prefijo.
            // Reemplazar en vez de sumar deja una sola copia limpia.
            if (entrante.startsWith(anterior)) {
                trace("SEGMENTO reemplaza al anterior por prefijo: \"$limpio\"")
                committedSegments[committedSegments.lastIndex] = limpio
                return
            }

            // Parcial corto que llega tarde, despues de un final mas largo.
            if (anterior.startsWith(entrante)) {
                trace("SEGMENTO descartado (el anterior ya lo contiene): \"$limpio\"")
                return
            }
        }

        // Repetido de algun segmento anterior, no solo del inmediato.
        if (committedSegments.any { dedupKey(it) == dedupKey(limpio) }) {
            trace("SEGMENTO descartado (duplicado de uno anterior): \"$limpio\"")
            return
        }

        trace("SEGMENTO agregado: \"$limpio\"")
        committedSegments.add(limpio)
    }

    /**
     * Nombre legible del codigo de error.
     *
     * Un numero suelto en la traza obliga a ir a buscarlo a la documentacion
     * justo cuando uno esta siguiendo una grabacion linea por linea.
     */
    private fun errorName(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "NETWORK_TIMEOUT"
        SpeechRecognizer.ERROR_NETWORK -> "NETWORK"
        SpeechRecognizer.ERROR_AUDIO -> "AUDIO"
        SpeechRecognizer.ERROR_SERVER -> "SERVER"
        SpeechRecognizer.ERROR_CLIENT -> "CLIENT"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "SPEECH_TIMEOUT"
        SpeechRecognizer.ERROR_NO_MATCH -> "NO_MATCH"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "RECOGNIZER_BUSY"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "INSUFFICIENT_PERMISSIONS"
        else -> "codigo desconocido"
    }

    private fun dedupKey(text: String): String =
        text.trim().lowercase().replace(WHITESPACE, " ")

    companion object {
        /** Filtro de Logcat para seguir una grabacion entera. */
        private const val TAG = "SpeechCapture"
        /**
         * Cuanto se espera tras un ERROR_RECOGNIZER_BUSY antes de reintentar.
         *
         * No hay retardo de reinicio: este es el unico que queda, y solo se
         * paga cuando el motor dice que esta ocupado.
         */
        private const val BUSY_RETRY_DELAY_MS = 150L
        private const val MAX_BUSY_RETRIES = 5

        /**
         * Cuanto se le espera al motor su ultimo final despues de stopListening.
         *
         * Es un tope, no una pausa: el camino normal es que el final llegue
         * antes y la captura termine ahi mismo.
         */
        private const val STOP_TIMEOUT_MS = 1500L

        /**
         * Interruptor de la sonda de sesion segmentada. Se enciende para medir
         * y se apaga despues. Aunque se quede encendido no llega a release:
         * [probeOn] exige BuildConfig.DEBUG.
         */
        private const val SEGMENTED_PROBE = true

        /**
         * Cuanto dura la sesion segmentada.
         *
         * Mas que el temporizador de la pantalla a proposito: quien termina la
         * captura tiene que ser el alumno o el temporizador, no este valor.
         */
        private const val SEGMENTED_SESSION_LENGTH_MS = 120_000
        private val WHITESPACE = Regex("\\s+")

        private val REPEATED_TWO_WORDS = Regex("""\b(\w+\s+\w+)(\s+\1\b)+""", RegexOption.IGNORE_CASE)
        private val REPEATED_THREE_WORDS = Regex("""\b(\w+\s+\w+\s+\w+)(\s+\1\b)+""", RegexOption.IGNORE_CASE)
        private val LONE_I = Regex("""\b(i)\b""", RegexOption.IGNORE_CASE)
        private val SPACE_BEFORE_PUNCT = Regex("""\s+([,.!?])""")
        private val PUNCT_NO_SPACE = Regex("""([,.!?])([A-Za-z])""")

        /**
         * Limpieza de texto reconocido: colapsa repeticiones que el motor mete
         * al solapar sesiones, arregla el espaciado de la puntuacion y pone en
         * mayuscula el pronombre "I".
         */
        fun normalizeTranscript(text: String): String {
            if (text.isBlank()) return ""

            var limpio = text.replace(WHITESPACE, " ").trim()

            limpio = REPEATED_TWO_WORDS.replace(limpio) { it.groupValues[1] }
            limpio = REPEATED_THREE_WORDS.replace(limpio) { it.groupValues[1] }
            limpio = collapseRepeatedWords(limpio)

            return limpio
                .replace(LONE_I, "I")
                .replace(SPACE_BEFORE_PUNCT, "$1")
                .replace(PUNCT_NO_SPACE, "$1 $2")
                .replace(WHITESPACE, " ")
                .trim()
        }

        private fun collapseRepeatedWords(text: String): String {
            val palabras = text.split(WHITESPACE).filter { it.isNotBlank() }
            if (palabras.isEmpty()) return ""

            val salida = mutableListOf<String>()
            for (palabra in palabras) {
                if (!palabra.equals(salida.lastOrNull(), ignoreCase = true)) {
                    salida.add(palabra)
                }
            }
            return salida.joinToString(" ")
        }
    }
}

/**
 * Despues de `onEndOfSpeech` llega un parcial que no continua al pendiente:
 * es el motor corrigiendo la frase que acaba de terminar, o es el comienzo de
 * una frase nueva?
 *
 * Una correccion cubre el mismo audio: mide mas o menos lo mismo y repite casi
 * todas sus palabras. Una frase nueva empieza corta y con palabras que no
 * estaban. Las dos condiciones salen de trazas reales del S24:
 *  - 10-dic: "I leave in a comfortable apartment..." paso a "I live in a
 *    comfortable apartment...". Es correccion, y solo comparten la primera
 *    palabra, asi que comparar el comienzo no sirve: duplicaba la frase.
 *  - 8-dic: tras "...a living room a kitchen" llego "and", y tras "...a small
 *    balcony" llego "my". Son frases nuevas, y tomarlas por correccion borro
 *    23 palabras de una vez.
 *
 * Fuera de la clase para poder probarla sin Android (LooksLikeRevisionTest).
 */
internal fun looksLikeRevision(anterior: String, incoming: String): Boolean {
    val viejas = anterior.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    val nuevas = incoming.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (viejas.isEmpty() || nuevas.isEmpty()) return false

    // Mucho mas corto que la frase terminada: es audio nuevo, no la misma frase.
    if (nuevas.size * 2 < viejas.size) return false

    // La mayoria de sus palabras ya estaban: es la misma frase, corregida.
    val conocidas = viejas.toSet()
    return nuevas.count { it in conocidas } * 2 >= nuevas.size
}
