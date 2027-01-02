package com.example.umrenthub;

import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.HashMap;
import java.util.Map;

/**
 * M4 FR4.1: ratings and reviews after a completed (returned) booking.
 * Document ID = bookingId_reviewerId, so each person can review a booking only once.
 */
public class ReviewRepository {

    public static final String REVIEWS = "reviews";
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    public Task<Void> addReview(String bookingId, String itemTitle,
                                String reviewerId, String reviewerName,
                                String targetId, String targetName,
                                int rating, String comment) {
        Map<String, Object> review = new HashMap<>();
        review.put("bookingId", bookingId);
        review.put("itemTitle", itemTitle);
        review.put("reviewerId", reviewerId);
        review.put("reviewerName", reviewerName);
        review.put("targetId", targetId);
        review.put("targetName", targetName);
        review.put("rating", rating);           // 1-5, checked by security rules
        review.put("comment", comment);
        review.put("createdAt", FieldValue.serverTimestamp());
        return db.collection(REVIEWS).document(bookingId + "_" + reviewerId).set(review);
    }

    /** Reviews other students wrote about me. */
    public ListenerRegistration listenReviewsAbout(String uid, EventListener<QuerySnapshot> listener) {
        return db.collection(REVIEWS).whereEqualTo("targetId", uid).addSnapshotListener(listener);
    }

    /** Reviews I wrote (used to hide the "Leave review" button once done). */
    public ListenerRegistration listenReviewsBy(String uid, EventListener<QuerySnapshot> listener) {
        return db.collection(REVIEWS).whereEqualTo("reviewerId", uid).addSnapshotListener(listener);
    }
}