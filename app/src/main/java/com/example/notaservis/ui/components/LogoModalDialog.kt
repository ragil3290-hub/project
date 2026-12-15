package com.example.notaservis.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.notaservis.ui.theme.AppColors
import com.example.notaservis.util.LogoStorage
import kotlinx.coroutines.launch

@Composable
fun LogoModalDialog(
    logoPath: String?,
    storeName: String,
    onDismiss: () -> Unit,
    onSaveLogoPath: (String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isProcessing by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessing = true
                errorMsg = null
                runCatching {
                    LogoStorage.saveLogoFromUri(context, uri)
                }.onSuccess { savedPath ->
                    onSaveLogoPath(savedPath)
                    onDismiss()
                }.onFailure { err ->
                    errorMsg = err.message ?: "Gagal memproses gambar logo."
                }
                isProcessing = false
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, AppColors.Slate200),
            shadowElevation = 8.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AppColors.Blue50,
                            border = BorderStroke(1.dp, AppColors.Blue100),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = AppColors.Blue700,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Ubah Logo Toko",
                                style = MaterialTheme.typography.titleSmall,
                                color = AppColors.Slate900
                            )
                            Text(
                                text = "Tampil di header aplikasi, nota, dan file PDF",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Slate500
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Tutup modal logo",
                            tint = AppColors.Slate500
                        )
                    }
                }

                HorizontalDivider(color = AppColors.Slate200)

                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = AppColors.Slate50,
                        border = BorderStroke(1.dp, AppColors.Slate200)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StoreLogoBox(
                                logoPath = logoPath,
                                storeName = storeName,
                                size = 60.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "LOGO AKTIF",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AppColors.Slate500
                                )
                                Text(
                                    text = storeName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = AppColors.Slate900
                                )
                                Text(
                                    text = if (!logoPath.isNullOrBlank()) {
                                        "Menggunakan logo kustom toko"
                                    } else {
                                        "Menggunakan logo default aplikasi"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AppColors.Slate500
                                )
                            }
                        }
                    }

                    if (errorMsg != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AppColors.Red50,
                            border = BorderStroke(1.dp, AppColors.Red200)
                        ) {
                            Text(
                                text = errorMsg!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Red700,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isProcessing,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("modal_pick_logo_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Blue700,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isProcessing) "Memproses..." else "Pilih Gambar Logo",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        if (!logoPath.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = {
                                    LogoStorage.deleteLogo(context, logoPath)
                                    onSaveLogoPath(null)
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("modal_reset_logo_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, AppColors.Slate200)
                            ) {
                                Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    Text(
                        text = "Format didukung: PNG, JPG, atau WebP. Gambar otomatis disesuaikan ukurannya agar ringan dan tersimpan di perangkat Anda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.Slate500
                    )
                }
            }
        }
    }
}
