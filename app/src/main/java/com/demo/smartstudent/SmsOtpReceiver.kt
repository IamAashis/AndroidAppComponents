package com.demo.smartstudent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import android.util.Log

class SmsOtpReceiver : BroadcastReceiver() {
    companion object {
        private const val TAG = "SmsOtpReceiver"

        const val ACTION_OTP_RECEIVED = "com.demo.smartstudent.OTP_RECEIVED"

        const val EXTRA_OTP = "extra_otp"
        const val EXTRA_SENDER = "extra_sender"
        const val EXTRA_BODY = "extra_body"

        private val OTP_PATTERN = Regex("""\b(\d{4,8})\b""")
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) {
            Log.d(TAG, "Ignoring unexpected action: ${intent.action}")
            return
        }

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) {
            Log.w(TAG, "Broadcast contained no SMS parts")
            return
        }

        val sender = messages[0].displayOriginatingAddress ?: "Unknown"
        val fullBody = messages.joinToString(separator = "") { part ->
            part.displayMessageBody ?: ""
        }

        Log.d(TAG, "SMS from $sender: $fullBody")

        val otp = OTP_PATTERN.find(fullBody)?.groupValues?.get(1)

        if (otp == null) {
            Log.d(TAG, "No 4-8 digit code found, ignoring this SMS")
            return
        }

        Log.i(TAG, "OTP extracted: $otp")

        val otpIntent = Intent(ACTION_OTP_RECEIVED).apply {
            setPackage(context.packageName)

            putExtra(EXTRA_OTP, otp)
            putExtra(EXTRA_SENDER, sender)
            putExtra(EXTRA_BODY, fullBody)
        }
        context.sendBroadcast(otpIntent)
    }
}
