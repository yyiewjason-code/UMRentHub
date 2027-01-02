package com.example.umrenthub;

import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * M4 FR4.2: raise a dispute on a returned booking.
 * Document ID = bookingId, so there is at most one dispute per booking.
 * The handover/return photo IDs are copied in as evidence for the admin.
 */
public class DisputeRepository {

    public static final String DISPUTES = "disputes";
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    public Task<Void> raiseDispute(String bookingId, String itemTitle,
                                   String ownerId, String renterId,
                                   String raisedBy, String raisedByName,
                                   String reason, String details,
                                   List<String> handoverPhotos, List<String> returnPhotos) {
        WriteBatch batch = db.batch();

        Map<String, Object> dispute = new HashMap<>();
        dispute.put("bookingId", bookingId);
        dispute.put("itemTitle", itemTitle);
        dispute.put("ownerId", ownerId);
        dispute.put("renterId", renterId);
        dispute.put("raisedBy", raisedBy);
        dispute.put("raisedByName", raisedByName);
        dispute.put("reason", reason);
        dispute.put("details", details);
        dispute.put("handoverPhotos", handoverPhotos);   // evidence
        dispute.put("returnPhotos", returnPhotos);       // evidence
        dispute.put("status", "open");                   // admin resolves it in the Firebase console
        dispute.put("createdAt", FieldValue.serverTimestamp());
        batch.set(db.collection(DISPUTES).document(bookingId), dispute);

        // Flag the booking so both people see "Dispute open" on their card
        batch.update(db.collection(BookingRepository.BOOKINGS).document(bookingId),
                "disputeStatus", "open",
                "updatedAt", FieldValue.serverTimestamp());

        return batch.commit();
    }
}