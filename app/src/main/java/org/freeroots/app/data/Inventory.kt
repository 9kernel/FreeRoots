package org.freeroots.app.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import org.freeroots.core.Point
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()
fun today(): String = LocalDate.now().toString()

@Serializable
enum class Health { UNKNOWN, ALIVE, STRESSED, DEAD, REMOVED, MISSING }

@Serializable
enum class TreeRecordType { PLANTED, OBSERVED }

@Serializable
enum class EventKind {
    PLANTING, WATERING, FERTILIZING, PRUNING, MEASUREMENT, INSPECTION, PHOTO,
    FLOWERING, FRUITING, GERMINATION, PROTECTION, PROTECTION_REMOVAL, PEST_CONTROL,
    BIODIVERSITY, DAMAGE, TRANSPLANT, RELOCATION, REPLANTING, DEATH, REMOVAL, NOTE, RAIN, CUSTOM
}

@Serializable
@Entity
data class Project(@PrimaryKey val id: String = newId(), val name: String, val description: String, val start: String = today())

@Serializable
@Entity(
    foreignKeys = [
        ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"]),
        ForeignKey(entity = PlantingArea::class, parentColumns = ["id"], childColumns = ["parentId"])
    ],
    indices = [Index("projectId"), Index("parentId")]
)
data class PlantingArea(
    @PrimaryKey val id: String = newId(), val name: String, val projectId: String?,
    val parentId: String? = null, val geometry: String = "", val notes: String = ""
)

@Serializable
@Entity
data class Species(
    @PrimaryKey val id: String = newId(), val scientific: String, val common: String,
    val family: String = "", val genus: String = "", val origin: String = "", val synonyms: String = "", val source: String? = null
)

@Serializable
@Entity(
    foreignKeys = [ForeignKey(entity = PlantingArea::class, parentColumns = ["id"], childColumns = ["areaId"])],
    indices = [Index("areaId")]
)
data class PlantingBatch(
    @PrimaryKey val id: String = newId(), val areaId: String, val count: Int, val species: String,
    val date: String = today(), val survivors: Int? = null
)

@Serializable
@Entity(
    foreignKeys = [
        ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"]),
        ForeignKey(entity = PlantingArea::class, parentColumns = ["id"], childColumns = ["areaId"]),
        ForeignKey(entity = PlantingBatch::class, parentColumns = ["id"], childColumns = ["batchId"])
    ],
    indices = [Index("projectId"), Index("areaId"), Index("batchId"), Index(value = ["archived", "latitude", "longitude"]),
        Index(value = ["archived", "date", "id"]), Index("nextWater"), Index("maintenance")]
)
data class Tree(
    @PrimaryKey val id: String = newId(), val name: String, val sequence: Long = 0,
    val common: String = "", val scientific: String = "", val date: String = today(),
    val approximate: Boolean = false, val heightCm: Double? = null, val diameterCm: Double? = null,
    val origin: String = "", val latitude: Double? = null, val longitude: Double? = null,
    val altitude: Double? = null, val accuracy: Float? = null, val reference: String = "",
    val address: String = "", val projectId: String? = null, val areaId: String? = null,
    val batchId: String? = null, val notes: String = "", val soil: String = "", val light: String = "",
    val health: Health = Health.UNKNOWN, val waterDays: Long? = null, val litres: Double? = null,
    val nextWater: String? = null, val maintenance: String? = null, val tags: String = "",
    val archived: Boolean = false, val wateringWeekdays: String = "", val waterEnd: String? = null,
    val waterSuspendedUntil: String? = null, val waterTime: String? = null, val reminderAdvance: Int = 0,
    @ColumnInfo(defaultValue = "'PLANTED'") val recordType: TreeRecordType = TreeRecordType.PLANTED
) {
    fun point(): Point? = latitude?.let { lat -> longitude?.let { Point(lat, it) } }
}

@Serializable
@Entity(indices = [Index(value = ["archived", "nextWater"])])
data class TreeGroup(
    @PrimaryKey val id: String = newId(), val name: String, val notes: String = "",
    val waterDays: Long? = null, val litres: Double? = null, val nextWater: String? = null,
    val wateringWeekdays: String = "", val waterEnd: String? = null, val waterSuspendedUntil: String? = null,
    val waterTime: String? = null, val reminderAdvance: Int = 0, val archived: Boolean = false
)

