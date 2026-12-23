package com.calmtv.app.ui

import android.net.Uri
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.calmtv.app.CalmApp
import com.calmtv.app.Session
import com.calmtv.app.data.Repository

@Composable
fun CalmTvApp() {
    val session by CalmApp.instance.session.collectAsStateWithLifecycle()
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (val s = session) {
            Session.Loading -> {}
            Session.NoAccount -> AccountEditor(existing = null, onBack = null, onSaved = {})
            is Session.Ready -> key(s.repo.account) { MainNav(s.repo) }
        }
    }
}

@Composable
private fun MainNav(repo: Repository) {
    val nav = rememberNavController()
    val accounts by CalmApp.instance.store.accounts.collectAsStateWithLifecycle(emptyList())
    val actions = HomeActions(
        openMovie = { id, name -> nav.navigate("movie/$id?name=${Uri.encode(name)}") },
        openSeries = { id, name -> nav.navigate("series/$id?name=${Uri.encode(name)}") },
        openSearch = { nav.navigate("search") },
        openAccounts = { nav.navigate("accounts") },
    )
    val nameArg = listOf(navArgument("name") { type = NavType.StringType; defaultValue = "" })

    NavHost(
        navController = nav,
        startDestination = "home",
        enterTransition = { fadeIn() },
        exitTransition = { fadeOut() },
    ) {
        composable("home") { HomeScreen(repo, actions) }
        composable("search") { SearchScreen(repo, actions, onBack = { nav.popBackStack() }) }
        composable("movie/{id}?name={name}", nameArg) { e ->
            MovieScreen(repo, e.arguments?.getString("id").orEmpty(), e.arguments?.getString("name").orEmpty(), onBack = { nav.popBackStack() })
        }
        composable("series/{id}?name={name}", nameArg) { e ->
            SeriesScreen(repo, e.arguments?.getString("id").orEmpty(), e.arguments?.getString("name").orEmpty(), onBack = { nav.popBackStack() })
        }
        composable("accounts") {
            AccountsScreen(
                activeId = repo.account.id,
                onBack = { nav.popBackStack() },
                onAdd = { nav.navigate("account/new") },
                onEdit = { id -> nav.navigate("account/edit/$id") },
            )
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
