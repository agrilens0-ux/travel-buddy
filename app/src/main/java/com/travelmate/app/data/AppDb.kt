package com.travelmate.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [Expense::class, Event::class, VaultItem::class, Transcript::class, EmergencyContact::class, DocumentItem::class, Pin::class, AiCacheEntry::class, Place::class, Crumb::class, MedicalCard::class, Client::class, PackingItem::class, Stay::class, Profile::class, TravelGroup::class, GroupMemberRow::class, GroupExpenseRow::class, GroupNoticeRow::class],
    version = 14,
    exportSchema = false,
)
abstract class AppDb : RoomDatabase() {
    abstract fun expenses(): ExpenseDao
    abstract fun events(): EventDao
    abstract fun vault(): VaultDao
    abstract fun transcripts(): TranscriptDao
    abstract fun contacts(): ContactDao
    abstract fun documents(): DocumentDao
    abstract fun pins(): PinDao
    abstract fun aiCache(): AiCacheDao
    abstract fun places(): PlaceDao
    abstract fun crumbs(): CrumbDao
    abstract fun medical(): MedicalDao
    abstract fun clients(): ClientDao
    abstract fun packing(): PackingDao
    abstract fun stays(): StayDao
    abstract fun groups(): GroupDao

    companion object {
        private const val REAL_FILE = "travelmate.db"
        private const val DECOY_FILE = "decoy.db"

        @Volatile private var real: AppDb? = null
        @Volatile private var decoy: AppDb? = null
        @Volatile private var realProbed = false
        @Volatile private var decoyProbed = false

        /** True once [probe] has opened this database successfully in this process, so the screen need not wait for it again (e.g. after rotation). */
        fun isReady(decoy: Boolean = false): Boolean = if (decoy) decoyProbed && this.decoy != null else realProbed && real != null
        private fun setProbed(decoy: Boolean, v: Boolean) { if (decoy) decoyProbed = v else realProbed = v }

        /** Each migration only adds a table, so existing expenses, events and passwords are untouched. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `transcript` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`english` TEXT NOT NULL, `lang` TEXT NOT NULL, `timeMillis` INTEGER NOT NULL)"
                )
            }
        }
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `emergency_contact` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `phone` TEXT NOT NULL, `note` TEXT NOT NULL)"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `document_item` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`type` TEXT NOT NULL, `title` TEXT NOT NULL, `number` TEXT NOT NULL, `holder` TEXT NOT NULL, " +
                        "`expiryDay` INTEGER, `notes` TEXT NOT NULL, `photoFile` TEXT NOT NULL)"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `pin` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `lat` REAL NOT NULL, `lon` REAL NOT NULL, `note` TEXT NOT NULL, `home` INTEGER NOT NULL)"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transcript` ADD COLUMN `original` TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `ai_cache` (`hash` TEXT NOT NULL, `kind` TEXT NOT NULL, `prompt` TEXT NOT NULL, " +
                        "`answer` TEXT NOT NULL, `timeMillis` INTEGER NOT NULL, PRIMARY KEY(`hash`))"
                )
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `place` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                        "`lat` REAL NOT NULL, `lon` REAL NOT NULL, `extra` TEXT NOT NULL, `savedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `pin` ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'other'")
                db.execSQL("UPDATE `pin` SET `kind` = 'hotel' WHERE `home` = 1")      // the pin marked as your hotel is a hotel
                db.execSQL("CREATE TABLE IF NOT EXISTS `crumb` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `lat` REAL NOT NULL, `lon` REAL NOT NULL, `timeMillis` INTEGER NOT NULL)")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `medical_card` (`id` INTEGER NOT NULL, `fullName` TEXT NOT NULL, `bloodGroup` TEXT NOT NULL, `allergies` TEXT NOT NULL, `conditions` TEXT NOT NULL, `medications` TEXT NOT NULL, `insurance` TEXT NOT NULL, `embassy` TEXT NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `client` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `company` TEXT NOT NULL, `role` TEXT NOT NULL, `phone` TEXT NOT NULL, `email` TEXT NOT NULL, `notes` TEXT NOT NULL, `metMillis` INTEGER NOT NULL)")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `expense` ADD COLUMN `payment` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `expense` ADD COLUMN `homeMinor` INTEGER")
                db.execSQL("ALTER TABLE `expense` ADD COLUMN `homeCurrency` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `event` ADD COLUMN `clientId` INTEGER")
                db.execSQL("ALTER TABLE `document_item` ADD COLUMN `deletedAt` INTEGER")
                db.execSQL("ALTER TABLE `client` ADD COLUMN `tags` TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE TABLE IF NOT EXISTS `packing_item` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, `category` TEXT NOT NULL, `text` TEXT NOT NULL, `done` INTEGER NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `stay` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `country` TEXT NOT NULL, `startDay` INTEGER NOT NULL, `endDay` INTEGER NOT NULL, `note` TEXT NOT NULL, `auto` INTEGER NOT NULL)")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `event` ADD COLUMN `placeName` TEXT")
                db.execSQL("ALTER TABLE `event` ADD COLUMN `lat` REAL")
                db.execSQL("ALTER TABLE `event` ADD COLUMN `lon` REAL")
            }
        }

        /** Travelling together: your details, groups, people, shared expenses and notices. Only adds tables. */
        private val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `profile` (`id` INTEGER NOT NULL, `userId` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL, `email` TEXT NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `tgroup` (`groupId` TEXT NOT NULL, `name` TEXT NOT NULL, `keyB64` TEXT NOT NULL, `leaderId` TEXT NOT NULL, `maxMembers` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `nextSeq` INTEGER NOT NULL, `sharePhone` INTEGER NOT NULL, `lastImportAt` INTEGER NOT NULL, `lastExportAt` INTEGER NOT NULL, PRIMARY KEY(`groupId`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `gmember` (`groupId` TEXT NOT NULL, `userId` TEXT NOT NULL, `name` TEXT NOT NULL, `family` TEXT NOT NULL, `phone` TEXT, `joinedAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `removed` INTEGER NOT NULL, `removedBy` TEXT, `lastSeenAt` INTEGER NOT NULL, PRIMARY KEY(`groupId`, `userId`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `gexpense` (`groupId` TEXT NOT NULL, `id` TEXT NOT NULL, `ownerId` TEXT NOT NULL, `title` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `category` TEXT NOT NULL, `payerId` TEXT NOT NULL, `sharedWith` TEXT NOT NULL, `dateMillis` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deleted` INTEGER NOT NULL, PRIMARY KEY(`groupId`, `id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `gnotice` (`groupId` TEXT NOT NULL, `id` TEXT NOT NULL, `kind` TEXT NOT NULL, `text` TEXT NOT NULL, `lat` REAL, `lon` REAL, `authorId` TEXT NOT NULL, `atMillis` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deleted` INTEGER NOT NULL, PRIMARY KEY(`groupId`, `id`))")
            }
        }

        /** Expense headings: one new text column. Existing expenses marked as business go under "Business"; the rest stay empty, which means "Personal". */
        internal val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `expense` ADD COLUMN `ledger` TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE `expense` SET `ledger` = 'Business' WHERE `business` = 1")
            }
        }

        /** Every upgrade step, in one place so the app and the upgrade test use exactly the same list. */
        internal val allMigrations: Array<Migration>
            get() = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14)

