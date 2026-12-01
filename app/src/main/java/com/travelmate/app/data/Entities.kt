package com.travelmate.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Money is stored as whole minor units (cents/paise) to avoid rounding errors. */
@Entity(tableName = "expense")
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val amountMinor: Long,
    val currency: String,
    val category: String,
    val paidBy: String,
    /** comma separated names that share this cost */
    val participants: String,
    val dateMillis: Long,
    val business: Boolean,
    /** "", "Cash" or "Card". */
    val payment: String = "",
    /** The amount in the home currency at the rate of the day it was entered, so later rate changes never alter old totals. null = not known. */
    val homeMinor: Long? = null,
    val homeCurrency: String = "",
    /** The heading this expense is filed under, like "Business" or "Goa trip". Empty means the default heading, Personal. */
    val ledger: String = "",
)

@Entity(tableName = "event")
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val timeMillis: Long,
    val notes: String = "",
    /** The client this meeting is with, if chosen. */
    val clientId: Long? = null,
    /** Where it happens, if a place was chosen (name and position), so the app can suggest when to leave. */
    val placeName: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
)

@Entity(tableName = "vault_item")
data class VaultItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val username: String,
    val secret: String,
    val notes: String = "",
)

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expense ORDER BY dateMillis DESC")
    fun all(): Flow<List<Expense>>

    @Insert suspend fun insert(e: Expense): Long
    @Delete suspend fun delete(e: Expense)
    @androidx.room.Update suspend fun updateAll(list: List<Expense>)

    @Query("DELETE FROM expense") suspend fun deleteAll()
}

@Dao
interface EventDao {
    @Query("SELECT * FROM event ORDER BY timeMillis ASC")
    fun all(): Flow<List<Event>>

    @Insert suspend fun insert(e: Event): Long
    @androidx.room.Update suspend fun update(e: Event)
    @Delete suspend fun delete(e: Event)

    @Query("SELECT * FROM event WHERE id = :id")
    suspend fun byId(id: Long): Event?

    @Query("DELETE FROM event WHERE timeMillis < :before")
    suspend fun deleteOlderThan(before: Long)

    @Query("DELETE FROM event") suspend fun deleteAll()
}

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_item ORDER BY title COLLATE NOCASE")
    fun all(): Flow<List<VaultItem>>

    @Insert suspend fun insert(v: VaultItem)
    @Delete suspend fun delete(v: VaultItem)

    @Query("DELETE FROM vault_item") suspend fun deleteAll()
}

/** Passport, visa, ticket, insurance... [photoFile] is an encrypted image on disk, or "" for none. */
@Entity(tableName = "document_item")
data class DocumentItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val title: String,
    val number: String,
    val holder: String,
    /** Expiry as a whole day (epoch day), so time zones can never move it. null = no expiry. */
    val expiryDay: Long?,
    val notes: String,
    val photoFile: String,
    /** When it was moved to the trash (milliseconds). null = not deleted. Trash is emptied after 30 days. */
    val deletedAt: Long? = null,
)

@Dao
interface DocumentDao {
    @Query("SELECT * FROM document_item WHERE deletedAt IS NULL ORDER BY expiryDay IS NULL, expiryDay ASC, title COLLATE NOCASE")
    fun all(): Flow<List<DocumentItem>>

    @Query("SELECT * FROM document_item WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun trashed(): Flow<List<DocumentItem>>

    @Insert suspend fun insert(d: DocumentItem): Long
    @androidx.room.Update suspend fun update(d: DocumentItem)
    @Delete suspend fun delete(d: DocumentItem)

    @Query("UPDATE document_item SET deletedAt = :at WHERE id = :id") suspend fun moveToTrash(id: Long, at: Long)
    @Query("UPDATE document_item SET deletedAt = NULL WHERE id = :id") suspend fun restore(id: Long)

    /** Photos of items that have been in the trash since before [cutoff]; the caller deletes the photo files, then the rows. */
    @Query("SELECT * FROM document_item WHERE deletedAt IS NOT NULL AND deletedAt < :cutoff")
    suspend fun trashedBefore(cutoff: Long): List<DocumentItem>

    @Query("DELETE FROM document_item") suspend fun deleteAll()
}

/** One item on a packing list ([kind] = "pack") or the "before you leave" checklist ([kind] = "home"). */
@Entity(tableName = "packing_item")
data class PackingItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val category: String,
    val text: String,
    val done: Boolean = false,
)

@Dao
interface PackingDao {
    @Query("SELECT * FROM packing_item ORDER BY kind, category, id")
    fun all(): Flow<List<PackingItem>>

    @Insert suspend fun insert(p: PackingItem): Long
    @Insert suspend fun insertAll(list: List<PackingItem>)
    @Delete suspend fun delete(p: PackingItem)

