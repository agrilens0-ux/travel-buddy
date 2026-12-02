package com.travelbuddy.sitelab

import android.app.Application

class LabApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SearchManager.init(this)
    }
}
