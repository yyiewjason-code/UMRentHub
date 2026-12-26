package com.example.umrenthub

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.system.measureTimeMillis
import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import com.google.firebase.auth.FirebaseAuth
import android.net.Uri
import androidx.compose.foundation.verticalScroll
import java.time.LocalDate
import java.time.format.DateTimeFormatter

val Indigo600 = Color(0xFF4F46E5)
val Indigo700 = Color(0xFF4338CA)
val Indigo900 = Color(0xFF312E81)
val Indigo50 = Color(0xFFEEF2FF)
val Emerald500 = Color(0xFF10B981)
val Emerald700 = Color(0xFF047857)
val Emerald50 = Color(0xFFECFDF5)
val Slate50 = Color(0xFFF8FAFC)
val Slate100 = Color(0xFFF1F5F9)
val Slate200 = Color(0xFFE2E8F0)
val Slate500 = Color(0xFF64748B)
val Slate800 = Color(0xFF1E293B)
val Slate900 = Color(0xFF0F172A)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // FR1.3: block the marketplace for anyone who isn't signed in
        if (FirebaseAuth.getInstance().currentUser == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Indigo600,
                    background = Slate50,
                    surface = Color.White
                )
            ) {
                UMRentHubApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UMRentHubApp() {
    // Real signed-in user from Firestore (falls back to mock data until it loads)
    var currentUser by remember { mutableStateOf(MockData.currentUser) }
    var hiddenItemIds by remember { mutableStateOf(setOf<String>()) }   // hidden right after I report them
    var itemToReport by remember { mutableStateOf<RentalItem?>(null) }
    var bookingToReview by remember { mutableStateOf<BookingRecord?>(null) }
    var checklist by remember { mutableStateOf<Pair<BookingRecord, String>?>(null) }  // FR3.3: booking + "handover"/"return"
    var reviews by remember { mutableStateOf(listOf<PeerReview>()) }          // reviews about me (FR4.1)
    var reviewedBookingIds by remember { mutableStateOf(setOf<String>()) }   // bookings I already reviewed
    var selectedCollege by remember { mutableStateOf("All Colleges") }
    var selectedListingMode by remember { mutableStateOf("All") }


    DisposableEffect(Unit) {
        val fbUser = FirebaseAuth.getInstance().currentUser
        val registration = fbUser?.let { user ->
            UserRepository().listenToProfile(user.uid) { doc, _ ->
                if (doc != null && doc.exists()) {
                    val email = user.email.orEmpty()
                    val name = doc.getString("name").orEmpty().ifBlank { email.substringBefore("@") }
                    val faculty = doc.getString("faculty").orEmpty()
                    currentUser = UserProfile(
                        name = name,
                        matric = doc.getString("matric").orEmpty(),
                        faculty = faculty,
                        department = faculty,
                        email = email,
                        avatar = "https://ui-avatars.com/api/?background=4F46E5&color=fff&name=" + Uri.encode(name),
                        college = doc.getString("college").orEmpty()
                    )
                }
            }
        }
        onDispose { registration?.remove() } // stop listening when the screen closes
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    // Navigation & Data States
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Browse, 1 = Requests, 2 = Bookings
    var items by remember { mutableStateOf(listOf<RentalItem>()) }
    var feedLoaded by remember { mutableStateOf(false) }
    var requests by remember { mutableStateOf(MockData.initialRequests) }
    var myRentals by remember { mutableStateOf(listOf<BookingRecord>()) }      // I am the renter
    var ownerRequests by remember { mutableStateOf(listOf<BookingRecord>()) }  // requests for my items
    var campusCo2 by remember { mutableStateOf(0.0) }

    // M3: live bookings from Firestore (both roles) + M5 campus total
    DisposableEffect(Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        val repo = BookingRepository()
        val regs = if (uid == null) emptyList() else listOf(
            repo.listenAsRenter(uid) { snap, error ->
                if (error != null) { Log.e("FIRESTORE", "renter bookings failed", error); return@listenAsRenter }
                myRentals = snap?.documents?.mapNotNull { it.toBookingRecord() }
                    ?.sortedByDescending { it.updatedAtMillis } ?: emptyList()
            },
            repo.listenAsOwner(uid) { snap, error ->
                if (error != null) { Log.e("FIRESTORE", "owner bookings failed", error); return@listenAsOwner }
                ownerRequests = snap?.documents?.mapNotNull { it.toBookingRecord() }
                    ?.sortedByDescending { it.updatedAtMillis } ?: emptyList()
            },
            repo.listenToCampusStats { doc, _ ->
                campusCo2 = doc?.getDouble("totalCo2Kg") ?: 0.0
            }
        )
        onDispose { regs.forEach { it.remove() } }
    }

    // Filter States
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var filterFacultyOnly by remember { mutableStateOf(false) }

    // Modal & Menu States
    var selectedItemForBooking by remember { mutableStateOf<RentalItem?>(null) }
    var isLendModalOpen by remember { mutableStateOf(false) }
    var isRequestModalOpen by remember { mutableStateOf(false) }
    var showBookingSuccessDialog by remember { mutableStateOf(false) }
    var isProfileMenuOpen by remember { mutableStateOf(false) }

    // M3 + NFR1: live marketplace feed from Firestore, with a real load-time measurement
    DisposableEffect(Unit) {
        val startTime = System.currentTimeMillis()
        var firstLoad = true
        val registration = ItemRepository().listenToItems { snapshot, error ->
            if (error != null) {
                Log.e("FIRESTORE", "Failed to load items", error)
                return@listenToItems
            }
            items = snapshot?.documents?.mapNotNull { it.toRentalItem() } ?: emptyList()
            feedLoaded = true
            if (firstLoad) {
                firstLoad = false
                val elapsed = System.currentTimeMillis() - startTime
                Log.d(
                    "NFR1_PERF",
                    "Marketplace feed loaded from Firestore (${items.size} items) in ${elapsed}ms " +
                            "(fromCache=${snapshot?.metadata?.isFromCache})"
                )
            }
        }
        onDispose { registration.remove() } // stop listening when the screen closes
    }

    // M4 FR4.1: live reviews about me + which bookings I have already reviewed
    DisposableEffect(Unit) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        val repo = ReviewRepository()
        val regs = if (uid == null) emptyList() else listOf(
            repo.listenReviewsAbout(uid) { snap, error ->
                if (error != null) { Log.e("FIRESTORE", "reviews about me failed", error); return@listenReviewsAbout }
                reviews = snap?.documents?.mapNotNull { it.toPeerReview() } ?: emptyList()
            },
            repo.listenReviewsBy(uid) { snap, error ->
                if (error != null) { Log.e("FIRESTORE", "my reviews failed", error); return@listenReviewsBy }
                reviewedBookingIds = snap?.documents?.mapNotNull { it.getString("bookingId") }?.toSet() ?: emptySet()
            }
        )
        onDispose { regs.forEach { it.remove() } }
    }

    // Filtered List with NFR1 Latency Measurement
    val filteredItems = remember(
        items, searchQuery, selectedCategory, filterFacultyOnly,
        selectedCollege, selectedListingMode, hiddenItemIds, currentUser
    ) {
        var result: List<RentalItem> = emptyList()
        val filterTime = measureTimeMillis {
            result = items.filter { item ->
                val matchesSearch = item.title.contains(searchQuery, ignoreCase = true) ||
                        item.category.contains(searchQuery, ignoreCase = true)
                val matchesCategory = selectedCategory == "All" || item.category == selectedCategory
                val matchesFaculty = !filterFacultyOnly || item.faculty == currentUser.department
                // FR3.1: residential college = owner's college OR a pickup spot at that college ("KK12 Dataran")
                val matchesCollege = selectedCollege == "All Colleges" ||
                        item.college == selectedCollege ||
                        item.pickupSpots.any { it.substringBefore(" ") == selectedCollege }
                // FR3.1: rent or buy
                val matchesMode = when (selectedListingMode) {
                    "Rent" -> item.listingType == "rent"
                    "Buy" -> item.listingType == "sell"
                    else -> true
                }
                item.available && item.id !in hiddenItemIds &&
                        matchesSearch && matchesCategory && matchesFaculty && matchesCollege && matchesMode
            }
        }
        Log.d("NFR1_PERF", "Search/Filter completed in ${filterTime}ms (Results: ${result.size})")
        result
    }

    // M5 FR5.1/5.2: personal impact = sum of MY rentals that were actually returned
    val myReturned = myRentals.filter { it.status == BookingRepository.STATUS_RETURNED }
    val totalPersonalCo2 = myReturned.sumOf { it.co2SavedKg }
    val totalGreenPoints = myReturned.sumOf { it.greenPoints }

    // Runs the owner/renter buttons on a booking card
    fun handleBookingAction(booking: BookingRecord, action: String) {
        val repo = BookingRepository()
        fun fail(e: Exception) {
            Log.w("BOOKING", "Action $action failed on ${booking.id}", e)
            coroutineScope.launch { snackbarHostState.showSnackbar("Failed: ${e.message}") }
        }
        fun done(message: String) {
            coroutineScope.launch { snackbarHostState.showSnackbar(message) }
        }
        when (action) {
            "accept" -> repo.accept(booking.id)
                .addOnSuccessListener { done("Request accepted") }.addOnFailureListener(::fail)
            "reject" -> repo.reject(booking.id, booking.itemId, booking.dates)
                .addOnSuccessListener { done("Request rejected, dates released") }.addOnFailureListener(::fail)
            "handover" -> checklist = booking to "handover"   // FR3.3: checklist + photos first
            "cancel" -> repo.cancel(booking.id, booking.itemId, booking.dates)
                .addOnSuccessListener { done("Request cancelled") }.addOnFailureListener(::fail)
            "return" -> checklist = booking to "return"       // FR3.3: checklist + photos first
            "review" -> bookingToReview = booking   // opens Jason's LeaveReviewDialog
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Slate50,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Indigo600),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Layers,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "UM RentHub",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 17.sp,
                                    color = Slate900
                                )
                                Spacer(Modifier.width(6.dp))
                                Surface(
                                    color = Indigo50,
                                    shape = CircleShape
                                ) {
                                    Text(
                                        "VERIFIED",
                                        color = Indigo600,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                "Campus Peer-to-Peer Rental",
                                fontSize = 11.sp,
                                color = Slate500
                            )
                        }
                    }
                },
                actions = {
                    Button(
                        onClick = { isLendModalOpen = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Indigo600),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Lend", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(8.dp))
                    Box {
                        AsyncImage(
                            model = currentUser.avatar,
                            contentDescription = currentUser.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, Emerald500, CircleShape)
                                .clickable { isProfileMenuOpen = true }
                        )

                        DropdownMenu(
                            expanded = isProfileMenuOpen,
                            onDismissRequest = { isProfileMenuOpen = false },
                            shape = RoundedCornerShape(20.dp),
                            containerColor = Color.White,
                            modifier = Modifier.width(270.dp)
                        ) {
                            Surface(
                                color = Slate50,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    AsyncImage(
                                        model = currentUser.avatar,
                                        contentDescription = currentUser.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(CircleShape)
                                            .border(2.dp, Indigo600, CircleShape)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = currentUser.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = Slate900
                                    )
                                    Text(
                                        text = currentUser.email,
                                        fontSize = 12.sp,
                                        color = Slate500
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Surface(
                                        color = Emerald50,
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = "${currentUser.matric} • ${currentUser.department}",
                                            color = Emerald700,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(4.dp))

                            DropdownMenuItem(
                                text = { Text("My Listed Items", fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    isProfileMenuOpen = false
                                    activeTab = 0
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Showing items listed by ${currentUser.name}")
                                    }
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("Profile & Campus Settings", fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.ManageAccounts, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    isProfileMenuOpen = false
                                    // FR1.2: open the Java profile screen
                                    context.startActivity(Intent(context, ProfileActivity::class.java))
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("Siswa Sync is on", fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Sync, contentDescription = null, tint = Emerald500, modifier = Modifier.size(18.dp))
                                },
                                onClick = { isProfileMenuOpen = false }
                            )

                            // Pilot seeding: copies the 6 demo listings into Firestore (one-time, dev only)
                            DropdownMenuItem(
                                text = { Text("Seed demo listings (dev)", fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    isProfileMenuOpen = false
                                    DemoSeeder.seed()
                                        .addOnSuccessListener {
                                            coroutineScope.launch { snackbarHostState.showSnackbar("6 demo listings added to Firestore") }
                                        }
                                        .addOnFailureListener { e ->
                                            coroutineScope.launch { snackbarHostState.showSnackbar("Seeding failed: ${e.message}") }
                                        }
                                }
                            )

                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = Slate200)

                            DropdownMenuItem(
                                text = { Text("Test Non-UM Email Block (NFR2)", fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Security, contentDescription = null, tint = Indigo600, modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    isProfileMenuOpen = false
                                    val allowed = SecurityGuard.isValidUmEmail("student@gmail.com")
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (!allowed) "NFR2 Blocked: student@gmail.com rejected" else "Allowed"
                                        )
                                    }
                                }
                            )

                            DropdownMenuItem(
                                text = { Text("Sign Out", fontSize = 13.sp, color = Color(0xFFDC2626)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Logout, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                                },
                                onClick = {
                                    isProfileMenuOpen = false
                                    // FR1.3: real sign-out, clear back stack so Back can't return here
                                    FirebaseAuth.getInstance().signOut()
                                    val intent = Intent(context, LoginActivity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                                    context.startActivity(intent)
                                }
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 8.dp) {
                NavigationBarItem(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    icon = { Icon(Icons.Outlined.Storefront, contentDescription = "Marketplace") },
                    label = { Text("Marketplace (${items.size})", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    icon = {
                        BadgedBox(badge = {
                            Badge(containerColor = Color(0xFFEF4444)) {
                                Text("${requests.size}", color = Color.White)
                            }
                        }) {
                            Icon(Icons.Outlined.Campaign, contentDescription = "Requests")
                        }
                    },
                    label = { Text("Wanted", fontSize = 11.sp) }
                )
                NavigationBarItem(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    icon = { Icon(Icons.Outlined.Schedule, contentDescription = "Bookings") },
                    label = { Text("Bookings (${myRentals.size + ownerRequests.size})", fontSize = 11.sp) }
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 16.dp)
        ) {
            item {
                HeroBanner(
                    onLendClick = { isLendModalOpen = true },
                    onShoutoutClick = { isRequestModalOpen = true }
                )
            }

            when (activeTab) {
                // TAB 0: MARKETPLACE FEED
                0 -> {
                    item {
                        SearchAndFilterSection(
                            searchQuery = searchQuery,
                            onSearchChange = { searchQuery = it },
                            filterFacultyOnly = filterFacultyOnly,
                            onFacultyFilterChange = { filterFacultyOnly = it },
                            selectedCategory = selectedCategory,
                            onCategorySelect = { selectedCategory = it }
                        )
                    }

                    // FR3.1: Jason's college + rent/buy filters
                    item {
                        CollegeAndTypeFilterRow(
                            selectedCollege = selectedCollege,
                            onCollegeSelect = { selectedCollege = it },
                            selectedListingMode = selectedListingMode,
                            onListingModeSelect = { selectedListingMode = it }
                        )
                    }

                    if (filteredItems.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = if (!feedLoaded) "Loading listings..." else "No items match your search.",
                                subtitle = "Post a shoutout on the Wanted tab to ask peers!"
                            )
                        }
                    } else {
                        items(filteredItems, key = { it.id }) { rentalItem ->
                            MarketplaceItemCard(
                                item = rentalItem,
                                onRentClick = { selectedItemForBooking = rentalItem },
                                // FR4.3: no flag on my own listings
                                onReportClick = if (rentalItem.ownerId == FirebaseAuth.getInstance().currentUser?.uid) null
                                else { { itemToReport = rentalItem } },
                                onDeleteClick = {
                                    // NFR2: Firestore rules decide. Non-owners get PERMISSION_DENIED from the server.
                                    ItemRepository().deleteItem(rentalItem.id)
                                        .addOnSuccessListener {
                                            coroutineScope.launch { snackbarHostState.showSnackbar("Listing removed") }
                                        }
                                        .addOnFailureListener { e ->
                                            Log.w(
                                                "NFR2_SECURITY",
                                                "PERMISSION_DENIED: delete blocked on item ${rentalItem.id} (owner ${rentalItem.ownerId})",
                                                e
                                            )
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("Access denied: you can only delete your own listings")
                                            }
                                        }
                                }
                            )
                        }
                    }
                }

                // TAB 1: CAMPUS REQUEST FEED
                1 -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            shape = RoundedCornerShape(16.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Slate200)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Urgent Borrow Requests",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = Slate900
                                    )
                                    Text(
                                        "Broadcast what you need to UM peers.",
                                        fontSize = 12.sp,
                                        color = Slate500
                                    )
                                }
                                Button(
                                    onClick = { isRequestModalOpen = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
                                ) {
                                    Text("+ Post", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    items(requests, key = { it.id }) { req ->
                        val isMyFaculty = req.faculty == currentUser.department
                        RequestCard(
                            request = req,
                            isSameFaculty = isMyFaculty,
                            onOfferClick = {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        "Siswa Webmail relay opened for ${req.requester}!"
                                    )
                                }
                            }
                        )
                    }
                }

                // TAB 2: MY BOOKINGS & CLIMATE IMPACT
                2 -> {
                    item {
                        ClimateImpactBanner(
                            personalCo2Kg = totalPersonalCo2,
                            campusCo2Kg = campusCo2,
                            greenPoints = totalGreenPoints
                        )
                    }

                    // FR5.3: Jason's climate education cards + leaderboard
                    item { ClimateEducationSection() }

                    item {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Text(
                                "Your Active & Past Bookings",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = Slate900
                            )
                            Text(
                                "Track campus handoffs, refundable deposits & avoided CO2e.",
                                fontSize = 12.sp,
                                color = Slate500
                            )
                        }
                    }

                    // Section 1: people asking to rent MY items (owner actions)
                    if (ownerRequests.isNotEmpty()) {
                        item {
                            Text("Requests for my items", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Slate800)
                        }
                        items(ownerRequests, key = { "owner-" + it.id }) { booking ->
                            BookingCard(
                                booking = booking,
                                isOwnerView = true,
                                canReview = booking.id !in reviewedBookingIds,
                                onAction = { action -> handleBookingAction(booking, action) }
                            )
                        }
                    }

                    // Section 2: things I am renting (renter actions)
                    item {
                        Text("My rentals", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Slate800)
                    }
                    if (myRentals.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No rentals yet.",
                                subtitle = "Browse the marketplace and rent an item to see it here."
                            )
                        }
                    } else {
                        items(myRentals, key = { "renter-" + it.id }) { booking ->
                            BookingCard(
                                booking = booking,
                                isOwnerView = false,
                                canReview = booking.id !in reviewedBookingIds,
                                onAction = { action -> handleBookingAction(booking, action) }
                            )
                        }
                    }

                    // FR4.1: reviews other students wrote about me (Jason's ReviewCard)
                    item {
                        val avg = if (reviews.isEmpty()) null else reviews.map { it.rating }.average()
                        Text(
                            if (avg == null) "Reviews about me"
                            else "Reviews about me (${String.format(Locale.US, "%.1f", avg)} ★, ${reviews.size})",
                            fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Slate800
                        )
                    }
                    if (reviews.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No reviews yet.",
                                subtitle = "After a rental is returned, both sides can rate each other."
                            )
                        }
                    } else {
                        items(reviews, key = { "review-" + it.id }) { review -> ReviewCard(review) }
                    }
                }
            }
        }
    }

    // DIALOG 1: CONFIRM RENTAL REQUEST
    selectedItemForBooking?.let { item ->
        BookingDialog(
            item = item,
            onDismiss = { selectedItemForBooking = null },
            onConfirm = { startDate, days, pickup ->
                // FR3.2: transactional booking in Firestore (rejects overlapping dates)
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    BookingRepository().requestBooking(item.id, uid, currentUser.name, startDate, days, pickup)
                        .addOnSuccessListener {
                            selectedItemForBooking = null
                            showBookingSuccessDialog = true
                        }
                        .addOnFailureListener { e ->
                            Log.w("BOOKING", "Booking rejected for ${item.id}", e)
                            coroutineScope.launch { snackbarHostState.showSnackbar(e.message ?: "Booking failed") }
                        }
                }
            }
        )
    }

    // DIALOG 2: LEND AN ITEM
    if (isLendModalOpen) {
        LendItemDialog(
            onDismiss = { isLendModalOpen = false },
            onPublish = { title, category, rate, deposit, pickup, listingType ->
                // M3: publish the listing to Firestore; the live feed shows it automatically
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    ItemRepository().addItem(
                        uid,
                        currentUser.name,
                        currentUser.matric,
                        currentUser.department,
                        currentUser.college,
                        listingType,
                        title,
                        category,
                        rate,
                        deposit,
                        listOf(pickup.ifBlank { "FSKTM Foyer" }),
                        "https://images.unsplash.com/photo-1526170375885-4d8ecf77b99f?auto=format&fit=crop&w=600&q=80"
                    ).addOnSuccessListener {
                        coroutineScope.launch { snackbarHostState.showSnackbar("Listing published") }
                    }.addOnFailureListener { e ->
                        coroutineScope.launch { snackbarHostState.showSnackbar("Could not publish: ${e.message}") }
                    }
                }
                isLendModalOpen = false
                activeTab = 0
            }
        )
    }

    // DIALOG 3: POST SHOUTOUT REQUEST
    if (isRequestModalOpen) {
        PostRequestDialog(
            onDismiss = { isRequestModalOpen = false },
            onBroadcast = { title, timeframe, bounty ->
                val newReq = BorrowRequest(
                    id = System.currentTimeMillis(),
                    title = title,
                    faculty = currentUser.department,
                    requester = currentUser.name,
                    timeframe = timeframe.ifBlank { "As soon as possible" },
                    bounty = if (bounty.isNotBlank()) "RM $bounty" else "Negotiable",
                    postedAgo = "Just now"
                )
                requests = listOf(newReq) + requests
                isRequestModalOpen = false
                activeTab = 1
            }
        )
    }

    // DIALOG 5: REPORT LISTING (FR4.3, Jason's dialog)
    itemToReport?.let { item ->
        ReportListingDialog(
            itemTitle = item.title,
            onDismiss = { itemToReport = null },
            onConfirmReport = { reason, details ->
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    hiddenItemIds = hiddenItemIds + item.id   // hide immediately on my screen
                    ReportRepository().reportAndHide(item.id, item.title, item.ownerId, uid, reason, details)
                        .addOnSuccessListener {
                            coroutineScope.launch { snackbarHostState.showSnackbar("Reported. Listing hidden pending review.") }
                        }
                        .addOnFailureListener { e ->
                            Log.w("REPORT", "Report failed for ${item.id}", e)
                            coroutineScope.launch { snackbarHostState.showSnackbar("Report failed: ${e.message}") }
                        }
                }
                itemToReport = null
            }
        )
    }

    // DIALOG 6: LEAVE A REVIEW (FR4.1, Jason's dialog)
    bookingToReview?.let { booking ->
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        val iAmOwner = booking.ownerId == uid
        val targetName = if (iAmOwner) booking.renterName else booking.ownerName
        val targetId = if (iAmOwner) booking.renterId else booking.ownerId
        LeaveReviewDialog(
            targetName = targetName,
            onDismiss = { bookingToReview = null },
            onSubmit = { rating, comment ->
                if (uid != null) {
                    ReviewRepository().addReview(
                        booking.id, booking.itemTitle,
                        uid, currentUser.name,
                        targetId, targetName,
                        rating, comment
                    ).addOnSuccessListener {
                        coroutineScope.launch { snackbarHostState.showSnackbar("Thanks! Review posted for $targetName") }
                    }.addOnFailureListener { e ->
                        Log.w("REVIEW", "Review failed for ${booking.id}", e)
                        coroutineScope.launch { snackbarHostState.showSnackbar("Review failed: ${e.message}") }
                    }
                }
                bookingToReview = null
            }
        )
    }

    // DIALOG 7: HANDOVER / RETURN CHECKLIST WITH PHOTOS (FR3.3)
    checklist?.let { (booking, mode) ->
        HandoverChecklistDialog(
            mode = mode,
            itemTitle = booking.itemTitle,
            onDismiss = { checklist = null },
            onConfirm = { photos ->
                checklist = null
                val uid = FirebaseAuth.getInstance().currentUser?.uid
                if (uid != null) {
                    val encoded = photos.map { PhotoUtils.toBase64(it) }   // compress for Firestore
                    val repo = BookingRepository()
                    coroutineScope.launch { snackbarHostState.showSnackbar("Uploading ${photos.size} photo(s)...") }
                    if (mode == "handover") {
                        repo.markHandedOver(booking.id, uid, encoded)
                            .addOnSuccessListener {
                                coroutineScope.launch { snackbarHostState.showSnackbar("Handed over with ${photos.size} condition photo(s)") }
                            }
                            .addOnFailureListener { e ->
                                Log.w("BOOKING", "Handover failed for ${booking.id}", e)
                                coroutineScope.launch { snackbarHostState.showSnackbar("Handover failed: ${e.message}") }
                            }
                    } else {
                        repo.confirmReturn(booking.id, uid, encoded)
                            .addOnSuccessListener { co2 ->
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Returned! ${String.format(Locale.US, "%.2f", co2)} kg CO2e avoided")
                                }
                            }
                            .addOnFailureListener { e ->
                                Log.w("BOOKING", "Return failed for ${booking.id}", e)
                                coroutineScope.launch { snackbarHostState.showSnackbar("Return failed: ${e.message}") }
                            }
                    }
                }
            }
        )
    }

    // DIALOG 4: BOOKING SUCCESS
    if (showBookingSuccessDialog) {
        AlertDialog(
            onDismissRequest = { showBookingSuccessDialog = false },
            icon = {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = Emerald500,
                    modifier = Modifier.size(44.dp)
                )
            },
            title = { Text("Request Sent to Lender!", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Your dates are reserved. The owner will see your request in their Bookings tab and can accept or reject it.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBookingSuccessDialog = false
                        activeTab = 2
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
                ) {
                    Text("View My Bookings")
                }
            }
        )
    }
}

