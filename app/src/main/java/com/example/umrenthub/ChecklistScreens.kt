package com.example.umrenthub

import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val MAX_PHOTOS = 3

/**
 * FR3.3: handover / return checklist.
 * The owner ticks every check and adds 1-3 condition photos before the booking moves on.
 * mode = "handover" or "return".
 */
@Composable
fun HandoverChecklistDialog(
    mode: String,
    itemTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (photos: List<Bitmap>) -> Unit
) {
    val context = LocalContext.current
    val isHandover = mode == "handover"
    val checks = if (isHandover) listOf(
        "Item matches the listing description",
        "Condition checked together with the renter",
        "Deposit collected"
    ) else listOf(
        "Item returned complete (all parts and accessories)",
        "Condition compared with the handover photos",
        "Deposit refunded (minus any agreed damage)"
    )
    val checked = remember { mutableStateListOf(*Array(checks.size) { false }) }
    val photos = remember { mutableStateListOf<Bitmap>() }
    var photoError by remember { mutableStateOf<String?>(null) }

    // Camera: returns a small preview photo, no extra permission or file setup needed
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null && photos.size < MAX_PHOTOS) photos.add(bitmap)
    }
    // Gallery: pick an existing photo
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && photos.size < MAX_PHOTOS) {
            try {
                photos.add(PhotoUtils.fromUri(context, uri))
                photoError = null
            } catch (e: Exception) {
                Log.w("PHOTO", "Could not load gallery photo", e)
                photoError = "Could not load that photo. Try another one."
            }
        }
    }

    val allChecked = checked.all { it }
    val canConfirm = allChecked && photos.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isHandover) "Handover Checklist" else "Return Checklist",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(itemTitle, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Indigo600)

                checks.forEachIndexed { index, label ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { checked[index] = !checked[index] }
                    ) {
                        Checkbox(checked = checked[index], onCheckedChange = { checked[index] = it })
                        Text(label, fontSize = 13.sp, color = Slate800)
                    }
                }

                Text(
                    "Condition photos (${photos.size}/$MAX_PHOTOS, at least 1)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                if (photos.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        photos.forEachIndexed { index, bitmap ->
                            Box {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "Condition photo ${index + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                                // Tap the x to remove a photo
                                Surface(
                                    color = Color.Black.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .clickable { photos.removeAt(index) }
                                ) {
                                    Text(
                                        "✕",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { cameraLauncher.launch(null) },
                        enabled = photos.size < MAX_PHOTOS
                    ) { Text("📷 Camera", fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = { galleryLauncher.launch("image/*") },
                        enabled = photos.size < MAX_PHOTOS
                    ) { Text("🖼 Gallery", fontSize = 12.sp) }
                }
                photoError?.let { Text(it, fontSize = 12.sp, color = Color(0xFFDC2626)) }
                if (!canConfirm) {
                    Text(
                        "Tick every check and add at least one photo to continue.",
                        fontSize = 11.sp,
                        color = Slate500
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(photos.toList()) },
                enabled = canConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
            ) {
                Text(if (isHandover) "Confirm handover" else "Confirm return")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Loads one photo from Firestore by ID and shows it.
 * If security rules block it (not your booking), it shows a lock (NFR2 evidence in Logcat).
 */
@Composable
fun PhotoThumbnail(photoId: String, size: Dp = 72.dp) {
    var bitmap by remember(photoId) { mutableStateOf<Bitmap?>(null) }
    var blocked by remember(photoId) { mutableStateOf(false) }

    LaunchedEffect(photoId) {
        PhotoRepository().getPhoto(photoId)
            .addOnSuccessListener { doc ->
                doc.getString("data")?.let { bitmap = PhotoUtils.fromBase64(it) }
            }
            .addOnFailureListener { e ->
                blocked = true
                Log.w("NFR2_SECURITY", "PERMISSION_DENIED: photo $photoId is private to its booking", e)
            }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(Slate100),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "Condition photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(if (blocked) "🔒" else "…", fontSize = 16.sp, color = Slate500)
        }
    }
}

/** A labelled row of photo thumbnails, e.g. "Handover photos". Shows nothing if empty. */
@Composable
fun BookingPhotosRow(label: String, photoIds: List<String>) {
    if (photoIds.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Slate500)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            photoIds.forEach { PhotoThumbnail(it, size = 56.dp) }
        }
    }
}