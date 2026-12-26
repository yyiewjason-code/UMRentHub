package com.example.umrenthub;

import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * All booking logic (M3 FR3.2) and the climate calculation on return (M5 FR5.1).
 */
public class BookingRepository {

    public static final String BOOKINGS = "bookings";

    public static final String STATUS_REQUESTED = "requested";
    public static final String STATUS_ACCEPTED = "accepted";
    public static final String STATUS_REJECTED = "rejected";
    public static final String STATUS_CANCELLED = "cancelled";
    public static final String STATUS_HANDED_OVER = "handed_over";
    public static final String STATUS_RETURNED = "returned";

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /** e.g. datesFor("2026-12-21", 3) -> ["2026-12-21", "2026-12-22", "2026-12-23"] */
    public static List<String> datesFor(String startDate, int days) {
        LocalDate start = LocalDate.parse(startDate);
        List<String> dates = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            dates.add(start.plusDays(i).toString());
        }
        return dates;
    }

    /**
     * FR3.2: request a booking inside a TRANSACTION.
     * Reads the item's bookedDates, rejects any overlap, then reserves the dates
     * and creates the booking together (all-or-nothing) -> no double booking.
     * Returns the new booking ID.
     */
    @SuppressWarnings("unchecked")
    public Task<String> requestBooking(String itemId, String renterId, String renterName,
                                       String startDate, int days, String pickupSpot) {
        DocumentReference itemRef = db.collection(ItemRepository.ITEMS).document(itemId);
        DocumentReference bookingRef = db.collection(BOOKINGS).document();
        List<String> wanted = datesFor(startDate, days);

        return db.runTransaction(transaction -> {
            DocumentSnapshot item = transaction.get(itemRef);

            if (!item.exists()) {
                throw new FirebaseFirestoreException("This listing no longer exists",
                        FirebaseFirestoreException.Code.FAILED_PRECONDITION);
            }
            String ownerId = item.getString("ownerId");
            if (renterId.equals(ownerId)) {
                throw new FirebaseFirestoreException("You can't rent your own item",
                        FirebaseFirestoreException.Code.FAILED_PRECONDITION);
            }
            if (!"available".equals(item.getString("status"))) {
                throw new FirebaseFirestoreException("This item is not available",
                        FirebaseFirestoreException.Code.FAILED_PRECONDITION);
            }

            // The double-booking check
            List<String> booked = (List<String>) item.get("bookedDates");
            if (booked != null) {
                for (String date : wanted) {
                    if (booked.contains(date)) {
                        throw new FirebaseFirestoreException(
                                "Already booked on " + date + ". Please choose other dates.",
                                FirebaseFirestoreException.Code.FAILED_PRECONDITION);
                    }
                }
            }

            Long rate = item.getLong("ratePerDay");
            Long deposit = item.getLong("deposit");
            int rateValue = rate == null ? 0 : rate.intValue();

            Map<String, Object> booking = new HashMap<>();
            booking.put("itemId", itemId);
            booking.put("itemTitle", item.getString("title"));
            booking.put("itemCategory", item.getString("category"));
            booking.put("itemImage", item.getString("imageUrl"));
            booking.put("ownerId", ownerId);
            booking.put("ownerName", item.getString("ownerName"));
            booking.put("renterId", renterId);
            booking.put("renterName", renterName);
            booking.put("dates", wanted);
            booking.put("startDate", wanted.get(0));
            booking.put("endDate", wanted.get(wanted.size() - 1));
            booking.put("days", days);
            booking.put("totalCost", rateValue * days);
            booking.put("deposit", deposit == null ? 0 : deposit.intValue());
            booking.put("pickupSpot", pickupSpot);
            booking.put("status", STATUS_REQUESTED);
            booking.put("co2SavedKg", 0.0);
            booking.put("greenPoints", 0);
            booking.put("createdAt", FieldValue.serverTimestamp());
            booking.put("updatedAt", FieldValue.serverTimestamp());

            // Both writes succeed together or not at all
            transaction.update(itemRef, "bookedDates", FieldValue.arrayUnion(wanted.toArray()));
            transaction.set(bookingRef, booking);
            return bookingRef.getId();
        });
    }

    /** Bookings where I am the renter ("My Rentals"). */
    public ListenerRegistration listenAsRenter(String uid, EventListener<QuerySnapshot> listener) {
        return db.collection(BOOKINGS).whereEqualTo("renterId", uid).addSnapshotListener(listener);
    }

    /** Bookings for items I own ("Requests for my items"). */
    public ListenerRegistration listenAsOwner(String uid, EventListener<QuerySnapshot> listener) {
        return db.collection(BOOKINGS).whereEqualTo("ownerId", uid).addSnapshotListener(listener);
    }

    /** Owner accepts a request. */
    public Task<Void> accept(String bookingId) {
        return setStatus(bookingId, STATUS_ACCEPTED);
    }

    /**
     * FR3.3: owner completes the handover checklist.
     * Saves the condition photos AND marks the booking as handed over in one batch.
     */
    public Task<Void> markHandedOver(String bookingId, String uploaderId, List<String> photosBase64) {
        WriteBatch batch = db.batch();
        PhotoRepository photos = new PhotoRepository();
        List<String> photoIds = new ArrayList<>();
        for (String data : photosBase64) {
            DocumentReference ref = photos.newPhotoRef();
            batch.set(ref, PhotoRepository.photoDoc(data, uploaderId, bookingId, null,
                    PhotoRepository.KIND_HANDOVER));
            photoIds.add(ref.getId());
        }
        Map<String, Object> update = new HashMap<>();
        update.put("status", STATUS_HANDED_OVER);
        update.put("handoverPhotos", photoIds);
        update.put("updatedAt", FieldValue.serverTimestamp());
        batch.update(db.collection(BOOKINGS).document(bookingId), update);
        return batch.commit();
    }

    /** Owner rejects -> booking closed and the dates become free again. */
    public Task<Void> reject(String bookingId, String itemId, List<String> dates) {
        return closeAndReleaseDates(bookingId, itemId, dates, STATUS_REJECTED);
    }

    /** Renter cancels a request that hasn't been accepted yet -> dates freed. */
    public Task<Void> cancel(String bookingId, String itemId, List<String> dates) {
        return closeAndReleaseDates(bookingId, itemId, dates, STATUS_CANCELLED);
    }

    /**
     * FR3.3 + FR5.1: owner completes the return checklist.
     * In one transaction: save the return photos, mark returned, calculate avoided
     * CO2e + Green Points, and add it to the campus-wide total (FR5.2).
     * Returns the CO2e saved.
     */
    public Task<Double> confirmReturn(String bookingId, String uploaderId, List<String> photosBase64) {
        DocumentReference bookingRef = db.collection(BOOKINGS).document(bookingId);
        DocumentReference campusRef = db.collection("stats").document("campus");

        return db.runTransaction(transaction -> {
            // Firestore rule: all reads must happen before any writes in a transaction
            DocumentSnapshot booking = transaction.get(bookingRef);
            DocumentSnapshot campus = transaction.get(campusRef);

            if (!STATUS_HANDED_OVER.equals(booking.getString("status"))) {
                throw new FirebaseFirestoreException(
                        "The item must be handed over before it can be returned",
                        FirebaseFirestoreException.Code.FAILED_PRECONDITION);
            }

            String category = booking.getString("itemCategory");
            double co2 = CarbonCalculator.INSTANCE.calculateAvoidedCo2(category == null ? "" : category);
            int points = CarbonCalculator.INSTANCE.calculateGreenPoints(co2);

            // Return photos (FR3.3), kept as evidence for disputes (FR4.2)
            List<String> photoIds = new ArrayList<>();
            for (String data : photosBase64) {
                DocumentReference photoRef = db.collection(PhotoRepository.PHOTOS).document();
                transaction.set(photoRef, PhotoRepository.photoDoc(data, uploaderId, bookingId, null,
                        PhotoRepository.KIND_RETURN));
                photoIds.add(photoRef.getId());
            }

            Map<String, Object> update = new HashMap<>();
            update.put("returnPhotos", photoIds);
            update.put("status", STATUS_RETURNED);
            update.put("co2SavedKg", co2);
            update.put("greenPoints", points);
            update.put("returnedAt", FieldValue.serverTimestamp());
            update.put("updatedAt", FieldValue.serverTimestamp());
            transaction.update(bookingRef, update);

            if (campus.exists()) {
                transaction.update(campusRef,
                        "totalCo2Kg", FieldValue.increment(co2),
                        "totalReturns", FieldValue.increment(1));
            } else {
                Map<String, Object> first = new HashMap<>();
                first.put("totalCo2Kg", co2);
                first.put("totalReturns", 1);
                transaction.set(campusRef, first);
            }
            return co2;
        });
    }

    /** Live campus-wide total for the climate dashboard (FR5.2). */
    public ListenerRegistration listenToCampusStats(EventListener<DocumentSnapshot> listener) {
        return db.collection("stats").document("campus").addSnapshotListener(listener);
    }

    // ---------- helpers ----------

    private Task<Void> setStatus(String bookingId, String status) {
        return db.collection(BOOKINGS).document(bookingId)
                .update("status", status, "updatedAt", FieldValue.serverTimestamp());
    }

    private Task<Void> closeAndReleaseDates(String bookingId, String itemId,
                                            List<String> dates, String status) {
        WriteBatch batch = db.batch();
        batch.update(db.collection(BOOKINGS).document(bookingId),
                "status", status, "updatedAt", FieldValue.serverTimestamp());
        batch.update(db.collection(ItemRepository.ITEMS).document(itemId),
                "bookedDates", FieldValue.arrayRemove(dates.toArray()));
        return batch.commit();
    }
}