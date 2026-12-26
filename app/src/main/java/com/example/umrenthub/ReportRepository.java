package com.example.umrenthub;

import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.Map;

/**
 * M4 FR4.3: report a listing. Saves the report AND hides the listing
 * (status = "hidden") in one batch, pending review by the owner / admin.
 */
public class ReportRepository {

    public static final String REPORTS = "reports";
    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    public Task<Void> reportAndHide(String itemId, String itemTitle, String itemOwnerId,
                                    String reporterId, String reason, String details) {
        WriteBatch batch = db.batch();

        DocumentReference reportRef = db.collection(REPORTS).document();
        Map<String, Object> report = new HashMap<>();
        report.put("itemId", itemId);
        report.put("itemTitle", itemTitle);
        report.put("itemOwnerId", itemOwnerId);
        report.put("reporterId", reporterId);
        report.put("reason", reason);
        report.put("details", details);
        report.put("status", "pending");        // admin reviews it in the Firebase console
        report.put("createdAt", FieldValue.serverTimestamp());
        batch.set(reportRef, report);

        // Hide the listing from the marketplace for everyone
        batch.update(db.collection(ItemRepository.ITEMS).document(itemId), "status", "hidden");

        return batch.commit();
    }
}