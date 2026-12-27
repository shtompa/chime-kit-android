package com.chimekit.permission

import android.Manifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChimePermissionHelperTest {

    @Test
    fun permissionsByApiLevel_includeCorrectRecommendedEntries() {
        assertEquals(emptyList<String>(), ChimePermissions.recommended(sdkInt = 30))
        assertEquals(
            listOf(Manifest.permission.BLUETOOTH_CONNECT),
            ChimePermissions.recommended(sdkInt = 31)
        )
        assertEquals(
            listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS),
            ChimePermissions.recommended(sdkInt = 33)
        )
        assertEquals(
            listOf(Manifest.permission.RECORD_AUDIO),
            ChimePermissions.requiredFor(includeVideo = false)
        )
        assertEquals(
            listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA),
            ChimePermissions.requiredFor(includeVideo = true)
        )
    }

    @Test
    fun evaluateResult_missingRecommendedStillAllowsCall() {
        val result = ChimePermissionHelper.evaluateResult(
            grantResults = mapOf(
                Manifest.permission.RECORD_AUDIO to true,
                Manifest.permission.CAMERA to true,
                Manifest.permission.BLUETOOTH_CONNECT to false,
                Manifest.permission.POST_NOTIFICATIONS to false
            ),
            includeVideo = true,
            sdkInt = 34
        )
        assertTrue(result is ChimePermissionResult.GrantedWithDegraded)
        assertTrue(result.canStartCall)
        assertEquals(
            listOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.POST_NOTIFICATIONS),
            (result as ChimePermissionResult.GrantedWithDegraded).missingRecommended
        )
    }

    @Test
    fun evaluateResult_missingRequiredWithRationaleReturnsDenied() {
        val result = ChimePermissionHelper.evaluateResult(
            grantResults = mapOf(Manifest.permission.RECORD_AUDIO to false),
            includeVideo = false,
            sdkInt = 34,
            shouldShowRationale = { true }
        )
        assertTrue(result is ChimePermissionResult.Denied)
        assertFalse(result.canStartCall)
        assertTrue((result as ChimePermissionResult.Denied).shouldShowRationale)
    }

    @Test
    fun evaluateResult_missingRequiredWithoutRationaleReturnsPermanentlyDenied() {
        val result = ChimePermissionHelper.evaluateResult(
            grantResults = mapOf(Manifest.permission.RECORD_AUDIO to false),
            includeVideo = false,
            sdkInt = 34,
            shouldShowRationale = { false }
        )
        assertTrue(result is ChimePermissionResult.PermanentlyDenied)
        assertFalse(result.canStartCall)
    }
}
