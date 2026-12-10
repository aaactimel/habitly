package com.habitly.app

import android.app.Application
import com.habitly.app.data.Repository

class HabitlyApplication : Application() {
    private val clockWarningShown = java.util.concurrent.atomic.AtomicBoolean(false)
    fun claimClockWarning() = clockWarningShown.compareAndSet(false, true)
    val repository by lazy { Repository(this) }
}
