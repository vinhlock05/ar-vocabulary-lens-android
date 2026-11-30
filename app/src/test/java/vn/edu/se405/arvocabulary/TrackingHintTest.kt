package vn.edu.se405.arvocabulary

import com.google.ar.core.TrackingFailureReason
import org.junit.Assert.*
import org.junit.Test

class TrackingHintTest {
    @Test fun everyFailureReasonHasAVietnameseHintWithoutRawEnumName() {
        TrackingFailureReason.values().forEach { reason ->
            val hint = trackingHint(reason)
            assertTrue("$reason hint empty", hint.isNotBlank())
            assertFalse("$reason leaks enum name", hint.contains(reason.name))
        }
    }
    @Test fun lowLightTellsUserWhatToDo() {
        assertEquals("Thiếu sáng · bật đèn hoặc ra chỗ sáng hơn", trackingHint(TrackingFailureReason.INSUFFICIENT_LIGHT))
    }
}
