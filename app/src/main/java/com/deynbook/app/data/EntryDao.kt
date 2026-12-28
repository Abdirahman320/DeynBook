package com.deynbook.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EntryDao {

    @Insert
    suspend fun insert(entry: Entry)

    /** Only used inside the undo window. After that an entry is voided, never removed. */
    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE entries SET voidedAt = :voidedAt WHERE id = :id AND voidedAt IS NULL")
    suspend fun markVoided(id: String, voidedAt: Long)

    @Query("SELECT * FROM entries WHERE customerId = :customerId ORDER BY createdAt DESC, id DESC")
    fun observeForCustomer(customerId: String): Flow<List<Entry>>

    @Query("SELECT * FROM entries ORDER BY createdAt DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<Entry>>

    @Query("SELECT * FROM entries")
    fun observeAll(): Flow<List<Entry>>
}
