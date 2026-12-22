package com.stayfinder.khamgaon

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

class MainActivity : AppCompatActivity() {

    private var pendingPhotoFile: File? = null
    private var pendingCallback: ((String?) -> Unit)? = null

    private val requestCameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                launchSystemCameraInternal()
            } else {
                pendingCallback?.invoke(null)
                pendingCallback = null
            }
        }

    private val takePictureLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val outPath = if (success) pendingPhotoFile?.absolutePath else null
            pendingCallback?.invoke(outPath)
            pendingCallback = null
            pendingPhotoFile = null
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    fun openNativeCamera(onResult: (String?) -> Unit) {
        pendingCallback = onResult
        val perm = Manifest.permission.CAMERA
        if (ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED) {
            launchSystemCameraInternal()
        } else {
            requestCameraPermissionLauncher.launch(perm)
        }
    }

    private fun launchSystemCameraInternal() {
        val dir = File(cacheDir, "stayfinder_camera").apply { mkdirs() }
        val photoFile = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        pendingPhotoFile = photoFile

        val authority = "${packageName}.fileprovider"
        val uri: Uri = FileProvider.getUriForFile(this, authority, photoFile)

        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, uri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        takePictureLauncher.launch(uri)
    }
}
