package com.navpatr.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.navpatr.app.ui.NavPatrApp
import com.navpatr.core.designsystem.NavPatrTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels { factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NavPatrTheme { NavPatrApp(viewModel) }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.environment.nearby?.start()
    }

    override fun onStop() {
        viewModel.environment.nearby?.stop()
        super.onStop()
    }

    private companion object {
        val factory: ViewModelProvider.Factory =
            viewModelFactory {
                initializer { MainViewModel(createEnvironment(checkNotNull(this[APPLICATION_KEY]))) }
            }
    }
}
