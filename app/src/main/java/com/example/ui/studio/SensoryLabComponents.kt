package com.example.ui.studio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardReturn
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.SpaceBar
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.audio.KeySoundKind
import com.example.prefs.KeyboardSettings
import com.example.prefs.MechanicalSwitchProfile
import com.example.ui.theme.CarbonBorder
import com.example.ui.theme.EInkInkBlack
import com.example.ui.theme.EInkKeyInk
import com.example.ui.theme.EInkSolarAmber
import com.example.ui.theme.EInkStoneSurface
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SolarOrange
import com.example.ui.theme.TitaniumWhite
import kotlin.math.roundToInt

@Composable
fun SwitchSensoryLabCard(
    settings: KeyboardSettings,
    onSelectSwitchProfile: (MechanicalSwitchProfile) -> Unit,
    onSoundEnabledChanged: (Boolean) -> Unit,
    onSoundVolumeChanged: (Float) -> Unit,
    onVibrationStrengthChanged: (Float) -> Unit,
    onRgbRippleChanged: (Boolean) -> Unit,
    onWpmReactivityChanged: (Boolean) -> Unit,
    onWpmReactivityScaleChanged: (Float) -> Unit,
    onTestSwitch: (MechanicalSwitchProfile, KeySoundKind) -> Unit,
) {
    val p = LocalStudioPalette.current
    val profiles = MechanicalSwitchProfile.entries

    CarbonGlassCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Lab Header + Mute/Audio Quick Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = p.accentPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = stringResource(R.string.sensory_lab_title),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.sp,
                                letterSpacing = 1.1.sp,
                            ),
                            color = p.textMuted,
                        )
                        Text(
                            text = settings.switchProfile.label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = p.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                SoundTogglePill(
                    enabled = settings.soundEnabled,
                    onToggle = { onSoundEnabledChanged(!settings.soundEnabled) },
                )
            }

            // Switch Selector Label
            Text(
                text = stringResource(R.string.sensory_switch_profile_label),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.0.sp,
                ),
                color = p.textMuted,
            )

            // 2x2 Interactive Switch Profile Cards
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SwitchProfileTile(
                        profile = profiles[0],
                        selected = settings.switchProfile == profiles[0],
                        onClick = {
                            onSelectSwitchProfile(profiles[0])
                            onTestSwitch(profiles[0], KeySoundKind.ALPHA)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SwitchProfileTile(
                        profile = profiles[1],
                        selected = settings.switchProfile == profiles[1],
                        onClick = {
                            onSelectSwitchProfile(profiles[1])
                            onTestSwitch(profiles[1], KeySoundKind.ALPHA)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SwitchProfileTile(
                        profile = profiles[2],
                        selected = settings.switchProfile == profiles[2],
                        onClick = {
                            onSelectSwitchProfile(profiles[2])
                            onTestSwitch(profiles[2], KeySoundKind.ALPHA)
                        },
                        modifier = Modifier.weight(1f),
                    )
                    SwitchProfileTile(
                        profile = profiles[3],
                        selected = settings.switchProfile == profiles[3],
                        onClick = {
                            onSelectSwitchProfile(profiles[3])
                            onTestSwitch(profiles[3], KeySoundKind.ALPHA)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Interactive "Test Switch" Preview Pad Row (Alpha + Space 0.72x + Enter/Bell)
            TestSwitchPreviewPadRow(
                profile = settings.switchProfile,
                onTestKey = { kind -> onTestSwitch(settings.switchProfile, kind) },
            )

            HorizontalDivider(
                thickness = if (p.isEInk) 1.5.dp else 1.dp,
                color = p.borderPrimary,
            )

            // Sound Volume & Haptic Intensity Sliders
            PrecisionStudioSlider(
                icon = if (settings.soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                label = stringResource(R.string.sensory_sound_volume),
                valueText = if (settings.soundEnabled) "${(settings.soundVolume * 100).roundToInt()}%" else "MUTED",
                value = settings.soundVolume,
                valueRange = 0f..1f,
                testTag = "slider_sound_volume",
                onValueChange = onSoundVolumeChanged,
            )

            PrecisionStudioSlider(
                icon = Icons.Rounded.Vibration,
                label = stringResource(R.string.sensory_haptic_intensity),
                valueText = "${(settings.vibrationStrength * 100).roundToInt()}%",
                value = settings.vibrationStrength,
                valueRange = 0f..1f,
                testTag = "slider_vibration_strength",
                onValueChange = onVibrationStrengthChanged,
            )

            HorizontalDivider(
                thickness = if (p.isEInk) 1.5.dp else 1.dp,
                color = p.borderPrimary,
            )

            // Key-Press Ripple & WPM Reactivity Toggles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TactileHardwareSwitchTile(
                    title = stringResource(R.string.sensory_rgb_ripple),
                    subtitle = if (p.isEInk) "Paper flash active" else stringResource(R.string.sensory_rgb_ripple_desc),
                    checked = settings.rgbRippleEnabled,
                    testTag = "switch_rgb_ripple",
                    onCheckedChange = onRgbRippleChanged,
                    modifier = Modifier.weight(1f),
                )
                TactileHardwareSwitchTile(
                    title = stringResource(R.string.sensory_wpm_reactivity),
                    subtitle = stringResource(R.string.sensory_wpm_reactivity_desc),
                    checked = settings.wpmReactivityEnabled,
                    testTag = "switch_wpm_reactivity",
                    onCheckedChange = onWpmReactivityChanged,
                    modifier = Modifier.weight(1f),
                )
            }

            // RGB Ripple / WPM Reactivity Scale Slider
            PrecisionStudioSlider(
                icon = Icons.Rounded.Bolt,
                label = stringResource(R.string.sensory_wpm_scale),
                valueText = String.format("%.2fx", settings.wpmReactivityScale),
                value = settings.wpmReactivityScale,
                valueRange = 0.5f..2.0f,
                testTag = "slider_wpm_reactivity_scale",
                onValueChange = onWpmReactivityScaleChanged,
            )
        }
    }
}

@Composable
private fun SoundTogglePill(
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val p = LocalStudioPalette.current
    val shape = RoundedCornerShape(10.dp)
    val bgColor by animateColorAsState(
        targetValue = when {
            p.isEInk && enabled -> EInkKeyInk
            p.isEInk -> p.recessedSlot
            enabled -> SolarOrange.copy(alpha = 0.18f)
            else -> p.recessedSlot
        },
        label = "soundPillBg",
    )
    val textColor = when {
        p.isEInk && enabled -> EInkStoneSurface
        p.isEInk -> EInkInkBlack
        enabled -> TitaniumWhite
        else -> p.textMuted
    }
    val iconTint = when {
        p.isEInk && enabled -> EInkSolarAmber
        p.isEInk -> EInkInkBlack
        enabled -> SolarAmber
        else -> p.textMuted
    }

    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(shape)
            .clickable(onClick = onToggle)
            .testTag("switch_sound_enabled"),
        shape = shape,
        color = bgColor,
        border = BorderStroke(
            width = if (p.isEInk) 1.5.dp else 1.dp,
            color = if (p.isEInk) {
                EInkInkBlack
            } else if (enabled) {
                SolarOrange.copy(alpha = 0.65f)
            } else {
                CarbonBorder
            },
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = if (enabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                contentDescription = stringResource(R.string.sensory_sound_toggle),
                tint = iconTint,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = if (enabled) "AUDIO ON" else "MUTED",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                ),
                color = textColor,
            )
        }
    }
}

