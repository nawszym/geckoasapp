package com.anyweb.gecko.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import com.anyweb.gecko.data.db.WebAppEntity
import java.io.File

@Composable
fun WebAppIcon(
    app: WebAppEntity,
    containerColor: Int,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(size * 0.25f)
    val iconPath = app.iconPath

    if (!iconPath.isNullOrBlank()) {
        AsyncImage(
            model = File(iconPath),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape),
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(Color(containerColor)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = app.name.trim().take(1).uppercase().ifBlank { "?" },
                color = Color.White,
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}
