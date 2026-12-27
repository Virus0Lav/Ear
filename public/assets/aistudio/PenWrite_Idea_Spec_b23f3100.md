Here is the complete **`penwrite-idea-spec-2026-ui.md`** file—you can copy the entire block below and save it as a `.md` file:

~~~~markdown
# PenWrite — Earbud Pen Handwriting Recognition & 2026 Android UI Specification

**PenWrite** transforms a standard Bluetooth earbud placed inside an ordinary pen into an offline, personal handwriting recognition system for Android. By fusing acoustic friction, Bluetooth signal variations, vendor touch events, phone-side vibrations, and acoustic tone modulation, the application converts pen strokes written on any everyday table or sheet of paper into live digital text without smart rings, external cameras, special paper, or dedicated digitizer boards.

Inspired by the "FREE WRITE" concept where finger movements become live letter-by-letter text, PenWrite delivers that experience using hardware already in the user's hands. This specification unifies the measured hardware behavior, research foundation, signal-processing pipeline, and a modern 2026 Android APK UI architecture built for speed, clarity, and on-device self-training.

---

## 1. Vision, Target Hardware, and Core Concept

PenWrite operates on a single-bud, zero-accessory premise: place one earbud inside a pen, connect it to an Android phone over Bluetooth, and let a personalized on-device model decode natural writing movements into text. Because the system relies on personal calibration rather than generic cloud models, accuracy scales as the owner records their own handwriting under consistent physical conditions.

The hardware baseline is measured directly on the target setup in India (Asia/Calcutta), dated 2026-12-27, with no root access required.

| Component | Hardware / Environment | Key Capabilities & Constraints |
|---|---|---|
| **Host Smartphone** | Nothing Phone (4b), Android | Snapdragon 6 Gen 4, **not rooted**, Developer options enabled |
| **Pen Sensor (Earbud)** | CMF Buds 2 (by Nothing) | Bluetooth 5.4, 3 microphones per bud, 11 mm driver, hybrid ANC, touch controls, in-ear detection, spatial audio (HRTF only, no head tracking) |
| **Writing Surface** | Any standard table or paper | No special paper, camera, ring, or external sensor board |
| **Privacy & Execution** | 100% on-device and offline | All training samples, models, and logs remain local unless explicitly shared by the user |

---

## 2. Research Foundation and Accuracy Milestones

Honest engineering requires acknowledging that 100% accuracy is never a day-one guarantee for sensor-based handwriting recognition, especially when the earbud lacks an inertial measurement unit (IMU). Peer-reviewed findings establish why multi-sensor fusion, personal retraining, and dictionary priors close the gap from noisy raw signals to high-precision text.

| Research / Dataset | Key Finding | Architectural Pattern Adopted by PenWrite |
|---|---|---|
| **Pentelligence (CHI 2018)** | Pen with mic + IMU; 9,408 digit samples across 26 writers achieved 78.4% multi-writer accuracy and **98.3% single-writer accuracy** after retraining on 2,120 samples | Sensor fusion outperforms single sensors; personal retraining is the primary lever toward near-100% accuracy |
| **IMU Pen Recognizers (arXiv 2105.12434)** | CNN + BiLSTM + CTC on pen IMU achieved ~17–18% character error rate on words without a dictionary | Sequence modeling and CTC decoding for continuous word writing in later phases |
| **Embedded IMU Handwriting (2026)** | 17,440 samples across 27 classes reached 89.6% accuracy using a compact CNN on Arduino Nano 33 BLE | Lightweight models are sufficient for isolated character classification |
| **IMU + Force Smart Pen (Sensors 2022)** | 36 alphanumeric characters achieved 99.05% validation accuracy with a Vision Transformer | Additional independent sensor channels raise the theoretical accuracy ceiling |
| **Acoustic Handwriting (Li, Seniuk, Harrison)** | Writing-sound envelopes and MFCC features reached ~75–80% accuracy across 26 characters for a single writer with fixed stroke order | Microphone friction features combining temporal envelopes and MFCC-like frequency bands |
| **Acoustic Side-Channel Experiments (2026)** | Phone mic alone using DTW + an 88,381-word dictionary reached 65% top-1 and 90% top-5 word accuracy | Dictionary and language priors act as a major accuracy multiplier |
| **Public Datasets (IAM-OnDB, UNIPEN, EMNIST, OnHW, CEDAR)** | Contain stroke trajectories (`x, y, t`, pen up/down) and character images | Used strictly as **letter shape priors**; they cannot teach earbud mic or RSSI physics |

