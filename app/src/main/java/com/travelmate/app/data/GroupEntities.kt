package com.travelmate.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** "My details": the traveller's own name, phone and email, and the unique ID the app made for them. The ID never changes. Kept in the encrypted database. */
@Entity(tableName = "profile")
data class Profile(@PrimaryKey val id: Int = 1, val userId: String, val name: String, val phone: String, val email: String)

/** A group of travellers. [keyB64] is the group's secret: whoever has it can read the group's files. [nextSeq] numbers what THIS phone adds to the group. */
@Entity(tableName = "tgroup")
data class TravelGroup(
    @PrimaryKey val groupId: String, val name: String, val keyB64: String, val leaderId: String, val maxMembers: Int, val createdAt: Long,
    val nextSeq: Long, val sharePhone: Boolean, val lastImportAt: Long, val lastExportAt: Long,
)

@Entity(tableName = "gmember", primaryKeys = ["groupId", "userId"])
data class GroupMemberRow(
    val groupId: String, val userId: String, val name: String, val family: String, val phone: String?, val joinedAt: Long, val updatedAt: Long,
    val removed: Boolean, val removedBy: String?, val lastSeenAt: Long,
)

@Entity(tableName = "gexpense", primaryKeys = ["groupId", "id"])
data class GroupExpenseRow(
    val groupId: String, val id: String, val ownerId: String, val title: String, val amountMinor: Long, val currency: String, val category: String,
    val payerId: String, val sharedWith: String, val dateMillis: Long, val updatedAt: Long, val deleted: Boolean,
)

@Entity(tableName = "gnotice", primaryKeys = ["groupId", "id"])
data class GroupNoticeRow(
    val groupId: String, val id: String, val kind: String, val text: String, val lat: Double?, val lon: Double?, val authorId: String,
    val atMillis: Long, val updatedAt: Long, val deleted: Boolean,
)

@Dao
interface GroupDao {
    @Query("SELECT * FROM profile WHERE id = 1") fun profile(): Flow<Profile?>
    @Query("SELECT * FROM profile WHERE id = 1") suspend fun profileNow(): Profile?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putProfile(p: Profile)

    @Query("SELECT * FROM tgroup ORDER BY createdAt DESC") fun groups(): Flow<List<TravelGroup>>
    @Query("SELECT * FROM tgroup") suspend fun groupsNow(): List<TravelGroup>
    @Query("SELECT * FROM tgroup WHERE groupId = :id") suspend fun group(id: String): TravelGroup?
    @Query("SELECT * FROM tgroup WHERE groupId = :id") fun groupFlow(id: String): Flow<TravelGroup?>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putGroup(g: TravelGroup)
    // Small targeted updates: writing back a whole row that was read earlier could undo a counter change made in between (e.g. by a sync thread).
    @Query("UPDATE tgroup SET lastExportAt = :t WHERE groupId = :id") suspend fun setLastExport(id: String, t: Long)
    @Query("UPDATE tgroup SET lastImportAt = :t WHERE groupId = :id") suspend fun setLastImport(id: String, t: Long)
    @Query("UPDATE tgroup SET sharePhone = :v WHERE groupId = :id") suspend fun setSharePhone(id: String, v: Boolean)
    @Query("UPDATE tgroup SET nextSeq = :n WHERE groupId = :id AND nextSeq < :n") suspend fun raiseNextSeq(id: String, n: Long)

    @Query("SELECT * FROM gmember WHERE groupId = :id") fun members(id: String): Flow<List<GroupMemberRow>>
    @Query("SELECT * FROM gmember WHERE groupId = :id") suspend fun membersNow(id: String): List<GroupMemberRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putMembers(list: List<GroupMemberRow>)

    @Query("SELECT * FROM gexpense WHERE groupId = :id ORDER BY dateMillis DESC, id") fun expenses(id: String): Flow<List<GroupExpenseRow>>
    @Query("SELECT * FROM gexpense WHERE groupId = :id") suspend fun expensesNow(id: String): List<GroupExpenseRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putExpenses(list: List<GroupExpenseRow>)

    @Query("SELECT * FROM gnotice WHERE groupId = :id ORDER BY updatedAt DESC") fun notices(id: String): Flow<List<GroupNoticeRow>>
    @Query("SELECT * FROM gnotice WHERE groupId = :id") suspend fun noticesNow(id: String): List<GroupNoticeRow>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putNotices(list: List<GroupNoticeRow>)

    @Query("DELETE FROM tgroup WHERE groupId = :id") suspend fun deleteGroup(id: String)
    @Query("DELETE FROM gmember WHERE groupId = :id") suspend fun deleteMembers(id: String)
    @Query("DELETE FROM gexpense WHERE groupId = :id") suspend fun deleteExpenses(id: String)
    @Query("DELETE FROM gnotice WHERE groupId = :id") suspend fun deleteNotices(id: String)

    // for the backup: everything at once
    @Query("SELECT * FROM gmember") suspend fun allMembersNow(): List<GroupMemberRow>
    @Query("SELECT * FROM gexpense") suspend fun allExpensesNow(): List<GroupExpenseRow>
    @Query("SELECT * FROM gnotice") suspend fun allNoticesNow(): List<GroupNoticeRow>
    @Query("DELETE FROM profile") suspend fun deleteProfile()
    @Query("DELETE FROM tgroup") suspend fun deleteAllGroups()
    @Query("DELETE FROM gmember") suspend fun deleteAllMembers()
    @Query("DELETE FROM gexpense") suspend fun deleteAllExpenses()
    @Query("DELETE FROM gnotice") suspend fun deleteAllNotices()
}
