package com.travelmate.app.backup

import android.util.Base64
import androidx.room.withTransaction
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.DocStore
import com.travelmate.app.data.DocumentItem
import com.travelmate.app.data.EmergencyContact
import com.travelmate.app.data.Event
import com.travelmate.app.data.Expense
import com.travelmate.app.data.VaultItem
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

class BackupException(message: String) : Exception(message)

/** Remembers when the last backup was made, so the privacy page can nudge you if it has been a while. */
object BackupInfo {
    private const val PREFS = "tm_backup"
    fun mark(ctx: android.content.Context, now: Long = System.currentTimeMillis()) {
        ctx.applicationContext.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putLong("last", now).apply()
    }
    private fun p(ctx: android.content.Context) = ctx.applicationContext.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)

    /** The day (epoch day) of the last backup, or null if there has never been one. */
    fun lastBackupDay(ctx: android.content.Context, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Long? =
        p(ctx).getLong("last", 0L).takeIf { it > 0L }?.let { java.time.Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() }

    // the backup reminder: on by default, when this install first looked, and the day of the last reminder
    fun remindersOn(ctx: android.content.Context): Boolean = p(ctx).getBoolean("remind", true)
    fun setRemindersOn(ctx: android.content.Context, on: Boolean) { p(ctx).edit().putBoolean("remind", on).apply() }
    fun installDay(ctx: android.content.Context): Long? = p(ctx).getLong("installDay", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }
    fun setInstallDay(ctx: android.content.Context, day: Long) { p(ctx).edit().putLong("installDay", day).apply() }
    fun lastNudgeDay(ctx: android.content.Context): Long? = p(ctx).getLong("nudgeDay", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }
    fun setLastNudgeDay(ctx: android.content.Context, day: Long) { p(ctx).edit().putLong("nudgeDay", day).apply() }

    fun daysAgo(ctx: android.content.Context, now: Long = System.currentTimeMillis()): Long? {
        val t = ctx.applicationContext.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getLong("last", 0L)
        return if (t <= 0L) null else ((now - t) / 86_400_000L).coerceAtLeast(0)
    }
}

/**
 * Password-protected backup file: PBKDF2-SHA256 (210,000 rounds) turns the password into an
 * AES-256 key, and AES-GCM both encrypts and detects tampering. The file reveals nothing
 * without the password, so it is safe to store anywhere (USB stick, another device).
 */
object BackupCrypto {
    private val MAGIC = "TMB1".toByteArray()
    private const val SALT = 16
    private const val IV = 12
    private const val ITERATIONS = 210_000
    const val MIN_PASSWORD = 8

    private fun key(pass: CharArray, salt: ByteArray) = SecretKeySpec(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pass, salt, ITERATIONS, 256)).encoded,
        "AES",
    )

    fun encrypt(plain: ByteArray, pass: CharArray): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(SALT).also { rnd.nextBytes(it) }
        val iv = ByteArray(IV).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(pass, salt), GCMParameterSpec(128, iv))
        c.updateAAD(MAGIC)
        return MAGIC + salt + iv + c.doFinal(plain)
    }

    fun decrypt(blob: ByteArray, pass: CharArray): ByteArray {
        if (blob.size < MAGIC.size + SALT + IV + 16 || !blob.copyOfRange(0, MAGIC.size).contentEquals(MAGIC))
            throw BackupException("This is not a Travel Buddy backup file.")
        val salt = blob.copyOfRange(MAGIC.size, MAGIC.size + SALT)
        val iv = blob.copyOfRange(MAGIC.size + SALT, MAGIC.size + SALT + IV)
        val body = blob.copyOfRange(MAGIC.size + SALT + IV, blob.size)
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(pass, salt), GCMParameterSpec(128, iv))
            c.updateAAD(MAGIC)
            c.doFinal(body)
        } catch (e: GeneralSecurityException) {
            throw BackupException("Wrong password, or the file is damaged.")
        }
    }
}

object Backup {
    private fun <T> JSONArray.mapObjects(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }

