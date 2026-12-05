package com.example.ui.studio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ime.UtilityPanelMode
import com.example.prefs.AstraRgbTheme
import com.example.prefs.KeyboardLanguageMode
import com.example.prefs.KeyboardSettings
import com.example.prefs.OneHandedMode
import com.example.ui.theme.AluminumChassis
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.CarbonGlass
import com.example.ui.theme.CarbonSurfaceHigh
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MetallicEdgeDim
import com.example.ui.theme.MetallicHighlight
import com.example.ui.theme.NeonMint
import com.example.ui.theme.OledScreenBg
import com.example.ui.theme.RecessedSlot
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SolarOrange
import com.example.ui.theme.SpaceGroteskFamily
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TitaniumWhite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CarbonGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    borderBrush: Brush = Brush.verticalGradient(
        listOf(MetallicHighlight, CarbonBorder, MetallicEdgeDim)
    ),
    borderWidth: Dp = 1.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier
            .shadow(
                elevation = 14.dp,
                shape = shape,
                ambientColor = Color.Black,
                spotColor = Color.Black,
            )
            .clip(shape),
        shape = shape,
        color = CarbonGlass,
        border = BorderStroke(borderWidth, borderBrush),
    ) {
        Column(content = content)
    }
}

@Composable
fun CompactHeroHeader(
    isEnabled: Boolean,
    isSelected: Boolean,
) {
    val statusText: String
    val statusColor: Color
    when {
        isEnabled && isSelected -> {
            statusText = stringResource(R.string.status_active)
            statusColor = NeonMint
        }
        isEnabled -> {
            statusText = stringResource(R.string.status_enabled_only)
            statusColor = SolarAmber
        }
        else -> {
            statusText = stringResource(R.string.status_not_enabled)
            statusColor = SolarOrange
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "heroOrbital")
    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbitAngle",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(62.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerRadius = size.minDimension / 2f - 2.dp.toPx()

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                SolarOrange.copy(alpha = 0.28f),
                                Color.Transparent,
                            ),
                            center = center,
                            radius = outerRadius * 1.15f,
                        ),
                        radius = outerRadius * 1.15f,
                        center = center,
                    )

                    drawCircle(
                        color = Color.White.copy(alpha = 0.12f),
                        radius = outerRadius,
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )

                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(
                                Color.Transparent,
                                SolarOrange,
                                TitaniumWhite,
                                Color.Transparent,
                            )
                        ),
                        startAngle = orbitAngle,
                        sweepAngle = 140f,
                        useCenter = false,
                        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
                    )

                    val rad = (orbitAngle + 70f) * (PI / 180.0)
                    val dotX = center.x + (outerRadius * cos(rad)).toFloat()
                    val dotY = center.y + (outerRadius * sin(rad)).toFloat()
                    drawCircle(
                        color = TitaniumWhite,
                        radius = 2.dp.toPx(),
                        center = Offset(dotX, dotY),
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .border(
                            width = 1.2.dp,
                            brush = Brush.linearGradient(
                                listOf(SolarOrange, TitaniumWhite, SolarAmber)
                            ),
                            shape = CircleShape,
                        )
                        .padding(2.dp)
                        .clip(CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_astrakey_logo),
                        contentDescription = stringResource(R.string.brand_logo_desc),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.studio_title),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = SpaceGroteskFamily,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp,
                        brush = Brush.linearGradient(
                            listOf(TitaniumWhite, SolarAmber, SolarOrange)
                        ),
                    ),
                    maxLines = 1,
                )
                Text(
                    text = stringResource(R.string.companion_subtitle),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        letterSpacing = 0.8.sp,
                    ),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Surface(
            color = RecessedSlot,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
            modifier = Modifier.testTag("ime_status_badge"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(6.5.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                    ),
                    color = statusColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun SetupBentoStepper(
    isEnabled: Boolean,
    isSelected: Boolean,
    onOpenSettings: () -> Unit,
    onChooseKeyboard: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.setup_wizard_title),
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                letterSpacing = 1.2.sp,
            ),
            color = TextMuted,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SetupBentoTile(
                stepNumber = "01",
                title = stringResource(R.string.setup_step_1_title),
                subtitle = if (isEnabled) stringResource(R.string.setup_step_1_done) else stringResource(R.string.setup_step_1_desc),
                actionText = if (isEnabled) stringResource(R.string.setup_step_1_done) else stringResource(R.string.setup_step_1_action),
                isCompleted = isEnabled,
                isHighlighted = !isEnabled,
                icon = Icons.Rounded.Tune,
                testTag = "setup_step_1_button",
                onClick = onOpenSettings,
                modifier = Modifier.weight(1f),
            )

            SetupBentoTile(
                stepNumber = "02",
                title = stringResource(R.string.setup_step_2_title),
                subtitle = if (isSelected) stringResource(R.string.setup_step_2_done) else stringResource(R.string.setup_step_2_desc),
                actionText = if (isSelected) stringResource(R.string.setup_step_2_done) else stringResource(R.string.setup_step_2_action),
                isCompleted = isSelected,
                isHighlighted = isEnabled && !isSelected,
                icon = Icons.Rounded.Keyboard,
                testTag = "setup_step_2_button",
                onClick = onChooseKeyboard,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SetupBentoTile(
    stepNumber: String,
    title: String,
    subtitle: String,
    actionText: String,
    isCompleted: Boolean,
    isHighlighted: Boolean,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "bentoStepScale",
    )

    val borderBrush = when {
        isCompleted -> Brush.linearGradient(
            listOf(NeonMint.copy(alpha = 0.5f), CarbonBorder)
        )
        isHighlighted -> Brush.linearGradient(
            listOf(SolarOrange.copy(alpha = 0.85f), TitaniumWhite.copy(alpha = 0.3f))
        )
        else -> Brush.linearGradient(
            listOf(SolarOrange.copy(alpha = 0.38f), MetallicHighlight)
        )
    }

    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .minimumInteractiveComponentSize()
            .shadow(10.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = SolarOrange),
                onClick = onClick,
            )
            .testTag(testTag),
        shape = shape,
        color = CarbonGlass,
        border = BorderStroke(1.dp, borderBrush),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        if (isHighlighted) {
                            listOf(SolarOrange.copy(alpha = 0.12f), Color.Transparent)
                        } else {
                            listOf(Color.White.copy(alpha = 0.03f), Color.Transparent)
                        }
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    color = RecessedSlot,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, CarbonBorder),
                ) {
                    Text(
                        text = stepNumber,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = if (isCompleted) NeonMint else SolarAmber,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    )
                }

                Icon(
                    imageVector = if (isCompleted) Icons.Rounded.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (isCompleted) NeonMint else TitaniumWhite.copy(alpha = 0.82f),
                    modifier = Modifier.size(18.dp),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = actionText.uppercase(),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                    ),
                    color = if (isCompleted) NeonMint else SolarAmber,
                )
                if (!isCompleted) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = SolarAmber,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun CncKeyboardChassis(
    settings: KeyboardSettings,
    activeUtilityPanel: UtilityPanelMode,
    onCycleLanguage: (KeyboardLanguageMode) -> Unit,
    onOpenUtilityPanel: (UtilityPanelMode) -> Unit,
    onCloseUtilityPanel: () -> Unit,
    onToggleOneHandedMode: (OneHandedMode) -> Unit,
    keyboardContent: @Composable () -> Unit,
) {
    val chassisShape = RoundedCornerShape(22.dp)
    val themeAccent = Color(settings.rgbTheme.accentHex)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(18.dp, chassisShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(chassisShape)
            .drawBehind {
                // Subtle brushed dark-aluminum micro-grain lines
                val step = 3.dp.toPx()
                var y = 0f
                while (y < size.height) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.014f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 0.8f,
                    )
                    y += step
                }
            },
        shape = chassisShape,
        color = AluminumChassis,
        border = BorderStroke(
            width = 1.5.dp,
            brush = Brush.linearGradient(
                listOf(
                    TitaniumWhite.copy(alpha = 0.24f),
                    Color.White.copy(alpha = 0.06f),
                    SolarOrange.copy(alpha = 0.24f),
                )
            ),
        ),
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Recessed OLED-style Hardware Telemetry & Quick-Access Bar
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = OledScreenBg,
                border = BorderStroke(1.dp, Color(0xFF1D222D)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .clickable { onCycleLanguage(settings.languageMode.next(1)) },
                            color = SolarOrange.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(7.dp),
                            border = BorderStroke(1.dp, SolarOrange.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = settings.languageMode.shortBadge,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = TitaniumWhite,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(themeAccent)
                            )
                            Text(
                                text = settings.rgbTheme.label.uppercase(),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp,
                                    letterSpacing = 0.7.sp,
                                ),
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp),
                    ) {
                        OledQuickActionButton(
                            icon = Icons.Rounded.EmojiEmotions,
                            contentDescription = "Emoji Panel",
                            selected = activeUtilityPanel == UtilityPanelMode.EMOJI,
                            onClick = {
                                if (activeUtilityPanel == UtilityPanelMode.EMOJI) {
                                    onCloseUtilityPanel()
                                } else {
                                    onOpenUtilityPanel(UtilityPanelMode.EMOJI)
                                }
                            },
                        )
                        OledQuickActionButton(
                            icon = Icons.Rounded.ContentPaste,
                            contentDescription = "Clipboard Panel",
                            selected = activeUtilityPanel == UtilityPanelMode.CLIPBOARD,
                            onClick = {
                                if (activeUtilityPanel == UtilityPanelMode.CLIPBOARD) {
                                    onCloseUtilityPanel()
                                } else {
                                    onOpenUtilityPanel(UtilityPanelMode.CLIPBOARD)
                                }
                            },
                        )
                        OledQuickActionButton(
                            icon = Icons.Rounded.OpenWith,
                            contentDescription = "Cursor Pad",
                            selected = activeUtilityPanel == UtilityPanelMode.CURSOR,
                            onClick = {
                                if (activeUtilityPanel == UtilityPanelMode.CURSOR) {
                                    onCloseUtilityPanel()
                                } else {
                                    onOpenUtilityPanel(UtilityPanelMode.CURSOR)
                                }
                            },
                        )
                        OledQuickActionButton(
                            icon = Icons.Rounded.PhoneAndroid,
                            contentDescription = "Toggle One-Handed Mode",
                            selected = settings.oneHandedMode != OneHandedMode.OFF,
                            onClick = { onToggleOneHandedMode(settings.oneHandedMode.next()) },
                        )
                    }
                }
            }

            // Inner CNC keyboard switch bay cavity
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF040508))
                    .border(1.dp, Color(0xFF171B24), RoundedCornerShape(14.dp)),
            ) {
                keyboardContent()
            }
        }
    }
}

