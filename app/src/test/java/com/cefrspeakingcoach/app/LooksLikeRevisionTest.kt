package com.cefrspeakingcoach.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La regla que separa una correccion del motor de una frase nueva, en la capa B
 * de [SpeechCapture] (A.1 de GUIA_PASOS.md).
 *
 * Se prueba aqui y no leyendo en voz alta porque el motor no corta las frases
 * cuando uno quiere: en tres lecturas seguidas del 10-dic corto en una sola.
 * Los tres primeros casos son textos tal cual salieron en trazas del S24; los
 * dos ultimos son sinteticos, para los bordes que las trazas no cubren.
 */
class LooksLikeRevisionTest {

    @Test
    fun motorCorrigeLaFraseRecienTerminada_esCorreccion() {
        // Traza del 10-dic: tras onEndOfSpeech, "leave" paso a "live". Solo
        // comparten la primera palabra; la regla anterior la duplicaba.
        assertTrue(
            looksLikeRevision(
                "I leave in a comfortable apartment in a quiet neighborhood",
                "I live in a comfortable apartment in a quiet neighborhood"
            )
        )
    }

    @Test
    fun fraseNuevaQueEmpiezaConAnd_noEsCorreccion() {
        // Traza del 8-dic, lectura A4: sin el arreglo, "and" borro la frase.
        assertFalse(
            looksLikeRevision(
                "I live in a comfortable apartment in a quiet neighborhood it has three bedrooms two bathrooms a living room a kitchen",
                "and"
            )
        )
    }

    @Test
    fun fraseNuevaQueEmpiezaConMy_noEsCorreccion() {
        // Traza del 8-dic, lectura A5: 23 palabras borradas de una vez.
        assertFalse(
            looksLikeRevision(
                "in a comfortable apartment in a quiet neighborhood it has three bedrooms two bathrooms a living room a kitchen and a small balcony",
                "my"
            )
        )
    }

    @Test
    fun fraseNuevaTrasUnaFraseCorta_noEsCorreccion() {
        // Sintetico: con frases cortas el largo no decide; deciden las palabras.
        assertFalse(looksLikeRevision("I live", "it has"))
    }

    @Test
    fun correccionQueCambiaLaPrimeraPalabra_esCorreccion() {
        // Sintetico: la correccion puede tocar justo la primera palabra.
        assertTrue(looksLikeRevision("in a quiet neighborhood", "I'm a quiet neighborhood"))
    }
}
