package com.example.umrenthub;

import android.content.Context;
import android.util.Log;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * NFR2: six negative security tests run against the REAL Firestore server.
 * Each test tries something a student must NOT be able to do. A test passes
 * when Firebase answers PERMISSION_DENIED (or the app blocks it, for test 1).
 * Results go to Logcat (tag NFR2_SECURITY) and back to the screen.
 */
public class SecurityTests {

    public interface Callback {
        void onDone(List<String> lines, int blocked, int total);
    }

    private static final String TAG = "NFR2_SECURITY";
    private static final int TOTAL = 6;

    public static void runAll(Context context, Callback callback) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        String me = FirebaseAuth.getInstance().getUid();

        String[] results = new String[TOTAL];
        AtomicInteger blocked = new AtomicInteger(0);
        AtomicInteger finished = new AtomicInteger(0);

        Runnable doneOne = () -> {
            if (finished.incrementAndGet() == TOTAL) {
                callback.onDone(Arrays.asList(results), blocked.get(), TOTAL);
            }
        };

        // ---- Test 1: register with a non-UM email (blocked by the app before Firebase) ----
        boolean gmailAllowed = SecurityGuard.INSTANCE.isValidUmEmail("student@gmail.com");
        record(results, 0, "1. Register with student@gmail.com", !gmailAllowed,
                gmailAllowed ? "ALLOWED" : "Rejected by UM-email check", blocked);
        doneOne.run();

        // ---- Test 3: delete a booking (rule: nobody may delete bookings) ----
        db.collection(BookingRepository.BOOKINGS).document("nfr2-other-users-booking").delete()
                .addOnSuccessListener(v -> { record(results, 2, "3. Delete another user's booking", false, "ALLOWED", blocked); doneOne.run(); })
                .addOnFailureListener(e -> { record(results, 2, "3. Delete another user's booking", isDenied(e), reason(e), blocked); doneOne.run(); });

        // ---- Test 4: read private handover/return photos you are not part of ----
        db.collection(PhotoRepository.PHOTOS).whereEqualTo("kind", PhotoRepository.KIND_RETURN).limit(1).get()
                .addOnSuccessListener(s -> { record(results, 3, "4. Read private dispute photos", false, "ALLOWED", blocked); doneOne.run(); })
                .addOnFailureListener(e -> { record(results, 3, "4. Read private dispute photos", isDenied(e), reason(e), blocked); doneOne.run(); });

        // ---- Test 5: write to the database while NOT signed in ----
        // A second Firebase app instance that has no signed-in user.
        FirebaseApp anonApp;
        try {
            anonApp = FirebaseApp.initializeApp(context, FirebaseApp.getInstance().getOptions(), "nfr2-anon");
        } catch (IllegalStateException alreadyExists) {
            anonApp = FirebaseApp.getInstance("nfr2-anon");
        }
        Map<String, Object> fake = new HashMap<>();
        fake.put("title", "NFR2 unauthenticated write test");
        FirebaseFirestore.getInstance(anonApp).collection(ItemRepository.ITEMS).add(fake)
                .addOnSuccessListener(r -> { record(results, 4, "5. Unauthenticated database write", false, "ALLOWED", blocked); doneOne.run(); })
                .addOnFailureListener(e -> { record(results, 4, "5. Unauthenticated database write", isDenied(e), reason(e), blocked); doneOne.run(); });

        // ---- Tests 2 and 6 need a listing owned by someone else ----
        db.collection(ItemRepository.ITEMS).whereNotEqualTo("ownerId", me).limit(1).get()
                .addOnSuccessListener(snap -> {
                    if (snap.isEmpty()) {
                        record(results, 1, "2. Edit another user's listing", false, "SKIPPED: no listing by another user", blocked);
                        record(results, 5, "6. Modify another user's profile", false, "SKIPPED: no listing by another user", blocked);
                        doneOne.run();
                        doneOne.run();
                        return;
                    }
                    DocumentSnapshot other = snap.getDocuments().get(0);
                    String otherOwner = other.getString("ownerId");

                    // Test 2: change the title of someone else's listing
                    other.getReference().update("title", "Changed by NFR2 test")
                            .addOnSuccessListener(v -> { record(results, 1, "2. Edit another user's listing", false, "ALLOWED", blocked); doneOne.run(); })
                            .addOnFailureListener(e -> { record(results, 1, "2. Edit another user's listing", isDenied(e), reason(e), blocked); doneOne.run(); });

                    // Test 6: change someone else's profile name
                    db.collection("users").document(otherOwner == null ? "unknown" : otherOwner)
                            .update("name", "Changed by NFR2 test")
                            .addOnSuccessListener(v -> { record(results, 5, "6. Modify another user's profile", false, "ALLOWED", blocked); doneOne.run(); })
                            .addOnFailureListener(e -> { record(results, 5, "6. Modify another user's profile", isDenied(e), reason(e), blocked); doneOne.run(); });
                })
                .addOnFailureListener(e -> {
                    record(results, 1, "2. Edit another user's listing", false, "SKIPPED: " + e.getMessage(), blocked);
                    record(results, 5, "6. Modify another user's profile", false, "SKIPPED: " + e.getMessage(), blocked);
                    doneOne.run();
                    doneOne.run();
                });
    }

    private static boolean isDenied(Exception e) {
        return e instanceof FirebaseFirestoreException
                && ((FirebaseFirestoreException) e).getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED;
    }

    private static String reason(Exception e) {
        return isDenied(e) ? "PERMISSION_DENIED" : "Failed: " + e.getMessage();
    }

    private static void record(String[] results, int index, String test, boolean wasBlocked,
                               String outcome, AtomicInteger blocked) {
        if (wasBlocked) blocked.incrementAndGet();
        String line = (wasBlocked ? "PASS  " : "FAIL  ") + test + " -> " + outcome;
        results[index] = line;
        Log.w(TAG, line);
    }
}