Guided by this evidence, PenWrite follows a staged accuracy progression rather than attempting an unconstrained 26-letter launch on day one:

1. **Stage 1 (Constrained V1)**: Five letters (`a, b, c, d, e`) plus `still`, written as large ~15 cm printed characters within a 2-second window, targeting **90%+ leave-one-out accuracy**.
2. **Stage 2 (Mid-Alphabet)**: Expand to `a–j` with adaptive sample targets for confused pairs.
3. **Stage 3 (Full Alphabet & Digits)**: Expand to `a–z`, digits, and a dedicated space gesture.
4. **Stage 4 (Continuous Words)**: Introduce stroke segmentation, CTC-style decoding, and dictionary-constrained dynamic programming.

---

## 3. Measured Hardware Behavior and Signal Constraints

Every architectural decision in PenWrite is anchored in live device measurements taken on the Nothing Phone (4b) and CMF Buds 2 rather than theoretical Bluetooth assumptions.

### 3.1 CMF Buds 2 Bluetooth Identity and RSSI Behavior

Live logs reveal that CMF Buds 2 exposes two distinct Bluetooth identities: a paired classic address (such as `3C:B0:ED:F2:B5:88`) and a rotating BLE advertising address (such as `63:E7:F7:5D:E2:95` or `6F:30:96:F5:2F:61`). Attempting a GATT connection to the classic MAC address fails with a **status 147 timeout**, whereas connecting to the BLE scan result device object succeeds reliably.

When near the phone, scan RSSI ranges between **-48 and -64 dBm**. Moving the earbud like a pen produces a strong, usable **25 dB movement swing** (measured from -82 to -57 dBm in one session, and -56 to -72 dBm in another). Polling `readRemoteRssi()` every **150 ms** yields approximately **13 to 17 RSSI points per 2-second writing sample**.

### 3.2 GATT Service Map and Channel Isolation

Service discovery on CMF Buds 2 confirms that the earbud exposes **no standard IMU service** and **no standard battery service**, and its spatial audio mode uses HRTF without head tracking. Touch and status events are separated across specific vendor and Fast Pair characteristics:

```text
00001800 GAP: 2a00 device name "CMF Buds 2", 2a01 appearance, 2aa6, 2bf5, 2a04
00001801 GATT: 2a05 service changed (notify), 2b29, 2b3a, 2b2a
0000fd90 Google Fast Pair: 68745353 (read/write), ca235943 (notify)
0000fe2c Google/Nearby: fe2c1233..123a, fe2c1239
66666666-6666-6666-6666-666666666666  VENDOR (Nothing/CMF control channel)
  77777777-7777-7777-7777-777777777777  props=28 (read+write+notify)
```

Enabling the Client Characteristic Configuration Descriptor (`00002902`) on `77777777` succeeds with `status=0`. Crucially, notifications on `ca235943` represent Google Fast Pair status/battery traffic (e.g., `55 20 01 03 e0 06 00 00 01 07 00 02 01 00 48 04`) and **must never be counted as pen touch events**. Only `77777777` serves as the touch and in-ear event channel, whose raw hex payloads must be logged across single tap, double tap, hold, in-ear, out-of-ear, and case actions to reverse-engineer the exact byte format.

### 3.3 Microphone Warmup, Persistent SCO Session, and Fallback

Audio routing lists CMF Buds 2 as `type=7` (`TYPE_BLUETOOTH_SCO`), and `setCommunicationDevice(bt)` can return `FALSE`. Live mic-level tests show `rms=0` for the first **~5 seconds**, followed by active friction levels (`rms 71 -> 119 -> 242 -> 225`, peak up to `2005`) for ~2.5 seconds before dropping back to `0`. Opening and closing the mic per 2-second sample therefore captures only silence (`micRMS=0`).

