package com.appautomation.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One model call of the screen agent (spec fase 2 §3). Written as it happens so a crash keeps the
 * trail. Holds the action description and verdict only — never a field value or a screenshot.
 */
@Entity(tableName = "agent_steps", indices = [Index("taskId"), Index("date")])
data class AgentStepLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: String,
    val date: String,          // yyyy-MM-dd, mirrors DailyTask.date
    val goal: String,          // AgentGoal.name
    val stepNo: Int,
    val action: String,        // e.g. tap[3] "Masuk"
    val verdict: String,       // ok | ditolak: <alasan>
    val tokensIn: Int,
    val tokensOut: Int,
    val latencyMs: Long,
    val at: Long
)

/** Per-task roll-up for the Riwayat screen. */
data class AgentSummary(
    val taskId: String,
    val goal: String,
    val steps: Int,
    val tokensIn: Int,
    val tokensOut: Int
)
