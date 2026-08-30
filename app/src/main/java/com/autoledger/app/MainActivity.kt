package com.autoledger.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.autoledger.app.ui.AppRoot
import com.autoledger.app.ui.theme.AutoLedgerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repo = (application as AutoLedgerApp).repo
        setContent {
            AutoLedgerTheme {
                AppRoot(repo)
            }
        }
    }
}
