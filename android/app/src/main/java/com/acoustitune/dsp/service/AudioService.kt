package com.acoustitune.dsp.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.acoustitune.dsp.dsp.NativeAudioEngine
import com.acoustitune.dsp.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground Service keeping the real-time C++ Oboe DSP stream alive even when the screen locks.
 */
class AudioService : Service() {

    private lateinit var audioManager: AudioManager
    private val nativeEngine = NativeAudioEngine()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var meterJob: Job? = null
    private var lastRoutingMode: AudioRoutingMode = AudioRoutingMode.STANDARD_MEDIA

    companion object {
        const val CHANNEL_ID = "AcoustiTune_Streaming_Channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.acoustitune.dsp.ACTION_START"
        const val ACTION_STOP = "com.acoustitune.dsp.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context, AudioService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, AudioService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        createNotificationChannel()
        nativeEngine.create()

        DspRepository.parameterListener = { state ->
            applyParametersToEngine(state)
            if (state.isStreaming && state.routingMode != lastRoutingMode) {
                configureAudioRouting(state.routingMode)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopStreamingAndSelf()
            return START_NOT_STICKY
        }

        val notification = buildForegroundNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val state = DspRepository.state.value
        configureAudioRouting(state.routingMode)
        applyParametersToEngine(state)

        val started = nativeEngine.start()
        if (started) {
            val deviceName = describeActiveOutputDevice()
            DspRepository.setStreamingStatus(
                running = true,
                message = "Live Oboe DSP active",
                sampleRateHz = nativeEngine.getSampleRate(),
                latencyMs = nativeEngine.getLatencyMs(),
                outputDevice = deviceName
            )
            startMeterLoop()
        } else {
            DspRepository.setStreamingStatus(
                running = false,
                message = "Failed to open audio streams — check microphone permission"
            )
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    private fun applyParametersToEngine(state: DspUiState) {
        for (i in 0 until 6) {
            nativeEngine.updateBandGain(0, i, state.leftBandGainsDb.getOrElse(i) { 0f })
            nativeEngine.updateBandGain(1, i, state.rightBandGainsDb.getOrElse(i) { 0f })
        }
        nativeEngine.setHighPassEnabled(state.highPassEnabled)
        nativeEngine.setNoiseGateThresholdDb(state.noiseGateThresholdDb)
        nativeEngine.setLimiterEnabled(state.limiterEnabled)
        nativeEngine.setMasterVolume(state.masterVolume)
        nativeEngine.setActiveEar(state.activeEar.nativeValue)
    }

    private fun configureAudioRouting(mode: AudioRoutingMode) {
        lastRoutingMode = mode
        if (mode == AudioRoutingMode.STANDARD_MEDIA) {
            clearCommunicationRouting()
            return
        }

        // Communication mode prioritizes BLE Audio / ASHA hearing aids / BT SCO
        val hasBtPerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED

        if (!hasBtPerm) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = audioManager.availableCommunicationDevices
                val preferred = devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_HEARING_AID
                } ?: devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                } ?: devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                }

                if (preferred != null) {
                    audioManager.setCommunicationDevice(preferred)
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.startBluetoothSco()
                @Suppress("DEPRECATION")
                audioManager.isBluetoothScoOn = true
            }
        } catch (_: SecurityException) {
            // Fall back to default audio routing if Bluetooth permission denied
        }
    }

    private fun clearCommunicationRouting() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                audioManager.isBluetoothScoOn = false
                @Suppress("DEPRECATION")
                audioManager.stopBluetoothSco()
            }
        } catch (_: Throwable) {
            // Ignore cleanup errors
        }
    }

    private fun describeActiveOutputDevice(): String {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val priority = listOf(
            AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        )
        for (type in priority) {
            val match = outputs.firstOrNull { it.type == type }
            if (match != null) {
                val label = when (type) {
                    AudioDeviceInfo.TYPE_HEARING_AID -> "ASHA Hearing Aid"
                    AudioDeviceInfo.TYPE_BLE_HEADSET -> "BLE Audio Headset"
                    AudioDeviceInfo.TYPE_USB_HEADSET -> "USB-C Headset"
                    AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired Headset"
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired Headphones"
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
                    else -> "Phone Speaker (use headphones!)"
                }
                val product = match.productName?.toString()?.takeIf { it.isNotBlank() }
                return if (product != null && type != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER) {
                    "$label · $product"
                } else {
                    label
                }
            }
        }
        return "Default Output"
    }

    private fun startMeterLoop() {
        meterJob?.cancel()
        meterJob = serviceScope.launch {
            var tick = 0
            var cachedDevice = describeActiveOutputDevice()
            while (isActive) {
                if (tick % 20 == 0) {
                    cachedDevice = describeActiveOutputDevice()
                }
                DspRepository.updateMeters(
                    inputRms = nativeEngine.getInputLevel(),
                    outputRms = nativeEngine.getOutputLevel(),
                    outputDevice = cachedDevice
                )
                tick++
                delay(50L)
            }
        }
    }

    private fun stopStreamingAndSelf() {
        meterJob?.cancel()
        nativeEngine.stop()
        clearCommunicationRouting()
        DspRepository.setStreamingStatus(
            running = false,
            message = "Stopped — tap Start to resume live DSP"
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        DspRepository.parameterListener = null
        meterJob?.cancel()
        serviceScope.cancel()
        nativeEngine.stop()
        nativeEngine.destroy()
        clearCommunicationRouting()
        DspRepository.setStreamingStatus(
            running = false,
            message = "Ready — connect headphones before starting"
        )
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "AcoustiTune Live Hearing DSP",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent notification while live microphone DSP streaming is active"
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildForegroundNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AudioService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("AcoustiTune DSP Active")
            .setContentText("Low-latency Oboe audio processing running")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopIntent)
            .setOngoing(true)
            .build()
    }
}
