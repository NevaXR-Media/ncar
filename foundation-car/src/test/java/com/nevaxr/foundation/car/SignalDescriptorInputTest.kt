package com.nevaxr.foundation.car

import org.junit.Assert.*
import org.junit.Test

class SignalDescriptorInputTest {
    @Test fun validatesDeclaredScalarTypesAndBounds() {
        val key = "SENSOR:EXAMPLE:RAW"
        val number = NCarSignalDescriptor(key, NCarSignalType.NUMBER, range = -1f..1f)
        assertEquals(NCarSignalValue.Number(-1f), number.parseScalar("-1"))
        assertNull(number.parseScalar("1.1"))
        assertNull(number.parseScalar("NaN"))
        assertNull(courseDescriptor.parseScalar("360"))
        assertNotNull(courseDescriptor.parseScalar("359.99"))
        val text = NCarSignalDescriptor(key, NCarSignalType.TEXT)
        assertEquals(NCarSignalValue.Text("custom"), text.parseScalar("custom"))
        assertNull(text.copy(choices = listOf("ECO")).parseScalar("custom"))
        assertEquals(NCarSignalValue.Boolean(false), text.copy(type = NCarSignalType.BOOLEAN).parseScalar("false"))
    }
}
