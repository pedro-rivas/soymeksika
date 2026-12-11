package com.soymeksika.app.data.firebase

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/*
 * Like the SDK's snapshots(), but a failed listen (permission denied, a missing index...) ends
 * the flow with the error. snapshots() cancels the flow instead, and inside combine() a cancelled
 * input just never emits, which would leave a screen loading forever instead of showing an error.
 */

fun DocumentReference.watch(metadata: MetadataChanges = MetadataChanges.EXCLUDE): Flow<DocumentSnapshot> = callbackFlow {
    val registration = addSnapshotListener(metadata) { snap, error ->
        if (error != null) close(error) else if (snap != null) trySend(snap)
    }
    awaitClose { registration.remove() }
}

fun Query.watch(metadata: MetadataChanges = MetadataChanges.EXCLUDE): Flow<QuerySnapshot> = callbackFlow {
    val registration = addSnapshotListener(metadata) { snap, error ->
        if (error != null) close(error) else if (snap != null) trySend(snap)
    }
    awaitClose { registration.remove() }
}
