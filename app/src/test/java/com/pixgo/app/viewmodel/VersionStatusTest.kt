package com.pixgo.app.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Test

class VersionStatusTest {
    @Test
    fun `newer published version is marked outdated`() {
        assertEquals(
            VersionStatus.OUTDATED,
            resolveVersionStatus(currentVersion = "1.0.0", latestVersion = "v1.0.1")
        )
    }

    @Test
    fun `same published version is marked latest`() {
        assertEquals(
            VersionStatus.LATEST,
            resolveVersionStatus(currentVersion = "1.0.0", latestVersion = "v1.0.0")
        )
    }

    @Test
    fun `newer local version is still marked latest`() {
        assertEquals(
            VersionStatus.LATEST,
            resolveVersionStatus(currentVersion = "1.0.10", latestVersion = "1.0.2")
        )
    }

    @Test
    fun `missing release version is an invalid check result`() {
        assertEquals(
            VersionStatus.ERROR,
            resolveVersionStatus(currentVersion = "1.0.0", latestVersion = "")
        )
    }

    @Test
    fun `no published release is reported separately from an invalid response`() {
        assertEquals(
            VersionStatus.NO_RELEASE,
            resolveVersionStatus(currentVersion = "1.0.0", latestVersion = null)
        )
    }
}
