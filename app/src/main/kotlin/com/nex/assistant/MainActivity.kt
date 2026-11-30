package com.nex.assistant

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.nex.assistant.ui.NexScreen
import com.nex.assistant.ui.NexViewModel
import com.nex.assistant.ui.theme.NexTheme

class MainActivity : ComponentActivity() {

    private val viewModel: NexViewModel by lazy {
        ViewModelProvider(this)[NexViewModel::class.java]
    }

    private val micPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            viewModel.onMicPermissionResult(granted)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        viewModel.refreshMicPermission(this)

        setContent {
            NexTheme {
                NexScreen(
                    viewModel = viewModel,
                    onRequestMicPermission = { requestMicPermission() },
                )
            }
        }
    }

    private fun requestMicPermission() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.onMicPermissionResult(true)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshMicPermission(this)
    }
}