    /**
     * Conversation text is not included: it is short-lived by design.
     * Pass [photos] to include document photos (re-encrypted under the backup password).
     */
    suspend fun export(db: AppDb, pass: CharArray, photos: DocStore? = null, ctx: android.content.Context? = null): ByteArray {
        val j = JSONObject().put("version", 7).put("exportedAt", System.currentTimeMillis())
        j.put("pins", JSONArray().also { a ->
            db.pins().all().first().forEach {
                a.put(JSONObject().put("id", it.id).put("name", it.name).put("lat", it.lat).put("lon", it.lon)
                    .put("note", it.note).put("home", it.home).put("kind", it.kind))
            }
        })
        j.put("expenses", JSONArray().also { a ->
            db.expenses().all().first().forEach {
                a.put(JSONObject().put("id", it.id).put("title", it.title).put("amountMinor", it.amountMinor)
                    .put("currency", it.currency).put("category", it.category).put("paidBy", it.paidBy)
                    .put("participants", it.participants).put("dateMillis", it.dateMillis).put("business", it.business)
                    .put("payment", it.payment).put("homeMinor", it.homeMinor ?: JSONObject.NULL).put("homeCurrency", it.homeCurrency).put("ledger", it.ledger))
            }
        })
        j.put("events", JSONArray().also { a ->
            db.events().all().first().forEach {
                a.put(JSONObject().put("id", it.id).put("title", it.title).put("timeMillis", it.timeMillis).put("notes", it.notes).put("clientId", it.clientId ?: JSONObject.NULL)
                    .put("placeName", it.placeName ?: JSONObject.NULL).put("lat", it.lat ?: JSONObject.NULL).put("lon", it.lon ?: JSONObject.NULL))
            }
        })
        j.put("vault", JSONArray().also { a ->
            db.vault().all().first().forEach {
                a.put(JSONObject().put("id", it.id).put("title", it.title).put("username", it.username)
                    .put("secret", it.secret).put("notes", it.notes))
            }
        })
        j.put("contacts", JSONArray().also { a ->
            db.contacts().all().first().forEach {
                a.put(JSONObject().put("id", it.id).put("name", it.name).put("phone", it.phone).put("note", it.note))
            }
        })
        j.put("documents", JSONArray().also { a ->
            db.documents().all().first().forEach {
                val photo = photos?.load(it.photoFile)?.let { b -> Base64.encodeToString(b, Base64.NO_WRAP) } ?: ""
                a.put(JSONObject().put("id", it.id).put("type", it.type).put("title", it.title).put("number", it.number)
                    .put("holder", it.holder).put("expiryDay", it.expiryDay ?: JSONObject.NULL)
                    .put("notes", it.notes).put("photo", photo))
            }
        })
        j.put("clients", JSONArray().also { a ->
            db.clients().all().first().forEach {
                a.put(JSONObject().put("id", it.id).put("name", it.name).put("company", it.company).put("role", it.role)
                    .put("phone", it.phone).put("email", it.email).put("notes", it.notes).put("metMillis", it.metMillis).put("tags", it.tags))
            }
        })
        j.put("packing", JSONArray().also { a ->
            db.packing().list().forEach {
                a.put(JSONObject().put("id", it.id).put("kind", it.kind).put("category", it.category).put("text", it.text).put("done", it.done))
            }
        })
        j.put("stays", JSONArray().also { a ->
            db.stays().list().forEach {
                a.put(JSONObject().put("id", it.id).put("country", it.country).put("startDay", it.startDay).put("endDay", it.endDay).put("note", it.note).put("auto", it.auto))
            }
        })
        db.medical().get()?.let {
            j.put("medical", JSONObject().put("fullName", it.fullName).put("bloodGroup", it.bloodGroup).put("allergies", it.allergies)
                .put("conditions", it.conditions).put("medications", it.medications).put("insurance", it.insurance).put("embassy", it.embassy))
        }
        // travelling together: my unique ID and details, my groups (with their secret keys, safe inside this encrypted file), people, shared expenses, notices
        val gd = db.groups()
        gd.profileNow()?.let { j.put("profile", JSONObject().put("userId", it.userId).put("name", it.name).put("phone", it.phone).put("email", it.email)) }
        j.put("groups", JSONArray().also { a -> gd.groupsNow().forEach { g ->
            a.put(JSONObject().put("groupId", g.groupId).put("name", g.name).put("key", g.keyB64).put("leaderId", g.leaderId).put("max", g.maxMembers).put("createdAt", g.createdAt)
                .put("nextSeq", g.nextSeq).put("sharePhone", g.sharePhone).put("lastImportAt", g.lastImportAt).put("lastExportAt", g.lastExportAt)) } })
        j.put("gmembers", JSONArray().also { a -> gd.allMembersNow().forEach { m ->
            a.put(JSONObject().put("g", m.groupId).put("u", m.userId).put("n", m.name).put("f", m.family).put("p", m.phone ?: JSONObject.NULL).put("j", m.joinedAt).put("t", m.updatedAt)
                .put("r", m.removed).put("rb", m.removedBy ?: JSONObject.NULL).put("ls", m.lastSeenAt)) } })
        j.put("gexpenses", JSONArray().also { a -> gd.allExpensesNow().forEach { e ->
            a.put(JSONObject().put("g", e.groupId).put("i", e.id).put("o", e.ownerId).put("ti", e.title).put("a", e.amountMinor).put("c", e.currency).put("ca", e.category)
                .put("p", e.payerId).put("s", e.sharedWith).put("d", e.dateMillis).put("t", e.updatedAt).put("x", e.deleted)) } })
        j.put("gnotices", JSONArray().also { a -> gd.allNoticesNow().forEach { n ->
            a.put(JSONObject().put("g", n.groupId).put("i", n.id).put("k", n.kind).put("tx", n.text).put("la", n.lat ?: JSONObject.NULL).put("lo", n.lon ?: JSONObject.NULL)
                .put("au", n.authorId).put("at", n.atMillis).put("t", n.updatedAt).put("x", n.deleted)) } })
        ctx?.let { j.put("notes", com.travelmate.app.data.NotesStore(it).toJson()) }          // notes saved from Speak, Talk and Camera (older apps ignore this key)
        ctx?.let { j.put("settings", BackupSettings.snapshot(it)) }          // home, trip kind, allowance, clocks, currency pairs, check-in choices
        return BackupCrypto.encrypt(j.toString().toByteArray(), pass)
    }

