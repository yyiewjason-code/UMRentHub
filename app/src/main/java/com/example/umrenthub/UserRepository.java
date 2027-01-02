package com.example.umrenthub;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.HashMap;
import java.util.Map;

/**
 * All reads/writes to the Firestore "users" collection.
 * Document ID = Firebase Auth UID, so each student has exactly one profile.
 */
public class UserRepository {

    private static final String USERS = "users";
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    private DocumentReference userDoc(String uid) {
        return db.collection(USERS).document(uid);
    }

    /** Creates users/{uid} the first time a verified student logs in. Never overwrites an existing profile. */
    public Task<Void> ensureProfile(FirebaseUser user) {
        DocumentReference ref = userDoc(user.getUid());
        return ref.get().continueWithTask(task -> {
            DocumentSnapshot snap = task.getResult();
            if (snap != null && snap.exists()) {
                return Tasks.<Void>forResult(null);
            }
            String email = user.getEmail() == null ? "" : user.getEmail();

            Map<String, Object> profile = new HashMap<>();
            profile.put("email", email);
            profile.put("matric", email.split("@")[0].toUpperCase());
            profile.put("name", "");
            profile.put("faculty", "");
            profile.put("college", "");
            profile.put("greenPoints", 0);      // used by M5
            profile.put("co2SavedKg", 0.0);     // used by M5
            profile.put("createdAt", FieldValue.serverTimestamp());
            return ref.set(profile);
        });
    }

    public Task<DocumentSnapshot> getProfile(String uid) {
        return userDoc(uid).get();
    }

    /** Live updates: the listener fires now and again every time the profile changes. */
    public ListenerRegistration listenToProfile(String uid, EventListener<DocumentSnapshot> listener) {
        return userDoc(uid).addSnapshotListener(listener);
    }

    /** FR1.2: update name, faculty and college. Merge keeps other fields (e.g. greenPoints). */
    public Task<Void> updateProfile(String uid, String name, String faculty, String college) {
        Map<String, Object> changes = new HashMap<>();
        changes.put("name", name);
        changes.put("faculty", faculty);
        changes.put("college", college);
        return userDoc(uid).set(changes, SetOptions.merge());
    }
}