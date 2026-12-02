package com.astrag.mobile.web.domain

/**
 * Proje/kategori adlarını karşılaştırmak için sadeleştirir: baş/son boşluk atılır, iç boşluklar
 * teke indirilir, büyük/küçük harf ve Türkçe noktalı/noktasız i farkı yok sayılır.
 * "Kat 1", " kat  1 " ve "KAT 1" aynı ad sayılır.
 */
fun normalizeEntityName(name: String): String =
    name.trim()
        .replace(Regex("\\s+"), " ")
        .lowercase()
        .replace("i̇", "i") // "İ".lowercase() → "i" + birleşik nokta
        .replace('ı', 'i')

/**
 * [name] başka bir kayıtta zaten kullanılıyor mu? [existing] (kimlik, ad) çiftleridir;
 * yeniden adlandırmada kaydın kendisi [exceptId] ile hariç tutulur.
 */
fun isEntityNameTaken(name: String, existing: List<Pair<String, String>>, exceptId: String? = null): Boolean {
    val wanted = normalizeEntityName(name)
    if (wanted.isEmpty()) return false
    return existing.any { (id, existingName) -> id != exceptId && normalizeEntityName(existingName) == wanted }
}
