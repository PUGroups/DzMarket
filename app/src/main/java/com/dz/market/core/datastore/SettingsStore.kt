package com.dz.market.core.datastore

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.dz.market.domain.ai.AiProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM, val wifiOnly: Boolean = false, val checkHours: Int = 12, val alertPercent: Int = 5,
    val aiProvider: AiProvider = AiProvider.ANTHROPIC, val aiUrl: String = AiProvider.ANTHROPIC.defaultUrl, val aiModel: String = AiProvider.ANTHROPIC.defaultModel
)

/** auto: null = لم يختر المستخدم بعد. publishedAt: وقت نشر آخر أسعار جُلبت، 0 إن كانت الأسعار من إدخاله. */
data class RatesState(val auto: Boolean? = null, val publishedAt: Long = 0)

private val Context.store by preferencesDataStore("settings")

@Singleton
class SettingsStore @Inject constructor(@ApplicationContext private val ctx: Context) {
    private object K {
        val theme = stringPreferencesKey("theme"); val wifi = booleanPreferencesKey("wifi_only"); val hours = intPreferencesKey("check_hours")
        val alert = intPreferencesKey("alert_percent"); val provider = stringPreferencesKey("ai_provider"); val url = stringPreferencesKey("ai_url"); val model = stringPreferencesKey("ai_model")
        val ratesAuto = booleanPreferencesKey("rates_auto"); val ratesAt = longPreferencesKey("rates_published_at")
    }

    val flow: Flow<AppSettings> = ctx.store.data.map { p ->
        val d = AppSettings()
        val provider = AiProvider.entries.firstOrNull { it.name == p[K.provider] } ?: d.aiProvider
        AppSettings(
            theme = ThemeMode.entries.firstOrNull { it.name == p[K.theme] } ?: d.theme, wifiOnly = p[K.wifi] ?: d.wifiOnly,
            checkHours = (p[K.hours] ?: d.checkHours).coerceIn(6, 48), alertPercent = (p[K.alert] ?: d.alertPercent).coerceIn(1, 50),
            aiProvider = provider, aiUrl = p[K.url] ?: provider.defaultUrl, aiModel = p[K.model] ?: provider.defaultModel
        )
    }

    val rates: Flow<RatesState> = ctx.store.data.map { p -> RatesState(p[K.ratesAuto], p[K.ratesAt] ?: 0) }
    suspend fun saveRates(r: RatesState) { ctx.store.edit { p -> r.auto?.let { p[K.ratesAuto] = it }; p[K.ratesAt] = r.publishedAt } }

    suspend fun current() = flow.first()

    suspend fun save(s: AppSettings) {
        ctx.store.edit { p ->
            p[K.theme] = s.theme.name; p[K.wifi] = s.wifiOnly; p[K.hours] = s.checkHours; p[K.alert] = s.alertPercent
            p[K.provider] = s.aiProvider.name; p[K.url] = s.aiUrl.trim(); p[K.model] = s.aiModel.trim()
        }
    }
}

enum class SecretName { AI_KEY, ENVATO_TOKEN }

/** مفاتيح المستخدم: AES-GCM بمفتاح داخل Android Keystore لا يغادر الجهاز. لا تدخل النسخة الاحتياطية ولا السجلات. */
@Singleton
class SecretStore @Inject constructor(@ApplicationContext private val ctx: Context) {
    private fun pref(n: SecretName) = stringPreferencesKey("secret_" + n.name)
    val present: Flow<Set<SecretName>> = ctx.store.data.map { p -> SecretName.entries.filterTo(mutableSetOf()) { p[pref(it)] != null } }

    suspend fun put(n: SecretName, value: String) {
        val v = value.trim()
        if (v.isEmpty()) { ctx.store.edit { it.remove(pref(n)) }; return }
        val c = Cipher.getInstance(ALGO).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val enc = Base64.encodeToString(c.iv + c.doFinal(v.toByteArray()), Base64.NO_WRAP)
        ctx.store.edit { it[pref(n)] = enc }
    }

    /** null أيضاً إذا أُبطل مفتاح Keystore (استعادة الجهاز مثلاً): يعيد المستخدم إدخال المفتاح. */
    suspend fun get(n: SecretName): String? = runCatching {
        val raw = Base64.decode(ctx.store.data.first()[pref(n)] ?: return null, Base64.NO_WRAP)
        val c = Cipher.getInstance(ALGO).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, IV)) }
        String(c.doFinal(raw, IV, raw.size - IV))
    }.getOrNull()

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }

    private companion object { const val ALIAS = "dz_market_secrets"; const val ALGO = "AES/GCM/NoPadding"; const val IV = 12 }
}
