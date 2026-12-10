# CEFR Speaking Coach — Guía de pasos

Para profe Andy. **Estado al 10 de diciembre de 2026.**

| Paso | Estado |
|---|---|
| 1 — Cambio de paquete a `com.cefrspeakingcoach.app` | ✅ **Hecho** |
| 2 — Firebase con el paquete nuevo | ✅ **Hecho** |
| 3 — Compilar y probar | ✅ **Hecho** |
| 4 — Publicar el código en GitHub (GPL v3) | ✅ **Hecho** |
| 5 — Lo que falta antes de Play | 🔶 En curso (5.1, 5.3, 5.6 y 5.9 hechos). 5.4 bloquea publicar, no desarrollar |
| Abiertos — A.1 la sesión segmentada como camino real; la capa B ya no borra frases, pero pierde el arranque | 🔴 **Lo de ahora** (A.2, A.6 y A.7 cerrados) |

---

## PASO 1 — Cambio de paquete ✅ HECHO

Se hizo **directamente sobre los archivos**, no con el ZIP v8. Los ZIP que
quedaron por ahí ya no sirven para nada: aplicar cualquiera de ellos ahora
volvería a meter el paquete viejo. Bórralos.

Lo que quedó:

- [x] 58 archivos `.kt` movidos de `com\example\cefrspeakingcoach\` a
      `com\cefrspeakingcoach\app\` (incluidos los 3 de `ui\theme\`), con
      `package` e `import` reescritos
- [x] `app\build.gradle.kts`: `namespace` y `applicationId` en
      `com.cefrspeakingcoach.app`
- [x] `com\example\` borrado por completo en `main`, `test` y `androidTest`
- [x] Borrados dos archivos sueltos de solo comentarios que estorbaban:
      `app\src\main\java\FirebaseAiGateway.kt` y `HomeScreenV2.kt`
- [x] `LICENSE` (GPL v3) y `README.md` en la raíz
- [x] `MODELS_BASE_URL` apuntando a
      `https://github.com/aiacos0195-co/voices-v1/releases/download/models-v1/`

El `AndroidManifest.xml` no necesitó cambios: usa nombres relativos
(`.MainActivity`, `.ReminderReceiver`, `.CefrSpeakingCoachApp`) que se resuelven
contra el `namespace`.

---

## PASO 2 — Firebase con el paquete nuevo ✅ HECHO

- [x] App nueva `com.cefrspeakingcoach.app` creada en el proyecto
      **cefr-speaking-coach**
- [x] SHA-1 y SHA-256 de debug registradas
- [x] `app\google-services.json` reemplazado por el nuevo
- [x] App Check con **Play Integrity** registrado
- [x] Token de depuración nuevo agregado (el viejo estaba atado a la app vieja)
- [x] App vieja `com.example.cefrspeakingcoach` borrada de Firebase

---

## PASO 3 — Compilar y probar ✅ HECHO

- [x] Compila e instala
- [x] La conversación con Gemini responde → App Check quedó bien
- [x] Modelo de voz descargado desde GitHub Releases: 904 voces, funcionando

---

## PASO 4 — Publicar el código (GPL v3) ✅ HECHO

**Repositorio:** https://github.com/aiacos0195-co/cefr-speaking-coach

- [x] Repo público creado con el nombre que ya traía `SOURCE_CODE_URL`
      (`AboutScreen.kt`, línea 45) — no hubo que cambiar el enlace
- [x] `git init` y commit único `a7d93c2` "CEFR Speaking Coach bajo GPL v3":
      109 archivos, 15.879 líneas, rama `main`
- [x] Firmado como `Andy Páez <268912546+aiacos0195-co@users.noreply.github.com>`
      — el correo privado de GitHub, no el real. Identidad puesta con `--local`,
      así que solo aplica a este repo
- [x] Push hecho y verificado: se ven README y LICENSE, y GitHub muestra la
      etiqueta **GPL-3.0** junto al nombre del repo

### Lo que quedó FUERA, verificado contra el commit

| No publicado | Dónde está |
|---|---|
| `app/google-services.json` | En disco; el `.gitignore` lo excluye |
| `local.properties` | En disco; excluido |
| `.idea/` (16 archivos) | En disco; excluido |
| `build/` y `app/build/` (419 MB) | En disco; excluidos |
| `tts-server/` | Borrado — ver abajo |

