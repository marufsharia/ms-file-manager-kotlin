package com.example.file_manager

import android.app.AlertDialog
import android.content.Context
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.documentfile.provider.DocumentFile
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

class FileListAdapter(
    private val context: Context,
    private val onItemClick: (FileItem) -> Unit,
    private val onRenameClick: (FileItem, String) -> Unit,
    private val onDeleteClick: (FileItem) -> Unit,
    private val onSelectionModeChanged: (Boolean) -> Unit = {},
    private val onFolderDetailsClick: (FileItem) -> Unit = {} // Add this callback
) : ListAdapter<FileItem, FileListAdapter.FileViewHolder>(DiffCallback()) {

    private val selectedItems = mutableSetOf<FileItem>()
    private var selectionMode = false

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FileViewHolder {
        val view = LayoutInflater.from(context).inflate(R.layout.item_file, parent, false)
        return FileViewHolder(view)
    }

    override fun onBindViewHolder(holder: FileViewHolder, position: Int) {
        val item = getItem(position)
        Log.d("Adapter", "Binding item at position $position: ${item.name}")
        holder.bind(item)
    }

    inner class FileViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvName: TextView = itemView.findViewById(R.id.tvFileName)
        private val tvDetails: TextView = itemView.findViewById(R.id.tvFileDetails)
        private val tvDate: TextView = itemView.findViewById(R.id.tvModifyDate)
        private val ivIcon: ImageView = itemView.findViewById(R.id.ivFileIcon)
        private val cbSelect: CheckBox = itemView.findViewById(R.id.cbSelect)

        fun bind(item: FileItem) {
            tvName.text = item.name

            // Show detailed information for folders, size for files
            tvDetails.text = if (item.isDirectory) {
                item.displayDetailedInfo // Shows "2 folders, 5 files" or "7 items"
            } else {
                item.displayDetails // Shows file size
            }

            // Show modification date
            tvDate.text = item.displayModifyDate

            // Set appropriate icon based on file type
            ivIcon.setImageResource(
                when {
                    item.isDirectory -> R.drawable.ic_folder
                    item.name.endsWith(".pdf", true) -> R.drawable.ic_pdf
                    item.name.endsWith(".mp3", true) || item.name.endsWith(".wav", true) ||
                            item.name.endsWith(".ogg", true) || item.name.endsWith(
                        ".m4a",
                        true
                    ) -> R.drawable.ic_music

                    item.name.endsWith(".mp4", true) || item.name.endsWith(".avi", true) ||
                            item.name.endsWith(".mkv", true) || item.name.endsWith(
                        ".mov",
                        true
                    ) -> R.drawable.ic_video

                    item.name.endsWith(".jpg", true) || item.name.endsWith(".jpeg", true) ||
                            item.name.endsWith(".png", true) || item.name.endsWith(
                        ".gif",
                        true
                    ) -> R.drawable.ic_image

                    item.name.endsWith(".zip", true) || item.name.endsWith(".rar", true) ||
                            item.name.endsWith(".7z", true) -> R.drawable.ic_zip

                    item.name.endsWith(".doc", true) || item.name.endsWith(".docx", true) ||
                            item.name.endsWith(".txt", true) -> R.drawable.ic_document

                    item.name.endsWith(".xls", true) || item.name.endsWith(
                        ".xlsx",
                        true
                    ) -> R.drawable.ic_document

                    item.name.endsWith(".ppt", true) || item.name.endsWith(
                        ".pptx",
                        true
                    ) -> R.drawable.ic_document

                    else -> R.drawable.ic_file
                }
            )

            cbSelect.visibility = if (selectionMode) View.VISIBLE else View.GONE
            cbSelect.isChecked = selectedItems.contains(item)

            itemView.setOnClickListener {
                if (selectionMode) {
                    toggleSelection(item)
                } else {
                    onItemClick(item)
                }
            }

            itemView.setOnLongClickListener {
                if (!selectionMode) {
                    // For folders, show detailed information
                    if (item.isDirectory) {
                        onFolderDetailsClick(item) // Use the callback instead
                    } else {
                        selectionMode = true
                        toggleSelection(item)
                        notifyDataSetChanged()
                        onSelectionModeChanged(true)
                    }
                }
                true
            }
        }
    }

    private fun toggleSelection(item: FileItem) {
        if (selectedItems.contains(item)) {
            selectedItems.remove(item)
            // If no items selected, exit selection mode
            if (selectedItems.isEmpty()) {
                selectionMode = false
                onSelectionModeChanged(false)
            }
        } else {
            selectedItems.add(item)
        }
        val position = currentList.indexOf(item)
        if (position != -1) {
            notifyItemChanged(position)
        }
    }

    fun cancelSelectionMode() {
        selectedItems.clear()
        selectionMode = false
        notifyDataSetChanged()
        onSelectionModeChanged(false)
    }

    fun isSelectionModeActive() = selectionMode

    fun selectAllItems() {
        if (currentList.isNotEmpty()) {
            selectedItems.clear()
            selectedItems.addAll(currentList)
            selectionMode = true
            notifyDataSetChanged()
            onSelectionModeChanged(true)
        }
    }

    fun renameSelectedItems(context: Context) {
        if (selectedItems.size != 1) {
            Toast.makeText(context, "Please select exactly one item to rename", Toast.LENGTH_SHORT)
                .show()
            return
        }

        val item = selectedItems.first()
        showRenameDialog(context, item)
    }

    private fun showRenameDialog(context: Context, item: FileItem) {
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_rename, null)
        val editText = dialogView.findViewById<EditText>(R.id.etNewName)
        editText.setText(item.name)

        AlertDialog.Builder(context)
            .setTitle("Rename File")
            .setView(dialogView)
            .setPositiveButton("Rename") { _, _ ->
                val newName = editText.text.toString().trim()
                if (newName.isNotEmpty() && newName != item.name) {
                    onRenameClick(item, newName)
                    cancelSelectionMode()
                } else {
                    Toast.makeText(context, "Please enter a different name", Toast.LENGTH_SHORT)
                        .show()
                }
            }
            .setNegativeButton("Cancel") { dialog, _ ->
                dialog.dismiss()
            }
            .show()
    }

    fun deleteSelectedItems() {
        if (selectedItems.isNotEmpty()) {
            AlertDialog.Builder(context)
                .setTitle("Delete Files")
                .setMessage("Are you sure you want to delete ${selectedItems.size} item(s)?")
                .setPositiveButton("Delete") { _, _ ->
                    selectedItems.forEach { item ->
                        onDeleteClick(item)
                    }
                    cancelSelectionMode()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    fun showDetailsForSelectedItem(context: Context) {
        if (selectedItems.size != 1) {
            Toast.makeText(
                context,
                "Please select exactly one item to view details",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val item = selectedItems.first()
        val file = File(item.path)
        val details = """
            Name: ${file.name}
            Path: ${file.path}
            Size: ${formatFileSize(file.length())}
            Type: ${if (file.isDirectory) "Directory" else "File"}
            Last Modified: ${
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(
                file.lastModified()
            )
        }
            Can Read: ${file.canRead()}
            Can Write: ${file.canWrite()}
        """.trimIndent()

        AlertDialog.Builder(context)
            .setTitle("File Details")
            .setMessage(details)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun formatFileSize(size: Long): String {
        if (size <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (Math.log10(size.toDouble()) / Math.log10(1024.0)).toInt()
        return String.format(
            "%.2f %s",
            size / Math.pow(1024.0, digitGroups.toDouble()),
            units[digitGroups.coerceAtMost(4)]
        )
    }

    fun moveSelectedItems(destination: File, context: Context) {
        if (selectedItems.isEmpty()) {
            Toast.makeText(context, "No items selected", Toast.LENGTH_SHORT).show()
            return
        }

        if (!destination.exists() || !destination.isDirectory) {
            Toast.makeText(context, "Invalid destination directory", Toast.LENGTH_SHORT).show()
            return
        }

        var successCount = 0
        var failCount = 0

        selectedItems.forEach { item ->
            val sourceFile = File(item.path)
            val destFile = File(destination, sourceFile.name)

            try {
                if (sourceFile.renameTo(destFile)) {
                    successCount++
                } else {
                    failCount++
                    Log.e("FileMove", "Failed to move: ${sourceFile.name}")
                }
            } catch (e: SecurityException) {
                failCount++
                Log.e("FileMove", "Permission denied: ${e.message}")
            } catch (e: Exception) {
                failCount++
                Log.e("FileMove", "Error moving file: ${e.message}")
            }
        }

        val message = when {
            successCount > 0 && failCount == 0 -> "Successfully moved $successCount item(s)"
            successCount > 0 && failCount > 0 -> "Moved $successCount item(s), failed: $failCount"
            else -> "Failed to move items"
        }

        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        cancelSelectionMode()
    }

    fun moveSelectedItemsUsingDocumentFile(destination: DocumentFile, context: Context) {
        if (selectedItems.isEmpty()) {
            Toast.makeText(context, "No items selected", Toast.LENGTH_SHORT).show()
            return
        }

        Toast.makeText(context, "Moving files using DocumentFile API", Toast.LENGTH_SHORT).show()
        // Implementation for DocumentFile-based move would go here
        cancelSelectionMode()
    }

    class DiffCallback : DiffUtil.ItemCallback<FileItem>() {
        override fun areItemsTheSame(oldItem: FileItem, newItem: FileItem): Boolean {
            return oldItem.path == newItem.path
        }

        override fun areContentsTheSame(oldItem: FileItem, newItem: FileItem): Boolean {
            return oldItem == newItem
        }
    }
}