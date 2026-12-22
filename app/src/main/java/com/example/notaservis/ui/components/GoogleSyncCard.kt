package com.example.notaservis.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.notaservis.data.remote.GoogleAccountInfo
import com.example.notaservis.ui.theme.AppColors
import com.example.notaservis.ui.theme.JetBrainsMonoFamily

enum class CloudSyncStatus {
    SIGNED_OUT,
    SYNCING,
    SYNCED,
    ERROR
}

data class CloudSyncUiState(
    val user: GoogleAccountInfo? = null,
    val status: CloudSyncStatus = CloudSyncStatus.SIGNED_OUT,
    val lastSyncedAt: String? = null,
    val message: String? = null,
    val authBusy: Boolean = false
)

@Composable
fun GoogleSyncCard(
    syncState: CloudSyncUiState,
    onSignInClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSignedIn = syncState.user != null
    val statusColor = when (syncState.status) {
        CloudSyncStatus.SYNCED -> AppColors.Emerald700
        CloudSyncStatus.SYNCING -> AppColors.Blue700
        CloudSyncStatus.ERROR -> AppColors.Red700
        CloudSyncStatus.SIGNED_OUT -> AppColors.Slate600
    }
    val statusBg = when (syncState.status) {
        CloudSyncStatus.SYNCED -> AppColors.Emerald50
        CloudSyncStatus.SYNCING -> AppColors.Blue50
        CloudSyncStatus.ERROR -> AppColors.Red50
        CloudSyncStatus.SIGNED_OUT -> AppColors.Slate50
    }
    val statusBorder = when (syncState.status) {
        CloudSyncStatus.SYNCED -> AppColors.Emerald200
        CloudSyncStatus.SYNCING -> AppColors.Blue200
        CloudSyncStatus.ERROR -> AppColors.Red200
        CloudSyncStatus.SIGNED_OUT -> AppColors.Slate200
    }
    val statusLabel = when (syncState.status) {
        CloudSyncStatus.SYNCED -> if (syncState.lastSyncedAt != null) "Sinkron · ${syncState.lastSyncedAt}" else "Terhubung"
        CloudSyncStatus.SYNCING -> "Menyinkronkan..."
        CloudSyncStatus.ERROR -> "Gagal Sinkron"
        CloudSyncStatus.SIGNED_OUT -> "Lokal Saja"
    }
    val statusIcon = when (syncState.status) {
        CloudSyncStatus.SYNCED -> Icons.Default.CloudDone
        CloudSyncStatus.SYNCING -> Icons.Default.CloudSync
        CloudSyncStatus.ERROR -> Icons.Default.ErrorOutline
        CloudSyncStatus.SIGNED_OUT -> Icons.Default.CloudOff
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AppColors.Slate200),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = statusLabel,
                        tint = statusColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Sinkronisasi Akun Google",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = AppColors.Slate900
                        )
                        Text(
                            text = "Sinkron real-time antara Android & PC",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Slate500
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = statusBg,
                    border = BorderStroke(1.dp, statusBorder)
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = if (syncState.lastSyncedAt != null) JetBrainsMonoFamily else MaterialTheme.typography.labelSmall.fontFamily
                        ),
                        color = statusColor,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (isSignedIn && syncState.user != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AppColors.Slate50,
                    border = BorderStroke(1.dp, AppColors.Slate200)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = "Akun Google",
                            tint = AppColors.Blue700,
                            modifier = Modifier.size(34.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = syncState.user.displayName?.takeIf { it.isNotBlank() } ?: "Akun Google Terhubung",
                                style = MaterialTheme.typography.labelLarge,
                                color = AppColors.Slate900,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = syncState.user.email ?: "Terverifikasi",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Slate600,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "Masuk dengan akun Google untuk mencadangkan riwayat nota, pembukuan pengeluaran, dan profil toko secara otomatis. Data tetap aman tersimpan di perangkat saat offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Slate600
                )
            }

            if (!syncState.message.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (syncState.status == CloudSyncStatus.ERROR) AppColors.Red50 else AppColors.Blue50,
                    border = BorderStroke(
                        1.dp,
                        if (syncState.status == CloudSyncStatus.ERROR) AppColors.Red200 else AppColors.Blue200
                    )
                ) {
                    Text(
                        text = syncState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (syncState.status == CloudSyncStatus.ERROR) AppColors.Red700 else AppColors.Blue800,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    )
                }
            }

            if (!isSignedIn) {
                Button(
                    onClick = onSignInClick,
                    enabled = !syncState.authBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("google_sign_in_button"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.Blue700,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    if (syncState.authBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Menghubungkan...", style = MaterialTheme.typography.labelLarge)
                    } else {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Hubungkan Akun Google", style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onSyncNowClick,
                        enabled = !syncState.authBusy && syncState.status != CloudSyncStatus.SYNCING,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("sync_now_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppColors.Blue700,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        if (syncState.status == CloudSyncStatus.SYNCING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sinkron...", style = MaterialTheme.typography.labelMedium)
                        } else {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sinkron Sekarang", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    OutlinedButton(
                        onClick = onSignOutClick,
                        enabled = !syncState.authBusy,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("google_sign_out_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AppColors.Slate200),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = AppColors.Slate50,
                            contentColor = AppColors.Slate700
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Keluar akun Google",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Keluar", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
