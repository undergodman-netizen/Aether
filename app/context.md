# Aether Video — Android Medical Study Player

## Overview
Aether Video is an offline-first Android study player designed for medical (NEET PG / MBBS) lecture videos and PDF notes. Built with Kotlin, Jetpack Compose, Material Design 3, Media3 (ExoPlayer), Room Database (`v14`), Koin, Coil, WorkManager, and Kotlinx Serialization.

## Visual Identity & Theme
- **Design System**: Clinical Slate & Teal dark theme (`#0B1117` / `#121B24` surfaces, `#2DD4BF` teal primary) and Paper & Deep Teal light theme (`#F8FAFC` / `#FFFFFF` surfaces, `#0F766E` teal primary), with Amber (`#FBBF24` / `#B45309`) semantic highlights for pinned items, notes, and weak subjects.
- **Typography**: Bundled `Plus Jakarta Sans` (display/titles), `Inter` (body/labels), and `JetBrains Mono` with tabular numerals (`tnum`) for timestamps, durations, page counters, and speeds.
- **Adaptive Layout**: Edge-to-edge system bars; bottom navigation bar on compact widths and navigation rail on widths `>= 600.dp` (hidden on full-screen Player, PDF Viewer, and Shots screens).

## Core Features
1. **SAF Video & PDF Import**
   - Multi-file import via Android Storage Access Framework (`OpenMultipleDocuments`) with persistable read URI permissions (`FLAG_GRANT_READ_URI_PERMISSION`).
   - No broad external storage permissions required.
   - Batch subject assignment across 19 NEET PG subjects plus `Other` and custom user-created subjects.

2. **Study Dashboard (`Study` / Home)**
   - **Continue Hero Card**: Most recently watched unfinished lecture (or most recently opened PDF if none in progress).
   - **Up Next Strip**: Unfinished lectures ordered by recency and `StudyPriorityEngine` score (excludes active hero).
   - **Revise Strip**: Lectures that have captured frame shots or saved notes.
   - **All Files**: Filter chips (`All`, `Pinned`, `Videos`, `PDFs`, `Weak`, `Done`), cycling sort modes (`Priority`, `Recent`, `A–Z`), and list/grid toggle.
   - **Safe Deferred Delete & Undo**: Deletions stay pending in memory for 6 seconds with Undo support (preserving child shots, notes, and AI chat), then commit transactionally on `appScope` (including on timeout or ViewModel clearance).

3. **Library, Search, History & Saved Shots**
   - Instant unified search across lectures, PDFs, notes, and subjects.
   - Subject progress rows with completion bars and weak-subject flagging (`subject_meta`).
   - Non-destructive watch history clearing (clears `lastWatchedAt` while keeping resume positions).
   - Saved Shots deck grouped by video, with timestamp jump links and full-screen annotatable pager.

4. **Custom Video Player (Media3 ExoPlayer)**
   - Compose-rebuilt controls with auto-hide, screen lock, Picture-in-Picture (PiP), and lifecycle-aware pause/resume progress flushing (`NonCancellable` on `appScope`).
   - Gestures: single tap controls, double-tap left/right ±10s seek, double-tap center play/pause, long-press 2.0× boost, vertical left/right drag for brightness and volume.
   - Error overlay with Retry and transactional **Relink file** (migrates shots, notes, and AI chat messages to the new URI atomically).
   - Visible Study Action Rail: Speed (`0.5×–3.0×`), capture frame Shot, Shots gallery, and timestamped Notes.
   - Timeline marker ribbon above the seek slider for tappable shot/note previews.

