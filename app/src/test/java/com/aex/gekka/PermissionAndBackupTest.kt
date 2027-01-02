package com.aex.gekka

import com.aex.gekka.domain.repository.PermissionStateStore
import com.aex.gekka.ui.camera.PermissionStateHelper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PermissionAndBackupTest {

    private fun resolveProjectRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".")
        repeat(4) {
            if (File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir.parentFile ?: return dir
        }
        error("Unable to locate Gekka project root")
    }

    @Test
    fun `PermissionStateHelper delegates to bound PermissionStateStore`() = runTest {
        val fakeStore = object : PermissionStateStore {
            var preloaded = false
            val requested = mutableSetOf<String>()
            override suspend fun preload() {
                preloaded = true
            }

            override fun wasRequested(permission: String): Boolean = permission in requested

            override fun markRequested(permission: String) {
                requested += permission
            }
        }

        PermissionStateHelper.bindStore(fakeStore)
        val context = RuntimeEnvironment.getApplication()
        PermissionStateHelper.preload(context)
        assertTrue(fakeStore.preloaded)
        assertFalse(PermissionStateHelper.wasRequested(context, android.Manifest.permission.CAMERA))

        PermissionStateHelper.markRequested(context, android.Manifest.permission.CAMERA)
        assertTrue(PermissionStateHelper.wasRequested(context, android.Manifest.permission.CAMERA))
    }

    @Test
    fun `data_extraction_rules excludes permission DataStore from device transfer and backup`() {
        val root = resolveProjectRoot()
        val rules = File(root, "app/src/main/res/xml/data_extraction_rules.xml").readText(Charsets.UTF_8)
        assertFalse(rules.contains("path=\"datastore/\""))
        assertFalse(rules.contains("gekka_permissions.preferences_pb"))
        assertTrue(rules.contains("datastore/gekka_settings.preferences_pb"))
        assertTrue(rules.contains("<exclude domain=\"database\" path=\".\""))
        assertTrue(rules.contains("<exclude domain=\"external\" path=\".\""))
        assertTrue(rules.contains("<exclude domain=\"root\" path=\".\""))
    }

    @Test
    fun `app module does not depend on datastore-preferences directly`() {
        val root = resolveProjectRoot()
        val appGradle = File(root, "app/build.gradle.kts").readText(Charsets.UTF_8)
        assertFalse(appGradle.contains("androidx.datastore.preferences"))
    }
}
