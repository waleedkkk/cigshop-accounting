package com.cigshop.accounting.ui.components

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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

@Composable
fun ProductImage(
    imagePath: String?,
    imageUrl: String? = "",
    productName: String,
    size: Dp = 64.dp,
    shape: RoundedCornerShape = RoundedCornerShape(12.dp)
) {
    // Prefer local file, fallback to remote URL
    val imageData: Any? = when {
        !imagePath.isNullOrBlank() && File(imagePath).exists() -> File(imagePath)
        !imageUrl.isNullOrBlank() -> imageUrl
        else -> null
    }
    if (imageData != null) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(imageData)
                .crossfade(true)
                .build(),
            contentDescription = productName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape)
        )
        return
    }
    // Fallback: first letter or emoji
    val initial = productName.firstOrNull()?.toString() ?: "📦"
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initial,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}
