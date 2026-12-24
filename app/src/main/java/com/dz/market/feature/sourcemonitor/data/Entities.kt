package com.dz.market.feature.sourcemonitor.data

import androidx.room.*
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

@Dao
interface SourceMonitorDao {
    @Query("SELECT * FROM monitored_sources ORDER BY name") fun sources(): Flow<List<MonitoredSourceEntity>>
    @Query("SELECT * FROM monitored_sources WHERE enabled = 1") suspend fun enabledSources(): List<MonitoredSourceEntity>
    @Upsert suspend fun upsertSource(s: MonitoredSourceEntity)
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
