package app.kolay.fit.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kolay.fit.domain.HeatmapDay
import app.kolay.fit.model.AchievementCategory
import app.kolay.fit.model.AppLanguage
import app.kolay.fit.model.AppThemeMode
import app.kolay.fit.model.WeightEntry
import app.kolay.fit.ui.i18n.LocalStrings
import app.kolay.fit.ui.i18n.label
import app.kolay.fit.ui.theme.LocalFitColors
import app.kolay.fit.ui.theme.tabular
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun ThemeBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = LocalFitColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (colors.mode) {
                AppThemeMode.TAKIMYILDIZ -> {
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFF16132B), colors.bg, colors.bgDeep)
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x227C68E6), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.28f),
                            radius = size.width * 0.85f
                        )
                    )
                    val stars = listOf(
                        Triple(0.11f, 0.08f, 0.7f),
                        Triple(0.36f, 0.05f, 0.5f),
                        Triple(0.78f, 0.10f, 0.85f),
                        Triple(0.89f, 0.22f, 0.55f),
                        Triple(0.20f, 0.31f, 0.45f),
                        Triple(0.64f, 0.37f, 0.65f),
                        Triple(0.14f, 0.58f, 0.50f),
                        Triple(0.83f, 0.64f, 0.70f),
                        Triple(0.45f, 0.79f, 0.40f),
                        Triple(0.92f, 0.88f, 0.60f)
                    )
                    stars.forEach { (fx, fy, alpha) ->
                        drawCircle(
                            color = colors.ink.copy(alpha = alpha * 0.65f),
                            radius = if (alpha > 0.65f) 2.2f else 1.5f,
                            center = Offset(size.width * fx, size.height * fy)
                        )
                    }
                }
                AppThemeMode.SYSTEM -> {
                    if (colors.isDark) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x16D97757), Color.Transparent),
                                center = Offset(size.width * 0.5f, size.height * 0.22f),
                                radius = size.width * 0.9f
                            )
                        )
                    } else {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0x0FB9532F), Color.Transparent),
                                center = Offset(size.width * 0.5f, size.height * 0.20f),
                                radius = size.width * 0.9f
                            )
                        )
                    }
                }
            }
        }
        content()
    }
}

@Composable
fun FitCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalFitColors.current
    val shape = RoundedCornerShape(colors.cardRadius)
    val bg = if (highlighted) colors.surface2 else colors.surface
    val borderColor = if (highlighted) colors.accent.copy(alpha = 0.45f) else colors.line

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clip(shape).clickable(onClick = onClick) else Modifier
            ),
        shape = shape,
        color = bg,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun ProgressRingCanvas(
    progress: Float,
    ringColor: Color,
    trackColor: Color,
    centerTitle: String,
    centerSubtitle: String,
    size: Dp = 112.dp,
    strokeWidth: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val colors = LocalFitColors.current
    val animated by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1.3f),
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "ringProgress"
    )
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            if (animated > 0.005f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = (animated.coerceAtMost(1f)) * 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerTitle,
                style = MaterialTheme.typography.titleLarge.tabular(),
                color = colors.ink,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Text(
                text = centerSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink2,
                maxLines = 1
            )
        }
    }
}

