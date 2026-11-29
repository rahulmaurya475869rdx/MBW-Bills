package com.mbwbill.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [Customer::class, WarrantyCard::class], version = 2, exportSchema = false) // version 2 kiya
abstract class AppDatabase : RoomDatabase() {
    abstract fun customerDao(): CustomerDao
    abstract fun warrantyDao(): WarrantyDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null
        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "mbwbill.db"
                )
                .fallbackToDestructiveMigration() // Testing ke liye purana data clear ho jayega
                .build().also { INSTANCE = it }
            }
    }
}
