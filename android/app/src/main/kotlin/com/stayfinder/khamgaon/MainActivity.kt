package com.stayfinder.khamgaon

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : FlutterActivity() {

    private val cameraChannelName = "com.stayfinder.khamgaon/camera"
    private val permissionChannelName = "com.stayfinder.khamgaon/permissions"

    private val reqCameraPermission = 2001
    private val reqLocationPermission = 2002
    private val reqCaptureImage = 2003

    private var pendingPermissionResult: MethodChannel.Result? = null
    private var pendingCameraResult: MethodChannel.Result? = null
    private var currentPhotoFile: File? = null
    private var currentPhotoUri: Uri? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, permissionChannelName)
            .setMethodCallHandler { call, result ->
                handlePermissionCall(call, result)
            }

        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, cameraChannelName)
            .setMethodCallHandler { call, result ->
                handleCameraCall(call, result)
            }
    }

    private fun handlePermissionCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "checkCameraPermission" -> {
                val granted = isPermissionGranted(Manifest.permission.CAMERA)
                result.success(granted)
            }
            "requestCameraPermission" -> {
                requestSinglePermission(Manifest.permission.CAMERA, reqCameraPermission, result)
            }
            "checkLocationPermission" -> {
                val granted = isPermissionGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
                    isPermissionGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
                result.success(granted)
            }
            "requestLocationPermission" -> {
                requestLocationPermissions(result)
            }
            "openAppSettings" -> {
                try {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", packageName, null)
                    )
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(intent)
                    result.success(true)
                } catch (e: Exception) {
                    result.error("SETTINGS_ERROR", e.message, null)
                }
            }
            else -> result.notImplemented()
        }
    }

    private fun handleCameraCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "openCamera" -> {
                val prefix = call.argument<String>("prefix") ?: "SF_LIVE"
                if (!isPermissionGranted(Manifest.permission.CAMERA)) {
                    pendingCameraResult = result
                    pendingPermissionResult = null
                    ActivityCompat.requestPermissions(
                        this,
                        arrayOf(Manifest.permission.CAMERA),
                        reqCameraPermission
                    )
                    return
                }
                launchCameraIntent(prefix, result)
            }
            "getLastPhotoPath" -> {
                result.success(currentPhotoFile?.absolutePath ?: "")
            }
            "cleanupTempPhotos" -> {
                val deleted = cleanupTempPhotos()
                result.success(deleted)
            }
            else -> result.notImplemented()
        }
    }

    private fun isPermissionGranted(permission: String): Boolean {
        return ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestSinglePermission(
        permission: String,
        requestCode: Int,
        result: MethodChannel.Result
    ) {
        if (isPermissionGranted(permission)) {
            result.success(true)
            return
        }
        if (pendingPermissionResult != null) {
            result.error("BUSY", "Another permission request is already in progress.", null)
            return
        }
        pendingPermissionResult = result
        ActivityCompat.requestPermissions(this, arrayOf(permission), requestCode)
    }

    private fun requestLocationPermissions(result: MethodChannel.Result) {
        val fineGranted = isPermissionGranted(Manifest.permission.ACCESS_FINE_LOCATION)
        val coarseGranted = isPermissionGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (fineGranted || coarseGranted) {
            result.success(true)
            return
        }
        if (pendingPermissionResult != null) {
            result.error("BUSY", "Another permission request is already in progress.", null)
            return
        }
        pendingPermissionResult = result
        ActivityCompat.requestPermissions(
            this,
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ),
            reqLocationPermission
        )
    }

    private fun launchCameraIntent(prefix: String, result: MethodChannel.Result) {
        try {
            val photoFile = createImageFile(prefix)
            val authority = "$packageName.fileprovider"
            val photoUri = FileProvider.getUriForFile(this, authority, photoFile)

            currentPhotoFile = photoFile
            currentPhotoUri = photoUri
            pendingCameraResult = result

            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                putExtra(MediaStore.EXTRA_OUTPUT, photoUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }

            startActivityForResult(intent, reqCaptureImage)
        } catch (e: ActivityNotFoundException) {
            pendingCameraResult = null
            result.error("NO_CAMERA_APP", "No camera application found on device.", null)
        } catch (e: IOException) {
            pendingCameraResult = null
            result.error("FILE_ERROR", "Failed to allocate image file: ${e.message}", null)
        } catch (e: Exception) {
            pendingCameraResult = null
            result.error("CAMERA_ERROR", e.message, null)
        }
    }

    @Throws(IOException::class)
    private fun createImageFile(prefix: String): File {
        val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val storageDir: File = getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: cacheDir
        if (!storageDir.exists()) {
            storageDir.mkdirs()
        }
        return File.createTempFile("${prefix}_${timeStamp}_", ".jpg", storageDir)
    }

    private fun cleanupTempPhotos(): Int {
        var count = 0
        val dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: return 0
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.name.endsWith(".jpg", ignoreCase = true)) {
                if (file.delete()) count++
            }
        }
        return count
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED

        when (requestCode) {
            reqCameraPermission -> {
                pendingPermissionResult?.success(granted)
                pendingPermissionResult = null

                val camRes = pendingCameraResult
                if (camRes != null) {
                    if (granted) {
                        launchCameraIntent("SF_LIVE", camRes)
                    } else {
                        pendingCameraResult = null
                        camRes.error("CAMERA_PERMISSION_DENIED", "Camera permission was denied.", null)
                    }
                }
            }
            reqLocationPermission -> {
                val anyGranted = grantResults.any { it == PackageManager.PERMISSION_GRANTED }
                pendingPermissionResult?.success(anyGranted)
                pendingPermissionResult = null
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        if (requestCode == reqCaptureImage) {
            val camRes = pendingCameraResult
            pendingCameraResult = null

            if (camRes == null) return

            if (resultCode == RESULT_OK) {
                val outFile = currentPhotoFile
                if (outFile != null && outFile.exists() && outFile.length() > 0L) {
                    camRes.success(outFile.absolutePath)
                    return
                }
                val fallbackUri = data?.data
                if (fallbackUri != null) {
                    val copied = copyUriToTempFile(fallbackUri)
                    if (copied != null && copied.exists() && copied.length() > 0L) {
                        currentPhotoFile = copied
                        camRes.success(copied.absolutePath)
                        return
                    }
                }
                camRes.error("EMPTY_PHOTO", "Captured photo file is empty or missing.", null)
            } else if (resultCode == RESULT_CANCELED) {
                currentPhotoFile?.let { if (it.exists()) it.delete() }
                camRes.success("")
            } else {
                camRes.error("CAPTURE_FAILED", "Camera capture failed with code $resultCode", null)
            }
        }
    }

    private fun copyUriToTempFile(uri: Uri): File? {
        return try {
            val dest = createImageFile("SF_URI")
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output ->
                    input.copyTo(output)
                }
            }
            dest
        } catch (_: Exception) {
            null
        }
    }
}
