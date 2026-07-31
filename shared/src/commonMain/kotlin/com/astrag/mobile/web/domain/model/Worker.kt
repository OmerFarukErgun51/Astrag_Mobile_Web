package com.astrag.mobile.web.domain.model
data class Worker(
    val id: String,
    val name: String,
    val role: String,
    val dailyWage: Double,
    var workDaysCount: Int = 0
) {
    // Hak ediş miktarı yevmiye günü ve günlük ücret çarpımıyla hesaplanır
    val outstandingBalance: Double
        get() = workDaysCount * dailyWage
}