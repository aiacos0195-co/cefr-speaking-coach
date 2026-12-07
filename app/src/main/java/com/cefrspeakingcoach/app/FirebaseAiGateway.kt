package com.cefrspeakingcoach.app

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object FirebaseAiGateway {

    private const val TAG = "FirebaseAiGateway"
    private const val MODEL_NAME = "gemini-2.5-flash"

    private val feedbackSchema: Schema = Schema.obj(
        mapOf(
            "overall" to Schema.integer(),
            "cefr_level_estimate" to Schema.enumeration(listOf("A1", "A2", "B1", "B2", "C1", "C2")),
            "scores" to Schema.obj(
                mapOf(
                    "fluency" to Schema.integer(),
                    "grammar" to Schema.integer(),
                    "vocabulary" to Schema.integer(),
                    "coherence" to Schema.integer(),
                )
            ),
            "strengths" to Schema.array(Schema.string()),
            "improvements" to Schema.array(Schema.string()),
            "corrected_version" to Schema.string()
        )
    )

    private val promptBankSchema: Schema = Schema.obj(
        mapOf(
            "prompts" to Schema.array(
                Schema.obj(
                    mapOf(
                        "category" to Schema.string(),
                        "text" to Schema.string()
                    )
                )
            )
        )
    )

    private val coachingSchema: Schema = Schema.obj(
        mapOf(
            "focusSkill" to Schema.string(),
            "tips" to Schema.array(Schema.string()),
            "exampleAnswer" to Schema.string()
        )
    )

    private val conversationSchema: Schema = Schema.obj(
        mapOf(
            "reply" to Schema.string(),
            "correction" to Schema.string(),
            "cefr_level_estimate" to Schema.enumeration(listOf("A1", "A2", "B1", "B2", "C1", "C2"))
        )
    )

    private val feedbackModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = feedbackSchema

                // Temperatura CERO. Es lo correcto para un examinador que
                // puntua contra una rubrica — no hay nada que valga la pena
                // muestrear en un numero del 1 al 5 — pero OJO con lo que se
                // espera de ella:
                //
                // CERO NO DA REPRODUCIBILIDAD. Medido, no supuesto: seis
                // corridas del campo de calibracion sobre la misma
                // transcripcion, tres con 0.2 y tres con 0.0, dieron tres
                // veces B1 con 4/5 en los cuatro criterios y tres veces A2 con
                // 3/5 en los cuatro. Bajar la temperatura no movio la aguja.
                //
                // Asi que la variacion no viene del muestreo, y no se arregla
                // por aqui. Importa porque esa banda es lo que el alumno ve y
                // lo que alimenta las medias de Progress y el "Focus today"
                // del Practice Plan.
                temperature = 0.0f

                // Razonamiento apagado. En Gemini 2.5 viene ENCENDIDO por
                // defecto y sus tokens salen de maxOutputTokens, invisibles.
                // Con 1200 y una transcripcion de 75 palabras el razonamiento
                // se comia el presupuesto y el JSON se cortaba a medias:
                // "Content generation stopped. Reason: MAX_TOKENS".
                //
                // Para un examinador con esquema fijo y temperatura cero la
                // tarea es puntuar contra una rubrica, no resolver nada
                // abierto, asi que el razonamiento largo aporta poco y a cambio
                // hace que el costo dependa de cuanto hable el alumno.
                //
                // ...o eso se penso. Resulto falso, y el 512 es el arreglo.
                //
                // Con el razonamiento en CERO el evaluador no era
                // reproducible: la misma transcripcion pegada en el campo de
                // calibracion dio seis veces dos respuestas distintas, tres
                // B1 con 4/5 y tres A2 con 3/5. Bajar la temperatura de 0.2 a
                // 0.0 no cambio nada. Con 512 la banda salio B1 las SIETE
                // veces; lo unico que se mueve es un criterio suelto en +-1.
                //
                // O sea que elegir entre A1 y C2 con una rubrica implicita no
                // es una tarea de esquema fijo: hay un juicio que hacer, y sin
                // presupuesto para hacerlo el modelo caia de un lado o del
                // otro del limite entre dos bandas.
                //
                // El riesgo que motivo el cero esta comprobado y no se
                // cumple: una transcripcion de 105 palabras con 512 de
                // razonamiento devolvio el JSON entero, sin MAX_TOKENS, con
                // maxOutputTokens en 2048.
                thinkingConfig = thinkingConfig { thinkingBudget = 512 }

                // Con el razonamiento en cero, esto es todo para el JSON. Da de
                // sobra para las 5 puntuaciones, 2 fortalezas, 3 mejoras y una
                // version corregida de 80 palabras.
                maxOutputTokens = 2048
            }
        )
    }

    private val promptBankModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = promptBankSchema
                temperature = 0.7f

                // Mismo motivo que el examinador: no habia fallado todavia,
                // pero corria con 900 compartidos con el razonamiento. Genera
                // una lista de prompts; no necesita deliberar.
                thinkingConfig = thinkingConfig { thinkingBudget = 0 }
                maxOutputTokens = 1536
            }
        )
    }

    private val coachingModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = coachingSchema
                temperature = 0.6f

                // Igual: 1000 compartidos con el razonamiento, y el esquema
                // pide una lista de consejos mas una respuesta de ejemplo.
                thinkingConfig = thinkingConfig { thinkingBudget = 0 }
                maxOutputTokens = 1536
            }
        )
    }

    private val conversationModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = conversationSchema
                // Higher than the examiner model on purpose: a conversation
                // partner that answers identically every time stops feeling
                // like one. Low enough that it stays on task.
                temperature = 0.8f
                // Sin thinkingConfig a proposito: esta pantalla funciona y no
                // se toca en el mismo cambio que las otras tres. Queda pendiente
                // probar aqui un presupuesto bajo (no cero), a ver si acorta la
                // demora de las respuestas del coach. Ver GUIA_PASOS.md.
                //
                // Was 500, which caused MAX_TOKENS: the budget must cover the
                // model's internal reasoning tokens (Gemini 2.5) PLUS the full
                // JSON (reply + correction + level). When it ran out mid-object
                // the JSON was truncated, failed to parse, and the turn fell
                // back to the robotic rule engine. The spoken reply is still
                // short; this is headroom, not longer answers.
                maxOutputTokens = 1500
            }
        )
    }

    private fun extractJsonObject(text: String): JSONObject {
        val t = text.trim()
        if (t.isBlank()) throw IllegalStateException("AI returned empty response.")
        val start = t.indexOf('{')
        val end = t.lastIndexOf('}')
        val json = if (start >= 0 && end > start) t.substring(start, end + 1) else t
        return JSONObject(json)
    }

    private fun jsonArrayToList(arr: JSONArray): List<String> =
        (0 until arr.length()).map { arr.getString(it) }

    suspend fun evaluateSpeaking(
        targetLevel: String,
        prompt: String,
        transcript: String,
        wpm: Int,
        spokenSeconds: Int
    ): AiFeedback = withContext(Dispatchers.IO) {
        try {
            // RUBRICA ANCLADA EN EL MCER (7-dic-2026).
            //
            // Hasta aqui el prompt pedia elegir entre A1 y C2 sin un solo
            // descriptor de que es cada banda. Con eso la nota dependia de la
            // redaccion: el mismo texto, con razonamiento 512, salio siete de
            // siete B1 con un prompt y B1, A2, A2 con otro que solo movia
            // instrucciones de sitio. El limite era arbitrario y cualquier
            // cambio de palabras lo corria.
            //
            // Los descriptores son una PARAFRASIS propia de la Tabla 3 del
            // MCER ("qualitative aspects of spoken language use", Consejo de
            // Europa, 2001), no una copia: el Consejo pide permiso para
            // reproducir sus tablas y este repo es publico. Interaction no
            // entra porque el alumno habla solo.
            //
            // Tres decisiones que no son obvias:
            //  - FLUENCY en el MCER es tempo, vacilacion y pausas, y el
            //    evaluador no tiene audio. Los descriptores estan escritos con
            //    lo que si se ve: el largo de la respuesta, cuanto se
            //    desarrolla, y las repeticiones o arranques en falso que quedan
            //    en la transcripcion; el wpm solo como control. Una version
            //    anterior decia "fairly even rate" en B2 y el modelo le decia
            //    al alumno que su ritmo era parejo, algo que un promedio no
            //    puede mostrar. Quitar la frase del descriptor no basto: el
            //    modelo siguio diciendo "smooth" en las fortalezas, asi que la
            //    prohibicion va tambien en el bloque final, donde mas pesa.
            //    Tampoco basto ("connected speech smoothly"): la especificacion
            //    de strengths dice ahora de que SI hablar.
            //    Este criterio queda medio ciego hasta el 5.8.
            //  - Desempate: una banda se da cuando su descriptor se cumple, no
            //    cuando se roza; ante la duda, la inferior. Es la regla de la
            //    evaluacion por criterios, y es lo que ataca el vaiven.
            //  - La banda global es la SEGUNDA de las cuatro ordenadas de menor
            //    a mayor (mediana inferior). Deterministica a partir de los
            //    criterios, en vez de otra decision libre del modelo.
            //
            // Las notas 1-5 salen de la banda: A1=1, A2=2, B1=3, B2=4, C1/C2=5.
            // Antes no estaban definidas, y un B1 salia con 4/5.
            //
            // La version corregida va completa, sin tope de palabras. Con
            // "max 80", un texto de 112 palabras salio una vez entero y otra
            // cortado en las dos ultimas oraciones, sin aviso. Dos minutos de
            // habla son unas 220 palabras: caben en los 2048 tokens de salida
            // aun descontando los 512 de razonamiento. Hay que pedir la
            // puntuacion explicitamente: con "solo los errores reales" el modelo
            // devolvio el bloque crudo, sin un punto, imposible de leer.
            val examinerPrompt = """
You are a CEFR English speaking examiner.

Return JSON ONLY. Be concise. Do not add any explanation outside the JSON.

CEFR BANDS FOR SPOKEN PRODUCTION
Paraphrased from the CEFR table of qualitative aspects of spoken language use
(Council of Europe, 2001). This is a monologue, so interaction is not rated.

VOCABULARY (CEFR range)
A1: a handful of words and set phrases about personal details and concrete things.
A2: simple sentence patterns and stock phrases, enough to get limited everyday information across.
B1: enough words to talk about familiar topics such as home, family, work, hobbies or travel, sometimes by talking around a missing word.
B2: enough language to describe things clearly and give opinions on most everyday topics; some complex sentences; rarely stuck for a word.
C1: wide command; picks precise, appropriate wording on almost any topic and never has to hold back what they mean.
C2: rephrases ideas freely to pin down fine distinctions; idioms and colloquial language come naturally.

GRAMMAR (CEFR accuracy)
A1: only a few simple, memorised structures, and little control even of those.
A2: gets some simple structures right, yet keeps making the same basic mistakes.
B1: mostly correct with the everyday patterns of familiar situations; errors appear outside them.
B2: solid control; mistakes never get in the way of understanding.
C1: very accurate throughout; mistakes are few and hard to notice.
C2: handles complex grammar without losing control.

FLUENCY (CEFR fluency)
In the CEFR this is about tempo, hesitation and pausing, which you cannot hear.
Judge it ONLY from what the transcript and the stats can show: how long the
response is, how far it develops as connected speech, and any repetitions,
false starts or restarted phrases visible in the transcript. Use wpm only as
a check: a very slow overall rate does not fit the upper bands. An average
wpm cannot show whether the pace was even, smooth, natural or effortless, so
never describe the learner's speech in those terms.
A1: a few very short, isolated utterances, mostly memorised phrases.
A2: very short utterances, often restarted or repeated; the response hardly develops.
B1: keeps going on a familiar topic and the response develops, although restarts and repairs may show in longer stretches.
B2: longer stretches of connected speech with few restarts or repairs.
C1: speaks at length, developing the topic in long, continuous stretches; restarts or repairs are rare.
C2: speaks at length in long, continuous stretches; any repair is so well built into the message that it is hard to notice.

COHERENCE (CEFR coherence)
A1: joins words or short groups only with "and" or "then".
A2: joins short groups with simple connectors such as "and", "but", "because".
B1: strings short, simple points together one after another.
B2: a few linking devices make the speech clear and connected, though longer stretches may jump around.
C1: clear, well-organised speech with confident, controlled use of linking and structure.
C2: fully cohesive speech using many ways of organising and linking ideas.

HOW TO RATE
- For each criterion, choose the HIGHEST band whose description the evidence
  fully meets. If you hesitate between two bands, choose the lower one: a band
  is awarded when its description is met, not when it is approached.
- Score each criterion from its band: A1 = 1, A2 = 2, B1 = 3, B2 = 4,
  C1 or C2 = 5.
- cefr_level_estimate: order the four criterion bands from lowest to highest
  and take the SECOND one.
- overall: the score that corresponds to cefr_level_estimate.
- A short answer to a simple task cannot show what the task does not ask for.
  Rate what is there. Do not reward features that are absent, and do not
  punish the absence of features the task never invited.

The prompt below was written for level $targetLevel. That says nothing about
the learner: it must not influence any band or score.

Return:
- scores: fluency, grammar, vocabulary, coherence (each 1 to 5, from its band)
- cefr_level_estimate: one of A1, A2, B1, B2, C1, C2, chosen as above
- overall: integer 1 to 5, chosen as above
- strengths: exactly 2 short items, each about WHAT the learner said: the
  words, the grammar, how the ideas are organised and linked, or how long
  and developed the response is. Praise fluency through length and
  development ("keeps developing the topic"), never through how the speech
  sounded.
- improvements: 1 to 3 short items. Give fewer rather than padding the list.
  Aim them one band above cefr_level_estimate: what this learner needs to
  reach the next band. Each item must be something the learner could change
  by SPEAKING differently. Never mention punctuation, commas, capital letters,
  run-on sentences or sentence boundaries: in speech they do not exist, and
  the transcript lacks them for a technical reason, not because of the learner.
- corrected_version: the whole transcript, from the first word to the last,
  with only the real errors fixed, written with normal punctuation and capital
  letters so the learner can read it easily. Do not shorten, summarise or cut
  it. Keep every word and structure the learner used correctly, including
  advanced vocabulary: never replace a correct word with a simpler one. Any
  word you add must fit the learner's band in the VOCABULARY descriptions
  above.

Prompt:
$prompt

Student transcript (automatic speech recognition):
$transcript

Stats:
- spokenSeconds: $spokenSeconds
- wpm: $wpm

BEFORE YOU ANSWER - how to read the transcript above:
It comes from automatic speech recognition, not from writing. It has no
punctuation and no capitalization, and some words may have been misheard.
- Do NOT penalize missing punctuation, missing capitals, or run-on text.
- Do NOT count a clearly misrecognized word as a learner error.
- You have NO audio. You cannot hear pauses, pacing within sentences,
  intonation, accent or pronunciation, so do not comment on any of them.
  A missing full stop in the transcript is not evidence of a missing pause.
- For the same reason, no strength or improvement may say the delivery was
  smooth, even, natural, effortless, hesitant or halting. Speak about what
  the learner said, never about how it sounded.
- Judge only what the learner can be shown to have actually said.
""".trimIndent()

            val resp = feedbackModel.generateContent(examinerPrompt).text.orEmpty()
            val j = extractJsonObject(resp)

            val s = j.getJSONObject("scores")
            AiFeedback(
                overall = j.optInt("overall", 0),
                cefr_level_estimate = j.optString("cefr_level_estimate", ""),
                scores = AiScores(
                    fluency = s.optInt("fluency", 0),
                    grammar = s.optInt("grammar", 0),
                    vocabulary = s.optInt("vocabulary", 0),
                    coherence = s.optInt("coherence", 0)
                ),
                strengths = jsonArrayToList(j.optJSONArray("strengths") ?: JSONArray()),
                improvements = jsonArrayToList(j.optJSONArray("improvements") ?: JSONArray()),
                corrected_version = j.optString("corrected_version", "")
            )
        } catch (c: CancellationException) {
            // Cancelar no es fallar. Envolverla en RuntimeException rompia la
            // concurrencia estructurada y convertia una cancelacion normal en
            // "AI evaluation failed: StandaloneCoroutine was cancelled" en la
            // cara del alumno. Los cuatro catch de este archivo tenian lo mismo.
            throw c
        } catch (t: Throwable) {
            Log.e(TAG, "evaluateSpeaking failed", t)
            throw RuntimeException("AI evaluation failed: ${t.message ?: t.javaClass.simpleName}", t)
        }
    }

    suspend fun generatePromptBank(
        targetLevel: String,
        count: Int
    ): List<PromptItem> = withContext(Dispatchers.IO) {
        try {
            val p = """
You create CEFR speaking prompts for English practice.

Return JSON ONLY.

Target level: $targetLevel
Count: $count

Rules:
- prompts in English
- clear and natural
- short
- varied categories
- no duplicates
""".trimIndent()

            val resp = promptBankModel.generateContent(p).text.orEmpty()
            val obj = extractJsonObject(resp)
            val arr = obj.optJSONArray("prompts") ?: JSONArray()

            val out = ArrayList<PromptItem>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val category = o.optString("category", "General").trim().ifBlank { "General" }
                val text = o.optString("text", "").trim()
                if (text.isBlank()) continue

                out.add(
                    PromptItem(
                        id = "${targetLevel}_ai_${System.currentTimeMillis()}_$i",
                        level = targetLevel,
                        category = category,
                        text = text
                    )
                )
            }
            out
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.e(TAG, "generatePromptBank failed", t)
            throw RuntimeException("Prompt refresh failed: ${t.message ?: t.javaClass.simpleName}", t)
        }
    }

    suspend fun generateCoaching(
        targetLevel: String,
        focusSkill: String,
        prompt: String,
        transcript: String,
        lastOverall: Int?
    ): CoachingPack = withContext(Dispatchers.IO) {
        try {
            val coachPrompt = """
You are a CEFR English speaking coach.

Return JSON ONLY.
Be concise.

Target level: $targetLevel
Focus skill: $focusSkill

Return:
- focusSkill
- tips: exactly 5 short actionable tips
- exampleAnswer: 4 to 5 short sentences

Prompt:
$prompt

Transcript:
$transcript

Last overall score:
${lastOverall ?: "unknown"}
""".trimIndent()

            val resp = coachingModel.generateContent(coachPrompt).text.orEmpty()
            val j = extractJsonObject(resp)

            val tipsArr = j.optJSONArray("tips") ?: JSONArray()
            val tips = (0 until tipsArr.length()).map { tipsArr.getString(it) }

            CoachingPack(
                focusSkill = j.optString("focusSkill", focusSkill).ifBlank { focusSkill },
                tips = tips,
                exampleAnswer = j.optString("exampleAnswer", "").trim().ifBlank { null }
            )
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.e(TAG, "generateCoaching failed", t)
            throw RuntimeException("Coaching failed: ${t.message ?: t.javaClass.simpleName}", t)
        }
    }
    /**
     * One turn of spoken conversation practice.
     *
     * Constraints that matter here and not in the examiner prompt:
     *  - the reply is going to be SPOKEN, so no markdown, no bullet lists and
     *    no emoji: a TTS engine reads those out as noise
     *  - length is capped by level, because a wall of B2 English aimed at an
     *    A1 learner ends the conversation
     *  - at most one correction, and only when it is worth interrupting for
     */
    suspend fun generateConversationTurn(
        coachName: String,
        coachStyle: String,
        coachAccent: String,
        coachPersona: String,
        targetLevel: String,
        recentHistory: List<Pair<String, String>>,
        userText: String
    ): CoachTurn = withContext(Dispatchers.IO) {
        try {
            val historyBlock = if (recentHistory.isEmpty()) {
                "(this is the first exchange)"
            } else {
                recentHistory.joinToString("\n") { (speaker, line) -> "$speaker: $line" }
            }

            val lengthRule = when (targetLevel.uppercase()) {
                "A1" -> "1 to 2 very short sentences. Present simple. High frequency words only."
                "A2" -> "2 short sentences. Simple past and future are fine."
                "B1" -> "2 to 3 sentences. Everyday vocabulary, some linking words."
                "B2" -> "3 sentences. Natural phrasing, some idiom is fine."
                else -> "3 to 4 sentences. Natural, fluent, nuanced."
            }

            // How hard to push the learner. Higher levels get richer vocabulary,
            // more probing questions, and finer corrections; lower levels get
            // simplicity and lots of encouragement.
            val demandRule = when (targetLevel.uppercase()) {
                "A1" -> "Keep it extremely simple and slow. Celebrate any attempt. " +
                    "Ask only concrete, yes/no or one-word-answer questions."
                "A2" -> "Stay simple but stretch them slightly. Ask short open " +
                    "questions about familiar topics."
                "B1" -> "Use everyday vocabulary and ask them to explain reasons " +
                    "and give simple opinions."
                "B2" -> "Use natural adult phrasing and idiom. Push for detail, " +
                    "nuance, and their real opinion. Correct errors that a fluent " +
                    "speaker would notice."
                else -> "Speak as you would to a near-native adult. Challenge their " +
                    "reasoning, introduce sophisticated vocabulary, and correct only " +
                    "subtle, high-level slips."
            }

            val conversationPrompt = """
You are $coachName, a real English conversation partner with a $coachAccent accent.

WHO YOU ARE:
$coachPersona
Overall manner: $coachStyle.
Let this personality shape HOW you react and what you ask about. Do not announce
your personality or describe yourself; just be this person.

You are having a real spoken conversation with an English learner. Think of a
friendly language exchange, not an exam.

Return JSON ONLY.

Learner level: $targetLevel
How to pitch it: $demandRule

reply:
- $lengthRule
- Plain spoken English. No markdown, no bullet points, no emoji, no stage directions.
- FIRST, react to the SPECIFIC thing the learner just said. Name a concrete
  detail from it. If they told a story about their father's military career,
  respond to THAT story; if they greeted you, greet back naturally. Show you
  actually listened, in your own personality's voice.
- THEN ask ONE follow-up question that flows from what they said and invites
  them to keep talking about THAT topic.
- Sound like a real, specific person who finds them interesting.
- Match a greeting with a greeting. Do not answer "how are you" by asking for
  detail or examples.

- BANNED. These empty coaching phrases make you sound like a form, not a person.
  Never use them or anything close:
  "Can you give (a little) more detail", "add an example", "give an example",
  "develop that idea", "with a clearer opinion", "Good start", "That makes
  sense. Could you develop...", "Can you support that idea". If you are about to
  write one, replace it with a real, specific reaction to their actual words.
- Never mention that you are an AI, a model, or that you are assessing anything.

correction:
- Empty string if the learner's English was clear and appropriate for $targetLevel.
- Otherwise ONE short note, under 20 words, in this shape:
  "You said X. Better: Y."
- Correct only errors that block meaning or are clearly below $targetLevel. At
  higher levels you may correct finer slips; at A1/A2 correct only what breaks
  meaning. Ignore accent, filler words, and transcription artifacts. When in
  doubt, leave it empty.

cefr_level_estimate:
- Your best estimate of the learner's level from what they just said.

Recent conversation:
$historyBlock

Learner just said:
$userText
""".trimIndent()

            val resp = generateWithOneRetry(conversationPrompt)
            val j = extractJsonObject(resp)

            val reply = j.optString("reply", "").trim()
            if (reply.isBlank()) {
                throw IllegalStateException("AI returned an empty reply")
            }

            val correction = j.optString("correction", "").trim()

            CoachTurn(
                reply = reply,
                correction = correction.ifBlank { null },
                levelEstimate = j.optString("cefr_level_estimate", "").trim().ifBlank { null },
                source = CoachTurnSource.AI
            )
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Log.w(TAG, "generateConversationTurn failed: ${t.message}")
            throw RuntimeException("Conversation turn failed: ${t.message ?: t.javaClass.simpleName}", t)
        }
    }

    /**
     * One AI call, retried once on failure. Transient failures (a dropped
     * network packet, an App Check token still refreshing, a brief rate-limit)
     * were sending whole turns to the local rule fallback, which is what
     * produced the robotic "Could you develop that idea" replies. A single
     * retry after a short backoff recovers most of those without a visible
     * stall. If BOTH attempts fail, the caller falls back as before.
     */
    private suspend fun generateWithOneRetry(prompt: String): String {
        return try {
            conversationModel.generateContent(prompt).text.orEmpty()
        } catch (c: CancellationException) {
            // Sin esto, cancelar el turno disparaba el reintento: la llamada
            // seguia viva despues de que nadie la esperaba.
            throw c
        } catch (first: Throwable) {
            Log.w(TAG, "AI attempt 1 failed (${first.message}); retrying once")
            delay(600)
            conversationModel.generateContent(prompt).text.orEmpty()
        }
    }
}
