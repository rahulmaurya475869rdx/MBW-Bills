package com.mbwbill.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface WarrantyDao {
    @Query("SELECT * FROM warranty_cards ORDER BY createdAt DESC")
    fun getAll(): Flow<List<WarrantyCard>>

    @Query("SELECT * FROM warranty_cards WHERE serialNo LIKE '%' || :q || '%'")
    fun search(q: String): Flow<List<WarrantyCard>>

    @Query("SELECT * FROM warranty_cards WHERE serialNo = :serial LIMIT 1")
    suspend fun getBySerial(serial: String): WarrantyCard?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(card: WarrantyCard)

    @Query("DELETE FROM warranty_cards WHERE serialNo = :serial")
    suspend fun deleteBySerial(serial: String)

    // 👇 Cloud Sync ke liye naye functions
    @Query("SELECT * FROM warranty_cards WHERE synced = 0")
    suspend fun getUnsynced(): List<WarrantyCard>

    @Query("UPDATE warranty_cards SET synced = 1 WHERE serialNo = :serial")
    suspend fun markSynced(serial: String)
}