@Composable
private fun OledQuickActionButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) SolarOrange.copy(alpha = 0.2f) else Color.Transparent,
        label = "oledBtnBg",
    )
    val tint by animateColorAsState(
        targetValue = if (selected) SolarAmber else TextSecondary,
        label = "oledBtnTint",
    )
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(bg)
                .border(
                    width = if (selected) 1.dp else 0.dp,
                    color = if (selected) SolarOrange.copy(alpha = 0.55f) else Color.Transparent,
                    shape = RoundedCornerShape(8.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
fun ThemeSwatchBentoGrid(
    selectedTheme: AstraRgbTheme,
    onSelectRgbTheme: (AstraRgbTheme) -> Unit,
) {
    val curatedOrder = remember {
        listOf(
            AstraRgbTheme.SOLAR_SUPERNOVA,
            AstraRgbTheme.COSMIC_NEBULA,
            AstraRgbTheme.CYBER_MATRIX,
            AstraRgbTheme.STATIC_STARLIGHT,
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.rgb_theme_label),
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                letterSpacing = 1.1.sp,
            ),
            color = TextMuted,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ThemeSwatchCard(
                theme = curatedOrder[0],
                selected = selectedTheme == curatedOrder[0],
                onClick = { onSelectRgbTheme(curatedOrder[0]) },
                modifier = Modifier.weight(1f),
            )
            ThemeSwatchCard(
                theme = curatedOrder[1],
                selected = selectedTheme == curatedOrder[1],
                onClick = { onSelectRgbTheme(curatedOrder[1]) },
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ThemeSwatchCard(
                theme = curatedOrder[2],
                selected = selectedTheme == curatedOrder[2],
                onClick = { onSelectRgbTheme(curatedOrder[2]) },
                modifier = Modifier.weight(1f),
            )
            ThemeSwatchCard(
                theme = curatedOrder[3],
                selected = selectedTheme == curatedOrder[3],
                onClick = { onSelectRgbTheme(curatedOrder[3]) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ThemeSwatchCard(
    theme: AstraRgbTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "swatchScale",
    )

    val paletteColors = remember(theme) { theme.palette.map { Color(it) } }
    val activeBorder = remember {
        Brush.linearGradient(listOf(SolarOrange, TitaniumWhite, SolarAmber))
    }
    val inactiveBorder = remember {
        Brush.verticalGradient(listOf(MetallicHighlight, CarbonBorder))
    }

    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .minimumInteractiveComponentSize()
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(color = SolarOrange),
                onClick = onClick,
            )
            .testTag("rgb_theme_${theme.id}"),
        shape = shape,
        color = if (selected) Color(0xFF151923) else RecessedSlot,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            brush = if (selected) activeBorder else inactiveBorder,
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Live glowing gradient orb
                Canvas(modifier = Modifier.size(22.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                paletteColors.first().copy(alpha = 0.55f),
                                Color.Transparent,
                            ),
                            center = center,
                            radius = size.minDimension * 0.65f,
                        ),
                    )
                    drawCircle(
                        brush = Brush.linearGradient(paletteColors),
                        radius = size.minDimension * 0.36f,
                        center = center,
                    )
                }

                // Multi-color LED spectrum bar preview
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Brush.horizontalGradient(paletteColors)),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = theme.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (selected) TitaniumWhite else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (theme.isStatic) "STATIC LED" else "REACTIVE WAVE",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.sp,
                            letterSpacing = 0.6.sp,
                        ),
                        color = if (selected) SolarAmber else TextMuted,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (selected) SolarOrange else Color.White.copy(alpha = 0.1f))
                )
            }
        }
    }
}

