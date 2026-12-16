package com.example.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.BuildConfig
import com.example.R
import com.example.UpdateUiState
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.LocalStudioPalette
import com.example.ui.theme.MetallicHighlight
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SolarOrange
import com.example.ui.theme.TitaniumWhite
import com.example.updater.GitHubReleaseUpdater
import com.example.updater.ReleaseInfo

@Composable
fun ReleaseUpdateDialog(
    release: ReleaseInfo,
    updateState: UpdateUiState,
    onInAppUpdate: () -> Unit,
    onBrowserDownload: () -> Unit,
    onGrantInstallPermission: () -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalStudioPalette.current
    val shape = RoundedCornerShape(22.dp)
    val borderStroke = if (p.isEInk) {
        BorderStroke(1.5.dp, p.borderPrimary)
    } else {
        BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(MetallicHighlight, p.borderPrimary)),
        )
    }

    Dialog(onDismissRequest = { if (!updateState.isDownloading) onDismiss() }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (p.isEInk) {
                        Modifier
                    } else {
                        Modifier.shadow(22.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                    }
                )
                .clip(shape)
                .testTag("release_update_dialog"),
            shape = shape,
            color = if (p.isEInk) p.cardSurface else Color(0xFF10131A),
            border = borderStroke,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        color = if (p.isEInk) p.recessedSlot else SolarOrange.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            width = if (p.isEInk) 1.5.dp else 1.dp,
                            color = if (p.isEInk) p.borderPrimary else SolarOrange.copy(alpha = 0.55f),
                        ),
                    ) {
                        Box(
                            modifier = Modifier.padding(8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NewReleases,
                                contentDescription = null,
                                tint = p.accentPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    val context = androidx.compose.ui.platform.LocalContext.current
                    val currentVersion = GitHubReleaseUpdater.normalizeVersionString(
                        GitHubReleaseUpdater.getInstalledVersionName(context)
                    )
                    val latestVersion = GitHubReleaseUpdater.normalizeVersionString(
                        release.cleanVersion.ifBlank { release.tagName }
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.updater_dialog_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = p.textPrimary,
                        )
                        Text(
                            text = "Current: v${currentVersion}  •  Latest: v${latestVersion}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = p.accentPrimary,
                        )
                    }
                }

                // Release notes box
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp, max = 180.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = p.recessedSlot,
                    border = BorderStroke(
                        width = if (p.isEInk) 1.5.dp else 1.dp,
                        color = p.borderPrimary,
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        Text(
                            text = "RELEASE NOTES",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 9.5.sp,
                                letterSpacing = 1.0.sp,
                            ),
                            color = p.textMuted,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = GitHubReleaseUpdater.formatReleaseNotes(release.releaseNotes),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                            ),
                            color = p.textPrimary,
                        )
                    }
                }

                if (updateState.isDownloading) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Downloading ${release.apkFileName}…",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.5.sp,
                                ),
                                color = p.textSecondary,
                            )
                            Text(
                                text = "${updateState.downloadProgress}%",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = p.accentPrimary,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (updateState.downloadProgress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = p.accentPrimary,
                            trackColor = p.recessedSlot,
                        )
                    }
                }

                if (updateState.needsInstallPermission) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = if (p.isEInk) p.recessedSlot else SolarOrange.copy(alpha = 0.14f),
                        border = BorderStroke(
                            width = if (p.isEInk) 1.5.dp else 1.dp,
                            color = p.accentPrimary,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Allow \"Install unknown apps\" permission for AstraKey to install the downloaded APK automatically.",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                color = p.textPrimary,
                            )
                            OutlinedButton(
                                onClick = onGrantInstallPermission,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("grant_install_permission_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.2.dp, p.accentPrimary),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Security,
                                    contentDescription = null,
                                    tint = p.accentPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.updater_grant_install_btn),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = p.accentPrimary,
                                )
                            }
                        }
                    }
                }

                if (!updateState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = updateState.errorMessage,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = p.accentPrimary,
                    )
                }

                // Option 1: Update Now (In-App)
                val hasApkAsset = !release.apkDownloadUrl.isNullOrBlank()
                val alreadyDownloaded = updateState.downloadedApkFile?.exists() == true
                if (hasApkAsset) {
                    Button(
                        onClick = onInAppUpdate,
                        enabled = !updateState.isDownloading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("update_in_app_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = if (p.isEInk) BorderStroke(1.5.dp, p.borderPrimary) else null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (p.isEInk) p.borderPrimary else SolarOrange,
                            contentColor = if (p.isEInk) p.cardSurface else Color(0xFF140700),
                            disabledContainerColor = p.recessedSlot,
                            disabledContentColor = p.textMuted,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (alreadyDownloaded) {
                                stringResource(R.string.updater_install_downloaded_btn)
                            } else {
                                stringResource(R.string.updater_in_app_btn)
                            },
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }

                // Option 2: Download on GitHub (Browser)
                OutlinedButton(
                    onClick = onBrowserDownload,
                    enabled = !updateState.isDownloading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("update_browser_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        width = if (p.isEInk) 1.5.dp else 1.dp,
                        color = if (p.isEInk) p.borderPrimary else SolarAmber.copy(alpha = 0.55f),
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = p.recessedSlot,
                        contentColor = p.textPrimary,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = p.accentPrimary,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.updater_browser_btn),
                        style = MaterialTheme.typography.labelLarge,
                        color = p.textPrimary,
                    )
                }

                // Dismiss: Later
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !updateState.isDownloading,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("update_later_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.updater_later_btn),
                            style = MaterialTheme.typography.labelLarge,
                            color = p.textSecondary,
                        )
                    }
                }
            }
        }
    }
}