    @Query("UPDATE packing_item SET done = :done WHERE id = :id") suspend fun setDone(id: Long, done: Boolean)
    @Query("UPDATE packing_item SET done = 0 WHERE kind = :kind") suspend fun uncheckAll(kind: String)
    @Query("DELETE FROM packing_item WHERE kind = :kind") suspend fun deleteKind(kind: String)
    @Query("SELECT COUNT(*) FROM packing_item WHERE kind = :kind") suspend fun count(kind: String): Int
    @Query("SELECT * FROM packing_item") suspend fun list(): List<PackingItem>
    @Query("DELETE FROM packing_item") suspend fun deleteAll()
}

/** A period spent in one country (whole days, epoch days, both ends included). Written automatically from where the phone is, and editable. */
@Entity(tableName = "stay")
data class Stay(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Two-letter country code, lower case. */
    val country: String,
    val startDay: Long,
    val endDay: Long,
    val note: String = "",
    /** true when the app wrote it from the phone's location; false when you typed it. */
    val auto: Boolean = false,
)

@Dao
interface StayDao {
    @Query("SELECT * FROM stay ORDER BY startDay DESC, id DESC") fun all(): Flow<List<Stay>>
    @Query("SELECT * FROM stay ORDER BY startDay ASC, id ASC") suspend fun list(): List<Stay>
    @Query("SELECT * FROM stay ORDER BY endDay DESC, id DESC LIMIT 1") suspend fun last(): Stay?

    @Insert suspend fun insert(s: Stay): Long
    @androidx.room.Update suspend fun update(s: Stay)
    @Delete suspend fun delete(s: Stay)
    @Query("DELETE FROM stay") suspend fun deleteAll()
}

/** A useful place near where you are (food, hospital, ATM...). Saved on the phone so the list works with no signal. */
@Entity(tableName = "place")
data class Place(
    @PrimaryKey val id: Long,
    val name: String,
    /** FOOD, HOSPITAL, PHARMACY, ATM, TRANSPORT or POLICE */
    val category: String,
    val lat: Double,
    val lon: Double,
    /** extra facts, e.g. "veg" for a vegetarian-friendly restaurant */
    val extra: String = "",
    val savedAt: Long,
)

@Dao
interface PlaceDao {
    @Query("SELECT * FROM place")
    fun all(): Flow<List<Place>>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun putAll(places: List<Place>)

    @Query("DELETE FROM place WHERE savedAt < :before") suspend fun prune(before: Long)
    @Query("DELETE FROM place") suspend fun deleteAll()
    @Query("DELETE FROM place WHERE category IN (:categories)") suspend fun deleteCategories(categories: List<String>)
    @Query("SELECT COUNT(*) FROM place") suspend fun count(): Int
}

/** An AI answer kept on the phone. Asking the same thing again costs nothing and works with no internet. */
@Entity(tableName = "ai_cache")
data class AiCacheEntry(
    @PrimaryKey val hash: String,
    val kind: String,
    val prompt: String,
    val answer: String,
    val timeMillis: Long,
)

@Dao
interface AiCacheDao {
    @Query("SELECT * FROM ai_cache WHERE hash = :h")
    suspend fun get(h: String): AiCacheEntry?

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun put(e: AiCacheEntry)

    @Query("SELECT * FROM ai_cache WHERE kind = 'GUIDE' ORDER BY timeMillis DESC")
    fun guideAnswers(): Flow<List<AiCacheEntry>>

    @Delete suspend fun delete(e: AiCacheEntry)

    @Query("DELETE FROM ai_cache") suspend fun deleteAll()

    @Query("DELETE FROM ai_cache WHERE timeMillis < :before")
    suspend fun prune(before: Long)

    /** Keeps only the newest [keep] answers so saved answers never take much space. */
    @Query("DELETE FROM ai_cache WHERE hash NOT IN (SELECT hash FROM ai_cache ORDER BY timeMillis DESC LIMIT :keep)")
    suspend fun trim(keep: Int)

    @Query("SELECT COUNT(*) FROM ai_cache") suspend fun count(): Int
}

/** A saved place (hotel, office, meeting point). [home] marks the one "back to my hotel" goes to. */
@Entity(tableName = "pin")
data class Pin(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val lat: Double,
    val lon: Double,
    val note: String = "",
    val home: Boolean = false,
    /** hotel, airport, safe, parking or other */
    val kind: String = "other",
)

/** One point of the breadcrumb trail left while walking. Kept only on the phone, encrypted. */
@Entity(tableName = "crumb")
data class Crumb(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lat: Double,
    val lon: Double,
    val timeMillis: Long,
)

