package org.freeroots.app

import android.os.SystemClock
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.freeroots.app.data.InventoryDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class InventoryScaleTest {
    @Test fun indexedQueriesWithOneMillionTimelineRecords() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val name = "scale-test.db"
        context.deleteDatabase(name)
        val database = Room.databaseBuilder(context, InventoryDatabase::class.java, name).build()
        try {
            val started = SystemClock.elapsedRealtime()
            val db = database.openHelper.writableDatabase
            db.execSQL("""
                WITH RECURSIVE n(v) AS (SELECT 1 UNION ALL SELECT v+1 FROM n WHERE v<100000)
                INSERT INTO Tree(id,name,sequence,common,scientific,date,approximate,origin,latitude,longitude,reference,
                address,notes,soil,light,health,tags,archived,wateringWeekdays,reminderAdvance)
                SELECT printf('test-%06d',v),printf('Tree %06d',v),v,'','', '2026-01-01',0,'',
                -23.5+(v%10000)/100000.0,-46.6+(v/10000)/1000.0,'','','','','','ALIVE','',0,'',0 FROM n
            """.trimIndent())
            db.execSQL("""
                WITH RECURSIVE n(v) AS (SELECT 0 UNION ALL SELECT v+1 FROM n WHERE v<9)
                INSERT INTO CareEvent(id,treeId,kind,timestamp,notes)
                SELECT t.id || '-' || n.v,t.id,'INSPECTION',1767225600000+(n.v*86400000),''
                FROM Tree t CROSS JOIN n
            """.trimIndent())
            val loadTime = SystemClock.elapsedRealtime() - started
            val dao = database.inventory()
            suspend fun measure(query: suspend () -> Unit): String {
                val samples = List(6) {
                    val start = SystemClock.elapsedRealtimeNanos()
                    query()
                    (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000.0
                }
                return "first=%.2f ms, median warm=%.2f ms".format(java.util.Locale.ROOT, samples.first(), samples.drop(1).sorted()[2])
            }
            val stats = measure { assertEquals(100_000, dao.totals("2026-12-16").total) }
            val page = measure { assertEquals(30, dao.search("%", false, null, null, null, false, 30, 0).size) }
            val timeline = measure { assertEquals(10, dao.events("test-001000", null, null, 0).size) }
            val global = measure { assertEquals(50, dao.events(null, null, null, 0).size) }
            val box = measure {
                val records = dao.spatial(-23.45, -23.449, -46.599, -46.598, 250, 0)
                assertTrue(records.isNotEmpty())
            }
            val mapStarted = SystemClock.elapsedRealtimeNanos()
            val mapped = dao.mappedInBounds(-23.45, -23.449, -46.599, -46.598, null, 250)
            assertTrue(mapped.isNotEmpty())
            val mapTime = (SystemClock.elapsedRealtimeNanos() - mapStarted) / 1_000_000.0
            val report = """
                # Device benchmark

                100,000 synthetic trees and 1,000,000 inspection events. File-backed Room with the production schema.
                Device: ${android.os.Build.MODEL}, API ${android.os.Build.VERSION.SDK_INT}
                Dataset population: ${loadTime} ms
                SQLite file bytes (excluding WAL): ${context.getDatabasePath(name).length()}

                - Dashboard aggregate: $stats
                - First inventory page: $page
                - Per-tree timeline: $timeline
                - General timeline: $global
                - Indexed spatial candidates: $box
                - Map viewport with photo fallback: $mapTime ms

                Includes Room dispatch and cursor mapping. Each query uses one first call and five warm samples.
            """.trimIndent()
            File(context.filesDir, "performance-report.md").writeText(report + "\n")
            android.util.Log.i("FreeRootsBench", report)
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
        Unit
    }
}
