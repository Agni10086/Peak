package com.peak.fitness.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.peak.fitness.ui.components.PeakBottomBar
import com.peak.fitness.ui.data.DataScreen
import com.peak.fitness.ui.history.HistoryDetailScreen
import com.peak.fitness.ui.history.HistoryScreen
import com.peak.fitness.ui.home.HomeScreen
import com.peak.fitness.ui.plan.MuscleFullScreen
import com.peak.fitness.ui.plan.PlanDetailScreen
import com.peak.fitness.ui.plan.PlanWeekScreen
import com.peak.fitness.ui.profile.BodyProfileScreen
import com.peak.fitness.ui.profile.ProfileScreen
import com.peak.fitness.ui.profile.TrainingConditionScreen
import com.peak.fitness.ui.settings.SettingsScreen
import com.peak.fitness.ui.update.AboutScreen
import com.peak.fitness.ui.wizard.WizardScreen
import com.peak.fitness.ui.workout.SummaryScreen
import com.peak.fitness.ui.workout.WorkoutScreen
import java.time.LocalDate

object Dest {
    const val HOME = "home"
    const val PLAN = "plan"
    const val HISTORY = "history"
    const val PROFILE = "profile"

    const val SETTINGS = "settings"
    const val DATA = "data"
    const val ABOUT = "about"
    const val PROFILE_BODY = "profileBody"
    const val PROFILE_TRAINING = "profileTraining"

    const val PLAN_DETAIL = "planDetail/{date}"
    const val HISTORY_DETAIL = "historyDetail/{sessionId}"
    const val WIZARD = "wizard/{date}"
    const val WORKOUT = "workout/{date}"
    const val SUMMARY = "summary/{date}"
    const val MUSCLE_FULL = "muscle/{date}"

    fun planDetail(date: String) = "planDetail/$date"
    fun historyDetail(sessionId: Long) = "historyDetail/$sessionId"
    fun wizard(date: String) = "wizard/$date"
    fun workout(date: String) = "workout/$date"
    fun summary(date: String) = "summary/$date"
    fun muscleFull(date: String) = "muscle/$date"
}

/** 全屏流程：这些页面不显示底部 Tab（PRD 2.3 导航规则）。 */
private val FullScreenRoutes = setOf(Dest.WORKOUT, Dest.WIZARD, Dest.SUMMARY, Dest.MUSCLE_FULL)

@Composable
fun PeakNavHost() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val today = LocalDate.now().toString()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (currentRoute !in FullScreenRoutes) {
                PeakBottomBar(
                    currentRoute = currentRoute,
                    onSelect = { route ->
                        if (route != currentRoute) {
                            navController.navigate(route) {
                                popUpTo(Dest.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                )
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Dest.HOME,
            modifier = Modifier.padding(padding)
        ) {
            composable(Dest.HOME) {
                HomeScreen(
                    onStartWorkout = { navController.navigate(Dest.workout(today)) },
                    onOpenPlanDetail = { navController.navigate(Dest.planDetail(today)) },
                    onGenerate = { navController.navigate(Dest.wizard(today)) },
                    onOpenSettings = { navController.navigate(Dest.SETTINGS) },
                    onOpenMuscleFull = { navController.navigate(Dest.muscleFull(today)) }
                )
            }
            composable(Dest.PLAN) {
                PlanWeekScreen(
                    onOpenDetail = { date -> navController.navigate(Dest.planDetail(date)) },
                    onGenerate = { date -> navController.navigate(Dest.wizard(date)) }
                )
            }
            composable(Dest.HISTORY) {
                HistoryScreen(onOpenDetail = { id -> navController.navigate(Dest.historyDetail(id)) })
            }
            composable(
                route = Dest.HISTORY_DETAIL,
                arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
            ) { entry ->
                HistoryDetailScreen(
                    sessionId = entry.arguments?.getLong("sessionId") ?: 0L,
                    onBack = { navController.popBackStack() },
                    onDeleted = { navController.popBackStack() }
                )
            }
            composable(Dest.PROFILE) {
                ProfileScreen(
                    onOpenBodyProfile = { navController.navigate(Dest.PROFILE_BODY) },
                    onOpenTrainingCondition = { navController.navigate(Dest.PROFILE_TRAINING) },
                    onOpenSettings = { navController.navigate(Dest.SETTINGS) },
                    onOpenData = { navController.navigate(Dest.DATA) },
                    onOpenAbout = { navController.navigate(Dest.ABOUT) }
                )
            }
            composable(Dest.PROFILE_BODY) { BodyProfileScreen(onBack = { navController.popBackStack() }) }
            composable(Dest.PROFILE_TRAINING) { TrainingConditionScreen(onBack = { navController.popBackStack() }) }

            composable(
                route = Dest.PLAN_DETAIL,
                arguments = listOf(navArgument("date") { type = NavType.StringType })
            ) { entry ->
                val date = entry.arguments?.getString("date") ?: today
                PlanDetailScreen(
                    date = date,
                    onBack = { navController.popBackStack() },
                    onStartWorkout = { navController.navigate(Dest.workout(date)) },
                    onRegenerate = { navController.navigate(Dest.wizard(date)) },
                    onOpenMuscleFull = { navController.navigate(Dest.muscleFull(date)) }
                )
            }
            composable(
                route = Dest.MUSCLE_FULL,
                arguments = listOf(navArgument("date") { type = NavType.StringType })
            ) { entry ->
                MuscleFullScreen(
                    date = entry.arguments?.getString("date") ?: today,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                route = Dest.WIZARD,
                arguments = listOf(navArgument("date") { type = NavType.StringType })
            ) { entry ->
                val date = entry.arguments?.getString("date") ?: today
                WizardScreen(
                    date = date,
                    onClose = { navController.popBackStack() },
                    onAdopted = { navController.popBackStack(Dest.HOME, inclusive = false) }
                )
            }
            composable(
                route = Dest.WORKOUT,
                arguments = listOf(navArgument("date") { type = NavType.StringType })
            ) { entry ->
                val date = entry.arguments?.getString("date") ?: today
                WorkoutScreen(
                    date = date,
                    onClose = { navController.popBackStack(Dest.HOME, inclusive = false) },
                    onFinished = {
                        navController.navigate(Dest.summary(date)) {
                            popUpTo(Dest.HOME) { inclusive = false }
                        }
                    }
                )
            }
            composable(
                route = Dest.SUMMARY,
                arguments = listOf(navArgument("date") { type = NavType.StringType })
            ) { entry ->
                SummaryScreen(
                    date = entry.arguments?.getString("date") ?: today,
                    onBackHome = { navController.popBackStack(Dest.HOME, inclusive = false) }
                )
            }
            composable(Dest.SETTINGS) { SettingsScreen(onBack = { navController.popBackStack() }) }
            composable(Dest.DATA) { DataScreen(onBack = { navController.popBackStack() }) }
            composable(Dest.ABOUT) { AboutScreen(onBack = { navController.popBackStack() }) }
        }
    }
}