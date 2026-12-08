package com.skar.indexed.editor

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.skar.indexed.card.TextBox
import com.skar.indexed.card.find
import com.skar.indexed.data.ChapterTarget
import com.skar.indexed.ui.cardview.rememberCardZoomState
import com.skar.indexed.ui.common.ChooseChapterDialog
import com.skar.indexed.ui.common.ColorPickerDialog
import com.skar.indexed.ui.common.ConfirmDialog
import com.skar.indexed.ui.common.indexedApp
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(cardId: Long, back: () -> Unit, openCard: (Long) -> Unit) {
    val app = indexedApp()
    val c = app.container
    val vm: EditorViewModel = viewModel(key = "card-$cardId") {
        EditorViewModel(cardId, c.repository, c.settings, app.appScope)
    }
    val ui by vm.state.collectAsStateWithLifecycle()
    val prefs by vm.toolPrefs.collectAsStateWithLifecycle()
    val stillLearning by remember { c.repository.stillLearning(cardId) }.collectAsState(initial = null)
    val zoom = rememberCardZoomState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var menu by remember { mutableStateOf(false) }
    var imageMenu by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var targets by remember { mutableStateOf<List<ChapterTarget>>(emptyList()) }
    var importing by remember { mutableStateOf(false) }

    fun leave() {
        vm.finishEditing()
        vm.onLeave()
        back()
    }
    BackHandler { leave() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onStop() }
    LaunchedEffect(ui.missing) { if (ui.missing) back() }

    fun addPicture(uri: Uri) {
        importing = true
        scope.launch {
            try {
                val name = c.imageStore.importFrom(context.contentResolver, uri)
                val (w, h) = c.imageStore.pixelSize(name)
                val center = zoom.toCard(Offset(zoom.viewport.width / 2f, zoom.viewport.height / 2f))
                vm.insertImage(name, w, h, center)
            } catch (e: Exception) {
                snackbar.showSnackbar("Couldn't add the picture")
            } finally {
                importing = false
            }
        }
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) addPicture(uri)
    }
    val cameraFile = remember { File(File(context.cacheDir, "camera").apply { mkdirs() }, "capture.jpg") }
    val cameraUri = remember { FileProvider.getUriForFile(context, "com.skar.indexed.files", cameraFile) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) addPicture(cameraUri)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = ::leave) { Icon(Icons.AutoMirrored.Default.ArrowBack, "Back") } },
                title = {
                    TextField(
                        value = ui.title,
                        onValueChange = vm::setTitle,
                        placeholder = { Text("Title") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
                actions = {
                    IconButton(onClick = vm::undo, enabled = ui.canUndo) { Icon(Icons.AutoMirrored.Default.Undo, "Undo") }
                    IconButton(onClick = vm::redo, enabled = ui.canRedo) { Icon(Icons.AutoMirrored.Default.Redo, "Redo") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (stillLearning == true) {
                                DropdownMenuItem(text = { Text("Clear mark") }, onClick = { menu = false; vm.setStillLearning(false) })
                            } else {
                                DropdownMenuItem(text = { Text("Mark as still learning") }, onClick = { menu = false; vm.setStillLearning(true) })
                            }
                            DropdownMenuItem(text = { Text("Card color") }, onClick = { menu = false; dialog = "background" })
                            DropdownMenuItem(text = { Text("Move to chapter") }, onClick = {
                                menu = false
                                scope.launch { targets = c.repository.chapterTargets(); dialog = "move" }
                            })
                            DropdownMenuItem(text = { Text("Duplicate") }, onClick = {
                                menu = false
                                vm.finishEditing()
                                scope.launch {
                                    vm.flushNow()
                                    val id = c.repository.duplicateCard(cardId)
                                    openCard(id)
                                }
                            })
                            DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; dialog = "delete" })
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
        ) {
            if (importing) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (ui.loaded && !ui.missing) {
                EditorCanvas(
                    ui = ui,
                    vm = vm,
                    prefs = prefs,
                    zoom = zoom,
                    imageFile = c.imageStore::file,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            } else {
                Box(Modifier.weight(1f))
            }
            HorizontalDivider()
            val rich = vm.editingText
            val editingBox = ui.snapshot.content.find(ui.editingTextId) as? TextBox
            if (rich != null && editingBox != null) {
                TextFormatBar(
                    rich = rich,
                    box = editingBox,
                    recent = prefs.recentColors,
                    onFont = vm::setEditingFont,
                    onBoxColor = { vm.setBoxColor(editingBox.id, it) },
                    onRememberColor = vm::addRecentColor,
                )
            } else {
                when (ui.tool) {
                    Tool.PEN -> PenOptions(prefs, vm::updateToolPrefs, vm::addRecentColor)
                    Tool.SHAPE -> ShapeOptions(prefs, vm::updateToolPrefs, vm::addRecentColor)
                    else -> Unit
                }
                NavigationBar(windowInsets = androidx.compose.foundation.layout.WindowInsets(0)) {
                    ToolItem(Icons.Default.NearMe, "Select", ui.tool == Tool.SELECT) { vm.setTool(Tool.SELECT) }
                    ToolItem(Icons.Default.TextFields, "Text", ui.tool == Tool.TEXT) { vm.setTool(Tool.TEXT) }
                    ToolItem(Icons.Default.Draw, "Pen", ui.tool == Tool.PEN) { focusManager.clearFocus(); vm.setTool(Tool.PEN) }
                    ToolItem(Icons.Default.AutoFixNormal, "Eraser", ui.tool == Tool.ERASER) { vm.setTool(Tool.ERASER) }
                    ToolItem(Icons.Default.Category, "Shape", ui.tool == Tool.SHAPE) { vm.setTool(Tool.SHAPE) }
                    NavigationBarItem(
                        selected = false,
                        onClick = { imageMenu = true },
                        icon = {
                            Box {
                                Icon(Icons.Default.Image, null)
                                DropdownMenu(expanded = imageMenu, onDismissRequest = { imageMenu = false }) {
                                    DropdownMenuItem(text = { Text("Gallery") }, onClick = {
                                        imageMenu = false
                                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    })
                                    DropdownMenuItem(text = { Text("Camera") }, onClick = {
                                        imageMenu = false
                                        takePicture.launch(cameraUri)
                                    })
                                }
                            }
                        },
                        label = { Text("Picture") },
                    )
                }
            }
        }
    }

    when (dialog) {
        "background" -> ColorPickerDialog(
            title = "Card color",
            initial = ui.snapshot.backgroundColor,
            withOpacity = false,
            onPick = { col -> dialog = null; vm.commitBackground(col or 0xFF000000.toInt()) },
            onDismiss = { dialog = null },
        )
        "move" -> ChooseChapterDialog(
            targets = targets,
            currentChapterId = ui.chapterId,
            onPick = { to ->
                dialog = null
                scope.launch {
                    c.repository.moveCard(cardId, to)
                    snackbar.showSnackbar("Moved to ${targets.firstOrNull { it.chapterId == to }?.chapterName.orEmpty()}")
                }
            },
            onDismiss = { dialog = null },
        )
        "delete" -> ConfirmDialog(
            title = "Delete card?",
            text = "\"${ui.title.ifBlank { "Untitled" }}\" will be deleted.",
            confirmLabel = "Delete",
            onConfirm = {
                dialog = null
                vm.discard()
                app.appScope.launch { c.repository.deleteCard(cardId) }
                back()
            },
            onDismiss = { dialog = null },
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ToolItem(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    NavigationBarItem(selected = selected, onClick = onClick, icon = { Icon(icon, null) }, label = { Text(label) })
}

