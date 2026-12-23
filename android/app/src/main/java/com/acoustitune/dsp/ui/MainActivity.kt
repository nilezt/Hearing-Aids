package com.acoustitune.dsp.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.acoustitune.dsp.service.AudioService
import com.acoustitune.dsp.service.DspRepository
import com.acoustitune.dsp.ui.screens.DspLabScreen
import com.acoustitune.dsp.ui.screens.HearingTestScreen
import com.acoustitune.dsp.ui.theme.AcoustiTuneTheme
import com.acoustitune.dsp.ui.theme.Cyan400
import com.acoustitune.dsp.ui.theme.Slate200
import com.acoustitune.dsp.ui.theme.Slate400
import com.acoustitune.dsp.ui.theme.Slate800
import com.acoustitune.dsp.ui.theme.Slate900
import com.acoustitune.dsp.ui.theme.Slate950

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AcoustiTuneTheme {
                AcoustiTuneApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AcoustiTuneApp() {
    val context = LocalContext.current
    val dspState by DspRepository.state.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

        if (micGranted) {
            AudioService.start(context)
        } else {
            DspRepository.setStreamingStatus(
                running = false,
                message = "Microphone permission is required for live DSP"
            )
        }
    }

    fun handleToggleStream() {
        if (dspState.isStreaming) {
            AudioService.stop(context)
        } else {
            val missing = requiredPermissions.filter {
                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isEmpty()) {
                AudioService.start(context)
            } else {
                permissionLauncher.launch(missing.toTypedArray())
            }
        }
    }

    Scaffold(
        containerColor = Slate950,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Slate900,
                    titleContentColor = Slate200
                ),
                title = {
                    Column {
                        Text(
                            text = "AcoustiTune DSP",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = Slate200
                        )
                        Text(
                            text = "Native C++ Oboe Real-Time Hearing Aid",
                            fontSize = 11.sp,
                            color = Cyan400
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Slate900) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.GraphicEq, contentDescription = "Live DSP") },
                    label = { Text("Live DSP") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Cyan400,
                        selectedTextColor = Cyan400,
                        unselectedIconColor = Slate400,
                        unselectedTextColor = Slate400,
                        indicatorColor = Slate800
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Hearing, contentDescription = "Hearing Test") },
                    label = { Text("Hearing Test") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Cyan400,
                        selectedTextColor = Cyan400,
                        unselectedIconColor = Slate400,
                        unselectedTextColor = Slate400,
                        indicatorColor = Slate800
                    )
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> DspLabScreen(
                    state = dspState,
                    onToggleStream = ::handleToggleStream
                )
                1 -> HearingTestScreen(
                    state = dspState,
                    onApplyToDsp = { selectedTab = 0 }
                )
            }
        }
    }
}
