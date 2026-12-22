package com.example.notaservis.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.notaservis.R
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.domain.ReceiptFormatters
import com.example.notaservis.ui.components.CloudSyncUiState
import com.example.notaservis.ui.components.GoogleSyncCard
import com.example.notaservis.ui.components.StoreLogoBox
import com.example.notaservis.ui.theme.AppColors
import com.example.notaservis.ui.theme.JetBrainsMonoFamily
import com.example.notaservis.util.AppUpdateChecker
import com.example.notaservis.util.AppUpdateInfo
import com.example.notaservis.util.LogoStorage
import kotlinx.coroutines.launch

@Composable
fun StoreSettingsScreen(
    store: StoreProfile,
    lastSavedAt: String?,
    syncState: CloudSyncUiState,
    checkingUpdate: Boolean,
    availableUpdate: AppUpdateInfo?,
    updateStatusMessage: String?,
    updateCheckError: Boolean,
    onStoreChange: (StoreProfile) -> Unit,
    onResetDefault: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onGoogleSyncNow: () -> Unit,
    onGoogleSignOut: () -> Unit,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: (AppUpdateInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installedVersion = remember(context) { AppUpdateChecker.getInstalledVersion(context) }
    var uploadingLogo by remember { mutableStateOf(false) }
    var logoError by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                uploadingLogo = true
                logoError = null
                runCatching {
                    LogoStorage.saveLogoFromUri(context, uri)
                }.onSuccess { path ->
                    onStoreChange(store.copy(logoPath = path))
                }.onFailure { err ->
                    logoError = err.message ?: "Gagal memproses gambar logo."
                }
                uploadingLogo = false
            }
        }
    }

    val activeName = store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Storefront Banner with Asymmetric Overlapping Logo
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, AppColors.Slate200),
            shadowElevation = 2.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_workshop_banner_1797354725367),
                        contentDescription = "Banner Identitas Toko",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        AppColors.Slate900.copy(alpha = 0.25f),
                                        AppColors.Slate900.copy(alpha = 0.78f)
                                    )
                                )
                            )
                    )

                    if (lastSavedAt != null) {
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp),
                            shape = RoundedCornerShape(999.dp),
                            color = AppColors.Emerald700.copy(alpha = 0.92f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Tersimpan · $lastSavedAt",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 100.dp, end = 16.dp, bottom = 12.dp)
                    ) {
                        Text(
                            text = "IDENTITAS TOKO & GARANSI",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.7.sp
                            ),
                            color = AppColors.Sky400
                        )
                        Text(
                            text = activeName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (store.tagline.trim().isNotEmpty()) {
                            Text(
                                text = store.tagline.trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.offset(y = (-34).dp)) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            shadowElevation = 4.dp,
                            color = Color.White
                        ) {
                            StoreLogoBox(
                                logoPath = store.logoPath,
                                storeName = activeName,
                                size = 72.dp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (store.whatsapp.trim().isNotEmpty()) {
                                "WA: ${store.whatsapp.trim()}"
                            } else {
                                "Nomor WhatsApp belum diisi"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFamily
                            ),
                            color = AppColors.Slate700
                        )
                        Text(
                            text = "Perubahan otomatis tersimpan dan tampil pada header nota & PDF.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Slate500
                        )
                    }
                }
            }
        }

        // Google Account Cloud Sync Card (Android & PC)
        GoogleSyncCard(
            syncState = syncState,
            onSignInClick = onGoogleSignIn,
            onSyncNowClick = onGoogleSyncNow,
            onSignOutClick = onGoogleSignOut
        )

        // Logo & Form Settings Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(1.dp, AppColors.Slate200),
            shadowElevation = 1.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AppColors.Slate50,
                    border = BorderStroke(1.dp, AppColors.Slate200)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = null,
                                tint = AppColors.Blue700,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Logo Toko (Header & Nota)",
                                style = MaterialTheme.typography.titleSmall,
                                color = AppColors.Slate900
                            )
                        }
                        Text(
                            text = if (!store.logoPath.isNullOrBlank()) {
                                "Logo kustom aktif pada header aplikasi, struk, dan file PDF."
                            } else {
                                "Saat ini memakai logo default. Pilih gambar PNG/JPG untuk mengubah."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Slate500
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !uploadingLogo,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_upload_logo_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AppColors.Blue700,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (uploadingLogo) "Memproses..." else "Ubah Logo",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            if (!store.logoPath.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        LogoStorage.deleteLogo(context, store.logoPath)
                                        onStoreChange(store.copy(logoPath = null))
                                    },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_remove_logo_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, AppColors.Slate200),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = Color.White,
                                        contentColor = AppColors.Slate700
                                    )
                                ) {
                                    Text("Hapus Logo", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        if (logoError != null) {
                            Text(
                                text = logoError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Red700
                            )
                        }
                    }
                }

                EditorTextField(
                    label = "Nama Toko / Usaha",
                    value = store.name,
                    onValueChange = { onStoreChange(store.copy(name = it)) },
                    placeholder = "Contoh: Huda Instink Comp",
                    modifier = Modifier.testTag("store_name_input")
                )

                EditorTextField(
                    label = "Subjudul / Layanan Toko",
                    value = store.tagline,
                    onValueChange = { onStoreChange(store.copy(tagline = it)) },
                    placeholder = "Contoh: Servis Laptop, Komputer & Printer",
                    modifier = Modifier.testTag("store_tagline_input")
                )

                EditorTextField(
                    label = "Nomor WhatsApp Toko",
                    value = store.whatsapp,
                    onValueChange = { onStoreChange(store.copy(whatsapp = it)) },
                    placeholder = "Contoh: 081359296780",
                    monospace = true,
                    keyboardType = KeyboardType.Phone,
                    modifier = Modifier.testTag("store_whatsapp_input")
                )

                EditorTextField(
                    label = "Alamat Lengkap Toko",
                    value = store.address,
                    onValueChange = { onStoreChange(store.copy(address = it)) },
                    placeholder = "Contoh: Dsn. Jati RT.001 RW.002 Ngampel Ngusikan Jombang",
                    minLines = 2,
                    singleLine = false,
                    modifier = Modifier.testTag("store_address_input")
                )

                // Store Bank Account Section (Rekening Toko)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AppColors.Slate50,
                    border = BorderStroke(1.dp, AppColors.Slate200)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalance,
                                contentDescription = null,
                                tint = AppColors.Blue700,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Rekening Bank Toko (Pembayaran Transfer)",
                                style = MaterialTheme.typography.titleSmall,
                                color = AppColors.Slate900
                            )
                        }
                        Text(
                            text = if (store.hasBankAccount()) {
                                "Aktif: ${ReceiptFormatters.formatStoreBankAccount(store)}. Muncul otomatis di nota cetak saat memilih metode Transfer."
                            } else {
                                "Isi rekening bank/e-wallet toko agar otomatis tampil di nota cetak ketika pelanggan membayar via Transfer."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.Slate500
                        )

                        EditorTextField(
                            label = "Nama Bank / E-Wallet",
                            value = store.bankName,
                            onValueChange = { onStoreChange(store.copy(bankName = it)) },
                            placeholder = "Contoh: BCA / BRI / Mandiri",
                            fillWhite = true,
                            modifier = Modifier.testTag("store_bank_name_input")
                        )

                        EditorTextField(
                            label = "Nomor Rekening",
                            value = store.bankAccountNumber,
                            onValueChange = { onStoreChange(store.copy(bankAccountNumber = it)) },
                            placeholder = "Contoh: 1234567890",
                            monospace = true,
                            keyboardType = KeyboardType.Number,
                            fillWhite = true,
                            modifier = Modifier.testTag("store_bank_number_input")
                        )

                        EditorTextField(
                            label = "Atas Nama Rekening",
                            value = store.bankAccountHolder,
                            onValueChange = { onStoreChange(store.copy(bankAccountHolder = it)) },
                            placeholder = "Contoh: Huda Instink Comp",
                            fillWhite = true,
                            modifier = Modifier.testTag("store_bank_holder_input")
                        )
                    }
                }

                EditorTextField(
                    label = "Catatan Garansi (Tampil di Bagian Bawah Nota)",
                    value = store.warrantyNote,
                    onValueChange = { onStoreChange(store.copy(warrantyNote = it)) },
                    placeholder = "Tuliskan ketentuan garansi servis, masa klaim, dan aturan pengambilan unit...",
                    minLines = 3,
                    singleLine = false,
                    modifier = Modifier.testTag("store_warranty_input")
                )

                HorizontalDivider(color = AppColors.Slate200)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Data tersimpan secara lokal di perangkat Anda.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.Slate500,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            LogoStorage.deleteLogo(context, store.logoPath)
                            onResetDefault()
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("reset_store_default_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AppColors.Slate200),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = AppColors.Slate50,
                            contentColor = AppColors.Slate700
                        )
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset Default", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // GitHub App Update Checker Card
        Surface(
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = AppColors.Blue700,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Pembaruan Aplikasi (GitHub)",
                                style = MaterialTheme.typography.titleSmall,
                                color = AppColors.Slate900
                            )
                            Text(
                                text = "Versi terpasang: v${installedVersion.versionName} (Build ${installedVersion.versionCode})",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = JetBrainsMonoFamily
                                ),
                                color = AppColors.Slate500
                            )
                        }
                    }
                }

                EditorTextField(
                    label = "Repositori GitHub (owner/repo)",
                    value = store.githubRepo,
                    onValueChange = { onStoreChange(store.copy(githubRepo = it)) },
                    placeholder = StoreProfile.DEFAULT_GITHUB_REPO,
                    monospace = true,
                    modifier = Modifier.testTag("github_repo_input")
                )

                if (!updateStatusMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            updateCheckError -> AppColors.Red50
                            availableUpdate != null -> AppColors.Blue50
                            else -> AppColors.Emerald50
                        },
                        border = BorderStroke(
                            1.dp,
                            when {
                                updateCheckError -> AppColors.Red200
                                availableUpdate != null -> AppColors.Blue200
                                else -> AppColors.Emerald200
                            }
                        )
                    ) {
                        Text(
                            text = updateStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = when {
                                updateCheckError -> AppColors.Red700
                                availableUpdate != null -> AppColors.Blue800
                                else -> AppColors.Emerald800
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onCheckUpdate,
                        enabled = !checkingUpdate,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("check_update_button"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AppColors.Blue200),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = AppColors.Blue50,
                            contentColor = AppColors.Blue700
                        )
                    ) {
                        if (checkingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = AppColors.Blue700
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Memeriksa...", style = MaterialTheme.typography.labelMedium)
                        } else {
                            Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Cek Pembaruan", style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    if (availableUpdate != null) {
                        Button(
                            onClick = { onDownloadUpdate(availableUpdate) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_download_update_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Blue700,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Unduh v${availableUpdate.latestVersionName}",
                                style = MaterialTheme.typography.labelMedium,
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
