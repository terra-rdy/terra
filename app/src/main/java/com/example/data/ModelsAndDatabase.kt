package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "leads")
data class Lead(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val phone: String, // Full phone number, e.g. "081234567890"
    val dateString: String, // Lead entry date
    val status: String, // "PENDING", "ACCEPTED", "DATABANK"
    val claimedBy: String?, // Sales agent name who claimed it
    val createdAt: Long, // timestamp
    val timeoutMinutes: Int, // default 5 minutes
    val expirationTime: Long // createdAt + timeoutMinutes * 60 * 1000
) {
    // Utility to get masked phone number (e.g. 081xxxxx123)
    fun getMaskedPhone(): String {
        if (phone.length < 6) return phone
        val start = phone.take(3)
        val end = phone.takeLast(3)
        return "$start" + "x".repeat(phone.length - 6) + "$end"
    }
}

@Entity(tableName = "activity_logs")
data class ActivityLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val leadId: Int?,
    val leadName: String?,
    val action: String, // e.g., "Leads masuk", "Menerima Leads", etc.
    val actor: String, // e.g., "Admin", "System", "Andi"
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "sales_agents")
data class SalesAgent(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val password: String,
    val isActive: Boolean = true // aktif / non-aktif
)

@Dao
interface LeadDao {
    @Query("SELECT * FROM leads ORDER BY createdAt DESC")
    fun getAllLeads(): Flow<List<Lead>>

    @Query("SELECT * FROM leads WHERE id = :id")
    suspend fun getLeadById(id: Int): Lead?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLead(lead: Lead): Long

    @Update
    suspend fun updateLead(lead: Lead)

    @Query("DELETE FROM leads")
    suspend fun clearAllLeads()

    // Activity Log
    @Query("SELECT * FROM activity_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<ActivityLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ActivityLog)

    @Query("DELETE FROM activity_logs")
    suspend fun clearAllLogs()

    // Sales Agent Management
    @Query("SELECT * FROM sales_agents ORDER BY id ASC")
    fun getAllSalesAgents(): Flow<List<SalesAgent>>

    @Query("SELECT * FROM sales_agents WHERE id = :id")
    suspend fun getSalesAgentById(id: Int): SalesAgent?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSalesAgent(agent: SalesAgent): Long

    @Update
    suspend fun updateSalesAgent(agent: SalesAgent)

    @Query("DELETE FROM sales_agents WHERE id = :id")
    suspend fun deleteSalesAgent(id: Int)
}

@Database(entities = [Lead::class, ActivityLog::class, SalesAgent::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun leadDao(): LeadDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "leads_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

class LeadRepository(private val leadDao: LeadDao) {
    val allLeads: Flow<List<Lead>> = leadDao.getAllLeads()
    val allLogs: Flow<List<ActivityLog>> = leadDao.getAllLogs()
    val allSalesAgents: Flow<List<SalesAgent>> = leadDao.getAllSalesAgents()

    suspend fun insertLead(lead: Lead): Long {
        val id = leadDao.insertLead(lead)
        insertLog(
            ActivityLog(
                leadId = id.toInt(),
                leadName = lead.name,
                action = "Leads Baru Masuk secara Real-time",
                actor = "Admin"
            )
        )
        return id
    }

    suspend fun updateLead(lead: Lead) {
        leadDao.updateLead(lead)
    }

    suspend fun getLeadById(id: Int): Lead? {
        return leadDao.getLeadById(id)
    }

    suspend fun insertLog(log: ActivityLog) {
        leadDao.insertLog(log)
    }

    // Sales Agent actions
    suspend fun insertSalesAgent(agent: SalesAgent): Long {
        return leadDao.insertSalesAgent(agent)
    }

    suspend fun updateSalesAgent(agent: SalesAgent) {
        leadDao.updateSalesAgent(agent)
    }

    suspend fun getSalesAgentById(id: Int): SalesAgent? {
        return leadDao.getSalesAgentById(id)
    }

    suspend fun deleteSalesAgent(id: Int) {
        leadDao.deleteSalesAgent(id)
    }

    suspend fun clearAll() {
        leadDao.clearAllLeads()
        leadDao.clearAllLogs()
    }
}