To eliminate silent samples, the app uses a **persistent SCO session** started immediately upon connection, recording continuously into an **8-second ring buffer** and slicing the most recent 2 seconds for each sample. Features are designed for **16 kHz mono** SCO audio. The UI announces **"MIC LIVE"** only when `level > 0` and warns the user after 8 seconds of silence. Users must disable **in-ear detection** in the Nothing X app and keep the earbud out of its case. If the earbud mic remains silent, the app falls back to the **phone microphone** (which still captures table friction at 15–20 cm) and clearly displays which microphone is active.

### 3.4 Phone-Side Signals and Non-Root Boundaries

To enrich the earbud stream, the phone contributes three complementary signals while resting fixed on the table at full volume: a **17 kHz speaker tone** whose echo/Doppler energy is modulated by pen movement, **phone accelerometer variance** capturing table vibration, and **WiFi RSSI delta** (which must gracefully handle `-127` when WiFi is disconnected or the phone is on 5G). Enabling Android Developer Options unlocks **Wi-Fi scan throttling OFF** (~2-second multi-AP scans instead of 4 scans per 2 minutes) and ADB shell polling (`cmd wifi set-poll-rssi-interval-msecs 100`). Because the Nothing Phone (4b) is **not rooted**, the architecture excludes raw WiFi CSI, Nexmon, and BFI capture.

---

## 4. 2026 Android App UI/UX Design System

A sensor-fusion handwriting app succeeds or fails on physical setup discipline and zero-friction feedback. The 2026 PenWrite UI replaces utilitarian debug lists with a **clean, dark-theme, pen-centric interface** engineered for one-handed mobile control while a pen is held in the other hand.

### 4.1 Core Design Principles

Every screen in the 2026 PenWrite APK follows five foundational UX rules derived from real-world testing failures:

1. **Pen-Only Identity**: All legacy sonar or unrelated probe screens are removed from the main navigation; every visual element reinforces pen-to-text writing.
2. **Truthful Live Telemetry**: Connection, microphone readiness (`MIC LIVE` vs `WARMING UP` vs `PHONE MIC FALLBACK`), and RSSI signal strength are displayed as unmistakable, real-time status pills—never optimistic placeholders.
3. **Hinglish-First Guidance**: Primary step labels, calibration prompts, and error recovery messages use short, direct Hinglish instructions (such as *"dobara likho"* on low-confidence strokes), while technical diagnostics remain accessible in structured tables.
4. **Thumb-Friendly Macro Controls**: Record, Test, Space, Backspace, and Clear actions use oversized, high-contrast touch targets suitable for quick taps between pen strokes.
5. **Progressive Disclosure**: Advanced BLE GATT details, hex payload dumps, and raw logs remain visible for power users and debugging, but sit inside collapsible secondary sheets or dedicated diagnostic tabs rather than cluttering the writing canvas.

### 4.2 Visual Tokens, Surfaces, and Feedback Language

The 2026 visual system uses a dark-theme surface hierarchy with rounded cards and crisp semantic accents so the user can read status changes peripherally while looking down at the paper or table.

| Design Token / Element | 2026 Specification | Functional Purpose |
|---|---|---|
| **Surface Hierarchy** | Dark-theme canvas with elevated rounded cards and subtle hairline borders | Reduces glare on a table-mounted phone and separates active controls from telemetry |
| **Semantic Status Accents** | Emerald (`MIC LIVE` / Ready), Amber (`SCO Warmup 5s` / Low Confidence), Coral (`Silent Mic` / Disconnect), Cyan (Active Stroke / RSSI Sparkline) | Instant peripheral recognition without reading paragraphs of text |
| **Typography & Hierarchy** | Oversized live-output display text, bold Hinglish action labels, tabular monospace numerals for RSSI/accuracy | Keeps live recognized letters legible at 20 cm viewing distance on the table |
| **Motion & Progress Rings** | Circular 2-second capture ring around the Record/Write button, real-time RSSI & mic sparklines | Gives rhythmic timing cues so every letter fits cleanly inside the 2-second window |
| **Multi-Sensory Feedback** | Distinct haptic ticks on capture start/end/letter commit, optional Hinglish voice prompts, countdown beep | Allows eyes-free writing on paper without staring at the screen |

### 4.3 Navigation Architecture

