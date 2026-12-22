package com.stayfinder.khamgaon

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import java.io.File

class MainActivity : FlutterActivity() {

    private val channelName = "com.stayfinder.khamgaon/camera"
    private var pendingPhotoFile: File? = null
    private var pendingResult: MethodChannel.Result? = null

    private val takePictureLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val result = pendingResult
            val file = pendingPhotoFile
            pendingResult = null
            pendingPhotoFile = null
            if (result != null) {
                if (success && file != null && file.exists()) {
                    result.success(file.absolutePath)
                } else {
                    result.error("CANCELLED", "Camera capture cancelled or failed", null)
                }
            }
        }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                launchCameraNow()
            } else {
                pendingResult?.error("PERMISSION_DENIED", "Camera permission denied", null)
                pendingResult = null
            }
        }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, channelName)
            .setMethodCallHandler { call, result ->
                when (call.method) {
                    "openCamera" -> {
                        pendingResult = result
                        checkAndOpenCamera()
                    }
                    else -> result.notImplemented()
                }
            }
    }

    private fun checkAndOpenCamera() {
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (granted) {
            launchCameraNow()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun launchCameraNow() {
        val dir = File(getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES), "StayFinder")
        if (!dir.exists()) dir.mkdirs()

        val photoFile = File(dir, "live_${System.currentTimeMillis()}.jpg")
        pendingPhotoFile = photoFile

        val authority = "$packageName.fileprovider"
        val uri: Uri = FileProvider.getUriForFile(this, authority, photoFile)

        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, uri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }

        if (intent.resolveActivity(packageManager) != null) {
            takePictureLauncher.launch(intent)
        } else {
            pendingResult?.error("NO_CAMERA", "No camera app found", null)
            pendingResult = null
        }
    }
}
