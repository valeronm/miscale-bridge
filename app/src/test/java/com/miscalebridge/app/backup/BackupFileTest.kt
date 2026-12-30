package com.miscalebridge.app.backup

import com.miscalebridge.app.db.WeighInEntity
import com.miscalebridge.app.profile.Sex
import com.miscalebridge.app.profile.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupFileTest {

    @Test fun everythingComesBackFromAnExportedFile() {
        val content = BackupContent(settings(), listOf(scaleRow(), importedRow()))
        assertEquals(BackupRead.Restorable(content), BackupFile.read(BackupFile.write(content)))
    }

    @Test fun weighInsComeBackWithoutSettings() {
        val content = BackupContent(null, listOf(scaleRow()))
        assertEquals(BackupRead.Restorable(content), BackupFile.read(BackupFile.write(content)))
    }

    @Test fun aVersion1FileIsRead() {
        assertEquals(
            BackupRead.Restorable(BackupContent(settings(), listOf(scaleRow()))),
            read(VERSION_1),
        )
    }

    @Test fun anUnknownFieldIsSkipped() {
        assertEquals(
            BackupRead.Restorable(BackupContent(settings(), listOf(scaleRow()))),
            read(VERSION_1.replace("\"autoWrite\"", "\"later\": 1, \"autoWrite\"")),
        )
    }

    @Test fun aFileFromANewerAppIsRefused() {
        assertEquals(BackupRead.Newer, read("""{"format": "miscale-bridge-backup", "version": 2, "weighIns": "moved"}"""))
    }

    @Test fun anotherFileIsNotOurs() {
        assertEquals(BackupRead.NotOurs, read(""))
        assertEquals(BackupRead.NotOurs, read("a letter"))
        assertEquals(BackupRead.NotOurs, read("[1, 2]"))
        assertEquals(BackupRead.NotOurs, read("""{"weighIns": []}"""))
        assertEquals(BackupRead.NotOurs, read("""{"format": {"name": "x"}, "version": 1}"""))
        assertEquals(BackupRead.NotOurs, BackupFile.read(ByteArray(64) { (it * 37).toByte() }))
    }

    @Test fun aFileCutShortIsDamaged() {
        val bytes = BackupFile.write(BackupContent(settings(), listOf(scaleRow(), importedRow())))
        assertEquals(BackupRead.Damaged, BackupFile.read(bytes.copyOf(bytes.size / 2)))
        assertEquals(BackupRead.Damaged, BackupFile.read(bytes.copyOf(bytes.size - 1)))
    }

    @Test fun oneBadValueRefusesTheWholeFile() {
        listOf(
            "\"version\": 1" to "\"version\": \"one\"",
            "\"weightKg\": 70.5" to "\"weightKg\": \"heavy\"",
            "\"weightKg\": 70.5" to "\"weightKg\": 1e999",
            "\"weightKg\": 70.5," to "",
            "\"timestampEpochSec\": 1700000000" to "\"timestampEpochSec\": ${Long.MAX_VALUE}",
            "\"bindkeyHex\": \"000102030405060708090a0b0c0d0e0f\"" to "\"bindkeyHex\": \"0001\"",
            "\"macAddress\": \"AA:BB:CC:DD:EE:FF\"" to "\"macAddress\": \"\"",
            "\"sex\": \"FEMALE\"" to "\"sex\": \"\"",
            "\"heightCm\": 170" to "\"heightCm\": 0",
        ).forEach { (good, bad) ->
            assertEquals(bad, BackupRead.Damaged, read(VERSION_1.replace(good, bad).also { check(it != VERSION_1) }))
        }
    }

    @Test fun aRowWithAnInfiniteWaterShareDoesNotStopTheExport() {
        val row = importedRow().copy(waterPercent = Double.POSITIVE_INFINITY)
        assertEquals(
            BackupRead.Restorable(BackupContent(null, listOf(importedRow()))),
            BackupFile.read(BackupFile.write(BackupContent(null, listOf(row)))),
        )
    }

    @Test fun aRowTooLongForTheDatabaseToReadIsDamage() {
        val long = "a".repeat(3_000_000)
        listOf(
            scaleRow().copy(rawHex = long),
            scaleRow().copy(dataOriginPackageName = long),
            scaleRow().copy(dataOriginAppLabel = long),
        ).forEach {
            assertEquals(BackupRead.Damaged, BackupFile.read(BackupFile.write(BackupContent(null, listOf(it)))))
        }
    }

    @Test fun aWeighInListedTwiceIsDamage() {
        val twice = BackupContent(null, listOf(scaleRow(), scaleRow().copy(weightKg = 71.0)))
        assertEquals(BackupRead.Damaged, BackupFile.read(BackupFile.write(twice)))
    }

    private fun read(text: String) = BackupFile.read(text.encodeToByteArray())
}

