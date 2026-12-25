package de.fisch981.gitsyncer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Forces custom Compose micro-interactions to run even when Android developer options
 * set ANIMATOR_DURATION_SCALE to 0f.
 */
object ForceMotionDurationScale : MotionDurationScale {
    override val scaleFactor: Float = 1f
}

/**
 * Material 3 Switch with subtle GPU-accelerated squash-and-stretch feedback and haptics.
 */
@Composable
fun SquashSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val haptics = LocalHapticFeedback.current
    val scaleX = remember { Animatable(1f) }
    val scaleY = remember { Animatable(1f) }
    var hasMounted by remember { mutableStateOf(false) }

    LaunchedEffect(checked) {
        if (!hasMounted) {
            hasMounted = true
            return@LaunchedEffect
        }
        withContext(ForceMotionDurationScale) {
            val squashX = launch { scaleX.animateTo(1.14f, tween(durationMillis = 65)) }
            val squashY = launch { scaleY.animateTo(0.86f, tween(durationMillis = 65)) }
            squashX.join()
            squashY.join()
            launch {
                scaleX.animateTo(
                    1f,
                    spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMedium)
                )
            }
            launch {
                scaleY.animateTo(
                    1f,
                    spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMedium)
                )
            }
        }
    }

    Switch(
        checked = checked,
        onCheckedChange = { newValue ->
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onCheckedChange(newValue)
        },
        enabled = enabled,
        modifier = modifier.graphicsLayer {
            this.scaleX = scaleX.value
            this.scaleY = scaleY.value
        }
    )
}

/**
 * Segmented control with a spring-animated gliding active pill indicator and subtle haptics.
 */
@Composable
fun GlidePillSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    if (options.isEmpty()) return

    val haptics = LocalHapticFeedback.current
    val safeIndex = selectedIndex.coerceIn(0, options.lastIndex)
    val animatedIndex = remember { Animatable(safeIndex.toFloat()) }

    LaunchedEffect(safeIndex) {
        withContext(ForceMotionDurationScale) {
            animatedIndex.animateTo(
                targetValue = safeIndex.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    val outerShape = RoundedCornerShape(12.dp)
    val pillShape = RoundedCornerShape(9.dp)
    val verticalPadding = if (compact) 7.dp else 9.dp
    val horizontalPadding = if (compact) 4.dp else 8.dp
    val fontSize = if (compact) 12.sp else 13.sp

    val density = LocalDensity.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = outerShape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp)
        ) {
            val segmentWidth = maxWidth / options.size
            val segmentWidthPx = with(density) { segmentWidth.toPx() }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                Box(
                    modifier = Modifier
                        .width(segmentWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = animatedIndex.value * segmentWidthPx
                        }
                        .background(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = pillShape
                        )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    options.forEachIndexed { index, label ->
                        val isSelected = index == safeIndex
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(pillShape)
                                .clickable {
                                    if (index != safeIndex) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelect(index)
                                    }
                                }
                                .padding(vertical = verticalPadding, horizontal = horizontalPadding),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = fontSize,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Smooth button content transition between an idle icon/label state and a progress indicator.
 */
@Composable
fun ProgressButtonContent(
    isLoading: Boolean,
    idleText: String,
    modifier: Modifier = Modifier,
    idleIcon: ImageVector? = null,
    loadingText: String? = null,
    progressColor: Color = LocalContentColor.current
) {
    val progress = remember { Animatable(if (isLoading) 1f else 0f) }

    LaunchedEffect(isLoading) {
        withContext(ForceMotionDurationScale) {
            progress.animateTo(
                targetValue = if (isLoading) 1f else 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (progress.value >= 0.5f) {
            val loadingAlpha = ((progress.value - 0.5f) * 2f).coerceIn(0f, 1f)
            val loadingScale = 0.85f + 0.15f * loadingAlpha
            CircularProgressIndicator(
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer {
                        alpha = loadingAlpha
                        scaleX = loadingScale
                        scaleY = loadingScale
                    },
                strokeWidth = 2.dp,
                color = progressColor
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = loadingText ?: idleText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { alpha = loadingAlpha }
            )
        } else {
            val idleAlpha = (1f - progress.value * 2f).coerceIn(0f, 1f)
            if (idleIcon != null) {
                Icon(
                    imageVector = idleIcon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { alpha = idleAlpha }
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = idleText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { alpha = idleAlpha }
            )
        }
    }
}

/**
 * GPU-accelerated pulsing skeleton placeholder block.
 */
@Composable
fun SkeletonBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(6.dp)
) {
    val pulse = remember { Animatable(0.45f) }

    LaunchedEffect(Unit) {
        withContext(ForceMotionDurationScale) {
            while (true) {
                pulse.animateTo(0.72f, animationSpec = tween(durationMillis = 650))
                pulse.animateTo(0.35f, animationSpec = tween(durationMillis = 650))
            }
        }
    }

    Box(
        modifier = modifier
            .graphicsLayer { alpha = pulse.value }
            .background(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                shape = shape
            )
    )
}

/**
 * Placeholder list of skeleton cards for asynchronous data loads.
 */
@Composable
fun SkeletonCardList(
    count: Int = 3,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        repeat(count) { index ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth(if (index % 2 == 0) 0.55f else 0.45f)
                            .height(16.dp)
                    )
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(12.dp)
                    )
                    SkeletonBox(
                        modifier = Modifier
                            .fillMaxWidth(if (index % 2 == 0) 0.65f else 0.72f)
                            .height(12.dp)
                    )
                }
            }
        }
    }
}

/**
 * Placeholder code lines shown while loading a file diff.
 */
@Composable
fun DiffSkeletonLines(
    modifier: Modifier = Modifier
) {
    val widths = remember {
        listOf(0.88f, 0.72f, 0.94f, 0.64f, 0.80f, 0.91f, 0.60f, 0.78f, 0.85f, 0.68f)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        widths.forEach { widthFraction ->
            SkeletonBox(
                modifier = Modifier
                    .fillMaxWidth(widthFraction)
                    .height(12.dp),
                shape = RoundedCornerShape(4.dp)
            )
        }
    }
}
