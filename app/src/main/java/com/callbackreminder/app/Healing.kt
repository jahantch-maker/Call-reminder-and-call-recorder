package com.callbackreminder.app

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 11 Dec (PHONE14) A side listener (help asks, Home card, dossier reasons…) that mends itself. Firestore stops a
 * listener for good after one error, and RB360 stays open for days, so one hiccup meant nothing new until a Force stop.
 * Now, after an error, only this listener attaches again: in 5 s, then longer waits, at most 5 minutes.
 */
private fun healing(open: (onError: () -> Unit) -> ListenerRegistration): ListenerRegistration {
    var reg: ListenerRegistration? = null
    var stopped = false
    var wait = 5_000L
    fun attach() {
        if (stopped) return
        reg = open {
            reg?.remove()
            reg = null
            val w = wait
            wait = (wait * 2).coerceAtMost(300_000L)
            TeamRepo.scope.launch { delay(w); attach() }
        }
    }
    attach()
    return ListenerRegistration { stopped = true; reg?.remove(); reg = null }
}

fun Query.healingListener(body: (QuerySnapshot?, FirebaseFirestoreException?) -> Unit): ListenerRegistration =
    healing { onError -> addSnapshotListener { s, e -> body(s, e); if (e != null) onError() } }

fun DocumentReference.healingListener(body: (DocumentSnapshot?, FirebaseFirestoreException?) -> Unit): ListenerRegistration =
    healing { onError -> addSnapshotListener { s, e -> body(s, e); if (e != null) onError() } }
