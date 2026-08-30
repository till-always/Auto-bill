package com.autoledger.app

import android.app.Application
import com.autoledger.app.data.AppDatabase
import com.autoledger.app.data.LedgerRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AutoLedgerApp : Application() {

    lateinit var repo: LedgerRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val db = AppDatabase.build(this)
        repo = LedgerRepository(db)
        appScope.launch { runCatching { repo.ensureSeeded() } }
    }
}