@Composable
fun StreakFlameVisual(
    active: Boolean,
    size: Dp = 28.dp,
    modifier: Modifier = Modifier
) {
    val colors = LocalFitColors.current
    val inf = rememberInfiniteTransition(label = "flamePulse")
    val pulse by inf.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "flameScale"
    )
    val scale = if (active) pulse else 1f

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h * 0.55f

        val outerPath = Path().apply {
            moveTo(cx, h * (0.10f / scale))
            cubicTo(cx - w * 0.20f, h * 0.28f, cx - w * 0.34f, h * 0.45f, cx - w * 0.32f, h * 0.65f)
            cubicTo(cx - w * 0.30f, h * 0.84f, cx - w * 0.14f, h * 0.92f, cx, h * 0.92f)
            cubicTo(cx + w * 0.16f, h * 0.92f, cx + w * 0.33f, h * 0.82f, cx + w * 0.33f, h * 0.62f)
            cubicTo(cx + w * 0.33f, h * 0.44f, cx + w * 0.18f, h * 0.29f, cx, h * (0.10f / scale))
            close()
        }

        val outerBrush = if (active) {
            Brush.verticalGradient(listOf(colors.flameStart, colors.flameEnd))
        } else {
            Brush.verticalGradient(listOf(colors.ink3.copy(alpha = 0.45f), colors.ink3.copy(alpha = 0.25f)))
        }
        drawPath(outerPath, brush = outerBrush)

        val innerPath = Path().apply {
            moveTo(cx, cy - h * 0.16f)
            cubicTo(cx - w * 0.12f, cy - h * 0.02f, cx - w * 0.15f, cy + h * 0.12f, cx, cy + h * 0.26f)
            cubicTo(cx + w * 0.15f, cy + h * 0.12f, cx + w * 0.12f, cy - h * 0.02f, cx, cy - h * 0.16f)
            close()
        }
        val innerColor = if (active) colors.ink.copy(alpha = 0.92f) else colors.surface2
        drawPath(innerPath, color = innerColor)
    }
}

@Composable
fun AchievementMedallion(
    category: AchievementCategory,
    unlocked: Boolean,
    size: Dp = 54.dp,
    modifier: Modifier = Modifier
) {
    val colors = LocalFitColors.current
    val catColor = when (category) {
        AchievementCategory.STREAK -> colors.flameEnd
        AchievementCategory.WORKOUT -> colors.accent
        AchievementCategory.NUTRITION -> colors.ok
        AchievementCategory.MASTERY -> colors.info
    }

    Canvas(modifier = modifier.size(size)) {
        val r = this.size.minDimension / 2f
        val center = Offset(this.size.width / 2f, this.size.height / 2f)

        drawCircle(
            brush = if (unlocked) {
                Brush.linearGradient(
                    colors = listOf(catColor.copy(alpha = 0.32f), catColor.copy(alpha = 0.14f)),
                    start = Offset.Zero,
                    end = Offset(this.size.width, this.size.height)
                )
            } else {
                Brush.linearGradient(listOf(colors.well, colors.surface2))
            },
            radius = r,
            center = center
        )

        val fgColor = if (unlocked) catColor else colors.ink3.copy(alpha = 0.45f)

        when (category) {
            AchievementCategory.STREAK -> {
                val p = Path().apply {
                    moveTo(center.x, center.y - r * 0.48f)
                    cubicTo(center.x - r * 0.35f, center.y - r * 0.05f, center.x - r * 0.32f, center.y + r * 0.38f, center.x, center.y + r * 0.46f)
                    cubicTo(center.x + r * 0.32f, center.y + r * 0.38f, center.x + r * 0.35f, center.y - r * 0.05f, center.x, center.y - r * 0.48f)
                    close()
                }
                drawPath(p, color = fgColor)
            }
            AchievementCategory.WORKOUT -> {
                val p1 = Path().apply {
                    moveTo(center.x, center.y - r * 0.42f)
                    lineTo(center.x + r * 0.36f, center.y - r * 0.04f)
                    lineTo(center.x + r * 0.22f, center.y + r * 0.08f)
                    lineTo(center.x, center.y - r * 0.16f)
                    lineTo(center.x - r * 0.22f, center.y + r * 0.08f)
                    lineTo(center.x - r * 0.36f, center.y - r * 0.04f)
                    close()
                }
                val p2 = Path().apply {
                    moveTo(center.x, center.y + r * 0.02f)
                    lineTo(center.x + r * 0.32f, center.y + r * 0.34f)
                    lineTo(center.x + r * 0.18f, center.y + r * 0.46f)
                    lineTo(center.x, center.y + r * 0.26f)
                    lineTo(center.x - r * 0.18f, center.y + r * 0.46f)
                    lineTo(center.x - r * 0.32f, center.y + r * 0.34f)
                    close()
                }
                drawPath(p1, color = fgColor)
                drawPath(p2, color = fgColor.copy(alpha = fgColor.alpha * 0.78f))
            }
            AchievementCategory.NUTRITION -> {
                val p = Path().apply {
                    moveTo(center.x, center.y - r * 0.46f)
                    cubicTo(center.x + r * 0.40f, center.y + r * 0.05f, center.x + r * 0.34f, center.y + r * 0.45f, center.x, center.y + r * 0.45f)
                    cubicTo(center.x - r * 0.34f, center.y + r * 0.45f, center.x - r * 0.40f, center.y + r * 0.05f, center.x, center.y - r * 0.46f)
                    close()
                }
                drawPath(p, color = fgColor)
            }
            AchievementCategory.MASTERY -> {
                val p = Path().apply {
                    val outer = r * 0.48f
                    val inner = r * 0.17f
                    for (i in 0 until 8) {
                        val rad = if (i % 2 == 0) outer else inner
                        val angle = (i * 45.0 - 90.0) * PI / 180.0
                        val px = center.x + (rad * cos(angle)).toFloat()
                        val py = center.y + (rad * sin(angle)).toFloat()
                        if (i == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawPath(p, color = fgColor)
            }
        }
    }
}

@Composable
fun ConfettiBurstCanvas(
    triggerKey: Any,
    modifier: Modifier = Modifier
) {
    val colors = LocalFitColors.current
    val palette = remember(colors.mode) {
        listOf(colors.accent, colors.info, colors.ok, colors.warn, colors.flameEnd)
    }
    val particles = remember(triggerKey) {
        val rnd = Random(42)
        List(38) { idx ->
            ConfettiParticle(
                angle = rnd.nextFloat() * 2f * PI.toFloat(),
                speed = 0.25f + rnd.nextFloat() * 0.75f,
                radius = 4f + rnd.nextFloat() * 5f,
                color = palette[idx % palette.size]
            )
        }
    }
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(triggerKey) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = 1600, easing = FastOutSlowInEasing))
    }

    if (progress.value < 0.99f) {
        Canvas(modifier = modifier.fillMaxSize()) {
            val t = progress.value
            val origin = Offset(size.width * 0.5f, size.height * 0.25f)
            val maxDist = size.minDimension * 0.52f
            particles.forEach { p ->
                val dist = p.speed * maxDist * t
                val x = origin.x + cos(p.angle) * dist
                val y = origin.y + sin(p.angle) * dist + (t * t * 180f)
                val alpha = (1f - t).coerceIn(0f, 1f)
                drawCircle(
                    color = p.color.copy(alpha = alpha),
                    radius = p.radius * (1f - t * 0.35f),
                    center = Offset(x, y)
                )
            }
        }
    }
}

