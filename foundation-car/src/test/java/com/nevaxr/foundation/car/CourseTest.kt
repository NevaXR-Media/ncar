package com.nevaxr.foundation.car

import org.junit.Assert.*
import org.junit.Test

class CourseTest {
    @Test fun northAndWestAreValidUntilExpiry() {
        assertEquals(0f, freshCourse(0f, 0))
        assertEquals(359f, freshCourse(-1f, 4999))
        assertNull(freshCourse(90f, 5000))
        assertNull(freshCourse(null, 0))
        assertNull(freshCourse(Float.NaN, 0))
    }
}
