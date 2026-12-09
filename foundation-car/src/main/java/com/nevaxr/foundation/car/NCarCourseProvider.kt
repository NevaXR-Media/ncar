package com.nevaxr.foundation.car

import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.*

/** GNSS course over ground, clockwise from true north. Never substitutes device orientation. */
class NCarCourseProvider(context: Context, val scope: CoroutineScope) : NCarPropertyProvider {
    private val manager = context.getSystemService(LocationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val state = MutableStateFlow<NCarReading<Float>>(NCarReading.Unavailable("No fix"))
    val readings = state.asStateFlow()
    private var listener: LocationListener? = null
    private val expire = Runnable { state.value = NCarReading.Unavailable("No fresh course") }

    @SuppressLint("MissingPermission")
    override suspend fun start() {
        if (listener != null) return
        var newestFix = Long.MIN_VALUE
        val callback = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (listener !== this) return
                if (location.elapsedRealtimeNanos < newestFix) return
                newestFix = location.elapsedRealtimeNanos
                val age = (SystemClock.elapsedRealtimeNanos() - location.elapsedRealtimeNanos) / 1_000_000L
                handler.removeCallbacks(expire)
                val course = freshCourse(location.bearing.takeIf { location.hasBearing() }, age)
                if (course == null) {
                    expire.run()
                    return
                }
                state.value = NCarReading.Available(course, NCarReadingSource.VEHICLE)
                handler.postDelayed(expire, 5000L - age)
            }
            override fun onProviderDisabled(provider: String) { if (listener === this) expire.run() }
            override fun onProviderEnabled(provider: String) = Unit
            @Deprecated("Legacy Android callback")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        }
        listener = callback
        try {
            manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, callback, Looper.getMainLooper())
        } catch (e: RuntimeException) {
            listener = null
            state.value = NCarReading.Unavailable(e.message ?: "Location provider unavailable")
        }
    }

    override fun stop() {
        val old = listener
        listener = null
        if (old != null) runCatching { manager.removeUpdates(old) }
        handler.removeCallbacks(expire)
        expire.run()
    }
    override fun release() = stop()
}

internal object CourseProperty : NCarProperty<Float> {
    override val displayName = "Course over ground"
    override val requiredPermissions = setOf(ACCESS_FINE_LOCATION)
    private fun provider(service: NCarServiceBase) = service.propertyProviderOf(NCarCourseProvider::class)
    override fun subscribeReadings(carService: NCarServiceBase, rate: NSensorRate) = provider(carService).readings
    override fun subscribe(carService: NCarServiceBase, rate: NSensorRate): SharedFlow<Float> {
        val source = provider(carService)
        return source.readings.mapNotNull { (it as? NCarReading.Available)?.value }
            .shareIn(source.scope, SharingStarted.WhileSubscribed(), 0)
    }
    override suspend fun getProperty(carService: NCarServiceBase): Float =
        (provider(carService).readings.value as? NCarReading.Available)?.value ?: error("No fresh course")
}


internal fun freshCourse(bearing: Float?, ageMillis: Long): Float? {
    if (bearing == null || !bearing.isFinite() || ageMillis !in 0L until 5000L) return null
    return ((bearing % 360f) + 360f) % 360f
}
