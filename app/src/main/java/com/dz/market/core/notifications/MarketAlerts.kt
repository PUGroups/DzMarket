package com.dz.market.core.notifications

import com.dz.market.domain.util.Bidi
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.dz.market.MainActivity
import com.dz.market.R
import com.dz.market.core.database.NotificationDao
import com.dz.market.core.database.ProductDao
import com.dz.market.core.database.WatchlistDao
import com.dz.market.core.database.entity.DiscoveredListingEntity
import com.dz.market.core.database.entity.NotificationEntity
import com.dz.market.core.datastore.SettingsStore
import com.dz.market.data.repository.PriceHistoryRepository
import com.dz.market.domain.market.AlertRules
import com.dz.market.domain.market.PriceAlert
import com.dz.market.domain.model.DataOrigin
import com.dz.market.domain.util.MoneyFormat
import com.dz.market.feature.sourcemonitor.domain.Finding
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** كل تنبيه يُحفظ في شاشة الإشعارات أولاً، ثم يظهر في شريط أندرويد إن سمح المستخدم. */
class MarketAlerts @Inject constructor(
    @ApplicationContext private val ctx: Context, private val dao: NotificationDao, private val products: ProductDao,
    private val watch: WatchlistDao, private val prices: PriceHistoryRepository, private val settings: SettingsStore
) {
    /** سعر جديد لإعلان أضافه المستخدم إلى منتجاته: يدخل سجل أسعار المنتج، ثم نفحص قواعد التنبيه. */
    suspend fun onLinkedPrice(old: DiscoveredListingEntity, newMinor: Long, currency: String, now: Long) {
        val product = products.getById(old.productId ?: return) ?: return
        if (product.archived) return
        prices.record(product.id, newMinor, currency, old.sourceId, old.seller, originalUrl = old.url, origin = DataOrigin.IMPORTED, at = now)
        val previous = old.priceMinor.takeIf { old.currency == currency }
        val target = watch.itemsFor(product.id).mapNotNull { it.targetMinor }.maxOrNull().takeIf { product.currency == currency }
        val alert = AlertRules.evaluate(previous, newMinor, target, settings.current().alertPercent) ?: return
        val title = when (alert) { PriceAlert.TARGET_REACHED -> Finding.ALERT_TARGET; PriceAlert.PRICE_DOWN -> Finding.ALERT_DOWN; PriceAlert.PRICE_UP -> Finding.ALERT_UP }
        val price = MoneyFormat.format(newMinor, currency)
        val body = if (previous == null) "${Bidi.auto(product.name)}: $price" else Finding.ALERT_PRICE_BODY.text(product.name, MoneyFormat.format(previous, currency), price)
        post(alert.name, title.text(), body, product.id.hashCode())
    }

    suspend fun onNewListings(source: String, count: Int) =
        post("NEW_PRODUCTS", Finding.ALERT_NEW.text(), Finding.ALERT_NEW_BODY.text(source, count), ("new$source").hashCode())

    suspend fun onSourceChange(sourceId: String, name: String, message: String) =
        post("SOURCE", Finding.ALERT_SOURCE.text(name), message, sourceId.hashCode())

    /** تُحفظ رموزاً (Finding) لتظهر دائماً بلغة التطبيق الحالية، وتُترجم هنا لشريط أندرويد. */
    private suspend fun post(type: String, title: String, body: String, id: Int) {
        dao.insert(NotificationEntity(type = type, title = title, body = body))
        fun say(s: String) = Finding.render(s) { i, a -> ctx.getString(i, *a) }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("market", ctx.getString(R.string.nav_notifications), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(id, NotificationCompat.Builder(ctx, "market").setSmallIcon(R.drawable.ic_notification).setContentTitle(say(title)).setContentText(say(body))
            .setStyle(NotificationCompat.BigTextStyle().bigText(say(body))).setContentIntent(open).setAutoCancel(true).build())
    }
}
