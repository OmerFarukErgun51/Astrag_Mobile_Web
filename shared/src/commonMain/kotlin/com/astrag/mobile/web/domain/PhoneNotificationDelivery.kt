package com.astrag.mobile.web.domain

enum class PhoneNotificationDelivery { SHOW, WAIT_FOR_AUTH, DROP }

/** A cold Firebase process may not have restored Auth yet; never replace that check with stored preferences. */
fun phoneNotificationDelivery(
    data: Map<String, String>, activeEmail: String, authenticatedEmail: String?, nowMillis: Long, attempt: Int = 0
): PhoneNotificationDelivery {
    if (phoneNotificationTarget(data, activeEmail, activeEmail) == null) return PhoneNotificationDelivery.DROP
    val sentAt = data["sentAt"]?.toLongOrNull() ?: 0L
    if (sentAt > 0 && nowMillis - sentAt >= 24L * 60 * 60 * 1000) return PhoneNotificationDelivery.DROP
    if (authenticatedEmail == null && attempt < 5) return PhoneNotificationDelivery.WAIT_FOR_AUTH
    return if (phoneNotificationTarget(data, activeEmail, authenticatedEmail) != null) PhoneNotificationDelivery.SHOW
        else PhoneNotificationDelivery.DROP
}
