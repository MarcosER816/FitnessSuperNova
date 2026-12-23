package com.fitnesssupernova.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitnesssupernova.ui.components.pressable
import com.fitnesssupernova.ui.screens.AdviceScreen
import com.fitnesssupernova.ui.screens.AvatarScreen
import com.fitnesssupernova.ui.screens.ExerciseDetailScreen
import com.fitnesssupernova.ui.screens.ExerciseImportScreen
import com.fitnesssupernova.ui.screens.MovementScreen
import com.fitnesssupernova.ui.screens.ExerciseInfoScreen
import com.fitnesssupernova.ui.screens.ExerciseMusclesScreen
import com.fitnesssupernova.ui.screens.ExercisePickerScreen
import com.fitnesssupernova.ui.screens.ExercisesHome
import com.fitnesssupernova.ui.screens.InjuriesScreen
import com.fitnesssupernova.ui.screens.EquipmentListScreen
import com.fitnesssupernova.ui.screens.EquipmentEditScreen
import com.fitnesssupernova.ui.screens.MuscleDetailScreen
import com.fitnesssupernova.ui.screens.PlayScreen
import com.fitnesssupernova.ui.screens.ProgressHome
import com.fitnesssupernova.ui.screens.RoutineEditScreen
import com.fitnesssupernova.ui.screens.RoutineImportScreen
import com.fitnesssupernova.ui.screens.RoutineInfoScreen
import com.fitnesssupernova.ui.screens.SettingsHome
import com.fitnesssupernova.ui.screens.StartHome
import com.fitnesssupernova.ui.screens.SummaryScreen
import com.fitnesssupernova.ui.screens.TodayScreen
import com.fitnesssupernova.ui.screens.WeeklyPlanScreen

@Composable
fun App(state: AppState) {
    val data by state.repo.data.collectAsStateWithLifecycle()
    SupernovaTheme(data.prefs.colors) {
        CompositionLocalProvider(LocalApp provides state) {
            val nav = state.nav
            val p = LocalPalette.current
            BackHandler(enabled = nav.canPop || nav.tab != Tab.PROGRESS) {
                if (!nav.pop()) nav.switchTab(Tab.PROGRESS)
            }
            val holder = rememberSaveableStateHolder()
            val current = nav.current
            Column(Modifier.fillMaxSize().background(p.background)) {
                Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding()) {
                    AnimatedContent(
                        targetState = current,
                        contentKey = { it.key },
                        transitionSpec = {
                            when (nav.direction) {
                                1 -> (slideInHorizontally(tween(280)) { it / 3 } + fadeIn(tween(220))) togetherWith
                                    (slideOutHorizontally(tween(280)) { -it / 6 } + fadeOut(tween(180)))
                                -1 -> (slideInHorizontally(tween(280)) { -it / 6 } + fadeIn(tween(220))) togetherWith
                                    (slideOutHorizontally(tween(280)) { it / 3 } + fadeOut(tween(180)))
                                else -> (fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.97f)) togetherWith fadeOut(tween(150))
                            }
                        },
                        label = "nav",
                    ) { route ->
                        holder.SaveableStateProvider(route.key) { RouteContent(route) }
                    }
                    NoticeHost(state.notices, Modifier.align(Alignment.BottomCenter).then(if (current.fullScreen) Modifier.navigationBarsPadding() else Modifier))
                }
                AnimatedVisibility(
                    visible = !current.fullScreen,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                ) { BottomBar(nav) }
            }
        }
    }
}

@Composable
private fun BottomBar(nav: Navigator) {
    val p = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().background(p.surface).navigationBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { t ->
            val selected = nav.tab == t
            val scale by animateFloatAsState(if (selected) 1.1f else 1f, label = "tab")
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).pressable { nav.switchTab(t) }.padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(if (selected) p.accent.copy(alpha = 0.25f) else p.surface)
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                ) {
                    Icon(t.icon, t.label, tint = if (selected) p.text else p.textDim,
                        modifier = Modifier.size(22.dp).graphicsLayer { scaleX = scale; scaleY = scale })
                }
                Text(t.label, color = if (selected) p.text else p.textDim, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun RouteContent(route: Route) {
    when (route) {
        is Route.Home -> when (route.tab) {
            Tab.PROGRESS -> ProgressHome()
            Tab.START -> StartHome()
            Tab.EXERCISES -> ExercisesHome()
            Tab.SETTINGS -> SettingsHome()
        }
        is Route.MuscleDetail -> MuscleDetailScreen(route.muscleId)
        is Route.ExerciseDetail -> ExerciseDetailScreen(route.exerciseId)
        is Route.ExerciseInfo -> ExerciseInfoScreen(route)
        is Route.ExerciseMuscles -> ExerciseMusclesScreen(route)
        is Route.ExerciseImport -> ExerciseImportScreen()
        is Route.ExerciseMovement -> MovementScreen(route)
        is Route.ExercisePicker -> ExercisePickerScreen(route)
        is Route.RoutineInfo -> RoutineInfoScreen(route)
        is Route.RoutineEdit -> RoutineEditScreen(route)
        is Route.RoutineImport -> RoutineImportScreen()
        is Route.Advice -> AdviceScreen(route)
        is Route.Play -> PlayScreen()
        is Route.Summary -> SummaryScreen(route)
        is Route.WeeklyPlan -> WeeklyPlanScreen()
        is Route.Injuries -> InjuriesScreen()
        is Route.EquipmentList -> EquipmentListScreen()
        is Route.EquipmentEdit -> EquipmentEditScreen(route)
        is Route.Today -> TodayScreen()
        is Route.Avatar -> AvatarScreen()
    }
}
