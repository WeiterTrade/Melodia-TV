package app.melodia.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.melodia.ui.theme.LocalIsTv

/**
 * Плитка быстрого действия с переливающимся градиентом.
 * На телефоне переливается всегда, на ТВ — только в фокусе (бережём слабые приставки).
 */
@Composable
fun ActionTile(
    title: String,
    icon: ImageVector,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val tv = LocalIsTv.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val animate = !tv || focused
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "tileScale")
    val shape = RoundedCornerShape(20.dp)

    val transition = rememberInfiniteTransition(label = "tileShine")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5000, easing = LinearEasing), RepeatMode.Reverse),
        label = "shift",
    )

    Box(
        modifier
            .height(if (tv) 100.dp else 92.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            // Градиент рисуется в фазе отрисовки — анимация без лишних перекомпоновок
            .drawBehind {
                val p = if (animate) shift else 0.3f
                val w = size.width
                val h = size.height
                drawRect(
                    Brush.linearGradient(
                        colors = colors + colors.first(),
                        start = Offset(-w * p, -h * p),
                        end = Offset(w * (2f - p), h * (2f - p)),
                    )
                )
                // Блик, который плавно проезжает по плитке
                if (animate) drawRect(
                    Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.18f), Color.Transparent),
                        start = Offset(w * (p * 2f - 1f), 0f),
                        end = Offset(w * (p * 2f - 0.4f), h),
                    )
                )
            }
            .then(if (focused) Modifier.border(3.dp, Color.White, shape) else Modifier)
            .clickable(interactionSource = source, indication = ripple(color = Color.White), onClick = onClick),
    ) {
        Box(
            Modifier
                .padding(12.dp)
                .size(36.dp)
                .background(Color.White.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp)) }
        Text(
            title,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
        )
    }
}

/** Наборы цветов для плиток. */
object TileColors {
    val Wave = listOf(Color(0xFF7B5CFF), Color(0xFFFF5FA2), Color(0xFFFFA24C))
    val Liked = listOf(Color(0xFFFF4F6D), Color(0xFFFF8A3D))
    val Albums = listOf(Color(0xFF2F7BFF), Color(0xFF22C7E6))
    val Artists = listOf(Color(0xFF12B886), Color(0xFF2FD3A1), Color(0xFF6BE38F))
    val Offline = listOf(Color(0xFFFFA62B), Color(0xFFFF6B3D))
}
