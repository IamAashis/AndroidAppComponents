package com.demo.smartstudent

import android.Manifest
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.ContactsContract
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class MainActivity : AppCompatActivity() {
    companion object {
        private const val TAG = "MainActivity"

        private const val PERMISSION_REQUEST_CODE = 100
    }

    private lateinit var tvOtpStatus: TextView
    private lateinit var tvOtpBody: TextView
    private lateinit var tvTimerValue: TextView
    private lateinit var tvTimerState: TextView
    private lateinit var btnStartTimer: Button
    private lateinit var btnStopTimer: Button
    private lateinit var tvContactsCount: TextView
    private lateinit var rvContacts: RecyclerView
    private lateinit var btnLoadContacts: Button

    private val contactsAdapter = ContactsAdapter()

    private var timerService: StudyTimerService? = null
    private var isBound = false

    private val receiver = MyReceiver()

    private val otpReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val otp = intent?.getStringExtra(SmsOtpReceiver.EXTRA_OTP) ?: return
            val sender = intent.getStringExtra(SmsOtpReceiver.EXTRA_SENDER) ?: "Unknown"

            Log.d(TAG, "UI received OTP $otp from $sender")

            tvOtpStatus.text = "OTP Received: $otp from $sender"
            tvOtpBody.text = intent.getStringExtra(SmsOtpReceiver.EXTRA_BODY) ?: ""
            Toast.makeText(this@MainActivity, "OTP: $otp", Toast.LENGTH_SHORT).show()
        }
    }

    private val timerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val seconds = intent?.getLongExtra(StudyTimerService.EXTRA_ELAPSED_SECONDS, 0L) ?: 0L
            val running = intent?.getBooleanExtra(StudyTimerService.EXTRA_IS_RUNNING, false) ?: false

            tvTimerValue.text = StudyTimerService.formatTime(seconds)
            tvTimerState.text = if (running) "Running" else "Stopped"
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as StudyTimerService.TimerBinder
            timerService = binder.getService()
            isBound = true
            Log.d(TAG, "Bound to StudyTimerService")

            timerService?.let { svc ->
                tvTimerValue.text = StudyTimerService.formatTime(svc.getElapsedSeconds())
                tvTimerState.text = if (svc.isRunning()) "Running" else "Stopped"
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            timerService = null
            isBound = false
            Log.d(TAG, "Service disconnected")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvOtpStatus = findViewById<TextView>(R.id.tv_otp_status)
        tvOtpBody = findViewById<TextView>(R.id.tv_otp_body)
        tvTimerValue = findViewById<TextView>(R.id.tv_timer_value)
        tvTimerState = findViewById<TextView>(R.id.tv_timer_state)
        btnStartTimer = findViewById<Button>(R.id.btn_start_timer)
        btnStopTimer = findViewById<Button>(R.id.btn_stop_timer)
        tvContactsCount = findViewById<TextView>(R.id.tv_contacts_count)
        rvContacts = findViewById<RecyclerView>(R.id.rv_contacts)
        btnLoadContacts = findViewById<Button>(R.id.btn_load_contacts)

        rvContacts.layoutManager = LinearLayoutManager(this)
        rvContacts.adapter = contactsAdapter

        btnStartTimer.setOnClickListener { startStudyTimer() }
        btnStopTimer.setOnClickListener { stopStudyTimer() }
        btnLoadContacts.setOnClickListener { loadContacts() }

        requestAllPermissions()

        val filter = IntentFilter(
            "com.example.MY_CUSTOM_ACTION"
        )

        registerReceiver(
            receiver,
            filter,
            Context.RECEIVER_EXPORTED
        )
    }

    override fun onStart() {
        super.onStart()

        ContextCompat.registerReceiver(
            this,
            otpReceiver,
            IntentFilter(SmsOtpReceiver.ACTION_OTP_RECEIVED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.registerReceiver(
            this,
            timerReceiver,
            IntentFilter(StudyTimerService.ACTION_TIMER_TICK),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        bindService(
            Intent(this, StudyTimerService::class.java),
            serviceConnection,
            Context.BIND_AUTO_CREATE
        )
    }

    override fun onStop() {
        super.onStop()

        runCatching { unregisterReceiver(otpReceiver) }
        runCatching { unregisterReceiver(timerReceiver) }

        if (isBound) {
            unbindService(serviceConnection)
            isBound = false
        }
    }

    private fun startStudyTimer() {
        val intent = Intent(this, StudyTimerService::class.java)
        intent.action = StudyTimerService.ACTION_START

        ContextCompat.startForegroundService(this, intent)

        tvTimerState.text = "Running"
        Toast.makeText(this, "Timer started", Toast.LENGTH_SHORT).show()
    }

    private fun stopStudyTimer() {
        if (isBound && timerService != null) {
            timerService?.stopTimer()
        } else {
            val stopIntent = Intent(this, StudyTimerService::class.java)
            stopIntent.action = StudyTimerService.ACTION_STOP
            startService(stopIntent)
        }

        stopService(Intent(this, StudyTimerService::class.java))

        tvTimerValue.text = "00:00"
        tvTimerState.text = "Stopped"
        Toast.makeText(this, "Timer stopped", Toast.LENGTH_SHORT).show()
    }

    private fun loadContacts() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (!granted) {
            tvContactsCount.text = "READ_CONTACTS permission not granted"
            Toast.makeText(this, "Permission needed to read contacts", Toast.LENGTH_SHORT).show()
            requestAllPermissions()
            return
        }

        val contacts = mutableListOf<Contact>()

        val cursor = contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null,
            null,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        )

        cursor?.use {
            val idIndex = it.getColumnIndexOrThrow(
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID
            )
            val nameIndex = it.getColumnIndexOrThrow(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
            )
            val numberIndex = it.getColumnIndexOrThrow(
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )

            while (it.moveToNext()) {
                val contact = Contact(
                    id = it.getLong(idIndex),
                    name = it.getString(nameIndex) ?: "(no name)",
                    number = it.getString(numberIndex) ?: ""
                )
                contacts.add(contact)
            }
        }

        contactsAdapter.submitList(contacts)
        tvContactsCount.text = "${contacts.size} contacts found"

        Log.d(TAG, "Loaded ${contacts.size} contacts")
    }

    private fun requestAllPermissions() {
        val wanted = mutableListOf(
            Manifest.permission.READ_SMS,
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_CONTACTS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        val missing = wanted.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(
                this,
                missing.toTypedArray(),
                PERMISSION_REQUEST_CODE
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != PERMISSION_REQUEST_CODE) return

        val denied = permissions.filterIndexed { index, _ ->
            grantResults.getOrNull(index) != PackageManager.PERMISSION_GRANTED
        }

        if (denied.isEmpty()) {
            Toast.makeText(this, "All permissions granted", Toast.LENGTH_SHORT).show()
        } else {
            val names = denied.joinToString { it.substringAfterLast('.') }
            Toast.makeText(this, "Permission denied: $names", Toast.LENGTH_LONG).show()
            Log.w(TAG, "Denied permissions: $denied")
        }
    }
}
