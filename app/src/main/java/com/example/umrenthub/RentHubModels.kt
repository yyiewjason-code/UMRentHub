package com.example.umrenthub

import com.google.android.gms.tasks.Task
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

data class UserProfile(
    val name: String,
    val matric: String,
    val faculty: String,
    val department: String,
    val email: String,
    val avatar: String,
    val college: String = ""
)

data class OwnerInfo(
    val name: String,
    val matric: String,
    val rating: Double,
    val reviews: Int
)

data class RentalItem(
    val id: String,                 // Firestore document ID
    val title: String,
    val category: String,
    val ratePerDay: Int,
    val deposit: Int,
    val faculty: String,
    val owner: OwnerInfo,
    val image: String,
    val available: Boolean = true,
    val pickupSpots: List<String>,
    val ownerId: String = "",       // Firebase UID of the owner
    val bookedDates: List<String> = emptyList(),  // "2026-12-21", ... (FR3.2)
    val college: String = "",                     // owner's residential college (FR3.1)
    val listingType: String = "rent",             // "rent" or "sell" (FR3.1)
    val description: String = "",
    val photoIds: List<String> = emptyList()      // baseline condition photos (FR2.3)
)

data class BorrowRequest(
    val id: Long,
    val title: String,
    val faculty: String,
    val requester: String,
    val timeframe: String,
    val bounty: String,
    val status: String = "Open",
    val postedAgo: String
)

/** One document from the Firestore "bookings" collection. */
data class BookingRecord(
    val id: String,
    val itemId: String,
    val itemTitle: String,
    val itemCategory: String,
    val itemImage: String,
    val ownerId: String,
    val ownerName: String,
    val renterId: String,
    val renterName: String,
    val dates: List<String>,
    val startDate: String,
    val endDate: String,
    val days: Int,
    val totalCost: Int,
    val deposit: Int,
    val pickupSpot: String,
    val status: String,
    val co2SavedKg: Double,
    val greenPoints: Int,
    val updatedAtMillis: Long,
    val handoverPhotos: List<String> = emptyList(),   // photo IDs (FR3.3)
    val returnPhotos: List<String> = emptyList(),     // photo IDs (FR3.3 / FR4.2)
    val disputeStatus: String = ""                    // "" or "open" (FR4.2)
)

object MockData {
    val currentUser = UserProfile(
        name = "Jason Yiew",
        matric = "U2108743",
        faculty = "Faculty",
        department = "FSKTM",
        email = "u2108743@siswa.um.edu.my",
        avatar = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=150&q=80"
    )

    val categories = listOf(
        "All",
        "Academic & Stationery",
        "Formal & Attire",
        "Tech & Gadgets",
        "Media & Creative",
        "Event & Outdoors"
    )

    val initialItems = listOf(
        RentalItem(
            id = "1",
            title = "Formal Black Blazer (Men Slim Fit - Size L)",
            category = "Formal & Attire",
            ratePerDay = 12,
            deposit = 30,
            faculty = "Faculty of Business & Economics",
            owner = OwnerInfo("Sarah Tan", "U2004921", 5.0, 22),
            image = "https://images.unsplash.com/photo-1594938298603-c8148c4dae35?auto=format&fit=crop&w=600&q=80",
            pickupSpots = listOf("FBE Lobby", "KK10", "DTC (Dewan Tunku Canselor)")
        ),
        RentalItem(
            id = "2",
            title = "Casio fx-570EX ClassWiz Calculator",
            category = "Academic & Stationery",
            ratePerDay = 5,
            deposit = 20,
            faculty = "FSKTM",
            owner = OwnerInfo("Aiman Hafiz", "U2102834", 4.9, 14),
            image = "https://images.unsplash.com/photo-1594980596870-8aa52a78d8cd?auto=format&fit=crop&w=600&q=80",
            pickupSpots = listOf("FSKTM Foyer", "KK12 Dataran", "Main Library")
        ),
        RentalItem(
            id = "3",
            title = "Wireless Presenter Clicker with Red Laser",
            category = "Tech & Gadgets",
            ratePerDay = 4,
            deposit = 20,
            faculty = "Faculty of Science",
            owner = OwnerInfo("Jason Yiew", "U2108743", 4.8, 9),
            image = "https://images.unsplash.com/photo-1588508065123-287b28e013da?auto=format&fit=crop&w=600&q=80",
            pickupSpots = listOf("Science Library", "KK8 Courtyard")
        ),
        RentalItem(
            id = "4",
            title = "Sony Alpha A6400 (Body + 16-50mm Lens Kit)",
            category = "Media & Creative",
            ratePerDay = 45,
            deposit = 200,
            faculty = "FSKTM",
            owner = OwnerInfo("Kavitha R.", "U2109811", 4.95, 31),
            image = "https://images.unsplash.com/photo-1516035069371-29a1b244cc32?auto=format&fit=crop&w=600&q=80",
            pickupSpots = listOf("FSKTM Cafe", "KK12")
        ),
        RentalItem(
            id = "5",
            title = "Multi-Port USB-C Hub (HDMI 4K, 3x USB 3.0, PD)",
            category = "Tech & Gadgets",
            ratePerDay = 3,
            deposit = 25,
            faculty = "FSKTM",
            owner = OwnerInfo("Zulhelmi", "U2103321", 4.7, 6),
            image = "https://images.unsplash.com/photo-1544716278-ca5e3f4abd8c?auto=format&fit=crop&w=600&q=80",
            pickupSpots = listOf("FSKTM Block B", "KK12")
        ),
        RentalItem(
            id = "6",
            title = "Heavy Duty 4-Person Camping Tent for SUKMUM",
            category = "Event & Outdoors",
            ratePerDay = 20,
            deposit = 80,
            faculty = "Faculty of Engineering",
            owner = OwnerInfo("Bryan Wong", "U2001198", 4.9, 18),
            image = "https://images.unsplash.com/photo-1510312305653-8ed496efae75?auto=format&fit=crop&w=600&q=80",
            pickupSpots = listOf("Engineering Tower", "KK1")
        )
    )

