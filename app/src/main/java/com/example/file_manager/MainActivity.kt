package com.example.file_manager

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.Settings
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : AppCompatActivity() {

    private val REQUEST_CODE_PICK_DIRECTORY = 1001

    private lateinit var rvFileList: RecyclerView
    private lateinit var adapter: FileListAdapter
    private lateinit var btnDelete: Button
    private lateinit var btnRename: Button
    private lateinit var btnDetails: Button
    private lateinit var btnCancelSelection: Button
    private lateinit var cardView: CardView
    private lateinit var viewAll: TextView

    private val rootDirectory = Environment.getExternalStorageDirectory()
    private lateinit var currentDirectory: File

    @RequiresApi(Build.VERSION_CODES.R)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize views
        rvFileList = findViewById(R.id.rvFileList)
        btnDelete = findViewById(R.id.btnDelete)
        btnRename = findViewById(R.id.btnRename)
        btnDetails = findViewById(R.id.btnDetails)
        btnCancelSelection = findViewById(R.id.btnCancelSelection)
        cardView = findViewById(R.id.cardView)
        viewAll = findViewById(R.id.tv_view_all)

        // Request All Files Access if needed
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                requestStoragePermission()
            }
        }
        displayStorageInfo();
        // Initialize adapter
        // Initialize adapter
        adapter = FileListAdapter(
            this,
            onItemClick = { fileItem ->
                if (fileItem.isDirectory) {
                    navigateToDirectory(fileItem)
                } else {
                    openFile(fileItem.file)
                }
            },
            onRenameClick = { fileItem, newName ->
                renameFile(fileItem, newName)
            },
            onDeleteClick = { fileItem ->
                deleteFile(fileItem)
            },
            onSelectionModeChanged = { isSelectionMode ->
                updateSelectionButtonsVisibility(isSelectionMode)
            },
            onFolderDetailsClick = { fileItem -> // Add this callback
                showFolderDetails(fileItem)
            }
        )

// Make sure these lines are called:
        rvFileList.layoutManager = LinearLayoutManager(this)
        rvFileList.adapter = adapter

