package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.PenWriteApp
import com.example.ui.PenWriteViewModel
import com.example.ui.PenWriteViewModelFactory
import com.example.ui.theme.PenWriteTheme

class MainActivity : ComponentActivity() {
    private val viewModel: PenWriteViewModel by viewModels {
        PenWriteViewModelFactory((application as PenWriteApplication).container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            PenWriteTheme {
                PenWriteApp(viewModel = viewModel)
            }
        }
    }
}
