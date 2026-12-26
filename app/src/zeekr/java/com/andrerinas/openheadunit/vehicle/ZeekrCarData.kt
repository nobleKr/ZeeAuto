package com.andrerinas.openheadunit.vehicle

import android.content.Context

/**
 * Reads the car's speed, gear, charge and range once, raw, to find out what the 001 answers and in which
 * units. The numbers of the values are those ZeePlay reads. Nothing is sent to the phone: it limits its
 * functions by speed and gear, so a wrong value would be worse than none.
 */
internal object ZeekrCarData {
    val PERMISSIONS = listOf("android.car.permission.CAR_SPEED", "android.car.permission.CAR_ENERGY")

    private val ANDROID_CAR = listOf("speed" to 291504647, "gear" to 289408000, "charge" to 1610612780, "range" to 1610612745)
    private const val ECARX_SPEED = 1048832
    private const val ECARX_GEAR = 2097664

    fun read(context: Context): List<String> = ecarx(context) + androidCar(context)

    private fun ecarx(context: Context): List<String> = lines("ECARX") {
        val car = Class.forName("com.ecarx.xui.adaptapi.car.Car").getMethod("create", Context::class.java).invoke(null, context)!!
        val sensors = Class.forName("com.ecarx.xui.adaptapi.car.ICar").getMethod("getSensorManager").invoke(car)!!
        val type = Class.forName("com.ecarx.xui.adaptapi.car.sensor.ISensor")
        fun ask(method: String, id: Int) = answer { type.getMethod(method, Int::class.javaPrimitiveType).invoke(sensors, id) }
        listOf("speed" to ask("getSensorLatestValue", ECARX_SPEED) + ", " + ask("isSensorSupported", ECARX_SPEED),
            "gear" to ask("getSensorEvent", ECARX_GEAR) + ", " + ask("isSensorSupported", ECARX_GEAR))
    }

    private fun androidCar(context: Context): List<String> = lines("android.car") {
        val type = Class.forName("android.car.Car")
        val car = type.getMethod("createCar", Context::class.java).invoke(null, context)!!
        try {
            val sensors = type.getMethod("getCarManager", String::class.java).invoke(car, "sensor")!!
            val latest = sensors.javaClass.getMethod("getLatestSensorEvent", Int::class.javaPrimitiveType)
            ANDROID_CAR.map { (name, id) ->
                name to answer {
                    latest.invoke(sensors, id)?.let { event ->
                        val floats = event.javaClass.getField("floatValues").get(event) as? FloatArray
                        val ints = event.javaClass.getField("intValues").get(event) as? IntArray
                        "float=${floats?.joinToString()} int=${ints?.joinToString()}"
                    }
                }
            }
        } finally {
            runCatching { type.getMethod("disconnect").invoke(car) }
        }
    }

    private fun lines(source: String, read: () -> List<Pair<String, String>>): List<String> = try {
        read().map { (name, value) -> "$source $name: $value" }
    } catch (error: Throwable) {
        listOf("$source: ${reason(error)}")
    }

    private fun answer(read: () -> Any?): String = try { read()?.toString() ?: "no value" } catch (error: Throwable) { reason(error) }

    /** By class name only: a vendor's message may quote more than the value. */
    private fun reason(error: Throwable): String =
        ((error as? java.lang.reflect.InvocationTargetException)?.targetException ?: error).javaClass.simpleName
}
