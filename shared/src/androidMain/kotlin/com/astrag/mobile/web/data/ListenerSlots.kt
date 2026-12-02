package com.astrag.mobile.web.data

import com.google.firebase.firestore.ListenerRegistration

/**
 * Adlandırılmış dinleyici yuvaları: aynı ad için yeni dinleyici kurulunca eskisi kapatılır.
 * Ekranlar yenilendikçe (aşağı çekip yenileme, şantiye değişimi) Firestore dinleyicilerinin
 * birikmesini ve eski şantiyenin verisinin yeni ekrana karışmasını önler.
 */
internal class ListenerSlots {
    private val regs = HashMap<String, ListenerRegistration>()

    fun put(name: String, registration: ListenerRegistration) {
        regs.put(name, registration)?.remove()
    }

    fun stop(name: String) {
        regs.remove(name)?.remove()
    }
}
