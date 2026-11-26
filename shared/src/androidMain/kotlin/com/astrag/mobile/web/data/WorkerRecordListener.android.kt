package com.astrag.mobile.web.data

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.*

/** Each crew query has a fixed employee ID, so rules can verify the live assignment. */
internal fun observeWorkerRecords(
    db: FirebaseFirestore, source: CollectionReference, workspaceId: String, ownerField: String,
    onDocuments: (List<DocumentSnapshot>?, FirebaseFirestoreException?) -> Unit
): ListenerRegistration {
    val email = FirebaseAuth.getInstance().currentUser?.email?.lowercase().orEmpty()
    val records = mutableListOf<ListenerRegistration>()
    val crewListeners = mutableListOf<ListenerRegistration>()
    val crewRows = mutableMapOf<String, Set<String>>()
    var stopped = false
    var generation = 0
    var signature = ""
    var queryKeys: Set<String>? = null
    fun resetRecords() {
        generation++
        records.forEach { it.remove() }; records.clear(); queryKeys = null
    }
    fun listen(queries: List<Pair<String, Query>>) {
        val keys = queries.map { it.first }.toSet()
        if (keys == queryKeys) return
        resetRecords(); queryKeys = keys
        val version = generation
        val rows = mutableMapOf<String, List<DocumentSnapshot>>()
        onDocuments(emptyList(), null)
        queries.forEach { (key, query) -> records += query.addSnapshotListener { snapshot, error ->
            if (!stopped && generation == version) {
                if (error != null) {
                    rows.remove(key)
                    onDocuments(rows.values.flatten().distinctBy { it.reference.path }, error)
                } else {
                    rows[key] = snapshot?.documents.orEmpty()
                    onDocuments(rows.values.flatten().distinctBy { it.reference.path }, null)
                }
            }
        } }
    }
    fun listenCrew() {
        val ids = crewRows.values.flatten().toSortedSet()
        listen(listOf("personal" to source.whereEqualTo(ownerField, email)) +
            ids.map { "worker:$it" to source.whereEqualTo("employeeId", it) })
    }
    val profile = if (email.isBlank()) null else db.collection("Kullanicilar").document(email)
        .addSnapshotListener { snapshot, error ->
            if (!stopped) {
                val role = snapshot?.getString("role").orEmpty()
                val active = snapshot?.getBoolean("isActive") ?: true
                val sites = snapshot?.getString("approvedWorkspaceIds").orEmpty().split(',')
                val next = "$role|$active|${sites.joinToString(",")}"
                if (error != null || snapshot?.exists() != true || !active || (role != "boss" && workspaceId !in sites)) {
                    signature = ""
                    crewListeners.forEach { it.remove() }; crewListeners.clear(); crewRows.clear()
                    resetRecords(); onDocuments(emptyList(), error)
                } else if (signature != next) {
                    signature = next
                    crewListeners.forEach { it.remove() }; crewListeners.clear(); crewRows.clear()
                    resetRecords()
                    if (role != "foreman") listen(listOf("all" to source)) else {
                        listenCrew()
                        val personnel = db.collection("Personeller").whereEqualTo("foremanEmail", email)
                        listOf("legacy" to personnel.whereEqualTo("workspaceId", workspaceId),
                            "multi" to personnel.whereArrayContains("workspaceIds", workspaceId)).forEach { (key, query) ->
                            val profileVersion = next
                            crewListeners += query.addSnapshotListener { crew, failure ->
                                if (!stopped && signature == profileVersion) {
                                    if (failure != null) {
                                        crewRows.remove(key); listenCrew(); onDocuments(null, failure)
                                    } else {
                                        crewRows[key] = crew?.documents?.map { it.id }?.toSet().orEmpty()
                                        listenCrew()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    if (profile == null) onDocuments(emptyList(), null)
    return object : ListenerRegistration {
        override fun remove() {
            stopped = true; profile?.remove()
            crewListeners.forEach { it.remove() }; crewListeners.clear(); resetRecords()
        }
    }
}
