package com.example.umrenthub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class ClimateTip(
    val title: String,
    val stat: String,
    val body: String
)

data class LeaderboardEntry(
    val rank: Int,
    val name: String,
    val faculty: String,
    val co2SavedKg: Double,
    val greenPoints: Int
)

private val climateTips = listOf(
    ClimateTip(
        title = "Why Rent a Blazer Instead of Buying?",
        stat = "~25 kg CO₂e per blazer",
        body = "Manufacturing one formal blazer emits roughly 25 kg of CO₂e. Sharing it for vivas and interviews cuts waste drastically."
    ),
    ClimateTip(
        title = "Campus Tech Reuse",
        stat = "~55 kg CO₂e per camera",
        body = "Borrowing cameras, mics, and adapters for student events extends hardware lifespan and lowers e-waste at UM."
    ),
    ClimateTip(
        title = "Zero-Shipping Handoffs",
        stat = "0 km courier emissions",
        body = "Meeting at FSKTM Foyer or KK12 Dataran removes parcel packaging and last-mile delivery emissions."
    )
)

private val demoLeaderboard = listOf(
    LeaderboardEntry(1, "Aisyah Rahman", "FSKTM", 38.4, 384),
    LeaderboardEntry(2, "Jason Yiew", "FSKTM", 26.2, 262),
    LeaderboardEntry(3, "Darren Tan", "Engineering", 21.0, 210),
    LeaderboardEntry(4, "Nurul Izzah", "Arts & Social Sciences", 17.5, 175),
    LeaderboardEntry(5, "Lee Jia Wei", "FSKTM", 14.0, 140)
)

@Composable
fun ClimateEducationSection(
    leaderboard: List<LeaderboardEntry> = demoLeaderboard
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Climate Education (SDG 13.3)",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = Slate900
        )

        climateTips.forEach { tip ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, Slate200),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tip.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = Slate900,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(color = Emerald50, shape = CircleShape) {
                            Text(
                                tip.stat,
                                color = Emerald700,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(tip.body, fontSize = 12.sp, color = Slate500, lineHeight = 17.sp)
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        Text(
            "Campus Green Points Leaderboard",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = Slate900
        )

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Slate200),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                leaderboard.forEachIndexed { index, entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(
                                    when (entry.rank) {
                                        1 -> Color(0xFFFEF3C7)
                                        2 -> Slate100
                                        3 -> Color(0xFFFFEDD5)
                                        else -> Indigo50
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "#${entry.rank}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Slate900
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                entry.name,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Slate900
                            )
                            Text(
                                "${entry.faculty} • ${String.format("%.1f", entry.co2SavedKg)} kg CO₂e",
                                fontSize = 11.sp,
                                color = Slate500
                            )
                        }
                        Text(
                            "${entry.greenPoints} pts",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = Emerald700
                        )
                    }
                    if (index < leaderboard.lastIndex) {
                        HorizontalDivider(color = Slate100)
                    }
                }
            }
        }
    }
}
