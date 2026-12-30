package com.miscalebridge.app.profile

import kotlinx.serialization.Serializable

enum class Sex { MALE, FEMALE }

/** A backup file stores it under these property names, so renaming one needs a `@SerialName` with the old name. */
@Serializable
data class UserProfile(
    val macAddress: String,
    val bindkeyHex: String,
    val heightCm: Int,
    val age: Int,
    val sex: Sex,
    val profileId: Int,
) {
    /** What the user has to correct; empty when the app can use the profile. */
    fun problems(): List<String> = buildList {
        if (macAddress.length != 17 || macAddress.count { it == ':' } != 5) add("MAC must be AA:BB:CC:DD:EE:FF")
        if (bindkeyHex.length != 32 || !bindkeyHex.all { it in "0123456789abcdef" })
            add("Bindkey must be 32 hex chars")
        if (heightCm !in 100..250) add("Height must be 100–250 cm")
        if (age !in 5..120) add("Age must be 5–120")
        if (profileId !in 1..16) add("Profile id must be 1–16")
    }
}
