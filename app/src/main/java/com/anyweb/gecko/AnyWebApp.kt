package com.anyweb.gecko

import android.app.Application

class AnyWebApp : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: AnyWebApp
            private set
    }
}
