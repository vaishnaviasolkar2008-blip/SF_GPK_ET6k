package com.stayfinder.khamgaon

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.flutter.embedding.android.FlutterActivity
import java.io.File
import java.io.FileOutputStream

class MainActivity : FlutterActivity() {

    private val reqCameraPermission = 2001
    private val reqCaptureImage = 2003
    private var pendingPrefix: String = "SF_LIVE"
    private var targetCaptureFile: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleDeepLinkIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val data: Uri? = intent?.data ?: return
        if (data.scheme == "stayfinder" && data.host == "capture_photo") {
            pendingPrefix = data.getQueryParameter("prefix") ?: "SF_LIVE"
            if (!isCameraGranted()) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.CAMERA),
                    reqCameraPermission
                )
            } else {
                launchLatestCaptureCamera()
            }
        }
    }

    private fun isCameraGranted(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun getLatestCaptureFile(): File {
        val storageDir: File = getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: cacheDir
        if (!storageDir.exists()) storageDir.mkdirs()
        return File(storageDir, "latest_capture.jpg")
    }

    private fun launchLatestCaptureCamera() {
        try {
            val outFile = getLatestCaptureFile()
            targetCaptureFile = outFile
            val authority = "$packageName.fileprovider"
            val photoUri = FileProvider.getUriForFile(this, authority, outFile)

            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, photoUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            startActivityForResult(intent, reqCaptureImage)
        } catch (_: ActivityNotFoundException) {
        } catch (_: Exception) {
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == reqCameraPermission) {
            val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            if (granted) {
                launchLatestCaptureCamera()
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == reqCaptureImage && resultCode == RESULT_OK) {
            val outFile = targetCaptureFile ?: getLatestCaptureFile()
            if (!outFile.exists() || outFile.length() == 0L) {
                val fallbackUri = data?.data
                if (fallbackUri != null) {
                    try {
                        contentResolver.openInputStream(fallbackUri)?.use { input ->
                            FileOutputStream(outFile).use { output -> input.copyTo(output) }
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }
    }
}
