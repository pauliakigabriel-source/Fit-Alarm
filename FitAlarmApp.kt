package com.fitalarm.app

import android.app.Application
import android.content.Context
import com.fitalarm.app.alarm.AlarmScheduler
import com.fitalarm.app.alarm.Notifier
import com.fitalarm.app.data.AppDatabase
import com.fitalarm.app.data.FitRepository
import com.fitalarm.app.data.RingPrefs

class AppContainer(app: Application) {
    val database: AppDatabase = AppDatabase.build(app)
    val scheduler = AlarmScheduler(app)
    val repository = FitRepository(database, scheduler)
    val ringPrefs = RingPrefs(app)
}

class FitAlarmApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifier.ensureChannels(this)
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as FitAlarmApp).container
