package com.example.umrenthub

import android.graphics.Bitmap
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

/**
 * M2: "List an Item" with the AI listing assistant.
 *  - Take or pick a photo -> ML Kit suggests the category (FR2.1)
 *  - A draft title + description is filled in (FR2.2), the student can edit everything
 *  - The photo is saved as the listing's baseline condition photo (FR2.3)
 */
@Composable
fun LendItemDialog(
    onDismiss: () -> Unit,
    onPublish: (
        title: String, category: String, rate: Int, deposit: Int, pickup: String, listingType: String,
        description: String, photo: Bitmap, aiCategory: String?, aiConfidence: Float
    ) -> Unit
) {
    val context = LocalContext.current
    val classifier = remember { ItemClassifier() }

    var photo by remember { mutableStateOf<Bitmap?>(null) }
    var classifying by remember { mutableStateOf(false) }
    var aiResult by remember { mutableStateOf<ItemClassifier.Result?>(null) }
    var aiError by remember { mutableStateOf<String?>(null) }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Academic & Stationery") }
    var listingType by remember { mutableStateOf("rent") }   // FR3.1: "rent" or "sell"
    var rateText by remember { mutableStateOf("") }
    var depositText by remember { mutableStateOf("") }
    var pickup by remember { mutableStateOf("FSKTM Foyer") }

    // Runs the AI as soon as a photo is chosen
    fun analyse(bitmap: Bitmap) {
        photo = bitmap
        classifying = true
        aiError = null
        classifier.classify(bitmap)
            .addOnSuccessListener { result ->
                classifying = false
                aiResult = result
                result.category?.let { category = it }                        // FR2.1 suggestion
                if (title.isBlank()) title = result.suggestedTitle             // FR2.2 draft
                if (description.isBlank()) description = result.suggestedDescription
            }
            .addOnFailureListener { e ->
                classifying = false
                aiError = "AI could not analyse this photo. Please fill in the details yourself."
                Log.w("AI", "Classification failed", e)
            }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) analyse(bitmap)
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                analyse(PhotoUtils.fromUri(context, uri))
            } catch (e: Exception) {
                aiError = "Could not load that photo. Try another one."
            }
        }
    }

    val rate = rateText.toIntOrNull() ?: 0
    val canPublish = photo != null && !classifying && title.isNotBlank() && rate > 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("List an Item", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                // ---- 1. Photo (baseline condition, FR2.3) ----
                val current = photo
                if (current != null) {
                    Image(
                        bitmap = current.asImageBitmap(),
                        contentDescription = "Item photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(90.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Slate100),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "📷 Add a photo, AI will suggest the category",
                            fontSize = 12.sp,
                            color = Slate500
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { cameraLauncher.launch(null) }) {
                        Text(if (photo == null) "📷 Camera" else "📷 Retake", fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { galleryLauncher.launch("image/*") }) {
                        Text("🖼 Gallery", fontSize = 12.sp)
                    }
                }

                // ---- 2. AI result (FR2.1) ----
                if (classifying) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("AI is analysing the photo...", fontSize = 12.sp, color = Slate500)
                    }
                }
                aiResult?.let { result ->
                    Surface(color = Indigo50, shape = RoundedCornerShape(10.dp)) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                if (result.category != null)
                                    "✨ AI suggests: ${result.category} (${Math.round(result.confidence * 100)}%)"
                                else
                                    "✨ AI couldn't match a category. Please choose one below.",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Indigo700
                            )
                            Text(
                                "Detected: ${result.labels.take(5).joinToString(", ").ifEmpty { "-" }} • ${result.elapsedMs} ms",
                                fontSize = 11.sp,
                                color = Slate500
                            )
                        }
                    }
                }
                aiError?.let { Text(it, fontSize = 12.sp, color = Color(0xFFDC2626)) }

                // ---- 3. Details (AI-filled, all editable) ----
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Item Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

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

                Text("Category", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MockData.categories.drop(1).forEach { option ->
                        FilterChip(
                            selected = category == option,
                            onClick = { category = option },
                            label = {
                                Text(
                                    if (option == aiResult?.category) "✨ $option" else option,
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
                if (!canPublish && !classifying) {
                    Text("A photo, a title and a price are required.", fontSize = 11.sp, color = Slate500)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosenPhoto = photo ?: return@Button
                    onPublish(
                        title.trim(), category, rate, depositText.toIntOrNull() ?: 0, pickup, listingType,
                        description.trim(), chosenPhoto, aiResult?.category, aiResult?.confidence ?: 0f
                    )
                },
                enabled = canPublish,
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

/**
 * Listing picture for the marketplace card: the item's own baseline photo from Firestore
 * (FR2.3) if it has one, otherwise the web image (demo items).
 */
@Composable
fun ListingImage(item: RentalItem, modifier: Modifier = Modifier) {
    val photoId = item.photoIds.firstOrNull()
    if (photoId == null) {
        AsyncImage(
            model = item.image,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
        return
    }
    var bitmap by remember(photoId) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(photoId) {
        PhotoRepository().getPhoto(photoId)
            .addOnSuccessListener { doc -> doc.getString("data")?.let { bitmap = PhotoUtils.fromBase64(it) } }
            .addOnFailureListener { e -> Log.w("PHOTO", "Listing photo $photoId failed", e) }
    }
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier.background(Slate100))
    }
}