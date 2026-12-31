package com.example.limbuszhcn.selfupdate

import org.junit.Assert.*
import org.junit.Test

class AppUpdateChannelTest {
    @Test fun stableKeepsPublicUpdatesWhileLocalBuildHasNoReleaseCandidate() {
        assertTrue(AppUpdateChannel.usesPublicReleases("v1.1.20", publicDistribution = true))
        assertFalse(AppUpdateChannel.usesPublicReleases("v1.2.0-local", publicDistribution = true))
        assertTrue(AppUpdateState(294, knownVersionCode = 295).updateAvailable)
        val local = AppUpdateState(294, knownVersionCode = 295, publicChannel = false)
        assertFalse(local.updateAvailable)
        assertSame(local, local.withPublishedVersion(999))
    }

    @Test fun privateDistributionNeverUsesAnUpstreamRelease() {
        assertFalse(AppUpdateChannel.usesPublicReleases("v1.6.0", publicDistribution = false))
        assertFalse(AppUpdateChannel.usesPublicReleases("v1.6.0-local", publicDistribution = false))
    }
}
