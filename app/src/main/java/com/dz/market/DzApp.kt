package com.dz.market

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.dz.market.data.seed.MarketplaceSeeder
import com.dz.market.feature.sourcemonitor.worker.SourceMonitorWorker
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class DzApp : Application(), Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var seeder: MarketplaceSeeder

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        SourceMonitorWorker.schedule(this)
        // استيراد كتالوج المواقع عند أول تشغيل، ثم فحص أولي لها
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { if (seeder.seed()) SourceMonitorWorker.runNow(this@DzApp) }
        }
    }
}