@Composable
fun HeroBanner(onLendClick: () -> Unit, onShoutoutClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(Indigo700, Color(0xFF1E40AF), Indigo900)
                )
            )
            .padding(20.dp)
    ) {
        Column {
            Surface(
                color = Color.White.copy(alpha = 0.15f),
                shape = CircleShape
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Exclusive to UM Students & Staff",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "Borrow gear for assignments, vivas & events without buying new.",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 24.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Rent blazers, calculators & cameras directly from peers in your faculty. Zero shipping.",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 12.sp
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onLendClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Indigo900
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("+ Lend Unused Stuff", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onShoutoutClick,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("Post Shoutout", color = Color.White, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun ClimateImpactBanner(personalCo2Kg: Double, campusCo2Kg: Double, greenPoints: Int) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Emerald50),
        border = androidx.compose.foundation.BorderStroke(1.dp, Emerald500.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "🌱 SDG 13.3 CLIMATE IMPACT DASHBOARD",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Emerald700
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Your Avoided CO2e", fontSize = 11.sp, color = Slate500)
                    Text(
                        "${String.format("%.2f", personalCo2Kg)} kg",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Emerald700
                    )
                }
                Column {
                    Text("Green Points", fontSize = 11.sp, color = Slate500)
                    Text(
                        "$greenPoints pts",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Indigo600
                    )
                }
                Column {
                    Text("UM Campus Total", fontSize = 11.sp, color = Slate500)
                    Text(
                        "${String.format("%.1f", campusCo2Kg)} kg",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Slate900
                    )
                }
            }
        }
    }
}