@Composable
fun TactileSegmentedOneHandedControl(
    selectedMode: OneHandedMode,
    onSelectMode: (OneHandedMode) -> Unit,
) {
    val modes = OneHandedMode.entries
    val selectedIndex = modes.indexOf(selectedMode).coerceAtLeast(0)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.one_handed_label),
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFamily,
                fontSize = 10.sp,
                letterSpacing = 1.1.sp,
            ),
            color = TextMuted,
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(RecessedSlot)
                .border(1.dp, CarbonBorder, RoundedCornerShape(14.dp))
                .padding(4.dp),
        ) {
            val segmentWidth = maxWidth / modes.size
            val indicatorOffset by animateDpAsState(
                targetValue = segmentWidth * selectedIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "segmentIndicator",
            )

            // Sliding physical keycap pill inside recessed groove
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF212735), Color(0xFF151923))
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(SolarOrange, TitaniumWhite.copy(alpha = 0.55f))
                        ),
                        shape = RoundedCornerShape(10.dp),
                    ),
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                modes.forEach { mode ->
                    val isSelected = mode == selectedMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectMode(mode) }
                            .testTag("one_handed_${mode.id}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.label.uppercase(),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                letterSpacing = 0.8.sp,
                            ),
                            color = if (isSelected) TitaniumWhite else TextSecondary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TactileHardwareSwitchTile(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(shape)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .testTag(testTag),
        shape = shape,
        color = RecessedSlot,
        border = BorderStroke(
            width = 1.dp,
            color = if (checked) SolarOrange.copy(alpha = 0.42f) else CarbonBorder,
        ),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (checked) "ON" else "OFF",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    ),
                    color = if (checked) SolarAmber else TextMuted,
                )

                TactileSwitchGraphic(checked = checked)
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TactileSwitchGraphic(checked: Boolean) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 2.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "hardwareSwitchThumb",
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) Color(0xFF281506) else Color(0xFF0C0E14),
        label = "hardwareSwitchTrack",
    )

    Box(
        modifier = Modifier
            .width(42.dp)
            .height(22.dp)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .border(
                width = 1.dp,
                color = if (checked) SolarOrange.copy(alpha = 0.75f) else CarbonBorder,
                shape = RoundedCornerShape(50),
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(16.dp)
                .clip(CircleShape)
                .background(
                    if (checked) {
                        Brush.linearGradient(listOf(TitaniumWhite, SolarAmber))
                    } else {
                        Brush.linearGradient(listOf(Color(0xFF3A4154), Color(0xFF232836)))
                    }
                )
                .border(
                    width = 0.8.dp,
                    color = if (checked) SolarOrange else Color.White.copy(alpha = 0.14f),
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(if (checked) SolarOrange else Color.White.copy(alpha = 0.3f))
            )
        }
    }
}

