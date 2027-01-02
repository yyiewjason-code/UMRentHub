package com.example.umrenthub;

import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * The Firestore "photos" collection: one compressed photo per document.
 * Bookings/items only keep the photo IDs, so their documents stay small.
 * Security rules decide who may read each photo (booking photos: renter + owner only).
 */
public class PhotoRepository {

    public static final String PHOTOS = "photos";
    public static final String KIND_HANDOVER = "handover";   // FR3.3
    public static final String KIND_RETURN = "return";       // FR3.3 / FR4.2
    public static final String KIND_LISTING = "listing";     // FR2.3 (M2, later)

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /** A new, empty photo document reference (its ID is generated on the phone). */
    public DocumentReference newPhotoRef() {
        return db.collection(PHOTOS).document();
    }

    /** The data saved for one photo. bookingId or itemId may be null. */
    public static Map<String, Object> photoDoc(String base64, String uploaderId,
                                               String bookingId, String itemId, String kind) {
        Map<String, Object> photo = new HashMap<>();
        photo.put("data", base64);
        photo.put("uploaderId", uploaderId);
        photo.put("bookingId", bookingId);
        photo.put("itemId", itemId);
        photo.put("kind", kind);
        photo.put("createdAt", FieldValue.serverTimestamp());
        return photo;
    }

    public Task<DocumentSnapshot> getPhoto(String photoId) {
        return db.collection(PHOTOS).document(photoId).get();
    }
}