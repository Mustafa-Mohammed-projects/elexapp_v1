package com.kam3ikaze.electronics.data

import android.content.Context

/** تخزين خفيف: الدروس المكتملة وآخر دائرة وآخر لوحة PCB. */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("kz", Context.MODE_PRIVATE)

    fun completed(): Set<Int> =
        (sp.getString("done", "") ?: "").split(",").mapNotNull { it.toIntOrNull() }.toSet()

    fun setCompleted(n: Int, done: Boolean) {
        val s = completed().toMutableSet()
        if (done) s.add(n) else s.remove(n)
        sp.edit().putString("done", s.joinToString(",")).apply()
    }

    var lastLesson: Int
        get() = sp.getInt("last", 0)
        set(v) { sp.edit().putInt("last", v).apply() }

    var circuit: String
        get() = sp.getString("circuit", "") ?: ""
        set(v) { sp.edit().putString("circuit", v).apply() }

    var pcb: String
        get() = sp.getString("pcb", "") ?: ""
        set(v) { sp.edit().putString("pcb", v).apply() }
}
