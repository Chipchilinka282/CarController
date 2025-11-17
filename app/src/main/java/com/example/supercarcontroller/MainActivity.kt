package com.example.btcarcontroller

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import android.view.MotionEvent
import android.widget.*
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.IOException
import java.io.OutputStream
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var bluetoothAdapter: BluetoothAdapter
    private var bluetoothSocket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    private var connectedDevice: BluetoothDevice? = null

    // Элементы управления
    private lateinit var btnForward: Button
    private lateinit var btnBackward: Button
    private lateinit var btnLeft: Button
    private lateinit var btnRight: Button
    private lateinit var btnCenter: Button
    private lateinit var connectButton: Button
    private lateinit var statusText: TextView
    private lateinit var connectionStatus: TextView
    private lateinit var deviceSpinner: Spinner
    private lateinit var speedSeekBar: SeekBar
    private lateinit var btnHorn: Button
    private lateinit var btnLights: Button
    private lateinit var btnCustom1: Button
    private lateinit var btnCustom2: Button

    private val activeCommands = mutableSetOf<Char>()
    private var currentSpeed: Int = 50

    companion object {
        private const val PERMISSION_REQUEST_CODE = 1
    }

    // Список необходимых разрешений
    private fun getRequiredPermissions(): Array<String> {
        return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        initViews()
        setupBluetooth()
        setupListeners()
        updateConnectionStatus(false)
    }

    private fun initViews() {
        btnForward = findViewById(R.id.btnForward)
        btnBackward = findViewById(R.id.btnBackward)
        btnLeft = findViewById(R.id.btnLeft)
        btnRight = findViewById(R.id.btnRight)
        btnCenter = findViewById(R.id.btnCenter)
        connectButton = findViewById(R.id.connectButton)
        statusText = findViewById(R.id.statusText)
        connectionStatus = findViewById(R.id.connectionStatus)
        deviceSpinner = findViewById(R.id.deviceSpinner)
        speedSeekBar = findViewById(R.id.speedSeekBar)
        btnHorn = findViewById(R.id.btnHorn)
        btnLights = findViewById(R.id.btnLights)
        btnCustom1 = findViewById(R.id.btnCustom1)
        btnCustom2 = findViewById(R.id.btnCustom2)
    }

    private fun setupBluetooth() {
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        if (bluetoothAdapter == null) {
            showToast("Bluetooth not supported")
            finish()
            return
        }
        checkPermissions()
    }

    private fun checkPermissions() {
        val requiredPermissions = getRequiredPermissions()
        val neededPermissions = mutableListOf<String>()

        for (permission in requiredPermissions) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                neededPermissions.add(permission)
            }
        }

        if (neededPermissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, neededPermissions.toTypedArray(), PERMISSION_REQUEST_CODE)
        } else {
            refreshPairedDevices()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        when (requestCode) {
            PERMISSION_REQUEST_CODE -> {
                var allGranted = true
                for (result in grantResults) {
                    if (result != PackageManager.PERMISSION_GRANTED) {
                        allGranted = false
                        break
                    }
                }

                if (allGranted && grantResults.isNotEmpty()) {
                    refreshPairedDevices()
                } else {
                    showToast("Bluetooth permissions required")
                    statusText.text = "Permissions denied"
                }
            }
        }
    }

    private fun refreshPairedDevices() {
        if (!hasBluetoothPermissions()) {
            showToast("No Bluetooth permissions")
            return
        }

        try {
            // Явная проверка разрешения
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH) != PackageManager.PERMISSION_GRANTED) {
                showToast("Bluetooth permission not granted")
                return
            }

            val pairedDevices: Set<BluetoothDevice>? = try {
                bluetoothAdapter.bondedDevices
            } catch (e: SecurityException) {
                showToast("Security exception: ${e.message}")
                null
            }

            val deviceList = mutableListOf<String>()
            val deviceMap = mutableMapOf<String, BluetoothDevice>()

            pairedDevices?.forEach { device ->
                deviceList.add("${device.name ?: "Unknown"}\n${device.address}")
                deviceMap["${device.name ?: "Unknown"}\n${device.address}"] = device
            }

            if (deviceList.isEmpty()) {
                deviceList.add("No paired devices")
            }

            val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, deviceList)
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            deviceSpinner.adapter = adapter

            deviceSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                    val selected = deviceList[position]
                    connectedDevice = deviceMap[selected]
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        } catch (e: SecurityException) {
            showToast("Security exception: ${e.message}")
            statusText.text = "Security error"
        }
    }

    private fun hasBluetoothPermissions(): Boolean {
        val requiredPermissions = getRequiredPermissions()
        for (permission in requiredPermissions) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                return false
            }
        }
        return true
    }

    private fun setupListeners() {
        connectButton.setOnClickListener {
            if (!hasBluetoothPermissions()) {
                showToast("Please grant Bluetooth permissions first")
                checkPermissions()
                return@setOnClickListener
            }

            if (connectedDevice != null) {
                connectToDevice(connectedDevice!!)
            } else {
                showToast("Select a device first")
            }
        }

        setupJoystickListeners()

        btnHorn.setOnClickListener { sendCommand('H') }
        btnLights.setOnClickListener { sendCommand('L') }
        btnCustom1.setOnClickListener { sendCommand('1') }
        btnCustom2.setOnClickListener { sendCommand('2') }

        speedSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                currentSpeed = progress
                sendCommand('V', progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        btnCenter.setOnClickListener {
            activeCommands.clear()
            sendCommand('S')
        }
    }

    private fun setupJoystickListeners() {
        btnForward.setOnTouchListener { _, event -> handleDirectionTouch(event, 'F'); true }
        btnBackward.setOnTouchListener { _, event -> handleDirectionTouch(event, 'B'); true }
        btnLeft.setOnTouchListener { _, event -> handleDirectionTouch(event, 'L'); true }
        btnRight.setOnTouchListener { _, event -> handleDirectionTouch(event, 'R'); true }
    }

    private fun handleDirectionTouch(event: MotionEvent, command: Char) {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                activeCommands.add(command)
                sendCombinedCommand()
            }
            MotionEvent.ACTION_UP -> {
                activeCommands.remove(command)
                sendCombinedCommand()
            }
        }
    }

    private fun sendCombinedCommand() {
        when {
            activeCommands.isEmpty() -> sendCommand('S')
            activeCommands.contains('F') && activeCommands.contains('L') -> sendCommand('G')
            activeCommands.contains('F') && activeCommands.contains('R') -> sendCommand('I')
            activeCommands.contains('B') && activeCommands.contains('L') -> sendCommand('H')
            activeCommands.contains('B') && activeCommands.contains('R') -> sendCommand('J')
            activeCommands.contains('F') -> sendCommand('F')
            activeCommands.contains('B') -> sendCommand('B')
            activeCommands.contains('L') -> sendCommand('L')
            activeCommands.contains('R') -> sendCommand('R')
            else -> sendCommand('S')
        }
    }

    private fun connectToDevice(device: BluetoothDevice) {
        Thread {
            try {
                // Явная проверка разрешения перед подключением
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                        runOnUiThread {
                            showToast("Bluetooth connect permission required")
                            statusText.text = "Permission denied"
                        }
                        return@Thread
                    }
                }

                val uuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
                bluetoothSocket = device.createRfcommSocketToServiceRecord(uuid)

                // Обработка SecurityException при подключении
                try {
                    bluetoothSocket?.connect()
                    outputStream = bluetoothSocket?.outputStream

                    runOnUiThread {
                        updateConnectionStatus(true)
                        statusText.text = "Connected: ${device.name ?: "Unknown"}"
                        showToast("Connected successfully")
                        connectButton.text = "DISCONNECT"
                        connectButton.setOnClickListener { disconnectDevice() }
                    }
                } catch (e: SecurityException) {
                    runOnUiThread {
                        updateConnectionStatus(false)
                        statusText.text = "Security error"
                        showToast("Security error: ${e.message}")
                    }
                }

            } catch (e: IOException) {
                runOnUiThread {
                    updateConnectionStatus(false)
                    statusText.text = "Connection failed"
                    showToast("Connection failed: ${e.message}")
                }
            } catch (e: Exception) {
                runOnUiThread {
                    updateConnectionStatus(false)
                    statusText.text = "Connection error"
                    showToast("Connection error: ${e.message}")
                }
            }
        }.start()
    }

    private fun disconnectDevice() {
        try {
            // Явная проверка разрешения перед отключением
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
                    bluetoothSocket?.close()
                }
            } else {
                bluetoothSocket?.close()
            }
            outputStream = null
            bluetoothSocket = null

            runOnUiThread {
                updateConnectionStatus(false)
                statusText.text = "Disconnected"
                showToast("Disconnected")
                connectButton.text = "CONNECT"
                connectButton.setOnClickListener {
                    if (connectedDevice != null && hasBluetoothPermissions()) {
                        connectToDevice(connectedDevice!!)
                    }
                }
            }
        } catch (e: SecurityException) {
            runOnUiThread {
                showToast("Security error while disconnecting")
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updateConnectionStatus(connected: Boolean) {
        runOnUiThread {
            if (connected) {
                connectionStatus.text = "● CONNECTED"
                connectionStatus.setTextColor(ContextCompat.getColor(this, android.R.color.holo_green_dark))
            } else {
                connectionStatus.text = "● DISCONNECTED"
                connectionStatus.setTextColor(ContextCompat.getColor(this, android.R.color.holo_red_dark))
            }
        }
    }

    private fun sendCommand(command: Char, data: Int = 0) {
        Thread {
            try {
                if (outputStream != null) {
                    when (command) {
                        'V' -> {
                            // Команда скорости (V + значение)
                            outputStream?.write("V$data".toByteArray())
                        }
                        else -> {
                            // Обычная команда
                            outputStream?.write(command.toInt())
                        }
                    }
                }
            } catch (e: SecurityException) {
                runOnUiThread {
                    showToast("Security error while sending command")
                    updateConnectionStatus(false)
                }
            } catch (e: IOException) {
                runOnUiThread {
                    showToast("Connection lost")
                    updateConnectionStatus(false)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    showToast("Send error: ${e.message}")
                }
            }
        }.start()
    }

    private fun showToast(message: String) {
        runOnUiThread {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        disconnectDevice()
    }
}