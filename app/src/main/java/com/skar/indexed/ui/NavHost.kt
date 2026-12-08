package com.skar.indexed.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.skar.indexed.editor.EditorScreen
import com.skar.indexed.testmode.TestScreen
import com.skar.indexed.ui.library.ChapterScreen
import com.skar.indexed.ui.library.HomeScreen
import com.skar.indexed.ui.library.SearchScreen
import com.skar.indexed.ui.library.SubjectScreen
import com.skar.indexed.ui.settings.SettingsScreen
import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable object SearchRoute
@Serializable object SettingsRoute
@Serializable data class SubjectRoute(val subjectId: Long)
@Serializable data class ChapterRoute(val chapterId: Long)
@Serializable data class CardRoute(val cardId: Long)
@Serializable data class TestRoute(val chapterIds: String, val onlyStillLearning: Boolean, val shuffle: Boolean)

fun TestRoute.ids(): List<Long> = chapterIds.split(',').mapNotNull { it.toLongOrNull() }

private fun NavHostController.startTest(ids: List<Long>, only: Boolean, shuffle: Boolean) =
    navigate(TestRoute(ids.joinToString(","), only, shuffle))

private fun NavHostController.up() {
    if (previousBackStackEntry != null) popBackStack()
}

@Composable
fun IndexedNavHost(nav: NavHostController = rememberNavController()) {
    // SKAR spec section 6: no screen transition animations.
    NavHost(
        navController = nav,
        startDestination = HomeRoute,
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
        popEnterTransition = { EnterTransition.None },
        popExitTransition = { ExitTransition.None },
    ) {
        composable<HomeRoute> {
            HomeScreen(
                openSubject = { nav.navigate(SubjectRoute(it)) },
                openSearch = { nav.navigate(SearchRoute) },
                openSettings = { nav.navigate(SettingsRoute) },
            )
        }
        composable<SearchRoute> {
            SearchScreen(back = nav::up, openCard = { nav.navigate(CardRoute(it)) })
        }
        composable<SettingsRoute> { SettingsScreen(back = nav::up) }
        composable<SubjectRoute> { entry ->
            val r = entry.toRoute<SubjectRoute>()
            SubjectScreen(
                subjectId = r.subjectId,
                back = nav::up,
                openChapter = { nav.navigate(ChapterRoute(it)) },
                startTest = nav::startTest,
            )
        }
        composable<ChapterRoute> { entry ->
            val r = entry.toRoute<ChapterRoute>()
            ChapterScreen(
                chapterId = r.chapterId,
                back = nav::up,
                openCard = { nav.navigate(CardRoute(it)) },
                startTest = nav::startTest,
            )
        }
        composable<CardRoute> { entry ->
            val r = entry.toRoute<CardRoute>()
            EditorScreen(
                cardId = r.cardId,
                back = nav::up,
                openCard = { id ->
                    nav.navigate(CardRoute(id)) { popUpTo<CardRoute> { inclusive = true } }
                },
            )
        }
        composable<TestRoute> { entry ->
            val r = entry.toRoute<TestRoute>()
            TestScreen(
                chapterIds = r.ids(),
                onlyStillLearning = r.onlyStillLearning,
                shuffle = r.shuffle,
                back = nav::up,
                retestStillLearning = {
                    nav.navigate(TestRoute(r.chapterIds, true, r.shuffle)) { popUpTo<TestRoute> { inclusive = true } }
                },
            )
        }
    }
}
