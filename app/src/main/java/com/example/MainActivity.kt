package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainScaffold
import com.example.ui.RoutineViewModel
import com.example.ui.theme.MadrasaRoutineTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MadrasaRoutineTheme {
                val routineViewModel: RoutineViewModel = viewModel()
                MainScaffold(viewModel = routineViewModel)
            }
        }
    }
}
