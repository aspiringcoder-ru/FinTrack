package com.example.security

import android.content.Context
import com.example.data.model.DashboardPeriod

class DashboardPeriodStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): DashboardPeriod =
        DashboardPeriod.safeValueOf(prefs.getString(KEY_PERIOD, null))

    fun save(period: DashboardPeriod) {
        prefs.edit().putString(KEY_PERIOD, period.name).apply()
    }

    companion object {
        private const val PREFS_NAME = "fintrack_dashboard_prefs"
        private const val KEY_PERIOD = "dashboard_period"
    }
}
