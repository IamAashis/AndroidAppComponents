package com.demo.smartstudent

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast

class MyReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent
    ) {
        Toast.makeText(
            context,
            "Broadcast Receasadived!",
            Toast.LENGTH_SHORT
        ).show()
    }
}
