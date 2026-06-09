package com.example.ui

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MainActivity
import com.example.data.ActivityLog
import com.example.data.AppDatabase
import com.example.data.Lead
import com.example.data.LeadRepository
import com.example.data.SalesAgent
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class LeadsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: LeadRepository
    val allLeads: StateFlow<List<Lead>>
    val allLogs: StateFlow<List<ActivityLog>>
    val allSalesAgents: StateFlow<List<SalesAgent>>

    // Session State
    private val _isLoggedIn = MutableStateFlow(false)
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val _loggedInRole = MutableStateFlow("") // "SALES" or "ADMIN"
    val loggedInRole: StateFlow<String> = _loggedInRole.asStateFlow()

    private val _loggedInAgentName = MutableStateFlow("") // e.g. "Andi"
    val loggedInAgentName: StateFlow<String> = _loggedInAgentName.asStateFlow()

    // Current Active Dashboard Screen Tab
    private val _currentTab = MutableStateFlow("PENDING") // PENDING, ACCEPTED, DATABANK, HISTORY, SETTINGS_SALES, REPORT
    val currentTab: StateFlow<String> = _currentTab.asStateFlow()

    // Screen-level navigation: Id of selected Lead for detail screen
    private val _selectedLeadId = MutableStateFlow<Int?>(null)
    val selectedLeadId: StateFlow<Int?> = _selectedLeadId.asStateFlow()

    // Heads-up Simulation overlay in-app state (for instant visual pop-up inside the app)
    private val _headsUpNotification = MutableStateFlow<Lead?>(null)
    val headsUpNotification: StateFlow<Lead?> = _headsUpNotification.asStateFlow()

    private val notificationManager =
        application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private val CHANNEL_ID = "leads_distribution_channel"
    private var timerJob: Job? = null

    init {
        val leadDao = AppDatabase.getDatabase(application).leadDao()
        repository = LeadRepository(leadDao)

        allLeads = repository.allLeads
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        allLogs = repository.allLogs
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        allSalesAgents = repository.allSalesAgents
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        // Explicit database initial seeding has been removed per user instructions so that
        // Sales profiles can only log in once successfully inputted/created by the Admin.

        createNotificationChannel()
        startExpiryTimer()
    }

    // Role authentication logic
    fun attemptLogin(roleType: String, selectAgent: SalesAgent?, adminUser: String, adminPass: String, typedPass: String, onResponse: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            if (roleType == "ADMIN") {
                if (adminUser.trim().lowercase() == "admin" && adminPass.trim() == "admin") {
                    _isLoggedIn.value = true
                    _loggedInRole.value = "ADMIN"
                    _loggedInAgentName.value = "Admin"
                    _currentTab.value = "REPORT" // Default admin to Report
                    repository.insertLog(
                        ActivityLog(
                            leadId = null,
                            leadName = null,
                            action = "Admin masuk ke sistem",
                            actor = "Admin"
                        )
                    )
                    onResponse(true, "Berhasil masuk sebagai Admin")
                } else {
                    onResponse(false, "Username atau Sandi Admin salah! (Default username: admin, password: admin)")
                }
            } else {
                // Sales Role
                if (selectAgent == null) {
                    onResponse(false, "Pilih akun sales terlebih dahulu!")
                    return@launch
                }
                
                val dbAgent = repository.getSalesAgentById(selectAgent.id)
                if (dbAgent == null) {
                    onResponse(false, "Akun tidak ditemukan!")
                    return@launch
                }
                
                if (!dbAgent.isActive) {
                    onResponse(false, "Akun Sales Anda dinonaktifkan oleh Admin!")
                    return@launch
                }

                if (dbAgent.password == typedPass) {
                    _isLoggedIn.value = true
                    _loggedInRole.value = "SALES"
                    _loggedInAgentName.value = dbAgent.name
                    _currentTab.value = "PENDING" // Default sales to Pending
                    _selectedLeadId.value = null
                    repository.insertLog(
                        ActivityLog(
                            leadId = null,
                            leadName = null,
                            action = "Sales masuk ke sistem",
                            actor = dbAgent.name
                        )
                    )
                    onResponse(true, "Berhasil masuk sebagai ${dbAgent.name}")
                } else {
                    onResponse(false, "Sandi Sales salah!")
                }
            }
        }
    }

    fun logout() {
        val oldActor = _loggedInAgentName.value
        _isLoggedIn.value = false
        _loggedInRole.value = ""
        _loggedInAgentName.value = ""
        _selectedLeadId.value = null
        viewModelScope.launch {
            repository.insertLog(
                ActivityLog(
                    leadId = null,
                    leadName = null,
                    action = "Keluar dari sistem",
                    actor = oldActor
                )
            )
        }
    }

    fun setTab(tab: String) {
        _currentTab.value = tab
    }

    fun selectLead(leadId: Int?) {
        _selectedLeadId.value = leadId
    }

    fun logActivity(action: String, actor: String, leadId: Int? = null, leadName: String? = null) {
        viewModelScope.launch {
            repository.insertLog(
                ActivityLog(
                    leadId = leadId,
                    leadName = leadName,
                    action = action,
                    actor = actor
                )
            )
        }
    }

    // Admin creates a new Lead
    fun createLead(name: String, phone: String, dateString: String, timeoutMinutes: Int) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val expiration = now + (timeoutMinutes * 60 * 1000)
            val lead = Lead(
                name = name,
                phone = phone,
                dateString = dateString,
                status = "PENDING",
                claimedBy = null,
                createdAt = now,
                timeoutMinutes = timeoutMinutes,
                expirationTime = expiration
            )
            val leadId = repository.insertLead(lead)
            val insertedLead = lead.copy(id = leadId.toInt())

            // Trigger real system notification
            showSystemNotification(insertedLead)

            // Trigger beautiful in-app sliding heads-up
            _headsUpNotification.value = insertedLead
        }
    }

    // Dismiss heads-up notification in-app overlay
    fun dismissHeadsUp() {
        _headsUpNotification.value = null
    }

    // Sales claims / accepts a Lead
    fun acceptLead(leadId: Int, hunterName: String) {
        viewModelScope.launch {
            val lead = repository.getLeadById(leadId)
            if (lead != null && lead.status == "PENDING") {
                val updatedLead = lead.copy(
                    status = "ACCEPTED",
                    claimedBy = hunterName
                )
                repository.updateLead(updatedLead)
                repository.insertLog(
                    ActivityLog(
                        leadId = leadId,
                        leadName = lead.name,
                        action = "Menerima Leads Baru ($hunterName)",
                        actor = hunterName
                    )
                )

                // Cancel the notification
                cancelSystemNotification(leadId)

                // If currently showing heads-up for this lead, hide it
                if (_headsUpNotification.value?.id == leadId) {
                    _headsUpNotification.value = null
                }

                // Go to Accepted dashboard and open full detail of this lead
                _currentTab.value = "ACCEPTED"
                _selectedLeadId.value = leadId
            }
        }
    }

    // Sales claims a Lead from the Data Bank
    fun claimFromDataBank(leadId: Int, hunterName: String) {
        viewModelScope.launch {
            val lead = repository.getLeadById(leadId)
            if (lead != null && lead.status == "DATABANK") {
                val updatedLead = lead.copy(
                    status = "ACCEPTED",
                    claimedBy = hunterName
                )
                repository.updateLead(updatedLead)
                repository.insertLog(
                    ActivityLog(
                        leadId = leadId,
                        leadName = lead.name,
                        action = "Mengambil Leads dari Data Bank ($hunterName)",
                        actor = hunterName
                    )
                )

                // Navigate to detail
                _currentTab.value = "ACCEPTED"
                _selectedLeadId.value = leadId
            }
        }
    }

    // ADMIN: CRUD on Sales Agents
    fun manageAddSalesAgent(name: String, pass: String, active: Boolean) {
        viewModelScope.launch {
            val agent = SalesAgent(name = name, password = pass, isActive = active)
            val id = repository.insertSalesAgent(agent)
            repository.insertLog(
                ActivityLog(
                    leadId = null,
                    leadName = null,
                    action = "Menambahkan Sales Agent baru (ID: $id, Nama: $name)",
                    actor = "Admin"
                )
            )
        }
    }

    fun manageUpdateSalesAgent(agent: SalesAgent) {
        viewModelScope.launch {
            repository.updateSalesAgent(agent)
            repository.insertLog(
                ActivityLog(
                    leadId = null,
                    leadName = null,
                    action = "Mengubah pengaturan Sales (ID: ${agent.id}, Nama: ${agent.name}, Aktif: ${agent.isActive})",
                    actor = "Admin"
                )
            )
        }
    }

    fun manageDeleteSalesAgent(id: Int, name: String) {
        viewModelScope.launch {
            repository.deleteSalesAgent(id)
            repository.insertLog(
                ActivityLog(
                    leadId = null,
                    leadName = null,
                    action = "Menghapus Sales Agent (Nama: $name)",
                    actor = "Admin"
                )
            )
        }
    }

    // Method to generate Excel / CSV report
    fun generateExcelCSV(): String {
        val builder = java.lang.StringBuilder()
        builder.append("REKAP DATA LEADSPUSH - EXCEL COMPATIBLE CSV\n")
        builder.append("Tanggal Ekspor; 09 Juni 2026\n\n")

        // Stats summary
        val allList = allLeads.value
        val totalLeads = allList.size
        val pendingTotal = allList.count { it.status == "PENDING" }
        val acceptedTotal = allList.count { it.status == "ACCEPTED" }
        val databankTotal = allList.count { it.status == "DATABANK" }

        builder.append("RINGKASAN STATUS KESELURUHAN\n")
        builder.append("Total Leads Sedia; $totalLeads\n")
        builder.append("Total Pending; $pendingTotal\n")
        builder.append("Total Diambil Sales; $acceptedTotal\n")
        builder.append("Total Data Bank; $databankTotal\n\n")

        // Sales performance lists
        builder.append("PERFORMA AKSI PENJUALAN PER SALES AGENT\n")
        builder.append("Sales Agent; Leads Diambil (StatusACCEPTED)\n")
        val agentPerformances = allSalesAgents.value.map { agent ->
            val count = allList.count { it.status == "ACCEPTED" && it.claimedBy == agent.name }
            agent.name to count
        }
        for ((name, count) in agentPerformances) {
            builder.append("$name; $count leads\n")
        }
        builder.append("\n")

        // Leads details Excel table content
        builder.append("DAFTAR DETAIL SELURUH DATA LEADS (Nama, No HP, Tanggal Masuk, Status, Klaim)\n")
        builder.append("ID Leads; Nama Lengkap; Nomor Telepon; Tanggal Masuk; Status Leads; Diambil Oleh\n")
        for (lead in allList) {
            val claimedText = lead.claimedBy ?: "-"
            builder.append("${lead.id}; \"${lead.name}\"; \"${lead.phone}\"; \"${lead.dateString}\"; ${lead.status}; \"$claimedText\"\n")
        }

        return builder.toString()
    }

    // Continuous 1-second interval timer checking for lead expirations
    private fun startExpiryTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch(Dispatchers.Default) {
            while (this@launch.isActive) {
                val now = System.currentTimeMillis()
                val currentPendingLeads = allLeads.value.filter { it.status == "PENDING" }

                for (lead in currentPendingLeads) {
                    if (now >= lead.expirationTime) {
                        // Move to DATABANK automatically
                        val expiredLead = lead.copy(
                            status = "DATABANK"
                        )
                        repository.updateLead(expiredLead)
                        repository.insertLog(
                            ActivityLog(
                                leadId = lead.id,
                                leadName = lead.name,
                                action = "Leads kedaluwarsa, otomatis dikirim ke antrean (Data Bank)",
                                actor = "System"
                            )
                        )

                        // Remove from active notification panel
                        cancelSystemNotification(lead.id)

                        // Clear from overlay if currently shown
                        if (_headsUpNotification.value?.id == lead.id) {
                            _headsUpNotification.value = null
                        }
                    }
                }
                delay(1000)
            }
        }
    }

    // Create Notification Channel for Android 8.0+
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "Notifikasi Leads Baru"
            val descriptionText = "Menyebarkan leads real-time secara instan kepada sales"
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    // Trigger standard system drawer head-up notification
    private fun showSystemNotification(lead: Lead) {
        val context = getApplication<Application>()

        // Intent to open MainActivity and highlight this lead ID
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("LEAD_ID", lead.id)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            lead.id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_IMMUTABLE
            } else 0
        )

        // Custom action for "TERIMA" (Accept) directly from the drawer
        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle("Leads Real-time Masuk!")
            .setContentText("Nama: ${lead.name} • No: ${lead.getMaskedPhone()}")
            .setSubText("Batas Waktu: ${lead.timeoutMinutes} Menit")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setSound(soundUri)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(lead.id, notification)
    }

    private fun cancelSystemNotification(leadId: Int) {
        notificationManager.cancel(leadId)
    }

    fun clearDatabase() {
        viewModelScope.launch {
            repository.clearAll()
            _selectedLeadId.value = null
            _headsUpNotification.value = null
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
    }
}