5. **Split-Screen PDF Viewer & Ink Engine**
   - Two-tier rendering (`PdfRenderEngine`): byte-bounded LRU base bitmap cache (capped at 40 MB or 1/6 max heap) + Matrix-clipped high-DPI viewport tiles when zoomed `> 1.35×`.
   - Smooth 2D pan, focal pinch-zoom, double-tap zoom, inertial fling, and exact reading-line anchor preservation across rotation and split-screen resizing.
   - Stylus-first inking (`PdfInkRenderer`): smooth quadratic Bézier paths, `BlendMode.Multiply` highlighters on Original/Sepia pages, un-inverted ink colors in Night mode, serialized Room persistence, and visible-page Undo/Redo/Clear.
   - External device PDFs can be opened and annotated directly in split view without requiring import into `pdfs`.
   - Closing the split pane hides it without wiping the lecture's saved PDF pairing (explicit **Unlink** inside the picker).

6. **Optional Client-Side Gemini AI Tutor**
   - Configurable in `Settings → AI Tutor` (model selection: `gemini-2.5-flash` / `gemini-2.5-flash-lite`, persona presets, custom system prompt, optional user API key override).
   - Streams responses over SSE (`streamGenerateContent?alt=sse`), supports attaching the current video frame or PDF page JPEG, saves Q&A turns with timestamps, and allows saving responses as AI lecture notes.
   - API errors are displayed in a transient banner and never persisted into conversation history; outgoing context is capped to the most recent 20 turns starting on a user turn.
   - **Security note**: `BuildConfig.GEMINI_API_KEY` (via `secrets-gradle-plugin` from `.env`) and user-entered keys in `SharedPreferences` are client-side credentials intended for personal/development builds (`android:allowBackup="false"`).

7. **Study Reminders**
   - Periodic `WorkManager` job (`ContinueWatchingWorker`, every 12h with 4h initial delay) posting a resume notification with a monochrome icon (`ic_stat_aether`) and deep link (`aether://player/{encodedUri}?startPosition={pos}`).
   - Re-checks `POST_NOTIFICATIONS` permission on `ON_RESUME` in Settings.

## Data Layer (Room v14)
Database name: `aether_video_database` (`exportSchema = true`, schema output in `app/schemas/`).

| Table | Primary Key | Indices | Purpose |
| --- | --- | --- | --- |
| `videos` | `id` (auto) | `uri` (UNIQUE), `subject`, `lastWatchedAt` | Imported videos, playback progress, pin/completion, linked PDF |
| `pdfs` | `id` (auto) | `uri` (UNIQUE), `subject` | Imported PDFs, reading position (`lastPageIndex`, `lastScrollOffsetFraction`), pin |
| `pdf_annotations` | `(pdfUri, pageNumber)` | PK | Serialized `StrokeData` JSON per page (supports external PDFs) |
| `video_shots` | `id` (auto) | `videoUri` | Captured frame paths (`filesDir/video_shots`) + serialized ink JSON |
| `video_notes` | `id` (auto) | `videoUri` | Timestamped user and AI lecture notes |
| `subject_meta` | `subject` | PK | Weak-subject flags |
| `ai_chat_messages` | `id` (auto) | `videoUri` | Persisted AI Tutor turns and attached preview frame paths (`filesDir/ai_frames`) |

Migrations: `10 → 11 → 12 → 13 → 14` (all non-destructive; `MIGRATION_13_14` deduplicates any pre-existing duplicate URIs before adding unique/lookup indices).

## Architecture
- `MainActivity.kt` — Type-safe Navigation Compose host (`Routes.kt`), adaptive bottom bar / nav rail, deep link handler.
- `AetherApplication.kt` — Koin DI module wiring `AppDatabase`, DAOs, `VideoRepository`, `PlayerManager`, `VideoViewModel`, `PlayerViewModel`, and `appScope`.
- `data/` — Room entities/DAOs, `AppDatabase`, `VideoRepository`, `StudyPriorityEngine`, `GeminiApiClient`, `Constants`.
- `media/` — `PlayerManager` (ExoPlayer wrapper + StateFlows).
- `viewmodel/` — `VideoViewModel` (library + deferred-delete undo), `PlayerViewModel` (playback + split PDF + AI tutor).
- `ui/` — `screens/`, `components/`, and `theme/`.
- `util/` — `TimeFormatters`.
- `worker/` — `ContinueWatchingWorker`.
