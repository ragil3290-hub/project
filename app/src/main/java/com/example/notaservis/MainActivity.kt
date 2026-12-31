package com.example.notaservis

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.example.notaservis.domain.ReceiptFormatters
import com.example.notaservis.domain.ServiceWarrantyChecker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.notaservis.data.model.StoreProfile
import com.example.notaservis.ui.AppTab
import com.example.notaservis.ui.MainUiState
import com.example.notaservis.ui.MainViewModel
import com.example.notaservis.ui.components.AppUpdateDialog
import com.example.notaservis.ui.components.CloudSyncStatus
import com.example.notaservis.ui.components.ReceiptPreviewPane
import com.example.notaservis.ui.components.StoreLogoBox
import com.example.notaservis.ui.screens.BookkeepingScreen
import com.example.notaservis.ui.screens.HistoryScreen
import com.example.notaservis.ui.screens.ReceiptEditorScreen
import com.example.notaservis.ui.screens.StoreSettingsScreen
import com.example.notaservis.ui.theme.AppColors
import com.example.notaservis.ui.theme.NotaServisTheme
import com.example.notaservis.util.AppUpdateChecker

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as NotaServisApp
        setContent {
            NotaServisTheme {
                val windowSizeClass = calculateWindowSizeClass(this)
                val isWideScreen = windowSizeClass.widthSizeClass != WindowWidthSizeClass.Compact
                val viewModel: MainViewModel = viewModel(
                    factory = MainViewModel.Factory(
                        repository = app.repository,
                        cloudAuthManager = app.cloudAuthManager,
                        cloudSyncRepository = app.cloudSyncRepository
                    )
                )
                NotaServisMainScreen(
                    viewModel = viewModel,
                    isWideScreen = isWideScreen
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotaServisMainScreen(
    viewModel: MainViewModel,
    isWideScreen: Boolean
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.attemptAutoSignIn(context)
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val pendingUpdate = uiState.availableUpdate
    if (uiState.showUpdateDialog && pendingUpdate != null) {
        AppUpdateDialog(
            updateInfo = pendingUpdate,
            onDismiss = { viewModel.dismissUpdateDialog() },
            onDownloadClick = {
                val opened = AppUpdateChecker.openUpdateUrl(context, pendingUpdate.downloadUrl)
                if (!opened) {
                    viewModel.showToast("Tidak dapat membuka tautan unduhan pembaruan.")
                }
            }
        )
    }

    val warrantyConflict = uiState.warrantyBlockConflict
    if (warrantyConflict != null) {
        val prev = warrantyConflict.matchedReceipt
        val unitLabel = prev.device.deviceType.trim().ifEmpty { "Unit Servis" }
        val customerLabel = prev.customerName.trim().ifEmpty { "Pelanggan Umum" }
        AlertDialog(
            onDismissRequest = { viewModel.dismissWarrantyBlockDialog() },
            icon = {
                Icon(
                    imageVector = Icons.Default.VerifiedUser,
                    contentDescription = "Masih masa garansi servis",
                    tint = AppColors.Red600
                )
            },
            title = {
                Text(
                    text = "Nota Tidak Dapat Dibuat",
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Unit dengan nomor seri (SN) ini masih dalam masa garansi servis (${ServiceWarrantyChecker.WARRANTY_DAYS} hari).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.Slate700
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AppColors.Emerald50
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "SN: ${warrantyConflict.normalizedSn}",
                                style = MaterialTheme.typography.labelMedium,
                                color = AppColors.Emerald800
                            )
                            Text(
                                text = "${prev.invoiceNumber} · $customerLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Slate900
                            )
                            Text(
                                text = "$unitLabel · Terbit: ${ReceiptFormatters.formatDateIndo(prev.date)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppColors.Slate700
                            )
                            Text(
                                text = "Kembali ${warrantyConflict.daysElapsed} hari · Sisa garansi ${warrantyConflict.remainingDays} hari (s/d ${ReceiptFormatters.formatDateIndo(warrantyConflict.warrantyUntilDate)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = AppColors.Emerald700
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissWarrantyBlockDialog()
                        viewModel.loadFromHistory(prev, openPreview = true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.Emerald700,
                        contentColor = Color.White
                    )
                ) {
                    Text("Lihat Nota Sebelumnya")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissWarrantyBlockDialog() }) {
                    Text("Tutup")
                }
            }
        )
    }

    if (uiState.activeTab != AppTab.EDITOR) {
        BackHandler {
            viewModel.selectTab(AppTab.EDITOR)
        }
    }

    val activeStoreName = uiState.store.name.trim().ifEmpty { StoreProfile.DEFAULT_NAME }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = AppColors.CanvasBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.White,
                        titleContentColor = AppColors.Slate900
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            StoreLogoBox(
                                logoPath = uiState.store.logoPath,
                                storeName = activeStoreName,
                                size = 38.dp
                            )

                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { viewModel.selectTab(AppTab.EDITOR) }
                            ) {
                                Text(
                                    text = activeStoreName,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (uiState.store.tagline.trim().isNotEmpty()) {
                                    Text(
                                        text = uiState.store.tagline.trim(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AppColors.Slate500,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        val cloudTint = when (syncState.status) {
                            CloudSyncStatus.SYNCED -> AppColors.Emerald700
                            CloudSyncStatus.SYNCING -> AppColors.Blue700
                            CloudSyncStatus.ERROR -> AppColors.Red700
                            CloudSyncStatus.SIGNED_OUT -> AppColors.Slate500
                        }
                        val cloudIcon = when (syncState.status) {
                            CloudSyncStatus.SYNCED -> Icons.Default.CloudDone
                            CloudSyncStatus.SYNCING -> Icons.Default.CloudSync
                            CloudSyncStatus.ERROR -> Icons.Default.ErrorOutline
                            CloudSyncStatus.SIGNED_OUT -> Icons.Default.CloudOff
                        }
                        val cloudDesc = when (syncState.status) {
                            CloudSyncStatus.SYNCED -> "Sinkron Google aktif"
                            CloudSyncStatus.SYNCING -> "Sedang menyinkronkan"
                            CloudSyncStatus.ERROR -> "Sinkronisasi perlu perhatian"
                            CloudSyncStatus.SIGNED_OUT -> "Hubungkan akun Google"
                        }
                        androidx.compose.material3.IconButton(
                            onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                            modifier = Modifier.testTag("topbar_sync_status_button")
                        ) {
                            Icon(
                                imageVector = cloudIcon,
                                contentDescription = cloudDesc,
                                tint = cloudTint,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Button(
                            onClick = { viewModel.createNewDraft() },
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .heightIn(min = 42.dp)
                                .testTag("new_receipt_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Blue700,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NoteAdd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Nota Baru",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                )
                HorizontalDivider(color = AppColors.Slate200)
            }
        },
        bottomBar = {
            if (!isWideScreen) {
                Column {
                    HorizontalDivider(color = AppColors.Slate200)
                    NavigationBar(
                        containerColor = Color.White,
                        tonalElevation = 0.dp
                    ) {
                        NavigationBarItem(
                            selected = uiState.activeTab == AppTab.EDITOR,
                            onClick = { viewModel.selectTab(AppTab.EDITOR) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeTab == AppTab.EDITOR) Icons.Filled.NoteAdd else Icons.Outlined.NoteAdd,
                                    contentDescription = "Buat Nota"
                                )
                            },
                            label = { Text("Buat Nota", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                            colors = navBarItemColors(),
                            modifier = Modifier.testTag("nav_editor_tab")
                        )
                        NavigationBarItem(
                            selected = uiState.activeTab == AppTab.PREVIEW,
                            onClick = { viewModel.selectTab(AppTab.PREVIEW) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeTab == AppTab.PREVIEW) Icons.Filled.Visibility else Icons.Outlined.Visibility,
                                    contentDescription = "Pratinjau"
                                )
                            },
                            label = { Text("Pratinjau", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                            colors = navBarItemColors(),
                            modifier = Modifier.testTag("nav_preview_tab")
                        )
                        NavigationBarItem(
                            selected = uiState.activeTab == AppTab.HISTORY,
                            onClick = { viewModel.selectTab(AppTab.HISTORY) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeTab == AppTab.HISTORY) Icons.Filled.History else Icons.Outlined.History,
                                    contentDescription = "Riwayat"
                                )
                            },
                            label = {
                                Text(
                                    "Riwayat (${uiState.history.size})",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = navBarItemColors(),
                            modifier = Modifier.testTag("nav_history_tab")
                        )
                        NavigationBarItem(
                            selected = uiState.activeTab == AppTab.BOOKKEEPING,
                            onClick = { viewModel.selectTab(AppTab.BOOKKEEPING) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeTab == AppTab.BOOKKEEPING) {
                                        Icons.Filled.AccountBalanceWallet
                                    } else {
                                        Icons.Outlined.AccountBalanceWallet
                                    },
                                    contentDescription = "Pembukuan"
                                )
                            },
                            label = { Text("Pembukuan", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                            colors = navBarItemColors(),
                            modifier = Modifier.testTag("nav_bookkeeping_tab")
                        )
                        NavigationBarItem(
                            selected = uiState.activeTab == AppTab.SETTINGS,
                            onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                            icon = {
                                Icon(
                                    imageVector = if (uiState.activeTab == AppTab.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                                    contentDescription = "Toko"
                                )
                            },
                            label = { Text("Toko", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                            colors = navBarItemColors(),
                            modifier = Modifier.testTag("nav_settings_tab")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = AppColors.Blue700)
            }
        } else if (isWideScreen) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavigationRail(
                    containerColor = Color.White,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    NavigationRailItem(
                        selected = uiState.activeTab == AppTab.EDITOR || uiState.activeTab == AppTab.PREVIEW,
                        onClick = { viewModel.selectTab(AppTab.EDITOR) },
                        icon = {
                            Icon(
                                imageVector = if (uiState.activeTab == AppTab.EDITOR) Icons.Filled.NoteAdd else Icons.Outlined.NoteAdd,
                                contentDescription = "Buat Nota"
                            )
                        },
                        label = { Text("Buat Nota") },
                        colors = navRailItemColors()
                    )
                    NavigationRailItem(
                        selected = uiState.activeTab == AppTab.HISTORY,
                        onClick = { viewModel.selectTab(AppTab.HISTORY) },
                        icon = {
                            Icon(
                                imageVector = if (uiState.activeTab == AppTab.HISTORY) Icons.Filled.History else Icons.Outlined.History,
                                contentDescription = "Riwayat"
                            )
                        },
                        label = { Text("Riwayat (${uiState.history.size})") },
                        colors = navRailItemColors()
                    )
                    NavigationRailItem(
                        selected = uiState.activeTab == AppTab.BOOKKEEPING,
                        onClick = { viewModel.selectTab(AppTab.BOOKKEEPING) },
                        icon = {
                            Icon(
                                imageVector = if (uiState.activeTab == AppTab.BOOKKEEPING) {
                                    Icons.Filled.AccountBalanceWallet
                                } else {
                                    Icons.Outlined.AccountBalanceWallet
                                },
                                contentDescription = "Pembukuan"
                            )
                        },
                        label = { Text("Pembukuan") },
                        colors = navRailItemColors()
                    )
                    NavigationRailItem(
                        selected = uiState.activeTab == AppTab.SETTINGS,
                        onClick = { viewModel.selectTab(AppTab.SETTINGS) },
                        icon = {
                            Icon(
                                imageVector = if (uiState.activeTab == AppTab.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                                contentDescription = "Toko"
                            )
                        },
                        label = { Text("Toko") },
                        colors = navRailItemColors()
                    )
                }
                VerticalDivider(color = AppColors.Slate200)

                Box(modifier = Modifier.weight(1f)) {
                    when (uiState.activeTab) {
                        AppTab.EDITOR, AppTab.PREVIEW -> {
                            Row(modifier = Modifier.fillMaxSize()) {
                                ReceiptEditorContent(
                                    uiState = uiState,
                                    viewModel = viewModel,
                                    ownerUid = syncState.user?.uid,
                                    showMobilePreviewButton = false,
                                    modifier = Modifier.weight(0.55f)
                                )
                                VerticalDivider(color = AppColors.Slate200)
                                ReceiptPreviewPane(
                                    receipt = uiState.draft,
                                    store = uiState.store,
                                    isSavedInHistory = uiState.isSavedInHistory,
                                    onSaveToHistory = { viewModel.saveCurrentDraftToHistory() },
                                    onNotify = { viewModel.showToast(it) },
                                    ownerUid = syncState.user?.uid,
                                    modifier = Modifier
                                        .weight(0.45f)
                                        .fillMaxHeight()
                                        .verticalScroll(rememberScrollState())
                                        .padding(16.dp),
                                    scrollable = false
                                )
                            }
                        }
                        AppTab.HISTORY -> {
                            HistoryScreen(
                                history = uiState.history,
                                store = uiState.store,
                                ownerUid = syncState.user?.uid,
                                onLoadReceipt = { rec, openPreview ->
                                    viewModel.loadFromHistory(rec, openPreview)
                                },
                                onUpdateServiceProgress = { id, status, note, eta, enabled ->
                                    viewModel.updateReceiptServiceProgress(id, status, note, eta, enabled)
                                },
                                onDeleteReceipt = { id -> viewModel.deleteFromHistory(id) },
                                onCreateNew = { viewModel.createNewDraft() },
                                onNotify = { viewModel.showToast(it) }
                            )
                        }
                        AppTab.BOOKKEEPING -> {
                            BookkeepingScreen(
                                receipts = uiState.history,
                                expenses = uiState.expenses,
                                store = uiState.store,
                                onAddExpense = { date, title, category, amount, notes ->
                                    viewModel.addExpense(date, title, category, amount, notes)
                                },
                                onDeleteExpense = { id -> viewModel.deleteExpense(id) },
                                onNotify = { viewModel.showToast(it) }
                            )
                        }
                        AppTab.SETTINGS -> {
                            StoreSettingsScreen(
                                store = uiState.store,
                                lastSavedAt = uiState.storeSavedAt,
                                syncState = syncState,
                                checkingUpdate = uiState.checkingUpdate,
                                availableUpdate = uiState.availableUpdate,
                                updateStatusMessage = uiState.updateStatusMessage,
                                updateCheckError = uiState.updateCheckError,
                                onStoreChange = { viewModel.updateStoreProfile(it) },
                                onResetDefault = { viewModel.resetStoreProfile() },
                                onGoogleSignIn = { viewModel.signInWithGoogle(context) },
                                onGoogleSyncNow = { viewModel.syncCloudNow() },
                                onGoogleSignOut = { viewModel.signOutGoogle() },
                                onCheckUpdate = { viewModel.checkForAppUpdate(context, silent = false) },
                                onDownloadUpdate = { info ->
                                    if (!AppUpdateChecker.openUpdateUrl(context, info.downloadUrl)) {
                                        viewModel.showToast("Tidak dapat membuka tautan unduhan pembaruan.")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (uiState.activeTab) {
                    AppTab.EDITOR -> {
                        ReceiptEditorContent(
                            uiState = uiState,
                            viewModel = viewModel,
                            ownerUid = syncState.user?.uid,
                            showMobilePreviewButton = true
                        )
                    }
                    AppTab.PREVIEW -> {
                        ReceiptPreviewPane(
                            receipt = uiState.draft,
                            store = uiState.store,
                            isSavedInHistory = uiState.isSavedInHistory,
                            onSaveToHistory = { viewModel.saveCurrentDraftToHistory() },
                            onNotify = { viewModel.showToast(it) },
                            ownerUid = syncState.user?.uid,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    AppTab.HISTORY -> {
                        HistoryScreen(
                            history = uiState.history,
                            store = uiState.store,
                            ownerUid = syncState.user?.uid,
                            onLoadReceipt = { rec, openPreview ->
                                viewModel.loadFromHistory(rec, openPreview)
                            },
                            onUpdateServiceProgress = { id, status, note, eta, enabled ->
                                viewModel.updateReceiptServiceProgress(id, status, note, eta, enabled)
                            },
                            onDeleteReceipt = { id -> viewModel.deleteFromHistory(id) },
                            onCreateNew = { viewModel.createNewDraft() },
                            onNotify = { viewModel.showToast(it) }
                        )
                    }
                    AppTab.BOOKKEEPING -> {
                        BookkeepingScreen(
                            receipts = uiState.history,
                            expenses = uiState.expenses,
                            store = uiState.store,
                            onAddExpense = { date, title, category, amount, notes ->
                                viewModel.addExpense(date, title, category, amount, notes)
                            },
                            onDeleteExpense = { id -> viewModel.deleteExpense(id) },
                            onNotify = { viewModel.showToast(it) }
                        )
                    }
                    AppTab.SETTINGS -> {
                        StoreSettingsScreen(
                            store = uiState.store,
                            lastSavedAt = uiState.storeSavedAt,
                            syncState = syncState,
                            checkingUpdate = uiState.checkingUpdate,
                            availableUpdate = uiState.availableUpdate,
                            updateStatusMessage = uiState.updateStatusMessage,
                            updateCheckError = uiState.updateCheckError,
                            onStoreChange = { viewModel.updateStoreProfile(it) },
                            onResetDefault = { viewModel.resetStoreProfile() },
                            onGoogleSignIn = { viewModel.signInWithGoogle(context) },
                            onGoogleSyncNow = { viewModel.syncCloudNow() },
                            onGoogleSignOut = { viewModel.signOutGoogle() },
                            onCheckUpdate = { viewModel.checkForAppUpdate(context, silent = false) },
                            onDownloadUpdate = { info ->
                                if (!AppUpdateChecker.openUpdateUrl(context, info.downloadUrl)) {
                                    viewModel.showToast("Tidak dapat membuka tautan unduhan pembaruan.")
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptEditorContent(
    uiState: MainUiState,
    viewModel: MainViewModel,
    ownerUid: String?,
    showMobilePreviewButton: Boolean,
    modifier: Modifier = Modifier
) {
    ReceiptEditorScreen(
        uiState = uiState,
        showMobilePreviewButton = showMobilePreviewButton,
        onInvoiceNumberChange = { viewModel.updateInvoiceNumber(it) },
        onRegenerateInvoice = { viewModel.regenerateInvoiceNumber() },
        onDateChange = { viewModel.updateDate(it) },
        onCustomerNameChange = { viewModel.updateCustomerName(it) },
        onCustomerPhoneChange = { viewModel.updateCustomerPhone(it) },
        onToggleDeviceSection = { viewModel.toggleDeviceSection() },
        onDeviceTypeChange = { value ->
            viewModel.updateDeviceDetails { it.copy(deviceType = value) }
        },
        onSerialNumberChange = { value ->
            viewModel.updateDeviceDetails { it.copy(serialNumber = value) }
        },
        onComplaintChange = { value ->
            viewModel.updateDeviceDetails { it.copy(complaint = value) }
        },
        onAccessoriesChange = { value ->
            viewModel.updateDeviceDetails { it.copy(accessories = value) }
        },
        onAddItem = { category -> viewModel.addItem(category) },
        onUpdateItem = { id, transform -> viewModel.updateItem(id, transform) },
        onRemoveItem = { id -> viewModel.removeItem(id) },
        onAmountPaidChange = { paid -> viewModel.updateAmountPaid(paid) },
        onSetFullPayment = { viewModel.setFullPayment() },
        onPaymentMethodChange = { method -> viewModel.updatePaymentMethod(method) },
        onPaymentStatusChange = { status -> viewModel.updatePaymentStatus(status) },
        onNotesChange = { notes -> viewModel.updateNotes(notes) },
        ownerUid = ownerUid,
        onServiceStatusChange = { status -> viewModel.updateServiceStatus(status) },
        onTechnicianNoteChange = { note -> viewModel.updateTechnicianNote(note) },
        onEstimatedFinishChange = { eta -> viewModel.updateEstimatedFinish(eta) },
        onTrackingEnabledChange = { enabled -> viewModel.updateTrackingEnabled(enabled) },
        onSaveToHistory = { viewModel.saveCurrentDraftToHistory() },
        onOpenWarrantyReceipt = { prevRec -> viewModel.loadFromHistory(prevRec, openPreview = true) },
        onOpenPreview = { viewModel.selectTab(AppTab.PREVIEW) },
        onNotify = { viewModel.showToast(it) },
        modifier = modifier
    )
}

@Composable
private fun navBarItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = AppColors.Blue700,
    selectedTextColor = AppColors.Blue700,
    indicatorColor = AppColors.Blue50,
    unselectedIconColor = AppColors.Slate600,
    unselectedTextColor = AppColors.Slate600
)

@Composable
private fun navRailItemColors() = NavigationRailItemDefaults.colors(
    selectedIconColor = AppColors.Blue700,
    selectedTextColor = AppColors.Blue700,
    indicatorColor = AppColors.Blue50,
    unselectedIconColor = AppColors.Slate600,
    unselectedTextColor = AppColors.Slate600
)