@Composable
private fun SwitchProfileTile(
    profile: MechanicalSwitchProfile,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalStudioPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "switchTileScale",
    )

    val stemColor = Color(profile.stemColorHex)
    val shape = RoundedCornerShape(14.dp)

    val containerColor = when {
        p.isEInk && selected -> EInkKeyInk
        p.isEInk -> EInkStoneSurface
        selected -> Color(0xFF1A1E2B)
        else -> p.recessedSlot
    }

    val borderStroke = when {
        p.isEInk -> BorderStroke(1.5.dp, EInkInkBlack)
        selected -> BorderStroke(1.4.dp, Brush.linearGradient(listOf(stemColor, SolarAmber)))
        else -> BorderStroke(1.dp, CarbonBorder)
    }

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
                indication = androidx.compose.material3.ripple(color = stemColor),
                onClick = onClick,
            )
            .testTag("switch_profile_${profile.id}"),
        shape = shape,
        color = containerColor,
        border = borderStroke,
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Cross-stem mechanical keycap indicator
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(stemColor),
                    )
                    Text(
                        text = "${profile.hapticDurationMs}ms • ${profile.hapticAmplitude}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.sp,
                        ),
                        color = when {
                            p.isEInk && selected -> EInkStoneSurface.copy(alpha = 0.85f)
                            else -> p.textMuted
                        },
                    )
                }

                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) {
                                if (p.isEInk) EInkSolarAmber else stemColor
                            } else {
                                p.textMuted.copy(alpha = 0.25f)
                            }
                        ),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = profile.shortLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = when {
                        p.isEInk && selected -> EInkStoneSurface
                        p.isEInk -> EInkInkBlack
                        selected -> TitaniumWhite
                        else -> p.textSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = profile.feelLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 9.5.sp,
                    ),
                    color = when {
                        p.isEInk && selected -> EInkSolarAmber
                        selected -> stemColor
                        else -> p.textMuted
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TestSwitchPreviewPadRow(
    profile: MechanicalSwitchProfile,
    onTestKey: (KeySoundKind) -> Unit,
) {
    val p = LocalStudioPalette.current
    val stemColor = Color(profile.stemColorHex)
    val mainInteraction = remember { MutableInteractionSource() }
    val mainPressed by mainInteraction.collectIsPressedAsState()
    val mainOffsetY by animateDpAsState(
        targetValue = if (mainPressed) 2.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "testPadPress",
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Primary Keycap Test Pad
        Surface(
            modifier = Modifier
                .weight(1.45f)
                .minimumInteractiveComponentSize()
                .graphicsLayer { translationY = mainOffsetY.toPx() }
                .clip(RoundedCornerShape(14.dp))
                .clickable(
                    interactionSource = mainInteraction,
                    indication = androidx.compose.material3.ripple(color = p.accentPrimary),
                    onClick = { onTestKey(KeySoundKind.ALPHA) },
                )
                .testTag("test_switch_preview_pad"),
            shape = RoundedCornerShape(14.dp),
            color = if (p.isEInk) EInkStoneSurface else Color(0xFF151924),
            border = BorderStroke(
                width = if (p.isEInk) 1.5.dp else 1.2.dp,
                brush = if (p.isEInk) {
                    SolidColor(EInkInkBlack)
                } else {
                    Brush.linearGradient(listOf(stemColor.copy(alpha = 0.8f), SolarOrange.copy(alpha = 0.65f)))
                },
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (p.isEInk) EInkKeyInk else stemColor.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.TouchApp,
                        contentDescription = stringResource(R.string.sensory_test_pad_label),
                        tint = if (p.isEInk) EInkStoneSurface else stemColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.sensory_test_pad_label),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = p.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.sensory_test_pad_hint),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 9.sp,
                        ),
                        color = p.textMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Stabilizer Space Test Keycap (0.72x pitch + bass)
        TestModifierKeycap(
            icon = Icons.Rounded.SpaceBar,
            label = "SPACE",
            contentDescription = "Test stabilized spacebar sound and haptic",
            testTag = "test_switch_space_pad",
            onClick = { onTestKey(KeySoundKind.SPACE) },
            modifier = Modifier.weight(0.55f),
        )

        // Enter / Typewriter Carriage Bell Test Keycap
        TestModifierKeycap(
            icon = Icons.AutoMirrored.Rounded.KeyboardReturn,
            label = if (profile == MechanicalSwitchProfile.TYPEWRITER) "BELL" else "ENTER",
            contentDescription = "Test Enter key sound and haptic",
            testTag = "test_switch_enter_pad",
            onClick = { onTestKey(KeySoundKind.ENTER) },
            modifier = Modifier.weight(0.55f),
        )
    }
}

@Composable
private fun TestModifierKeycap(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalStudioPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val offsetY by animateDpAsState(
        targetValue = if (pressed) 2.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "modTestPress",
    )

    Surface(
        modifier = modifier
            .height(50.dp)
            .minimumInteractiveComponentSize()
            .graphicsLayer { translationY = offsetY.toPx() }
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interaction,
                indication = androidx.compose.material3.ripple(color = p.accentPrimary),
                onClick = onClick,
            )
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        color = p.recessedSlot,
        border = BorderStroke(
            width = if (p.isEInk) 1.5.dp else 1.dp,
            color = if (p.isEInk) EInkInkBlack else CarbonBorder,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = p.accentPrimary,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = p.textSecondary,
                maxLines = 1,
            )
        }
    }
}