@Serializable
@Entity(
    primaryKeys = ["groupId", "treeId"],
    foreignKeys = [
        ForeignKey(entity = TreeGroup::class, parentColumns = ["id"], childColumns = ["groupId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Tree::class, parentColumns = ["id"], childColumns = ["treeId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("treeId")]
)
data class TreeGroupMember(val groupId: String, val treeId: String)

@Serializable
@Entity(
    foreignKeys = [
        ForeignKey(entity = Tree::class, parentColumns = ["id"], childColumns = ["treeId"]),
        ForeignKey(entity = PlantingArea::class, parentColumns = ["id"], childColumns = ["areaId"]),
        ForeignKey(entity = TreeGroup::class, parentColumns = ["id"], childColumns = ["groupId"]),
        ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = ActivityPlan::class, parentColumns = ["id"], childColumns = ["planId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index(value = ["treeId", "timestamp", "id"], orders = [Index.Order.ASC, Index.Order.DESC, Index.Order.ASC]),
        Index(value = ["areaId", "timestamp"]), Index(value = ["timestamp", "id"], orders = [Index.Order.DESC, Index.Order.ASC]),
        Index("corrects"), Index("groupId"), Index(value = ["projectId", "timestamp"]), Index("planId")]
)
data class CareEvent(
    @PrimaryKey val id: String = newId(), val treeId: String? = null, val areaId: String? = null,
    val kind: EventKind, val timestamp: Long = Instant.now().toEpochMilli(), val notes: String = "",
    val amount: Double? = null, val heightCm: Double? = null, val diameterCm: Double? = null,
    val latitude: Double? = null, val longitude: Double? = null, val corrects: String? = null,
    @ColumnInfo(defaultValue = "''") val title: String = "", val durationMinutes: Double? = null, val groupId: String? = null,
    val projectId: String? = null, val planId: String? = null, val amountUnit: String? = null
)

@Serializable
@Entity(
    foreignKeys = [
        ForeignKey(entity = Tree::class, parentColumns = ["id"], childColumns = ["treeId"]),
        ForeignKey(entity = CareEvent::class, parentColumns = ["id"], childColumns = ["eventId"]),
        ForeignKey(entity = PlantingArea::class, parentColumns = ["id"], childColumns = ["areaId"])
    ],
    indices = [Index(value = ["treeId", "timestamp"]), Index("eventId"), Index("areaId")]
)
data class Photo(
    @PrimaryKey val id: String = newId(), val treeId: String?, val eventId: String? = null,
    val areaId: String? = null, val timestamp: Long = Instant.now().toEpochMilli(),
    val latitude: Double? = null, val longitude: Double? = null
) {
    fun point(): Point? = latitude?.let { lat -> longitude?.let { Point(lat, it) } }
}

@Serializable
@Entity(
    foreignKeys = [
        ForeignKey(entity = Project::class, parentColumns = ["id"], childColumns = ["projectId"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = PlantingArea::class, parentColumns = ["id"], childColumns = ["areaId"], onDelete = ForeignKey.SET_NULL)
    ],
    indices = [Index("projectId"), Index("areaId"), Index("nextDue")]
)
data class PhotoStation(
    @PrimaryKey val id: String = newId(), val name: String, val projectId: String? = null, val areaId: String? = null,
    val latitude: Double? = null, val longitude: Double? = null, val bearing: Double? = null,
    val intervalDays: Long? = null, val nextDue: String? = null, val notes: String = ""
) {
    fun point(): Point? = latitude?.let { lat -> longitude?.let { Point(lat, it) } }
}

@Serializable
@Entity(
    foreignKeys = [
        ForeignKey(entity = Photo::class, parentColumns = ["id"], childColumns = ["photoId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = PhotoStation::class, parentColumns = ["id"], childColumns = ["stationId"], onDelete = ForeignKey.CASCADE)
    ],
    indices = [Index("stationId")]
)
data class StationPhoto(@PrimaryKey val photoId: String, val stationId: String)

@Serializable
@Entity(foreignKeys = [ForeignKey(entity = CareEvent::class, parentColumns = ["id"], childColumns = ["eventId"])],
    indices = [Index("eventId")])
data class AudioNote(@PrimaryKey val id: String = newId(), val eventId: String, val timestamp: Long = Instant.now().toEpochMilli())

@Serializable
@Entity(foreignKeys = [
    ForeignKey(entity = Tree::class, parentColumns = ["id"], childColumns = ["treeId"])
], indices = [Index("treeId"), Index(value = ["done", "date"])])
data class ActivityPlan(
    @PrimaryKey val id: String = newId(), val treeId: String? = null, val kind: EventKind,
    val date: String, val notes: String = "", val done: Boolean = false,
    @ColumnInfo(defaultValue = "''") val title: String = "", val repeatDays: Long? = null, val seriesId: String? = null
)

@Serializable
@Entity(indices = [Index("water")])
data class RoutePoint(@PrimaryKey val id: String = newId(), val label: String, val latitude: Double, val longitude: Double,
    val water: Boolean, val notes: String = "") {
    fun point() = Point(latitude, longitude)
}

data class Totals(val total: Int, val alive: Int, val dead: Int, val removed: Int, val missing: Int, val unknown: Int,
    val waterDue: Int, val maintenanceDue: Int, val species: Int)
data class WaterTotals(val count: Int, val litres: Double, val known: Int)
data class CareOverview(val planted: Int, val observed: Int, val plantedAlive: Int, val plantedDead: Int, val waterToday: Int, val waterLate: Int)
data class GroupCount(val label: String, val count: Int)
data class BatchTotals(val seedlings: Long, val estimate: Long, val estimatedGroups: Int)
data class LatestWatering(val treeId: String, val timestamp: Long)
data class JournalDay(val day: String, val kind: String, val count: Int)
data class MapStop(val id: String, val latitude: Double, val longitude: Double)
data class MappedTree(@Embedded val tree: Tree, val mapLatitude: Double?, val mapLongitude: Double?) {
    fun positioned(): Tree = tree.copy(latitude = mapLatitude, longitude = mapLongitude)
}
data class ScheduleDay(val day: String, val count: Int)
data class GrowthMonth(
    val month: String, val meanHeight: Double?, val heightCount: Int,
    val meanDiameter: Double?, val diameterCount: Int
)

@Dao
interface InventoryDao {
    @Query("""
        SELECT * FROM Tree WHERE archived = :archived AND
        (name LIKE :query ESCAPE '\' OR scientific LIKE :query ESCAPE '\' OR
        common LIKE :query ESCAPE '\' OR tags LIKE :query ESCAPE '\')
        AND (:health IS NULL OR health = :health)
        AND (:project IS NULL OR projectId = :project)
        AND (:area IS NULL OR areaId = :area)
        ORDER BY CASE WHEN :byName THEN name END COLLATE NOCASE, date DESC, id LIMIT :limit OFFSET :offset
    """)
    suspend fun search(query: String, archived: Boolean, health: Health?, project: String?, area: String?,
        byName: Boolean, limit: Int, offset: Int): List<Tree>

    @Query("SELECT * FROM Tree WHERE id = :id")
    suspend fun tree(id: String): Tree?

    @Query("SELECT * FROM Tree WHERE id IN (:ids)")
    suspend fun treesByIds(ids: List<String>): List<Tree>

    @Query("SELECT * FROM TreeGroup WHERE archived = 0 ORDER BY name COLLATE NOCASE, id")
    suspend fun treeGroups(): List<TreeGroup>

    @Query("SELECT * FROM TreeGroup WHERE id = :id")
    suspend fun treeGroup(id: String): TreeGroup?

    @Query("SELECT * FROM TreeGroup")
    suspend fun allTreeGroups(): List<TreeGroup>

    @Query("SELECT * FROM TreeGroupMember")
    suspend fun allGroupMembers(): List<TreeGroupMember>

    @Query("SELECT treeId FROM TreeGroupMember WHERE groupId = :group")
    suspend fun groupMemberIds(group: String): List<String>

    @Query("SELECT t.* FROM Tree t JOIN TreeGroupMember m ON t.id = m.treeId WHERE m.groupId = :group ORDER BY t.name COLLATE NOCASE, t.id LIMIT 100 OFFSET :offset")
    suspend fun groupTrees(group: String, offset: Int): List<Tree>

    @Query("SELECT t.id FROM Tree t JOIN TreeGroupMember m ON t.id = m.treeId WHERE m.groupId = :group AND t.archived = 0")
    suspend fun activeGroupTreeIds(group: String): List<String>

    @Query("SELECT * FROM TreeGroup WHERE archived = 0 AND nextWater IS NOT NULL AND (:from IS NULL OR nextWater >= :from) AND (:until IS NULL OR nextWater <= :until) ORDER BY nextWater, id")
    suspend fun groupsInRange(from: String?, until: String?): List<TreeGroup>

    @Query("SELECT EXISTS(SELECT 1 FROM TreeGroup WHERE archived = 0 AND nextWater IS NOT NULL AND (waterSuspendedUntil IS NULL OR waterSuspendedUntil <= :date) AND date(nextWater, '-' || reminderAdvance || ' days') <= :date AND (waterTime IS NULL OR waterTime <= :time))")
    suspend fun groupWaterDue(date: String, time: String): Boolean

    @Query("SELECT COUNT(*) FROM ActivityPlan WHERE done = 0 AND date <= :date")
    suspend fun duePlanCount(date: String): Int

    @Query("SELECT COUNT(*) FROM Tree WHERE archived = 0 AND maintenance IS NOT NULL AND maintenance <= :date")
    suspend fun dueMaintenanceCount(date: String): Int

    @Query("SELECT COUNT(*) FROM Tree WHERE archived = 0 AND nextWater IS NOT NULL AND (waterSuspendedUntil IS NULL OR waterSuspendedUntil <= :date) AND date(nextWater, '-' || reminderAdvance || ' days') <= :date AND (waterTime IS NULL OR waterTime <= :time)")
    suspend fun dueWaterCount(date: String, time: String): Int

    @Query("SELECT MAX(timestamp) FROM CareEvent WHERE groupId = :group AND kind = 'WATERING' AND id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL)")
    suspend fun latestGroupWatering(group: String): Long?

    @Query("SELECT COALESCE(MAX(sequence), 0) + 1 FROM Tree")
    suspend fun nextSequence(): Long

    @Query("SELECT * FROM Tree WHERE archived = 0 AND latitude BETWEEN :south AND :north AND ((:west <= :east AND longitude BETWEEN :west AND :east) OR (:west > :east AND (longitude >= :west OR longitude <= :east))) ORDER BY latitude, longitude, id LIMIT :limit OFFSET :offset")
    suspend fun spatial(south: Double, north: Double, west: Double, east: Double, limit: Int, offset: Int): List<Tree>

    @Query("""
        SELECT * FROM Tree WHERE archived = 0 AND latitude BETWEEN :south AND :north
        AND ((:west <= :east AND longitude BETWEEN :west AND :east) OR (:west > :east AND (longitude >= :west OR longitude <= :east)))
        AND (name LIKE :query ESCAPE '\' OR scientific LIKE :query ESCAPE '\' OR common LIKE :query ESCAPE '\' OR tags LIKE :query ESCAPE '\')
        AND (:health IS NULL OR health = :health)
        AND (:due = 0 OR (nextWater <= :date AND (waterSuspendedUntil IS NULL OR waterSuspendedUntil <= :date)) OR maintenance <= :date)
        ORDER BY latitude, longitude, id LIMIT :limit
    """)
    suspend fun spatialFiltered(south: Double, north: Double, west: Double, east: Double, query: String,
        health: Health?, due: Boolean, date: String, limit: Int): List<Tree>

    @Query("""
        SELECT * FROM (
          SELECT t.*,
          COALESCE(t.latitude, (SELECT p.latitude FROM Photo p WHERE p.treeId = t.id
            AND p.latitude IS NOT NULL AND p.longitude IS NOT NULL ORDER BY p.timestamp DESC, p.id LIMIT 1)) AS mapLatitude,
          COALESCE(t.longitude, (SELECT p.longitude FROM Photo p WHERE p.treeId = t.id
            AND p.latitude IS NOT NULL AND p.longitude IS NOT NULL ORDER BY p.timestamp DESC, p.id LIMIT 1)) AS mapLongitude
          FROM Tree t WHERE t.archived = 0
          AND (:groupId IS NULL OR t.id IN (SELECT treeId FROM TreeGroupMember WHERE groupId = :groupId))
        ) WHERE mapLatitude BETWEEN :south AND :north AND
          ((:west <= :east AND mapLongitude BETWEEN :west AND :east) OR
           (:west > :east AND (mapLongitude >= :west OR mapLongitude <= :east)))
        ORDER BY sequence, id LIMIT :limit
    """)
    suspend fun mappedInBounds(south: Double, north: Double, west: Double, east: Double, groupId: String?, limit: Int): List<MappedTree>

    @Query("""
        SELECT id, latitude, longitude FROM (
          SELECT t.id, t.sequence, COALESCE(t.latitude, (SELECT p.latitude FROM Photo p WHERE p.treeId = t.id
            AND p.latitude IS NOT NULL AND p.longitude IS NOT NULL ORDER BY p.timestamp DESC, p.id LIMIT 1)) AS latitude,
            COALESCE(t.longitude, (SELECT p.longitude FROM Photo p WHERE p.treeId = t.id
            AND p.latitude IS NOT NULL AND p.longitude IS NOT NULL ORDER BY p.timestamp DESC, p.id LIMIT 1)) AS longitude
          FROM Tree t JOIN TreeGroupMember m ON m.treeId = t.id
          WHERE m.groupId = :groupId AND t.archived = 0
        ) WHERE latitude IS NOT NULL AND longitude IS NOT NULL ORDER BY sequence, id
    """)
    suspend fun groupMapStops(groupId: String): List<MapStop>

    @Query("""
        SELECT t.*, COALESCE(t.latitude, (SELECT p.latitude FROM Photo p WHERE p.treeId = t.id
          AND p.latitude IS NOT NULL AND p.longitude IS NOT NULL ORDER BY p.timestamp DESC, p.id LIMIT 1)) AS mapLatitude,
          COALESCE(t.longitude, (SELECT p.longitude FROM Photo p WHERE p.treeId = t.id
          AND p.latitude IS NOT NULL AND p.longitude IS NOT NULL ORDER BY p.timestamp DESC, p.id LIMIT 1)) AS mapLongitude
        FROM Tree t WHERE t.archived = 0
          AND (:groupId IS NULL OR t.id IN (SELECT treeId FROM TreeGroupMember WHERE groupId = :groupId))
          AND (t.latitude IS NOT NULL OR t.id IN (SELECT treeId FROM Photo WHERE latitude IS NOT NULL AND longitude IS NOT NULL))
        ORDER BY t.sequence, t.id LIMIT :limit OFFSET :offset
    """)
    suspend fun mappedForGroup(groupId: String?, limit: Int, offset: Int = 0): List<MappedTree>

    @Query("SELECT * FROM Tree WHERE archived = 0 AND latitude IS NOT NULL AND longitude IS NOT NULL ORDER BY date DESC, id LIMIT :limit")
    suspend fun mapped(limit: Int): List<Tree>

    @Query("SELECT * FROM Tree WHERE archived = 0 AND latitude IS NOT NULL AND longitude IS NOT NULL AND (nextWater <= :today OR maintenance <= :today) ORDER BY COALESCE(nextWater, maintenance) LIMIT :limit")
    suspend fun dueOnMap(today: String, limit: Int): List<Tree>

    @Query("""
        SELECT COUNT(*) AS total, COUNT(CASE WHEN health IN ('ALIVE','STRESSED') THEN 1 END) AS alive,
        COUNT(CASE WHEN health = 'DEAD' THEN 1 END) AS dead, COUNT(CASE WHEN health = 'REMOVED' THEN 1 END) AS removed,
        COUNT(CASE WHEN health = 'MISSING' THEN 1 END) AS missing, COUNT(CASE WHEN health = 'UNKNOWN' THEN 1 END) AS unknown,
        COUNT(CASE WHEN nextWater <= :date AND (waterSuspendedUntil IS NULL OR waterSuspendedUntil <= :date) THEN 1 END) AS waterDue,
        COUNT(CASE WHEN maintenance < :date THEN 1 END) AS maintenanceDue,
        COUNT(DISTINCT NULLIF(TRIM(scientific), '') COLLATE NOCASE) AS species FROM Tree WHERE archived = 0
    """)
    suspend fun totals(date: String): Totals

    @Query("""
        SELECT COUNT(CASE WHEN recordType = 'PLANTED' THEN 1 END) AS planted,
        COUNT(CASE WHEN recordType = 'OBSERVED' THEN 1 END) AS observed,
        COUNT(CASE WHEN recordType = 'PLANTED' AND health IN ('ALIVE','STRESSED') THEN 1 END) AS plantedAlive,
        COUNT(CASE WHEN recordType = 'PLANTED' AND health = 'DEAD' THEN 1 END) AS plantedDead,
        COUNT(CASE WHEN nextWater = :date AND (waterSuspendedUntil IS NULL OR waterSuspendedUntil <= :date) THEN 1 END) AS waterToday,
        COUNT(CASE WHEN nextWater < :date AND (waterSuspendedUntil IS NULL OR waterSuspendedUntil <= :date) THEN 1 END) AS waterLate
        FROM Tree WHERE archived = 0
    """)
    suspend fun careOverview(date: String): CareOverview

    @Query("SELECT COUNT(*) FROM CareEvent WHERE kind = 'NOTE' AND id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL)")
    suspend fun noteCount(): Int

    @Query("SELECT COUNT(*) AS count, COALESCE(SUM(amount), 0.0) AS litres, COUNT(amount) AS known FROM CareEvent WHERE kind = 'WATERING' AND id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL)")
    suspend fun waterTotals(): WaterTotals

    @Query("SELECT amount FROM CareEvent WHERE treeId = :tree AND kind = 'WATERING' AND amount IS NOT NULL AND id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL) ORDER BY timestamp DESC LIMIT 1")
    suspend fun latestWaterAmount(tree: String): Double?

    @Query("SELECT timestamp FROM CareEvent WHERE treeId = :tree AND kind = 'WATERING' AND id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL) ORDER BY timestamp DESC LIMIT 1")
    suspend fun latestWatering(tree: String): Long?

    @Query("SELECT treeId, MAX(timestamp) AS timestamp FROM CareEvent WHERE treeId IN (:ids) AND kind = 'WATERING' AND id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL) GROUP BY treeId")
    suspend fun latestWaterings(ids: List<String>): List<LatestWatering>

    @Query("UPDATE Tree SET maintenance = :date WHERE id = :tree")
    suspend fun rescheduleMaintenance(tree: String, date: String)

    @Query("SELECT * FROM PlantingArea WHERE id = :id")
    suspend fun area(id: String): PlantingArea?

    @Query("SELECT * FROM CareEvent WHERE id = :id")
    suspend fun event(id: String): CareEvent?

    @Query("SELECT EXISTS(SELECT 1 FROM CareEvent WHERE corrects = :id)")
    suspend fun isSuperseded(id: String): Boolean

    @Query("SELECT * FROM Photo WHERE id = :id")
    suspend fun photo(id: String): Photo?

    @Query("SELECT * FROM AudioNote WHERE id = :id")
    suspend fun audio(id: String): AudioNote?

    @Query("""
        WITH RECURSIVE mediaEvents(id) AS (
            SELECT eventId FROM Photo WHERE :media IN (1, 3) AND eventId IS NOT NULL
            UNION
            SELECT eventId FROM AudioNote WHERE :media IN (2, 3)
            UNION
            SELECT e.id FROM CareEvent e JOIN mediaEvents m ON e.corrects = m.id
        )
        SELECT e.* FROM CareEvent e WHERE e.id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL)
        AND (:tree IS NULL OR e.treeId = :tree)
        AND (:area IS NULL OR e.areaId = :area OR e.treeId IN (SELECT id FROM Tree WHERE areaId = :area))
        AND (:project IS NULL OR e.projectId = :project OR e.treeId IN (SELECT id FROM Tree WHERE projectId = :project)
             OR e.areaId IN (SELECT id FROM PlantingArea WHERE projectId = :project))
        AND (:kind IS NULL OR e.kind = :kind)
        AND (:from IS NULL OR e.timestamp >= :from) AND (:until IS NULL OR e.timestamp < :until)
        AND (e.notes LIKE :query ESCAPE '\' OR e.title LIKE :query ESCAPE '\')
        AND (:media = 0 OR EXISTS(SELECT 1 FROM mediaEvents m WHERE m.id = e.id))
        ORDER BY e.timestamp DESC, e.id LIMIT 50 OFFSET :offset
    """)
    suspend fun journalEvents(tree: String?, area: String?, project: String?, kind: EventKind?, from: Long?,
        until: Long?, query: String, media: Int, offset: Int): List<CareEvent>

    @Query("""
        SELECT strftime('%Y-%m-%d', e.timestamp / 1000.0, 'unixepoch', 'localtime') AS day,
        e.kind AS kind, COUNT(*) AS count FROM CareEvent e
        WHERE e.timestamp >= :from AND e.timestamp < :until
        AND e.id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL)
        AND (:tree IS NULL OR e.treeId = :tree)
        AND (:area IS NULL OR e.areaId = :area OR e.treeId IN (SELECT id FROM Tree WHERE areaId = :area))
        AND (:project IS NULL OR e.projectId = :project OR e.treeId IN (SELECT id FROM Tree WHERE projectId = :project)
             OR e.areaId IN (SELECT id FROM PlantingArea WHERE projectId = :project))
        AND (:kind IS NULL OR e.kind = :kind)
        GROUP BY day, e.kind ORDER BY day
    """)
    suspend fun journalDays(from: Long, until: Long, tree: String?, area: String?, project: String?,
        kind: EventKind?): List<JournalDay>

    @Query("""
        SELECT strftime('%Y-%m-%d', p.timestamp / 1000.0, 'unixepoch', 'localtime') AS day,
        'PHOTO' AS kind, COUNT(*) AS count FROM Photo p LEFT JOIN CareEvent e ON e.id = p.eventId
        WHERE p.timestamp >= :from AND p.timestamp < :until AND (e.id IS NULL OR e.kind != 'PHOTO')
        AND (e.id IS NULL OR e.id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL))
        GROUP BY day ORDER BY day
    """)
    suspend fun photoActivityDays(from: Long, until: Long): List<JournalDay>

    @Query("""
        SELECT date AS day, COUNT(*) AS count FROM ActivityPlan WHERE done = 0 AND date >= :from AND date < :until
        AND (:tree IS NULL OR treeId = :tree)
        AND (:area IS NULL OR treeId IN (SELECT id FROM Tree WHERE areaId = :area))
        AND (:project IS NULL OR treeId IN (SELECT id FROM Tree WHERE projectId = :project))
        AND (:kind IS NULL OR kind = :kind) GROUP BY date
        UNION ALL
        SELECT nextWater AS day, COUNT(*) AS count FROM Tree WHERE archived = 0 AND nextWater >= :from AND nextWater < :until
        AND (waterSuspendedUntil IS NULL OR nextWater >= waterSuspendedUntil)
        AND (:tree IS NULL OR id = :tree) AND (:area IS NULL OR areaId = :area)
        AND (:project IS NULL OR projectId = :project) AND (:kind IS NULL OR :kind = 'WATERING') GROUP BY nextWater
        UNION ALL
        SELECT nextWater AS day, COUNT(*) AS count FROM TreeGroup WHERE archived = 0 AND nextWater >= :from AND nextWater < :until
        AND (waterSuspendedUntil IS NULL OR nextWater >= waterSuspendedUntil)
        AND :tree IS NULL AND :area IS NULL AND :project IS NULL AND (:kind IS NULL OR :kind = 'WATERING') GROUP BY nextWater
        UNION ALL
        SELECT maintenance AS day, COUNT(*) AS count FROM Tree WHERE archived = 0 AND maintenance >= :from AND maintenance < :until
        AND (:tree IS NULL OR id = :tree) AND (:area IS NULL OR areaId = :area)
        AND (:project IS NULL OR projectId = :project) AND (:kind IS NULL OR :kind = 'INSPECTION') GROUP BY maintenance
    """)
    suspend fun scheduleDays(from: String, until: String, tree: String?, area: String?, project: String?,
        kind: EventKind?): List<ScheduleDay>

    @Query("SELECT * FROM CareEvent WHERE corrects = :id OR id = :id ORDER BY timestamp DESC, id")
    suspend fun correctionNeighbors(id: String): List<CareEvent>

    @Query("SELECT * FROM Photo WHERE eventId IN (:events) ORDER BY timestamp DESC")
    suspend fun photosForEvents(events: List<String>): List<Photo>

    @Query("SELECT * FROM AudioNote WHERE eventId IN (:events) ORDER BY timestamp DESC")
    suspend fun audioForEvents(events: List<String>): List<AudioNote>

    @Query("SELECT * FROM PlantingArea WHERE id IN (:ids)")
    suspend fun areasByIds(ids: List<String>): List<PlantingArea>

    @Query("SELECT * FROM Project WHERE id IN (:ids)")
    suspend fun projectsByIds(ids: List<String>): List<Project>

    @Query("""
        SELECT * FROM ActivityPlan WHERE done = 0
        AND (:from IS NULL OR date >= :from) AND (:until IS NULL OR date < :until)
        AND (:tree IS NULL OR treeId = :tree)
        AND (:area IS NULL OR treeId IN (SELECT id FROM Tree WHERE areaId = :area))
        AND (:project IS NULL OR treeId IN (SELECT id FROM Tree WHERE projectId = :project))
        AND (:kind IS NULL OR kind = :kind) ORDER BY date, id LIMIT 100 OFFSET :offset
    """)
    suspend fun plannedRange(from: String?, until: String?, tree: String?, area: String?, project: String?,
        kind: EventKind?, offset: Int): List<ActivityPlan>

    @Query("""
        SELECT * FROM Tree WHERE archived = 0 AND
        ((nextWater IS NOT NULL AND (:from IS NULL OR nextWater >= :from) AND (:until IS NULL OR nextWater < :until)
          AND (waterSuspendedUntil IS NULL OR nextWater >= waterSuspendedUntil) AND (:kind IS NULL OR :kind = 'WATERING'))
         OR (maintenance IS NOT NULL AND (:from IS NULL OR maintenance >= :from) AND (:until IS NULL OR maintenance < :until)
          AND (:kind IS NULL OR :kind = 'INSPECTION')))
        AND (:tree IS NULL OR id = :tree) AND (:area IS NULL OR areaId = :area)
        AND (:project IS NULL OR projectId = :project)
        ORDER BY COALESCE(nextWater, maintenance), id LIMIT 100 OFFSET :offset
    """)
    suspend fun scheduledRange(from: String?, until: String?, tree: String?, area: String?, project: String?,
        kind: EventKind?, offset: Int): List<Tree>

    @Query("SELECT * FROM CareEvent ORDER BY timestamp DESC, id LIMIT 50 OFFSET :offset")
    suspend fun generalEvents(offset: Int): List<CareEvent>

    @Query("SELECT * FROM CareEvent WHERE treeId = :tree ORDER BY timestamp DESC, id LIMIT 50 OFFSET :offset")
    suspend fun treeEvents(tree: String, offset: Int): List<CareEvent>

    @Query("SELECT * FROM CareEvent WHERE areaId = :area OR treeId IN (SELECT id FROM Tree WHERE areaId = :area) ORDER BY timestamp DESC, id LIMIT 50 OFFSET :offset")
    suspend fun areaEvents(area: String, offset: Int): List<CareEvent>

    @Query("SELECT * FROM CareEvent WHERE treeId IN (SELECT id FROM Tree WHERE projectId = :project) OR areaId IN (SELECT id FROM PlantingArea WHERE projectId = :project) ORDER BY timestamp DESC, id LIMIT 50 OFFSET :offset")
    suspend fun projectEvents(project: String, offset: Int): List<CareEvent>

    suspend fun events(tree: String?, area: String?, project: String?, offset: Int): List<CareEvent> = when {
        tree != null -> treeEvents(tree, offset)
        area != null -> areaEvents(area, offset)
        project != null -> projectEvents(project, offset)
        else -> generalEvents(offset)
    }

    @Query("SELECT * FROM Photo WHERE (:tree IS NULL OR treeId = :tree) AND (:area IS NULL OR areaId = :area) AND (:event IS NULL OR eventId = :event) ORDER BY timestamp DESC, id LIMIT 50 OFFSET :offset")
    suspend fun photos(tree: String?, area: String?, event: String?, offset: Int): List<Photo>

    @Query("SELECT * FROM Photo WHERE treeId = :tree ORDER BY timestamp DESC, id LIMIT 1")
    suspend fun latestTreePhoto(tree: String): Photo?

    @Query("SELECT * FROM PhotoStation ORDER BY name COLLATE NOCASE, id")
    suspend fun photoStations(): List<PhotoStation>

    @Query("SELECT * FROM PhotoStation WHERE id = :id")
    suspend fun photoStation(id: String): PhotoStation?

    @Query("SELECT EXISTS(SELECT 1 FROM PhotoStation WHERE nextDue IS NOT NULL AND nextDue <= :date)")
    suspend fun photoStationsDue(date: String): Boolean

    @Query("SELECT * FROM PhotoStation WHERE nextDue IS NOT NULL AND (:from IS NULL OR nextDue >= :from) AND (:until IS NULL OR nextDue <= :until) ORDER BY nextDue, id LIMIT 100 OFFSET :offset")
    suspend fun photoStationsInRange(from: String?, until: String?, offset: Int): List<PhotoStation>

    @Query("SELECT p.* FROM Photo p JOIN StationPhoto s ON p.id = s.photoId WHERE s.stationId = :station ORDER BY p.timestamp DESC, p.id LIMIT 50 OFFSET :offset")
    suspend fun stationPhotos(station: String, offset: Int): List<Photo>

    @Query("SELECT * FROM StationPhoto")
    suspend fun allStationPhotos(): List<StationPhoto>

    @Query("SELECT * FROM Project ORDER BY name COLLATE NOCASE")
    suspend fun projects(): List<Project>

    @Query("SELECT * FROM PlantingArea ORDER BY name COLLATE NOCASE")
    suspend fun areas(): List<PlantingArea>

    @Query("SELECT * FROM PlantingBatch WHERE areaId = :area ORDER BY date DESC")
    suspend fun batches(area: String): List<PlantingBatch>

    @Query("SELECT * FROM Species ORDER BY scientific COLLATE NOCASE LIMIT 100 OFFSET :offset")
    suspend fun catalog(offset: Int): List<Species>

    @Query("SELECT * FROM ActivityPlan WHERE done = :done AND (:from IS NULL OR date >= :from) AND (:until IS NULL OR date <= :until) ORDER BY date, id LIMIT 100 OFFSET :offset")
    suspend fun agenda(done: Boolean, from: String?, until: String?, offset: Int): List<ActivityPlan>

    @Query("SELECT * FROM ActivityPlan WHERE id = :id")
    suspend fun plan(id: String): ActivityPlan?

    @Query("SELECT COALESCE(SUM(durationMinutes), 0.0) FROM CareEvent WHERE id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL)")
    suspend fun careMinutes(): Double

    @Query("SELECT * FROM Tree WHERE archived = 0 AND ((nextWater IS NOT NULL AND (:from IS NULL OR nextWater >= :from) AND (:until IS NULL OR nextWater <= :until)) OR (maintenance IS NOT NULL AND (:from IS NULL OR maintenance >= :from) AND (:until IS NULL OR maintenance <= :until))) ORDER BY COALESCE(nextWater, maintenance), id LIMIT :limit")
    suspend fun scheduled(from: String?, until: String?, limit: Int): List<Tree>

    @Query("SELECT * FROM Tree WHERE archived = 0 AND nextWater IS NOT NULL AND (waterSuspendedUntil IS NULL OR waterSuspendedUntil <= :date) AND date(nextWater, '-' || reminderAdvance || ' days') <= :date AND (waterTime IS NULL OR waterTime <= :time) LIMIT 1")
    suspend fun wateringReminder(date: String, time: String): Tree?

    @Query("SELECT SUBSTR(date, 1, 7) AS label, COUNT(*) AS count FROM Tree WHERE archived = 0 AND recordType = 'PLANTED' GROUP BY SUBSTR(date, 1, 7) ORDER BY label DESC LIMIT 36")
    suspend fun plantingMonths(): List<GroupCount>

    @Query("SELECT kind AS label, COUNT(*) AS count FROM CareEvent WHERE id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL) GROUP BY kind")
    suspend fun careKinds(): List<GroupCount>

    @Query("""
        SELECT COALESCE(NULLIF(TRIM(t.scientific), ''), NULLIF(TRIM(t.common), '')) AS species
        FROM Tree t JOIN CareEvent e ON e.treeId = t.id
        WHERE (e.heightCm IS NOT NULL OR e.diameterCm IS NOT NULL)
        AND e.id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL)
        AND COALESCE(NULLIF(TRIM(t.scientific), ''), NULLIF(TRIM(t.common), '')) IS NOT NULL
        GROUP BY species COLLATE NOCASE ORDER BY species COLLATE NOCASE LIMIT 100 OFFSET :offset
    """)
    suspend fun growthSpecies(offset: Int): List<String>

    @Query("""
        SELECT strftime('%Y-%m', e.timestamp / 1000.0, 'unixepoch', 'localtime') AS month,
        AVG(e.heightCm) AS meanHeight, COUNT(e.heightCm) AS heightCount,
        AVG(e.diameterCm) AS meanDiameter, COUNT(e.diameterCm) AS diameterCount
        FROM Tree t JOIN CareEvent e ON e.treeId = t.id
        WHERE COALESCE(NULLIF(TRIM(t.scientific), ''), NULLIF(TRIM(t.common), '')) = :species COLLATE NOCASE
        AND (e.heightCm IS NOT NULL OR e.diameterCm IS NOT NULL)
        AND e.id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL)
        GROUP BY month HAVING month IS NOT NULL ORDER BY month DESC LIMIT 120 OFFSET :offset
    """)
    suspend fun growthMonths(species: String, offset: Int): List<GrowthMonth>

    @Query("""
        SELECT strftime('%Y-%m', timestamp / 1000.0, 'unixepoch', 'localtime') AS month,
        AVG(heightCm) AS meanHeight, COUNT(heightCm) AS heightCount,
        AVG(diameterCm) AS meanDiameter, COUNT(diameterCm) AS diameterCount
        FROM CareEvent WHERE treeId = :tree AND (heightCm IS NOT NULL OR diameterCm IS NOT NULL)
        AND id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL)
        GROUP BY month HAVING month IS NOT NULL ORDER BY month DESC LIMIT 120 OFFSET :offset
    """)
    suspend fun treeGrowthMonths(tree: String, offset: Int): List<GrowthMonth>

    @Query("""
        SELECT * FROM CareEvent WHERE treeId = :tree AND (heightCm IS NOT NULL OR diameterCm IS NOT NULL)
        AND id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL)
        ORDER BY timestamp DESC, id LIMIT 50 OFFSET :offset
    """)
    suspend fun treeMeasurements(tree: String, offset: Int): List<CareEvent>

    @Query("""
        WITH RECURSIVE scope(id) AS (
            SELECT id FROM PlantingArea WHERE id = :area OR (:project IS NOT NULL AND projectId = :project)
            UNION SELECT a.id FROM PlantingArea a JOIN scope s ON a.parentId = s.id
        )
        SELECT * FROM Tree WHERE (:tree IS NULL OR id = :tree)
        AND (:project IS NULL OR projectId = :project OR areaId IN (SELECT id FROM scope))
        AND (:area IS NULL OR areaId IN (SELECT id FROM scope))
        AND id > COALESCE(:afterId, '')
        ORDER BY id LIMIT 250
    """)
    suspend fun reportTrees(project: String?, area: String?, tree: String?, afterId: String?): List<Tree>

    @Query("""
        WITH RECURSIVE scope(id) AS (
            SELECT id FROM PlantingArea WHERE id = :area OR (:project IS NOT NULL AND projectId = :project)
            UNION SELECT a.id FROM PlantingArea a JOIN scope s ON a.parentId = s.id
        )
        SELECT e.* FROM CareEvent e WHERE (:tree IS NULL OR e.treeId = :tree)
        AND (:project IS NULL OR e.areaId IN (SELECT id FROM scope) OR e.treeId IN
            (SELECT id FROM Tree WHERE projectId = :project OR areaId IN (SELECT id FROM scope)))
        AND (:area IS NULL OR e.areaId IN (SELECT id FROM scope) OR e.treeId IN
            (SELECT id FROM Tree WHERE areaId IN (SELECT id FROM scope)))
        AND (:measurements = 0 OR e.heightCm IS NOT NULL OR e.diameterCm IS NOT NULL)
        AND (:currentOnly = 0 OR e.id NOT IN (SELECT corrects FROM CareEvent WHERE corrects IS NOT NULL))
        AND e.timestamp <= COALESCE(:beforeTime, 9223372036854775807)
        AND (:beforeTime IS NULL OR e.timestamp < :beforeTime OR e.id > :beforeId)
        ORDER BY e.timestamp DESC, e.id LIMIT 250
    """)
    suspend fun reportEvents(project: String?, area: String?, tree: String?, measurements: Boolean,
        currentOnly: Boolean, beforeTime: Long?, beforeId: String?): List<CareEvent>

    @Query("""
        WITH RECURSIVE scope(id) AS (
            SELECT id FROM PlantingArea WHERE id = :area OR (:project IS NOT NULL AND projectId = :project)
            UNION SELECT a.id FROM PlantingArea a JOIN scope s ON a.parentId = s.id
        )
        SELECT p.* FROM ActivityPlan p WHERE (:tree IS NULL OR p.treeId = :tree)
        AND (:project IS NULL OR p.treeId IN (SELECT id FROM Tree WHERE projectId = :project OR areaId IN (SELECT id FROM scope)))
        AND (:area IS NULL OR p.treeId IN (SELECT id FROM Tree WHERE areaId IN (SELECT id FROM scope)))
        AND p.date >= COALESCE(:afterDate, '')
        AND (:afterDate IS NULL OR p.date > :afterDate OR p.id > :afterId)
        ORDER BY p.date, p.id LIMIT 250
    """)
    suspend fun reportPlans(project: String?, area: String?, tree: String?, afterDate: String?, afterId: String?): List<ActivityPlan>

    @Query("SELECT COALESCE(SUM(count),0) AS seedlings, COALESCE(SUM(survivors),0) AS estimate, COUNT(survivors) AS estimatedGroups FROM PlantingBatch")
    suspend fun batchTotals(): BatchTotals

    @Query("SELECT * FROM RoutePoint ORDER BY label COLLATE NOCASE")
    suspend fun routePoints(): List<RoutePoint>

    @Upsert suspend fun save(point: RoutePoint)

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun mergeRoutePoints(items: List<RoutePoint>)

    @Query("SELECT * FROM AudioNote WHERE eventId = :event ORDER BY timestamp DESC")
    suspend fun audioNotes(event: String): List<AudioNote>

    @Query("SELECT * FROM AudioNote")
    suspend fun allAudio(): List<AudioNote>

    @Insert suspend fun add(audio: AudioNote)

    @Query("DELETE FROM AudioNote WHERE id = :id")
    suspend fun removeAudio(id: String)

    @Query("SELECT COUNT(*) FROM Tree")
    fun inventorySize(): Flow<Int>

    @Query("SELECT * FROM Tree")
    suspend fun allTrees(): List<Tree>

    @Query("SELECT * FROM PlantingBatch")
    suspend fun allBatches(): List<PlantingBatch>

    @Query("SELECT * FROM Species")
    suspend fun allSpecies(): List<Species>

    @Query("SELECT * FROM CareEvent")
    suspend fun allEvents(): List<CareEvent>

    @Query("SELECT * FROM ActivityPlan")
    suspend fun allPlans(): List<ActivityPlan>

    @Query("SELECT * FROM Photo")
    suspend fun allPhotos(): List<Photo>

    @Query("SELECT id FROM Photo")
    suspend fun photoIds(): List<String>

    @Upsert suspend fun save(tree: Tree)
    @Upsert suspend fun saveTrees(items: List<Tree>)
    @Upsert suspend fun save(project: Project)
    @Upsert suspend fun save(area: PlantingArea)
    @Upsert suspend fun save(batch: PlantingBatch)
    @Upsert suspend fun save(species: Species)
    @Upsert suspend fun save(plan: ActivityPlan)
    @Upsert suspend fun save(station: PhotoStation)
    @Upsert suspend fun save(group: TreeGroup)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun mergeGroups(items: List<TreeGroup>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addGroupMembers(items: List<TreeGroupMember>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun mergeGroupMembers(items: List<TreeGroupMember>)
    @Query("DELETE FROM TreeGroupMember WHERE groupId = :group AND treeId = :tree")
    suspend fun removeGroupMember(group: String, tree: String)
    @Insert suspend fun add(event: CareEvent)
    @Insert suspend fun addEvents(items: List<CareEvent>)
    @Insert suspend fun add(photo: Photo)
    @Insert suspend fun add(photo: StationPhoto)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun mergeStations(items: List<PhotoStation>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun mergeStationPhotos(items: List<StationPhoto>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun mergeTrees(items: List<Tree>): List<Long>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun mergeProjects(items: List<Project>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun mergeAreas(items: List<PlantingArea>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun mergeBatches(items: List<PlantingBatch>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun mergeSpecies(items: List<Species>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun mergeEvents(items: List<CareEvent>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun mergePlans(items: List<ActivityPlan>)
    @Query("UPDATE Tree SET archived = :archived WHERE id IN (:ids)")
    suspend fun archive(ids: List<String>, archived: Boolean)
    @Query("DELETE FROM Photo WHERE id = :id")
    suspend fun deletePhoto(id: String)
    @Query("DELETE FROM PhotoStation WHERE id = :id")
    suspend fun deleteStation(id: String)
}

@Database(
    entities = [Tree::class, Project::class, PlantingArea::class, PlantingBatch::class, Species::class,
        CareEvent::class, Photo::class, ActivityPlan::class, RoutePoint::class, AudioNote::class,
        PhotoStation::class, StationPhoto::class, TreeGroup::class, TreeGroupMember::class], version = 5
)
abstract class InventoryDatabase : RoomDatabase() {
    abstract fun inventory(): InventoryDao

    companion object {
        @Volatile private var instance: InventoryDatabase? = null

        fun get(context: Context): InventoryDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, InventoryDatabase::class.java, "inventory.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build().also { instance = it }
        }
    }
}
