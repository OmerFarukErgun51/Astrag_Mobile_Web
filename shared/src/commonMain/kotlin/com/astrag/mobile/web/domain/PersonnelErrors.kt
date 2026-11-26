package com.astrag.mobile.web.domain

/** SDK diagnostics stay in logs; the registration screen receives a Turkish explanation. */
fun personnelErrorMessage(code: String?, fallback: String): String = when (code) {
    "PERMISSION_DENIED", "NOT_AUTHORIZED" -> "Bu işlem için erişim izni bulunamadı. Seçili şantiyede İK veya mühendis yetkinizi kontrol edin."
    "UNAUTHENTICATED", "NOT_AUTHENTICATED" -> "Oturumunuz doğrulanamadı. Çıkış yapıp yeniden giriş yapın."
    "UNAVAILABLE", "NETWORK", "DEADLINE_EXCEEDED", "RETRY_LIMIT_EXCEEDED" -> "Sunucuya ulaşılamadı. İnternet bağlantınızı kontrol edip yeniden deneyin."
    "RESOURCE_EXHAUSTED", "QUOTA_EXCEEDED" -> "Hizmetin kullanım sınırına ulaşıldı. Daha sonra yeniden deneyin."
    "NOT_FOUND", "OBJECT_NOT_FOUND" -> "İstenen kayıt veya dosya bulunamadı. Listeyi yenileyip yeniden deneyin."
    "ABORTED" -> "Kayıt başka bir işlem sırasında değişti. Listeyi yenileyip yeniden deneyin."
    "CANCELLED", "CANCELED" -> "İşlem iptal edildi."
    else -> fallback
}
