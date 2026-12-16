package com.example.degvielascenas

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.rememberUpdatedMarkerState

@Composable
fun StationMapMarker(
    station: StationDto,
    priceText: String? = null,
    detailLevel: Int = 2,
    onClick: () -> Unit
) {

    val brandColor = when (station.brand?.lowercase()) {

        "circle k" -> Color(0xFFD71920)

        "neste" -> Color(0xFF0054A6)

        "virši", "virsi" -> Color(0xFF009B4D)

        "viada" -> Color(0xFFE53935)

        "straujupite", "straujupīte" -> Color(0xFFFFC107)

        else -> Color(0xFF008A4B)
    }

    val brandLetter = when (station.brand?.lowercase()) {

        "circle k" -> "K"

        "neste" -> "N"

        "virši", "virsi" -> "V"

        "viada" -> "V"

        else -> "⛽"
    }

    val markerState = rememberUpdatedMarkerState(
        position = LatLng(
            station.latitude,
            station.longitude
        )
    )

    MarkerComposable(
        station.id,
        priceText ?: "",
        detailLevel,
        station.brand ?: "",
        station.name,
        state = markerState,
        title = station.name,
        anchor = if (detailLevel < 2) Offset(0.5f, 0.5f) else Offset(0.5f, 1f),

        onClick = {
            onClick()
            true
        }
    ) {

        when (detailLevel) {
            0 -> Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(brandColor, CircleShape)
                    .border(1.5.dp, Color.White, CircleShape)
            )

            1 -> Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(brandColor, CircleShape)
                    .border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = brandLetter,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            else -> Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    shadowElevation = 6.dp
                ) {

                    Row(
                        modifier = Modifier.padding(
                            horizontal = 8.dp,
                            vertical = 6.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(
                                    color = brandColor,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {

                            Text(
                                text = brandLetter,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }

                        Spacer(
                            modifier = Modifier.width(6.dp)
                        )

                        Column {

                            Text(
                                text = station.brand
                                    ?: station.name,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black
                            )

                            if (priceText != null) {

                                Text(
                                    text = priceText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = brandColor
                                )
                            }
                        }
                    }
                }

                // маленький треугольный "хвост" маркера
                Box(
                    modifier = Modifier
                        .offset(y = (-5).dp)
                        .size(10.dp)
                        .rotate(45f)
                        .background(Color.White)
                )
            }
        }
    }
}