# Eco — "Ahora" screen redesign

> **Nota de vigencia (2026-12-10):** la guía 2:1 del visor se retiró; la cámara
> analiza solo el recorte visible de la banda. La voz es Moonshine Base ES con
> sherpa-onnx, no Vosk. El LLM generativo ya no existe en la app. El resto del
> documento describe el sistema visual y sigue siendo la referencia de diseño.

**Status:** design spec, implementation-ready
**Owner:** design
**Target:** Infinix Note 40 Pro (1080×2400, Android 14, arm64) and AVD `eco` at 420 dpi
**Canvas:** portrait only, 411 × 914 dp, edge-to-edge, insets respected
**Stack:** Kotlin + Jetpack Compose + Material 3 only. No new UI libraries, no Lottie, no Rive, no web views.
**Product:** offline, accessibility-first assistant for a low-vision user. Camera reads Colombian banknotes (ONNX, no OCR), Vosk listens in Spanish, Android TTS speaks, local LFM2.5-1.2B answers conversationally; money, time, counting, change and reminders are deterministic.

---

## 0. How to read this

This document replaces the visual system of `NowScreen.kt` end to end. It is written to be pasted into code: tokens are final, dp values are final, motion is named, Spanish copy is exact.

Three things changed in the codebase while this spec was written, and the design depends on them:

| Contract already present | Where | Design dependence |
|---|---|---|
| `UiState.messages: List<MessageUi>` with roles `PERSON/ECO/VISION/SYSTEM` | `contract/EcoUi.kt` | the conversation timeline |
| `EcoActions.onTalkStart()` / `onTalkStop()` | `contract/EcoUi.kt` | hold-to-talk |
| `VisionUi.frameWidth/frameHeight`, `AsrState.level` | `contract/EcoUi.kt`, `SpeechContracts.kt` | box mapping, live waveform |

Three producers are still missing and are requested in §12: the ViewModel does not append to `messages` yet, `AsrState.level` is never written, and `VisionUi.frameWidth/frameHeight` are not filled. The UI must render correctly with all three absent (§6.3 "timeline builder", §6.6 "level fallback", §6.2.2 "mapping fallback"), so the design lane and the VM/ML lanes can land independently.

Non-goals: the Advanced screen contents, the counting engine, the LLM prompt, ASR/TTS quality. Only the Advanced **entry point** and its visual consistency are specified here (§6.11).

---

## 1. Direction — "Intaglio"

**Concept.** Eco is a pocket instrument for money and sound, printed like a banknote. The screen is a single engraved plate: a viewfinder at the top, the record of what was heard and seen in the middle, and a struck seal at the bottom that listens while it is held. There are no cards floating on a page; there is ink on paper, a hairline, and one warm seal. The user's words are set in warm ink; Eco's words sit directly on the paper behind a thin engraved rule; what the sensor sees enters as a mint record with a confidence bar. Money is the only thing allowed to be loud: figures are serif, tabular and larger than the prose around them. Everything else — chrome, labels, telemetry — is small, quiet and precise.

**References, concretely:** intaglio and guilloche printing (the engine-turned rosettes, the registration frame, the raised ink of the denomination numeral); Colombian banknotes, especially the ochre of the 20.000 note that the app already used as its accent; measurement instruments (VU meter, caliper, oscilloscope trace, monospaced readouts); a wax seal or a struck coin for the talk control.

**Explicitly avoided:** purple/blue "AI" gradients; a full-screen orb; glassmorphism, frosted cards, blurred blobs; random neon; chat avatars and speech bubbles on both sides; the "giant number in a giant card" pattern; emoji; Material's default icons; anything that looks like a chatbot demo.

**The 2025–2026 correction this design joins.** ChatGPT moved Voice out of the standalone orb screen and into the chat (Nov 2025); Gemini Live condensed its waveform into a small pill and gave the space to the response. Both moved in the same direction: **the conversation is the interface, the audio widget is a compact instrument, and the transcript is the proof that you were heard.** Eco takes that principle and adds the thing neither product has: a sensor readout that is part of the same visual grammar.

---

## 2. Principles extracted from research

| Source pattern | What we take | What we reject |
|---|---|---|
| ChatGPT Voice (2024 orb → 2025 in-chat) | voice lives with the transcript; live text while speaking; the mic is a control, not a screen | the orb as the whole interface |
| Gemini Live / "Neural Expressive" | one compact state indicator; the answer gets the space; a state machine, not booleans | waveform-as-decoration |
| Amplitude-driven indicators | the listening ring is a truthful level meter when a level exists | a fake VU meter driven by nothing |
| Push-to-talk (walkie-talkie, WhatsApp voice notes) | hold = microphone on exactly while held; release sends; slide away cancels; toggle exists as an accessibility fallback | tap-to-toggle as the only mode |
| Voice-input guidance (2025) | listening state must be unmistakable even when the eye moves to the transcript; elapsed time; explicit stop | hidden recording state |
| Low-vision UI | one primary action, large targets, strong contrast, no reliance on color alone, text that scales without clipping | "bigger everything" as a substitute for hierarchy |

The discipline that follows: **one authored motion moment** (the listening seal, §7.1), and everything else is a quiet 120–220 ms fade or a state change.

---

## 3. Color

### 3.1 Rules

1. **Paper and ink first.** The dark theme is the canonical one. Background is near-black with a faint green-ink bias, never blue-purple.
2. **Amber is money and voice.** It marks the primary action, the state "listening/speaking", and amounts that were *said*. Nothing else.
3. **Mint is the sensor.** It marks only vision: detection boxes, vision rows, sensor confidence. Nothing else.
4. **Danger is a broken instrument**, not a red banner: a single desaturated coral, used for text and a 3/4 ring, never a filled red card.
5. **No color is the only signal.** Every state also has a word, a glyph, or a shape.
6. **Hairlines, not shadows.** Depth comes from 1 dp lines and 3–8 % tints. No elevation shadows except the bottom sheet scrim.

### 3.2 Dark palette (canonical)

| Token | Hex | Role |
|---|---|---|
| `eco.ink.1000` | `#070907` | app background (paper black) |
| `eco.ink.900` | `#0E110F` | dock, sheets, camera readout |
| `eco.ink.800` | `#151A17` | raised surfaces, input fields, switch tracks |
| `eco.ink.700` | `#1E2420` | pressed fills, highest surface |
| `eco.hairline` | `#232A25` | decorative dividers (never the only boundary) |
| `eco.border` | `#49524A` | interactive boundaries, icons off-state, outline |
| `eco.paper` | `#F3F1E7` | primary text, amounts, glyphs |
| `eco.paper.dim` | `#BDBBAE` | secondary text |
| `eco.paper.mute` | `#8F8D80` | tertiary text, timestamps, hints |
| `eco.amber` | `#F5B544` | primary action, listening, spoken money |
| `eco.amber.deep` | `#B07E2A` | pressed amber, inactive amber |
| `eco.onAmber` | `#1A1205` | text/glyph on the amber seal |
| `eco.mint` | `#63DDBC` | vision: boxes, sensor money, confidence |
| `eco.mint.surface` | `#0F1916` | vision row background |
| `eco.danger` | `#FF8F80` | errors, broken state |
| `eco.danger.surface` | `#1E1714` | error row background |
| `eco.person` | `#1E1C13` | the person's message fill (amber 7 % over ink) |
| `eco.person.border` | `#3A2E17` | person bubble hairline |
| `eco.scrim` | `#000000` @ 55 % | sheet scrim |
| `eco.chip.scrim` | `#070907` @ 92 % | label chips over the camera |

Derived appearance rules:
- The background is a vertical gradient `#0B0E0C → #070907` over the lower 60 %, plus guilloche and grain (§6.10).
- Detection box: `mint` at 100 % stroke, plus a 6 dp `mint` at 10 % outer glow (no blur).
- Detection label chip: `chip.scrim` fill, 1 dp `mint` at 45 % border, `paper` amount, `mint` confidence.
- Candidate box: `mint` at 45 %, 1.5 dp, no glow, label chip without mint amount.

Material 3 mapping (paste into `Theme.kt`; components inherit the right containers automatically):

```kotlin
private val EcoDark = darkColorScheme(
    primary = EcoAmber,            onPrimary = EcoOnAmber,
    primaryContainer = Color(0xFF3A2A0C), onPrimaryContainer = Color(0xFFFFE2A8),
    secondary = EcoMint,           onSecondary = Color(0xFF04231B),
    secondaryContainer = Color(0xFF10332A), onSecondaryContainer = Color(0xFFC9F7E9),
    tertiary = Color(0xFFCFC9B4),  onTertiary = Color(0xFF1A1B12),
    background = EcoInk1000,       onBackground = EcoPaper,
    surface = EcoInk900,           onSurface = EcoPaper,
    surfaceVariant = EcoInk800,    onSurfaceVariant = EcoPaperDim,
    surfaceContainerLowest = Color(0xFF050706),
    surfaceContainerLow = EcoInk900,
    surfaceContainer = Color(0xFF121714),
    surfaceContainerHigh = EcoInk800,
    surfaceContainerHighest = EcoInk700,
    outline = EcoBorder,           outlineVariant = EcoHairline,
    error = EcoDanger,             onError = Color(0xFF3B0A05),
    errorContainer = EcoDangerSurface, onErrorContainer = Color(0xFFFFDAD4),
    inverseSurface = EcoPaper,     inverseOnSurface = Color(0xFF11130F),
    inversePrimary = EcoAmberDeep, scrim = Color.Black,
)
```
The light scheme mirrors the same roles with the §3.3 values (`primary = #8A5A00`, `secondary = #006B5D`, `surfaceVariant = #EFEBDE`, `outline = #7E7C6C`, …).

