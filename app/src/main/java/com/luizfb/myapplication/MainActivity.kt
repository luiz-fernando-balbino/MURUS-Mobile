package com.luizfb.myapplication

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luizfb.myapplication.ui.connection.ConnectionScreen
import com.luizfb.myapplication.ui.connection.ConnectionViewModel
import com.luizfb.myapplication.ui.connection.ConnectionViewModelFactory
import com.luizfb.myapplication.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                val viewModel: ConnectionViewModel = viewModel(
                    factory = ConnectionViewModelFactory(applicationContext)
                )
                ConnectionScreen(viewModel = viewModel)
            }
        }
    }
}
