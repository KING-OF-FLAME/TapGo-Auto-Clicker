package io.github.kingofflame.tapgo.automation

import android.content.Context
import android.os.BatteryManager
import io.github.kingofflame.tapgo.core.engine.RunEnvironment
import java.time.ZoneId

/** Clock and battery for stop rules. Battery comes from BatteryManager; no permission needed. */
class AndroidRunEnvironment(context: Context) : RunEnvironment {
    private val battery = context.getSystemService(BatteryManager::class.java)

    override fun nowMs(): Long = System.currentTimeMillis()

    override fun zone(): ZoneId = ZoneId.systemDefault()

    override fun batteryPercent(): Int? =
        battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }

    override fun isCharging(): Boolean = battery?.isCharging == true
}