/** The one medical card a paramedic or doctor may need. Stored encrypted; shown on the SOS screen. */
@Entity(tableName = "medical_card")
data class MedicalCard(
    @PrimaryKey val id: Int = 1,
    val fullName: String = "",
    val bloodGroup: String = "",
    val allergies: String = "",
    val conditions: String = "",
    val medications: String = "",
    val insurance: String = "",
    val embassy: String = "",
) {
    val isEmpty get() = listOf(fullName, bloodGroup, allergies, conditions, medications, insurance, embassy).all { it.isBlank() }
}

@Dao
interface MedicalDao {
    @Query("SELECT * FROM medical_card WHERE id = 1") fun card(): Flow<MedicalCard?>
    @Query("SELECT * FROM medical_card WHERE id = 1") suspend fun get(): MedicalCard?
    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE) suspend fun put(c: MedicalCard)
    @Query("DELETE FROM medical_card") suspend fun deleteAll()
}

/** A business contact met on a trip: scanned from a card or typed, with notes and the day you met. */
@Entity(tableName = "client")
data class Client(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val company: String = "",
    val role: String = "",
    val phone: String = "",
    val email: String = "",
    val notes: String = "",
    val metMillis: Long = 0L,
    /** Words you choose to group clients, separated by commas. */
    val tags: String = "",
)

@Dao
interface ClientDao {
    @Query("SELECT * FROM client ORDER BY name COLLATE NOCASE") fun all(): Flow<List<Client>>
    @Insert suspend fun insert(c: Client): Long
    @androidx.room.Update suspend fun update(c: Client)
    @Delete suspend fun delete(c: Client)
    @Query("DELETE FROM client") suspend fun deleteAll()
}

@Dao
interface CrumbDao {
    @Query("SELECT * FROM crumb ORDER BY timeMillis ASC, id ASC")
    fun all(): Flow<List<Crumb>>

    @Query("SELECT * FROM crumb ORDER BY timeMillis ASC, id ASC")
    suspend fun list(): List<Crumb>

    @Insert suspend fun insert(c: Crumb)

    @Query("DELETE FROM crumb") suspend fun deleteAll()

    /** Keeps only the newest [keep] crumbs so a long walk never grows the database much. */
    @Query("DELETE FROM crumb WHERE id NOT IN (SELECT id FROM crumb ORDER BY timeMillis DESC, id DESC LIMIT :keep)")
    suspend fun trim(keep: Int)

    @Query("SELECT COUNT(*) FROM crumb") suspend fun count(): Int
}

@Dao
interface PinDao {
    @Query("SELECT * FROM pin ORDER BY home DESC, name COLLATE NOCASE")
    fun all(): Flow<List<Pin>>

    @Insert suspend fun insert(p: Pin)
    @Delete suspend fun delete(p: Pin)

    @Query("UPDATE pin SET kind = :kind WHERE id = :id") suspend fun setKind(id: Long, kind: String)
    /** Rename in place: the row keeps its id, so nothing that points at it breaks, and there is no moment with the place missing. */
    @Query("UPDATE pin SET name = :name, kind = :kind WHERE id = :id") suspend fun rename(id: Long, name: String, kind: String)
    @Query("UPDATE pin SET home = 0") suspend fun clearHome()
    @Query("UPDATE pin SET home = 1 WHERE id = :id") suspend fun markHome(id: Long)
    @Query("DELETE FROM pin") suspend fun deleteAll()
}

@Entity(tableName = "emergency_contact")
data class EmergencyContact(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    /** e.g. "Blood group O+, allergic to penicillin" or "Embassy" */
    val note: String = "",
)

@Dao
interface ContactDao {
    @Query("SELECT * FROM emergency_contact ORDER BY name COLLATE NOCASE")
    fun all(): Flow<List<EmergencyContact>>

    @Insert suspend fun insert(c: EmergencyContact)
    @Delete suspend fun delete(c: EmergencyContact)

    @Query("DELETE FROM emergency_contact") suspend fun deleteAll()
}

/** What the other person said, in English and in their own words. Audio is never stored. */
@Entity(tableName = "transcript")
data class Transcript(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val english: String,
    val lang: String,
    val timeMillis: Long,
    /** The original words in the other person's language ("" for rows saved by older versions). */
    val original: String = "",
)

@Dao
interface TranscriptDao {
    @Query("SELECT * FROM transcript ORDER BY timeMillis DESC")
    fun all(): Flow<List<Transcript>>

    @Insert suspend fun insert(t: Transcript)
    @Delete suspend fun delete(t: Transcript)

    @Query("DELETE FROM transcript")
    suspend fun deleteAll()

    @Query("DELETE FROM transcript WHERE timeMillis < :before")
    suspend fun deleteOlderThan(before: Long)

    @Query("SELECT COUNT(*) FROM transcript")
    suspend fun count(): Int
}