### 3.3 Light palette (secondary, must not be broken)

| Token | Hex | Role |
|---|---|---|
| `eco.ink.1000` | `#F5F2E7` | background (bond paper) |
| `eco.ink.900` | `#FFFFFF` | dock, sheets |
| `eco.ink.800` | `#EFEBDE` | raised surfaces, fields |
| `eco.ink.700` | `#E4E0D1` | pressed fills |
| `eco.hairline` | `#D9D4C4` | dividers |
| `eco.border` | `#7E7C6C` | interactive boundaries |
| `eco.paper` | `#15160F` | primary text (ink) |
| `eco.paper.dim` | `#45463C` | secondary text |
| `eco.paper.mute` | `#5B5D4F` | tertiary text |
| `eco.amber` | `#8A5A00` | primary action, spoken money |
| `eco.onAmber` | `#FFFFFF` | glyph on the amber seal |
| `eco.mint` | `#006B5D` | vision |
| `eco.mint.surface` | `#E2F0E9` | vision row |
| `eco.danger` | `#A4161A` | errors |
| `eco.person` | `#F0E7D2` | person bubble |
| `eco.person.border` | `#D8C79E` | person hairline |

### 3.4 Contrast verification (WCAG 2.2, computed)

Body and small text must clear 4.5:1; non-text UI 3:1. All actual pairs:

| Pair | Ratio | Verdict |
|---|---|---|
| `paper` on `ink.1000` | **17.6:1** | AAA |
| `paper` on `ink.900` | **16.8:1** | AAA |
| `paper` on `ink.800` | **15.6:1** | AAA |
| `paper.dim` on `ink.1000` | **10.35:1** | AAA |
| `paper.dim` on `ink.800` | **9.13:1** | AAA |
| `paper.mute` on `ink.1000` | **5.98:1** | AA |
| `paper.mute` on `ink.900` | **5.69:1** | AA |
| `paper.mute` on `ink.800` | **5.28:1** | AA |
| `amber` on `ink.1000` | **11.01:1** | AAA |
| `amber` on `ink.900` | **10.47:1** | AAA |
| `onAmber` on `amber` | **10.22:1** | AAA |
| `mint` on `ink.1000` | **11.99:1** | AAA |
| `mint` on `mint.surface` | **10.76:1** | AAA |
| `danger` on `ink.1000` | **9.03:1** | AAA |
| `danger` on `danger.surface` | **7.99:1** | AAA |
| `paper` on `person` | **15.07:1** | AAA |
| `paper.dim` on `person` | **8.84:1** | AAA |
| `paper` on `chip.scrim` (worst case: mid-gray frame) | **16.3:1** | AAA |
| `mint` on `chip.scrim` (worst case) | **11.7:1** | AAA |
| `border` on `ink.1000` | **3.43:1** | non-text AA |
| `border` on `ink.800` | **3.03:1** | non-text AA |
| `hairline` on `ink.1000` | 1.50:1 | decorative only |
| Light: `paper` on `ink.1000` | **16.24:1** | AAA |
| Light: `paper.dim` on `ink.1000` | **8.54:1** | AAA |
| Light: `paper.mute` on `ink.1000` | **6.00:1** | AA |
| Light: `amber` on `ink.1000` | **5.29:1** | AA |
| Light: white on `amber` | **5.93:1** | AA |
| Light: `mint` on `ink.1000` | **5.75:1** | AA |
| Light: `danger` on `ink.1000` | **6.92:1** | AAA |

Notes:
- `hairline` never delimits a control. Control boundaries use `border` (3.4:1 dark / 3.8:1 light).
- The detection box over live video is a *graphical object*: 2 dp `mint` on a dark scrim, and the readout repeats the value in text. Never only the box.
- Disabled glyphs drop to 45 % (`paper` @ 45 % on `ink.900` = 4.14:1) — still legible, visibly inactive, and above the 3:1 non-text floor.

---

## 4. Typography

### 4.1 Families (no new font files)

| Family | Value | Why | Risk |
|---|---|---|---|
| Display / numerals | `FontFamily.Serif` (Android 14 resolves to Noto Serif) | engraved currency figures, editorial authority without shipping a file | OEM substitution: Noto Serif is AOSP, present on the Infinix; verify with a golden screenshot |
| UI / body | `FontFamily.SansSerif` (Roboto) | maximum legibility in Spanish, full coverage, hinting tuned for Android | Roboto is the platform default; no risk |
| Machine readout | `FontFamily.Monospace` (Noto Sans Mono) | telemetry only (ms, latencies); the "instrument" voice | must never be used for prose |

Serif is used for: the wordmark, the empty-state title, money amounts, the count total. Sans for everything else. Mono only for `118 ms` style values and the call timer.

Tabular figures: every amount style sets `fontFeatureSettings = "tnum"`.

### 4.2 Scale (values before `textScale` and system font scale)

This replaces `52/60` display and `22/31` body. The largest style on the main screen is 34 sp, and it is a **number**, not prose.

| M3 slot | Use | Size / line height (sp) | Weight | Tracking | Family |
|---|---|---|---|---|---|
| `displayLarge` | count total only | 34 / 40 | 600 | −0.5 | Serif tnum |
| `displayMedium` | reserved (empty screen) | 30 / 36 | 600 | −0.4 | Serif |
| `displaySmall` | empty-state title | 24 / 30 | 600 | −0.3 | Serif |
| `headlineLarge` | unused | 24 / 30 | 600 | −0.2 | Sans |
| `headlineMedium` | sheet titles | 20 / 26 | 600 | −0.1 | Sans |
| `headlineSmall` | unused | 18 / 24 | 600 | 0 | Sans |
| `titleLarge` | section title (Advanced) | 17 / 22 | 600 | 0 | Sans |
| `titleMedium` | row titles, readout amount | 15 / 20 | 600 | 0.1 | Sans |
| `titleSmall` | chip titles | 14 / 18 | 600 | 0.1 | Sans |
| `bodyLarge` | **Eco message**, main prose | **16 / 23** | 400 | 0.15 | Sans |
| `bodyMedium` | person message, vision line | **15 / 21** | 400 | 0.1 | Sans |
| `bodySmall` | hints, captions | 13 / 18 | 400 | 0.2 | Sans |
| `labelLarge` | buttons | 14 / 18 | 600 | 0.3 | Sans |
| `labelMedium` | pills, chips | 12 / 16 | 600 | 0.4 | Sans |
| `labelSmall` | micro labels, timestamps | 11 / 14 | 600 | 0.8 (uppercase only for `LOCAL`) | Sans |

Extra styles not in M3 (define as `EcoType.*`):

| Style | Size / lh | Weight | Family | Use |
|---|---|---|---|---|
| `EcoType.amountInline` | 16 / 22 | 600 | Serif tnum | `$ 20.000` inside Eco messages (amber) |
| `EcoType.amountVision` | 16 / 20 | 600 | Serif tnum | vision row amount (mint) |
| `EcoType.amountReadout` | 15 / 20 | 600 | Serif tnum | camera readout (mint) |
| `EcoType.countTotal` | 34 / 40 | 600 | Serif tnum | count rail |
| `EcoType.mono` | 11 / 14 | 500 | Mono | `118 ms` telemetry |

### 4.3 Scaling behaviour

