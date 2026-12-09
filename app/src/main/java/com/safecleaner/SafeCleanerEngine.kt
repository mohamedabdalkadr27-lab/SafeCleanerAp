package com.safecleaner

import android.os.Environment
import java.io.File

object SafeCleanerEngine {

    private val protectedDirs = setOf(
        "android",
        "dcim",
        "pictures",
        "movies",
        "music",
        "documents",
        "alarms",
        "notifications",
        "ringtones",
        "podcasts",
        "audiobooks"
    )

    private val junkExtensions = setOf(
        "tmp",
        "temp",
        "log",
        "bak",
        "old",
        "chk",
        "part",
        "crdownload"
    )

    fun scanJunkFiles(): List<ScanCandidate> {
        val root = Environment.getExternalStorageDirectory()
        if (root == null || !root.exists()) return emptyList()

        val results = mutableListOf<ScanCandidate>()
        walkDirectory(root, results)
        return results.sortedByDescending { it.sizeBytes }
    }

    private fun walkDirectory(dir: File, results: MutableList<ScanCandidate>) {
        val children = dir.listFiles() ?: return
        for (child in children) {
            val lowerName = child.name.lowercase()
            if (child.isDirectory) {
                if (lowerName in protectedDirs) continue
                if (lowerName == "cache" || lowerName.endsWith("_cache") || lowerName == "thumbnails") {
                    val dirSize = calculateFolderSize(child)
                    if (dirSize > 0L) {
                        results.add(
                            ScanCandidate(
                                file = child,
                                name = child.name,
                                path = child.absolutePath,
                                sizeBytes = dirSize,
                                category = "Cache"
                            )
                        )
                    }
                    continue
                }
                walkDirectory(child, results)
            } else if (child.isFile) {
                val ext = lowerName.substringAfterLast('.', "")
                if (ext in junkExtensions || lowerName.startsWith("thumb") || lowerName.endsWith(".log.1")) {
                    results.add(
                        ScanCandidate(
                            file = child,
                            name = child.name,
                            path = child.absolutePath,
                            sizeBytes = child.length(),
                            category = if (ext.isBlank()) "Temp" else ext.uppercase()
                        )
                    )
                }
            }
        }
    }

    private fun calculateFolderSize(dir: File): Long {
        var total = 0L
        val files = dir.listFiles() ?: return 0L
        for (f in files) {
            total += if (f.isDirectory) calculateFolderSize(f) else f.length()
        }
        return total
    }

    fun deleteCandidates(candidates: List<ScanCandidate>): Pair<Int, Long> {
        var deletedCount = 0
        var freedBytes = 0L

        for (item in candidates) {
            val target = item.file
            if (!target.exists()) continue
            val sizeBefore = if (target.isDirectory) calculateFolderSize(target) else target.length()
            val deleted = if (target.isDirectory) target.deleteRecursively() else target.delete()
            if (deleted) {
                deletedCount++
                freedBytes += sizeBefore
            }
        }
        return deletedCount to freedBytes
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format("%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format("%.2f GB", gb)
    }
}
