package io.idnow.sentinel.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.idnow.sentinel.sample.navigation.AppNavGraph
import io.idnow.sentinel.sample.theme.SentinelSampleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SentinelSampleTheme {
                AppNavGraph()
            }
        }
    }
}