    val initialRequests = listOf(
        BorrowRequest(
            id = 101,
            title = "Need a USB-C to HDMI adapter for Viva Presentation!",
            faculty = "FSKTM",
            requester = "Lee Jia Wei",
            timeframe = "Tomorrow, 9:00 AM - 1:00 PM",
            bounty = "RM 8 for half day",
            postedAgo = "15 mins ago"
        ),
        BorrowRequest(
            id = 102,
            title = "Looking for Convocation Mortarboard & Gown for pre-shoot",
            faculty = "Faculty of Arts and Social Sciences",
            requester = "Nurul Izzah",
            timeframe = "This Saturday (Full Day)",
            bounty = "RM 25 / day",
            postedAgo = "1 hour ago"
        ),
        BorrowRequest(
            id = 103,
            title = "Microphone Rode Wireless GO II for club event coverage",
            faculty = "Faculty of Engineering",
            requester = "Darren Tan",
            timeframe = "Friday 3 PM - Sunday",
            bounty = "RM 35 / day",
            postedAgo = "3 hours ago"
        )
    )
}

object CarbonCalculator {
    private val emissionFactors = mapOf(
        "Formal & Attire" to 25.0,
        "Academic & Stationery" to 4.5,
        "Tech & Gadgets" to 6.0,
        "Media & Creative" to 55.0,
        "Event & Outdoors" to 35.0
    )

    const val SUBSTITUTION_RATE = 0.70
    const val RENTAL_USAGE_FACTOR = 0.40

    fun calculateAvoidedCo2(category: String): Double {
        val ef = emissionFactors[category] ?: 10.0
        return String.format("%.2f", ef * SUBSTITUTION_RATE * RENTAL_USAGE_FACTOR).toDouble()
    }

    fun calculateGreenPoints(co2SavedKg: Double): Int {
        return (co2SavedKg * 10).toInt()
    }
}

object SecurityGuard {
    private const val ALLOWED_DOMAIN = "@siswa.um.edu.my"

    fun isValidUmEmail(email: String): Boolean {
        val valid = email.trim().lowercase().endsWith(ALLOWED_DOMAIN)
        if (!valid) {
            android.util.Log.w("NFR2_SECURITY", "ACCESS DENIED: Non-UM email rejected ($email)")
        } else {
            android.util.Log.i("NFR2_SECURITY", "ACCESS GRANTED: Verified UM email ($email)")
        }
        return valid
    }

    fun canModifyListing(currentUserMatric: String, itemOwnerMatric: String): Boolean {
        val authorized = currentUserMatric == itemOwnerMatric
        if (!authorized) {
            android.util.Log.w(
                "NFR2_SECURITY",
                "PERMISSION_DENIED: User $currentUserMatric attempted unauthorized edit on $itemOwnerMatric's listing"
            )
        }
        return authorized
    }
}

