package io.github.kingofflame.tapgo

import android.app.Application

class TapGoApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.billing.start()
    }
}
