package com.demo.smartstudent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OtpRegexTest {
    private val pattern = Regex("""\b(\d{4,8})\b""")
    private fun extract(sms: String): String? = pattern.find(sms)?.groupValues?.get(1)

    @Test
    fun extracts_a_six_digit_otp() {
        assertEquals("482910", extract("Your OTP is 482910"))
    }

    @Test
    fun extracts_a_four_digit_otp() {
        assertEquals("1234", extract("Code: 1234. Do not share."))
    }

    @Test
    fun ignores_a_message_with_no_code() {
        assertNull(extract("Hey, are we still meeting at the library?"))
    }

    @Test
    fun ignores_a_number_that_is_too_short() {
        assertNull(extract("Room 12 at 3pm"))
    }

    @Test
    fun does_not_slice_a_longer_number_apart() {
        assertNull(extract("Call 1234567890 for help"))
    }
}
