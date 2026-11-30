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

    // 👇 Naya Delete function
    @Query("DELETE FROM warranty_cards WHERE serialNo = :serial")
    suspend fun deleteBySerial(serial: String)
}
