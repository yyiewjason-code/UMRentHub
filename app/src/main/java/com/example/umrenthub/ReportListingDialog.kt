package com.example.umrenthub

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val reportReasons = listOf(
    "Misleading or inaccurate condition",
    "Suspicious pricing / potential scam",
    "Prohibited campus item",
    "Inappropriate content or spam"
)

@Composable
fun ReportListingDialog(
    itemTitle: String,
    onDismiss: () -> Unit,
    onConfirmReport: (reason: String, details: String) -> Unit
) {
    var selectedReason by remember { mutableStateOf(reportReasons.first()) }
    var details by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Report Listing",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = Color(0xFFDC2626)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Reporting \"$itemTitle\". This listing will be hidden from your feed immediately.",
                    fontSize = 12.sp,
                    color = Slate500
                )

                reportReasons.forEach { reason ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedReason = reason }
                    ) {
                        RadioButton(
                            selected = selectedReason == reason,
                            onClick = { selectedReason = reason }
                        )
                        Text(reason, fontSize = 13.sp, color = Slate800)
                    }
                }

                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Extra details (optional)") },
                    minLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmReport(selectedReason, details.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
            ) {
                Text("Report & Hide")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
