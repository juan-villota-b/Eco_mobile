package com.juanvillota.eco.qa

import android.Manifest
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Confirms that the installed debug APK really declares the runtime
 * permissions the product needs and that the llama.cpp shared libraries are
 * extracted on install (legacy JNI packaging).
 */
@RunWith(AndroidJUnit4::class)
class ManifestAndNativeTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun declaresRequiredPermissions() {
        @Suppress("DEPRECATION")
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS,
        )
        val requested = info.requestedPermissions?.toSet().orEmpty()
        val required = listOf(
            Manifest.permission.CAMERA,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.INTERNET,
            Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.SCHEDULE_EXACT_ALARM,
            Manifest.permission.RECEIVE_BOOT_COMPLETED,
        )
        Log.i(TAG, "Permisos declarados: ${requested.sorted()}")
        for (permission in required) {
            assertTrue("El manifest no declara $permission", permission in requested)
        }
    }

    @Test
    fun extractsNativeLibrariesOnInstall() {
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val extract = context.applicationInfo.flags and ApplicationInfo.FLAG_EXTRACT_NATIVE_LIBS != 0
        Log.i(TAG, "nativeLibraryDir=$nativeDir extractNativeLibs=$extract")
        assertTrue("nativeLibraryDir no existe: $nativeDir", nativeDir.isDirectory)
        val required = listOf(
            "libai-chat.so",
            "libllama.so",
            "libggml.so",
            "libggml-cpu.so",
        )
        for (name in required) {
            val library = File(nativeDir, name)
            assertTrue("Falta $name en $nativeDir", library.isFile)
            assertTrue("$name está vacío", library.length() > 0L)
            Log.i(TAG, "$name -> ${library.length()} bytes")
        }
    }

    private companion object {
        const val TAG = "EcoQaManifest"
    }
}
