package com.cavylife

import android.app.Application

class App : Application() {
    lateinit var store: Store
    @Volatile var foreground = false // the app is on screen (rest alarm beeps in the app instead)

    override fun onCreate() {
        super.onCreate()
        instance = this
        speak(localized().resources.configuration.locales[0])
        Crashes.install()
        store = Store(filesDir)
        Alarms.channels(this)
        store.onChange = { refresh() }
        Thread { ExDb.all(this); FoodDb.baseKeys(this); ShopDb.warm(this) }.start() // parse the exercise, food and shop lists off the main thread
        refresh()
        if (store.state.value.settings.backupTree != null) Backups.schedule(this)
        Crashes.guard { DriveSync.schedulePc(this) }
        // Any screen (main app, water/eat popups) leaving: everything on disk before Android may close the app.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityPaused(a: android.app.Activity) = store.flush()
            override fun onActivityCreated(a: android.app.Activity, b: android.os.Bundle?) {}
            override fun onActivityStarted(a: android.app.Activity) { if (a is MainActivity) Crashes.guard { DriveSync.schedulePc(this@App, now = true) } }
            override fun onActivityResumed(a: android.app.Activity) {}
            override fun onActivityStopped(a: android.app.Activity) {}
            override fun onActivitySaveInstanceState(a: android.app.Activity, b: android.os.Bundle) {}
            override fun onActivityDestroyed(a: android.app.Activity) {}
        })
    }

    /** Everything outside the app that mirrors the state: alarm, live notification, widgets. */
    fun refresh() {
        val s = store.state.value
        Crashes.guard { Alarms.reschedule(this) }
        Crashes.guard { LiveNotification.update(this, s) }
        Crashes.guard { updateWidgets(this) }
        Crashes.guard { DriveSync.schedule(this) } // Drive auto-sync on: save about a minute after the last change
    }

    companion object {
        lateinit var instance: App
        val store get() = instance.store
    }
}