The app organizes its capabilities into four focused top-level destinations plus an onboarding gate, ensuring zero dead ends and single-tap access to diagnostics:

1. **Setup Checklist (First-Run & Pre-Flight)**: Verifies Bluetooth ON, in-ear detection OFF reminder, media volume at 100%, phone flat on table, and automatic CMF Buds 2 BLE scan-and-connect (< 15 seconds).
2. **Home Dashboard (`MainActivity`)**: Shows connection pill, battery/status (when parsed from Fast Pair), active mic source, total real sample count, current leave-one-out accuracy badge, and primary launch cards for **Guided Train** and **Live Write**, with a secondary link to **Hardware Probe**.
3. **Guided Calibration & Live Writing Studio (`PenTrainActivity`)**: Unified workspace switching cleanly between **Train Mode** (letter chips `a–e + still`, 20-sample progress ring, auto-advance, bad-sample rejection) and **Write Mode** (large live text canvas, dictionary word suggestion chips, confidence indicator, Space/Backspace/TTS Readback/Share).
4. **Accuracy & Diagnostics (`PenProbeActivity` + Confusion View)**: Houses the leave-one-out accuracy score, interactive confusion matrix, per-letter RSSI trajectory sparklines, BLE scan/GATT inspector (highlighting CMF Buds 2 and labeling `SCAN` vs `PAIRED`), vendor `77777777` hex logger, and one-tap log/JSON export.

---

## 5. Screen-by-Screen 2026 UI Architecture

Each screen is structured to eliminate the specific operational bugs observed in earlier builds (such as connecting to a Jio set-top box, recording during SCO warmup, or losing orientation during 120-sample calibration).

### 5.1 Pre-Flight Setup & Smart Connect Sheet

Before entering training or writing, a clean modal checklist confirms physical readiness in four tap-to-verify cards: Bluetooth enabled, Nothing X in-ear detection turned OFF, phone volume at maximum (for the 17 kHz tone), and phone placed steady 15–20 cm from the pen. Tapping **Connect CMF Buds 2** triggers a filtered BLE scan that highlights devices named `"CMF Buds 2"`, rejects classic-only paired entries, prevents duplicate connect calls, and displays the live 5-second SCO mic warmup ring until `MIC LIVE` turns green.

### 5.2 Home Dashboard (`MainActivity`)

The redesigned Home Dashboard uses a modular rounded-card layout with pen branding. The top status bar displays the connected earbud name, BLE scan address, active microphone badge (`CMF SCO` or `Phone Fallback`), and live RSSI dBm readout. Below it, two hero action cards launch **Start Writing (Live Text)** and **Train My Handwriting (a–e)**, accompanied by a compact **Model Health** card showing real sample count (e.g., `120 samples`), latest leave-one-out accuracy percentage, and top confusion pair. A subtle bottom utility bar provides one-tap access to **Hardware Probe**, **Backup / Restore JSON**, and **Share Logs**.

### 5.3 Guided Calibration Wizard (Train Mode)

To make collecting 20 samples across 6 labels (`a, b, c, d, e, still`) effortless, Train Mode replaces manual repetitive tapping with a guided rhythm:

1. **Letter Selector Rail**: Horizontal pill chips showing each target character with a mini progress badge (`14/20`), automatically highlighting the next incomplete letter or the weakest confused letter.
2. **Live Signal Strip**: Dual compact sparklines showing real-time **Mic Friction RMS** and **BLE RSSI Trajectory** so the user sees immediately if the pen is too quiet or out of range.
3. **2-Second Capture Ring**: Tapping **RECORD (2s)** triggers a short countdown beep/haptic, fills a circular progress ring over 2 seconds, and auto-validates the sample.
4. **Instant Quality Gate**: If `micRMS == 0` or RSSI variance is flat during a non-`still` letter, the app auto-rejects the sample with a clear Hinglish prompt (for example, alerting the user to check the mic or move the pen).
5. **Auto-Advance & Undo**: Upon 20 valid samples, the wizard advances to the next label automatically; **Delete Last** and **Clear Label** sit safely at the bottom edge to prevent accidental taps.

### 5.4 Live Writing Studio (Write Mode)

Write Mode brings the "FREE WRITE" experience to the foreground with a distraction-free, h