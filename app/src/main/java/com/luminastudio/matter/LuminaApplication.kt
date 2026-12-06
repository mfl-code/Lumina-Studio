package com.luminastudio.matter

import android.app.Application
import com.luminastudio.matter.data.local.KeystoreFabricStore
import com.luminastudio.matter.data.local.LuminaDatabase
import com.luminastudio.matter.data.repository.LuminaRepository
import com.luminastudio.matter.matter.BleCommissioningScanner
import com.luminastudio.matter.matter.LocalMdnsBrowser
import com.luminastudio.matter.matter.MatterClientProvider
import com.luminastudio.matter.scheduler.ScheduleAlarmScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LuminaContainer(application: Application) {
    private val database = LuminaDatabase.getInstance(application)
    val fabricStore = KeystoreFabricStore(application)
    val matterClient = MatterClientProvider.create(application)
    val bleScanner = BleCommissioningScanner(application)
    val mdnsBrowser = LocalMdnsBrowser(application)
    val alarmScheduler = ScheduleAlarmScheduler(application)

    val repository = LuminaRepository(
        bulbDao = database.bulbDao(),
        presetDao = database.presetDao(),
        scheduleDao = database.scheduleDao(),
        fabricStore = fabricStore,
        matterClient = matterClient,
        alarmScheduler = alarmScheduler
    )
}

class LuminaApplication : Application() {
    lateinit var container: LuminaContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = LuminaContainer(this)
        appScope.launch {
            container.repository.initialize()
            container.repository.rescheduleAllEnabled()
        }
    }
}