    /**
     * Replaces everything in [db] with the backup, all-or-nothing. Returns the number of items restored.
     * Backups made by older versions (without documents) still restore.
     */
    suspend fun restore(db: AppDb, blob: ByteArray, pass: CharArray, photos: DocStore? = null, ctx: android.content.Context? = null): Int {
        val j = try { JSONObject(String(BackupCrypto.decrypt(blob, pass))) }
        catch (e: org.json.JSONException) { throw BackupException("Backup content is damaged.") }
        if (j.optInt("version", 0) !in 1..7) throw BackupException("This backup is from a newer version of the app.")
        val pins = (j.optJSONArray("pins") ?: JSONArray()).mapObjects {
            com.travelmate.app.data.Pin(it.getLong("id"), it.getString("name"), it.getDouble("lat"), it.getDouble("lon"),
                it.getString("note"), it.getBoolean("home"), it.optString("kind", if (it.getBoolean("home")) "hotel" else "other"))
        }

        val expenses = j.getJSONArray("expenses").mapObjects {
            Expense(it.getLong("id"), it.getString("title"), it.getLong("amountMinor"), it.getString("currency"),
                it.getString("category"), it.getString("paidBy"), it.getString("participants"),
                it.getLong("dateMillis"), it.getBoolean("business"),
                it.optString("payment", ""), if (it.isNull("homeMinor")) null else it.getLong("homeMinor"), it.optString("homeCurrency", ""),
                // older backups have no headings: business expenses go under "Business" as the upgrade does, the rest under the default
                it.optString("ledger", if (it.getBoolean("business")) "Business" else ""))
        }
        val events = j.getJSONArray("events").mapObjects {
            Event(it.getLong("id"), it.getString("title"), it.getLong("timeMillis"), it.getString("notes"), if (it.isNull("clientId")) null else it.getLong("clientId"),
                if (it.isNull("placeName")) null else it.getString("placeName"), if (it.isNull("lat")) null else it.getDouble("lat"), if (it.isNull("lon")) null else it.getDouble("lon"))
        }
        val packing = (j.optJSONArray("packing") ?: JSONArray()).mapObjects {
            com.travelmate.app.data.PackingItem(it.getLong("id"), it.getString("kind"), it.getString("category"), it.getString("text"), it.optBoolean("done"))
        }
        val stays = (j.optJSONArray("stays") ?: JSONArray()).mapObjects {
            com.travelmate.app.data.Stay(it.getLong("id"), it.getString("country"), it.getLong("startDay"), it.getLong("endDay"), it.optString("note"), it.optBoolean("auto"))
        }
        val vault = j.getJSONArray("vault").mapObjects {
            VaultItem(it.getLong("id"), it.getString("title"), it.getString("username"), it.getString("secret"), it.getString("notes"))
        }
        val contacts = j.getJSONArray("contacts").mapObjects {
            EmergencyContact(it.getLong("id"), it.getString("name"), it.getString("phone"), it.getString("note"))
        }

        val clients = (j.optJSONArray("clients") ?: JSONArray()).mapObjects {
            com.travelmate.app.data.Client(it.getLong("id"), it.getString("name"), it.optString("company"), it.optString("role"),
                it.optString("phone"), it.optString("email"), it.optString("notes"), it.optLong("metMillis"), it.optString("tags"))
        }
        // groups: only a backup that has them replaces what is on the phone (an older backup leaves current groups alone)
        val hasGroups = j.has("groups")
        val gProfile = j.optJSONObject("profile")?.let { com.travelmate.app.data.Profile(1, it.getString("userId"), it.getString("name"), it.optString("phone"), it.optString("email")) }
        val gGroups = (j.optJSONArray("groups") ?: JSONArray()).mapObjects {
            com.travelmate.app.data.TravelGroup(it.getString("groupId"), it.getString("name"), it.getString("key"), it.getString("leaderId"), it.getInt("max"), it.getLong("createdAt"),
                maxOf(it.getLong("nextSeq"), com.travelmate.app.logic.GroupIds.seedSeq(System.currentTimeMillis())), it.optBoolean("sharePhone"), it.optLong("lastImportAt"), it.optLong("lastExportAt"))          // lifted: items made after this copy was taken live on friends' phones
        }
        val gMembers = (j.optJSONArray("gmembers") ?: JSONArray()).mapObjects {
            com.travelmate.app.data.GroupMemberRow(it.getString("g"), it.getString("u"), it.getString("n"), it.optString("f"), if (it.isNull("p")) null else it.getString("p"), it.getLong("j"), it.getLong("t"),
                it.optBoolean("r"), if (it.isNull("rb")) null else it.getString("rb"), it.optLong("ls"))
        }
        val gExpenses = (j.optJSONArray("gexpenses") ?: JSONArray()).mapObjects {
            com.travelmate.app.data.GroupExpenseRow(it.getString("g"), it.getString("i"), it.getString("o"), it.getString("ti"), it.getLong("a"), it.getString("c"), it.optString("ca"), it.getString("p"),
                it.getString("s"), it.getLong("d"), it.getLong("t"), it.optBoolean("x"))
        }
        val gNotices = (j.optJSONArray("gnotices") ?: JSONArray()).mapObjects {
            com.travelmate.app.data.GroupNoticeRow(it.getString("g"), it.getString("i"), it.getString("k"), it.optString("tx"), if (it.isNull("la")) null else it.getDouble("la"), if (it.isNull("lo")) null else it.getDouble("lo"),
                it.getString("au"), it.getLong("at"), it.getLong("t"), it.optBoolean("x"))
        }
        val medical = j.optJSONObject("medical")?.let {
            com.travelmate.app.data.MedicalCard(1, it.optString("fullName"), it.optString("bloodGroup"), it.optString("allergies"),
                it.optString("conditions"), it.optString("medications"), it.optString("insurance"), it.optString("embassy"))
        }

        // New photo files are written first. Old ones are removed only after the database swap succeeds,
        // so a failure part-way never loses the photos you already had.
        val oldFiles = (db.documents().all().first() + db.documents().trashed().first()).map { it.photoFile }.filter { it.isNotEmpty() }
        val newFiles = mutableListOf<String>()
        val documents = try {
            (j.optJSONArray("documents") ?: JSONArray()).mapObjects {
                val b64 = it.optString("photo", "")
                val file = if (b64.isNotEmpty() && photos != null) photos.save(Base64.decode(b64, Base64.NO_WRAP)).also { f -> newFiles += f } else ""
                DocumentItem(it.getLong("id"), it.getString("type"), it.getString("title"), it.getString("number"),
                    it.getString("holder"), if (it.isNull("expiryDay")) null else it.getLong("expiryDay"),
                    it.getString("notes"), file)
            }
        } catch (e: Exception) { newFiles.forEach { f -> photos?.delete(f) }; throw e }

        try {
            db.withTransaction {
                db.expenses().deleteAll(); db.events().deleteAll(); db.vault().deleteAll()
                db.contacts().deleteAll(); db.documents().deleteAll(); db.pins().deleteAll()
                db.clients().deleteAll(); db.medical().deleteAll(); db.packing().deleteAll(); db.stays().deleteAll()
                if (hasGroups) {
                    val gd = db.groups()
                    gd.deleteAllNotices(); gd.deleteAllExpenses(); gd.deleteAllMembers(); gd.deleteAllGroups()
                    gProfile?.let { gd.putProfile(it) }
                    gd.putMembers(gMembers); gd.putExpenses(gExpenses); gd.putNotices(gNotices); gGroups.forEach { gd.putGroup(it) }
                }
                packing.forEach { db.packing().insert(it) }
                stays.forEach { db.stays().insert(it) }
                clients.forEach { db.clients().insert(it) }
                medical?.let { db.medical().put(it) }
                pins.forEach { db.pins().insert(it) }
                expenses.forEach { db.expenses().insert(it) }
                events.forEach { db.events().insert(it) }
                vault.forEach { db.vault().insert(it) }
                contacts.forEach { db.contacts().insert(it) }
                documents.forEach { db.documents().insert(it) }
            }
        } catch (e: Exception) { newFiles.forEach { f -> photos?.delete(f) }; throw e }
        oldFiles.forEach { photos?.delete(it) }
        if (ctx != null) BackupSettings.apply(ctx, j.optJSONObject("settings"))
        // the restored plan items need their own reminders; jobs of the plans that were replaced are cancelled by item number
        if (ctx != null) runCatching { com.travelmate.app.docs.EventReminders.rescheduleAfterRestore(ctx, db.events().all().first()) }
        if (ctx != null) j.optJSONArray("notes")?.let { com.travelmate.app.data.NotesStore(ctx).replaceFromJson(it) }      // only a backup that has notes replaces the notes on the phone
        return expenses.size + events.size + vault.size + contacts.size + documents.size + pins.size + clients.size + packing.size + stays.size
    }

    /** Opens a backup with its password and counts what is inside, WITHOUT changing anything. Proves the file and password work. */
    fun check(blob: ByteArray, pass: CharArray): Map<String, Int> {
        val j = try { JSONObject(String(BackupCrypto.decrypt(blob, pass))) }
        catch (e: org.json.JSONException) { throw BackupException("Backup content is damaged.") }
        if (j.optInt("version", 0) !in 1..7) throw BackupException("This backup is from a newer version of the app.")
        fun n(k: String) = j.optJSONArray(k)?.length() ?: 0
        return linkedMapOf("Expenses" to n("expenses"), "Plans" to n("events"), "Passwords" to n("vault"), "Contacts" to n("contacts"),
            "Documents" to n("documents"), "Places" to n("pins"), "Business contacts" to n("clients"), "Checklist items" to n("packing"), "Stays" to n("stays"),
            "Groups" to n("groups"), "Group expenses" to n("gexpenses"))
    }
}
