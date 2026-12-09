package com.safecleaner

import java.io.File

data class ScanCandidate(
    val file: File,
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val category: String
)
