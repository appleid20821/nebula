package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ControlMode(val wireName: String) {
    HYBRID("HYBRID"),
    TOUCH("TOUCH"),
    TILT("TILT");

    companion object {
        fun fromWireName(raw: String?): ControlMode =
            entries.firstOrNull { it.wireName == raw } ?: HYBRID
    }
}

@Keep
@IgnoreExtraProperties
data class PilotProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Pilot",
    val totalStars: Long = 0L,
    val completedLevels: Long = 0L,
    val totalOrbs: Long = 0L,
    val controlMode: String = ControlMode.HYBRID.wireName,
    val sensitivity: Double = 1.0,
    val hapticsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedControlMode(): ControlMode = ControlMode.fromWireName(controlMode)
}

@Keep
@IgnoreExtraProperties
data class LevelProgress(
    @DocumentId val id: String = "",
    val userId: String = "",
    val levelNumber: Long = 1L,
    val bestTimeMs: Long = 0L,
    val stars: Long = 0L,
    val bestOrbs: Long = 0L,
    val completedCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
