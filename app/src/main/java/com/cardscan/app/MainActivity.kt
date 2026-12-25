package com.cardscan.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cardscan.app.ui.CardScanRoot
import com.cardscan.app.ui.MainViewModel
import com.cardscan.app.ui.MainViewModelFactory
import com.cardscan.app.ui.theme.CardScanTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as CardScanApp

        setContent {
            val viewModel: MainViewModel = viewModel(
                factory = MainViewModelFactory(app.repository)
            )
            CardScanTheme {
                CardScanRoot(viewModel = viewModel)
            }
        }
    }
}
