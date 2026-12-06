package app.lutusplay.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

/**
 * Single DataStore instance shared by every store in the app. Declaring a second
 * `preferencesDataStore` delegate over the same name would crash at runtime.
 */
internal val Context.lutusPlayDataStore: DataStore<Preferences> by preferencesDataStore(name = "lutusplay")