private data class ConfettiParticle(
    val angle: Float,
    val speed: Float,
    val radius: Float,
    val color: Color
)

@Composable
fun WeeklyBarChart(
    values: List<Pair<String, Int>>,
    targetValue: Int?,
    barColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalFitColors.current
    val maxVal = maxOf(targetValue ?: 0, values.maxOfOrNull { it.second } ?: 1, 1)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp)
        ) {
            val chartH = size.height - 8.dp.toPx()
            val slotW = size.width / values.size.coerceAtLeast(1)
            val barW = (slotW * 0.56f).coerceIn(4.dp.toPx(), 28.dp.toPx())

            if (targetValue != null && targetValue > 0) {
                val targetY = chartH * (1f - (targetValue.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f))
                drawLine(
                    color = colors.ink3.copy(alpha = 0.55f),
                    start = Offset(0f, targetY),
                    end = Offset(size.width, targetY),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )
            }

            values.forEachIndexed { idx, (_, value) ->
                val frac = (value.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                val barH = (chartH * frac).coerceAtLeast(if (value > 0) 6.dp.toPx() else 2.dp.toPx())
                val left = idx * slotW + (slotW - barW) / 2f
                val top = chartH - barH
                val hitTarget = targetValue == null || value >= targetValue * 0.85f
                drawRoundRect(
                    color = if (hitTarget) barColor else barColor.copy(alpha = 0.50f),
                    topLeft = Offset(left, top),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            values.forEach { (label, _) ->
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.ink3,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ActivityHeatmapGrid(
    days: List<HeatmapDay>,
    modifier: Modifier = Modifier
) {
    val colors = LocalFitColors.current
    val rows = days.chunked(7)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        rows.forEach { weekRow ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                weekRow.forEach { day ->
                    val cellColor = when (day.level) {
                        2 -> colors.accent
                        1 -> colors.accentSoft
                        else -> colors.well
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1.45f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(cellColor)
                            .border(
                                width = 0.75.dp,
                                color = if (day.level == 2) colors.accent else colors.line,
                                shape = RoundedCornerShape(4.dp)
                            )
                    )
                }
                repeat((7 - weekRow.size).coerceAtLeast(0)) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun WeightLineChart(
    entries: List<WeightEntry>,
    modifier: Modifier = Modifier
) {
    val colors = LocalFitColors.current
    if (entries.isEmpty()) return
    val recent = entries.takeLast(16)
    val minW = (recent.minOf { it.weightKg } - 1.5f).coerceAtLeast(30f)
    val maxW = (recent.maxOf { it.weightKg } + 1.5f).coerceAtLeast(minW + 2f)

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "%.1f kg".format(recent.first().weightKg),
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = colors.ink3
            )
            Text(
                text = "%.1f kg".format(recent.last().weightKg),
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = colors.ok,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
        ) {
            val pad = 8.dp.toPx()
            val w = size.width - pad * 2
            val h = size.height - pad * 2
            val span = (maxW - minW).coerceAtLeast(0.5f)
            val points = recent.mapIndexed { idx, entry ->
                val x = if (recent.size == 1) size.width / 2f else pad + w * (idx.toFloat() / (recent.size - 1))
                val y = pad + h * (1f - ((entry.weightKg - minW) / span).coerceIn(0f, 1f))
                Offset(x, y)
            }
            if (points.size >= 2) {
                val linePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 1 until points.size) {
                        lineTo(points[i].x, points[i].y)
                    }
                }
                val areaPath = Path().apply {
                    addPath(linePath)
                    lineTo(points.last().x, size.height)
                    lineTo(points.first().x, size.height)
                    close()
                }
                drawPath(
                    path = areaPath,
                    brush = Brush.verticalGradient(listOf(colors.ok.copy(alpha = 0.25f), Color.Transparent))
                )
                drawPath(
                    path = linePath,
                    color = colors.ok,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            points.forEach { pt ->
                drawCircle(color = colors.ok, radius = 4.dp.toPx(), center = pt)
            }
        }
    }
}

@Composable
fun LanguagePill(
    current: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFitColors.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(colors.well)
            .border(1.dp, colors.line, RoundedCornerShape(999.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        AppLanguage.entries.forEach { lang ->
            val selected = lang == current
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selected) colors.accent else Color.Transparent)
                    .clickable { onSelect(lang) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = lang.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) colors.onAccent else colors.ink2,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun ThemeSelectorRow(
    current: AppThemeMode,
    onSelect: (AppThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFitColors.current
    val s = LocalStrings.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppThemeMode.entries.forEach { mode ->
            val selected = mode == current
            val swatchBg = when (mode) {
                AppThemeMode.SYSTEM -> if (colors.isDark) Color(0xFF221D19) else Color(0xFFF6F1E8)
                AppThemeMode.TAKIMYILDIZ -> Color(0xFF1C1930)
            }
            val swatchAccent = when (mode) {
                AppThemeMode.SYSTEM -> if (colors.isDark) Color(0xFFD97757) else Color(0xFFA8481F)
                AppThemeMode.TAKIMYILDIZ -> Color(0xFFB6A4FF)
            }
            val shape = RoundedCornerShape(colors.buttonRadius)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .background(if (selected) colors.accentSoft else colors.well)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) colors.accent else colors.line,
                        shape = shape
                    )
                    .selectable(selected = selected, role = Role.RadioButton) { onSelect(mode) }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(swatchBg)
                        .border(2.dp, swatchAccent, CircleShape)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = mode.label(s),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) colors.ink else colors.ink2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun SelectableChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFitColors.current
    val shape = RoundedCornerShape(colors.buttonRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (selected) colors.accent else colors.well)
            .border(
                width = 1.dp,
                color = if (selected) colors.accent else colors.line,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.onAccent else colors.ink2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
