package com.mbwbill.app.data

data class BackupData(
    val customers: List<Customer> = emptyList(),
    val warrantyCards: List<WarrantyCard> = emptyList()
)
