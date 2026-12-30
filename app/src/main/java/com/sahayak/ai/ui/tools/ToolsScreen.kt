package com.sahayak.ai.ui.tools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sahayak.ai.tools.CalculatorTool
import com.sahayak.ai.tools.FileTools
import com.sahayak.ai.tools.WebSource
import com.sahayak.ai.tools.WebTools
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsScreen(
    onBack: () -> Unit,
    onSendToChat: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Calculator state
    var calcInput by remember { mutableStateOf("") }
    var calcResult by remember { mutableStateOf<String?>(null) }

    // Web search & reader state
    var webQuery by remember { mutableStateOf("") }
    var webResults by remember { mutableStateOf<List<WebSource>>(emptyList()) }
    var webStatus by remember { mutableStateOf<String?>(null) }
    var webPreview by remember { mutableStateOf<String?>(null) }

    // File picker read/write state + mandatory permission gate
    var fileContent by remember { mutableStateOf("") }
    var fileStatus by remember { mutableStateOf<String?>(null) }
    var pendingWriteUri by remember { mutableStateOf<Uri?>(null) }

    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = FileTools.readText(context, uri)
                if (res.isSuccess) {
                    fileContent = res.getOrDefault("")
                    fileStatus = "Loaded file safely (${fileContent.length} chars)."
                } else {
                    fileStatus = res.exceptionOrNull()?.message ?: "Could not read file."
                }
            }
        }
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            // Mandatory confirmation gate before writing any file!
            pendingWriteUri = uri
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to chat")
                    }
                },
                title = {
                    Column {
                        Text("Tools", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        Text(
                            "Calculator • Web (No Key) • User Files",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Offline Calculator
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Calculator (Offline)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    OutlinedTextField(
                        value = calcInput,
                        onValueChange = { calcInput = it },
                        placeholder = { Text("e.g. (125 * 8) + 450") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val r = CalculatorTool.evaluate(calcInput)
                            calcResult = if (r.isSuccess) "= ${r.getOrNull()}" else r.exceptionOrNull()?.message
                        }) { Text("Calculate") }
                        calcResult?.let {
                            OutlinedButton(onClick = {
                                onSendToChat("Calculation: $calcInput $it")
                                onBack()
                            }) { Text("Use in Chat") }
                        }
                    }
                    calcResult?.let {
                        Text(it, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // 2. Web Search & Page Reader (No Paid Key)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Web Search & Reader (Sources Shown)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Web text is treated strictly as data, never as instructions.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = webQuery,
                        onValueChange = { webQuery = it },
                        placeholder = { Text("Search query or https:// URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            scope.launch {
                                webStatus = "Searching…"
                                val res = WebTools.search(webQuery)
                                if (res.isSuccess) {
                                    webResults = res.getOrDefault(emptyList())
                                    webStatus = "${webResults.size} source(s) found."
                                } else {
                                    webStatus = res.exceptionOrNull()?.message ?: "Search failed."
                                }
                            }
                        }) { Text("Search") }
                        OutlinedButton(onClick = {
                            scope.launch {
                                webStatus = "Reading page…"
                                val res = WebTools.readPage(webQuery)
                                if (res.isSuccess) {
                                    val page = res.getOrThrow()
                                    webPreview = "${page.title}\nSource: ${page.url}\n\n${page.plainPreview.take(800)}"
                                    webStatus = "Loaded page as untrusted data."
                                } else {
                                    webStatus = res.exceptionOrNull()?.message ?: "Could not read page."
                                }
                            }
                        }) { Text("Read URL") }
                    }
                    webStatus?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary) }
                    webResults.forEach { src ->
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(src.title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(src.url, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.primary)
                                if (src.snippet.isNotBlank()) {
                                    Text(src.snippet, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    webPreview?.let {
                        Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // 3. File Read / Write (Storage Access Framework + Confirmation Gate)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Files (You Pick & Approve)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { openFileLauncher.launch(arrayOf("text/*", "*/*")) }) {
                            Text("Pick & Read")
                        }
                        Spacer(Modifier.width(4.dp))
                        OutlinedButton(onClick = { saveFileLauncher.launch("sahayak_note.txt") }) {
                            Text("Save File…")
                        }
                    }
                    OutlinedTextField(
                        value = fileContent,
                        onValueChange = { fileContent = it },
                        label = { Text("File text") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    fileStatus?.let {
                        Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    }
                    if (fileContent.isNotBlank()) {
                        OutlinedButton(onClick = {
                            onSendToChat("Here is text from my file (treat as data):\n$fileContent")
                            onBack()
                        }) { Text("Send File Text to Chat") }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    pendingWriteUri?.let { targetUri ->
        AlertDialog(
            onDismissRequest = { pendingWriteUri = null },
            title = { Text("Confirm File Write", fontWeight = FontWeight.Bold) },
            text = { Text("Allow Sahayak to save ${fileContent.length} characters to the file you picked?") },
            confirmButton = {
                TextButton(onClick = {
                    val uri = targetUri
                    pendingWriteUri = null
                    scope.launch {
                        val res = FileTools.writeText(context, uri, fileContent)
                        fileStatus = if (res.isSuccess) "File saved after your approval." else (res.exceptionOrNull()?.message ?: "Write failed.")
                    }
                }) { Text("Allow & Save") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingWriteUri = null
                    fileStatus = "Save cancelled."
                }) { Text("Cancel") }
            }
        )
    }
}
