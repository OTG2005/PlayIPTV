package com.calmtv.app.ui

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.calmtv.app.CalmApp
import com.calmtv.app.Session
import com.calmtv.app.data.Look
import com.calmtv.app.data.Repository
import com.calmtv.app.ui.theme.Velvet
import com.calmtv.app.ui.theme.velvetWallpaper

/** All pages are transparent and share this one wallpaper. */
@Composable
fun CalmTvApp(look: Look) {
    val session by CalmApp.instance.session.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        // In a layer of its own, the wallpaper is painted once and reused while pages scroll over it.
        Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.velvetWallpaper(look.texture, Velvet.colors))
        when (val s = session) {
            Session.Loading -> {}
            Session.NoAccount -> AccountEditor(existing = null, onBack = null, onSaved = {})
            is Session.Ready -> key(s.repo.account) { MainNav(s.repo, look) }
        }
    }
}

@Composable
private fun MainNav(repo: Repository, look: Look) {
    val nav = rememberNavController()
    val accounts by CalmApp.instance.store.accounts.collectAsStateWithLifecycle(emptyList())
    val actions = HomeActions(
        openMovie = { id, name -> nav.navigate("movie/$id?name=${Uri.encode(name)}") },
        openSeries = { id, name -> nav.navigate("series/$id?name=${Uri.encode(name)}") },
        addAccount = { nav.navigate("account/new") },
        editAccount = { id -> nav.navigate("account/edit/$id") },
    )
    val nameArg = listOf(navArgument("name") { type = NavType.StringType; defaultValue = "" })

    NavHost(
        navController = nav,
        startDestination = "home",
        // One page fades out before the next fades in: they are see-through and would overlap.
        enterTransition = { fadeIn(tween(180, delayMillis = 90)) },
        exitTransition = { fadeOut(tween(90)) },
    ) {
        composable("home") { HomeScreen(repo, look, actions) }
        composable("movie/{id}?name={name}", nameArg) { e ->
            MovieScreen(repo, e.arguments?.getString("id").orEmpty(), e.arguments?.getString("name").orEmpty(), onBack = { nav.popBackStack() })
        }
        composable("series/{id}?name={name}", nameArg) { e ->
            SeriesScreen(repo, e.arguments?.getString("id").orEmpty(), e.arguments?.getString("name").orEmpty(), onBack = { nav.popBackStack() })
        }
        composable("account/new") {
            AccountEditor(existing = null, onBack = { nav.popBackStack() }, onSaved = { nav.popBackStack("home", false) })
        }
        composable("account/edit/{id}") { e ->
            val acc = accounts.firstOrNull { it.id == e.arguments?.getString("id") }
            if (acc != null) {
                AccountEditor(existing = acc, onBack = { nav.popBackStack() }, onSaved = { nav.popBackStack("home", false) })
            }
        }
    }
}
