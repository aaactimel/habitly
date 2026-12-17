package com.habitly.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseCheckTest {
    @Test fun comparesNumericComponents() {
        assertEquals("v1.4.10", newerRelease("v1.4.10", "1.4.9"))
        assertEquals("1.5.0", newerRelease("1.5.0", "1.4.10"))
        assertEquals("v2.0.0", newerRelease("v2.0.0", "1.99.99"))
    }

    @Test fun ignoresOlderEqualAndInvalidTags() {
        for (tag in listOf("v1.4.1", "v1.3.99", "Minor", "v2.0.0-beta", "v3.0.0/other", "99999999999.0.0")) {
            assertNull(newerRelease(tag, "1.4.1"))
        }
    }
}
