package com.omari.sitereport.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CompanyProfileEntity::class,
        MasterProjectEntity::class,
        ProjectIntervenantEntity::class,
        ProjectPlanEntity::class,
        SiteProjectEntity::class,
        SiteObservationEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class SiteReportDatabase : RoomDatabase() {
    abstract fun siteReportDao(): SiteReportDao

    companion object {
        private const val DATABASE_NAME = "sitereport_local.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `master_projects` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `projectCode` TEXT NOT NULL,
                        `clientName` TEXT NOT NULL,
                        `clientContactName` TEXT NOT NULL,
                        `clientEmail` TEXT NOT NULL,
                        `clientPhone` TEXT NOT NULL,
                        `siteAddress` TEXT NOT NULL,
                        `defaultInspectorName` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `useGlobalCompanyProfile` INTEGER NOT NULL,
                        `customCompanyName` TEXT NOT NULL,
                        `customCompanyTagline` TEXT NOT NULL,
                        `customInspectorName` TEXT NOT NULL,
                        `customInspectorTitle` TEXT NOT NULL,
                        `customContactEmail` TEXT NOT NULL,
                        `customContactPhone` TEXT NOT NULL,
                        `customCompanyAddress` TEXT NOT NULL,
                        `customLogoLocalPath` TEXT NOT NULL,
                        `customLogoBase64` TEXT NOT NULL,
                        `customSignatureBase64` TEXT NOT NULL,
                        `customBrandColorHex` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `project_intervenants` (
                        `id` TEXT NOT NULL,
                        `masterProjectId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `roleOrLot` TEXT NOT NULL,
                        `company` TEXT NOT NULL,
                        `email` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`masterProjectId`) REFERENCES `master_projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_project_intervenants_masterProjectId` ON `project_intervenants` (`masterProjectId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_project_intervenants_masterProjectId_sortOrder` ON `project_intervenants` (`masterProjectId`, `sortOrder`)"
                )

                db.execSQL("ALTER TABLE `site_projects` ADD COLUMN `masterProjectId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `site_projects` ADD COLUMN `visitNumber` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `site_projects` ADD COLUMN `visitTitle` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `site_projects` ADD COLUMN `attendeeIntervenantIdsCsv` TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_site_projects_masterProjectId` ON `site_projects` (`masterProjectId`)")

                // Promote any existing standalone visits into parent master_projects automatically
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `master_projects` (
                        `id`, `name`, `projectCode`, `clientName`, `clientContactName`,
                        `clientEmail`, `clientPhone`, `siteAddress`, `defaultInspectorName`,
                        `description`, `useGlobalCompanyProfile`, `customCompanyName`,
                        `customCompanyTagline`, `customInspectorName`, `customInspectorTitle`,
                        `customContactEmail`, `customContactPhone`, `customCompanyAddress`,
                        `customLogoLocalPath`, `customLogoBase64`, `customSignatureBase64`,
                        `customBrandColorHex`, `createdAt`, `updatedAt`
                    )
                    SELECT
                        'mp_' || `id`, `projectName`, `projectCode`, `clientName`, `clientContactName`,
                        `clientEmail`, `clientPhone`, `siteAddress`, `inspectorName`,
                        '', 1, '', '', '', '', '', '', '', '', '', '', '#1E3A5F',
                        `createdAt`, `updatedAt`
                    FROM `site_projects`
                    WHERE `masterProjectId` = ''
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE `site_projects`
                    SET `masterProjectId` = 'mp_' || `id`,
                        `visitTitle` = 'Visit #1'
                    WHERE `masterProjectId` = ''
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `project_plans` (
                        `id` TEXT NOT NULL,
                        `masterProjectId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `pdfLocalPath` TEXT NOT NULL,
                        `pageCount` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`masterProjectId`) REFERENCES `master_projects`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_project_plans_masterProjectId` ON `project_plans` (`masterProjectId`)"
                )
                db.execSQL("ALTER TABLE `site_observations` ADD COLUMN `planId` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `site_observations` ADD COLUMN `planPageIndex` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `site_observations` ADD COLUMN `planPinX` REAL NOT NULL DEFAULT -1.0")
                db.execSQL("ALTER TABLE `site_observations` ADD COLUMN `planPinY` REAL NOT NULL DEFAULT -1.0")
            }
        }

        @Volatile
        private var INSTANCE: SiteReportDatabase? = null

        fun getInstance(context: Context): SiteReportDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SiteReportDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