/** Converts a Firestore "items" document into the RentalItem the Compose UI already uses. */
fun DocumentSnapshot.toRentalItem(): RentalItem? {
    val title = getString("title") ?: return null
    return RentalItem(
        id = id,
        title = title,
        category = getString("category").orEmpty(),
        ratePerDay = getLong("ratePerDay")?.toInt() ?: 0,
        deposit = getLong("deposit")?.toInt() ?: 0,
        faculty = getString("faculty").orEmpty(),
        owner = OwnerInfo(
            name = getString("ownerName").orEmpty(),
            matric = getString("ownerMatric").orEmpty(),
            rating = getDouble("ownerRating") ?: 5.0,
            reviews = getLong("ownerReviews")?.toInt() ?: 0
        ),
        image = getString("imageUrl").orEmpty(),
        available = getString("status") == "available",
        pickupSpots = (get("pickupSpots") as? List<*>)
            ?.filterIsInstance<String>()
            ?.ifEmpty { null } ?: listOf("FSKTM Foyer"),
        ownerId = getString("ownerId").orEmpty(),
        bookedDates = (get("bookedDates") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        college = getString("college").orEmpty(),
        listingType = getString("listingType") ?: "rent",
        description = getString("description").orEmpty(),
        photoIds = (get("photoIds") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
    )
}

/** Converts a Firestore "reviews" document into the PeerReview Jason's ReviewCard displays. */
fun DocumentSnapshot.toPeerReview(): PeerReview? {
    val bookingId = getString("bookingId") ?: return null
    val created = getTimestamp("createdAt")?.toDate()
    return PeerReview(
        id = id,
        bookingId = bookingId,
        targetName = getString("targetName").orEmpty(),
        reviewerName = getString("reviewerName").orEmpty(),
        rating = getLong("rating")?.toInt() ?: 0,
        comment = getString("comment").orEmpty(),
        date = if (created != null)
            java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.ENGLISH).format(created)
        else "Just now"
    )
}

/** Converts a Firestore "bookings" document into a BookingRecord. */
fun DocumentSnapshot.toBookingRecord(): BookingRecord? {
    val itemId = getString("itemId") ?: return null
    return BookingRecord(
        id = id,
        itemId = itemId,
        itemTitle = getString("itemTitle").orEmpty(),
        itemCategory = getString("itemCategory").orEmpty(),
        itemImage = getString("itemImage").orEmpty(),
        ownerId = getString("ownerId").orEmpty(),
        ownerName = getString("ownerName").orEmpty(),
        renterId = getString("renterId").orEmpty(),
        renterName = getString("renterName").orEmpty(),
        dates = (get("dates") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        startDate = getString("startDate").orEmpty(),
        endDate = getString("endDate").orEmpty(),
        days = getLong("days")?.toInt() ?: 1,
        totalCost = getLong("totalCost")?.toInt() ?: 0,
        deposit = getLong("deposit")?.toInt() ?: 0,
        pickupSpot = getString("pickupSpot").orEmpty(),
        status = getString("status").orEmpty(),
        co2SavedKg = getDouble("co2SavedKg") ?: 0.0,
        greenPoints = getLong("greenPoints")?.toInt() ?: 0,
        // A brand-new write has no server time yet -> treat it as newest
        updatedAtMillis = getTimestamp("updatedAt")?.toDate()?.time ?: Long.MAX_VALUE,
        handoverPhotos = (get("handoverPhotos") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        returnPhotos = (get("returnPhotos") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
        disputeStatus = getString("disputeStatus").orEmpty()
    )
}

/**
 * One-time pilot seeding: copies the 6 demo listings into Firestore.
 * Fixed IDs ("demo-1" ... "demo-6") mean pressing it twice won't create duplicates.
 */
object DemoSeeder {
    fun seed(): Task<Void> {
        val db = FirebaseFirestore.getInstance()
        val batch = db.batch()
        MockData.initialItems.forEach { item ->
            val ref = db.collection(ItemRepository.ITEMS).document("demo-${item.id}")
            batch.set(ref, mapOf(
                "title" to item.title,
                "category" to item.category,
                "description" to "",
                "listingType" to "rent",
                "ratePerDay" to item.ratePerDay,
                "deposit" to item.deposit,
                "ownerId" to "demo-${item.owner.matric}",
                "ownerName" to item.owner.name,
                "ownerMatric" to item.owner.matric,
                "faculty" to item.faculty,
                "pickupSpots" to item.pickupSpots,
                "imageUrl" to item.image,
                "status" to "available",
                "bookedDates" to emptyList<String>(),
                "ownerRating" to item.owner.rating,
                "ownerReviews" to item.owner.reviews,
                "createdAt" to FieldValue.serverTimestamp()
            ))
        }
        return batch.commit() // all 6 written together, or none
    }
}