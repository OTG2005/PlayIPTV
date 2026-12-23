package com.calmtv.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.calmtv.app.data.Look
import com.calmtv.app.data.Net
import com.calmtv.app.data.Repository
import com.calmtv.app.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Repository state for the UI: still loading from disk, no account yet, or ready. */
sealed interface Session {
    data object Loading : Session
    data object NoAccount : Session
    data class Ready(val repo: Repository) : Session
}

class CalmApp : Application(), SingletonImageLoader.Factory {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    lateinit var store: Store
        private set
    lateinit var session: StateFlow<Session>
        private set

    /** Background and theme; null until read from disk. */
    lateinit var look: StateFlow<Look?>
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        store = Store(this)
        look = store.look.stateIn(appScope, SharingStarted.Eagerly, null)
        session = store.activeAccount
            .map { acc -> if (acc == null) Session.NoAccount else Session.Ready(Repository(acc)) }
            .stateIn(appScope, SharingStarted.Eagerly, Session.Loading)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { Net.client })) }
            .crossfade(true)
            .build()

    companion object {
        lateinit var instance: CalmApp
            private set
    }
}
