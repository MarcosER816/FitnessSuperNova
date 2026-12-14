# FITNESSSUPERNOVA

A muscle-aware workout tracker and planner for Android. It's written in Kotlin with Jetpack Compose, uses a dark theme and works fully offline. A 3D anatomy model (OpenGL ES 2, `assets/body.glb`) colours every muscle by its strain and recovery state.

## Build

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # engine tests + Robolectric UI flow test
```

Requirements: JDK 17+, Android SDK 35 (`local.properties` → `sdk.dir`), minSdk 26.

## Layout

| Path | What |
|---|---|
| `data/Models.kt` | Exercise, Routine, RoutineItem, Session, Entry/DoneSet, MuscleRecord, Injury severity, Stat, Prefs, weekly plan |
| `data/MuscleCatalog.kt` | Muscles grouped into 7 groups: ellipsoid parts, sub-names, mirror/deep flags |
| `data/Repository.kt` | Everything persisted as one JSON file in internal storage (atomic, debounced writes) |
| `data/Transfer.kt` | Exercise/routine JSON import/export + generated LLM prompts |
| `engine/Engine.kt` | Strain, ratios, levels, target band, overload/rest periods, session commit + "Heads up" alerts |
| `engine/Advice.kt` | Double-progression load advice with injury/rest/volume/layoff caps |
| `engine/RestAdvice.kt` | Recommended rest between sets/exercises/sides |
| `engine/Planner.kt` | Today ranking (GO/PARTIAL/SKIP, "Better skip"), weekly plan warnings, "Fill empty days" |
| `gl/` | GLB reader, renderer (ellipsoid muscles, picking by ray–ellipsoid tests, camera fly-to), Compose wrapper |
| `ui/Navigation.kt` | Bottom tabs + per-tab stack navigator; routes carry their own editor state |
| `ui/Workout.kt` | Play-mode state machine (sets, sides, rest, cardio timer, extra sets) |
| `ui/components/` | Screen, CardBox, Chip, Field, Stepper, LineChart, BarChart, StatBox, buttons, press/entrance animations, haptics |
| `ui/screens/` | Progress, Exercises, Start/Routines, Advice, Play, Summary, Today, Weekly plan, Injuries, Settings |
| `tools/gen_body_glb.py` | Regenerates `body.glb` (mannequin mesh + unit sphere) |
| `tools/preview_body.py` | Renders the body + muscle catalog to a PNG for checking the layout without a device |

## Model in short

- **Strain** of a set = reps × weight × muscle share. Bodyweight sets (0 kg) use 60 % of the latest body mass. Cardio = minutes × intensity × 3. Unilateral sides are averaged.
- **Ratio** = session strain ÷ the muscle's ideal strain. The first "Yes, I reached failure" sets the ideal to that session's strain. Until then the ideal is only an estimate and the app never reports an overload.
- **Levels:** Grey (no data), Red (< 60 % of the band, or untrained for more than 14 days), Yellow, Green, Blue (in the 100–120 % band, with a warning near the top), Purple (above the band, resting, or injured).
- **Overload:** 7 days of rest. The band then starts at 80 % and recovers to 100 % over 21 days.
- **Recovery:** 48 h after a hard session, 72 h above about 7 effective sets, 96 h above about 12.
- **Effective sets:** a set counts 1 for muscles with at least a 30 % share and 0.5 for 10–29 % (Pelland 2024). The weekly target is 10–20 sets (Schoenfeld 2017).
