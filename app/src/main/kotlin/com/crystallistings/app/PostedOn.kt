package com.crystallistings.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.crystallistings.domain.ListingSummary
import com.crystallistings.domain.Platform
import com.crystallistings.domain.letter
import com.crystallistings.domain.postingPlatforms
import com.crystallistings.domain.shortLabel

private val circleColors = mapOf(
    Platform.FacebookMarketplace to Color(0xFF1459C7),
    Platform.Depop to Color(0xFFC4122F),
    Platform.Mercari to Color(0xFF6B2FB3),
)

/** The colour of [platform]'s circle, dark enough for a white letter on it. */
internal fun circleColor(platform: Platform): Color = circleColors.getValue(platform)

/** A lettered circle for each platform [listing] is posted on, which a screen reader hears in words; nothing if none. */
@Composable
internal fun PostedOnCircles(listing: ListingSummary, modifier: Modifier = Modifier) {
    val said = listing.postedOnText ?: return
    // Grows with her font size, so the letter always fits.
    val size = with(LocalDensity.current) { 18.sp.toDp() }
    Row(
        modifier.clearAndSetSemantics { contentDescription = said },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        listing.postedOn.forEach { platform ->
            Box(Modifier.size(size).background(circleColor(platform), CircleShape), contentAlignment = Alignment.Center) {
                Text(platform.letter, color = Color.White, fontSize = 11.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The listing screen's "Posted on" row: a button for each platform, picked if it is among [postedOn]; [onPost] hears each tap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PostedOnRow(postedOn: List<Platform>, onPost: (platform: Platform, on: Boolean) -> Unit) {
    Column {
        Text(
            "Posted on",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            postingPlatforms.forEach { platform ->
                val on = platform in postedOn
                FilterChip(selected = on, onClick = { onPost(platform, !on) }, label = { Text(platform.shortLabel) })
            }
        }
    }
}
