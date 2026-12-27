package com.andrerinas.openheadunit.vehicle

import android.content.Context
import android.os.SystemClock
import com.andrerinas.openheadunit.utils.AppLog

/**
 * The ECARX car API of the head unit, reached by reflection: it is on the car's boot class path, and no
 * vendor code is bundled. Used only to read settings and to send guidance.
 */
internal object ZeekrCar {
    private const val DIM = "com.ecarx.xui.adaptapi.diminteraction.DimInteraction"
    private const val CAR = "com.ecarx.xui.adaptapi.car.Car"
    private const val FUNCTION = "com.ecarx.xui.adaptapi.car.base.ICarFunction"
    private const val SENSOR = "com.ecarx.xui.adaptapi.car.sensor.ISensor"
    private const val RETRY_MS = 10_000L

    /** The whole car: the zone the stock navigation sends guidance to. */
    private const val ZONE_GLOBAL = Int.MIN_VALUE

    val present: Boolean by lazy { runCatching { Class.forName(DIM) }.isSuccess }

    private var function: Any? = null
    private var functionAskedAt = 0L
    private var sensors: Any? = null
    private var sensorsAskedAt = 0L
    private var dim: Any? = null
    private var dimAskedAt = 0L
    private val failed = HashSet<String>()

    /** An integer car setting, or null when it cannot be read. */
    fun value(context: Context, id: Int): Int? {
        val f = carFunction(context) ?: return null
        return attempt("reading") {
            Class.forName(FUNCTION).getMethod("getFunctionValue", Int::class.javaPrimitiveType).invoke(f, id) as? Int
        }
    }

    /** The last value of a car sensor, or null when it cannot be read. */
    fun sensor(context: Context, id: Int): Float? {
        val s = carSensors(context) ?: return null
        return attempt("sensor $id") {
            Class.forName(SENSOR).getMethod("getSensorLatestValue", Int::class.javaPrimitiveType).invoke(s, id) as? Float
        }
    }

    /** Sends [value] to the whole car; false when the car did not take it. */
    fun send(context: Context, id: Int, value: String): Boolean {
        val f = carFunction(context) ?: return false
        return attempt("sending $id") {
            f.javaClass.getMethod("setBytesFunctionValue", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
                ByteArray::class.java).invoke(f, id, ZONE_GLOBAL, value.toByteArray(Charsets.UTF_8)) != false
        } ?: false
    }

    /** The dashboard and HUD service, or null. The service may come up after the app, so it is asked again. */
    @Synchronized fun dim(context: Context): Any? {
        dim?.let { return it }
        if (!present || !due(dimAskedAt)) return null
        dimAskedAt = SystemClock.elapsedRealtime()
        dim = attempt("DimInteraction") {
            Class.forName(DIM).getMethod("create", Context::class.java).invoke(null, context.applicationContext)
        }
        return dim
    }

    @Synchronized private fun carFunction(context: Context): Any? {
        function?.let { return it }
        if (!present || !due(functionAskedAt)) return null
        functionAskedAt = SystemClock.elapsedRealtime()
        function = attempt("ICarFunction") {
            val car = Class.forName(CAR).getMethod("create", Context::class.java).invoke(null, context.applicationContext)
            car?.javaClass?.getMethod("getICarFunction")?.invoke(car)
        }
        return function
    }

    @Synchronized private fun carSensors(context: Context): Any? {
        sensors?.let { return it }
        if (!present || !due(sensorsAskedAt)) return null
        sensorsAskedAt = SystemClock.elapsedRealtime()
        sensors = attempt("ISensor") {
            val car = Class.forName(CAR).getMethod("create", Context::class.java).invoke(null, context.applicationContext)
            car?.let { Class.forName("com.ecarx.xui.adaptapi.car.ICar").getMethod("getSensorManager").invoke(it) }
        }
        return sensors
    }

    private fun due(askedAt: Long) = askedAt == 0L || SystemClock.elapsedRealtime() - askedAt >= RETRY_MS

    /** Runs [block]; a failure is logged once per [what], by class name only. */
    fun <T> attempt(what: String, block: () -> T?): T? = try {
        block()
    } catch (error: Throwable) {
        val cause = (error as? java.lang.reflect.InvocationTargetException)?.targetException ?: error
        val line = "$what failed (${cause.javaClass.simpleName})"
        if (synchronized(failed) { failed.add(line) }) AppLog.w("ZeekrCar: $line. Repeats are not logged.")
        null
    }
}