Barrido de secretos sobre el árbol publicado: sin llaves de Google/Firebase,
ElevenLabs, OpenAI ni AWS, sin tokens de GitHub, sin rutas `C:\Users\`.

El único dato personal que sí se publicó está ahí a propósito: `CONTACT_EMAIL`
en `AboutScreen.kt` línea 37. La GPL quiere que quien recibe la app pueda
conseguir el código y contactar al autor.

### `tts-server` — tema cerrado

Era el servidor de pruebas de ElevenLabs. Al preparar el repo salió que tenía un
`.env` con una API key y que además era un repo git embebido, así que `git add .`
lo iba a meter como puntero vacío.

Ya no hay nada que cuidar: la carpeta **está borrada del disco**, su **repo
privado de GitHub está borrado**, y la **API key de ElevenLabs fue revocada**.
El `.gitignore` conserva las reglas de `tts-server/` y `.env` por si acaso.

### Si algún día vuelves a hacer `git add .`

Mira el `git status` antes del commit. Nunca debe aparecer:
`app/google-services.json`, ningún `.jks` ni `.keystore`, `local.properties`,
ningún `.env`. Si aparece alguno, el `.gitignore` se rompió: para y avísame.
Borrarlo después no sirve — queda en el historial de Git para siempre.

---

## 🔴 ABIERTOS — salieron el 20 de septiembre

Van antes que el resto del paso 5.

### A.1 El reconocedor todavía pierde texto · PRIORITARIO

**Resuelto lo primero.** `SpeechCapture` es hoy el único reconocedor: las
sesiones por nivel y AI Conversation corren el mismo código. Las ventanas de
silencio van siempre puestas, y encima la capa de reinicio con acumulación
(`SESSION_RESTART_ON_FINALIZE = true`), porque el motor que usa el S24 — el
de Google, no uno de Samsung (Anexo A) — ignora las ventanas.

> **NO modo continuo.** Reiniciar y coser los trozos a ciegas sigue descartado
> (Anexo A). La capa que corre hoy es reinicio **con acumulación**, que es otra
> cosa. Esto no lo reabre.

**Lo que sigue perdiendo texto.** Cinco mecanismos, los cuatro primeros medidos
con la traza del 21-sep y el quinto observado el 22-sep. Van en un build
aparte, un commit por punto, en este orden:

1. **`stop()` descarta el final.** Llama a `recognizer.cancel()`, que tira lo
   que el motor tenía sin entregar. Tiene que ser `stopListening()` y esperar
   el final, con tope cerca de **1,5 s**; si no llega, vale el último parcial.
   Con un estado visible **"Processing…"** que bloquee Evaluate, Start, New
   Prompt y Refresh mientras tanto. El vencimiento del temporizador usa el
   mismo camino.

2. **El hueco sordo del reinicio.** Medido en ~600 ms, de los cuales 400 son
   nuestra propia constante `RESTART_DELAY_MS`. A cero, reintentando **solo**
   con `ERROR_RECOGNIZER_BUSY` y trazando cada BUSY.
   *Criterio:* hueco cerca de 200 ms, y **`startListening` = `READY` + `BUSY`**.
   Un BUSY es un `startListening` que legítimamente no tiene `READY`: el motor
   no había soltado la sesión anterior y se reintentó. Cualquier otra
   diferencia sí es una sesión que nació muerta.

3. **Errores sin traza.** Registrar cada `onError` con código y hora, y medir el
   hueco desde el último evento de la sesión que muere — `onEndOfSpeech`
   **o** `onError`, el que llegue.

4. **Decimos "escuchando" antes de tiempo.** El estado solo después de
   `onReadyForSpeech`. Medir también Start→READY en la sesión 1.

5. **Pantalla apagada y app fuera de primer plano** *(nuevo, 22-sep)*. En una
   grabación de 60 s se perdieron unas 25 palabras seguidas en medio del texto,
   y la pantalla se apaga sola a mitad de la grabación.

   Desde Android 9, una app que **no está visible no puede capturar audio**, y
   `SpeechRecognizer` graba a nombre nuestro, no del servicio de
   reconocimiento. Así que al apagarse la pantalla el micrófono se corta. Lo
   que devuelve el motor cambia según el fabricante: a veces `ERROR_NO_MATCH` o
   `ERROR_SPEECH_TIMEOUT`, a veces **nada** — la sesión se queda muda mientras
   la pantalla sigue diciendo "escuchando". Ese último caso es exactamente lo
   observado.

   Y con la capa de reinicio encendida hay un agravante: si el motor reporta
   error con la pantalla apagada, `SpeechCapture` reinicia, y cada reinicio
   vuelve a pedir un micrófono que tampoco le van a dar. Se puede ir medio
   minuto en un ciclo de reinicios que no oye nada.

   El arreglo son dos cosas, no una:
   - **Mantener la pantalla encendida** mientras la captura esté activa
     (`keepScreenOn` sobre la vista, en un `DisposableEffect`, que se revierte
     solo al salir — no la bandera de ventana a mano).
   - **Si la app sale de primer plano igual** (botón de encendido, una llamada,
     cambio de app): detener la captura y **decirlo en pantalla**, en vez de
     seguir "grabando" sin oír. La transcripción de hasta ahí se conserva —
     detener, no cancelar — y se puede evaluar.

   ⚠️ El disparador es `ON_STOP`, **no `ON_PAUSE`**. Un diálogo de permisos o
   el de descarga pausan la actividad sin ocultarla, y ahí el micrófono sigue
   siendo nuestro: detener en `ON_PAUSE` sería un falso positivo en cada
   diálogo.

   Lo mismo en **AI Conversation**.

   *Depende del punto 1:* detener bien necesita el camino de `stopListening()`
   con tope, así que va después, no antes.

   *Criterio:* en la traza de la próxima grabación larga, ningún `ON_STOP`
   durante la captura, y ningún hueco que coincida con el apagado de pantalla.

---

**Resultado de los puntos 1 a 4 — 6-dic-2026, S24, teléfono en la mano, cuarto
en silencio.** Tres lecturas del texto del apartamento (ver 5.8), mismo ritmo,
Stop justo al terminar.

| Lectura | Sesiones | Fronteras | Errores |
|---|---|---|---|
| A1 | 1 | 0 | **1** — falta "and" |
| A2 | 2 | 1 | **4** — balcony→battery; "My favorite place"→"Blaze" |
| A3 | 3 | 2 | **7** — "It has three bedrooms"→"sweet bathrooms"; "My favorite place"→"replace" |

Las cuatro pruebas pasan:

- **Detener no pierde la última frase: pasa, y demostrada.** En A3, Stop a los
  26854 ms con el parcial en "...plenty of natural"; `onEndOfSpeech` a 27023;
  parcial con "light" a 27047; **FINAL vacío**, y el rescate del parcial lo
  guardó. Con el código de septiembre esa lectura moría en "plenty of natural".
- **"Processing" duró 217 ms.** No se alcanza a ver, que es lo que se quería.
  Y corrobora por otro camino los 181-270 ms que mide la traza entre
  `onEndOfSpeech` y el final.
- **`startListening` = `READY` + `BUSY`** en las tres. A3: 3 = 3 + 0.
- **Start→READY de la sesión 1: 43, 41 y 48 ms.** (Una medición de 415 ms era
  motor frío justo después de instalar; descartada.)
- **Reinicio sin retardo: cero BUSY** en los cuatro reinicios reales, todos
  después de una sesión que sí produjo texto. Los 400 ms se estaban pagando por
  nada — confirmado en el caso que importa, no solo en silencio.

**Lo que no se arregló, y por qué no se puede.** La ventana sorda bajó de
~600 ms a 236-342 ms. Pero 240 ms siguen bastando para destruir tres palabras,
y el desglose dice que ya no hay de dónde recortar:

| Tramo | Tiempo | ¿Es nuestro? |
|---|---|---|
| `onEndOfSpeech` → final del motor | 181-270 ms | No |
| final → `startListening` | ~5 ms | **Sí, y es todo lo que queda** |
| `startListening` → `READY` | 54-66 ms | No |

Dos tercios son el motor tardando en entregar su final. **La frontera ya no se
puede acortar, solo eliminar** — y eso es lo que hace la sonda de sesión
segmentada, que por eso pasa a ser lo siguiente y no un pendiente más.

Y peor: en las tres fronteras el motor volvió a reportar "habla detectada" entre
10 y 185 ms **después** de haber declarado `onEndOfSpeech`. Decide que dejaste de
hablar mientras todavía estás hablando, así que la frontera no cae en un
silencio: cae encima de una palabra.

**Dónde caen los errores.** Todos menos uno, en una frontera de reinicio. La
excepción es el "and" que falta en A1, que **no tuvo ninguna frontera**.

*Corregido el mismo 6-dic, más tarde:* ese "and" casi seguro no es del
reconocedor. En la primera lectura con la sonda (abajo) profe Andy dijo que se
lo había saltado él al leer, en el mismo punto del texto. Con un solo caso no se
podía fijar un suelo de ~1, como se había escrito aquí, y la tercera lectura con
la sonda salió con **cero** errores. El suelo está entre 0 y 1.

**Y el mismo texto se partió distinto tres veces** — 1, 2 y 3 sesiones, mismo
ritmo y mismo cuarto. El corte no es determinista. Es, otra vez, por qué una
lectura no es una muestra.

---

**La sonda de sesión segmentada — 6-dic-2026, mismo teléfono, mismo texto.**

`EXTRA_SEGMENTED_SESSION` (API 33) le pide al motor que entregue el texto por
tramos (`onSegmentResults`) **sin cerrar la sesión**. Si lo soporta, no hay
reinicio y no hay frontera. La sonda va en `SpeechCapture` detrás de
`SEGMENTED_PROBE`, que además exige `BuildConfig.DEBUG`: no llega a release.

Dos cosas del diseño que conviene no perder:

- `EXTRA_SEGMENTED_SESSION` **no es un booleano**: su valor es el *nombre* de
  otro extra, que define cuándo termina la sesión. Con `MINIMUM_LENGTH_MILLIS`
  pasa a significar cuánto dura la sesión entera (la sonda usa 120 000 ms). En
  el intent de siempre ese mismo extra vale 1500 para la capa A, y cerraría la
  sesión segmentada al segundo y medio. Por eso la sonda tiene **su propio
  intent**.
- La traza registra el caso en que el motor **ignora** la sonda (llega
  `onResults` y nunca `onSegmentResults`). Sin esa línea, una sonda que no hace
  nada se parece a una sonda que funciona.

La primera línea de la traza dice qué motor se usó. Salió
`com.google.android.tts/…GoogleTTSRecognitionService` — ver Anexo A.

| Lectura | Modo | Sesiones | Bordes | Bordes con pérdida | Errores |
|---|---|---|---|---|---|
| A1 | capa B | 1 | 0 | — | 0–1 (el "and", ver arriba) |
| A2 | capa B | 2 | 1 | **1** | 4 |
| A3 | capa B | 3 | 2 | **2** | 7 |
| S1 | sonda | 1 | 0 | — | **0** — ver la nota de abajo |
| S2 | sonda | 1 | 3 | **0** | 3 — quiet→choir, two→to, large→lot |
| S3 | sonda | 1 | 1 | **0** | **0** — 47 de 47 |
| A4 | capa B | 4 | 3 | **2** | llegaron 25 de 47 — ver el hallazgo del 8-dic |
| A5 | capa B | 4 | 3 | **2** | llegaron 21 de 47 — ver el hallazgo del 8-dic |
| S4 | sonda | 1 | 2 | **0** | **0** — 47 de 47 |
| A6 | capa B | 2 | 1 | **1** | 45 de 47 — se perdió "I live" al arrancar |
| A7 | capa B | 2 | 1 | **1** | 45 de 47 — se perdió "I live" al arrancar |
| A8 | capa B | 6 | 5 | — | primer intento del arreglo: duplicó una frase (ver abajo) |
| A9 | capa B | 4 | 3 | **1** | 46 de 47 — "I live" llegó como "if" |
| S5 | sonda | 1 | 2 | **0** | **0** — 47 de 47 |

*Corrección del 7-dic:* S1 figuraba con un error, natural→**un**natural. Profe
Andy aclaró que fue su pronunciación y que el motor la transcribió tal cual: ahí
el motor no se equivocó (A.6, punto 2).

*8-dic:* A4, A5 y S4 se grabaron para la prueba del A.7, con el formato
automático pedido; el motor lo ignoró (A.7), así que el reconocimiento es el de
siempre. Con S4 la sonda suma seis bordes, y ninguno perdió texto.

Capa B: tres bordes, **los tres** perdieron texto. Sonda: cuatro bordes,
**ninguno**. En S2 el motor cortó justo después de "neighborhood" y de
"balcony" — los dos sitios donde A2 y A3 perdían "It has three bedrooms" y "My
favorite place" — y esta vez llegaron enteros, porque el micrófono no se cierra
entre tramos.

**La frontera quedó eliminada, no acortada.** Los errores que quedan, todos en
S2, son mutaciones de calidad del motor, ninguno en un borde. Eso es otro problema
(5.8). S3 es la primera transcripción perfecta del proyecto.

⚠️ **Hallazgo del 8-dic: la capa B pierde texto por código nuestro, no solo por
el motor.** En A4 y A5 se perdió casi toda la primera mitad del texto. La traza
muestra cómo:

1. El motor deja de escuchar (`onEndOfSpeech`) y entrega el parcial completo:
   "…a living room a kitchen".
2. Detecta habla nueva **en la misma sesión** y manda un parcial corto: "and"
   en A4, "my" en A5.
3. `onPartialResults` compara los dos. El corto no continúa al largo ni al
   revés, así que gana el último, y el largo se borra.
4. Llega el final vacío, y el rescate guarda solo "and".

En A5 se fueron así 23 palabras de una vez. No se puede saber si A2 y A3
perdieron texto por lo mismo: sus trazas no quedaron guardadas. Pero el 5.8
dice que el hueco de la frontera "es latencia del motor, no código nuestro", y
al menos en A4 y A5 eso no es cierto.

**Arreglado el 10-dic (`ec053b4`).** Si `onEndOfSpeech` ya llegó y el parcial
nuevo no continúa al pendiente, hay que decidir si es una **corrección** de la
frase terminada o una **frase nueva**. Si es frase nueva, la anterior se guarda
antes de que la pise. Lo decide `looksLikeRevision`: una corrección cubre el
mismo audio, así que mide parecido y repite casi todas las palabras; una frase
nueva empieza corta y con palabras que no estaban.

Un primer intento comparaba solo las palabras del comienzo, y falló en el
teléfono (A8): tras terminar la frase, el motor la corrigió de "I **leave** in a
comfortable…" a "I **live** in a comfortable…". Solo compartían "I", la regla lo
tomó por frase nueva y la frase quedó duplicada.

Como el motor no corta las frases cuando uno quiere (en A6 y A7, ni con
pausas), la regla se prueba con `LooksLikeRevisionTest`: cinco casos, tres
copiados de trazas reales (el "leave→live" de A8, y el "and" y el "my" de A4 y
A5). En el teléfono quedó probada la conexión del arreglo (A8), y que con la
regla buena no rompe nada (A9 por la capa B, S5 con la sonda). La regla buena
todavía no se ha visto actuar en vivo: el motor no repitió el caso.

⚠️ **Lo que le queda a la capa B: pierde el arranque.** En A5, A6, A7 y A9 la
primera sesión murió con `NO_MATCH` justo al detectar habla, y se llevó "I
live" (en A9 dejó "if"). Con la sonda no pasó ni una vez (S4, S5). Es del motor
al arrancar, no de nuestro ensamblado, y es otra razón para que la sonda sea el
camino real.

*Visto una vez, 10-dic:* con la sonda, el primer intento de S5 terminó con
`ERROR_NETWORK` a los dos segundos y la captura se cerró sin texto
(`end=FAILED`). Al volver a grabar funcionó. Si se repite, ver si conviene
reintentar en vez de terminar.

**Pendiente — la sonda como camino real.** Hoy solo corre en debug. Para la v1
hay que convertirla en el camino por defecto, con la capa B como respaldo cuando
el motor la ignore (la traza ya sabe detectar ese caso). La capa B se queda en el
código pase lo que pase: la documentación dice que el extra "puede no tener
ningún efecto según el motor", el mismo riesgo que ya nos mordió con las
ventanas de silencio.

**Pendiente — punto 5, la pantalla.** La comparación B contra C (60 s con el
apagado de pantalla en 2 minutos, contra el apagado normal) no se ha hecho. Las
lecturas de arriba duran 25–28 s, por debajo del apagado, así que no dicen nada
de esto. Medirla con el camino que quede por defecto.

### A.2 El ícono ✅ HECHO (6-dic-2026)

Fuera el robot verde de la plantilla. Burbuja de diálogo blanca con tres barras
ascendentes sobre el índigo de marca (`#6A5AE0`, `BrandIndigo`): hablar y subir
de nivel. Se eligió entre cuatro conceptos; el de una "A" con una onda se
descartó porque a 48 px se leía como una montaña.

