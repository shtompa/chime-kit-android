package com.chimekit.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChimeBackgroundFiltersTest {

    @Test
    fun provider_formatsBlurNameWithClampedRadius() {
        val clamped = ChimeBackgroundFilter.clampBlurRadius(100f)
        val provider = ControllerBackedFilterProvider(
            filterName = "blur:$clamped",
            filter = ChimeBackgroundFilter.Blur(clamped),
            controllerFactory = { error("Should not instantiate controller for metadata check") }
        )
        assertEquals("blur:25.0", provider.filterName)
    }

    @Test
    fun provider_attachAndDetachIgnoreNonVideoCaptureSourceSafely() {
        var created = false
        val provider = ControllerBackedFilterProvider(
            filterName = "blur:7.5",
            filter = ChimeBackgroundFilter.Blur(),
            controllerFactory = {
                created = true
                error("Controller must not be created for invalid capture source")
            }
        )

        assertNull(provider.attach("not-a-capture-source"))
        provider.detach("not-a-capture-source")
        assertEquals(false, created)
    }
}
