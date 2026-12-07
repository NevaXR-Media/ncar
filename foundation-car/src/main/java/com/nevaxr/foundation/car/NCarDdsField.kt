package com.nevaxr.foundation.car

import kotlinx.coroutines.flow.*
import org.json.JSONObject

internal enum class NCarDdsField(val frame: String, val field: String, suffix: String, val topic: String = "rx_acm",
    val timeoutMs: Long = 5000L) : NCarProperty<Float> {
    YAW("ACM_IMU_ID_1", "YawRate", "YAW_RATE:RAW"),
    LATERAL("ACM_IMU_ID_1", "LatAccr", "LATERAL_ACCELERATION:RAW"),
    ROLL("ACM_IMU_ID_2", "RollRate", "ROLL_RATE:RAW"),
    LONGITUDINAL("ACM_IMU_ID_2", "LongAccr", "LONGITUDINAL_ACCELERATION:RAW"),
    PITCH("ACM_IMU_ID_3", "PitchRate", "PITCH_RATE:RAW"),
    VERTICAL("ACM_IMU_ID_3", "VrtlAccr", "VERTICAL_ACCELERATION:RAW"),
    PEDAL("VCU_ADAS_01", "AccelPdlPosn", "ACCELERATOR_PEDAL:NORMALIZED", "rx_vcu", 1500L),
    BRAKE("IBB_ABS_1", "BrkPedlTravel", "BRAKE_PEDAL_TRAVEL:RAW", "rx_ibb"),
    LIGHT("RLS_LsRLSData", "AmbtBrightness", "AMBIENT_BRIGHTNESS:RAW", "rx_bcm");

    val descriptor = NCarSignalDescriptor("SENSOR:$suffix", NCarSignalType.NUMBER,
        range = if (field == "AccelPdlPosn") 0f..1f else null)
    override val displayName get() = field
    override val requiredPermissions = emptySet<String>()

    fun decode(data: JSONObject): Float? {
        // Accept only the quality codes seen in the verified vehicle recording.
        if (data.optDouble("FrameE2EState") != 0.0) return null
        val valid = when (this) {
            PEDAL -> true
            BRAKE -> data.optDouble("BrkPedlFault") == 0.0
            LIGHT -> data.optDouble("LiSensFault") == 0.0 && data.optDouble("RLSStat") == 3.0
            else -> data.optDouble(field + "Stat") == 0.0
        }
        if (!valid) return null
        val value = data.optDouble(field)
        if (!value.isFinite()) return null
        if (this == PEDAL) return if (value in 0.0..100.0) ((value - 1.0) / 99.0).coerceIn(0.0,1.0).toFloat() else null
        return value.toFloat().takeIf(Float::isFinite)
    }
    private val unavailable = MutableStateFlow<NCarReading<Float>>(NCarReading.Unavailable("DDS was not selected"))
    private fun provider(car: NCarServiceBase) = car.propertyProviderOfOrNull(NCarDdsProvider::class)
    override fun subscribeReadings(carService: NCarServiceBase, rate: NSensorRate) = provider(carService)?.state(this) ?: unavailable
    override suspend fun getProperty(carService: NCarServiceBase) =
        (subscribeReadings(carService, NSensorRate.OnChange).value as? NCarReading.Available)?.value ?: error("No fresh DDS reading")
    override fun subscribe(carService: NCarServiceBase, rate: NSensorRate): SharedFlow<Float> {
        val provider = provider(carService) ?: return MutableSharedFlow()
        return provider.state(this).mapNotNull { (it as? NCarReading.Available)?.value }
            .shareIn(provider.scope, SharingStarted.WhileSubscribed(), 0)
    }
}