- Todo el primer plano cabe en la **zona segura de 72×72** del ícono adaptativo
  de 108×108; el resto lo recorta la máscara del lanzador, que cambia entre
  fabricantes.
- Las barras son **huecos** (`fillType="evenOdd"`), no figuras encima. Por eso
  `ic_launcher_foreground.xml` sirve también de capa monocroma en Android 13:
  teñida de un solo color, una barra pintada encima desaparecería.
- Los `.webp` de las cinco densidades también se regeneraron. Con minSdk 26 no
  los usa nadie — gana siempre el XML adaptativo — pero tenían el robot dentro y
  el repo es público.

Para la ficha de Play (5.5) falta un PNG de 512×512; sale del mismo dibujo.

### A.3 La portada dice "PREMIUM ACCESS"

La app es gratuita. Quitarlo.

### A.4 Practice Plan no topa el contador en la meta

Muestra **"9/3 sessions completed"**. El contador sigue subiendo pasada la meta
en vez de quedarse en 3/3. Dos cosas que mirar de una vez: el número, y la
barra de progreso, que con una fracción mayor que 1 puede dibujarse rara.

### A.5 Números y fechas siguen el idioma del teléfono, el texto el de la app

Se ve mezclado dentro de una misma pantalla:

- Progress: **"2,6"** con coma al lado de **"/ 5.0"** con punto
- Historial: **"sept 21"** en una pantalla que está en inglés

La causa es que hay dos fuentes de idioma. El texto sale de `UiLanguage`, que
el alumno elige con el botón de traducción; los números y las fechas salen de
`Locale.getDefault()`, que es el del teléfono. En un teléfono en español con la
app en inglés, cada frase mezcla los dos.

La regla que hay que aplicar distingue dos tipos de pantalla:

- **Las bilingües** (Settings, Coach Voice, About) formatean según `UiLanguage`,
  no según el teléfono. Si el alumno eligió español, la coma decimal es correcta.
- **Las que son siempre en inglés** (Progress, History, Practice Plan, Session)
  formatean **en inglés**, no según el teléfono. Ahí no hay elección que seguir.

Ojo al revisar: `formatReminderTime` en `SettingsScreen` ya usa
`Locale.getDefault()`. Con `"%d:%02d"` no se nota —no hay separador decimal—
pero es el mismo patrón y conviene dejarlo coherente.

### A.6 El evaluador ✅ HECHO (7-dic-2026)

Tres problemas, encontrados el 6-dic y arreglados el 7-dic: la nota no era
reproducible, cobraba lo que no es del alumno, y no había rúbrica. Commits
`d7076e0`, `ee23ddf` y `6854975`.

**Cómo se mide: el campo de calibración (solo debug).** Practice Session, debajo
de Evaluate: se pega un texto y los segundos hablados, y va directo al
evaluador, sin reconocedor. Mismo prompt, mismo modelo, misma corrutina que una
evaluación real; lo único distinto es que **no se guarda en el historial**, para
no ensuciar Progress. Dos campos obligatorios, sin valores por defecto: unos
segundos inventados serían un wpm inventado entrando al prompt.

Existe porque medir el evaluador con la voz no se puede: dos lecturas del mismo
texto dan transcripciones distintas, y al cambiar algo del prompt no hay forma
de saber si la nota cambió por el cambio o por la grabación.

**1. No era reproducible — ARREGLADO.** La transcripción de S1 (46 palabras, con
"unnatural light"), pegada siempre igual y en la misma sesión:

| `thinkingBudget` | `temperature` | Corridas | Resultado |
|---|---|---|---|
| 0 | 0.2 | 3 | A2 3/5 · B1 4/5 · A2 3/5 |
| 0 | 0.0 | 3 | B1 4/5 · B1 4/5 · A2 3/5 |
| **512** | 0.0 | **7** | **B1 las siete** |

Con el razonamiento en cero, la misma entrada daba una banda MCER u otra, mitad
y mitad. Bajar la temperatura no movió nada, así que la variación nunca vino del
muestreo. Se había asumido que puntuar contra una rúbrica era "tarea de esquema
fijo" (5.7); elegir entre A1 y C2 sin descriptores resultó ser un juicio, y sin
presupuesto para hacerlo el modelo caía a un lado u otro del límite entre dos
bandas contiguas.

Arreglo: `feedbackModel` con **`thinkingBudget = 512`** (`ee23ddf`). La
temperatura queda en 0 (`d7076e0`): es lo correcto para un examinador, pero
**no da reproducibilidad por sí sola**, y el comentario del código lo dice.

Queda un temblor de **±1 en un criterio suelto**: Fluency y Grammar dieron 4 en
las siete; Vocabulary y Coherence alternan 3 y 4. Mucho menos dañino que una
banda entera, pero no es cero.

El riesgo que había motivado el cero no se cumple: un texto de **112 palabras y
62 s** con 512 de razonamiento devolvió el JSON completo, sin `MAX_TOKENS`
(`maxOutputTokens = 2048`). Salió **B2**, una banda por encima del texto corto,
con el prompt de entonces. Con la rúbrica (punto 3) los dos salen B2: más largo y
con más vocabulario no basta si no cumple ningún descriptor de C1.

