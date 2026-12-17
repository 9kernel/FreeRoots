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

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `TreeGroup` (
                `id` TEXT NOT NULL, `name` TEXT NOT NULL, `notes` TEXT NOT NULL,
                `waterDays` INTEGER, `litres` REAL, `nextWater` TEXT, `wateringWeekdays` TEXT NOT NULL,
                `waterEnd` TEXT, `waterSuspendedUntil` TEXT, `waterTime` TEXT,
                `reminderAdvance` INTEGER NOT NULL, `archived` INTEGER NOT NULL, PRIMARY KEY(`id`)
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_TreeGroup_archived_nextWater` ON `TreeGroup` (`archived`, `nextWater`)")
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `TreeGroupMember` (
                `groupId` TEXT NOT NULL, `treeId` TEXT NOT NULL, PRIMARY KEY(`groupId`, `treeId`),
                FOREIGN KEY(`groupId`) REFERENCES `TreeGroup`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                FOREIGN KEY(`treeId`) REFERENCES `Tree`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_TreeGroupMember_treeId` ON `TreeGroupMember` (`treeId`)")
        db.execSQL("ALTER TABLE `CareEvent` ADD COLUMN `groupId` TEXT REFERENCES `TreeGroup`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_CareEvent_groupId` ON `CareEvent` (`groupId`)")
        db.execSQL("ALTER TABLE `Tree` ADD COLUMN `recordType` TEXT NOT NULL DEFAULT 'PLANTED'")
        db.execSQL("ALTER TABLE `CareEvent` ADD COLUMN `projectId` TEXT REFERENCES `Project`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL")
        db.execSQL("ALTER TABLE `CareEvent` ADD COLUMN `amountUnit` TEXT")
        db.execSQL("ALTER TABLE `CareEvent` ADD COLUMN `planId` TEXT REFERENCES `ActivityPlan`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_CareEvent_projectId_timestamp` ON `CareEvent` (`projectId`, `timestamp`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_CareEvent_planId` ON `CareEvent` (`planId`)")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `Photo` ADD COLUMN `latitude` REAL")
        db.execSQL("ALTER TABLE `Photo` ADD COLUMN `longitude` REAL")
    }
}