internal fun settings() = BackupSettings(
    profile = UserProfile(
        macAddress = "AA:BB:CC:DD:EE:FF",
        bindkeyHex = "000102030405060708090a0b0c0d0e0f",
        heightCm = 170,
        age = 40,
        sex = Sex.FEMALE,
        profileId = 2,
    ),
    autoWrite = true,
)

internal fun scaleRow() = WeighInEntity(
    profileId = 2,
    timestampEpochSec = 1_700_000_000L,
    weightKg = 70.5,
    heartRateBpm = 72,
    impedanceOhm = 540.0,
    impedanceLowOhm = 500.0,
    rawHex = "deadbeef",
    bmi = 24.4,
    leanBodyMassKg = 55.0,
    bodyFatPercent = 22.0,
    waterPercent = 55.0,
    bodyWaterKg = 38.5,
    boneMassKg = 2.8,
    skeletalMuscleMassKg = 30.5,
    proteinPercent = 16.0,
    visceralFatRating = 5.0,
    bmrKcal = 1500.0,
    ecwKg = 16.0,
    icwKg = 22.5,
    bcmKg = 28.0,
    ecwTbwRatioPct = 41.0,
    writtenRecordCount = 6,
    dataOriginPackageName = "com.miscalebridge.app",
    dataOriginAppLabel = null,
)

internal fun importedRow() = WeighInEntity(
    profileId = 2,
    timestampEpochSec = 1_600_000_000L,
    weightKg = 69.0,
    heartRateBpm = null,
    impedanceOhm = null,
    impedanceLowOhm = null,
    rawHex = "",
    bmi = 23.9,
    leanBodyMassKg = null,
    bodyFatPercent = null,
    waterPercent = null,
    bodyWaterKg = null,
    boneMassKg = null,
    skeletalMuscleMassKg = null,
    proteinPercent = null,
    visceralFatRating = null,
    bmrKcal = null,
    ecwKg = null,
    icwKg = null,
    bcmKg = null,
    ecwTbwRatioPct = null,
    writtenRecordCount = 0,
    dataOriginPackageName = "com.example.scale",
    dataOriginAppLabel = "Example Scale",
)

/** Stands for files users have exported: the reader must keep reading this text unedited. */
private const val VERSION_1 = """{
  "format": "miscale-bridge-backup",
  "version": 1,
  "settings": {
    "profile": {
      "macAddress": "AA:BB:CC:DD:EE:FF",
      "bindkeyHex": "000102030405060708090a0b0c0d0e0f",
      "heightCm": 170,
      "age": 40,
      "sex": "FEMALE",
      "profileId": 2
    },
    "autoWrite": true
  },
  "weighIns": [
    {
      "profileId": 2,
      "timestampEpochSec": 1700000000,
      "weightKg": 70.5,
      "heartRateBpm": 72,
      "impedanceOhm": 540.0,
      "impedanceLowOhm": 500.0,
      "rawHex": "deadbeef",
      "bmi": 24.4,
      "leanBodyMassKg": 55.0,
      "bodyFatPercent": 22.0,
      "waterPercent": 55.0,
      "bodyWaterKg": 38.5,
      "boneMassKg": 2.8,
      "skeletalMuscleMassKg": 30.5,
      "proteinPercent": 16.0,
      "visceralFatRating": 5.0,
      "bmrKcal": 1500.0,
      "ecwKg": 16.0,
      "icwKg": 22.5,
      "bcmKg": 28.0,
      "ecwTbwRatioPct": 41.0,
      "writtenRecordCount": 6,
      "dataOriginPackageName": "com.miscalebridge.app",
      "dataOriginAppLabel": null
    }
  ]
}"""
