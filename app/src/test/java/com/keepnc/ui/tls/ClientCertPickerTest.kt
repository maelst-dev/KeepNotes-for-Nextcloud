package com.keepnc.ui.tls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ClientCertPickerTest {

    @Test
    fun `normalizePickerUrl accepts https URLs and normalizes Nextcloud suffixes`() {
        assertEquals(
            "https://cloud.example.com/",
            ClientCertPicker.normalizePickerUrl("  https://cloud.example.com/  ")
        )
        assertEquals(
            "https://cloud.example.com/nextcloud",
            ClientCertPicker.normalizePickerUrl("https://cloud.example.com/nextcloud/index.php/apps/notes")
        )
    }

    @Test
    fun `normalizePickerUrl prepends https for bare hostnames`() {
        assertEquals(
            "https://cloud.example.com/",
            ClientCertPicker.normalizePickerUrl("cloud.example.com")
        )
        assertEquals(
            "https://cloud.example.com/nc",
            ClientCertPicker.normalizePickerUrl("cloud.example.com/nc/")
        )
    }

    @Test
    fun `normalizePickerUrl returns null for blank or non-https URLs`() {
        assertNull(ClientCertPicker.normalizePickerUrl(null))
        assertNull(ClientCertPicker.normalizePickerUrl(""))
        assertNull(ClientCertPicker.normalizePickerUrl("   "))
        assertNull(ClientCertPicker.normalizePickerUrl("http://cloud.example.com"))
        assertNull(ClientCertPicker.normalizePickerUrl("ftp://cloud.example.com"))
    }
}
