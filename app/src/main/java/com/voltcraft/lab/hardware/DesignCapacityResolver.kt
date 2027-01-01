package com.voltcraft.lab.hardware

import android.annotation.SuppressLint
import android.content.Context
import kotlin.math.roundToInt

/**
 * Attempts to pre-seed battery design capacity via hidden PowerProfile reflection.
 * Falls back cleanly to null if restricted on newer Android builds or OEM ROMs.
 */
object DesignCapacityResolver {

    @SuppressLint("PrivateApi")
    fun resolveDesignCapacityMah(context: Context): Int? {
        return runCatching {
            val profileClass = Class.forName("com.android.internal.os.PowerProfile")
            val ctor = profileClass.getConstructor(Context::class.java)
            val profile = ctor.newInstance(context.applicationContext)
            val method = profileClass.getMethod("getBatteryCapacity")
            val capacity = (method.invoke(profile) as? Double)?.roundToInt() ?: return@runCatching null
            if (capacity in 1500..15000) capacity else null
        }.getOrNull()
    }
}
