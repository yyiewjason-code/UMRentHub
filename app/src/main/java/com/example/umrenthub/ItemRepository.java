package com.example.umrenthub;

import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * All reads/writes to the Firestore "items" collection (M3 marketplace).
 */
public class ItemRepository {

    public static final String ITEMS = "items";
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /** Live marketplace feed, newest first. Fires again whenever any listing changes. */
    public ListenerRegistration listenToItems(EventListener<QuerySnapshot> listener) {
        return db.collection(ITEMS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .addSnapshotListener(listener);
    }

    /**
     * FR3 + M2: a signed-in student publishes a listing.
     * The baseline photo(s) (FR2.3) and the item are saved together in one batch.
     * The AI's suggestion is stored too, so AI accuracy can be measured later
     * (how often aiSuggestedCategory == the category the student kept).
     */
    public Task<Void> addItem(String ownerId, String ownerName, String ownerMatric,
                              String faculty, String college, String listingType,
                              String title, String category, String description,
                              int ratePerDay, int deposit,
                              List<String> pickupSpots, String imageUrl,
                              List<String> photosBase64,
                              String aiSuggestedCategory, double aiConfidence) {
        WriteBatch batch = db.batch();
        DocumentReference itemRef = db.collection(ITEMS).document();

        // FR2.3: baseline condition photo(s), readable by any UM student
        PhotoRepository photos = new PhotoRepository();
        List<String> photoIds = new ArrayList<>();
        for (String data : photosBase64) {
            DocumentReference photoRef = photos.newPhotoRef();
            batch.set(photoRef, PhotoRepository.photoDoc(data, ownerId, null, itemRef.getId(),
                    PhotoRepository.KIND_LISTING));
            photoIds.add(photoRef.getId());
        }

        Map<String, Object> item = new HashMap<>();
        item.put("title", title);
        item.put("category", category);
        item.put("description", description);
        item.put("listingType", listingType);  // "rent" or "sell" (FR3.1 filter)
        item.put("ratePerDay", ratePerDay);
        item.put("deposit", deposit);
        item.put("ownerId", ownerId);          // checked by security rules (NFR2)
        item.put("ownerName", ownerName);
        item.put("ownerMatric", ownerMatric);
        item.put("faculty", faculty);
        item.put("college", college);          // owner's residential college (FR3.1 filter)
        item.put("pickupSpots", pickupSpots);
        item.put("imageUrl", imageUrl);
        item.put("photoIds", photoIds);        // FR2.3 baseline photos
        item.put("aiSuggestedCategory", aiSuggestedCategory); // M2 accuracy evaluation
        item.put("aiConfidence", aiConfidence);
        item.put("status", "available");
        item.put("bookedDates", new ArrayList<String>()); // filled by bookings (FR3.2)
        item.put("ownerRating", 5.0);
        item.put("ownerReviews", 0);
        item.put("createdAt", FieldValue.serverTimestamp());
        batch.set(itemRef, item);

        return batch.commit();
    }

    /** Owner-only delete. Firestore rules reject anyone else with PERMISSION_DENIED (NFR2). */
    public Task<Void> deleteItem(String itemId) {
        return db.collection(ITEMS).document(itemId).delete();
    }
}