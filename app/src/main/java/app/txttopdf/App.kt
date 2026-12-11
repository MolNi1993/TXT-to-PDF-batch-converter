package app.txttopdf

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        DebugLog.init(this)
        DebugLog.log("App process started")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            DebugLog.log("Uncaught exception in thread ${thread.name}", error)
            DebugLog.close()
            previous?.uncaughtException(thread, error)
        }
    }
}
