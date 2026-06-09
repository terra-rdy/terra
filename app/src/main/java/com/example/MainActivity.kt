package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.ActivityLog
import com.example.data.Lead
import com.example.data.SalesAgent
import com.example.ui.LeadsViewModel
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: LeadsViewModel by viewModels()

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            Toast.makeText(this, "Izin Notifikasi Aktif", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, "Izin Notifikasi Ditolak. Notifikasi fisik tidak akan muncul.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Handle intent on launch (if app is opened via system notification click)
        handleNotificationIntent(intent)

        // Request notification permission for Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            MyApplicationTheme {
                MainLayout(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        val leadId = intent?.getIntExtra("LEAD_ID", -1) ?: -1
        if (leadId != -1) {
            viewModel.selectLead(leadId)
            viewModel.setTab("PENDING") // Default to view details helper if tapped
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainLayout(viewModel: LeadsViewModel) {
    val isLoggedIn by viewModel.isLoggedIn.collectAsState()
    val loggedInRole by viewModel.loggedInRole.collectAsState()
    val loggedInAgentName by viewModel.loggedInAgentName.collectAsState()
    val currentTab by viewModel.currentTab.collectAsState()
    val selectedLeadId by viewModel.selectedLeadId.collectAsState()
    val headsUpNotification by viewModel.headsUpNotification.collectAsState()
    val leads by viewModel.allLeads.collectAsState()
    val logs by viewModel.allLogs.collectAsState()
    val salesAgents by viewModel.allSalesAgents.collectAsState()

    var showExportDialogText by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    if (!isLoggedIn) {
        PortalLoginScreen(viewModel = viewModel, salesAgents = salesAgents)
        return
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("main_scaffold"),
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        ) {}
                        Column {
                            Text(
                                "Leads Push",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Distribusi Real-Time",
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                            )
                        }
                    }
                },
                actions = {
                    // Profile role display pill
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (loggedInRole == "ADMIN") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = if (loggedInRole == "ADMIN") Icons.Default.AdminPanelSettings else Icons.Default.SupportAgent,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (loggedInRole == "ADMIN") MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = loggedInAgentName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (loggedInRole == "ADMIN") MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    // Logout Button
                    IconButton(
                        onClick = { viewModel.logout() },
                        modifier = Modifier.testTag("logout_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Logout,
                            contentDescription = "Keluar dari Profil",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(3.dp)
                )
            )
        },
        bottomBar = {
            NavigationBar(
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .testTag("bottom_nav")
            ) {
                if (loggedInRole == "ADMIN") {
                    // ADMIN NAVIGATION TABS
                    NavigationBarItem(
                        selected = currentTab == "REPORT" && selectedLeadId == null,
                        onClick = {
                            viewModel.selectLead(null)
                            viewModel.setTab("REPORT")
                        },
                        icon = { Icon(Icons.Default.Assessment, contentDescription = "Laporan") },
                        label = { Text("Laporan", fontSize = 11.sp) },
                        modifier = Modifier.testTag("nav_report")
                    )
                    NavigationBarItem(
                        selected = currentTab == "SEND_LEADS" && selectedLeadId == null,
                        onClick = {
                            viewModel.selectLead(null)
                            viewModel.setTab("SEND_LEADS")
                        },
                        icon = { Icon(Icons.Default.Send, contentDescription = "Kirim") },
                        label = { Text("Kirim", fontSize = 11.sp) },
                        modifier = Modifier.testTag("nav_send_leads")
                    )
                    NavigationBarItem(
                        selected = currentTab == "SETTINGS_SALES" && selectedLeadId == null,
                        onClick = {
                            viewModel.selectLead(null)
                            viewModel.setTab("SETTINGS_SALES")
                        },
                        icon = { Icon(Icons.Default.People, contentDescription = "Pengaturan Sales") },
                        label = { Text("Sales", fontSize = 11.sp) },
                        modifier = Modifier.testTag("nav_settings_sales")
                    )
                    NavigationBarItem(
                        selected = currentTab == "HISTORY" && selectedLeadId == null,
                        onClick = {
                            viewModel.selectLead(null)
                            viewModel.setTab("HISTORY")
                        },
                        icon = { Icon(Icons.Default.History, contentDescription = "Logs") },
                        label = { Text("Logs", fontSize = 11.sp) },
                        modifier = Modifier.testTag("nav_history_admin")
                    )
                } else {
                    // SALES NAVIGATION TABS
                    NavigationBarItem(
                        selected = currentTab == "PENDING" && selectedLeadId == null,
                        onClick = {
                            viewModel.selectLead(null)
                            viewModel.setTab("PENDING")
                        },
                        icon = { Icon(Icons.Default.Bolt, contentDescription = "Pending") },
                        label = { Text("Pending", fontSize = 11.sp) },
                        modifier = Modifier.testTag("nav_pending")
                    )
                    NavigationBarItem(
                        selected = currentTab == "ACCEPTED" && selectedLeadId == null,
                        onClick = {
                            viewModel.selectLead(null)
                            viewModel.setTab("ACCEPTED")
                        },
                        icon = { Icon(Icons.Default.TaskAlt, contentDescription = "Accepted") },
                        label = { Text("Accepted", fontSize = 11.sp) },
                        modifier = Modifier.testTag("nav_accepted")
                    )
                    NavigationBarItem(
                        selected = currentTab == "DATABANK" && selectedLeadId == null,
                        onClick = {
                            viewModel.selectLead(null)
                            viewModel.setTab("DATABANK")
                        },
                        icon = { Icon(Icons.Default.Dns, contentDescription = "Data Bank") },
                        label = { Text("Data Bank", fontSize = 11.sp) },
                        modifier = Modifier.testTag("nav_databank")
                    )
                    NavigationBarItem(
                        selected = currentTab == "HISTORY" && selectedLeadId == null,
                        onClick = {
                            viewModel.selectLead(null)
                            viewModel.setTab("HISTORY")
                        },
                        icon = { Icon(Icons.Default.History, contentDescription = "History") },
                        label = { Text("Logs", fontSize = 11.sp) },
                        modifier = Modifier.testTag("nav_history")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (selectedLeadId != null) {
                    LeadDetailView(
                        leadId = selectedLeadId!!,
                        viewModel = viewModel,
                        activeSales = loggedInAgentName,
                        onBack = { viewModel.selectLead(null) }
                    )
                } else {
                    when (currentTab) {
                        // SALES SCREENS
                        "PENDING" -> PendingDashboard(
                            leads = leads.filter { it.status == "PENDING" },
                            onAccept = { leadId -> viewModel.acceptLead(leadId, loggedInAgentName) },
                            onSelect = { leadId -> viewModel.selectLead(leadId) }
                        )
                        "ACCEPTED" -> AcceptedDashboard(
                            leads = leads.filter { it.status == "ACCEPTED" && it.claimedBy == loggedInAgentName },
                            onSelect = { leadId -> viewModel.selectLead(leadId) }
                        )
                        "DATABANK" -> DataBankDashboard(
                            leads = leads.filter { it.status == "DATABANK" },
                            onClaim = { leadId -> viewModel.claimFromDataBank(leadId, loggedInAgentName) },
                            onSelect = { leadId -> viewModel.selectLead(leadId) }
                        )

                        // SHARED LOG ROUTE
                        "HISTORY" -> HistoryLogsDashboard(
                            logs = logs,
                            onClear = { viewModel.clearDatabase() }
                        )

                        // ADMIN ONLY SCREENS
                        "REPORT" -> AdminReportDashboard(
                            leads = leads,
                            salesAgents = salesAgents,
                            onTriggerExport = {
                                val csvText = viewModel.generateExcelCSV()
                                showExportDialogText = csvText
                            }
                        )
                        "SEND_LEADS" -> AdminSendLeadsScreen(
                            viewModel = viewModel
                        )
                        "SETTINGS_SALES" -> AdminSettingsSalesScreen(
                            salesAgents = salesAgents,
                            viewModel = viewModel
                        )
                    }
                }
            }

            // Real-Time In-App HUD Push Notification Card (Sales Active Window overlay)
            if (loggedInRole == "SALES") {
                AnimatedVisibility(
                    visible = headsUpNotification != null,
                    enter = slideInVertically(
                        initialOffsetY = { -it },
                        animationSpec = tween(durationMillis = 350)
                    ) + fadeIn(),
                    exit = slideOutVertically(
                        targetOffsetY = { -it },
                        animationSpec = tween(durationMillis = 300)
                    ) + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(16.dp)
                        .fillMaxWidth()
                ) {
                    headsUpNotification?.let { lead ->
                        InAppHeadsUpCard(
                            lead = lead,
                            onAccept = {
                                viewModel.acceptLead(lead.id, loggedInAgentName)
                            },
                            onDismiss = {
                                viewModel.dismissHeadsUp()
                            }
                        )
                    }
                }
            }

            // Excel CSV Exporter Dialog
            if (showExportDialogText != null) {
                AlertDialog(
                    onDismissRequest = { showExportDialogText = null },
                    icon = { Icon(Icons.Default.FileDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    title = { Text("Laporan Berhasil Diekspor!", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Format tabel Semicolon-Separated CSV (Sangat kompatibel langsung dengan Microsoft Excel & Google Sheets).",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 200.dp)
                            ) {
                                LazyColumn(contentPadding = PaddingValues(8.dp)) {
                                    item {
                                        Text(
                                            text = showExportDialogText ?: "",
                                            fontSize = 9.sp,
                                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Laporan LeadsPush CSV", showExportDialogText)
                                clipboardManager.setPrimaryClip(clip)
                                Toast.makeText(context, "Salin ke Clipboard Sukses!", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text("Salin Konten Excel CSV")
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = {
                                try {
                                    val sendIntent = Intent().apply {
                                        action = Intent.ACTION_SEND
                                        putExtra(Intent.EXTRA_TEXT, showExportDialogText)
                                        type = "text/plain"
                                    }
                                    val shareIntent = Intent.createChooser(sendIntent, "Simpan/Kirim Laporan Leads:")
                                    context.startActivity(shareIntent)
                                } catch (_: Exception) {}
                                showExportDialogText = null
                            }
                        ) {
                            Text("Bagikan Laporan")
                        }
                    }
                )
            }
        }
    }
}

// ----------------------------------------------------
// PORTAL LOGIN COMPONENT
// ----------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortalLoginScreen(
    viewModel: LeadsViewModel,
    salesAgents: List<SalesAgent>
) {
    var selectedRoleTab by remember { mutableStateOf("SALES") } // SALES or ADMIN
    var selectedSalesAgent by remember { mutableStateOf<SalesAgent?>(null) }
    var salesPasswordText by remember { mutableStateOf("") }
    var adminUsernameText by remember { mutableStateOf("") }
    var adminPasswordText by remember { mutableStateOf("") }

    var isPasswordVisible by remember { mutableStateOf(false) }
    var errorBannerText by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    // Set first available sales agent if list finishes loading
    LaunchedEffect(salesAgents) {
        if (selectedSalesAgent == null && salesAgents.isNotEmpty()) {
            selectedSalesAgent = salesAgents.firstOrNull { it.isActive } ?: salesAgents.first()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Elegant Visual Header
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Campaign,
                        contentDescription = null,
                        modifier = Modifier.size(36.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Leads Push Portal",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )

            Text(
                text = "Diseminasi Data Prospek Real-Time & Efisiensi Tim Penjualan",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Role selector tab
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                SegmentedButton(
                    selected = selectedRoleTab == "SALES",
                    onClick = {
                        selectedRoleTab = "SALES"
                        errorBannerText = null
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.SupportAgent, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Akun Sales", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                SegmentedButton(
                    selected = selectedRoleTab == "ADMIN",
                    onClick = {
                        selectedRoleTab = "ADMIN"
                        errorBannerText = null
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Akun Admin", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Display login banner error if any
                    AnimatedVisibility(visible = errorBannerText != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                                Text(
                                    text = errorBannerText ?: "",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (selectedRoleTab == "SALES") {
                        // SALES FORM LAYOUT
                        Text(
                            text = "Silakan pilih akun Sales Agent Anda & ketik sandi keamanan untuk masuk:",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Render beautiful selectable list chips of sales agents
                        Text(
                            text = "Daftar Tim Penjualan Aktif:",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary
                        )

                        if (salesAgents.isEmpty()) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "Belum ada Akun Sales Terdaftar. Silakan hubungi Admin untuk didaftarkan terlebih dahulu.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            // Column list of chips
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                salesAgents.forEach { agent ->
                                    val isSelected = selectedSalesAgent?.id == agent.id
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                selectedSalesAgent = agent
                                                errorBannerText = null
                                            },
                                        border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (agent.isActive) Icons.Default.Person else Icons.Default.PersonOff,
                                                contentDescription = null,
                                                tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = agent.name,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = if (agent.isActive) "Status: Aktif" else "Status: Non-aktif (Ditangguhkan)",
                                                    fontSize = 11.sp,
                                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Sales Password Input
                        OutlinedTextField(
                            value = salesPasswordText,
                            onValueChange = {
                                salesPasswordText = it
                                errorBannerText = null
                            },
                            label = { Text("Kata Sandi Akun Sales") },
                            placeholder = { Text("Masukkan Sandi (Budi/Andi cth: 1234)") },
                            visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                    Icon(
                                        imageVector = if (isPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = "Sembunyikan/Tampilkan Sandi"
                                    )
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sales_password_input")
                        )

                        // Login trigger Button
                        Button(
                            onClick = {
                                viewModel.attemptLogin(
                                    roleType = "SALES",
                                    selectAgent = selectedSalesAgent,
                                    adminUser = "",
                                    adminPass = "",
                                    typedPass = salesPasswordText,
                                    onResponse = { isSuccess, msg ->
                                        if (isSuccess) {
                                            salesPasswordText = ""
                                        } else {
                                            errorBannerText = msg
                                        }
                                    }
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("login_sales_button")
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Login, contentDescription = null)
                                Text("Masuk sebagai Agen Sales", fontWeight = FontWeight.Black)
                            }
                        }

                    } else {
                        // ADMIN FORM LAYOUT
                        Text(
                            text = "Silakan masukkan username dan sandi Administrator untuk mengakses dashboard penugasan, laporan, & pengaturan sales:",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = adminUsernameText,
                            onValueChange = {
                                adminUsernameText = it
                                errorBannerText = null
                            },
                            label = { Text("Nama Pengguna Admin") },
                            placeholder = { Text("Ketik: admin") },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("admin_username_input")
                        )

                        OutlinedTextField(
                            value = adminPasswordText,
                            onValueChange = {
                                adminPasswordText = it
                                errorBannerText = null
                            },
                            label = { Text("Sandi Keamanan Admin") },
                            placeholder = { Text("Ketik: admin") },
                            visualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                    Icon(
                                        imageVector = if (isPasswordVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = "Sembunyikan/Tampilkan Sandi"
                                    )
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_password_input")
                        )

                        Button(
                            onClick = {
                                viewModel.attemptLogin(
                                    roleType = "ADMIN",
                                    selectAgent = null,
                                    adminUser = adminUsernameText,
                                    adminPass = adminPasswordText,
                                    typedPass = "",
                                    onResponse = { isSuccess, msg ->
                                        if (isSuccess) {
                                            adminPasswordText = ""
                                            adminUsernameText = ""
                                        } else {
                                            errorBannerText = msg
                                        }
                                    }
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("login_admin_button")
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null)
                                Text("Masuk sebagai Admin", fontWeight = FontWeight.Black)
                            }
                        }

                        // Help preset text
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "*Tips Uji Demo: Ketik \"admin\" sebagai kata sandi administrator.",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .padding(8.dp)
                                    .fillMaxWidth(),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------
// ADMIN DASHBOARD & REPORT COVERAGE
// ----------------------------------------------------
@Composable
fun AdminReportDashboard(
    leads: List<Lead>,
    salesAgents: List<SalesAgent>,
    onTriggerExport: () -> Unit
) {
    val totalLeads = leads.size
    val pendingTotal = leads.count { it.status == "PENDING" }
    val acceptedTotal = leads.count { it.status == "ACCEPTED" }
    val databankTotal = leads.count { it.status == "DATABANK" }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_report_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    "Dashboard Laporan Analitik",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Pemantauan performa real-time & aktivitas diseminasi data prospek.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Stats Counters Grid
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ReportCounterCard(
                    title = "Total Leads sedia",
                    count = totalLeads.toString(),
                    color = MaterialTheme.colorScheme.primary,
                    icon = Icons.Default.BarChart,
                    modifier = Modifier.weight(1f)
                )
                ReportCounterCard(
                    title = "Leads Diambil Sales",
                    count = acceptedTotal.toString(),
                    color = Color(0xFF2E7D32), // Green
                    icon = Icons.Default.TaskAlt,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ReportCounterCard(
                    title = "Leads Pending",
                    count = pendingTotal.toString(),
                    color = MaterialTheme.colorScheme.secondary,
                    icon = Icons.Default.Timer,
                    modifier = Modifier.weight(1f)
                )
                ReportCounterCard(
                    title = "Di Data Bank",
                    count = databankTotal.toString(),
                    color = MaterialTheme.colorScheme.error,
                    icon = Icons.Default.Dns,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Action export button card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Ekspor Data ke Microsoft Excel",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            "Unduh laporan tabular lengkap berisi data leads, status klaim, sisa durasi, dan log kinerja sales dalam format Excel CSV.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }

                    Button(
                        onClick = onTriggerExport,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("export_excel_button")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Export Excel", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Sales Performance Table
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Peringkat Perolehan Leads per Sales Agent:",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (salesAgents.isEmpty()) {
                        Text(
                            "Belum ada sales agent ditiap tim.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        salesAgents.forEach { agent ->
                            val claimCount = leads.count { it.status == "ACCEPTED" && it.claimedBy == agent.name }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (agent.isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (agent.isActive) Icons.Default.Person else Icons.Default.PersonOff,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = if (agent.isActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = agent.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = if (agent.isActive) "Sandi: ${agent.password} • Aktif" else "Layanan Ditangguhkan",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                // Performance count badge
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (claimCount > 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (claimCount > 0) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                ) {
                                    Text(
                                        text = "$claimCount Leads",
                                        fontWeight = FontWeight.Black,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReportCounterCard(
    title: String,
    count: String,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Surface(
                    shape = CircleShape,
                    color = color.copy(alpha = 0.12f),
                    modifier = Modifier.size(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Text(
                text = count,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

// ----------------------------------------------------
// ADMIN SEND LEADS ROUTE SCREEN
// ----------------------------------------------------
@Composable
fun AdminSendLeadsScreen(viewModel: LeadsViewModel) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var timeoutMinutes by remember { mutableStateOf(5) }

    val presets = listOf(
        Pair("Indra Wijaya", "081234567812"),
        Pair("Fatimah Zahra", "089876543210"),
        Pair("Christian Ronaldo", "081992233441"),
        Pair("Budi Rahardjo", "085731948231")
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_send_leads_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    "Kirim Data Prospek Baru",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Mendistribusikan leads baru secara cepat dan instan dengan batas waktu terukur kepada seluruh tim sales.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Fast presets selector card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Daftar Input Presets Instan:",
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.take(2).forEach { preset ->
                            AssistChip(
                                onClick = {
                                    name = preset.first
                                    phone = preset.second
                                },
                                label = { Text(preset.first, fontSize = 11.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.drop(2).take(2).forEach { preset ->
                            AssistChip(
                                onClick = {
                                    name = preset.first
                                    phone = preset.second
                                },
                                label = { Text(preset.first, fontSize = 11.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // Form fields Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama Lengkap Leads") },
                        placeholder = { Text("Masukkan nama prospek") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_field_name")
                    )

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Nomor Handphone Leads") },
                        placeholder = { Text("cth: 08123456789") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_field_phone")
                    )

                    // Countdown minutes slider
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Batas Klaim Kecepatan (Timeout):",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$timeoutMinutes Menit",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = timeoutMinutes.toFloat(),
                            onValueChange = { timeoutMinutes = it.toInt() },
                            valueRange = 1f..15f,
                            steps = 14
                        )
                        Text(
                            text = "*Apabila tidak diklaim oleh salah satu sales dalam durasi ini, data dilempar gratis ke antrean bersama (Data Bank).",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            if (name.isNotBlank() && phone.isNotBlank()) {
                                val dateNowStr = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date())
                                viewModel.createLead(name, phone, dateNowStr, timeoutMinutes)
                                name = ""
                                phone = ""
                                Toast.makeText(viewModel.getApplication(), "Leads Berhasil Disiarkan Real-Time!", Toast.LENGTH_LONG).show()
                            }
                        },
                        enabled = name.isNotBlank() && phone.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("admin_broadcast_button")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Publish, contentDescription = null)
                            Text("Siarkan Prospek secara Instan", fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------
// PENGATURAN SALES (ADMIN SETTINGS SALES)
// ----------------------------------------------------
@Composable
fun AdminSettingsSalesScreen(
    salesAgents: List<SalesAgent>,
    viewModel: LeadsViewModel
) {
    var isAddingAgent by remember { mutableStateOf(false) }

    // Forms fields for adding/editing
    var inputName by remember { mutableStateOf("") }
    var inputPassword by remember { mutableStateOf("") }
    var inputIsActive by remember { mutableStateOf(true) }

    var editingAgentId by remember { mutableStateOf<Int?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_settings_sales_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Pengaturan Tim Sales",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Mendaftarkan, mengedit, mengaktifkan, atau melarang status login sales.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (!isAddingAgent && editingAgentId == null) {
                    Button(
                        onClick = {
                            inputName = ""
                            inputPassword = "1234"
                            inputIsActive = true
                            isAddingAgent = true
                        },
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("btn_add_sales")
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("Ajukan", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Sub-Form (Elevated dialog container inline for seamless UX)
        if (isAddingAgent || editingAgentId != null) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (editingAgentId != null) "Formulir Edit Akun Sales" else "Formulir Daftarkan Sales Baru",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.primary
                        )

                        OutlinedTextField(
                            value = inputName,
                            onValueChange = { inputName = it },
                            label = { Text("Nama Lengkap Sales") },
                            placeholder = { Text("cth: Joko Widodo") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White),
                            modifier = Modifier.fillMaxWidth().testTag("sales_form_name")
                        )

                        OutlinedTextField(
                            value = inputPassword,
                            onValueChange = { inputPassword = it },
                            label = { Text("Sandi Keamanan Akun") },
                            placeholder = { Text("Masukkan Sandi login") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White),
                            modifier = Modifier.fillMaxWidth().testTag("sales_form_password")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    "Status Keaktifan Akun:",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = if (inputIsActive) "Aktif (Bisa login & klaim)" else "Non-aktif (Akses ditangguhkan)",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = inputIsActive,
                                onCheckedChange = { inputIsActive = it },
                                modifier = Modifier.testTag("sales_form_active_switch")
                            )
                        }

                        // Submit action buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    isAddingAgent = false
                                    editingAgentId = null
                                },
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Batal")
                            }

                            Button(
                                onClick = {
                                    if (inputName.isNotBlank() && inputPassword.isNotBlank()) {
                                        if (editingAgentId != null) {
                                            viewModel.manageUpdateSalesAgent(
                                                SalesAgent(
                                                    id = editingAgentId!!,
                                                    name = inputName,
                                                    password = inputPassword,
                                                    isActive = inputIsActive
                                                )
                                            )
                                        } else {
                                            viewModel.manageAddSalesAgent(inputName, inputPassword, inputIsActive)
                                        }
                                        isAddingAgent = false
                                        editingAgentId = null
                                    }
                                },
                                enabled = inputName.isNotBlank() && inputPassword.isNotBlank(),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1.5f)
                            ) {
                                Text("Simpan Akun")
                            }
                        }
                    }
                }
            }
        }

        // List of existing accounts
        if (salesAgents.isEmpty()) {
            item {
                Text(
                    "Tidak ada data sales, silakan tambah sales baru.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp)
                )
            }
        } else {
            items(salesAgents, key = { it.id }) { agent ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .padding(14.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = "ID: ${agent.id}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }

                                Text(
                                    text = agent.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }

                            Text(
                                text = "Kata Sandi: ${agent.password}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            // Status badge pill
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (agent.isActive) Color(0xFFE8F5E9) else Color(0xFFFFEBEE),
                                contentColor = if (agent.isActive) Color(0xFF2E7D32) else Color(0xFFC62828),
                                modifier = Modifier.align(Alignment.Start)
                            ) {
                                Text(
                                    text = if (agent.isActive) "Aktif" else "Non-aktif",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        // Right section actions: Toggle Switch & Edit/Delete Buttons
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // Instant toggle switch keaktifan (aktif/non aktif)
                            Switch(
                                checked = agent.isActive,
                                onCheckedChange = { isChecked ->
                                    viewModel.manageUpdateSalesAgent(agent.copy(isActive = isChecked))
                                }
                            )

                            // Edit Action
                            IconButton(
                                onClick = {
                                    editingAgentId = agent.id
                                    inputName = agent.name
                                    inputPassword = agent.password
                                    inputIsActive = agent.isActive
                                    isAddingAgent = false
                                }
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit data sales", tint = MaterialTheme.colorScheme.primary)
                            }

                            // Delete Action
                            IconButton(
                                onClick = {
                                    viewModel.manageDeleteSalesAgent(agent.id, agent.name)
                                }
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus sales", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------
// ORIGINAL PRESERVED DYNAMIC SALES MODULE VIEWS
// ----------------------------------------------------
@Composable
fun PendingDashboard(
    leads: List<Lead>,
    onAccept: (Int) -> Unit,
    onSelect: (Int) -> Unit
) {
    if (leads.isEmpty()) {
        EmptyStateView(
            title = "Tidak Ada Leads Baru",
            description = "Saat ini tidak ada penawaran leads yang masuk. Tunggu admin menyiarkan data prospek real-time kepada tim sales.",
            icon = Icons.Outlined.Bolt
        )
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("pending_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "Daftar Distribusi Real-Time (${leads.size} leads aktif):",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            items(leads, key = { it.id }) { lead ->
                PendingLeadCard(
                    lead = lead,
                    onAccept = { onAccept(lead.id) },
                    onSelect = { onSelect(lead.id) }
                )
            }
        }
    }
}

@Composable
fun PendingLeadCard(
    lead: Lead,
    onAccept: () -> Unit,
    onSelect: () -> Unit
) {
    var timeLeftMs by remember { mutableStateOf(lead.expirationTime - System.currentTimeMillis()) }

    // Countdown timer ticker for layout updates
    LaunchedEffect(lead.id, lead.expirationTime) {
        while (timeLeftMs > 0) {
            delay(250)
            timeLeftMs = lead.expirationTime - System.currentTimeMillis()
        }
    }

    val totalDuration = lead.timeoutMinutes * 60 * 1000f
    val ratioRemaining = (timeLeftMs / totalDuration).coerceIn(0f, 1f)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("pending_card_${lead.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = lead.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Masuk: ${lead.dateString}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }

                // Remaining time indicator pill
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = formatTimeLeft(timeLeftMs),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Phone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "No HP: ${lead.getMaskedPhone()}",
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(
                        "Terkunci",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { ratioRemaining },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (ratioRemaining > 0.3f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Button(
                onClick = onAccept,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("accept_button_${lead.id}"),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Gesture, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Terima & Buka Data Lengkap", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun AcceptedDashboard(
    leads: List<Lead>,
    onSelect: (Int) -> Unit
) {
    if (leads.isEmpty()) {
        EmptyStateView(
            title = "Belum Ada Leads Yang Diterima",
            description = "Saat ini tidak ada leads aktif dalam penanganan Anda. Segera claim data baru yang ditawarkan real-time di tab Pending.",
            icon = Icons.Outlined.TaskAlt
        )
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("accepted_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "Leads Milik Saya (${leads.size} diperoleh):",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
            items(leads, key = { it.id }) { lead ->
                AcceptedLeadCard(lead = lead, onClick = { onSelect(lead.id) })
            }
        }
    }
}

@Composable
fun AcceptedLeadCard(
    lead: Lead,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("accepted_card_${lead.id}")
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.ContactPhone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = lead.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = lead.phone, // FULL REAL!
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Diterima: ${lead.dateString}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }

            Icon(
                Icons.Default.ArrowForwardIos,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
fun DataBankDashboard(
    leads: List<Lead>,
    onClaim: (Int) -> Unit,
    onSelect: (Int) -> Unit
) {
    if (leads.isEmpty()) {
        EmptyStateView(
            title = "Data Bank Kosong",
            description = "Tidak ada sisa prospek telantar atau kedaluwarsa saat ini. Semua data diolah aktif oleh tim sales.",
            icon = Icons.Outlined.Dns
        )
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("databank_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(bottom = 6.dp)) {
                    Text(
                        "Antrean Bersama (Data Bank):",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Daftar sisa leads kedaluwarsa yang belum diklaim. Semua sales bebas mengambil dari sini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }
            items(leads, key = { it.id }) { lead ->
                DataBankCard(
                    lead = lead,
                    onClaim = { onClaim(lead.id) },
                    onSelect = { onSelect(lead.id) }
                )
            }
        }
    }
}

@Composable
fun DataBankCard(
    lead: Lead,
    onClaim: () -> Unit,
    onSelect: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("databank_card_${lead.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = lead.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Masuk: ${lead.dateString}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Text(
                        "Data Bank",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Phone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "No HP: ${lead.getMaskedPhone()}",
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                )
            }

            Button(
                onClick = onClaim,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("claim_databank_button_${lead.id}"),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Checklist, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Ambil Leads dari Antrean", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun HistoryLogsDashboard(
    logs: List<ActivityLog>,
    onClear: () -> Unit
) {
    if (logs.isEmpty()) {
        EmptyStateView(
            title = "Belum Ada Riwayat Aktivitas",
            description = "Aktivitas pembagian, kedaluwarsa, pengklaiman leads real-time akan dicatat secara otomatis di sini.",
            icon = Icons.Outlined.History
        )
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("history_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Riwayat Log Aktivitas Real-Time (${logs.size} log):",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    TextButton(onClick = onClear) {
                        Text("Reset", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                }
            }
            items(logs, key = { it.id }) { log ->
                val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(log.timestamp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = when (log.actor) {
                                "Admin" -> MaterialTheme.colorScheme.primaryContainer
                                "System" -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.secondaryContainer
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when (log.actor) {
                                        "Admin" -> Icons.Default.Publish
                                        "System" -> Icons.Default.Analytics
                                        else -> Icons.Default.SupportAgent
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = when (log.actor) {
                                        "Admin" -> MaterialTheme.colorScheme.onPrimaryContainer
                                        "System" -> MaterialTheme.colorScheme.onErrorContainer
                                        else -> MaterialTheme.colorScheme.onSecondaryContainer
                                    }
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = log.action,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Aktor: ${log.actor}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "•",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                                Text(
                                    text = timeStr,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LeadDetailView(
    leadId: Int,
    viewModel: LeadsViewModel,
    activeSales: String,
    onBack: () -> Unit
) {
    val leads by viewModel.allLeads.collectAsState()
    val lead = leads.firstOrNull { it.id == leadId }
    val uriHandler = LocalUriHandler.current

    if (lead == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("Leads tidak ditemukan atau telah diklaim.", textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onBack) {
                Text("Kembali")
            }
        }
        return
    }

    val isClaimed = lead.claimedBy != null
    val isMyLead = lead.claimedBy == activeSales

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("detail_view")
            .background(MaterialTheme.colorScheme.background)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .padding(12.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("detail_back_button")
                ) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Kembali")
                }
                Text(
                    text = "Detail Leads",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = when (lead.status) {
                        "PENDING" -> MaterialTheme.colorScheme.primaryContainer
                        "ACCEPTED" -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    }
                ) {
                    Text(
                        text = lead.status,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        color = when (lead.status) {
                            "PENDING" -> MaterialTheme.colorScheme.onPrimaryContainer
                            "ACCEPTED" -> MaterialTheme.colorScheme.onSecondaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Informasi Leads:",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 13.sp
                        )

                        DetailItem(
                            label = "Nama Lengkap",
                            value = lead.name,
                            icon = Icons.Default.Person
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))

                        DetailItem(
                            label = "Tanggal Masuk",
                            value = lead.dateString,
                            icon = Icons.Default.CalendarToday
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))

                        if (isClaimed) {
                            DetailItem(
                                label = "Nomor Handphone (Telah Terbuka)",
                                value = lead.phone,
                                icon = Icons.Default.Phone,
                                valueColor = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            DetailItem(
                                label = "Nomor Handphone (Sensor Privasi)",
                                value = lead.getMaskedPhone(),
                                icon = Icons.Default.Lock,
                                valueColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isClaimed) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.2f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Status Akses & Penugasan:",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isClaimed) Icons.Default.AssignmentInd else Icons.Default.PrivacyTip,
                                contentDescription = null,
                                tint = if (isClaimed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                            )
                            Text(
                                text = if (isClaimed) {
                                    if (isMyLead) "Milik Anda! Anda telah mendapatkan hak akses penuh atas data leads ini."
                                    else "Telah Diambil Oleh Sales: ${lead.claimedBy}"
                                } else {
                                    "Terkunci! Terima leads ini sekarang untuk melihat nomor telepon lengkap."
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            if (isMyLead) {
                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Tindakan Agen / Sales Actions:",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(start = 4.dp)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                                        data = Uri.parse("tel:${lead.phone}")
                                    }
                                    try {
                                        viewModel.logActivity(
                                            leadId = lead.id,
                                            leadName = lead.name,
                                            action = "Melakukan panggilan telepon",
                                            actor = activeSales
                                        )
                                        contextActionStart(dialIntent, uriHandler)
                                    } catch (_: Exception) {}
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("action_call_leads"),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Phone, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("Telepon")
                                }
                            }

                            Button(
                                onClick = {
                                    val waNumber = if (lead.phone.startsWith("0")) "62" + lead.phone.substring(1) else lead.phone
                                    val waUrl = "https://wa.me/$waNumber?text=Halo%20${lead.name},%20saya%20$activeSales%20dari%20LeadsPush."
                                    viewModel.logActivity(
                                        leadId = lead.id,
                                        leadName = lead.name,
                                        action = "Mengirimkan pesan WhatsApp",
                                        actor = activeSales
                                    )
                                    uriHandler.openUri(waUrl)
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("action_wa_leads"),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366))
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Textsms, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Text("WhatsApp")
                                }
                            }
                        }
                    }
                }
            } else if (!isClaimed) {
                item {
                    Button(
                        onClick = {
                            if (lead.status == "PENDING") {
                                viewModel.acceptLead(lead.id, activeSales)
                            } else {
                                viewModel.claimFromDataBank(lead.id, activeSales)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("claim_lead_detail_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(20.dp))
                            Text("Terima Leads Ini Sekarang", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private fun contextActionStart(intent: Intent, handler: UriHandler) {
    try {
        handler.openUri(intent.dataString ?: "")
    } catch (_: Exception) {}
}

@Composable
fun DetailItem(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp)
        )
        Column {
            Text(
                text = label,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontWeight = FontWeight.Medium
            )
            Text(
                text = value,
                fontSize = 15.sp,
                color = valueColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun InAppHeadsUpCard(
    lead: Lead,
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("heads_up_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Bolt,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    "REAL-TIME LEADS BARU!",
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(24.dp)
                        .testTag("close_heads_up_button")
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Tutup",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Text(
                "Nama: ${lead.name} • No: ${lead.getMaskedPhone()}",
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                ) {
                    Text("Abaikan", fontSize = 13.sp)
                }

                Button(
                    onClick = onAccept,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .weight(1.5f)
                        .height(40.dp)
                        .testTag("confirm_heads_up_button")
                ) {
                    Text("Terima Leads", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .testTag("empty_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = description,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.73f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}

private fun formatTimeLeft(ms: Long): String {
    if (ms <= 0) return "00:00"
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
}