// Test with root directory
        currentDirectory = rootDirectory
        listFiles(currentDirectory)

        // Button actions
        btnCancelSelection.setOnClickListener {
            adapter.cancelSelectionMode()
            updateSelectionButtonsVisibility(false)
        }

        btnRename.setOnClickListener {
            adapter.renameSelectedItems(this)
        }

        btnDetails.setOnClickListener {
            adapter.showDetailsForSelectedItem(this)
        }

        btnDelete.setOnClickListener {
            adapter.deleteSelectedItems()
        }

        findViewById<Button>(R.id.btnSelectALl).setOnClickListener {
            adapter.selectAllItems()
        }

        viewAll.setOnClickListener {
            val ll = findViewById<LinearLayout>(R.id.ll_selection_buttons)
            if (cardView.visibility == View.VISIBLE) {
                cardView.visibility = View.GONE
                ll.visibility = View.VISIBLE
                viewAll.text = "Go to dashboard"
            } else {
                cardView.visibility = View.VISIBLE
                ll.visibility = View.GONE
                viewAll.text = "View all"
            }
        }

        findViewById<Button>(R.id.btnMove).setOnClickListener {
            pickDestinationDirectoryForMove()
        }

        // Hide selection buttons initially
        updateSelectionButtonsVisibility(false)

        displayStorageInfo()
        displayFileSizes()
    }

    private fun updateSelectionButtonsVisibility(visible: Boolean) {
        val selectionButtons = findViewById<LinearLayout>(R.id.ll_selection_buttons)
        selectionButtons.visibility = if (visible) View.VISIBLE else View.GONE
    }

    // Call this when user long-clicks on a folder to get detailed recursive count
    private fun showFolderDetails(fileItem: FileItem) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val detailedItem = FileItem.fromFile(fileItem.file, calculateRecursive = true)

                withContext(Dispatchers.Main) {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Folder Details")
                        .setMessage(
                            """
                        Name: ${detailedItem.name}
                        Total Items: ${detailedItem.count}
                        Folders: ${detailedItem.folderCount}
                        Files: ${detailedItem.fileCount}
                        Size: ${detailedItem.displayDetails}
                        Modified: ${detailedItem.displayModifyDate}
                        """.trimIndent()
                        )
                        .setPositiveButton("OK", null)
                        .show()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@MainActivity,
                        "Error getting folder details",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun requestStoragePermission() {
        try {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
            intent.data = Uri.parse("package:$packageName")
            startActivity(intent)
        } catch (e: Exception) {
            Log.e("Permission", "Error requesting storage permission", e)
        }
    }

    private fun renameFile(fileItem: FileItem, newName: String) {
        if (newName.isBlank()) {
            Toast.makeText(this, "File name cannot be empty", Toast.LENGTH_SHORT).show()
            return
        }

        val oldFile = File(fileItem.path)
        val newFile = File(oldFile.parent, newName)

        try {
            if (oldFile.exists() && !newFile.exists() && oldFile.renameTo(newFile)) {
                Toast.makeText(
                    this,
                    "Renamed ${oldFile.name} to ${newFile.name}",
                    Toast.LENGTH_SHORT
                ).show()
                listFiles(currentDirectory)
            } else {
                Toast.makeText(this, "Failed to rename file", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Log.e("FileRename", "Error renaming file: ${e.message}")
            Toast.makeText(this, "Error renaming file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun deleteFile(fileItem: FileItem) {
        val file = File(fileItem.path)
        try {
            if (file.exists()) {
                if (file.isDirectory) {
                    deleteRecursive(file)
                } else {
                    file.delete()
                }
                Toast.makeText(this, "Deleted ${file.name}", Toast.LENGTH_SHORT).show()
                listFiles(currentDirectory)
            }
        } catch (e: Exception) {
            Log.e("FileDelete", "Error deleting file: ${e.message}")
            Toast.makeText(this, "Error deleting file", Toast.LENGTH_SHORT).show()
        }
    }

    private fun deleteRecursive(file: File) {
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                deleteRecursive(child)
            }
        }
        file.delete()
    }

    private fun pickDestinationDirectoryForMove() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        startActivityForResult(intent, REQUEST_CODE_PICK_DIRECTORY)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CODE_PICK_DIRECTORY && resultCode == Activity.RESULT_OK) {
            val uri = data?.data ?: return
            contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )

            val selectedDirectory = DocumentFile.fromTreeUri(this, uri)
            selectedDirectory?.let {
                val destinationPath = getPathFromTreeUri(uri)
                if (destinationPath != null) {
                    adapter.moveSelectedItems(File(destinationPath), this)
                }
            }
        }
    }

    private fun getPathFromTreeUri(uri: Uri): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return getFullPathFromTreeUri(uri)
        }
        return uri.path?.replace("/tree/primary:", Environment.getExternalStorageDirectory().path)
    }

    @SuppressLint("Range")
    private fun getFullPathFromTreeUri(uri: Uri): String? {
        var fullPath: String? = null
        val docId = DocumentsContract.getTreeDocumentId(uri)
        val split = docId.split(":").toTypedArray()
        if (split.size >= 2) {
            val type = split[0]
            val path = split[1]
            fullPath = when (type) {
                "primary" -> Environment.getExternalStorageDirectory().absolutePath + "/" + path
                else -> "/storage/$type/$path"
            }
        }
        return fullPath
    }

    private fun navigateToDirectory(directory: FileItem) {
        currentDirectory = File(directory.path)
        listFiles(currentDirectory)

        // Update toolbar title with current directory
        supportActionBar?.title = currentDirectory.name
    }

    private fun listFiles(directory: File) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Log.d("FileList", "Listing files in: ${directory.absolutePath}")

                val files = directory.listFiles()

                if (files == null) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            this@MainActivity,
                            "Cannot access this directory",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    return@launch
                }

                val sortedFiles = files.sortedWith(
                    compareBy(
                        { !it.isDirectory }, // Directories first
                        { it.name.lowercase() } // Then alphabetically
                    ))

                // Use non-recursive count for better performance in main listing
                val fileItems = sortedFiles.map { file ->
                    FileItem.fromFile(file, calculateRecursive = false)
                }

                Log.d("FileList", "Found ${fileItems.size} items")

                withContext(Dispatchers.Main) {
                    adapter.submitList(fileItems)

                    // Show empty state if no files
                    if (fileItems.isEmpty()) {
                        Toast.makeText(
                            this@MainActivity,
                            "No files in this directory",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (e: SecurityException) {
                Log.e("FileList", "Security exception: ${e.message}")
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@MainActivity,
                        "Permission denied to access this directory",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            } catch (e: Exception) {
                Log.e("FileList", "Error listing files: ${e.message}")
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Error listing files", Toast.LENGTH_SHORT)
                        .show()
                }
            }
        }
    }

    private fun openFile(file: File) {
        try {
            val uri = FileProvider.getUriForFile(
                this,
                "${packageName}.provider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW)
            intent.setDataAndType(uri, getMimeType(file))
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

            if (intent.resolveActivity(packageManager) != null) {
                startActivity(intent)
            } else {
                Toast.makeText(this, "No app available to open this file", Toast.LENGTH_SHORT)
                    .show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Error opening file", Toast.LENGTH_SHORT).show()
            Log.e("FileOpen", "Error: ${e.message}")
        }
    }

    private fun getMimeType(file: File): String {
        return when (file.extension.lowercase()) {
            "jpg", "jpeg", "png", "gif", "bmp", "webp" -> "image/*"
            "mp3", "wav", "ogg", "m4a", "flac", "aac" -> "audio/*"
            "mp4", "avi", "mkv", "mov", "wmv", "3gp", "webm" -> "video/*"
            "pdf" -> "application/pdf"
            "doc", "docx" -> "application/msword"
            "xls", "xlsx" -> "application/vnd.ms-excel"
            "ppt", "pptx" -> "application/vnd.ms-powerpoint"
            "txt" -> "text/plain"
            "zip", "rar" -> "application/zip"
            else -> "*/*"
        }
    }


    @SuppressLint("GestureBackNavigation")
    override fun onBackPressed() {
        Log.d("BackPress", "Back pressed - Selection mode: ${adapter.isSelectionModeActive()}")

        // Priority 1: Exit selection mode if active
        if (adapter.isSelectionModeActive()) {
            adapter.cancelSelectionMode()
            updateSelectionButtonsVisibility(false)
            return
        }

        // Priority 2: Navigate to parent directory if not in root
        val isRootDirectory = currentDirectory.absolutePath == rootDirectory.absolutePath
        if (!isRootDirectory) {
            val parentDir = currentDirectory.parentFile
            if (parentDir != null && parentDir.exists() && parentDir.canRead()) {
                currentDirectory = parentDir
                listFiles(currentDirectory)
                updateActionBarTitle()
                return
            }
        }

        // Priority 3: Show exit confirmation if in root directory
        showExitConfirmationDialog()
    }

    private fun updateActionBarTitle() {
        supportActionBar?.title = if (currentDirectory == rootDirectory) {
            "MS File Manager"
        } else {
            currentDirectory.name
        }

        // Also update the subtitle to show current path
        supportActionBar?.subtitle = currentDirectory.absolutePath
    }

    private fun showExitConfirmationDialog() {
        AlertDialog.Builder(this)
            .setTitle("Exit File Manager")
            .setMessage("Do you want to exit the application?")
            .setPositiveButton("Yes, Exit") { dialog, which ->
                // Exit the app
                finish()
            }
            .setNegativeButton("Cancel") { dialog, which ->
                // Stay in the app, do nothing
                dialog.dismiss()
            }
            .setIcon(android.R.drawable.ic_dialog_alert)
            .setCancelable(true)
            .show()
    }

    private fun displayStorageInfo() {
        try {
            val storageTextView = findViewById<TextView>(R.id.storageInfoTextView)
            val progressBar = findViewById<ProgressBar>(R.id.progressBar)

            // Get storage statistics for external storage
            val path = Environment.getExternalStorageDirectory().path
            val stat = StatFs(path)

            // Calculate storage values
            val totalBytes = stat.totalBytes
            val availableBytes = stat.availableBytes
            val usedBytes = totalBytes - availableBytes

            // Convert to GB for display
            val usedGB = convertBytesToGB(usedBytes)
            val totalGB = convertBytesToGB(totalBytes)

            // Update the text view
            storageTextView.text = "$usedGB GB used of $totalGB GB"

            // Calculate and update progress bar (0-100)
            val progress = if (totalBytes > 0) {
                ((usedBytes.toDouble() / totalBytes.toDouble()) * 100).toInt()
            } else {
                0
            }

            progressBar.progress = progress

            Log.d(
                "StorageInfo",
                "Storage - Used: $usedBytes, Total: $totalBytes, Progress: $progress%"
            )

        } catch (e: Exception) {
            Log.e("StorageInfo", "Error displaying storage info: ${e.message}", e)
            val storageTextView = findViewById<TextView>(R.id.storageInfoTextView)
            storageTextView.text = "Error loading storage info"

            // Set progress bar to 0 on error
            val progressBar = findViewById<ProgressBar>(R.id.progressBar)
            progressBar.progress = 0
        }
    }


    private fun convertBytesToGB(bytes: Long): String {
        val gb = 1024.0 * 1024 * 1024
        val result = bytes / gb
        return if (result < 0.01 && result > 0) {
            "< 0.01" // Handle very small values
        } else {
            String.format("%.2f", result)
        }
    }

    private fun displayFileSizes() {
        val loadingImages = listOf(
            findViewById<ImageView>(R.id.loadingiv),
            findViewById<ImageView>(R.id.loadingiv2),
            findViewById<ImageView>(R.id.loadingiv3),
            findViewById<ImageView>(R.id.loadingiv4),
            findViewById<ImageView>(R.id.loadingiv5),
            findViewById<ImageView>(R.id.loadingiv6)
        )

        val textViews = listOf(
            findViewById<TextView>(R.id.imagesTextView),
            findViewById<TextView>(R.id.documentsTextView),
            findViewById<TextView>(R.id.musicTextView),
            findViewById<TextView>(R.id.videosTextView),
            findViewById<TextView>(R.id.ZippedTextView),
            findViewById<TextView>(R.id.unknownTextView)
        )

        // Show loading images and make text views visible
        loadingImages.forEach {
            it.visibility = View.VISIBLE
            Glide.with(this).load(R.drawable.loading).into(it)
        }

        // Make text views visible and set loading text
        textViews.forEach { textView ->
            textView.visibility = View.VISIBLE
            textView.text = "Calculating..."
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val storageDir = Environment.getExternalStorageDirectory()
                var totalImages = 0L
                var totalMusic = 0L
                var totalVideos = 0L
                var totalDocs = 0L
                var totalZipped = 0L
                var totalOther = 0L

                Log.d("FileSizes", "Starting file size calculation in: ${storageDir.absolutePath}")

                calculateSizes(storageDir) { file ->
                    try {
                        when {
                            file.isImageFile() -> {
                                totalImages += file.length()
                                Log.d("FileSizes", "Image: ${file.name} - ${file.length()} bytes")
                            }

                            file.isMusicFile() -> {
                                totalMusic += file.length()
                                Log.d("FileSizes", "Music: ${file.name} - ${file.length()} bytes")
                            }

                            file.isVideoFile() -> {
                                totalVideos += file.length()
                                Log.d("FileSizes", "Video: ${file.name} - ${file.length()} bytes")
                            }

                            file.isDocumentFile() -> {
                                totalDocs += file.length()
                                Log.d(
                                    "FileSizes",
                                    "Document: ${file.name} - ${file.length()} bytes"
                                )
                            }

                            file.isZippedFile() -> {
                                totalZipped += file.length()
                                Log.d("FileSizes", "Zipped: ${file.name} - ${file.length()} bytes")
                            }

                            else -> {
                                totalOther += file.length()
                                Log.d("FileSizes", "Other: ${file.name} - ${file.length()} bytes")
                            }
                        }
                    } catch (e: SecurityException) {
                        Log.w("FileSizes", "No permission to access: ${file.absolutePath}")
                    } catch (e: Exception) {
                        Log.e(
                            "FileSizes",
                            "Error processing file ${file.absolutePath}: ${e.message}"
                        )
                    }
                }

                Log.d(
                    "FileSizes", "Calculation completed: " +
                            "Images: ${totalImages}, " +
                            "Music: ${totalMusic}, " +
                            "Videos: ${totalVideos}, " +
                            "Docs: ${totalDocs}, " +
                            "Zipped: ${totalZipped}, " +
                            "Other: ${totalOther}"
                )

                withContext(Dispatchers.Main) {
                    loadingImages.forEach { it.visibility = View.INVISIBLE }

                    val gb = 1024.0 * 1024 * 1024
                    findViewById<TextView>(R.id.imagesTextView).text =
                        "${String.format("%.2f", totalImages / gb)} GB"
                    findViewById<TextView>(R.id.musicTextView).text =
                        "${String.format("%.2f", totalMusic / gb)} GB"
                    findViewById<TextView>(R.id.videosTextView).text =
                        "${String.format("%.2f", totalVideos / gb)} GB"
                    findViewById<TextView>(R.id.documentsTextView).text =
                        "${String.format("%.2f", totalDocs / gb)} GB"
                    findViewById<TextView>(R.id.ZippedTextView).text =
                        "${String.format("%.2f", totalZipped / gb)} GB"
                    findViewById<TextView>(R.id.unknownTextView).text =
                        "${String.format("%.2f", totalOther / gb)} GB"

                    // Log the final values
                    Log.d(
                        "FileSizes", "UI Updated: " +
                                "Images: ${String.format("%.2f", totalImages / gb)} GB, " +
                                "Music: ${String.format("%.2f", totalMusic / gb)} GB, " +
                                "Videos: ${String.format("%.2f", totalVideos / gb)} GB, " +
                                "Docs: ${String.format("%.2f", totalDocs / gb)} GB, " +
                                "Zipped: ${String.format("%.2f", totalZipped / gb)} GB, " +
                                "Other: ${String.format("%.2f", totalOther / gb)} GB"
                    )
                }
            } catch (e: Exception) {
                Log.e("FileSizes", "Error calculating file sizes: ${e.message}", e)
                withContext(Dispatchers.Main) {
                    loadingImages.forEach { it.visibility = View.INVISIBLE }
                    textViews.forEach { it.text = "Error" }
                    Toast.makeText(
                        this@MainActivity,
                        "Error calculating file sizes",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun calculateSizes(directory: File, action: (File) -> Unit) {
        try {
            if (!directory.exists() || !directory.canRead()) {
                Log.w("CalculateSizes", "Cannot read directory: ${directory.absolutePath}")
                return
            }

            val files = directory.listFiles() ?: return

            for (file in files) {
                try {
                    if (file.isFile) {
                        // Only process files that are readable and have content
                        if (file.canRead() && file.length() > 0) {
                            action(file)
                        }
                    } else if (file.isDirectory && !file.name.startsWith(".")) {
                        // Skip system directories to avoid permission issues and speed up calculation
                        val skipDirs = listOf(
                            "Android", "sys", "proc", "dev", "system", "cache", "recovery", "data"
                        )
                        if (file.name !in skipDirs && !file.absolutePath.contains("/Android/")) {
                            calculateSizes(file, action)
                        }
                    }
                } catch (e: SecurityException) {
                    Log.w("CalculateSizes", "No permission to access: ${file.absolutePath}")
                } catch (e: Exception) {
                    Log.e("CalculateSizes", "Error accessing: ${file.absolutePath}", e)
                }
            }
        } catch (e: SecurityException) {
            Log.w("CalculateSizes", "No permission to access directory: ${directory.absolutePath}")
        } catch (e: Exception) {
            Log.e("CalculateSizes", "Error accessing directory: ${directory.absolutePath}", e)
        }
    }

    private fun File.isImageFile(): Boolean {
        val imageExtensions =
            setOf("jpg", "jpeg", "png", "gif", "bmp", "webp", "heic", "ico", "svg")
        val extension = this.extension.lowercase()
        val isImage = extension in imageExtensions
        if (isImage && this.length() > 0) {
            Log.v("FileCheck", "Image file: ${this.name} - $extension")
        }
        return isImage
    }

    private fun File.isMusicFile(): Boolean {
        val musicExtensions = setOf("mp3", "wav", "ogg", "m4a", "flac", "aac", "wma", "mid", "midi")
        val extension = this.extension.lowercase()
        val isMusic = extension in musicExtensions
        if (isMusic && this.length() > 0) {
            Log.v("FileCheck", "Music file: ${this.name} - $extension")
        }
        return isMusic
    }

    private fun File.isVideoFile(): Boolean {
        val videoExtensions =
            setOf("mp4", "avi", "mkv", "mov", "wmv", "3gp", "webm", "flv", "m4v", "mpg", "mpeg")
        val extension = this.extension.lowercase()
        val isVideo = extension in videoExtensions
        if (isVideo && this.length() > 0) {
            Log.v("FileCheck", "Video file: ${this.name} - $extension")
        }
        return isVideo
    }

    private fun File.isDocumentFile(): Boolean {
        val documentExtensions =
            setOf("pdf", "doc", "docx", "txt", "xls", "xlsx", "ppt", "pptx", "rtf", "odt", "ods")
        val extension = this.extension.lowercase()
        val isDocument = extension in documentExtensions
        if (isDocument && this.length() > 0) {
            Log.v("FileCheck", "Document file: ${this.name} - $extension")
        }
        return isDocument
    }

    private fun File.isZippedFile(): Boolean {
        val zippedExtensions = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso")
        val extension = this.extension.lowercase()
        val isZipped = extension in zippedExtensions
        if (isZipped && this.length() > 0) {
            Log.v("FileCheck", "Zipped file: ${this.name} - $extension")
        }
        return isZipped
    }
}