@Composable
fun SearchAndFilterSection(
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    filterFacultyOnly: Boolean,
    onFacultyFilterChange: (Boolean) -> Unit,
    selectedCategory: String,
    onCategorySelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Search blazers, FX-570, adapters...", fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White, RoundedCornerShape(14.dp))
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .border(1.dp, Slate200, RoundedCornerShape(12.dp))
                .clickable { onFacultyFilterChange(!filterFacultyOnly) }
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Checkbox(
                checked = filterFacultyOnly,
                onCheckedChange = onFacultyFilterChange
            )
            Text(
                "Show only my Faculty (FSKTM)",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Slate800
            )
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MockData.categories.forEach { category ->
                val isSelected = selectedCategory == category
                FilterChip(
                    selected = isSelected,
                    onClick = { onCategorySelect(category) },
                    label = { Text(category, fontSize = 12.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Indigo600,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }
    }
}

@Composable
fun MarketplaceItemCard(
    item: RentalItem,
    onRentClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onReportClick: (() -> Unit)? = null
) {
    val estimatedCo2 = CarbonCalculator.calculateAvoidedCo2(item.category)
    val forSale = item.listingType == "sell"
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, Slate200)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .background(Slate100)
            ) {
                AsyncImage(
                    model = item.image,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    color = Slate900.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                ) {
                    Text(
                        "Deposit: RM ${item.deposit}",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                if (item.available) {
                    Surface(
                        color = Emerald500,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                    ) {
                        Text(
                            "Saves ~${estimatedCo2}kg CO2e",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    item.category.uppercase(),
                    color = Indigo600,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    item.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = Slate900,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Business,
                        contentDescription = null,
                        tint = Slate500,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("${item.faculty} • ${item.owner.name}", fontSize = 12.sp, color = Slate500)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = Slate100)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "RM ${item.ratePerDay}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            color = Indigo600
                        )
                        Text(if (forSale) " (for sale)" else " /day", fontSize = 12.sp, color = Slate500)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onReportClick != null) {
                            IconButton(onClick = onReportClick) {
                                Icon(
                                    Icons.Outlined.Flag,
                                    contentDescription = "Report listing",
                                    tint = Slate500,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        IconButton(onClick = onDeleteClick) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = "Delete listing",
                                tint = Slate500,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Button(
                            onClick = onRentClick,
                            colors = ButtonDefaults.buttonColors(containerColor = Indigo600),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Text(if (forSale) "Request" else "Rent Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RequestCard(
    request: BorrowRequest,
    isSameFaculty: Boolean,
    onOfferClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSameFaculty) Indigo50.copy(alpha = 0.4f) else Color.White
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isSameFaculty) Indigo600.copy(alpha = 0.3f) else Slate200
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(request.requester, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Slate900)
                Text(" • ${request.postedAgo}", fontSize = 11.sp, color = Slate500)
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = if (isSameFaculty) Indigo50 else Slate100,
                    shape = CircleShape
                ) {
                    Text(
                        if (isSameFaculty) "Same Faculty (${request.faculty})" else request.faculty,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSameFaculty) Indigo700 else Slate500,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(request.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Slate800)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("🕒 ${request.timeframe}", fontSize = 12.sp, color = Slate500)
                Text(
                    "💵 ${request.bounty}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Emerald700
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onOfferClick,
                colors = ButtonDefaults.buttonColors(containerColor = Slate900),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("I Can Lend This", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun BookingCard(
    booking: BookingRecord,
    isOwnerView: Boolean,
    canReview: Boolean = false,
    onAction: (String) -> Unit
) {
    val (statusLabel, statusBg, statusFg) = when (booking.status) {
        BookingRepository.STATUS_REQUESTED -> Triple("Requested", Color(0xFFFFFBEB), Color(0xFFB45309))
        BookingRepository.STATUS_ACCEPTED -> Triple("Accepted", Indigo50, Indigo700)
        BookingRepository.STATUS_HANDED_OVER -> Triple("With renter", Indigo50, Indigo700)
        BookingRepository.STATUS_RETURNED -> Triple("Returned", Emerald50, Emerald700)
        BookingRepository.STATUS_REJECTED -> Triple("Rejected", Slate100, Slate500)
        BookingRepository.STATUS_CANCELLED -> Triple("Cancelled", Slate100, Slate500)
        else -> Triple(booking.status, Slate100, Slate500)
    }
    val estimatedCo2 = CarbonCalculator.calculateAvoidedCo2(booking.itemCategory)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, Slate200)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = booking.itemImage,
                    contentDescription = booking.itemTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Slate100)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        booking.itemTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Slate900,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        if (isOwnerView) "Renter: ${booking.renterName}" else "Owner: ${booking.ownerName}",
                        fontSize = 12.sp,
                        color = Slate500
                    )
                    Text(
                        "📅 ${booking.startDate} → ${booking.endDate} (${booking.days} day(s)) • 📍 ${booking.pickupSpot}",
                        fontSize = 12.sp,
                        color = Slate500
                    )
                    Text(
                        "Rental: RM ${booking.totalCost} (+ RM ${booking.deposit} deposit)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Indigo600
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(color = statusBg, shape = CircleShape) {
                    Text(
                        statusLabel,
                        color = statusFg,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(color = Emerald50, shape = CircleShape) {
                    Text(
                        if (booking.status == BookingRepository.STATUS_RETURNED)
                            "🌱 ${booking.co2SavedKg}kg CO2e saved • +${booking.greenPoints} pts"
                        else
                            "🌱 ~${estimatedCo2}kg CO2e on return",
                        color = Emerald700,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // FR3.3: condition photos taken at handover and return
            if (booking.handoverPhotos.isNotEmpty() || booking.returnPhotos.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    BookingPhotosRow("Handover photos", booking.handoverPhotos)
                    BookingPhotosRow("Return photos", booking.returnPhotos)
                }
            }

            // Buttons depend on who is looking and what stage the booking is at
            val actions: List<Pair<String, String>> = when {
                isOwnerView && booking.status == BookingRepository.STATUS_REQUESTED ->
                    listOf("accept" to "Accept", "reject" to "Reject")
                isOwnerView && booking.status == BookingRepository.STATUS_ACCEPTED ->
                    listOf("handover" to "Mark handed over")
                isOwnerView && booking.status == BookingRepository.STATUS_HANDED_OVER ->
                    listOf("return" to "Confirm return")
                !isOwnerView && booking.status == BookingRepository.STATUS_REQUESTED ->
                    listOf("cancel" to "Cancel request")
                booking.status == BookingRepository.STATUS_RETURNED && canReview ->   // FR4.1, both sides
                    listOf("review" to "Leave review")
                else -> emptyList()
            }
            if (actions.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    actions.forEach { (action, label) ->
                        val secondary = action == "reject" || action == "cancel"
                        if (secondary) {
                            OutlinedButton(onClick = { onAction(action) }) {
                                Text(label, fontSize = 12.sp, color = Color(0xFFDC2626))
                            }
                        } else {
                            Button(
                                onClick = { onAction(action) },
                                colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
                            ) {
                                Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(title: String, subtitle: String) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, Slate200),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Slate800)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, fontSize = 12.sp, color = Slate500)
        }
    }
}

@Composable
fun BookingDialog(
    item: RentalItem,
    onDismiss: () -> Unit,
    onConfirm: (startDate: String, days: Int, pickupSpot: String) -> Unit
) {
    // FR3.2: choose a start date in the next 14 days; dates already booked are greyed out
    val upcoming = remember { (1..14).map { LocalDate.now().plusDays(it.toLong()) } }
    val chipFormat = remember { DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH) }
    var startDate by remember { mutableStateOf<LocalDate?>(null) }
    var daysText by remember { mutableStateOf("1") }
    var selectedSpot by remember { mutableStateOf(item.pickupSpots.first()) }
    val days = (daysText.toIntOrNull() ?: 1).coerceIn(1, 14)

    val chosenDates = startDate?.let { start -> (0 until days).map { start.plusDays(it.toLong()).toString() } }
        ?: emptyList()
    val clash = chosenDates.firstOrNull { it in item.bookedDates }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirm Rental Request", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Indigo600)

                Text("Start date:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    upcoming.forEach { date ->
                        val taken = date.toString() in item.bookedDates
                        FilterChip(
                            selected = startDate == date,
                            onClick = { startDate = date },
                            enabled = !taken,
                            label = {
                                Text(
                                    if (taken) "${date.format(chipFormat)} (booked)" else date.format(chipFormat),
                                    fontSize = 11.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Indigo600,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = daysText,
                    onValueChange = { daysText = it },
                    label = { Text("Duration (1-14 Days)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (clash != null) {
                    Text(
                        "Already booked on $clash. Choose another start date or fewer days.",
                        fontSize = 12.sp,
                        color = Color(0xFFDC2626)
                    )
                }

                Text("Select Campus Pickup Spot:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                item.pickupSpots.forEach { spot ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedSpot = spot }
                    ) {
                        RadioButton(selected = selectedSpot == spot, onClick = { selectedSpot = spot })
                        Text(spot, fontSize = 13.sp)
                    }
                }

                Surface(color = Indigo50, shape = RoundedCornerShape(10.dp)) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text("Rental fee: RM ${item.ratePerDay * days}", fontSize = 12.sp)
                        Text("Refundable deposit: RM ${item.deposit}", fontSize = 12.sp)
                        Text(
                            "Total due at handoff: RM ${item.ratePerDay * days + item.deposit}",
                            fontWeight = FontWeight.Bold,
                            color = Indigo700,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { startDate?.let { onConfirm(it.toString(), days, selectedSpot) } },
                enabled = startDate != null && clash == null,
                colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
            ) {
                Text("Send Request")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun LendItemDialog(
    onDismiss: () -> Unit,
    onPublish: (title: String, category: String, rate: Int, deposit: Int, pickup: String, listingType: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Academic & Stationery") }
    var listingType by remember { mutableStateOf("rent") }   // FR3.1: "rent" or "sell"
    var rateText by remember { mutableStateOf("") }
    var depositText by remember { mutableStateOf("") }
    var pickup by remember { mutableStateOf("FSKTM Foyer") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("List an Item", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Item Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Rent or sell
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("rent" to "Rent out", "sell" to "Sell").forEach { (value, label) ->
                        FilterChip(
                            selected = listingType == value,
                            onClick = { listingType = value },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Indigo600,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                // Category must match the carbon factor table, so it is a fixed choice (no typing)
                Text("Category", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MockData.categories.drop(1).forEach { option ->
                        FilterChip(
                            selected = category == option,
                            onClick = { category = option },
                            label = { Text(option, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Indigo600,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = { rateText = it },
                        label = { Text(if (listingType == "sell") "Price (RM)" else "RM / day") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = depositText,
                        onValueChange = { depositText = it },
                        label = { Text("Deposit (RM)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = pickup,
                    onValueChange = { pickup = it },
                    label = { Text("Campus Handoff Spot") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rate = rateText.toIntOrNull() ?: 0
                    val deposit = depositText.toIntOrNull() ?: 0
                    if (title.isNotBlank() && rate > 0) {
                        onPublish(title.trim(), category, rate, deposit, pickup, listingType)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
            ) {
                Text("Publish Listing")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun PostRequestDialog(
    onDismiss: () -> Unit,
    onBroadcast: (title: String, timeframe: String, bounty: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var timeframe by remember { mutableStateOf("") }
    var bounty by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Post a Campus Shoutout", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("What item do you need?") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = timeframe,
                    onValueChange = { timeframe = it },
                    label = { Text("Timeframe (e.g. Tomorrow 2 PM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = bounty,
                    onValueChange = { bounty = it },
                    label = { Text("Offered Budget (RM, Optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onBroadcast(title.trim(), timeframe, bounty)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
            ) {
                Text("Broadcast Request")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}