- All text uses `sp`. The app's own `textScale` (1.0 / 1.15 / 1.3) multiplies the base sizes in `Theme.kt`, exactly like today, but **no style may exceed 34 sp base**.
- `effectiveScale = settings.textScale × system fontScale`. The layout must hold at any `effectiveScale` up to **2.6** without clipping (test at 1.3 × 2.0 = 2.6 in the emulator's "largest" setting; text gets huge, the conversation scrolls, nothing is cut).
- Rules to make that true: only the conversation scrolls; the header, camera band and dock are `heightIn(min=…)` and may grow; every ellipsized line has its full information repeated elsewhere; the dock's hint line disappears before the status does.
- Within a message, the amount is not a separate composable — parse it (§6.3) and style the span. Long text wraps; never `softWrap = false`.

### 4.4 Typography implementation

```kotlin
private fun ecoTypography(scale: Float): Typography {
    val s = scale.coerceIn(0.85f, 1.5f)
    fun t(size: Int, lh: Float, weight: FontWeight, track: Float, family: FontFamily) =
        TextStyle(
            fontSize = (size * s).sp,
            lineHeight = (lh * s).sp,
            fontWeight = weight,
            letterSpacing = track.sp,
            fontFamily = family,
            fontFeatureSettings = if (family == FontFamily.Serif) "tnum" else null,
        )
    return Typography(
        displayLarge  = t(34, 40f, FontWeight.SemiBold, -0.5f, FontFamily.Serif),
        displayMedium = t(30, 36f, FontWeight.SemiBold, -0.4f, FontFamily.Serif),
        displaySmall  = t(24, 30f, FontWeight.SemiBold, -0.3f, FontFamily.Serif),
        headlineLarge = t(24, 30f, FontWeight.SemiBold, -0.2f, FontFamily.SansSerif),
        headlineMedium= t(20, 26f, FontWeight.SemiBold, -0.1f, FontFamily.SansSerif),
        headlineSmall = t(18, 24f, FontWeight.SemiBold,  0f,   FontFamily.SansSerif),
        titleLarge    = t(17, 22f, FontWeight.SemiBold,  0f,   FontFamily.SansSerif),
        titleMedium   = t(15, 20f, FontWeight.SemiBold,  0.1f, FontFamily.SansSerif),
        titleSmall    = t(14, 18f, FontWeight.SemiBold,  0.1f, FontFamily.SansSerif),
        bodyLarge     = t(16, 23f, FontWeight.Normal,    0.15f,FontFamily.SansSerif),
        bodyMedium    = t(15, 21f, FontWeight.Normal,    0.1f, FontFamily.SansSerif),
        bodySmall     = t(13, 18f, FontWeight.Normal,    0.2f, FontFamily.SansSerif),
        labelLarge    = t(14, 18f, FontWeight.SemiBold,  0.3f, FontFamily.SansSerif),
        labelMedium   = t(12, 16f, FontWeight.SemiBold,  0.4f, FontFamily.SansSerif),
        labelSmall    = t(11, 14f, FontWeight.SemiBold,  0.8f, FontFamily.SansSerif),
    )
}
```

No `letterSpacing` in `em`: Android's `sp` tracking behaves predictably and survives font scale.

---

## 5. Layout

### 5.1 The grid

`411 × 914 dp`, edge-to-edge. System insets: status 24 dp, navigation 24 dp (gesture) / 48 dp (3-button). Everything below is measured **inside** `statusBars` on top and `navigationBars` at the bottom. The root is `Column(Modifier.fillMaxSize().statusBarsPadding())`; the dock adds `navigationBarsPadding()`; `imePadding()` is applied only inside the composer sheet, never to the root (the main screen never shrinks under a keyboard). Portrait is already locked in the manifest.

| Band | Height (dp) | Notes |
|---|---|---|
| status bar inset | 24 | transparent, light icons |
| Header | 56 min (grows) | wordmark + status pill + camera |
| gap | 8 | |
| Camera band | 216 (preview 168 + readout 48) | 64 when off, 336 when expanded |
| Conversation | **414** = remaining `weight(1f)` | the only scrollable region |
| Dock | 172 (1 hairline + 4 + 48 strip + 116 orb row + 3) | + nav inset |
| nav bar inset | 24 | |
| **total** | **914** | |

Recompute: `24 + 56 + 8 + 216 + 414 + 172 + 24 = 914`. ✓

Nothing above scrolls. The conversation is a `LazyColumn` with `weight(1f)`. When the camera expands (+120), the count rail appears (+108) or text grows, the conversation shrinks — it never pushes the dock off screen.

### 5.2 Wireframe — idle, camera on, empty conversation

```
 ┌───────────────────────────────────────────────┐ 411
 │ status bar                                    │ 24
 ├───────────────────────────────────────────────┤
 │ Eco                ● Listo            (cam)    │ 56
 │ LOCAL                                         │
 ├───────────────────────────────────────────────┤
 │ ┌───────────────────────────────────────────┐ │ 8 gap
 │ │                                           │ │
 │ │        ┌ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ┐           │ │ 168 preview
 │ │        │   guía 2:1 (billete) │           │ │ (379 × 168)
 │ │        └ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ┘           │ │
 │ ├───────────────────────────────────────────┤ │
 │ │ ● Apunta al billete   118 ms   [☀] [⌄]    │ │ 48 readout
 │ └───────────────────────────────────────────┘ │
 │                                               │
 │              Dime qué necesitas.              │
 │   Puedo leer billetes, hacer cuentas          │ 414
 │           y recordarte cosas.                 │ conversation
 │                                               │
 │   [ 20.000 ] [ 10.000 ] [ Dos billetes ]      │
 │           Mantén el botón y habla.            │
 │                                               │
 ├───────────────────────────────────────────────┤
 │ Mantén presionado y habla      [✋ Manos libres]│ 48 strip
 │                                               │
 │      ⌨   ⋯        ( ◉ )        ↻   ■         │ 116 orb row
 │                                               │
 ├───────────────────────────────────────────────┤
 │ nav bar                                       │ 24
 └───────────────────────────────────────────────┘
```
(The orb row is 116 dp: 88 dp seal, 116 dp halo, 96 dp touch box; side controls 48 dp touch, vertically centred.)

### 5.3 Wireframe — holding, partial transcript, camera detecting

```
 ┌───────────────────────────────────────────────┐
 │ Eco                ◉ Escuchando       (cam)    │
 │ LOCAL                                         │
 ├───────────────────────────────────────────────┤
 │ ┌───────────────────────────────────────────┐ │
 │ │  ╭──────────╮                             │ │
 │ │  │ $20.000  │  ← caja + chip              │ │
 │ │  ╰──────────╯                             │ │
 │ ├───────────────────────────────────────────┤ │
 │ │ ● $ 20.000  96 %   Detectado   118 ms [☀][⌄]│ │
 │ └───────────────────────────────────────────┘ │
 │                                               │
 │  ┌──────────────────────────────┐             │
 │  │ ¿cuánto es veinte mil por    │ ← persona   │
 │  │ tres?                        │             │
 │  └──────────────────────────────┘             │
 │  ┃ Son sesenta mil pesos.                     │ ← Eco
 │                                               │
 ├───────────────────────────────────────────────┤
 │ ¿cuánto es veinte mil por tres?     0:03 [✋]  │ 48 strip
 │                                               │
 │      ⌨   ⋯        ( ◉ )        ↻   ■         │ 116
 │         ↑ anillo ondulado por el nivel        │
 └───────────────────────────────────────────────┘
```

### 5.4 Wireframe — thinking / speaking / error

```
 THINKING                         SPEAKING                        ERROR
 ┌───────────────────────┐        ┌───────────────────────┐       ┌───────────────────────┐
 │ ● Pensando            │        │ ● Hablando            │       │ ● Error               │
 │                       │        │                       │       │                       │
 │ ┃ Son sesenta mil…    │        │ ┃ Son sesenta mil…    │       │ ┃ No pude escuchar.    │
 │                       │        │                       │       │                       │
 │      ( ◉· )           │        │      (( ◉ ))          │       │      ( ◉̸ )            │
 │   órbita de un punto  │        │  3 anillos saliendo   │       │  anillo roto, coral   │
 │                       │        │                       │       │                       │
 │ "Pensando…"        [✋]│        │ "Hablando"         [✋]│       │ "Intenta otra vez" [✋]│
 └───────────────────────┘        └───────────────────────┘       └───────────────────────┘
```

### 5.5 Wireframe — count mode (rail inside the conversation)

```
 ├───────────────────────────────────────────────┤
 │ ┌───────────────────────────────────────────┐ │
 │ │ CONTEO                       3 billetes   │ │ 108 count rail
 │ │ $ 50.000                                  │ │ (inside conversation)
 │ │ [ ＋ Agregar ] [ ↶ ] [ Σ ] [ ✓ Terminar ] │ │
 │ └───────────────────────────────────────────┘ │
 │  ┃ Llevas tres billetes: cincuenta mil pesos. │
 │                                               │
```

### 5.6 Wireframe — tools sheet and composer sheet

```
 ╭───────────────────────────────────────────────╮   scrim 55 %
 │                 ▁▁▁▁                          │   drag handle 32×4
 │ Herramientas                            (×)   │   20 sp
 │                                               │
 │ [▣] Probar una imagen                      ›  │   56 dp rows
 │     ├ 20.000                                  │   sample rows 48 dp
 │     ├ 10.000                                  │
 │     └ Dos billetes                            │
 │ [⌨] Escribir un comando                    ›  │
 │ [＋] Contar billetes                          │
 │                                               │
 │ Todo ocurre en este teléfono.                 │   12 sp tertiary
 ╰───────────────────────────────────────────────╯
```

```
 ╭───────────────────────────────────────────────╮
 │ Escribir                                      │
 │ ┌───────────────────────────────────────────┐ │
 │ │ Por ejemplo: ¿cuánto es 20.000 por 3?      │ │ 56 dp field
 │ └───────────────────────────────────────────┘ │
 │ [ ¿Qué día es hoy? ] [ Páguele con 50… ]      │   40 dp chips
 │ [ Enviar ]                                    │   48 dp
 │ Escribe o mantén el botón para dictar.        │
 ╰───────────────────────────────────────────────╯
   ↑ IME pushes this sheet up (imePadding)
```

### 5.7 Adaptation ladder (never clip)

Applied in this order as `effectiveScale` grows or the screen gets shorter:

| Step | Trigger | Change |
|---|---|---|
| 1 | `effectiveScale > 1.3` | hide the `118 ms` telemetry in the readout |
| 2 | `> 1.6` | hide the readout state word ("Detectado") and `LOCAL` under the wordmark |
| 3 | `> 1.8` | sample chips stack vertically; strip hint shortens to "Mantén y habla"; readout drops the confidence number (kept in the a11y summary) |
| 4 | available conversation `< 300 dp` | the expanded camera state is disabled (expand button hidden); the collapsed 216 dp band stays |
| 5 | always | the header, camera readout and dock grow by `heightIn`; only the conversation scrolls |

At **1.3 × 2.0** the screen is still complete: header ≈ 72, camera 232, dock ≈ 200, conversation ≈ 354.

---

## 6. Components

### 6.1 Header (56 dp, horizontal padding 16)

```
 [ Eco        ]   [ ● Listo ]                    [ (camera 48) ]
 [ LOCAL      ]
```

- **Wordmark block** (tag `now_title`): `Column`, 2 dp inner gap, min height 48.
  - `Eco` — `FontFamily.Serif`, 24 sp, w600, tracking −0.4 sp, `paper`. (Uses `displaySmall` size but is a brand mark, not a heading style.)
  - `LOCAL` — `labelSmall` 9 sp minimum, tracking 1.4, `paper.mute`. This is the offline promise, permanently visible and quiet. It carries no color: mint belongs to the sensor and amber to money, and neither is "the phone".
  - Behaviour: 5 taps within 2.5 s → `actions.onOpenAdvanced()`. Keep the existing `SystemClock` window logic verbatim, but read taps with `pointerInput { detectTapGestures(onTap = { … }) }` instead of `clickable`: a hidden door must not expose an `onClick` semantics action, otherwise a TalkBack double-tap on the wordmark counts as a tap and the door is reachable by accident. `semantics { heading(); contentDescription = "Eco. Todo ocurre en este teléfono." }` only. No visual feedback, no haptic.
- **Status pill** (tag `status_text` on its `Text`): height 28, radius 999, 1 dp border of the state color at 40 %, padding 10 h, 8 dp dot + 6 gap + 12 sp w600 label.
  - `READY` neutral: dot `paper.mute`, border `border`, text `paper.dim`, label "Listo".
  - `LISTENING`: dot `amber` (pulse 1.2 s, scale 1→1.35→1, alpha 1→0.5→1), border `amber` 55 %, text `amber`.
  - `THINKING`: dot `amber` 60 %, text `amber` 80 %.
  - `SPEAKING`: dot `amber`, text `amber`.
  - `COUNTING`: dot `amber`, text `amber`.
  - `ERROR`: dot `danger`, border `danger` 55 %, text `danger`.
  - Live region polite; content description "Estado: Escuchando".
- **Camera toggle** (tag `camera_toggle`): 48 dp box, 40 dp circle, 1 dp border `border`, glyph `camera` 22 dp `paper.dim`. When active: fill `amber` 12 %, border `amber` 70 %, glyph `amber`. `toggleable(value = state.cameraActive, role = Role.Switch)`, content description "Cámara", state description "Encendida / Apagada". Tapping requests permission if missing (existing VM behaviour).
- Spacer `weight(1f)` between the pill and the camera.

Why a word and not only a dot: status must be readable at a glance and survive high-contrast and large-text modes; a colored dot alone is a color-only signal and fails the rule in §3.1.

### 6.2 Camera band (216 dp; margin H 16; radius 14; clip)

Structure:

```
Box(radius 14, border 1dp border, clip) {
  Column {
    Box(weight 1f) {                 // preview, height 168 (animate 168↔288)
      AndroidView(PreviewView)       // FILL_CENTER, COMPATIBLE
      GuideFrame()                   // 2:1, 78 % width, centred, 1 dp paper 10 %
      VisionOverlay(detections)      // Canvas, decorative to a11y
      ExpandAffordance?              // no: controls live in the readout
    }
    CameraReadout(heightIn 48)       // ink.900, top hairline
  }
}
```

#### 6.2.1 Viewfinder and guide
- `PreviewView.ScaleType.FILL_CENTER`, `ImplementationMode.COMPATIBLE` (already used).
- Guide: a 2 : 1 rounded rect, width = 78 % of the band, height = width / 2, radius 8, 1 dp `paper` at 12 %, plus 14 dp corner ticks 1.5 dp `paper` at 20 %. It is the shape of a Colombian note and it teaches the aim. It is not a detection box.
- Off state: the band becomes a single 64 dp row (`ink.800`, 1 dp `border`, radius 14): glyph `camera-off` 22, text "Cámara apagada" 13 sp `paper.dim` + "Toca para ver billetes." 12 sp `paper.mute`, and a 48 dp "Activar" text button on the right. Whole row is clickable (`camera_toggle` semantics are on the header; this row has its own description "Activar cámara").
- Permission missing (and the user tapped): same 64 dp row, text "Permite la cámara para ver billetes." + "Permitir" button (`onRequestCamera`). Height animates 64 ↔ 216 over 260 ms.
- Model not ready: preview + a `chip.scrim` 24 dp chip, centred, "Visión no disponible" 12 sp `paper.dim`. No red.

#### 6.2.2 Detection boxes (the core visual)
- Source of truth: `state.vision.detections` (confirmed) and `.candidates` (unconfirmed). Boxes are `NormBox` in 0..1, origin top-left, **in the rotated analysis frame** (`VisionUi.frameWidth/frameHeight`).
- Mapping (exact, unit-testable):

```kotlin
/** FILL_CENTER mapping of a normalized box onto the overlay view. */
fun NormBox.toViewRect(view: Size, frameW: Int, frameH: Int): Rect {
    val fw = if (frameW > 0) frameW.toFloat() else 480f   // 3:4 portrait fallback
    val fh = if (frameH > 0) frameH.toFloat() else 640f
    val s = max(view.width / fw, view.height / fh)          // FILL_CENTER
    val dx = (view.width - fw * s) / 2f
    val dy = (view.height - fh * s) / 2f
    return Rect(left * fw * s + dx, top * fh * s + dy,
                right * fw * s + dx, bottom * fh * s + dy)
}
```
- Because the analyzer rotates the bitmap to the display orientation, the normalized coords are already in the preview's orientation; only the center-crop is missing. Do **not** add a rotation here. Verify with `PreviewView.getOutputTransform()` in a one-off instrumentation test if boxes look off; if they disagree, the analyzer rotation and the display rotation differ and the analysis output must be fixed, not the overlay.
- Confirmed box: 2 dp `mint` stroke, radius 6, plus a 6 dp outer stroke `mint` 10 %. Corner ticks optional — use the rounded rect only (less visual noise over a note).
- Candidate box: 1.5 dp `mint` 45 %, radius 6, no glow, no fill.
- Label chip: height 24, radius 6, fill `chip.scrim`, 1 dp `mint` 45 %, padding 8 h, placed 4 dp above the box top; if `top < 28 dp`, place it 4 dp inside the box. Content: `$ 20.000` 13 sp serif w600 tnum `paper` + 6 gap + `96 %` 10 sp mono `mint`. Candidate: `$ 10.000?` in `paper.dim`, `61 %` in `paper.mute`, border `mint` 25 %.
- Multiple boxes: draw confirmed first (largest area first), then candidates. Labels that would overlap are pushed down 22 dp, max 4 labels. Boxes are clipped by the band's rounded rect.
- Draw in a Canvas above the `AndroidView`. `Modifier.clearAndSetSemantics {}` on the Canvas: the accessible version is the band's description (see below), not 5 boxes.
- Pulse on new confirmation: box path trim 0→1 (320 ms), chip alpha 0→1 + 4 dp rise (160 ms), readout dot swells once (400 ms). One pulse per new box identity, not per frame.

#### 6.2.3 Readout strip (48 dp, `ink.900`, top hairline `hairline`)
```
[●]  $ 20.000   96 %   Detectado            118 ms   [☀]  [⌄]
 6   15sp serif  10sp   12sp mute            mono 48dp 48dp
```
- Left dot: 6 dp. `mint` when a confirmed detection exists (pulse on new), `border` otherwise.
- Amount: `EcoType.amountReadout`, `mint` when confirmed, `paper` when only candidates, `paper.mute` when empty.
- Confidence: `mono` 10 sp, `mint` at 80 %.
- State word: 12 sp `paper.dim`, dropped at step 2 of the ladder.
- Telemetry: `mono` 10 sp `paper.mute`, right-aligned before the buttons, dropped at step 1.
- Empty: "Apunta al billete" 13 sp `paper.mute`.
- Buttons: torch and expand, 48 dp touch, glyphs `paper.dim`, borderless; pressed fill `ink.700`. The expand chevron rotates 180° over 260 ms.
- The strip is the **accessible readout**: the whole band gets `contentDescription = "Cámara. " + summary`, where summary is "Veo un billete de veinte mil pesos, 96 por ciento" / "No veo billetes" / "Visión no disponible". Update it only when the set changes (not per frame) to avoid TalkBack spam.

#### 6.2.4 Expand
- Height animates 168 → 288 (preview) over 260 ms `FastOutSlowInEasing`; the timeline absorbs. When expanded, the guide scales with the view; boxes re-map automatically (`onSizeChanged`).
- Collapse automatically when a sheet opens or when the user starts holding to talk (the conversation needs the room).

### 6.3 Conversation timeline

The record, not a chat. 16 dp horizontal padding, 8 dp vertical, 10 dp between entries.

| Role | Geometry | Style |
|---|---|---|
| **Person** | right-aligned, max 296 dp, radius 18/18/6/18 (bottom-end 6), fill `person`, 1 dp `person.border` at 40 % | `bodyMedium` 15/21, `paper`, padding 12 h 9 v |
| **Eco** | left-aligned, max 334 dp, no fill, 2 dp amber rule drawn at x=0 with the text height, text inset 12 | `bodyLarge` 16/23, `paper`; while `SPEAKING` the rule goes to 100 % and gains a 1 dp glow |
| **Vision** | full width, min 64 dp, radius 12, fill `mint.surface`, 1 dp `mint` 22 % | see below |
| **System** | centred, single line | `labelMedium` 12 sp `paper.mute` |
| **Timestamp** | centred separator, only if gap > 5 min | `labelSmall` 11 sp `paper.mute` |

**Eco rule, not bubble.** Eco's words are the page; the person's words are a note handed to the instrument. This asymmetry is the identity of the screen and removes the "generic chat" look while staying instantly readable: alignment + fill + color all differ.

**Vision row:**
```
┌──────────────────────────────────────────────┐
│ $ 20.000                            96 %     │  16 sp serif mint tnum · 10 sp mono
│ ▬▬▬▬▬▬▬▬░░░░░░  Billete detectado           │  3 dp bar 56 dp · 12 sp paper.dim
└──────────────────────────────────────────────┘
```
- Amount = `formatPesos`. Confidence bar 56 × 3 dp, radius 2, track `#26302B`, fill `mint` proportional to confidence.
- Candidate: border `mint` 40 %, amount `paper.dim`, trailing `?`, second line "Sin confirmar · 61 %".
- Two notes in one message: the ViewModel appends one message per note; rows are stacked with 6 dp gap and the group gets one timestamp.

**Amount emphasis inside Eco text.** Parse `\$?\s?\d{1,3}(?:\.\d{3})+` and apply `EcoType.amountInline` + `amber` via `AnnotatedString`. If parsing fails, render plain. This is the only inline styling in the product — it makes "$ 60.000" the loudest thing in a sentence, which is exactly what a low-vision user needs.

**Timeline builder (required while the VM does not populate `messages`).**

```kotlin
internal fun buildTimeline(state: UiState): List<TimelineEntry> {
    val out = state.messages.map(TimelineEntry::from).toMutableList()
    // self-healing: the VM may set answer/transcript without appending a message
    if (state.transcript.isNotBlank() && out.lastPersonText() != state.transcript)
        out += TimelineEntry.person(state.transcript, at = now)
    if (state.answer.isNotBlank() && out.lastEcoText() != state.answer)
        out += TimelineEntry.eco(state.answer, at = now)
    // collapse accidental duplicates (same role + same text, adjacent)
    return out.dedupeAdjacent()
}
```
- Draft: while `status == LISTENING`, append a person entry with `draft = true` if the last person entry is not already equal to `transcript`. Render at 70 % alpha with a 2 dp amber caret after the last character. Remove on final (the real entry replaces it).
- Empty when `buildTimeline(state).isEmpty()`.

**Empty state** (inside the LazyColumn, centred by `verticalArrangement = Center`):
- Title "Dime qué necesitas." — `displaySmall` (24/30) serif `paper`.
- Body "Puedo leer billetes, hacer cuentas y recordarte cosas." — `bodyMedium` 15/21 `paper.dim`, max width 280 dp.
- Sample chips: three 48 dp outlined chips "20.000", "10.000", "Dos billetes" (tags `sample_20000`, `sample_10000`, `sample_two`), 1 dp `border`, `labelLarge`, 16 dp glyph `note`. Row at ≤1.8, Column above 1.8 (§5.7 step 3).
- Hint "Mantén el botón y habla." — `bodySmall` 13 sp `paper.mute`.
- The title carries `answer_text` **only when the timeline is empty** (see §8). When the timeline has an Eco entry, the tag lives on the last one.

**Auto-scroll.** Stick to bottom if the last visible index ≥ `itemCount - 2`. On new item: `animateScrollToItem(last)` 220 ms. If the user is scrolled up, show a 36 dp pill "Nuevo ↓" above the bottom edge of the conversation; tap → scroll to bottom. Never steal scroll from the user.

### 6.4 Talk dock (172 dp)

```
┌───────────────────────────────────────────────┐  hairline 1
│ Mantén presionado y habla       [✋ Manos libres]│  strip 48
│                                                │
│  [⌨] [⋯]          ( ◉ )          [↻] [■]      │  orb row 116
│   48  48           96 touch        48  48      │
└───────────────────────────────────────────────┘
```

**Context strip (48 dp).** One line, 13 sp, ellipsized. Priority:
1. error → `danger` text, e.g. "No pude escuchar. Intenta otra vez."
2. `LISTENING` → partial transcript at 15 sp `paper` (the live "did it hear me" line) + timer `0:04` mono 12 sp `paper.dim` at the right.
3. `THINKING` → "Pensando…" + 3-dot pulse; after 4 s replace it with "Esto puede tardar un poco." at 12 sp.
4. `SPEAKING` → "Hablando".
5. `statusDetail` if it is not "Listo" and not blank ("Preparando…", "Micrófono no disponible").
6. otherwise the hint "Mantén presionado y habla".

**Hands-free chip** (tag `hands_free_toggle`), right side of the strip, 48 dp touch:
- Off: 32 dp pill, no fill, 1 dp `border`, glyph `hand` 16 + "Manos libres" 12 sp `paper.dim`.
- On: fill `amber` 12 %, border `amber` 70 %, glyph + text `amber`, label "Manos libres · activo"; when listening, label collapses to the glyph only (space for the transcript).
- `toggleable(value = state.handsFree, role = Role.Switch)`, content description "Manos libres. Escucha continua sin tocar el botón", state description "Activado/Desactivado".
- Why in the strip and not a sheet: a mode that changes the microphone must be visible at all times. This also keeps the required tag in the initial composition.

**Orb row (116 dp).** A `Box(fillMaxWidth)`:
- Left cluster `Alignment.CenterStart` at 16 dp: keyboard (tag `composer_toggle`) and tools (tag `tools_toggle`), 48 dp each, 8 dp gap.
- Right cluster `CenterEnd`: repeat (tag `repeat_button`) and stop (tag `stop_button`), 48 dp each, 8 dp gap.
- Orb exactly centred by layout (a Box, not a Row, so cluster widths never shift it).
- Side glyphs 22 dp, `paper.dim`; disabled (no answer / not speaking) → `paper` 45 % and no ripple colour. No circles, no borders — the seal is the only filled object.

### 6.5 The seal (push-to-talk)

```
halo 116 ────────────────────────────
      ╭────────────────────────╮
      │   ╭──────────────╮     │      ring 3: guilloche hairline (static, 1 dp, amber 18 %)
      │   │  ╭────────╮  │     │      ring 2: state ring (1.5 dp, per state)
      │   │  │  ◉ 88 │  │     │      ring 1: inner hairline (1 dp, onAmber 18 %, inset 8)
      │   │  ╰────────╯  │     │      disc: amber, radial highlight top-left
      │   ╰──────────────╯     │      glyph: 24 dp mic, onAmber
      ╰────────────────────────╯
```

- **Disc**: 88 dp, `Brush.radialGradient` centred at (30 %, 24 %): `#FFD27A` → `amber` → `#D99A2E` at the edge. A 1 dp inner hairline `onAmber` 18 % at inset 8. No contact shadow: the seal is printed on the plate, not floating above it.
- **Glyph**: 24 dp, 1.8 dp stroke, `onAmber` — a bespoke microphone drawn in `EcoGlyphs`, not Material.
- **State ring** (radius 52, 1.5 dp):
  - Idle: `amber` 55 %, a perfect circle.
  - Listening: the amplitude contour (§7.1): radius modulated by `AsrState.level`, `amber` 90 % + a 6 dp `amber` 12 % underlay.
  - Thinking: `amber` 30 % full ring + one 3 dp bead orbiting + a 90° trailing arc.
  - Speaking: 3 rings expanding.
  - Error: a 270° arc with a 90° gap, `danger`.
- **Halo ring 3** (radius 56): static guilloche hairline, `amber` 18 %, plus 36 radial ticks 3 dp long at 8 % — the engraved rosette. Static, drawn once in `drawWithCache`.
- **States:**

| State | Disc | Glyph | Ring | Press behaviour |
|---|---|---|---|---|
| Idle | amber gradient, 100 % | mic | static | scale .97, 120 ms |
| Pressed (hold) | amber, 100 %, inner hairline expands 1 dp | mic → 5 VU bars (crossfade 120 ms) | contour | — |
| Listening (latched) | amber 100 % | VU bars | slow breathing (1.8 s) | tap stops + sends |
| Thinking | amber 70 % | 3-dot orbit | single bead | ignore press |
| Speaking | amber 70 % | 3 sound arcs | 3 expanding rings | press interrupts (barge-in): `onTalkStart` stops TTS |
| Error | amber 40 % + `danger` 18 % | broken mic (a 1 dp gap) | 270° arc `danger` | press retries |

- **Touch**: 96 dp `Box` around the disc, tag `talk_button`, `semantics { role = Button; contentDescription = "Hablar con Eco"; stateDescription = currentState }`. 116 dp halo is decorative (`clearAndSetSemantics {}`) and never intercepts.
- **Gesture**: hold = capture. Release = `onTalkStop()` (finalize). A tap shorter than 260 ms **latches**: capture continues, the strip says "Escuchando. Toca el botón para terminar.", and the next tap calls `onTalkStop()`. Slide up 80 dp = cancel (arm the hint at 28 dp). Auto-finalize at 60 s with a notice "Máximo 60 segundos".
- **Haptics**: `HapticFeedbackConstants.CONFIRM` on start; `CLOCK_TICK` when the cancel threshold arms; `REJECT` on cancel; none on release (silence is the "sent" cue).
- **Accessibility actions**: "Empezar a escuchar" (latch), "Terminar y enviar", "Cancelar la escucha". `onClick` toggles (start latch / finish) so a TalkBack double-tap works without holding.

**Why 88 dp and not 180.** It is the largest object in the dock, 11× the 8 dp grid, and reads as a seal rather than a button. It is 51 % smaller than the old 180 dp disc (≈ 92 dp of dock height returned) and, with the stacked cards removed, that is what makes the whole product fit on one screen.

### 6.6 Level fallback (until the ASR lane emits `level`)

`asrLevel = state.asrLevel ?: 0f`. When `asrLevel == 0f` for the whole listening session, breathe the contour by ±6 % around the 52 dp ring at 0.6 Hz, plus a 0.4 rad/s phase drift. This says "I am listening and alive" without pretending to be a meter. The moment a non-zero level arrives, blend to it over 200 ms. Document this in code as `// TODO(asr): replace synthetic breath with AsrState.level`.

**Noise gate (background voices).** The contour is driven by *voice*, not by the room: `L = ((raw − 0.08) / 0.92).coerceIn(0f, 1f)`, and the ring never animates below that floor. A noisy bus does not make the seal dance, and the user still sees "Escuchando" plus the timer. Noise suppression itself belongs to the audio pipeline; the design only promises that the ring reflects speech and that the strip never shows a false level. If the ASR lane later exposes a `noiseSuppressed` flag, add one 11 sp `Filtrando ruido` label to the right of the timer; no other UI change.

### 6.7 Count rail (108 dp, inside the conversation at the top)

- Appears when `state.count.counting`. Margin 16, radius 14, fill `person` (warm ink), 1 dp `amber` 35 %.
- Row 1: "CONTEO" `labelSmall` `paper.mute` + spacer + "3 billetes" 12 sp `paper.dim`.
- Row 2: `formatPesos(total)` — `displayLarge` 34/40 serif tnum `amber` (tag `count_total`), animated with `AnimatedContent` (crossfade + 4 dp slide, 240 ms).
- Row 3 (48 dp): four borderless buttons 48 dp: add (＋, primary, amber), undo (↶), total (Σ), finish (✓). Glyphs 20 dp.
- Reset lives in the tools sheet ("Reiniciar conteo") to keep the rail at four actions.
- The rail pushes the list down; it never overlays the conversation.

### 6.8 Tools sheet

`ModalBottomSheet`, `skipPartiallyExpanded = true`, container `ink.900`, 24 dp top radius, drag handle 32 × 4 `hairline`, scrim 55 %:

| Row (56 dp) | Action | Tag |
|---|---|---|
| Probar una imagen | expands 3 sample rows (48 dp each) | rows `sample_20000_sheet`, `sample_10000_sheet`, `sample_two_sheet` |
| Escribir un comando | closes this, opens composer | `composer_toggle_sheet` |
| Contar billetes / Terminar conteo | `onCountStart` / `onCountStop` | — |
| Reiniciar conteo (only while counting) | `onCountReset` | — |

Footer: "Todo ocurre en este teléfono." 12 sp `paper.mute`, + app version 11 sp 60 %.

No link to Advanced. The door stays the 5 taps.

### 6.9 Composer sheet

`ModalBottomSheet` with `windowInsets = WindowInsets(0)` and content `navigationBarsPadding().imePadding()`. Field `OutlinedTextField` 56 dp, radius 14, label "Escribe un comando", placeholder "Por ejemplo: ¿cuánto es 20.000 por 3?", `bodyLarge` 16 sp, `ImeAction.Send`. Send button 48 dp, `labelLarge`, filled `amber` / `onAmber`, disabled `paper` 45 % until text is non-blank. Three example chips 48 dp tall fill the field on tap. Hint: "Escribe o mantén el botón para dictar." 12 sp.

Tags: `command_input` on the field, `send_button` on the button. The sheet's `Column` is `verticalScroll` so the existing `performScrollTo` in tests resolves.

### 6.10 Background — "intaglio plate"

A single static `drawWithCache` behind everything:
1. Vertical gradient `#0B0E0C` → `#070907` (lower 60 %).
2. Guilloche: 6 concentric arcs centred at (0.5 w, 1.04 h), radii 0.45–1.25 w, 1 dp, `amber` at 3 %; plus 2 mirrored arcs for the plate feel. This is why the screen reads as printed paper, not a black app.
3. Grain: a 96 × 96 `ImageBitmap` filled once with random alpha 0..10 (seeded), `ImageShader(Repeated)` at 45 % — one draw call, no cost per frame.
4. Optional vignette: radial gradient transparent → `#000` 18 % at the corners.

Nothing here animates. It survives reduce-motion untouched.

### 6.11 Advanced entry and consistency

- Entry: 5 taps on `now_title` in 2.5 s → `onOpenAdvanced()`. Unchanged logic, new visual host.
- The Advanced screen keeps its `LazyColumn`. It inherits the new palette and smaller type from `Theme.kt` automatically (its `displaySmall` title becomes 24 sp instead of 34). `EcoDimens` must **not** be changed — `AdvancedScreen.kt` reads `ScreenPadding`, `CardCorner`, `AdvancedTouchTarget`, `SectionGap` from it. Add a new `NowDimens` object for this screen so the two systems don't collide.
- Optional follow-up (not required): replace Advanced's `OutlinedButton` back control with a 48 dp glyph button and its cards' 2 dp borders with 1 dp `hairline`. Visual consistency only; no functional change.

### 6.12 Notice (replaces Snackbar)

`state.snackbar` is shown as a floating notice 40 dp above the dock inside the conversation area: fill `ink.800`, 1 dp `border`, radius 12, 13 sp `paper`, max 2 lines, close 40 dp. Enter: 12 dp rise + fade 180 ms. Auto-dismiss after 4.5 s via `onDismissSnackbar`. It never covers the seal. Live region polite.

### 6.13 Microphone permission (no card, no dialog of our own)

When `permissions.microphone == false`:
- The seal drops to `amber` 40 %, the glyph becomes a mic with a 1 dp slash, and its state description reads "Sin micrófono".
- The strip shows "Sin micrófono. Toca el botón para permitir." at 13 sp `paper.dim`. The hands-free chip stays where it is (it is still meaningful once the permission lands), so the dock never reflows and `hands_free_toggle` never leaves the tree.
- Pressing the seal calls `onTalkStart()`; the ViewModel's existing `pendingTalk` path launches the system dialog and the answer flows back through the normal permission refresh. The UI never invents a second permission flow, and there is no "Permitir" button competing with the seal for the same job.
- Camera permission keeps its own inline row in the camera band (§6.2.1). There is never a stacked permissions block, a modal, or a full-width card.

---

## 7. Motion

Global rules: entrances ≤ 220 ms, exits ≤ 140 ms, nothing loops except the four state animations, no spring with bounce (the product is an instrument, not a toy). All durations are defined in `EcoMotion` and multiplied by `motionScale` (0 when the animator duration scale is 0, §7.4).

### 7.1 Signature moment — the listening seal

The engraved ring becomes the sound. While holding, the state ring's radius is modulated by the live level:

```
r(θ, t) = R · (1 + 0.06·L·sin(3θ + 2.1t) + 0.035·L·sin(5θ − 1.3t))
```

- `R` = 52 dp, `L` = smoothed level 0..1 (`Animatable`, `tween(90)` follow), θ sampled at 72 points, path closed.
- Drawn twice: 1.5 dp `amber` 90 %, and 6 dp `amber` 12 % underneath (fake glow, no blur).
- Phase `t` from `rememberInfiniteTransition` 6 s linear (rotation of the pattern); if reduce-motion, `t = 0`.
- The disc's inner hairline grows 1 dp on press (160 ms) — the "ink press".
- This is the only moment allowed to be expressive. Everything else in the product is a fade.

### 7.2 Named moments

| # | Moment | Duration / spec |
|---|---|---|
| M1 | Seal press | scale 1 → 0.97, 120 ms `CubicBezier(0.2, 0, 0, 1)`; ring alpha .55 → .90 |
| M2 | Listening contour | frame-driven; 90 ms level smoothing; phase 6 s linear |
| M3 | Latch breathe | ring 1.00 → 1.02, 1800 ms, reverse, `FastOutSlowInEasing` |
| M4 | Thinking orbit | bead r 52, 1100 ms/turn, linear, 90° trailing arc gradient |
| M5 | Speaking rings | r 46 → 58, alpha .50 → 0, 2400 ms, 3 rings staggered 800 ms |
| M6 | Vision confirm | box draw 320 ms `FastOutSlowIn`; chip 160 ms fade + 4 dp rise; readout dot swells once, 400 ms |
| M7 | Message entrance | alpha 0 → 1 + 8 dp rise, 180 ms `CubicBezier(0.2, 0, 0, 1)`, stagger 24 ms (max 3) |
| M8 | Draft caret | 530 ms on/off (only when not reduced) |
| M9 | Camera expand | 168 ↔ 288 dp, 260 ms `CubicBezier(0.4, 0, 0.2, 1)` |
| M10 | Sheet | M3 default (`ModalBottomSheet`), 300 ms |
| M11 | Count number | crossfade + 4 dp slide, 240 ms |
| M12 | Notice | 12 dp rise + fade, 180 ms in / 120 ms out |
| M13 | New-messages pill | scale .96 → 1 + fade, 140 ms |

### 7.3 What never animates

The background, the readout telemetry, the header, list scrolling physics beyond the M3 default, the camera preview. The status pill changes color with a 120 ms crossfade and nothing else.

### 7.4 Reduce motion

Read once at composition, update on resume:

```kotlin
val scale = Settings.Global.getFloat(
    context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f
)
val reduce = scale == 0f
CompositionLocalProvider(LocalEcoMotion provides EcoMotion(reduce)) { … }
```

When reduced:
- M1 → scale stays 1, only alpha changes (120 ms).
- M2, M3, M4, M5, the M7 stagger, M8, M11 and M13 → static or instant. The contour becomes a perfect circle at full alpha; thinking shows a bead fixed at 12 o'clock; speaking shows two static rings.
- M6 → no trim, no pulse; the box appears complete.
- M9 → instant size change; M12 → fade only.
- State changes remain visible through color + text + glyph, never through motion alone.

`rememberInfiniteTransition` is **not** dimmed by `MotionDurationScale` (§7.1 needs a frame clock), so the reduce flag must gate every loop explicitly; do not rely on the system to stop it.

---

## 8. Copy (es-CO) and the test contract

Voice: second person, short sentences, no jargon, no exclamation marks, no "asistente virtual". Money is written `$ 20.000`. Verbs in the imperative for hints. Never blame the user.

### 8.1 New / changed strings

| Key | Value | Where |
|---|---|---|
| `now_local` | `LOCAL` | under the wordmark |
| `now_hint_hold` | `Mantén presionado y habla` | strip, idle |
| `now_hint_hold_short` | `Mantén y habla` | strip at >1.8 scale |
| `now_hold_active` | `Habla ahora` | strip at press (if no partial) |
| `now_release_send` | `Suelta para enviar` | first-run coaching |
| `now_slide_cancel` | `Suelta para cancelar` | after 28 dp of upward drag |
| `now_canceled` | `Cancelé la escucha` | notice after cancel |
| `now_latched` | `Escuchando. Toca el botón para terminar.` | strip, latched |
| `now_max_duration` | `Máximo 60 segundos` | notice at auto-stop |
| `now_thinking_slow` | `Esto puede tardar un poco.` | strip after 4 s |
| `now_empty_title` | `Dime qué necesitas.` | empty state |
| `now_empty_body` | `Puedo leer billetes, hacer cuentas y recordarte cosas.` | empty state |
| `now_empty_hint` | `Mantén el botón y habla.` | empty state |
| `now_err_listen` | `No pude escuchar. Intenta otra vez.` | strip, ERROR |
| `now_err_mic` | `Sin micrófono. Toca el botón para permitir.` | strip |
| `now_camera_off` | `Cámara apagada` | off slot |
| `now_camera_off_hint` | `Toca para ver billetes.` | off slot |
| `now_camera_permission_hint` | `Permite la cámara para ver billetes.` | off slot |
| `now_camera_activate` | `Activar` | off slot |
| `now_camera_torch` | `Linterna` | readout a11y |
| `now_camera_expand` | `Ampliar cámara` | readout a11y |
| `now_camera_collapse` | `Reducir cámara` | readout a11y |
| `now_aim` | `Apunta al billete` | readout, empty |
| `now_vision_detected` | `Billete detectado` | vision row |
| `now_vision_candidate` | `Sin confirmar` | vision row |
| `now_vision_unavailable` | `Visión no disponible` | readout |
| `now_vision_telemetry` | `%1$d ms` | readout |
| `now_vision_camera_summary` | `Veo %1$s` (`un billete de veinte mil pesos, 96 por ciento`) | band a11y |
| `now_vision_camera_none` | `No veo billetes` | band a11y |
| `now_hands_free` | `Manos libres` | strip chip |
| `now_hands_free_on` | `Manos libres · activo` | strip chip |
| `now_hands_free_description` | `Escucha continua sin tocar el botón` | strip chip a11y |
| `now_tools` | `Herramientas` | sheet title |
| `now_tools_samples` | `Probar una imagen` | sheet row |
| `now_tools_compose` | `Escribir un comando` | sheet row |
| `now_tools_count` | `Contar billetes` | sheet row |
| `now_tools_count_stop` | `Terminar conteo` | sheet row |
| `now_tools_count_reset` | `Reiniciar conteo` | sheet row |
| `now_tools_privacy` | `Todo ocurre en este teléfono.` | sheet footer |
| `now_composer_title` | `Escribir` | composer sheet |
| `now_composer_hint` | `Escribe o mantén el botón para dictar.` | composer sheet |
| `now_compose_example_1` | `¿Qué día es hoy?` | composer chip |
| `now_compose_example_2` | `¿Cuánto es 20.000 por 3?` | composer chip |
| `now_compose_example_3` | `Páguele con 50 y vale 32` | composer chip |
| `now_count_rail_title` | `CONTEO` | count rail |
| `now_new_messages` | `Nuevo` | scroll pill |
| `now_notice_close` | `Cerrar` | notice |
| `now_a11y_talk` | `Hablar con Eco` | orb |
| `now_a11y_listen` | `Empezar a escuchar` | orb action |
| `now_a11y_finish` | `Terminar y enviar` | orb action |
| `now_a11y_cancel` | `Cancelar la escucha` | orb action |

### 8.2 Reused strings
`status_*`, `now_talk_description`, `now_repeat`, `now_stop`, `now_camera`, `state_on`, `state_off`, `now_command_label`, `now_command_placeholder`, `now_send`, `sample_*`, `vision_empty`, `vision_not_ready`, `vision_detection_description`, `camera_preview_description`, `camera_permission_*`, `count_*`, `advanced_*`.

### 8.3 Retired strings
`now_welcome` ("Toca el botón grande…"), `now_transcript_label` ("Escuché"), `vision_title`, `vision_timing`. Remove after the new screen lands; they encode the old hierarchy.

### 8.4 Test tags and semantics (exact contract)

| Tag | Host | Always composed? |
|---|---|---|
| `now_title` | wordmark `Column` (no click semantics; tags only) | yes |
| `status_text` | status pill container (`mergeDescendants = true`) | yes |
| `answer_text` | last ECO message container (`mergeDescendants = true`); if the timeline is empty, the empty-state title container | yes |
| `talk_button` | 96 dp orb touch box | yes |
| `camera_toggle` | header camera button | yes |
| `hands_free_toggle` | hands-free chip | yes |
| `repeat_button` | dock repeat | yes |
| `stop_button` | dock stop | yes |
| `sample_20000`, `sample_10000`, `sample_two` | empty-state chips | while the timeline is empty |
| `command_input`, `send_button` | composer sheet | while the sheet is open |
| `count_total` | count rail total | while counting |
| `composer_toggle`, `tools_toggle` | dock | yes |

`answer_text` must expose real `Text` semantics: the suite reads `SemanticsProperties.Text`, not the description. Exactly one node may carry it. **Tag the outermost node that merges its descendants** (the bubble or pill container, not the inner `Text`); a `testTag` on a merged child is lost in the merged tree, which is how the current screen does it (`Surface(Modifier.testTag("status_text").semantics(mergeDescendants = true))`).

**Instrumentation impact**
- `AppSmokeTest`: unchanged (`talk_button`, `answer_text`, `status_text`, `now_title` all exist at launch).
- `VisionUiTest`: unchanged. The empty state lives *inside* the `LazyColumn`, so `performScrollTo()` resolves, and the sample chips are composed at launch.
- `CommandsTest`: **one added line** in `sendCommand()` before `waitForTag`:
  ```kotlin
  compose.onNodeWithTag("composer_toggle").performClick()
  compose.waitForTag("command_input")
  ```
  `performScrollTo()` still resolves because the composer sheet's column is scrollable. This is the only test edit the redesign requires.
- If the timeline ever auto-populates on launch (session restore), move the three sample chips to the last item of the timeline as a "Probar" row, keeping the same tags; otherwise `VisionUiTest` will not find them.

---

## 9. Accessibility

### 9.1 Touch and focus
- Minimum interactive size **48 × 48 dp** everywhere. The orb's touch box is 96 dp. The 32 dp hands-free pill sits inside a 48 dp row. The readout buttons are 48 dp.
- Visual objects smaller than 48 dp (status dot, confidence bar, box ticks) are never interactive.
- Focus order = composition order: wordmark → status → camera → band controls (torch, expand) → conversation items → dock (keyboard, tools, orb, repeat, stop). Set `Modifier.semantics { isTraversalGroup = true }` on the header, band, list and dock so TalkBack groups them.
- The `Canvas` overlays (boxes, rings, background) use `clearAndSetSemantics {}`.
- When a sheet opens, focus moves into it (M3 does this); when the composer opens, the field requests focus and the IME opens.

### 9.2 Announcements
- Status pill: `liveRegion = Polite`; label is a single word, so it never floods.
- The newest ECO message: `liveRegion = Polite` **only when `settings.interfaceVoice == false`** (otherwise TTS reads it and TalkBack would repeat it). Same conditional for the newest vision row: polite only when `announceDetections == false`.
- The camera band: one node, `contentDescription` = the summary, updated only when the detection set changes. This is the accessible equivalent of the boxes.
- Errors are announced politely, not as an interruption.
- The notice is polite.

### 9.3 Hold-to-talk with TalkBack
Holding a control while TalkBack is on is unreliable, so the orb exposes:
- `onClick` → toggle listening (start latch; second click finishes and sends).
- `onLongClick` → start and latch (TalkBack's double-tap-and-hold is delivered as a long click).
- Custom actions: "Empezar a escuchar", "Terminar y enviar", "Cancelar la escucha".
- `stateDescription` = "Listo" / "Escuchando" / "Pensando" / "Hablando" / "Contando" / "Error".
This keeps the "microphone on exactly while intended" model while never requiring a sustained press for assistive users.

### 9.4 Text scaling
- All sizes in sp; the app's `textScale` still multiplies them.
- No `maxLines` on the message text except the one-line strip and the readout, both of which have their full content elsewhere (the timeline and the vision rows).
- `softWrap` stays true everywhere; nothing uses `TextOverflow.Clip` for primary information.
- The ladder in §5.7 is the guarantee: test at 1.0, 1.3, and 1.3 × system 2.0.

### 9.5 Color and contrast
- Every text token is ≥ 4.5:1 on its actual surface (§3.4). The weakest pair is `paper.mute` on `ink.800` at **5.28:1**; every hint, timestamp and micro label sits at or above that.
- No state is conveyed by color alone: the pill has a word, vision has a label + confidence number, listening has a timer + ring shape, errors have a word.
- The boxes are never the only way to know a note was seen: the readout repeats it in text, and TTS says it.

### 9.6 Motion and epilepsy
- No flashing above 3 Hz. The fastest loop is the thinking bead (0.9 Hz). The vision confirmation is one 400 ms dot swell, not a strobe.
- Reduce-motion is honoured through the animator duration scale, not assumed.

---

## 10. Implementation map

### 10.1 Files to replace / create

| Path | Action | Contents |
|---|---|---|
| `ui/NowScreen.kt` | **replace** | thin entry: `NowScreen(state, actions)` → `NowRoot` layout, notice, sheets |
| `ui/Theme.kt` | **replace palette + type** | new `ColorScheme` (both), `ecoTypography`, `EcoMotion`, `EcoType` |
| `ui/NowDimens.kt` | **new** | every dp in §5 as named constants; leave `EcoDimens` untouched |
| `ui/now/NowHeader.kt` | new | wordmark + 5 taps, status pill, camera button |
| `ui/now/CameraBand.kt` | new | CameraX bind (moved from NowScreen), off/permission/ready states, torch, expand |
| `ui/now/VisionOverlay.kt` | new | `NormBox.toViewRect`, boxes, chips, pulse, band a11y summary |
| `ui/now/ConversationTimeline.kt` | new | LazyColumn, person/Eco/vision/system rows, empty state, draft, scroll pill, timestamps |
| `ui/now/TimelineBuilder.kt` | new | pure `buildTimeline(state)`, `TimelineEntry`, amount span parser |
| `ui/now/TalkDock.kt` | new | strip, hands-free chip, orb row, side buttons |
| `ui/now/TalkOrb.kt` | new | disc, rings, contour, orbit, speaking rings, error arc, gesture, semantics |
| `ui/now/EcoGlyphs.kt` | new | 17 bespoke `ImageVector`s: mic, vumeter, keyboard, sliders, repeat, stop, camera, camera-off, torch, chevron, send, hand, note, plus, undo, sigma, check |
| `ui/now/ToolsSheet.kt` | new | tools + samples rows |
| `ui/now/ComposerSheet.kt` | new | field + send + examples |
| `ui/now/IntaglioBackground.kt` | new | gradient + guilloche + grain |
| `res/values/strings.xml` | **edit** | §8.1 additions, §8.3 removals |

Do **not** touch: `EcoComponents.kt` (`AdvancedScreen` uses `EcoSectionTitle`, `EcoChoice`, `EcoToggleRow`, `InfoRow`, `ReadyBadge`, `PermissionExplanation`, `formatPesos`, `statusLabel`), `AdvancedScreen.kt`, `EcoViewModel.kt` (only the requests in §12), `contract/*` (already updated).

### 10.2 Code that can be deleted from `NowScreen.kt`
`AnswerPanel`, `TranscriptBlock`, `ModeControls`, `CameraButton`, `CountPanel`, `VisionSection`, `DetectionRow`, `CameraSection`, `CameraPreview` (moves), `CommandInput`, `SamplesSection`, `SampleButton`, `PermissionsSection`, `NowActionBar`, `NowHeader`, `StatusChip`. Roughly 850 of the 1044 lines go away.

### 10.3 Dependencies
- `material-icons-core` is the only icon dependency; the 17 required glyphs (mic, keyboard, sliders, repeat, stop, camera, torch…) are **not** in it. Do not add `material-icons-extended` (11 MB, generic look). Draw them in `EcoGlyphs.kt` as `ImageVector.Builder` paths on a 24 × 24 grid, 1.8 dp stroke, round caps — an engraved icon language that matches the rest.
- Nothing else new. `Canvas`, `Path`, `drawWithCache`, `graphicsLayer`, `LazyColumn`, `ModalBottomSheet` are all in the current Compose BOM (2025.06.01).

### 10.4 Risks and mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| `VisionUi.frameWidth/frameHeight` are never written by the VM | box drift | 480 × 640 fallback + a unit test on `toViewRect`; request the producer in §12 |
| Analyzer rotation ≠ display rotation | mirrored/offset boxes | boxes are in the rotated frame; verify once against a note at a known position; if wrong, fix the analyzer, not the overlay |
| VM does not append `messages` yet | empty or stale timeline | `buildTimeline` self-heals from `answer`/`transcript`; the VM lane adds appends without touching UI |
| `AsrState.level` is never written | no real waveform | synthetic breath fallback, clearly marked; upgrade is a one-line swap |
| `answer_text` in a LazyColumn could scroll out / be disposed | flaky instrumentation | tag the last ECO entry; the builder guarantees the newest answer is the last ECO entry; keep auto-scroll; worst case add a `Text` mirror at the root: 1 dp, `alpha(0f)`, `semantics { invisibleToUser() }`, tag `answer_text` — it keeps `SemanticsProperties.Text` while staying out of TalkBack |
| `onStop()` clears `handsFree` | cancel is not side-effect free | request `onTalkCancel()` in §12; until then use `onStop()` and accept that cancelling while hands-free turns hands-free off |
| Edge-to-edge is not enabled (`MainActivity` has no `enableEdgeToEdge`) | status bar band, no immersive top | shell lane adds `enableEdgeToEdge()` + `WindowCompat` light icons before `setContent` |
| Changing `EcoDimens` would move the Advanced screen | integrated regression | new `NowDimens`, leave `EcoDimens` alone |
| Camera band is 2.26:1; a vertical crop hides part of the sensor | a note visible to the model but clipped on screen | the 2:1 guide teaches the aim and the readout repeats the detection in text; expansion is one tap away |
| Compose 1.8 / Material3 1.3 `ModalBottomSheet` + IME | field hidden by keyboard | `windowInsets = WindowInsets(0)` + `navigationBarsPadding().imePadding()` inside the sheet |
| Serif resolves differently per OEM | wordmark/amounts shift | Noto Serif is AOSP; capture a golden screenshot on the Infinix before shipping |

### 10.5 Suggested build order
1. `Theme.kt` + `NowDimens.kt` + `EcoGlyphs.kt` (nothing renders differently yet, Advanced benefits).
2. `NowRoot` skeleton: header + off camera slot + timeline (builder) + dock with a static orb. This is already the full layout, testable.
3. `CameraBand` + `VisionOverlay` (boxes, readout, torch, expand).
4. `TalkOrb` states + gesture + the contour.
5. Sheets, count rail, notice.
6. Motion polish + reduce-motion pass + the adaptation ladder.
7. Instrumentation: run the three suites; apply the one-line `CommandsTest` change.

---

## 11. Acceptance checklist

1. At 411 × 914, scale 1.0, camera on, empty conversation, every band is visible: header 56, band 216, dock 172; the root does not scroll (the only scrollable node is the conversation).
2. The seal's disc measures 88 ± 1 dp, is horizontally centred within 1 dp, and its touch target is ≥ 96 dp.
3. Holding the seal changes `status_text` to "Escuchando" within 150 ms; on release the state becomes "Pensando" (or "Hablando" if the answer is immediate) and exactly one person bubble with the transcript is appended.
4. Sliding up ≥ 80 dp during a hold shows "Suelta para cancelar", and releasing adds **no** person bubble (cancel path).
5. A sub-260 ms tap latches: the strip shows "Escuchando. Toca el botón para terminar."; a second tap finalizes.
6. When idle with no answer, `answer_text` exists and contains the empty-state title; after an answer, it contains exactly the latest answer text (one node).
7. Tapping `sample_20000` appends one Eco answer containing "veinte mil pesos" (and, once §12.2 lands, one vision row with $ 20.000 and its confidence); `answer_text` contains the answer.
8. `NormBox(0.3, 0.45, 0.7, 0.55)` on a 379 × 168 overlay with a 480 × 640 frame maps to the mathematically expected rect (unit test; rects may legitimately extend outside the view and are clipped by the band).
9. A confirmed detection draws a 2 dp mint box with a label chip; a candidate draws a 45 % box with "Sin confirmar"; both disappear when the note leaves the frame.
10. At `effectiveScale 2.6` (app 1.3 × system 2.0) no text is clipped: the dock and header grow, the conversation shrinks and scrolls, telemetry disappears before any primary information.
11. Every interactive element is ≥ 48 dp; the readout buttons, the sheet rows and the hands-free chip included.
12. TalkBack: the seal announces "Hablar con Eco" with the current state and exposes three custom actions; with TTS on, a new answer is not announced twice.
13. Reduce motion (animator scale 0): the rings, orbit and speaking pulse are static; state changes are still visible through color, text and glyph.
14. Expanding the camera animates 168 → 288 dp in 260 ms and does not scroll the page; collapsing restores the exact previous conversation position.
15. Five taps on `now_title` within 2.5 s open the Advanced screen; back returns with the conversation intact.
16. No Material icons are used in `ui/now/**` (`grep -r "Icons\." ui/now` returns nothing); all glyphs come from `EcoGlyphs`.

---

## 12. Contract requests (external to the design)

1. **`onTalkCancel()`** in `EcoActions` + the ViewModel: stop the ASR session and discard the utterance without disabling hands-free. Semantics: no answer, no person message, `status = READY`, `handsFree` unchanged. Until it exists, cancel calls `onStop()`.
2. **Message producer**: append `MessageUi` at the five moments — ASR final (`PERSON`), agent answer (`ECO`), each confirmed insertion in `applyVisionResult` (`VISION`, with denomination/confidence, deduped by denomination set and 1.5 s), count start/stop (`SYSTEM`), reminder due (`ECO`). Order matters: `ECO` before the `VISION` event of the same turn.
3. **`AsrState.level`**: write a 0..1 RMS level at ~15 Hz while listening, 0 when not. The seal's signature depends on it.
4. **`VisionUi.frameWidth/frameHeight`**: set from the rotated analysis bitmap in `applyVisionResult`. The overlay depends on it.
5. **Edge-to-edge**: `enableEdgeToEdge()` in `MainActivity` + light system bar icons, and `themes.xml` `android:statusBarColor` `#0B1020` → `@android:color/transparent` (the old navy bar would otherwise frame the new black plate). Portrait is already locked.

---

*End of spec. Colors, dimensions, timings and copy are final; deviations should be raised as spec changes, not silent local adjustments.*