@Composable
fun PrecisionStudioSlider(
    icon: ImageVector,
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    testTag: String,
    onValueChange: (Float) -> Unit,
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = SolarAmber,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = TextPrimary,
                )
            }

            Surface(
                color = RecessedSlot,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, SolarOrange.copy(alpha = 0.4f)),
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = TitaniumWhite,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .padding(horizontal = 10.dp),
            ) {
                val trackCenterY = size.height / 2f
                val trackHeight = 6.dp.toPx()
                val trackRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)

                // Precision scale tick marks
                val tickCount = 12
                for (i in 0..tickCount) {
                    val tx = size.width * (i / tickCount.toFloat())
                    val isMajor = i % 3 == 0
                    val tickHalf = if (isMajor) 6.dp.toPx() else 3.5.dp.toPx()
                    drawLine(
                        color = if (i / tickCount.toFloat() <= fraction) {
                            SolarAmber.copy(alpha = 0.45f)
                        } else {
                            Color.White.copy(alpha = 0.10f)
                        },
                        start = Offset(tx, trackCenterY - tickHalf),
                        end = Offset(tx, trackCenterY + tickHalf),
                        strokeWidth = if (isMajor) 1.4.dp.toPx() else 1.dp.toPx(),
                    )
                }

                // Recessed inactive track groove
                drawRoundRect(
                    color = RecessedSlot,
                    topLeft = Offset(0f, trackCenterY - trackHeight / 2f),
                    size = Size(size.width, trackHeight),
                    cornerRadius = trackRadius,
                )

                // Glowing Solar Orange -> Titanium White progress track
                val activeWidth = (size.width * fraction).coerceAtLeast(trackHeight)
                if (fraction > 0.01f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                SolarOrange.copy(alpha = 0.25f),
                                SolarAmber.copy(alpha = 0.30f),
                            )
                        ),
                        topLeft = Offset(0f, trackCenterY - trackHeight),
                        size = Size(activeWidth, trackHeight * 2f),
                        cornerRadius = CornerRadius(trackHeight, trackHeight),
                    )
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(SolarOrange, SolarAmber, TitaniumWhite)
                        ),
                        topLeft = Offset(0f, trackCenterY - trackHeight / 2f),
                        size = Size(activeWidth, trackHeight),
                        cornerRadius = trackRadius,
                    )
                }

                // Tactile brushed-metallic thumb knob
                val thumbX = size.width * fraction
                val thumbRadius = 9.5.dp.toPx()
                drawCircle(
                    color = Color.Black.copy(alpha = 0.65f),
                    radius = thumbRadius + 2.dp.toPx(),
                    center = Offset(thumbX, trackCenterY + 1.dp.toPx()),
                )
                drawCircle(
                    brush = Brush.verticalGradient(
                        listOf(TitaniumWhite, Color(0xFF8E97AD))
                    ),
                    radius = thumbRadius,
                    center = Offset(thumbX, trackCenterY),
                )
                drawCircle(
                    color = Color(0xFF151923),
                    radius = thumbRadius - 2.dp.toPx(),
                    center = Offset(thumbX, trackCenterY),
                )
                drawCircle(
                    color = SolarOrange,
                    radius = 2.8.dp.toPx(),
                    center = Offset(thumbX, trackCenterY),
                )
            }

            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag),
                colors = SliderDefaults.colors(
                    thumbColor = Color.Transparent,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                ),
            )
        }
    }
}
