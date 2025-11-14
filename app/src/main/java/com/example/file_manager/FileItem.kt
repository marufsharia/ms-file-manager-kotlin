package com.example.file_manager

import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FileItem(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val file: File,
    val size: Long = 0L,
    val count: Int = 0, // Total files count (recursive)
    val folderCount: Int = 0, // Subfolder count
    val fileCount: Int = 0, // Direct files count
    val modifyDate: String = ""
) {
    val displayDetails: String
        get() = if (isDirectory) {
            when {
                count == 0 -> "Empty folder"
                count == 1 -> "1 item"
                else -> "$count items"
            }
        } else {
            formatFileSize(size)
        }

    val displayDetailedInfo: String
        get() = if (isDirectory) {
            when {
                count == 0 -> "${if (folderCount == 0) "empty" else folderCount} folder${if (folderCount > 1) "s" else ""}"
                else -> {
                    val foldersText =
                        if (folderCount > 0) "$folderCount folder${if (folderCount > 1) "s" else ""}" else ""
                    val filesText =
                        if (fileCount > 0) "$fileCount file${if (fileCount > 1) "s" else ""}" else ""

                    when {
                        foldersText.isNotEmpty() && filesText.isNotEmpty() -> "$foldersText, $filesText"
                        foldersText.isNotEmpty() -> foldersText
                        filesText.isNotEmpty() -> filesText
                        else -> "$count items"
                    }
                }
            }
        } else {
            formatFileSize(size)
        }

    val displayModifyDate: String
        get() = if (modifyDate.isNotEmpty()) {
            formatDateForDisplay(modifyDate)
        } else {
            "Unknown"
        }

    private fun formatFileSize(size: Long): String {
        if (size <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (Math.log10(size.toDouble()) / Math.log10(1024.0)).toInt()
        return String.format(
            "%.1f %s",
            size / Math.pow(1024.0, digitGroups.toDouble()),
            units[digitGroups.coerceAtMost(4)]
        )
    }

    private fun formatDateForDisplay(dateString: String): String {
        return try {
            val inputFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
            val date = inputFormat.parse(dateString) ?: return "Unknown"

            val outputFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            outputFormat.format(date)
        } catch (e: Exception) {
            "Unknown"
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as FileItem
        return path == other.path
    }

    override fun hashCode(): Int {
        return path.hashCode()
    }

    companion object {
        fun fromFile(file: File, calculateRecursive: Boolean = true): FileItem {
            val (totalCount, folderCount, fileCount) = if (file.isDirectory) {
                if (calculateRecursive) {
                    countFilesRecursive(file)
                } else {
                    countFilesInDirectory(file)
                }
            } else {
                Triple(0, 0, 0)
            }

            val modifyDate = getLastModifiedDate(file)

            return FileItem(
                name = file.name,
                path = file.absolutePath,
                isDirectory = file.isDirectory,
                file = file,
                size = if (file.isDirectory && calculateRecursive) calculateFolderSize(file) else file.length(),
                count = totalCount,
                folderCount = folderCount,
                fileCount = fileCount,
                modifyDate = modifyDate
            )
        }

        // Recursive count - counts all files in all subdirectories
        private fun countFilesRecursive(directory: File): Triple<Int, Int, Int> {
            return try {
                var totalFiles = 0
                var totalFolders = 0
                var directFiles = 0

                val files = directory.listFiles() ?: return Triple(0, 0, 0)

                for (file in files) {
                    if (file.isDirectory) {
                        totalFolders++
                        val (subFiles, subFolders, _) = countFilesRecursive(file)
                        totalFiles += subFiles
                        totalFolders += subFolders
                    } else {
                        totalFiles++
                        directFiles++
                    }
                }

                Triple(totalFiles, totalFolders, directFiles)
            } catch (e: SecurityException) {
                Log.w("FileCount", "No permission to access: ${directory.absolutePath}")
                Triple(0, 0, 0)
            } catch (e: Exception) {
                Log.e("FileCount", "Error counting files in: ${directory.absolutePath}", e)
                Triple(0, 0, 0)
            }
        }

        // Non-recursive count - counts only direct files in the directory
        private fun countFilesInDirectory(directory: File): Triple<Int, Int, Int> {
            return try {
                val files = directory.listFiles() ?: return Triple(0, 0, 0)
                val folderCount = files.count { it.isDirectory }
                val fileCount = files.count { it.isFile }
                Triple(fileCount, folderCount, fileCount)
            } catch (e: Exception) {
                Triple(0, 0, 0)
            }
        }

        // Calculate total size of folder (recursive)
        private fun calculateFolderSize(directory: File): Long {
            return try {
                var totalSize = 0L
                val files = directory.listFiles() ?: return 0L

                for (file in files) {
                    totalSize += if (file.isFile) {
                        file.length()
                    } else {
                        calculateFolderSize(file)
                    }
                }
                totalSize
            } catch (e: SecurityException) {
                0L
            } catch (e: Exception) {
                0L
            }
        }

        private fun getLastModifiedDate(file: File): String {
            return try {
                val date = Date(file.lastModified())
                val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                formatter.format(date)
            } catch (e: Exception) {
                ""
            }
        }
    }
}