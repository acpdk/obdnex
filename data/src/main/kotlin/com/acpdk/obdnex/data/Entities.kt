package com.acpdk.obdnex.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.acpdk.obdnex.core.Verdict
import kotlinx.serialization.Serializable

@Serializable
@Entity
data class Profile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val make: String = "",
    val model: String = "",
    val year: Int? = null,
    val engine: String = "",
    val vin: String? = null,
)

enum class Kind { QuickScan, FullScan, FreezeFrame, Live, DriveTest, Recording }

@Serializable
@Entity(
    foreignKeys = [ForeignKey(Profile::class, ["id"], ["profileId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("profileId")],
)
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long?,
    val time: Long,
    val kind: Kind,
    val verdict: Verdict? = null,
    val codes: Int? = null,
    val payload: String,
)