⚠️ **Las sesiones evaluadas antes de `ee23ddf` tienen la banda contaminada.**
Hoy son solo las de prueba de profe Andy, así que no hay alumnos afectados. Pero
las medias de Progress y el "Focus today" del Practice Plan de este teléfono se
calcularon con ese ruido.

**2. Cobraba lo que no es del alumno — ARREGLADO.** Con el texto corto, aun con
512 de razonamiento, el evaluador devolvía "Add proper punctuation" y "Fix
run-on sentences": le cobraba al alumno que la transcripción no traiga puntos,
y el reconocedor nunca los pone. Tres cambios del prompt:

- **La posición.** Cómo leer la transcripción va al final, después de los
  datos, donde más pesa.
- **La cuota.** `improvements` pasó de "exactly 3" a **1 a 3**, "menos antes
  que relleno". Con un texto corto y limpio no hay tres cosas que mejorar, y se
  rellenaba con lo que estaba a mano.
- **Sin audio.** Una línea dice que no oye pausas, ritmo, entonación, acento ni
  pronunciación, y que no opine de eso.

En las 13 corridas del punto 3 no salió ni una mejora de puntuación,
mayúsculas u oraciones corridas.

**Corrección de profe Andy, 7-dic: "unnatural light" no fue el reconocedor.**
Esta guía lo trataba como error del motor. Fue la pronunciación de profe Andy,
y el motor la transcribió tal cual, así que el evaluador hizo bien en
corregirlo. Lo que el caso sí muestra es el límite del 5.8: sin audio, el
evaluador no distingue una palabra mal pronunciada de una mal reconocida, y no
puede decirle al alumno que lo que falló fue la pronunciación.

*Criterio original:* tres corridas sobre S1 sin mejoras de puntuación,
mayúsculas, oraciones corridas ni de "unnatural", y la banda en B1. Cómo quedó:
lo de la puntuación se cumple. Lo de "unnatural" se retira por la corrección de
arriba. Lo de B1 se sustituye: venía de un prompt sin descriptores, y con la
rúbrica del punto 3 la misma transcripción sale B2 las tres veces. Queda
escrito así para que no parezca que se movió el criterio para que pasara.

**3. No había rúbrica — ARREGLADO (`6854975`).** El prompt pedía elegir entre
A1 y C2 sin un solo descriptor. Con eso la nota dependía de la redacción: con
razonamiento 512, la misma transcripción salió siete de siete B1 con un prompt,
y B1, A2, A2 con otro que solo cambiaba instrucciones de sitio.

