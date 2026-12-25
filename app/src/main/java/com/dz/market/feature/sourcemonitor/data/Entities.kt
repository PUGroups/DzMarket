package com.dz.market.feature.sourcemonitor.data

import androidx.room.*
import com.dz.market.domain.quality.GoodsRule
import com.dz.market.domain.quality.SourceVerdict
import com.dz.market.feature.sourcemonitor.domain.ValueType
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "monitored_sources")
data class MonitoredSourceEntity(
    @PrimaryKey val sourceId: String,
    val name: String,
    val url: String,
    val intervalHours: Int = 12,
    val enabled: Boolean = true,
    val lastCheckedAt: Long? = null,
    val healthScore: Int = 100,
    /** true = تحميل الصفحة عبر المتصفح الخفي (WebView) لتنفيذ JavaScript */
    val renderJs: Boolean = false,
    val waitSelector: String? = null,
    val marketplaceId: String? = null
)

@Entity(tableName = "selector_rules", indices = [Index("sourceId")])
data class SelectorRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: String, val name: String, val css: String,
    val attr: String? = null, val type: ValueType = ValueType.TEXT
)

@Entity(tableName = "source_snapshots", indices = [Index("sourceId", "takenAt")])
data class SnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: String, val takenAt: Long, val json: String
)

@Entity(tableName = "source_change_events", indices = [Index("sourceId", "detectedAt")])
data class ChangeEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: String, val detectedAt: Long,
    val type: String, val severity: String, val message: String,
    val acknowledged: Boolean = false
)

/** ما يتوقعه المستخدم في هذه الصفحة. الكلمات مفصولة بفواصل. */
@Entity(tableName = "source_category_rules")
data class SourceCategoryRuleEntity(
    @PrimaryKey val sourceId: String, val categoryKey: String? = null,
    val includeWords: String = "", val excludeWords: String = ""
) {
    fun toRule(): GoodsRule? {
        fun split(s: String) = s.split(',', '،').map { it.trim() }.filter { it.isNotEmpty() }
        return GoodsRule(categoryKey, split(includeWords), split(excludeWords)).takeIf { it.categoryKey != null || it.include.isNotEmpty() }
    }
}

/** نتيجة كل فحص: صدق البيانات ونوع السلع. إضافة فقط ليرى المستخدم التغيّر عبر الزمن. */
@Entity(tableName = "source_observations", indices = [Index("sourceId", "checkedAt")])
data class SourceObservationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: String, val checkedAt: Long,
    val total: Int, val trusted: Int, val sampled: Int, val confirmed: Int,
    val contentHash: String, val verdict: SourceVerdict,
    val matchPercent: Int? = null,
    /** JSON: مفتاح الفئة → عدد الإعلانات */
    val distribution: String = "{}",
    val heading: String? = null
)

@Dao
interface SourceMonitorDao {
    @Query("SELECT * FROM source_category_rules") fun goodsRules(): Flow<List<SourceCategoryRuleEntity>>
    @Query("SELECT * FROM source_category_rules WHERE sourceId = :id") suspend fun goodsRule(id: String): SourceCategoryRuleEntity?
    @Upsert suspend fun upsertGoodsRule(r: SourceCategoryRuleEntity)
    @Insert suspend fun insertObservation(o: SourceObservationEntity)
    @Query("SELECT * FROM source_observations WHERE sourceId = :id ORDER BY checkedAt DESC, id DESC LIMIT 60") suspend fun observations(id: String): List<SourceObservationEntity>
    @Query("SELECT * FROM source_observations WHERE checkedAt > :since ORDER BY checkedAt DESC, id DESC") fun observationsSince(since: Long): Flow<List<SourceObservationEntity>>
    @Query("UPDATE monitored_sources SET enabled = 0 WHERE marketplaceId = :marketplaceId") suspend fun disableAllOf(marketplaceId: String)
    @Query("UPDATE monitored_sources SET enabled = 0 WHERE sourceId = :sourceId") suspend fun disable(sourceId: String)
    @Query("SELECT * FROM monitored_sources ORDER BY name") fun sources(): Flow<List<MonitoredSourceEntity>>
    @Query("SELECT * FROM monitored_sources WHERE enabled = 1") suspend fun enabledSources(): List<MonitoredSourceEntity>
    @Query("UPDATE monitored_sources SET intervalHours = :hours") suspend fun setIntervalForAll(hours: Int)
    @Upsert suspend fun upsertSource(s: MonitoredSourceEntity)
    @Query("SELECT * FROM monitored_sources WHERE sourceId = :id") suspend fun source(id: String): MonitoredSourceEntity?
    /** عمودان فقط: الفحص قد يستغرق دقيقة ولا يجوز أن يمحو تعديلاً حفظه المستخدم أثناءه. */
    @Query("UPDATE monitored_sources SET lastCheckedAt = :at, healthScore = :health WHERE sourceId = :id") suspend fun setChecked(id: String, at: Long, health: Int)
    @Query("DELETE FROM selector_rules WHERE sourceId = :id") suspend fun deleteRules(id: String)
    @Query("DELETE FROM source_snapshots WHERE sourceId = :id") suspend fun deleteSnapshots(id: String)
    @Query("UPDATE source_change_events SET acknowledged = 1 WHERE sourceId = :id") suspend fun acknowledgeAll(id: String)
    @Transaction suspend fun saveConfig(s: MonitoredSourceEntity, rules: List<SelectorRuleEntity>, restart: Boolean) {
        upsertSource(s)
        deleteRules(s.sourceId)
        rules.forEach { insertRule(it) }
        if (restart) { deleteSnapshots(s.sourceId); acknowledgeAll(s.sourceId) }
    }
    @Query("SELECT * FROM selector_rules WHERE sourceId = :id") suspend fun rules(id: String): List<SelectorRuleEntity>
    @Insert suspend fun insertRule(r: SelectorRuleEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertSourceIfAbsent(s: MonitoredSourceEntity)
    @Query("SELECT * FROM monitored_sources WHERE marketplaceId = :marketplaceId") suspend fun sourcesOf(marketplaceId: String): List<MonitoredSourceEntity>
    @Query("SELECT * FROM source_snapshots WHERE sourceId = :id ORDER BY takenAt DESC LIMIT 1") suspend fun lastSnapshot(id: String): SnapshotEntity?
    @Insert suspend fun insertSnapshot(s: SnapshotEntity)
    @Query("DELETE FROM source_snapshots WHERE sourceId = :id AND takenAt < (SELECT MIN(takenAt) FROM (SELECT takenAt FROM source_snapshots WHERE sourceId = :id ORDER BY takenAt DESC LIMIT 30))")
    suspend fun pruneSnapshots(id: String)
    @Insert suspend fun insertEvents(e: List<ChangeEventEntity>)
    @Query("SELECT * FROM source_change_events ORDER BY detectedAt DESC LIMIT 200") fun events(): Flow<List<ChangeEventEntity>>
    /** الاطلاع على تغيير يشمل تكراراته السابقة من نفس النوع والمصدر. */
    @Query("UPDATE source_change_events SET acknowledged = 1 WHERE sourceId = :sourceId AND type = :type AND id <= :id")
    suspend fun acknowledge(sourceId: String, type: String, id: Long)
    @Query("SELECT COUNT(*) FROM source_change_events WHERE sourceId = :id AND severity = 'CRITICAL' AND acknowledged = 0")
    suspend fun openCriticalCount(id: String): Int
    @Query("SELECT DISTINCT sourceId FROM source_change_events WHERE severity = 'CRITICAL' AND acknowledged = 0")
    fun pausedSourceIds(): Flow<List<String>>
}
