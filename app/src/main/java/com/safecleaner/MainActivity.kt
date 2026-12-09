package com.safecleaner

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SafeCleanerScreen(
                        hasStoragePermission = { checkStoragePermission() },
                        requestStoragePermission = { openStoragePermissionSettings() }
                    )
                }
            }
        }
    }

    private fun checkStoragePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    private fun openStoragePermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:$packageName")
            }
            startActivity(intent)
        }
    }
}

@Composable
fun SafeCleanerScreen(
    hasStoragePermission: () -> Boolean,
    requestStoragePermission: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var hasPermission by remember { mutableStateOf(hasStoragePermission()) }
    var isScanning by remember { mutableStateOf(false) }
    var candidates by remember { mutableStateOf<List<ScanCandidate>>(emptyList()) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var statusMessage by remember { mutableStateOf("جاهز للفحص الآمن") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "SafeCleaner",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = statusMessage,
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Button(
                onClick = { requestStoragePermission() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("منح صلاحية الوصول الكامل للملفات")
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    hasPermission = hasStoragePermission()
                    if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        statusMessage = "يرجى تفعيل صلاحية الملفات أولاً ثم العودة"
                        requestStoragePermission()
                        return@Button
                    }
                    isScanning = true
                    statusMessage = "جارٍ فحص الملفات المؤقتة والكاش..."
                    scope.launch {
                        val found = withContext(Dispatchers.IO) {
                            SafeCleanerEngine.scanJunkFiles()
                        }
                        candidates = found
                        selectedPaths = found.map { it.path }.toSet()
                        isScanning = false
                        val totalSize = SafeCleanerEngine.formatSize(found.sumOf { it.sizeBytes })
                        statusMessage = "تم العثور على ${found.size} عنصر (${totalSize})"
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = !isScanning
            ) {
                Text("فحص")
            }

            OutlinedButton(
                onClick = {
                    val toDelete = candidates.filter { it.path in selectedPaths }
                    if (toDelete.isEmpty()) {
                        statusMessage = "لم يتم تحديد أي ملفات للحذف"
                        return@OutlinedButton
                    }
                    isScanning = true
                    statusMessage = "جارٍ حذف العناصر المحددة..."
                    scope.launch {
                        val (deletedCount, freedBytes) = withContext(Dispatchers.IO) {
                            SafeCleanerEngine.deleteCandidates(toDelete)
                        }
                        val remaining = withContext(Dispatchers.IO) {
                            SafeCleanerEngine.scanJunkFiles()
                        }
                        candidates = remaining
                        selectedPaths = remaining.map { it.path }.toSet()
                        isScanning = false
                        statusMessage = "تم حذف $deletedCount عنصر وتوفير ${SafeCleanerEngine.formatSize(freedBytes)}"
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = !isScanning && selectedPaths.isNotEmpty()
            ) {
                Text("تنظيف المحدد")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (isScanning) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(candidates, key = { it.path }) { item ->
                    val checked = item.path in selectedPaths
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedPaths = if (isChecked) {
                                        selectedPaths + item.path
                                    } else {
                                        selectedPaths - item.path
                                    }
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Text(
                                    text = "${item.category} • ${SafeCleanerEngine.formatSize(item.sizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = item.path,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
