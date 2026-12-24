package com.fitnesssupernova

import com.fitnesssupernova.ui.undoable
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.fitnesssupernova.data.AppData
import com.fitnesssupernova.data.DoneSet
import com.fitnesssupernova.data.Entry
import com.fitnesssupernova.data.PLAN_REST
import com.fitnesssupernova.data.Routine
import com.fitnesssupernova.data.RoutineItem
import com.fitnesssupernova.data.SetPlan
import com.fitnesssupernova.data.Repository
import com.fitnesssupernova.data.Session
import com.fitnesssupernova.data.Severity
import com.fitnesssupernova.data.Stat
import com.fitnesssupernova.engine.DAY
import com.fitnesssupernova.engine.Engine
import com.fitnesssupernova.gl.Body3DConfig
import com.fitnesssupernova.ui.App
import com.fitnesssupernova.ui.AppState
import com.fitnesssupernova.ui.Route
import com.fitnesssupernova.ui.Tab
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Drives the whole UI on the JVM: composes every screen and runs workouts end to end through
 * play mode and the summary. Set SCREENSHOT_DIR to also write a PNG of every screen.
 * The 3D body is a stand-in here (no OpenGL on the JVM); tools/emulator_shots.sh shows the real one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h1300dp-xhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val outDir = System.getenv("SCREENSHOT_DIR")?.let { File(it).apply { mkdirs() } }

    private fun shot(name: String) {
        rule.waitForIdle()
        val dir = outDir ?: return
        // draw the window in software (captureToImage waits for a hardware frame that never comes here)
        val bmp = rule.runOnIdle {
            val v = rule.activity.window.decorView
            Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Six weeks of arms/back/legs/abs/grip history so the screens have something to show. */
    private fun withHistory(d0: AppData): AppData {
        var d = d0.copy(stats = listOf(Stat(System.currentTimeMillis() - 30 * DAY, 82.0, 180.0), Stat(System.currentTimeMillis() - DAY, 80.5, 180.0)))
        val now = System.currentTimeMillis()
        val order = listOf("seed_r_arms", "seed_r_back", "seed_r_legs", "seed_r_abs", "seed_r_grip")
        var t = now - 42 * DAY
        var k = 0
        while (t < now - DAY) {
            val r = d.routine(order[k % order.size])!!
            val bump = 1 + (k / 4) * 0.025 // +2.5 % per cycle
            val entries = r.items.map { item ->
                val ex = d.exercise(item.exerciseId)!!
                if (item.sets.isEmpty()) Entry(ex.id, item, minutes = item.minutes + k % 3, intensity = item.intensity, kmh = item.kmh)
                else Entry(ex.id, item, sets = item.sets.flatMap { s ->
                    val w = if (s.weight > 0) Math.round(s.weight * bump / 2.5) * 2.5 else 0.0
                    if (ex.unilateral) listOf(DoneSet(s.reps, w, "L"), DoneSet(s.reps, w, "R")) else listOf(DoneSet(s.reps, w))
                })
            }
            val draft = Session("h$k", r.id, r.title, t - 3600_000, t, entries)
            val yes = if (k < 4) Engine.sessionStrain(d, entries).first.keys else emptySet()
            d = Engine.commit(d, draft, yes, t).data
            t += 2 * DAY
            k++
        }
        return d.copy(
            injuries = mapOf("bic" to Severity.MILD, "bf" to Severity.MODERATE),
            weekPlan = listOf("seed_r_arms", PLAN_REST, "seed_r_back", "seed_r_abs", "seed_r_legs", "seed_r_grip", PLAN_REST),
        )
    }

    private fun lift(id: String, reps: Int, weight: Double) = RoutineItem(id, sets = List(3) { SetPlan(reps, weight) })

    @Test fun allScreens() {
        Body3DConfig.enabled = false
        val ctx = RuntimeEnvironment.getApplication()
        File(ctx.filesDir, "fitnesssupernova.json").delete()
        val state = AppState(Repository(ctx))
        state.repo.update { withHistory(it) }
        rule.setContent { App(state) }
        val nav = state.nav

        shot("01_progress")
        nav.push(Route.MuscleDetail("pecs")); shot("02_muscle_detail"); nav.pop()
        nav.push(Route.Today()); shot("03_today"); nav.pop()

        nav.switchTab(Tab.EXERCISES); shot("04_exercises")
        nav.push(Route.ExerciseDetail("seed_bench")); shot("05_exercise_detail")
        nav.push(Route.ExerciseMuscles("seed_bench")); shot("06_muscle_editor"); nav.pop()
        nav.push(Route.ExerciseMovement("seed_bench")); shot("06b_movement_editor"); nav.pop(); nav.pop()
        nav.push(Route.ExerciseInfo(null)); shot("07_exercise_info"); nav.pop()
        nav.push(Route.ExerciseImport()); shot("08_exercise_import"); nav.pop()

        nav.switchTab(Tab.SETTINGS); shot("09_settings")
        nav.push(Route.WeeklyPlan()); shot("10_weekly_plan"); nav.pop()
        nav.push(Route.Injuries()); shot("11_injuries"); nav.pop()
        // the avatar editor's panel, with a state the avatar page reported (tools: see AvatarScreen)
        val avatarState = org.json.JSONObject(javaClass.getResource("/avatar_editor_state.json")!!.readText())
        rule.runOnIdle { com.fitnesssupernova.gl.Avatar.preview(avatarState.getJSONObject("ed").toString(), avatarState.getJSONObject("cat").toString()) }
        nav.push(Route.Avatar()); shot("11a_avatar")
        for (t in listOf("Pose", "Muscles", "Look")) { rule.onNodeWithText(t).performClick(); shot("11a_avatar_${t.lowercase()}") }
        nav.pop()
        rule.runOnIdle { com.fitnesssupernova.gl.Avatar.preview(null, null) }
        state.repo.upsertEquipment(com.fitnesssupernova.data.Equipment("eq_home", "Home rack bar", "barbell", mapOf("barIncluded" to 0.0)))
        state.repo.upsertEquipment(com.fitnesssupernova.data.Equipment("eq_gym", "Gym cable (2:1)", "cable", mapOf("ratio" to 2.0, "high" to 2.4)))
        nav.push(Route.EquipmentList()); shot("11b_equipment"); nav.pop()
        nav.push(Route.EquipmentEdit("eq_gym", "cable")); shot("11c_equipment_edit"); nav.pop()
        nav.push(Route.EquipmentList())
        state.undoable("Deleted \"Home rack bar\"") { state.repo.deleteEquipment("eq_home") }
        shot("11d_undo_message"); nav.pop()

        nav.switchTab(Tab.START); shot("12_start")
        nav.push(Route.RoutineEdit("seed_r_legs")); shot("13_routine_edit"); nav.pop()
        nav.push(Route.RoutineImport()); shot("14_routine_import"); nav.pop()

        // a full workout through the UI (lifts only, so the steps below stay fixed), and a cardio routine
        state.repo.upsertRoutine(Routine("t_pull", "Pull day", "Back, rear delts and biceps.", items = listOf(
            lift("seed_pullup", 8, 0.0), lift("seed_row", 8, 50.0), lift("seed_facepull", 15, 15.0), lift("seed_curl", 10, 12.0))))
        state.repo.upsertRoutine(Routine("t_cardio", "Easy cardio", "Zone 2 run with core finisher.", items = listOf(
            RoutineItem("seed_run", sets = emptyList(), minutes = 25.0, intensity = 5.0, kmh = 9.0), lift("seed_crunch", 15, 20.0))))
        rule.waitForIdle()
        rule.onNodeWithText("Pull day").performScrollTo().performClick()
        rule.waitForIdle()
        if (rule.onAllNodesWithText("Start anyway").fetchSemanticsNodes().isNotEmpty()) {
            shot("15_recovery_dialog")
            rule.onNodeWithText("Start anyway").performClick()
        }
        shot("16_advice")
        rule.onNodeWithText("Apply and start").performClick()
        shot("17_play_lift")
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Set done").performClick()
        rule.mainClock.advanceTimeBy(1500)
        shot("18_play_rest")
        rule.mainClock.autoAdvance = true
        rule.onNodeWithText("Skip rest").performClick()
        rule.onNodeWithText("Set done").performClick(); rule.onNodeWithText("Skip rest").performClick()
        rule.onNodeWithText("Set done").performClick()
        shot("19_add_set")
        rule.onNodeWithText("No, next exercise").performClick()
        rule.onNodeWithText("Skip rest").performClick()
        rule.onNodeWithText("Set done").performClick()
        rule.onNodeWithText("End").performClick()
        shot("20_end_confirm")
        rule.onNodeWithText("End routine").performClick()
        shot("21_summary")
        rule.onNodeWithText("Next: failure check").performClick()
        shot("22_failure_check")
        rule.onNodeWithText("Yes").performClick()
        rule.onNodeWithText("Skip the rest").performClick()
        rule.waitForIdle()
        shot("23_heads_up")
        val before = state.repo.value.sessions.size
        rule.onNodeWithText("Done").performScrollTo().performClick()
        rule.waitForIdle()
        assertTrue(state.repo.value.sessions.last().routineTitle == "Pull day")
        assertTrue(before >= 1 && nav.tab == Tab.PROGRESS)

        // cardio runner
        nav.switchTab(Tab.START)
        rule.onNodeWithText("Easy cardio").performScrollTo().performClick()
        rule.waitForIdle()
        if (rule.onAllNodesWithText("Start anyway").fetchSemanticsNodes().isNotEmpty()) rule.onNodeWithText("Start anyway").performClick()
        rule.onNodeWithText("Ignore and start").performClick()
        shot("24_play_cardio")
        rule.onNodeWithText("End").performClick()
        rule.onNodeWithText("End routine").performClick()
        rule.waitForIdle()
    }
}
