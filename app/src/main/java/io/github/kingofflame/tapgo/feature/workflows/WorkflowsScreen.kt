@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package io.github.kingofflame.tapgo.feature.workflows

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ViewTimeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import io.github.kingofflame.tapgo.LocalAppContainer
import io.github.kingofflame.tapgo.ads.BannerAd
import io.github.kingofflame.tapgo.core.ads.AdSurface
import io.github.kingofflame.tapgo.core.billing.Entitlements
import io.github.kingofflame.tapgo.core.codec.WorkflowCodec
import io.github.kingofflame.tapgo.core.gate.FeatureGate
import io.github.kingofflame.tapgo.core.model.Workflow
import io.github.kingofflame.tapgo.data.SaveResult
import io.github.kingofflame.tapgo.ui.WorkflowText
import io.github.kingofflame.tapgo.ui.components.EmptyState
import io.github.kingofflame.tapgo.ui.components.TapGoCard
import io.github.kingofflame.tapgo.ui.components.TapGoTopBar
import io.github.kingofflame.tapgo.ui.navigation.Routes
import io.github.kingofflame.tapgo.ui.rememberWorkflowRunner
import io.github.kingofflame.tapgo.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun WorkflowsScreen(nav: NavController) {
    val container = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val workflows by (container?.workflowRepository?.workflows ?: flowOf(null)).collectAsStateWithLifecycle(null)
    val entitlements by (container?.billing?.entitlements ?: MutableStateFlow(Entitlements.Free)).collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    var proPrompt by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<Workflow?>(null) }
    val runWorkflow = rememberWorkflowRunner(nav) { proPrompt = "This workflow uses section loops or double taps, which are part of Pro." }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && container != null) {
            scope.launch {
                val json = container.workflowRepository.exportJson(container.workflowRepository.getAll())
                val ok = writeText(context, uri, json)
                snackbar.showSnackbar(if (ok) "Workflows exported." else "Export failed.")
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && container != null) {
            scope.launch {
                val text = readText(context, uri)
                val message = if (text == null) {
                    "The file could not be read or is too large."
                } else {
                    container.workflowRepository.import(text, entitlements).fold(
                        onSuccess = { s ->
                            buildString {
                                append("Imported ${s.imported} workflow(s).")
                                if (s.rejected.isNotEmpty()) append(" ${s.rejected.size} invalid skipped.")
                                if (s.skippedForLimit > 0) append(" ${s.skippedForLimit} not saved.")
                                append(" Nothing runs until you press Play.")
                            }
                        },
                        onFailure = { it.message ?: "Import failed." },
                    )
                }
                snackbar.showSnackbar(message)
            }
        }
    }

    fun newWorkflow() {
        val count = workflows?.size ?: 0
        if (FeatureGate.canCreateWorkflow(entitlements, count)) {
            nav.navigate(Routes.editor())
        } else {
            proPrompt = "The free plan holds ${FeatureGate.FREE_MAX_SAVED_WORKFLOWS} workflows. Pro unlocks unlimited workflows."
        }
    }

    Scaffold(
        topBar = {
            TapGoTopBar("Workflows") {
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "More options") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text("Import workflows" + if (entitlements.pro) "" else " (Pro)") },
                            leadingIcon = { Icon(Icons.Rounded.FileDownload, null) },
                            onClick = {
                                menu = false
                                if (FeatureGate.canImportExport(entitlements)) {
                                    importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                                } else {
                                    proPrompt = "Import and export of workflow files is part of Pro."
                                }
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Export all" + if (entitlements.pro) "" else " (Pro)") },
                            leadingIcon = { Icon(Icons.Rounded.FileUpload, null) },
                            onClick = {
                                menu = false
                                if (FeatureGate.canImportExport(entitlements)) {
                                    exportLauncher.launch("tapgo-workflows.json")
                                } else {
                                    proPrompt = "Import and export of workflow files is part of Pro."
                                }
                            },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = ::newWorkflow,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("New workflow") },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list = workflows
        when {
            list == null -> LinearProgressIndicator(Modifier.padding(padding).padding(Spacing.gutter))
            list.isEmpty() -> Column(Modifier.padding(padding)) {
                EmptyState(
                    icon = Icons.Rounded.ViewTimeline,
                    title = "Build your first workflow",
                    message = "Chain taps, swipes, holds and waits into a routine you can run any time.",
                    actionLabel = "New workflow",
                    onAction = ::newWorkflow,
                )
                BannerAd(AdSurface.Workflows)
            }
            else -> LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = Spacing.gutter, end = Spacing.gutter, top = Spacing.sm, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                if (!entitlements.plus) {
                    item {
                        Text(
                            "${list.size} of ${FeatureGate.FREE_MAX_SAVED_WORKFLOWS} free workflows used",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(list, key = { it.id }) { wf ->
                    WorkflowCard(
                        workflow = wf,
                        onRun = { runWorkflow(wf) },
                        onEdit = { nav.navigate(Routes.editor(wf.id)) },
                        onDuplicate = {
                            scope.launch {
                                val result = container?.workflowRepository?.duplicate(wf.id, entitlements)
                                when (result) {
                                    SaveResult.LimitReached -> proPrompt = "The free plan holds ${FeatureGate.FREE_MAX_SAVED_WORKFLOWS} workflows."
                                    is SaveResult.Saved -> snackbar.showSnackbar("Duplicated.")
                                    else -> Unit
                                }
                            }
                        },
                        onDelete = { pendingDelete = wf },
                    )
                }
                item { BannerAd(AdSurface.Workflows) }
            }
        }
    }

    proPrompt?.let { message ->
        AlertDialog(
            onDismissRequest = { proPrompt = null },
            title = { Text("TapGo Pro") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { proPrompt = null; nav.navigate(Routes.PRO) }) { Text("See Pro") } },
            dismissButton = { TextButton(onClick = { proPrompt = null }) { Text("Not now") } },
        )
    }
    pendingDelete?.let { wf ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete “${wf.name}”?") },
            text = { Text("This removes the workflow from this device. It can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch { container?.workflowRepository?.delete(wf.id) }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } },
        )
    }
}


@Composable
private fun WorkflowCard(
    workflow: Workflow,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    TapGoCard(onClick = onEdit) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(workflow.name, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                Text(
                    WorkflowText.summary(workflow),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalButton(onClick = onRun, modifier = Modifier.heightIn(min = Spacing.touchTarget)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(Spacing.xs))
                Text("Run")
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options for ${workflow.name}")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text("Duplicate") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = { menu = false; onDuplicate() })
                    DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}

private suspend fun writeText(context: Context, uri: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } != null
    }.getOrDefault(false)
}

/** Reads at most [WorkflowCodec.MAX_IMPORT_BYTES]; larger files are refused. */
private suspend fun readText(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val limit = WorkflowCodec.MAX_IMPORT_BYTES
            val buffer = ByteArray(limit + 1)
            var total = 0
            while (total <= limit) {
                val read = input.read(buffer, total, buffer.size - total)
                if (read < 0) break
                total += read
            }
            if (total > limit) null else String(buffer, 0, total, Charsets.UTF_8)
        }
    }.getOrNull()
}
