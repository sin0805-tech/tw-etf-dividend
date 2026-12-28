package com.twetf.dividend

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.twetf.dividend.ui.MainApp
import com.twetf.dividend.ui.theme.TwEtfTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as DividendApp).container
        setContent {
            TwEtfTheme {
                MainApp(container = container)
            }
        }
    }
}
