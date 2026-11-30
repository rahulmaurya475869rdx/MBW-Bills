package com.mbwbill.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "warranty_cards")
data class WarrantyCard(
    @PrimaryKey val serialNo: String,
    val mfgDate: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val synced: Boolean = false // 👈 Naya field
)