        /** The decoy opens with a few ordinary entries so it does not look suspiciously empty. */
        private val seedDecoy = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                val now = System.currentTimeMillis()
                db.execSQL("INSERT INTO expense (title,amountMinor,currency,category,paidBy,participants,dateMillis,business,payment,homeCurrency,ledger) VALUES ('Airport taxi',1200,'USD','General','Me','Me',${now - 86_400_000L},0,'','','')")
                db.execSQL("INSERT INTO expense (title,amountMinor,currency,category,paidBy,participants,dateMillis,business,payment,homeCurrency,ledger) VALUES ('Lunch',1850,'USD','General','Me','Me',${now - 7_200_000L},0,'','','')")
                db.execSQL("INSERT INTO event (title,timeMillis,notes) VALUES ('Check out of hotel',${now + 86_400_000L},'')")
                db.execSQL("INSERT INTO vault_item (title,username,secret,notes) VALUES ('Hotel Wi-Fi','guest','welcome2024','')")
            }
        }

        fun get(context: Context, decoy: Boolean = false): AppDb = synchronized(this) {
            val existing = if (decoy) this.decoy else real
            existing ?: build(context.applicationContext, decoy).also { if (decoy) this.decoy = it else real = it }
        }

        private fun build(app: Context, decoy: Boolean): AppDb {
            System.loadLibrary("sqlcipher")
            val factory = SupportOpenHelperFactory(DbKey.get(app, if (decoy) DbKey.DECOY else DbKey.REAL))
            val b = Room.databaseBuilder(app, AppDb::class.java, if (decoy) DECOY_FILE else REAL_FILE)
                .openHelperFactory(factory)
                .addMigrations(*allMigrations)
            if (decoy) b.addCallback(seedDecoy)
            return b.build()
        }

        /**
         * Opens the database and runs one query, so a damaged file or a lost key shows up NOW as a message instead of a crash later.
         * Returns null when everything is fine.
         */
        fun probe(context: Context, decoy: Boolean = false): String? = try {
            val db = get(context, decoy)
            db.openHelper.writableDatabase.query("SELECT COUNT(*) FROM expense").use { it.moveToFirst() }
            setProbed(decoy, true)
            null
        } catch (t: Throwable) {
            setProbed(decoy, false)
            synchronized(this) { runCatching { (if (decoy) this.decoy else real)?.close() }; if (decoy) this.decoy = null else real = null }
            "The saved data on this phone could not be opened (${t.javaClass.simpleName})."
        }

        /**
         * The explicit "start fresh" action after [probe] failed: removes the unreadable file and forgets its key so a new empty,
         * encrypted database is created. Settings and the AI key are left alone. Only ever called after the traveller confirms.
         */
        fun recover(context: Context, decoy: Boolean = false) = synchronized(this) {
            val app = context.applicationContext
            runCatching { (if (decoy) this.decoy else real)?.close() }
            if (decoy) this.decoy = null else real = null
            setProbed(decoy, false)
            app.deleteDatabase(if (decoy) DECOY_FILE else REAL_FILE)
            if (!decoy) runCatching { androidx.work.WorkManager.getInstance(app).cancelAllWork() }          // old reminders must not fire for new data
            DbKey.forget(app, if (decoy) DbKey.DECOY else DbKey.REAL)
            runCatching { DocStore(app, decoy = decoy).deleteAll() }          // photos of documents whose records are gone
            DbKey.forget(app, if (decoy) DocStore.DECOY_KEY else DocStore.REAL_KEY)
        }

        /** Test helper: closes the open handles so a test can damage the file. */
        internal fun closeForTest() = synchronized(this) { runCatching { real?.close() }; runCatching { decoy?.close() }; real = null; decoy = null; realProbed = false; decoyProbed = false }

        /**
         * Erases all real data for good: the file is deleted and its key is forgotten, so even a
         * recovered copy of the file cannot be opened. The next open starts a fresh empty database.
         */
        /**
         * The settings files erased with the real data. Every settings file that travels in the backup (BackupSettings) must be listed here
         * (or be public data such as the downloaded exchange-rate table), so a wipe leaves no names, budgets or links behind; a test checks it.
         */
        val WIPED_PREFS: List<String> get() = WipeList.prefs

        fun wipeReal(context: Context) = synchronized(this) {
            val app = context.applicationContext
            real?.close()
            real = null
            realProbed = false
            app.deleteDatabase(REAL_FILE)
            runCatching { androidx.work.WorkManager.getInstance(app).cancelAllWork() }          // no reminder for erased plans may fire later
            DbKey.forget(app, DbKey.REAL)
            com.travelmate.app.backup.Snapshots.deleteAll(app)      // safety copies hold the same data, so they go too
            com.travelmate.app.money.ReceiptStore.deleteAll(app)      // receipt photos kept with expenses go too
            DocStore(app, decoy = false).deleteAll()      // document photos go too, and their key is forgotten
            DbKey.forget(app, DocStore.REAL_KEY)
            DbKey.forget(app, TextVault.KEY_ENTRY)      // the key of the encrypted notes, conversations, trips and plans goes with them
            com.travelmate.app.ai.AiSettings(app).wipe()      // the API key and AI settings go too
            // trip details (country, mode, budget, hotel-related prefs) and saved holiday lists go too
            WipeList.prefs.forEach { app.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
            TripReadyStore.deleteLogos(app)      // pickup card logos go too
            runCatching { java.io.File(app.filesDir, "trips").deleteRecursively() }      // imported trip files and the list of trips go too
            // saved notes, saved conversations and trip-planner plans are plain files, not part of the database
            // a live price search still running, and the results kept in memory, must not bring the erased routes back on screen or into the file
            runCatching { com.travelmate.app.compare.SearchManager.cancel() }
            WipeList.files.forEach { runCatching { java.io.File(app.filesDir, it).deleteRecursively() } }
            runCatching { com.travelmate.app.compare.SearchManager.forgetResults(app) }
            // temporary copies: expense reports and trip sheets (PDF), camera photos, decrypted document previews, files prepared for nearby sync
            runCatching { app.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
            runCatching { androidx.core.app.NotificationManagerCompat.from(app).cancelAll() }      // reminders already showing name erased plans
        }
    }
}
