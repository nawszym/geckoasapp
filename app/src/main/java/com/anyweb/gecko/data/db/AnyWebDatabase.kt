package com.anyweb.gecko.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [ContainerEntity::class, WebAppEntity::class, ExtensionEntity::class],
    version = 3,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AnyWebDatabase : RoomDatabase() {

    abstract fun containerDao(): ContainerDao

    abstract fun webAppDao(): WebAppDao

    abstract fun extensionDao(): ExtensionDao

    companion object {
        private const val DB_NAME = "anyweb.db"

        /**
         * Version 2 drops the never-exposed fingerprinting and force-dark columns.
         * The tables are rebuilt in place so existing apps keep their ids and data.
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `containers_new` (" +
                        "`id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`colorArgb` INTEGER NOT NULL, `isPrivate` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "INSERT INTO `containers_new` (`id`, `name`, `colorArgb`, `isPrivate`, `createdAt`) " +
                        "SELECT `id`, `name`, `colorArgb`, `isPrivate`, `createdAt` FROM `containers`",
                )
                db.execSQL("DROP TABLE `containers`")
                db.execSQL("ALTER TABLE `containers_new` RENAME TO `containers`")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `web_apps_new` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `startUrl` TEXT NOT NULL, `iconPath` TEXT, " +
                        "`containerId` TEXT NOT NULL, `useIsolatedContext` INTEGER NOT NULL, " +
                        "`userAgentMode` TEXT NOT NULL, `customUserAgent` TEXT, " +
                        "`isFullscreen` INTEGER NOT NULL, `keepScreenOn` INTEGER NOT NULL, " +
                        "`allowExternalLinks` INTEGER NOT NULL, `customCss` TEXT NOT NULL, " +
                        "`customJs` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, `lastLaunchedAt` INTEGER)",
                )
                db.execSQL(
                    "INSERT INTO `web_apps_new` (`id`, `name`, `startUrl`, `iconPath`, `containerId`, " +
                        "`useIsolatedContext`, `userAgentMode`, `customUserAgent`, `isFullscreen`, " +
                        "`keepScreenOn`, `allowExternalLinks`, `customCss`, `customJs`, `sortOrder`, " +
                        "`createdAt`, `lastLaunchedAt`) " +
                        "SELECT `id`, `name`, `startUrl`, `iconPath`, `containerId`, " +
                        "`useIsolatedContext`, `userAgentMode`, `customUserAgent`, `isFullscreen`, " +
                        "`keepScreenOn`, `allowExternalLinks`, `customCss`, `customJs`, `sortOrder`, " +
                        "`createdAt`, `lastLaunchedAt` FROM `web_apps`",
                )
                db.execSQL("DROP TABLE `web_apps`")
                db.execSQL("ALTER TABLE `web_apps_new` RENAME TO `web_apps`")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `web_apps` ADD COLUMN `pageZoomPercent` INTEGER NOT NULL DEFAULT 100",
                )
            }
        }

        @Volatile
        private var instance: AnyWebDatabase? = null

        fun get(context: Context): AnyWebDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AnyWebDatabase::class.java,
                DB_NAME,
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
                .also { instance = it }
        }
    }
}
