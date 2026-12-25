package com.example.umrenthub

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HomeWork
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val umColleges = listOf(
    "All Colleges",
    "KK1", "KK2", "KK3", "KK4", "KK5", "KK6", "KK7",
    "KK8", "KK9", "KK10", "KK11", "KK12", "KK13"
)

val listingModes = listOf("All", "Rent", "Buy")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CollegeAndTypeFilterRow(
    selectedCollege: String,
    onCollegeSelect: (String) -> Unit,
    selectedListingMode: String,
    onListingModeSelect: (String) -> Unit
) {
    var collegeMenuExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Rent / Buy / All toggle chips
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listingModes.forEach { mode ->
                val isSelected = selectedListingMode == mode
                FilterChip(
                    selected = isSelected,
                    onClick = { onListingModeSelect(mode) },
                    label = {
                        Text(
                            mode,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Emerald500,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        // Residential College dropdown
        ExposedDropdownMenuBox(
            expanded = collegeMenuExpanded,
            onExpandedChange = { collegeMenuExpanded = !collegeMenuExpanded }
        ) {
            OutlinedTextField(
                value = selectedCollege,
                onValueChange = {},
                readOnly = true,
                label = { Text("Residential College", fontSize = 12.sp) },
                leadingIcon = {
                    Icon(
                        Icons.Outlined.HomeWork,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = collegeMenuExpanded)
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.White, RoundedCornerShape(12.dp))
                    .menuAnchor()
            )
            ExposedDropdownMenu(
                expanded = collegeMenuExpanded,
                onDismissRequest = { collegeMenuExpanded = false }
            ) {
                umColleges.forEach { college ->
                    DropdownMenuItem(
                        text = { Text(college, fontSize = 13.sp) },
                        onClick = {
                            onCollegeSelect(college)
                            collegeMenuExpanded = false
                        }
                    )
                }
            }
        }
    }
}
