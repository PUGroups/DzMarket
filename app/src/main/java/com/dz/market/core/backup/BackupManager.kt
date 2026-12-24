package com.dz.market.core.backup

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.dz.market.core.database.DzDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject

/** نسخة كاملة من قاعدة البيانات في ملف واحد يختار المستخدم مكانه. المفاتيح السرية غير مشمولة. */
class BackupManager @Inject constructor(@ApplicationContext private val ctx: Context, private val db: DzDatabase) {

    suspend fun export(to: Uri) = withContext(Dispatchers.IO) {
        checkpoint()
        val out = ctx.contentResolver.openOutputStream(to, "wt") ?: throw IOException("cannot open")
        out.use { o -> ctx.getDatabasePath(DzDatabase.NAME).inputStream().use { it.copyTo(o) } }
        Unit
    }

    /** ينسخ الملف ويفحصه أولاً. لا يُمس شيء من البيانات الحالية إن كان غير صالح (يعيد false). */
    suspend fun restore(from: Uri): Boolean = withContext(Dispatchers.IO) {
        val tmp = File(ctx.cacheDir, "restore.db")
        try {
            (ctx.contentResolver.openInputStream(from) ?: return@withContext false).use { i -> tmp.outputStream().use { i.copyTo(it) } }
            if (!isValid(tmp)) return@withContext false
            val live = ctx.getDatabasePath(DzDatabase.NAME)
            checkpoint(); db.close()
            // النسخة السابقة تبقى بجانبها احتياطاً
            live.copyTo(File(live.path + ".before_restore"), overwrite = true)
            tmp.copyTo(live, overwrite = true)
            File(live.path + "-wal").delete(); File(live.path + "-shm").delete()
            true
        } finally { tmp.delete() }
    }

    /** بعد الاستعادة: كل الكائنات تحمل القاعدة القديمة المغلقة، فلا بد من عملية جديدة. */
    fun restart() {
        ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }
        Runtime.getRuntime().exit(0)
    }

    private fun checkpoint() { db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() } }

    companion object {
        fun isValid(f: File): Boolean = runCatching {
            // نفحص التوقيع قبل الفتح: SQLite يحذف محتوى ملف تالف بدل رفضه
            val magic = f.inputStream().use { s -> ByteArray(16).also { s.read(it) } }
            if (!String(magic).startsWith("SQLite format 3")) return false
            SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY).use { d ->
                val ok = d.rawQuery("PRAGMA quick_check(1)", null).use { it.moveToFirst() && it.getString(0) == "ok" }
                val tables = d.rawQuery("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN ('products','price_history','room_master_table')", null).use { it.moveToFirst(); it.getInt(0) }
                ok && tables == 3 && d.version in 1..DzDatabase.VERSION
            }
        }.getOrDefault(false)
    }
}
