package com.anyweb.gecko.di

import android.content.Context
import com.anyweb.gecko.data.db.AnyWebDatabase
import com.anyweb.gecko.data.prefs.AppPreferences
import com.anyweb.gecko.data.repo.WebAppRepository

/**
 * Manual service locator. Keeps the build free of Hilt/KSP processors beyond Room.
 */
object AppGraph {

    @Volatile
    private var repository: WebAppRepository? = null

    @Volatile
    private var preferences: AppPreferences? = null

    fun repository(context: Context): WebAppRepository =
        repository ?: synchronized(this) {
            repository ?: WebAppRepository(AnyWebDatabase.get(context)).also { repository = it }
        }

    fun preferences(context: Context): AppPreferences =
        preferences ?: synchronized(this) {
            preferences ?: AppPreferences(context.applicationContext).also { preferences = it }
        }
}
