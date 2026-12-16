package org.freeroots.app.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `PhotoStation` (
                `id` TEXT NOT NULL, `name` TEXT NOT NULL, `projectId` TEXT, `areaId` TEXT,
                `latitude` REAL, `longitude` REAL, `bearing` REAL, `intervalDays` INTEGER,
                `nextDue` TEXT, `notes` TEXT NOT NULL, PRIMARY KEY(`id`),
                FOREIGN KEY(`projectId`) REFERENCES `Project`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
                FOREIGN KEY(`areaId`) REFERENCES `PlantingArea`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_PhotoStation_projectId` ON `PhotoStation` (`projectId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_PhotoStation_areaId` ON `PhotoStation` (`areaId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_PhotoStation_nextDue` ON `PhotoStation` (`nextDue`)")
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `StationPhoto` (
                `photoId` TEXT NOT NULL, `stationId` TEXT NOT NULL, PRIMARY KEY(`photoId`),
                FOREIGN KEY(`photoId`) REFERENCES `Photo`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`stationId`) REFERENCES `PhotoStation`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_StationPhoto_stationId` ON `StationPhoto` (`stationId`)")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `CareEvent` ADD COLUMN `title` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `CareEvent` ADD COLUMN `durationMinutes` REAL")
        db.execSQL("ALTER TABLE `ActivityPlan` ADD COLUMN `title` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `ActivityPlan` ADD COLUMN `repeatDays` INTEGER")
        db.execSQL("ALTER TABLE `ActivityPlan` ADD COLUMN `seriesId` TEXT")
    }
}