Ahora el prompt trae descriptores de las seis bandas para cada criterio,
**parafraseados** de la Tabla 3 del MCER ("qualitative aspects of spoken
language use", Consejo de Europa, 2001). Paráfrasis y no copia: el Consejo pide
permiso para reproducir sus tablas y este repo es público. Interaction no entra
porque el alumno habla solo.

| Criterio en la app | Columna del MCER |
|---|---|
| Vocabulary | Range |
| Grammar | Accuracy |
| Fluency | Fluency |
| Coherence | Coherence |

Las reglas, todas escritas en el prompt:

- Por criterio, la banda más alta cuyo descriptor se cumple **completo**. Ante
  la duda entre dos, la inferior: una banda se da cuando se cumple, no cuando
  se roza.
- La nota de cada criterio sale de su banda: A1 = 1, A2 = 2, B1 = 3, B2 = 4,
  C1 o C2 = 5.
- El nivel estimado es la **segunda** de las cuatro bandas ordenadas de menor a
  mayor (mediana inferior), y Overall es la nota de ese nivel. La banda global
  sale de los criterios, no de otra decisión libre del modelo.
- Las mejoras apuntan a la banda siguiente, y solo a cosas que se cambian
  hablando.
- La versión corregida es la transcripción **completa**, con puntuación normal
  y solo los errores reales corregidos. Conserva toda palabra correcta,
  vocabulario avanzado incluido. Sin tope de palabras: con "max 80", el texto
  de 112 palabras salió una vez entero y otra cortado en las dos últimas
  oraciones, sin aviso. La puntuación hay que pedirla: sin pedirla, el modelo
  devolvió el bloque crudo.

**Decisión de profe Andy:** ceñirse a los descriptores al pie de la letra,
aunque un texto parezca mejor; si no, la rúbrica no sirve. Por eso T3, con más
vocabulario que T2, se queda en B2 como T2: nada en él cumple un descriptor de
C1.

**Fluency sin audio.** En el MCER es tempo, vacilación y pausas, y nada de eso
se oye. Los descriptores están escritos con lo que el texto sí muestra: el
largo de la respuesta, cuánto se desarrolla, y las repeticiones o arranques en
falso que quedan en la transcripción; el wpm solo como control. El primer
borrador decía "fairly even rate" en B2, y el evaluador le dijo al alumno que
su ritmo era parejo, algo que un promedio no puede mostrar. Quitar la frase del
descriptor no bastó ("smooth connected speech"), ni prohibirla en el bloque
final ("connected speech smoothly"). Lo que funcionó fue decir en la
especificación de `strengths` de qué **sí** hablar: lo que dijo el alumno, no
cómo sonó. Este criterio sigue medio ciego hasta el 5.8.

⚠️ **Y una de esas señales la borra nuestro propio código.**
`normalizeTranscript` (`SpeechCapture`) colapsa palabras y frases repetidas
("house house" → "house") antes de que el texto llegue al evaluador. Se hizo
para borrar los duplicados que metía el motor al reiniciar. Con la sesión
segmentada ya no hay reinicios, así que lo que borra ahora son repeticiones
reales del alumno. Revisarlo cuando la sonda pase a camino real (A.1).

**Resultados** (campo de calibración; textos en el Anexo B):

| Texto | Prompt | Banda | F / G / V / C |
|---|---|---|---|
| T1 — 26 palabras, 20 s, errores de artículo, plural y sujeto | borrador | A2 · A2 | 3/2/2/2 · 2/2/2/2 |
| T1 | final | A2 | 2/2/2/2 |
| T2 — transcripción de S1, 27 s | borrador | B2 · B2 · B2 | 4/4/4/4 · 4/4/4/3 · 4/4/4/3 |
| T3 — 112 palabras, 62 s | borrador | B2 · B2 | 4/4/4/3 · 4/4/4/4 |
| T3 | ajustes intermedios | B2 · B2 · B2 | 4/4/4/3 · 4/4/4/4 · 4/4/4/4 |
| T3 | final | B2 · B2 | 4/4/4/4 · 4/4/4/4 |

Trece corridas: la banda no cambió en ninguna repetición. Lo que se mueve es un
criterio suelto, ±1, y la mediana inferior lo absorbe. Las versiones corregidas
conservan "enormous", "large" y "provides plenty of natural light", y la de T1
corrige solo lo que hace falta: "I live in a house. The house is big. I have
two bedrooms…".

⚠️ **La escala de números cambió.** Antes un B1 salía con 4/5; ahora 4/5 es B2.
Las notas del historial anteriores a `6854975` no son comparables con las
nuevas, y las anteriores a `ee23ddf` ya tenían la banda contaminada.

### A.7 Puntuación automática en la transcripción ❌ PROBADO: este motor no la da (8-dic-2026)

Idea de profe Andy (7-dic): al dictarle a la app de Claude, la transcripción
sale con puntos y comas. Android lo ofrece desde la API 33, la misma de la
sesión segmentada: `RecognizerIntent.EXTRA_ENABLE_FORMATTING`, con
`FORMATTING_OPTIMIZE_QUALITY` o `FORMATTING_OPTIMIZE_LATENCY`. Pide
puntuación y mayúsculas que nadie dijo en voz alta.

**Resultado, 8-dic.** El motor de Google del S24 ignora el extra, con la sesión
segmentada (S4) y sin ella (A4 y A5). Ningún tramo, parcial ni final trajo un
punto, ni una mayúscula fuera de "I". El paquete de resultados solo trae
`current_locale`, `results_recognition` y `confidence_scores`: no hay texto
formateado aparte. La sonda se quitó del código porque con este motor no hace
nada. Para repetirla con otro motor: `EXTRA_ENABLE_FORMATTING` con
`FORMATTING_OPTIMIZE_QUALITY`, más `EXTRA_HIDE_PARTIAL_TRAILING_PUNCTUATION`, en
los dos intents, y una traza que liste todas las hipótesis y las claves del
`Bundle` de cada tramo y cada final.

Lo que queda, si algún día hace falta: el texto puntuado ya existe en la
versión corregida del evaluador. El reconocedor en el dispositivo
(`createOnDeviceSpeechRecognizer`) es otro motor y podría soportarlo, pero
cambiar de motor es un cambio grande que no se justifica solo por la
puntuación.

Lo que había que revisar antes de activarlo, por si se retoma:

- **Puede no hacer nada.** Como con las ventanas de silencio, el motor decide
  si respeta el extra. Se prueba con la traza, igual que la sonda.
- **El deduplicado compara texto.** `dedupKey` pasa a minúsculas pero no quita
  la puntuación: "balcony." y "balcony" dejan de ser iguales. Lo mismo con la
  fusión por prefijo. Hay que normalizar antes de comparar.
- **El prompt del evaluador dice que la transcripción no trae puntuación.** Si
  la trae, hay que cambiarlo y aclarar que esa puntuación la puso el motor: no
  es del alumno y no se cobra ni se premia.
- **Gana el alumno al leer, no la nota.** Su transcripción con puntos se lee
  mejor. Para el evaluador, esos puntos son una suposición del motor, no algo
  que el alumno marcó.

---

## PASO 5 — Lo que falta antes de publicar en Play

### 5.1 Esconder la pantalla de audición en release ✅ HECHO

La entrada del menú va envuelta en `BuildConfig.DEBUG` (`AppDrawerShell.kt`). En
release no se dibuja, y como no hay otra forma de navegar hasta ahí, la pantalla
queda inalcanzable. El código sigue en su sitio para seguir afinando voces en
debug.

### 5.2 Decidir sobre `coach_voice_packs`

Los WAV de síntesis concatenativa son el motor de respaldo antes de la voz de
Android. La pregunta sigue sin responder: cuando borraste el modelo y el coach
habló con esos WAV, **¿sonó mejor o peor que la voz del sistema?**

- Si peor → quitamos el motor completo (5 archivos de código + los assets)
- Si mejor → se queda

### 5.3 Traducción en Settings ✅ HECHO

`SettingsStrings.kt`, con el mismo patrón de `AboutStrings` y `CoachVoiceStrings`.

De paso se arregló algo que venía de antes: el idioma vivía dentro de cada
pantalla, así que la barra superior del drawer seguía en inglés encima de una
pantalla en español. Ahora el idioma vive en `MainActivity` y baja tanto a las
tres pantallas traducidas como a la barra.

### 5.4 Play Console y App Check en producción

🔶 **La fecha que esta guía daba — 2 de noviembre de 2026 — ya pasó**, y la
lista de abajo sigue sin marcar.

**Comprobado el 6 y el 7 de diciembre:** con el build de debug y su token de
depuración registrado, Evaluate y Refresh Prompt (AI) responden — decenas de
llamadas a Gemini, ningún error de App Check en Logcat.

Hay que leer bien qué prueba eso, porque es fácil sacar de más: confirma que
**el camino de desarrollo** funciona. No dice nada del camino de un alumno real,
que no tiene token de depuración y pasa por Play Integrity — justo el punto de
la lista que es "el error más difícil de detectar", porque a ti te sigue
funcionando en debug. Como todavía no hay alumnos, hoy no hay nada roto. Pero
**esto bloquea publicar**: nada sale a Play sin que esta lista esté hecha.

- [ ] Publicar la app (aunque sea en prueba interna)
- [ ] **Copiar la SHA-256 de la "clave de firma de la app" que muestra Play
      Console** y agregarla en Firebase. Con Play App Signing, Google vuelve a
      firmar tu APK con otra llave; si registras solo la tuya, Play Integrity
      falla para los usuarios reales **y a ti te sigue funcionando en debug**.
      Es el error más difícil de detectar de toda esta lista.
- [ ] Vincular el proyecto de Firebase con Google Play
- [ ] Mirar las métricas en App Check → pestaña APIs
- [ ] Activar la obligatoriedad **solo** cuando veas tráfico verificado real
- [ ] **Protección contra repetición (replay protection) en AI Logic.** Quedó
      sin aplicar en la consola a propósito: exige que la app pida *tokens de un
      solo uso* (limited-use tokens) al inicializar Firebase AI, y hoy no lo
      hace. Activarla antes de cambiar el código deja la conversación sin
      responder. Primero el código, después el interruptor.

### 5.7 Presupuesto de razonamiento en la conversación

`promptBankModel` y `coachingModel` van con `thinkingBudget = 0`: son tareas de
esquema fijo y el razonamiento solo les gastaba presupuesto de salida.

`feedbackModel` **ya no**: va con 512 desde el 7-dic. Se había puesto en cero con
el mismo argumento, y resultó falso — sin razonamiento la banda MCER salía
distinta para la misma entrada (A.6). Elegir un nivel no es esquema fijo.

`conversationModel` quedó **sin tocar**, con el razonamiento por defecto de
Gemini 2.5 y `maxOutputTokens = 1500`. Funciona, así que no se cambió en la
misma tanda.

**Pendiente:** probar ahí un presupuesto bajo — 256 o 512, **no cero** — a ver
si acorta la demora de las respuestas del coach. A diferencia del examinador,
aquí el razonamiento sí puede estar aportando: decidir qué responder y qué
corregir es una tarea abierta. Por eso se prueba, no se apaga.

### 5.9 Versión 1 sin inicio de sesión ni Firestore ✅ HECHO

**Decisión (21-sep-2026).** La v1 sale sin cuenta de Google y sin nube. El
progreso lo cubre el Auto Backup de Android. La base de Firestore nunca llegó a
crearse, así que no hay datos que migrar.

Lo que se gana: desaparece el "recogido por el desarrollador" del formulario de
Seguridad de los datos. Sin correo, sin nombre, sin transcripciones en un
servidor propio.

**Impedimento que hay que resolver en el mismo cambio.** Auto Backup tiene un
tope de 25 MB por app, y el modelo de voz vive en `filesDir` y ocupa ~96 MB.
Medido con `bmgr` en el S24: sin la voz descargada el paquete da Success con
316 KB; con la voz, **"Size quota exceeded"**. Y cuando se pasa el tope Android
**no recorta: descarta la copia entera, en silencio**. O sea que hoy, con Auto
Backup "activado", el progreso de quien haya descargado la voz no se respalda.

**Tres commits, en este orden:**

1. **Reglas de respaldo.** Lista de **inclusión**, no de exclusión: solo los seis
   `.xml` de la app. Así `filesDir` queda fuera —el modelo con él— y ningún
   interno de Firebase entra nunca, se llame como se llame en la versión que
   venga. Con la extensión en el `path`, que si no coincide deja las prefs fuera
   sin avisar:

   `cefr_sessions.xml` · `cefr_settings.xml` · `cefr_prompt_store.xml` ·
   `sherpa_speaker_ids.xml` · `ui_language_prefs.xml` · `voice_download_prefs.xml`

   En `backup_rules.xml` y en las **dos** secciones de
   `data_extraction_rules.xml` (`cloud-backup` y `device-transfer`), para que el
   comportamiento sea igual por cualquier camino.

   ⚠️ El costo de la lista de inclusión: **unas prefs nuevas hay que agregarlas
   a las dos reglas**, o dejan de respaldarse en silencio. Va comentado en cada
   `getSharedPreferences`.

   Incluye el texto de Coach Voice: "Se descarga una vez en cada teléfono y
   queda guardada ahí."

2. **Fuera login y Firestore.** `AuthManager.kt` y `FirestoreSessionRepository.kt`;
   seis dependencias (`firebase-auth`, `firebase-firestore`, las dos de
   `credentials`, `googleid` y `kotlinx-coroutines-play-services`); el bloque de
   cuenta del drawer con sus cinco parámetros; unas 60 líneas de `MainActivity`.
   `google-services.json` y su plugin se quedan: los usan AI Logic y App Check.

   Con el texto nuevo de privacidad en "Acerca de", en los dos idiomas.

3. **Evaluación duplicada.** Marca de "esta transcripción ya se evaluó", limpiada
   en `beginCapture()`, con el botón **deshabilitado** — no una guarda que
   ignore el toque en silencio. Hoy dos pulsaciones guardan dos sesiones
   idénticas, porque el id sale de `System.currentTimeMillis()` y el dedup de
   `SessionStore` compara por id.

**Plan de prueba** — en este orden. **La restauración va de última**, porque
desinstalar cambia el token de depuración de App Check y hay que registrar el
nuevo antes de volver a probar nada que use AI Logic.

**1. Respaldo con la voz descargada.** Es la prueba que justifica el commit de
reglas.

```
adb shell bmgr backupnow com.cefrspeakingcoach.app
```

Debe dar Success. **La línea que vale es la del paquete** — la última,
`Backup finished with result: Success`, se refiere a la corrida y sale bien
aunque el paquete falle.

**2. Tamaño: que no entre nada de más.**

```
adb shell run-as com.cefrspeakingcoach.app ls -l shared_prefs
```

Sumar los seis y comparar con lo que reportó `bmgr`. Si `bmgr` da claramente
más que la suma, está entrando algo que no debería.

**3. Sin inicio de sesión.** La app abre directo a la sesión: ni pantalla de
Google, ni entrada de cuenta en el menú, ni mención de sincronización en ningún
texto. El historial y el progreso siguen cargando —viven en `cefr_sessions.xml`,
que no se tocó.

**4. Una transcripción, una evaluación.** Grabar → Evaluate → esperar el
resultado → Evaluate otra vez: el botón queda deshabilitado y dice
`Already evaluated - record again`, y el historial **no** gana una sesión
repetida. Grabar de nuevo, o New Prompt, lo vuelve a habilitar.

**5. Grabar, no evaluar, y pulsar Refresh Prompt (AI):** la transcripción se
borra y Evaluate queda deshabilitado.

**6. Restauración — al final.**

Primero el APK. **"Run" de Android Studio no actualiza
`app/build/outputs/apk/debug/`**: el que esté ahí puede ser de hace semanas.
Generarlo desde **Build → Build APK(s)** y **comprobar la fecha del archivo**
antes de instalar.

Esta prueba cambia un ajuste del teléfono, así que va con el camino de vuelta.
Anotar primero cuál transporte tiene el `*`:

```
adb shell bmgr list transports
adb shell bmgr transport com.android.localtransport/.LocalTransport
adb shell bmgr backupnow com.cefrspeakingcoach.app
adb uninstall com.cefrspeakingcoach.app
adb install app/build/outputs/apk/debug/app-debug.apk
adb shell bmgr list sets          # tomar el token
adb shell bmgr restore <token> com.cefrspeakingcoach.app
```

Vuelta al original, **sin falta** — es un teléfono personal y sus copias reales
no pueden dejar de hacerse:

```
adb shell bmgr transport <el que tenía el * al principio>
adb shell bmgr list transports    # el * de vuelta donde estaba
adb shell bmgr enabled            # tiene que decir enabled
```

Tres criterios al abrir la app restaurada:

- El historial vuelve, con las sesiones que había.
- Coach Voice dice "Voz natural no descargada" — el modelo de 96 MB no viajó,
  que es justo lo que queremos.
- El recordatorio: **o** queda una alarma programada, **o** aparece la tarjeta
  de notificaciones bloqueadas. Las dos son correctas, porque Android puede
  restaurar o no el permiso. **Que no salga ninguna de las dos es el fallo.**

```
adb shell "dumpsys alarm | grep cefrspeakingcoach"
```

**Las comillas no son opcionales.** En PowerShell, sin ellas el `grep` corre en
Windows, donde no existe; hay que mandar la tubería entera dentro del `adb
shell`.

Al terminar: registrar en Firebase el token de depuración nuevo de App Check.

---

**Resultado — 22-sep-2026, las seis pruebas pasan.** Empujado en cinco commits.

| # | Prueba | Resultado |
|---|---|---|
| 1 | Respaldo con la voz descargada | ✅ Success, **19968 bytes** (antes: "Size quota exceeded") |
| 2 | Que no entre nada de más | ✅ Cuadra byte a byte |
| 3 | Sin inicio de sesión | ✅ Ni cuenta ni Google en el menú |
| 4 | Una transcripción, una evaluación | ✅ Botón deshabilitado, sin sesión repetida |
| 5 | Grabar, no evaluar, Refresh Prompt | ✅ Transcripción borrada, Evaluate deshabilitado |
| 6 | Restauración | ✅ `restoreFinished: 0` |

**La prueba 2 salió exacta, no solo "menor que".** Cinco de los seis archivos
existen (`voice_download_prefs.xml` no, porque nunca se cambió el ajuste de solo
WiFi; la regla lo cubre cuando exista). En tar, cada archivo son 512 de cabecera
más el contenido redondeado a múltiplo de 512:

| Archivo | Bytes | En tar |
|---|---|---|
| `cefr_sessions` | 15211 | 512 + 15360 = **15872** |
| `cefr_settings` | 211 | 1024 |
| `cefr_prompt_store` | 327 | 1024 |
| `sherpa_speaker_ids` | 129 | 1024 |
| `ui_language_prefs` | 110 | 1024 |
| | | **19968** — lo que reportó `bmgr` |

**Y la prueba positiva, que vale más que el cuadre:** los restos de
`firebase.auth` (7200 + 537 bytes) siguen en `shared_prefs` de antes de quitar
el login, **y no entraron**. No es ausencia de evidencia: es la lista de
inclusión dejando fuera un archivo que está ahí mismo y que una lista de
exclusiones mal escrita habría dejado pasar. (Son datos muertos y solo en el
teléfono de desarrollo: una instalación nueva desde Play no los crea.)

**Restauración.** Historial de vuelta; Coach Voice "Voz natural no descargada" —
el modelo de 96 MB no viajó; y el recordatorio quedó programado: `dumpsys alarm`
muestra el `RTC_WAKEUP` de `ReminderReceiver` para las 22:55, puesto al abrir la
app. El permiso de notificaciones **no** viajó al reinstalar en el mismo
teléfono y la app lo volvió a pedir, que es una de las dos salidas correctas.

### 5.8 Evaluar con audio en vez de texto

Hoy el examinador recibe la **transcripción**, no la voz. Eso arrastra dos
límites que no se arreglan con prompts:

- Los errores del reconocedor llegan mezclados con los del alumno. El prompt ya
  le pide a Gemini que no los penalice, pero eso es mitigar, no resolver.
- Y al revés: una palabra mal **pronunciada** que el motor transcribe fiel
  ("unnatural light", 7-dic) llega como error de vocabulario, y el evaluador no
  puede decirle al alumno que lo que falló fue la pronunciación.
- **La pronunciación no se puede medir.** Por eso se quitó del esquema: pedirle
  una nota a un modelo que solo ve texto le obligaba a inventarla.

Y un tercero, de la misma familia: **las muletillas tampoco se pueden contar.**
`fillerCount` estaba fijo en 0 y se le mandaba a Gemini como si fuera una
medición — le decíamos en cada evaluación que el alumno no había dicho ni un
"um". Ya se quitó del prompt y de la pantalla. Contarlas desde el texto no
serviría: el reconocedor de Google suele eliminar los "um" y "uh" antes de
entregar la transcripción, así que el texto siempre diría cero aunque el alumno
dudara todo el tiempo.

Gemini 2.5 Flash acepta audio. Mandarle la grabación resolvería los tres de una
vez: sin errores del reconocedor, con pronunciación medida de verdad, y con las
muletillas audibles donde sí están.

**Dato del 22-sep (texto del apartamento, 28 s, 47 palabras).** El motor no
solo pierde palabras: **las cambia**. "quiet" salió "choir"; "enormous" salió
"suspicious"; "a large window that provides" salió "Allure window depravise".
Más "My favorite place" y "light" perdidos: unos diez errores en 47 palabras.

Conviene separar los dos tipos, porque no tienen el mismo pronóstico:

| Tipo | Ejemplo | ¿Lo arregla el build del reconocedor? |
|---|---|---|
| **Mutación** | quiet → choir | **No.** Es calidad del motor |
| **Omisión** | "light" | Puede ser: el hueco del reinicio sí se ataca |

⚠️ **Esto NO decide la condición, y el dato no se puede leer solo.** El 21-sep
el mismo texto se leyó dos veces y esas tres expresiones salieron **bien las
dos veces**. La lectura mala fue con el teléfono conectado por cable. Son
condiciones que no controlamos, y una lectura no es una muestra.

> Ya costó una conclusión equivocada tratar un dato como si fuera muestra: el
> 21-sep dos evaluaciones salieron A2 y A1 con un texto claramente por encima,
> y se dio por hecho que la nota medía al reconocedor. La sesión A1 tenía el
> prompt cambiado y Coherence 1/5 — no era comparable. Quedaba un dato, y un
> dato no es evidencia.

**La condición se mide como quedó escrita:** después del build del reconocedor,
**tres lecturas, con el teléfono en la mano y sin ruido**, contando omisiones y
mutaciones (sin contar contracciones), y vale la peor. Umbral: ≤2 errores.

**Medición del 6-dic-2026, con el build del reconocedor ya instalado.** Las tres
lecturas y su desglose están en A.1. Resumen: 1, 4 y 7 errores; **vale la peor,
que son 7, y el umbral era 2**. Dos de las tres lecturas se partieron, así que
no es un caso raro.

⚠️ **Pero la condición no se cierra todavía, y no por duda sobre el número.** El
hueco que queda en la frontera es latencia del motor, no código nuestro, y
**todos los errores salvo uno caen en una frontera**. La sonda de sesión
segmentada es lo único que puede *eliminar* la frontera en vez de acortarla, y
A1 — una sola sesión, un solo error — muestra qué sale cuando no hay ninguna.

Orden acordado: **la sonda primero, en su propio build.** Si la sesión
segmentada funciona en el S24, se repiten las tres lecturas y el 5.8 se decide
con esos números. Si no funciona, el 5.8 entra en la versión 1 y se encarga.

**Medición con la sonda — 6-dic-2026.** La sesión segmentada funciona (A.1).
Las tres lecturas: **1, 3 y 0 errores**. Vale la peor, **3, y el umbral era 2**.

*Corrección del 7-dic:* el error de S1 era el "unnatural", y fue pronunciación
de profe Andy, no del motor (A.6, punto 2). Las lecturas quedan en **0, 3 y 0**;
la peor sigue siendo 3.

Al pie de la letra, el criterio dice que el 5.8 entra en la versión 1. Queda
escrito así para que no parezca que se ajustó el criterio al resultado.

**Decisión de profe Andy, 6-dic: no se encarga todavía.** Las razones:

- El criterio se escribió para medir el **daño de los reinicios**, y ese daño
  ahora es cero: cuatro bordes con la sonda, ninguno perdió texto.
- Lo que queda son tres mutaciones — quiet→choir, two→to, large→lot —, las
  tres en una sola lectura (S2); las otras dos salieron sin error del motor.
  Con tres pasadas esa dispersión es demasiada para fijar nada.
- Y lo que importa no es el conteo de palabras sino **la nota**. En S1 el
  evaluador descontó por puntuación, que no es del alumno, y cobró "unnatural"
  como error de vocabulario. (Ese cobro era legítimo —fue pronunciación de
  profe Andy, ver A.6—, pero el evaluador no tenía cómo saber de dónde venía.)
  Hasta que eso se arreglara (A.6) no se podía separar cuánto de una nota baja
  es el reconocedor y cuánto es un evaluador que lee habla como si fuera
  escritura.

**Orden:** arreglar el evaluador (A.6), volver a medir, y decidir el 5.8 con el
criterio aplicado a la nota. **A.6 quedó arreglado el 7-dic; falta volver a
medir con voz y decidir.** El 5.8 es caro — captura nueva, prompt a calibrar
desde cero, la voz del alumno saliendo del teléfono — y no se paga antes de
saber si hace falta.

**El texto de referencia**, tal como lo lee profe Andy. Va escrito aquí porque
tres lecturas contadas contra tres recuerdos distintos del original no son tres
lecturas comparables:

> I live in a comfortable apartment in a quiet neighborhood. It has three
> bedrooms, two bathrooms, a living room, a kitchen, and a small balcony. My
> favorite place is the living room because it is enormous and has a large
> window that provides plenty of natural light.

Son **47 palabras**, verificadas. No lleva ninguna contracción, así que la
regla de no contarlas solo aplicaría si el motor se inventa una.

**El costo es real:** `SpeechRecognizer` no entrega el audio, así que habría que
grabar en paralelo con `MediaRecorder`, manejar el archivo y subirlo.

⚠️ **Y antes de tocar una línea de código, hay que actualizar la sección de
privacidad de "Acerca de".** Hoy dice que lo que sale del teléfono es el *texto*
de la conversación. Con esto saldría **la voz del alumno**, que es un dato
personal de otra categoría. Son alumnos militares hablando de su día: el aviso
va primero, y el formulario de Seguridad de los datos de Play (5.5) tiene que
decir lo mismo.

### 5.5 Ficha de Play

- [ ] Política de privacidad (obligatoria). Debe decir que el texto de la
      conversación se envía a Google/Gemini. El texto de "About" te sirve de base.
- [ ] Formulario de Seguridad de los datos, coherente con lo anterior
- [ ] Ícono, capturas, descripción
- [ ] Clasificación de contenido

### 5.6 El recordatorio diario ✅ HECHO

No estaba en esta lista y resultó estar roto: no llegaba con el teléfono en
reposo.

**Causa:** `setRepeating` es inexacta desde API 19, y en Doze se aplazaba a la
siguiente ventana de mantenimiento. Con la pantalla encendida llegaba; dormido,
no. El `SCHEDULE_EXACT_ALARM` del manifest estaba declarado y no se usaba en
ninguna parte.

**Arreglado:**

- `setAndAllowWhileIdle`, un disparo a la vez, reprogramando el siguiente al
  recibir cada uno (`ReminderReceiver`). Sin alarmas exactas: para un
  recordatorio de práctica el margen de ~9 minutos sobra, y evita un permiso
  que en Android 14+ el alumno tendría que conceder a mano y que Play obliga a
  justificar
- `SCHEDULE_EXACT_ALARM` fuera del manifest
- `BootReceiver` nuevo: Android borra las alarmas al apagar, y sin esto el
  recordatorio quedaba muerto hasta que el alumno abriera la app — que es
  justo lo que el recordatorio venía a provocar
- La pantalla dice si el próximo recordatorio es **hoy** o **mañana**. Elegir el
  minuto en curso lo manda a mañana, y antes eso era invisible
- Tarjeta de aviso cuando el interruptor está encendido pero las notificaciones
  están bloqueadas, con botón directo a los ajustes de la app. Al conceder el
  permiso y volver, la alarma se programa: si no, la advertencia desaparecía sin
  arreglar nada
- Botón "Probar recordatorio ahora", solo en debug, por el mismo camino que la
  alarma real

**Probado:** dispara en reposo (22:55 → 23:00), el receptor reprograma, y tras
reiniciar el teléfono `BootReceiver` vuelve a registrarla a los 66 segundos.

---

## Anexo A — Decisiones tomadas (para no volver a discutirlas)

| Tema | Decisión | Razón |
|---|---|---|
| Acento de las voces | Todas americanas | VCTK no daba un británico convincente |
| Modelo | `libritts_r-medium`, 904 voces | Ya afinado y funcionando |
| Modelo británico | Descartado y borrado | No cumplía; ocupaba 94 MB |
| Dónde vive el modelo | Descarga desde tu GitHub Releases | Sacar 95 MB del APK |
| ElevenLabs | Descartado | Voces protegidas |
| Reinicio **ingenuo** del reconocedor | Descartado | Reiniciar y coser sin merge ni dedup perdía y duplicaba texto |
| Reinicio **con acumulación** | En uso en `SpeechCapture` (sesiones y AI Conversation) | Con merge por prefijo y dedup encima, sí funciona. Ver la nota de abajo |
| Licencia | **GPL v3, código público** | espeak-ng (GPL) va dentro de sherpa-onnx |
| `applicationId` | `com.cefrspeakingcoach.app` | Play rechaza `com.example` |
| Voz de James | `sid 92` en libritts_r (antes 8) | Afinada de oído, 20-sep-2026 |
| `tts-server` / ElevenLabs | Borrado del disco y de GitHub, llave revocada | Motor descartado; no dejar credenciales sueltas |
| Motor de reconocimiento | **Es el de Google**, no uno de Samsung: `com.google.android.tts` | Lo registra la sonda. Sigue a la versión de esa app, no al fabricante (ver la nota) |
| Sesión segmentada (`EXTRA_SEGMENTED_SESSION`) | Elimina la frontera de reinicio. Hoy solo en debug; pasa a camino real (A.1) | Cuatro bordes medidos, cero pérdidas, contra tres de tres con la capa B |
| `thinkingBudget` del evaluador | **512**, no 0 | Con 0 la banda MCER salía distinta para la misma entrada (A.6) |
| `temperature` del evaluador | 0 | Correcto para una rúbrica, pero **no** da reproducibilidad por sí sola: medido |
| Rúbrica del evaluador | Descriptores MCER parafraseados (Tabla 3); nivel = mediana inferior de los cuatro criterios | Sin descriptores, la banda dependía de la redacción del prompt (A.6) |
| Notas 1–5 | Salen de la banda: A1=1, A2=2, B1=3, B2=4, C1/C2=5 | Antes no estaban definidas y un B1 salía con 4/5 |
| Cómo se aplica la rúbrica | Al pie de la letra del MCER, aunque un texto parezca mejor | Decisión de profe Andy, 7-dic |
| Ícono | Burbuja con tres barras, índigo de marca | Hablar y subir de nivel; legible a 48 px (A.2) |

### Nota sobre el reconocimiento de voz — leer antes de tocarlo

Esta distinción se perdió una vez y costó una instrucción equivocada, así que
queda escrita.

Lo que se descartó fue **reiniciar el reconocedor y pegar los trozos, sin más**.
Así perdía texto: los motores de Android devuelven muchas veces la frase entera
acumulada en cada sesión en vez de solo lo nuevo, y otras veces devuelven un
final en blanco aunque las palabras sí hayan llegado por los parciales. Pegar a
ciegas duplicaba lo primero y perdía lo segundo.

Lo que corre hoy en `SpeechCapture` — el único reconocedor de la app, extraído
de `AIConversationScreen` — **sí reinicia**, y funciona porque encima lleva la
capa que a la versión ingenua le faltaba:

- `appendSegment` con merge por prefijo: si el segmento nuevo contiene al
  anterior como prefijo, lo reemplaza en vez de sumarlo
- `dedupKey` y `normalizeTranscript` contra repeticiones, no solo contra la
  inmediata anterior
- Rescate del final en blanco: si `onResults` llega vacío,
  `commitPendingPartial()` compromete lo que haya en `currentPartial` en lugar
  de tirarlo

⚠️⚠️ **El rescate del final vacío no es defensivo: es el camino principal.**
Medido el 6-dic-2026 en el S24, el final del motor llegó **vacío seis de seis
veces** en las tres lecturas. En este teléfono todo el texto entra por
`onPartialResults`, y lo comprometen `commitPendingPartial()` y la rama de final
vacío de `onResults`. Quien toque eso creyendo que cubre un caso de borde deja la
app sin transcripción — y no lo va a notar en una prueba corta donde el motor sí
entregue.

Con la sesión segmentada es distinto: el texto llega en los tramos de
`onSegmentResults`, y esos **sí vienen llenos** (en las tres lecturas, solo uno
vacío, al arrancar y antes de hablar). Pero el rescate se queda: es lo que
sostiene el camino de reinicio, que sigue siendo el respaldo.

Y por debajo de todo eso, independiente del reinicio, están las **ventanas de
silencio** del intent (`COMPLETE_SILENCE 4000`, `POSSIBLY_COMPLETE 2500`,
`MINIMUM_LENGTH 1500`), que por sí solas ya toleran pausas de unos cuatro
segundos dentro de una sola sesión de reconocimiento.

**Son capas separables**, y conviene no confundirlas al hablar de esto:

| Capa | Qué da | En el S24 (motor de Google) | ¿Reinicia? |
|---|---|---|---|
| Ventanas de silencio | pausas de hasta ~4 s *(lo que promete la API)* | **nada** | No |
| Reinicio con acumulación | pausas de cualquier duración | funciona, pero pierde texto en cada frontera | Sí |
| Sesión segmentada | pausas de cualquier duración **sin frontera** | **funciona**: cero pérdidas en cuatro bordes | No |

⚠️ **Medido en el S24 (6-dic-2026): la capa A no da los ~4 s.** En la lectura A3
el motor cerró la frase en la pausa de fin de frase después de "quiet
neighborhood", muy por debajo de un segundo, con `COMPLETE_SILENCE` puesto en
4000. El extra se ignora y **la capa B está haciendo todo el trabajo**.

⚠️ **Y no es el teléfono: es el motor.** La sonda registra qué servicio de
reconocimiento se usa, y en el S24 es
`com.google.android.tts/com.google.android.apps.speech.tts.googletts.service.GoogleTTSRecognitionService`
— Speech Services de Google, no un motor de Samsung. Hasta el 6-dic esta guía
decía "el S24 ignora las ventanas"; quien las ignora es Google. Importa por dos
cosas: el comportamiento sigue a la **versión de esa app**, que se actualiza
sola desde Play, no al fabricante; y **cualquier teléfono con el mismo servicio
se va a comportar igual**, sea Samsung o no.

Esto cierra una duda que quedó abierta en septiembre: el efecto se vio primero en
una prueba en silencio, donde no valía como evidencia porque nunca hubo habla.
En A3 sí la hubo.

Los extras se quedan puestos, porque otros fabricantes sí los respetan y los
~4 s de la tabla son lo que la API promete. Pero **ninguna decisión puede
apoyarse en ellos**, y con el motor de Google la capa B no es el plan B: es el
plan — mientras la sesión segmentada no pase a ser el camino por defecto (A.1).

## Anexo B — Datos que vas a necesitar

- **Repo del código:** `github.com/aiacos0195-co/cefr-speaking-coach` (público, GPL v3)
- **Repo de las voces:** `github.com/aiacos0195-co/voices-v1`, tag `models-v1`
- **Archivo del modelo:** `en_us_libritts_r.zip` (81,8 MB)
- **Proyecto Firebase:** `cefr-speaking-coach`
- **Paquete:** `com.cefrspeakingcoach.app`
- **Reempaquetar un modelo:** `python tools\repack_model.py <archivo.tar.bz2> <salida.zip>`
- **Defaults de voz:** `SherpaVoiceCatalog.kt` → `DEFAULT_SPEAKER_IDS`
- **Motor de reconocimiento del S24:** `com.google.android.tts/…GoogleTTSRecognitionService` (Speech Services de Google). La traza lo escribe en su primera línea
- **Traza del reconocedor:** Logcat, filtro `SpeechCapture`. Solo en debug
- **Sonda de sesión segmentada:** `SEGMENTED_PROBE` en el `companion` de `SpeechCapture.kt`. Exige además `BuildConfig.DEBUG`
- **Campo de calibración del evaluador:** Practice Session, debajo de Evaluate, solo en debug. No guarda en el historial (A.6)
- **Texto de referencia** para medir el reconocedor: en el 5.8, 47 palabras
- **Textos de calibración del evaluador** (A.6), tal cual se pegan, sin puntuación:
  - T1, 20 s: `I live in house house is big I have two bedroom and one kitchen I like my house because is nice and my family is there`
  - T3, 62 s: `I live in a comfortable apartment in a quiet neighborhood it has three bedrooms two bathrooms a living room a kitchen and a small balcony my favorite place is the living room because it is enormous and has a large window that provides plenty of natural light I also enjoy cooking so the kitchen matters to me it is modern and well equipped and I need a corner where I can study or work in the afternoons my neighbors are friendly and the building has a small garden where children play on weekends in the mornings I usually drink coffee on the balcony and read for a while before I start working`
  - T2 era la transcripción de S1 (27 s) y **no quedó guardada**. La próxima vez que se use un texto de calibración, copiarlo aquí
  - Al teclearlo en el teléfono, el teclado cambia "neighbours" por "neighbour's". Por eso T3 dice "neighbors"; revisar el campo antes de evaluar

## Anexo C — Si algo falla

| Síntoma | Causa probable |
|---|---|
| El coach no responde en AI Conversation | Token de depuración de App Check. **Cambia cada vez que desinstalas la app o borras sus datos** — hay que registrar el nuevo en Firebase → App Check → Administrar tokens de depuración |
| "AI evaluation failed: Gemini Developer API is overloaded" | **Un 503 de Google, transitorio**, no un fallo nuestro. Esperar unos segundos y reintentar. El manejo de errores lo muestra bien y no se cuelga. *Pendiente:* el mensaje sale en inglés y con el texto crudo de Google |
| La misma transcripción da una banda MCER distinta cada vez | `thinkingBudget` del evaluador en 0. Tiene que estar en 512 (A.6). **Bajar la temperatura no lo arregla** — medido |
| El evaluador pide puntuación, o dice que el alumno habló "smooth" o a ritmo "even" | Arreglado en el prompt (A.6, puntos 2 y 3). Si vuelve, revisar que el bloque "BEFORE YOU ANSWER" siga al final y que `strengths` siga diciendo de qué sí hablar |
| El evaluador cobra una palabra que el motor oyó mal | Sin audio no se distingue de una mal pronunciada (A.6, punto 2). El prompt no lo puede arreglar: es el 5.8 |
| `grep` "no se reconoce como cmdlet" al leer logs | PowerShell corta la tubería antes de `adb`. Va todo dentro de comillas: `adb shell "dumpsys alarm \| grep ..."` |
| El APK instalado no tiene el cambio | **Run de Studio no escribe en `app/build/outputs/apk/debug/`.** Generar con Build → Build APK(s) y mirar la fecha del archivo |
| `PFTBT: Transport rejected backup ... skipping`, con `status: 0` | **Causa no informada por el transporte.** Google rechaza ~90 ms después del intento, sin una sola línea de progreso. Probable límite de frecuencia tras dos copias forzadas la noche anterior. Qué hacer: **medir con el transporte local**, no con el de Google |
| Los resultados de `bmgr` no cuadran con el transporte que creías tener | **El teléfono vuelve solo al transporte de Google.** Al devolverlo a mano, `bmgr` contestó "formerly com.google.android.gms/.backup.BackupTransportService": ya había vuelto por su cuenta. Correr `bmgr list transports` **justo antes de cada `backupnow`**, no solo al principio |
| El botón Descargar sale gris | `MODELS_BASE_URL` sin configurar |
| "Falló la descarga: HTTP 404" | El repo de voces se volvió privado, o cambió el tag |
| Voz del sistema en vez de neuronal | El modelo no está instalado; míralo en Coach voice |
| Un coach no usa el sid nuevo del catálogo | Tiene una elección guardada; los defaults solo aplican si el usuario nunca tocó esa voz |
| *(histórico)* "No matching client found for package name" | `google-services.json` viejo — resuelto en el paso 2 |
| *(histórico)* "Redeclaration: MainActivity" | Carpeta `com\example\` sin borrar — resuelto en el paso 1 |
