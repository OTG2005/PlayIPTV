package com.calmtv.app.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "calmtv")

/** Accounts, favorites and watch progress, stored as small JSON lists in DataStore. */
class Store(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val accountsKey = stringPreferencesKey("accounts")
    private val activeKey = stringPreferencesKey("active_account")
    private fun favKey(accountId: String) = stringPreferencesKey("fav_$accountId")
    private fun progressKey(accountId: String) = stringPreferencesKey("progress_$accountId")

    private val accountList = ListSerializer(Account.serializer())
    private val itemList = ListSerializer(SavedItem.serializer())

    private fun Preferences.accounts(): List<Account> =
        this[accountsKey]?.let { runCatching { json.decodeFromString(accountList, it) }.getOrNull() } ?: emptyList()

    private fun Preferences.items(key: Preferences.Key<String>): List<SavedItem> =
        this[key]?.let { runCatching { json.decodeFromString(itemList, it) }.getOrNull() } ?: emptyList()

    private fun MutablePreferences.putItems(key: Preferences.Key<String>, items: List<SavedItem>) {
        this[key] = json.encodeToString(itemList, items)
    }

    val accounts: Flow<List<Account>> = context.dataStore.data.map { it.accounts() }.distinctUntilChanged()

    val activeAccount: Flow<Account?> = context.dataStore.data.map { p ->
        val list = p.accounts()
        list.firstOrNull { it.id == p[activeKey] } ?: list.firstOrNull()
    }.distinctUntilChanged()

    suspend fun saveAccount(account: Account, makeActive: Boolean = true) {
        context.dataStore.edit { p ->
            val list = p.accounts().filterNot { it.id == account.id } + account
            p[accountsKey] = json.encodeToString(accountList, list)
            if (makeActive) p[activeKey] = account.id
        }
    }

    suspend fun setActive(accountId: String) {
        context.dataStore.edit { it[activeKey] = accountId }
    }

    suspend fun removeAccount(accountId: String) {
        context.dataStore.edit { p ->
            p[accountsKey] = json.encodeToString(accountList, p.accounts().filterNot { it.id == accountId })
            p.remove(favKey(accountId))
            p.remove(progressKey(accountId))
            if (p[activeKey] == accountId) p.remove(activeKey)
        }
    }

    // ---------- favorites ----------

    fun favorites(accountId: String): Flow<List<SavedItem>> =
        context.dataStore.data.map { it.items(favKey(accountId)) }.distinctUntilChanged()

    suspend fun toggleFavorite(accountId: String, item: SavedItem) {
        context.dataStore.edit { p ->
            val list = p.items(favKey(accountId))
            val next = if (list.any { it.key == item.key }) list.filterNot { it.key == item.key }
            else listOf(item.copy(updatedAt = System.currentTimeMillis())) + list
            p.putItems(favKey(accountId), next)
        }
    }

    // ---------- watch progress ----------

    fun progress(accountId: String): Flow<List<SavedItem>> =
        context.dataStore.data.map { p -> p.items(progressKey(accountId)).sortedByDescending { it.updatedAt } }
            .distinctUntilChanged()

    /** Saves a position; items watched to (almost) the end drop out of Continue watching. */
    suspend fun saveProgress(accountId: String, item: SavedItem) {
        context.dataStore.edit { p ->
            val others = p.items(progressKey(accountId)).filterNot { it.key == item.key }
            val finished = item.duration > 0 && item.position > item.duration * 0.95
            val tooShort = item.position < 15_000
            val next = if (finished || tooShort) others
            else (listOf(item.copy(updatedAt = System.currentTimeMillis())) + others).take(60)
            p.putItems(progressKey(accountId), next)
        }
    }
}
