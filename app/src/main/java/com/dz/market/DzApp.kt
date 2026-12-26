package com.dz.market

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import com.dz.market.core.datastore.SettingsStore
import com.dz.market.data.seed.MarketplaceSeeder
import com.dz.market.feature.sourcemonitor.data.SourceFetcher
import com.dz.market.feature.sourcemonitor.worker.SourceMonitorWorker
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class DzApp : Application(), Configuration.Provider, ImageLoaderFactory {
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var seeder: MarketplaceSeeder
    @Inject lateinit var settings: SettingsStore

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    @Inject lateinit var client: OkHttpClient

    /** صور المنتجات تُطلب بنفس هوية التطبيق الصريحة. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this).crossfade(true)
        // الافتراضي حتى 250 م.ب؛ 30 تكفي الصور المصغّرة
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("image_cache")).maxSizeBytes(30L * 1024 * 1024).build() }.okHttpClient {
        client.newBuilder().addInterceptor { c -> c.proceed(c.request().newBuilder().header("User-Agent", SourceFetcher.USER_AGENT).build()) }.build()
    }.build()

    override fun onCreate() {
        super.onCreate()
        // استيراد كتالوج المواقع عند أول تشغيل، ثم فحص أولي لها
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            SourceMonitorWorker.schedule(this@DzApp, settings.current())
            runCatching { if (seeder.seed()) SourceMonitorWorker.runNow(this@DzApp) }
        }
    }
}
