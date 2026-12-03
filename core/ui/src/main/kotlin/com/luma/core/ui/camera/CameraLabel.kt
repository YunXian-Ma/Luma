package com.luma.core.ui.camera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luma.core.designsystem.LumaType

/** Camera name and hint shown while browsing the camera dial. */
@Composable
fun CameraLabel(name: String, description: String?, rotation: Float, modifier: Modifier = Modifier) {
    Column(
        modifier.graphicsLayer { rotationZ = rotation },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(name, style = LumaType.CamName.copy(shadow = LabelShadow), color = Color.White)
        description?.let {
            Text(
                it,
                style = LumaType.Body.copy(shadow = LabelShadow),
                color = Color.White.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 280.dp),
            )
        }
    }
}

private val LabelShadow = Shadow(Color.Black.copy(alpha = 0.45f), Offset(0f, 1f), blurRadius = 6f)
