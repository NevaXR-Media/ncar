package com.nevaxr.foundation.car

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class NCarDdsFieldTest {
    @Test fun ddsRequiresExplicitSelectionAndOnlyEnablesRequestedFields() {
        assertTrue(requestedDdsFields(null).isEmpty())
        assertTrue(requestedDdsFields(emptySet()).isEmpty())
        assertEquals(listOf(NCarDdsField.YAW), requestedDdsFields(setOf(NCarDdsField.YAW.descriptor.key)))
    }

    @Test fun chargeStateDistinguishesNegativeFromUnavailable() {
        fun project(raw: Int) = chargingSignal.project(NCarReading.Available(raw, NCarReadingSource.VEHICLE))
        assertEquals(NCarSignalValue.Boolean(true), project(1).value)
        for (raw in listOf(2, 3, 4)) assertEquals(NCarSignalValue.Boolean(false), project(raw).value)
        for (sample in listOf(project(0), project(99), chargingSignal.project(NCarReading.Unavailable("Read failed")),
            plugSignal.project(NCarReading.Unavailable("Permission missing")))) {
            assertEquals(NCarSignalStatus.UNAVAILABLE, sample.status)
            assertNull(sample.value)
        }
        assertEquals(NCarSignalValue.Boolean(false), plugSignal.project(NCarReading.Available(false, NCarReadingSource.VEHICLE)).value)
    }

    @Test fun wheelQualityIsIndependentAndChargeIsBounded() {
        val wheels = JSONObject("""{"FrameE2EState":0,"WhlSpdFtLt":1,"WhlSpdFtRt":2,"WhlSpdFtLtQf":1,"WhlSpdFtRtQf":0}""")
        assertNull(NCarDdsField.WHEEL_FL.decode(wheels))
        assertEquals(2f, NCarDdsField.WHEEL_FR.decode(wheels))
        val data = JSONObject().put("FrameE2EState", 0)
        for (field in listOf(NCarDdsField.SOC, NCarDdsField.USABLE_SOC)) {
            assertEquals(0f, field.decode(data.put(field.field, 0)))
            assertEquals(100f, field.decode(data.put(field.field, 100)))
            assertNull(field.decode(data.put(field.field, 101)))
        }
        assertEquals(-3f, NCarDdsField.MOTOR_TORQUE.decode(data.put("INV1_OutputTorque", -3)))
    }

    @Test fun decodesObservedMotionFrames() {
        run {
            val data = JSONObject("""{"FrameE2EState":0,"LatAccr":0.14624999463558197,"LatAccrStat":0,"YawRate":2.9549999237060547,"YawRateStat":0}""")
            assertEquals(2.9549999237060547f, NCarDdsField.YAW.decode(data)!!, 0.00001f)
            assertEquals(0.14624999463558197f, NCarDdsField.LATERAL.decode(data)!!, 0.00001f)
        }
        run {
            val data = JSONObject("""{"FrameE2EState":0,"LongAccr":-0.4350000023841858,"LongAccrStat":0,"RollRate":0.2849999964237213,"RollRateStat":0}""")
            assertEquals(0.2849999964237213f, NCarDdsField.ROLL.decode(data)!!, 0.00001f)
            assertEquals(-0.4350000023841858f, NCarDdsField.LONGITUDINAL.decode(data)!!, 0.00001f)
        }
        run {
            val data = JSONObject("""{"FrameE2EState":0,"PitchRate":-0.8399999737739563,"PitchRateStat":0,"VrtlAccr":-0.16625000536441803,"VrtlAccrStat":0}""")
            assertEquals(-0.8399999737739563f, NCarDdsField.PITCH.decode(data)!!, 0.00001f)
            assertEquals(-0.16625000536441803f, NCarDdsField.VERTICAL.decode(data)!!, 0.00001f)
        }
    }
    @Test fun rejectsMissingQualityFaultsAndNonFiniteValues() {
        val good = JSONObject("""{"FrameE2EState":0,"YawRateStat":0,"YawRate":0}""")
        assertEquals(0f, NCarDdsField.YAW.decode(good))
        assertNull(NCarDdsField.YAW.decode(good.put("YawRateStat", 1)))
        assertNull(NCarDdsField.YAW.decode(good.put("YawRateStat", 0).put("FrameE2EState", 1)))
        assertNull(NCarDdsField.YAW.decode(JSONObject("""{"YawRate":1}""")))
        assertNull(NCarDdsField.YAW.decode(good.put("FrameE2EState", 0).put("YawRate", "Infinity")))
    }
    @Test fun mapsPedalRangeAndHonoursIndependentQualityFields() {
        val p = JSONObject().put("FrameE2EState", 0)
        for (raw in listOf(0, 1, 100)) {
            assertEquals(if (raw == 100) 1f else 0f, NCarDdsField.PEDAL.decode(p.put("AccelPdlPosn", raw)))
        }
        assertNull(NCarDdsField.PEDAL.decode(p.put("AccelPdlPosn", 101)))
        assertNull(NCarDdsField.BRAKE.decode(p.put("BrkPedlTravel", 3)))
        assertEquals(3f, NCarDdsField.BRAKE.decode(p.put("BrkPedlFault", 0)))
        assertEquals(924f, NCarDdsField.LIGHT.decode(p.put("AmbtBrightness",924).put("LiSensFault",0).put("RLSStat",3)))
        assertNull(NCarDdsField.LIGHT.decode(p.put("LiSensFault",1)))
    }
}
