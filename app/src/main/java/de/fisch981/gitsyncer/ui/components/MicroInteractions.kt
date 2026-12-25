package de.fisch981.gitsyncer.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
 * Rotating circular arc indicator driven by [ForceMotionDurationScale] so it keeps animating
 * even when Android developer options set ANIMATOR_DURATION_SCALE to 0f.
 */
@Composable
fun ForceSpinningIndicator(
    color: Color,
    modifier: Modifier = Modifier.size(16.dp),
    strokeWidth: Dp = 2.dp
) {
    val angle = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        withContext(ForceMotionDurationScale) {
            while (true) {
                angle.snapTo(0f)
                angle.animateTo(
                    targetValue = 360f,
                    animationSpec = tween(durationMillis = 900, easing = LinearEasing)
                )
            }
        }
    }

    Canvas(modifier = modifier) {
        drawArc(
            color = color,
            startAngle = angle.value,
            sweepAngle = 270f,
            useCenter = false,
            style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
        )
    }
}

/**
 * Action button that smoothly transforms into a clickable cancel/progress fill bar.
 * - When [isRunning] is false, renders a standard Material 3 [Button] or [OutlinedButton].
 * - When [isRunning] is true and [progress] is null, displays a subtle horizontal shimmer sweep
 *   with a cancel icon and ellipsis.
 * - When [isRunning] is true and [progress] is 0..100, fills from left to right in primary color
 *   with split-contrast text/icon clipped exactly at the fill boundary.
 */
@Composable
fun FillProgressButton(
    isRunning: Boolean,
    progress: Int?,
    idleText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    idleIcon: ImageVector? = null,
    enabled: Boolean = true,
    outlined: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
) {
    val haptics = LocalHapticFeedback.current
    val tabularLabelStyle = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")

    if (!isRunning) {
        val handleClick: () -> Unit = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        }
        val idleButtonContent: @Composable RowScope.() -> Unit = {
            Box(contentAlignment = Alignment.Center) {
                // Invisible sizer guarantees width is always at least as wide as "X 100 %"
                Row(
                    modifier = Modifier
                        .graphicsLayer { alpha = 0f }
                        .clearAndSetSemantics {},
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "100 %",
                        style = tabularLabelStyle,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    if (idleIcon != null) {
                        Icon(idleIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text(idleText, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (outlined) {
            OutlinedButton(
                onClick = handleClick,
                enabled = enabled,
                contentPadding = contentPadding,
                modifier = modifier,
                content = idleButtonContent
            )
        } else {
            Button(
                onClick = handleClick,
                enabled = enabled,
                contentPadding = contentPadding,
                modifier = modifier,
                content = idleButtonContent
            )
        }
        return
    }

    val clampedTarget = progress?.coerceIn(0, 100)
    val animatedFraction = remember { Animatable((clampedTarget ?: 0) / 100f) }
    val shimmerOffset = remember { Animatable(-0.4f) }

    LaunchedEffect(clampedTarget) {
        if (clampedTarget != null) {
            withContext(ForceMotionDurationScale) {
                animatedFraction.animateTo(
                    targetValue = clampedTarget / 100f,
                    animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    LaunchedEffect(isRunning, clampedTarget == null) {
        if (isRunning && clampedTarget == null) {
            withContext(ForceMotionDurationScale) {
                while (true) {
                    shimmerOffset.snapTo(-0.4f)
                    shimmerOffset.animateTo(
                        targetValue = 1.4f,
                        animationSpec = tween(durationMillis = 1100, easing = LinearEasing)
                    )
                }
            }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f)
    val borderColor = primaryColor.copy(alpha = 0.65f)
    val labelText = if (clampedTarget != null) "$clampedTarget %" else "…"

    Surface(
        onClick = {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        modifier = modifier.defaultMinSize(
            minWidth = ButtonDefaults.MinWidth,
            minHeight = ButtonDefaults.MinHeight
        ),
        shape = CircleShape,
        color = trackColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(
            modifier = Modifier.height(IntrinsicSize.Min),
            contentAlignment = Alignment.Center
        ) {
            // Progress fill or shimmer background
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        if (clampedTarget != null) {
                            val fillWidth = size.width * animatedFraction.value.coerceIn(0f, 1f)
                            if (fillWidth > 0f) {
                                drawRect(
                                    color = primaryColor,
                                    size = Size(fillWidth, size.height)
                                )
                            }
                        } else {
                            val sweepWidth = size.width * 0.45f
                            val startX = shimmerOffset.value * size.width - sweepWidth / 2f
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        primaryColor.copy(alpha = 0.30f),
                                        Color.Transparent
                                    ),
                                    start = Offset(startX, 0f),
                                    end = Offset(startX + sweepWidth, 0f)
                                )
                            )
                        }
                    }
            )

            // Invisible width sizers keep button width locked to max(idleContent, "X 100 %")
            Row(
                modifier = Modifier
                    .padding(contentPadding)
                    .graphicsLayer { alpha = 0f }
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (idleIcon != null) {
                    Icon(idleIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = idleText,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .padding(contentPadding)
                    .graphicsLayer { alpha = 0f }
                    .clearAndSetSemantics {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "100 %",
                    style = tabularLabelStyle,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }

            // Base content layer (visible on unfilled track)
            Row(
                modifier = Modifier.padding(contentPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = null,
                    tint = onSurfaceColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = labelText,
                    color = onSurfaceColor,
                    style = tabularLabelStyle,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Clipped high-contrast content layer (visible inside filled primary area)
            if (clampedTarget != null && animatedFraction.value > 0f) {
                Row(
                    modifier = Modifier
                        .matchParentSize()
                        .drawWithContent {
                            val clipRight = size.width * animatedFraction.value.coerceIn(0f, 1f)
                            clipRect(right = clipRight) {
                                this@drawWithContent.drawContent()
                            }
                        }
                        .padding(contentPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        tint = onPrimaryColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = labelText,
                        color = onPrimaryColor,
                        style = tabularLabelStyle,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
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
            ForceSpinningIndicator(
                color = progressColor,
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer {
                        alpha = loadingAlpha
                        scaleX = loadingScale
                        scaleY = loadingScale
                    },
                strokeWidth = 2.dp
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
