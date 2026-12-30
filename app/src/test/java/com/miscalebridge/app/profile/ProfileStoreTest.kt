package com.miscalebridge.app.profile

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProfileStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val store by lazy {
        ProfileStore(PreferenceDataStoreFactory.create { folder.root.resolve("test.preferences_pb") })
    }

    private val earlier = UserProfile("AA:BB:CC:DD:EE:FF", "0".repeat(32), 170, 40, Sex.FEMALE, 1)
    private val imported = earlier.copy(bindkeyHex = "1".repeat(32), profileId = 2)

    @Test fun undoBringsTheEarlierSettingsBack() = runBlocking {
        store.save(earlier)
        store.setAutoWrite(true)
        val undo = store.save(imported, autoWrite = false)
        assertEquals(imported to false, stored())
        undo()
        assertEquals(earlier to true, stored())
    }

    @Test fun undoLeavesNoSettingsWhereThereWereNone() = runBlocking {
        store.save(imported, autoWrite = true)()
        assertEquals(null to false, stored())
    }

    @Test fun undoKeepsWhatWasChangedSince() = runBlocking {
        store.save(earlier)
        val undo = store.save(imported, autoWrite = false)
        store.setAutoWrite(true)
        undo()
        assertEquals(earlier to true, stored())
    }

    private suspend fun stored() = store.config.first() to store.autoWrite.first()
}
