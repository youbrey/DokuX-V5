package com.docapp.feature.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.docapp.core.model.*
import com.docapp.feature.editor.toolbar.ToolbarAction
import com.docapp.feature.editor.toolbar.ToolbarCategory

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onExportPdf: () -> Unit,
    onExportDocx: () -> Unit,
    onOpenFile: () -> Unit = {},
    onStartVoiceInput: () -> Unit = {},
    onPickImage: () -> Unit = {},
    onAiGenerate: (String) -> Unit = {},
    isAiAvailable: Boolean = false,
    onRequireGoogleSignIn: () -> Unit = {},
    googleAccountEmail: String? = null,
    onSignOut: () -> Unit = {},
    isFeatureUnlocked: (ToolbarAction) -> Boolean = { true },
    onPurchaseBundle: () -> Unit = {}
) {
    val document by viewModel.document.collectAsState()
    val canUndo by viewModel.canUndo.collectAsState()
    val canRedo by viewModel.canRedo.collectAsState()
    val focusedIndex by viewModel.focusedParagraph.collectAsState()

    var activeCategory by remember { mutableStateOf(ToolbarCategory.HOME) }
    var isToolbarExpanded by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<EditorDialog>(EditorDialog.None) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var fontMenuExpanded by remember { mutableStateOf(false) }
    var fontSizeMenuExpanded by remember { mutableStateOf(false) }
    var paragraphStyleMenuExpanded by remember { mutableStateOf(false) }

    val selectedFontFamily = document.sections.firstOrNull()?.paragraphs?.getOrNull(focusedIndex)
        ?.runs?.firstOrNull()?.fontFamily ?: "Liberation Sans"
    val selectedFontSize = (document.sections.firstOrNull()?.paragraphs?.getOrNull(focusedIndex)
        ?.runs?.firstOrNull()?.fontSizePt ?: 11f).toInt().toString()

    Scaffold(
        containerColor = Color(0xFFF1F3F4),
        topBar = {
            Surface(color = Color.White, tonalElevation = 2.dp, border = BorderStroke(1.dp, Color(0xFFE2E8F0)), modifier = Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = document.title,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false).padding(end = 4.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        // Quick action buttons for AI & Speech
                        Surface(
                            onClick = onStartVoiceInput,
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFE6F4EA),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Mic, "Suara ke Teks", tint = Color(0xFF137333), modifier = Modifier.size(16.dp))
                                Text("Suara", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF137333))
                            }
                        }

                        Surface(
                            onClick = { if (isAiAvailable) dialog = EditorDialog.AiPrompt else onRequireGoogleSignIn() },
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFF3E8FF),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, "Tulis AI", tint = Color(0xFF7C3AED), modifier = Modifier.size(16.dp))
                                Text("AI", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7C3AED))
                            }
                        }

                        // Tombol akun Google — wajib login untuk fitur AI (bug lama: tidak ada tombol sama sekali)
                        var accountMenuExpanded by remember { mutableStateOf(false) }
                        Box {
                            IconButton(
                                onClick = { if (googleAccountEmail != null) accountMenuExpanded = true else onRequireGoogleSignIn() },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    if (googleAccountEmail != null) Icons.Default.AccountCircle else Icons.Default.Login,
                                    contentDescription = if (googleAccountEmail != null) "Akun: $googleAccountEmail" else "Login Google",
                                    tint = if (googleAccountEmail != null) Color(0xFF1976D2) else Color(0xFF9CA3AF),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(expanded = accountMenuExpanded, onDismissRequest = { accountMenuExpanded = false }) {
                                DropdownMenuItem(text = { Text(googleAccountEmail ?: "") }, onClick = {}, enabled = false)
                                DropdownMenuItem(text = { Text("Keluar") }, onClick = { onSignOut(); accountMenuExpanded = false })
                            }
                        }

                        IconButton(onClick = viewModel::undo, enabled = canUndo, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = if (canUndo) Color(0xFF1F2937) else Color(0xFF9CA3AF), modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = viewModel::redo, enabled = canRedo, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = if (canRedo) Color(0xFF1F2937) else Color(0xFF9CA3AF), modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onExportPdf, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.PictureAsPdf, "Export PDF", tint = Color(0xFFD32F2F), modifier = Modifier.size(18.dp)) }
                        IconButton(onClick = onExportDocx, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.Save, "Simpan", tint = Color(0xFF1976D2), modifier = Modifier.size(18.dp)) }
                        IconButton(onClick = onOpenFile, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.FolderOpen, "Buka File", modifier = Modifier.size(18.dp)) }
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = Color.White,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (!isToolbarExpanded) {
                        // SINGLE ROW TOOLBAR (Collapsed)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                ToolbarPill(
                                    text = activeCategory.label,
                                    icon = Icons.Default.KeyboardArrowDown,
                                    onClick = { categoryMenuExpanded = true }
                                )
                                DropdownMenu(
                                    expanded = categoryMenuExpanded,
                                    onDismissRequest = { categoryMenuExpanded = false }
                                ) {
                                    ToolbarCategory.entries.forEach { cat ->
                                        DropdownMenuItem(
                                            text = { Text(cat.label) },
                                            onClick = {
                                                activeCategory = cat
                                                categoryMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }

                            VerticalDivider(
                                modifier = Modifier
                                    .height(28.dp)
                                    .padding(horizontal = 6.dp)
                            )

                            LazyRow(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                when (activeCategory) {
                                    ToolbarCategory.HOME -> {
                                        item {
                                            ToolbarPill(
                                                text = "Suara",
                                                icon = Icons.Default.Mic,
                                                tint = Color(0xFF1E8E3E),
                                                onClick = onStartVoiceInput
                                            )
                                        }
                                        item {
                                            ToolbarPill(
                                                text = "Tulis AI",
                                                icon = Icons.Default.AutoAwesome,
                                                tint = Color(0xFF7C3AED),
                                                onClick = { dialog = EditorDialog.AiPrompt }
                                            )
                                        }
                                        item {
                                            Box {
                                                ToolbarPill(text = selectedFontFamily, onClick = { fontMenuExpanded = true })
                                                DropdownMenu(expanded = fontMenuExpanded, onDismissRequest = { fontMenuExpanded = false }) {
                                                    listOf("Liberation Sans", "Arial", "Times New Roman", "Courier New", "Georgia").forEach { font ->
                                                        DropdownMenuItem(text = { Text(font) }, onClick = { viewModel.setFontFamily(focusedIndex, font); fontMenuExpanded = false })
                                                    }
                                                }
                                            }
                                        }
                                        item {
                                            Box {
                                                ToolbarPill(text = selectedFontSize, onClick = { fontSizeMenuExpanded = true })
                                                DropdownMenu(expanded = fontSizeMenuExpanded, onDismissRequest = { fontSizeMenuExpanded = false }) {
                                                    listOf("9", "10", "11", "12", "14", "16", "18", "20", "24", "28", "36").forEach { s ->
                                                        DropdownMenuItem(text = { Text(s) }, onClick = { viewModel.setFontSize(focusedIndex, s.toFloat()); fontSizeMenuExpanded = false })
                                                    }
                                                }
                                            }
                                        }
                                        item { ToolbarIconText("B", FontWeight.Bold, onClick = { viewModel.toggleBold(focusedIndex) }) }
                                        item { ToolbarIconText("I", FontWeight.Bold, italic = true, onClick = { viewModel.toggleItalic(focusedIndex) }) }
                                        item { ToolbarIconText("U", FontWeight.Bold, underline = true, onClick = { viewModel.toggleUnderline(focusedIndex) }) }
                                        item { ToolbarIconText("S", FontWeight.Bold, strike = true, onClick = { viewModel.toggleStrikethrough(focusedIndex) }) }
                                        item { ToolbarIcon(Icons.Default.FormatColorFill, Color(0xFFD97706)) { viewModel.toggleHighlight(focusedIndex, 0xFFFFFF00.toInt()) } }
                                        item { ToolbarIcon(Icons.Default.Palette, Color(0xFF2563EB)) { dialog = EditorDialog.FontColor } }
                                        item { ToolbarIcon(Icons.Default.FormatListBulleted) { viewModel.setListInfo(focusedIndex, ListInfo(0, false)) } }
                                        item { ToolbarIcon(Icons.Default.FormatListNumbered) { viewModel.setListInfo(focusedIndex, ListInfo(0, true)) } }
                                        item { ToolbarIcon(Icons.Default.FormatAlignLeft) { viewModel.setAlignment(focusedIndex, com.docapp.core.model.Alignment.LEFT) } }
                                        item { ToolbarIcon(Icons.Default.FormatAlignCenter) { viewModel.setAlignment(focusedIndex, com.docapp.core.model.Alignment.CENTER) } }
                                        item { ToolbarIcon(Icons.Default.FormatAlignRight) { viewModel.setAlignment(focusedIndex, com.docapp.core.model.Alignment.RIGHT) } }
                                        item { ToolbarIcon(Icons.Default.FormatAlignJustify) { viewModel.setAlignment(focusedIndex, com.docapp.core.model.Alignment.JUSTIFY) } }
                                        item { ToolbarIcon(Icons.Default.FormatClear) { viewModel.clearFormatting(focusedIndex) } }
                                    }
                                    else -> {
                                        val actions = ToolbarAction.forCategory(activeCategory)
                                        items(actions) { action ->
                                            when (action) {
                                                ToolbarAction.VoiceToText -> ToolbarPill(text = action.label, icon = Icons.Default.Mic, tint = Color(0xFF1E8E3E), onClick = onStartVoiceInput)
                                                ToolbarAction.AiGenerate -> ToolbarPill(
                                                    text = action.label, icon = Icons.Default.AutoAwesome, tint = Color(0xFF7C3AED),
                                                    onClick = { dialog = EditorDialog.AiPrompt }
                                                )
                                                else -> {
                                                    val locked = action.isPremium && !isFeatureUnlocked(action)
                                                    ToolbarPill(
                                                        text = action.label,
                                                        icon = if (locked) Icons.Default.Lock else null,
                                                        onClick = { if (locked) dialog = EditorDialog.None.also { onPurchaseBundle() } else handleAction(action, viewModel, focusedIndex, onPickImage) { dialog = it } }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Expand Button (▲) on far right
                            IconButton(onClick = { isToolbarExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = "Perluas Toolbar",
                                    tint = Color(0xFF374151)
                                )
                            }
                        }
                    } else {
                        // EXPANDED RIBBON PANEL (Word Mobile Style)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                        ) {
                            // Header bar of expanded ribbon
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .background(Color(0xFFF8FAFC))
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box {
                                    Surface(
                                        onClick = { categoryMenuExpanded = true },
                                        shape = RoundedCornerShape(16.dp),
                                        color = Color(0xFFE2E8F0)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = activeCategory.label,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF1E293B)
                                            )
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = Color(0xFF1E293B)
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = categoryMenuExpanded,
                                        onDismissRequest = { categoryMenuExpanded = false }
                                    ) {
                                        ToolbarCategory.entries.forEach { cat ->
                                            DropdownMenuItem(
                                                text = { Text(cat.label, fontWeight = if (cat == activeCategory) FontWeight.Bold else FontWeight.Normal) },
                                                onClick = {
                                                    activeCategory = cat
                                                    categoryMenuExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = viewModel::undo, enabled = canUndo, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.AutoMirrored.Filled.Undo, "Undo", modifier = Modifier.size(18.dp), tint = if (canUndo) Color(0xFF1F2937) else Color(0xFF9CA3AF))
                                    }
                                    IconButton(onClick = viewModel::redo, enabled = canRedo, modifier = Modifier.size(36.dp)) {
                                        Icon(Icons.AutoMirrored.Filled.Redo, "Redo", modifier = Modifier.size(18.dp), tint = if (canRedo) Color(0xFF1F2937) else Color(0xFF9CA3AF))
                                    }
                                }

                                IconButton(onClick = { isToolbarExpanded = false }) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Tutup Toolbar",
                                        tint = Color(0xFF374151)
                                    )
                                }
                            }

                            HorizontalDivider(color = Color(0xFFE2E8F0))

                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentPadding = PaddingValues(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                when (activeCategory) {
                                    ToolbarCategory.HOME -> {
                                        item {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(modifier = Modifier.weight(1f)) {
                                                    OutlinedButton(
                                                        onClick = { fontMenuExpanded = true },
                                                        modifier = Modifier.fillMaxWidth(),
                                                        shape = RoundedCornerShape(8.dp),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                                    ) {
                                                        Text(selectedFontFamily, fontSize = 12.sp, color = Color(0xFF1E293B), maxLines = 1, modifier = Modifier.weight(1f))
                                                        Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.size(16.dp))
                                                    }
                                                    DropdownMenu(expanded = fontMenuExpanded, onDismissRequest = { fontMenuExpanded = false }) {
                                                        listOf("Liberation Sans", "Arial", "Times New Roman", "Courier New", "Georgia").forEach { font ->
                                                            DropdownMenuItem(text = { Text(font) }, onClick = { viewModel.setFontFamily(focusedIndex, font); fontMenuExpanded = false })
                                                        }
                                                    }
                                                }

                                                Box(modifier = Modifier.width(90.dp)) {
                                                    OutlinedButton(
                                                        onClick = { fontSizeMenuExpanded = true },
                                                        modifier = Modifier.fillMaxWidth(),
                                                        shape = RoundedCornerShape(8.dp),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                                    ) {
                                                        Text(selectedFontSize, fontSize = 12.sp, color = Color(0xFF1E293B))
                                                        Spacer(Modifier.weight(1f))
                                                        Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.size(16.dp))
                                                    }
                                                    DropdownMenu(expanded = fontSizeMenuExpanded, onDismissRequest = { fontSizeMenuExpanded = false }) {
                                                        listOf("9", "10", "11", "12", "14", "16", "18", "20", "24", "28", "36").forEach { s ->
                                                            DropdownMenuItem(text = { Text(s) }, onClick = { viewModel.setFontSize(focusedIndex, s.toFloat()); fontSizeMenuExpanded = false })
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        item {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceEvenly
                                            ) {
                                                ToolbarIconText("B", FontWeight.Bold, onClick = { viewModel.toggleBold(focusedIndex) })
                                                ToolbarIconText("I", FontWeight.Bold, italic = true, onClick = { viewModel.toggleItalic(focusedIndex) })
                                                ToolbarIconText("U", FontWeight.Bold, underline = true, onClick = { viewModel.toggleUnderline(focusedIndex) })
                                                ToolbarIconText("S", FontWeight.Bold, strike = true, onClick = { viewModel.toggleStrikethrough(focusedIndex) })
                                            }
                                        }

                                        item {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("Sorot", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    val colors = listOf(
                                                        0xFFFFFF00.toInt() to Color(0xFFFFFF00),
                                                        0xFF8BC34A.toInt() to Color(0xFF8BC34A),
                                                        0xFF00BCD4.toInt() to Color(0xFF00BCD4),
                                                        0xFFE91E63.toInt() to Color(0xFFE91E63),
                                                        0xFFF44336.toInt() to Color(0xFFF44336)
                                                    )
                                                    colors.forEach { (argb, c) ->
                                                        Box(
                                                            modifier = Modifier
                                                                .size(28.dp)
                                                                .clip(CircleShape)
                                                                .background(c)
                                                                .border(1.dp, Color(0xFFCBD5E1), CircleShape)
                                                                .clickable { viewModel.toggleHighlight(focusedIndex, argb) }
                                                        )
                                                    }
                                                    TextButton(onClick = { viewModel.toggleHighlight(focusedIndex, 0) }) {
                                                        Text("Tanpa Sorot", fontSize = 11.sp)
                                                    }
                                                }
                                            }
                                        }

                                        item {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("Warna Font", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    val fontColors = listOf(
                                                        0xFF000000.toInt() to Color.Black,
                                                        0xFF1976D2.toInt() to Color(0xFF1976D2),
                                                        0xFFD32F2F.toInt() to Color(0xFFD32F2F),
                                                        0xFF388E3C.toInt() to Color(0xFF388E3C),
                                                        0xFFF57C00.toInt() to Color(0xFFF57C00),
                                                        0xFF7B1FA2.toInt() to Color(0xFF7B1FA2)
                                                    )
                                                    fontColors.forEach { (argb, c) ->
                                                        Box(
                                                            modifier = Modifier
                                                                .size(28.dp)
                                                                .clip(CircleShape)
                                                                .background(c)
                                                                .border(1.dp, Color(0xFFCBD5E1), CircleShape)
                                                                .clickable { viewModel.setFontColor(focusedIndex, argb) }
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        item {
                                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("Paragraf & Daftar", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF64748B))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceEvenly
                                                ) {
                                                    ToolbarIcon(Icons.Default.FormatAlignLeft) { viewModel.setAlignment(focusedIndex, com.docapp.core.model.Alignment.LEFT) }
                                                    ToolbarIcon(Icons.Default.FormatAlignCenter) { viewModel.setAlignment(focusedIndex, com.docapp.core.model.Alignment.CENTER) }
                                                    ToolbarIcon(Icons.Default.FormatAlignRight) { viewModel.setAlignment(focusedIndex, com.docapp.core.model.Alignment.RIGHT) }
                                                    ToolbarIcon(Icons.Default.FormatAlignJustify) { viewModel.setAlignment(focusedIndex, com.docapp.core.model.Alignment.JUSTIFY) }
                                                    ToolbarIcon(Icons.Default.FormatListBulleted) { viewModel.setListInfo(focusedIndex, ListInfo(0, false)) }
                                                    ToolbarIcon(Icons.Default.FormatListNumbered) { viewModel.setListInfo(focusedIndex, ListInfo(0, true)) }
                                                }
                                            }
                                        }

                                        item {
                                            OutlinedButton(
                                                onClick = { viewModel.clearFormatting(focusedIndex) },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Icon(Icons.Default.FormatClear, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Text("Bersihkan Pemformatan", fontSize = 12.sp)
                                            }
                                        }
                                    }

                                    ToolbarCategory.INSERT -> {
                                        val itemsList = listOf(
                                            "Halaman Kosong" to ToolbarAction.BlankPage,
                                            "Tabel" to ToolbarAction.Table,
                                            "Gambar" to ToolbarAction.Image,
                                            "Bentuk" to ToolbarAction.Shape,
                                            "Kotak Teks" to ToolbarAction.TextBox,
                                            "Tautan" to ToolbarAction.Link,
                                            "Komentar" to ToolbarAction.Comment,
                                            "Header & Footer" to ToolbarAction.HeaderFooter,
                                            "Nomor Halaman" to ToolbarAction.PageNumber,
                                            "Catatan Kaki" to ToolbarAction.Footnote,
                                            "Suara ke Teks" to ToolbarAction.VoiceToText,
                                            "Tulis dengan AI" to ToolbarAction.AiGenerate
                                        )
                                        items(itemsList) { (title, action) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable {
                                                        when (action) {
                                                            ToolbarAction.VoiceToText -> onStartVoiceInput()
                                                            ToolbarAction.AiGenerate -> { dialog = EditorDialog.AiPrompt }
                                                            else -> handleAction(action, viewModel, focusedIndex, onPickImage) { dialog = it }
                                                        }
                                                    }
                                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    val icon = when (action) {
                                                        ToolbarAction.BlankPage -> Icons.Default.InsertPageBreak
                                                        ToolbarAction.Table -> Icons.Default.TableChart
                                                        ToolbarAction.Image -> Icons.Default.Image
                                                        ToolbarAction.Shape -> Icons.Default.Category
                                                        ToolbarAction.TextBox -> Icons.Default.TextFields
                                                        ToolbarAction.Link -> Icons.Default.Link
                                                        ToolbarAction.Comment -> Icons.Default.Comment
                                                        ToolbarAction.HeaderFooter -> Icons.Default.ViewHeadline
                                                        ToolbarAction.PageNumber -> Icons.Default.Pin
                                                        ToolbarAction.Footnote -> Icons.Default.Notes
                                                        ToolbarAction.VoiceToText -> Icons.Default.Mic
                                                        ToolbarAction.AiGenerate -> Icons.Default.AutoAwesome
                                                        else -> Icons.Default.Add
                                                    }
                                                    val iconTint = when (action) {
                                                        ToolbarAction.VoiceToText -> Color(0xFF1E8E3E)
                                                        ToolbarAction.AiGenerate -> Color(0xFF7C3AED)
                                                        else -> Color(0xFF334155)
                                                    }
                                                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
                                                    Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1E293B))
                                                }
                                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                                            }
                                            HorizontalDivider(color = Color(0xFFF1F5F9))
                                        }
                                    }

                                    ToolbarCategory.LAYOUT -> {
                                        val layoutItems = listOf(
                                            "Margin" to ToolbarAction.Margin,
                                            "Orientasi" to ToolbarAction.Orientation,
                                            "Ukuran Kertas" to ToolbarAction.PageSize,
                                            "Kolom" to ToolbarAction.Columns,
                                            "Pemisah Halaman" to ToolbarAction.Break
                                        )
                                        items(layoutItems) { (title, action) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { handleAction(action, viewModel, focusedIndex, onPickImage) { dialog = it } }
                                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    val icon = when (action) {
                                                        ToolbarAction.Margin -> Icons.Default.BorderOuter
                                                        ToolbarAction.Orientation -> Icons.Default.ScreenRotation
                                                        ToolbarAction.PageSize -> Icons.Default.Description
                                                        ToolbarAction.Columns -> Icons.Default.ViewColumn
                                                        else -> Icons.Default.InsertPageBreak
                                                    }
                                                    Icon(icon, contentDescription = null, tint = Color(0xFF334155), modifier = Modifier.size(20.dp))
                                                    Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1E293B))
                                                }
                                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                                            }
                                            HorizontalDivider(color = Color(0xFFF1F5F9))
                                        }
                                    }

                                    ToolbarCategory.DRAW -> {
                                        val drawItems = listOf(
                                            "Gambar dengan Sentuhan" to ToolbarAction.DrawTouch,
                                            "Penghapus Coretan" to ToolbarAction.DrawEraser,
                                            "Pena" to ToolbarAction.DrawPen,
                                            "Penyorot" to ToolbarAction.DrawHighlighter
                                        )
                                        items(drawItems) { (title, action) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { handleAction(action, viewModel, focusedIndex, onPickImage) { dialog = it } }
                                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    Icon(Icons.Default.Gesture, contentDescription = null, tint = Color(0xFF334155), modifier = Modifier.size(20.dp))
                                                    Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1E293B))
                                                }
                                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                                            }
                                            HorizontalDivider(color = Color(0xFFF1F5F9))
                                        }
                                    }

                                    ToolbarCategory.REVIEW -> {
                                        val reviewItems = listOf(
                                            "Ejaan" to ToolbarAction.Spelling,
                                            "Hitungan Kata" to ToolbarAction.WordCount,
                                            "Komentar Baru" to ToolbarAction.NewComment,
                                            "Temukan" to ToolbarAction.Find
                                        )
                                        items(reviewItems) { (title, action) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { handleAction(action, viewModel, focusedIndex, onPickImage) { dialog = it } }
                                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    val icon = when (action) {
                                                        ToolbarAction.WordCount -> Icons.Default.Numbers
                                                        ToolbarAction.NewComment -> Icons.Default.AddComment
                                                        ToolbarAction.Find -> Icons.Default.Search
                                                        else -> Icons.Default.Spellcheck
                                                    }
                                                    Icon(icon, contentDescription = null, tint = Color(0xFF334155), modifier = Modifier.size(20.dp))
                                                    Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1E293B))
                                                }
                                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                                            }
                                            HorizontalDivider(color = Color(0xFFF1F5F9))
                                        }
                                    }

                                    ToolbarCategory.VIEW -> {
                                        val viewItems = listOf(
                                            "Tampilan Seluler" to ToolbarAction.MobileView,
                                            "Tata Letak Cetak" to ToolbarAction.PrintLayoutView,
                                            "Perbesar" to ToolbarAction.ZoomIn,
                                            "Perkecil" to ToolbarAction.ZoomOut
                                        )
                                        items(viewItems) { (title, action) ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { handleAction(action, viewModel, focusedIndex, onPickImage) { dialog = it } }
                                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                    val icon = when (action) {
                                                        ToolbarAction.ZoomIn -> Icons.Default.ZoomIn
                                                        ToolbarAction.ZoomOut -> Icons.Default.ZoomOut
                                                        ToolbarAction.MobileView -> Icons.Default.Smartphone
                                                        else -> Icons.Default.Print
                                                    }
                                                    Icon(icon, contentDescription = null, tint = Color(0xFF334155), modifier = Modifier.size(20.dp))
                                                    Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1E293B))
                                                }
                                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp))
                                            }
                                            HorizontalDivider(color = Color(0xFFF1F5F9))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        val scrollState = rememberScrollState()
        Box(
            modifier = Modifier.padding(padding).fillMaxSize().verticalScroll(scrollState).padding(vertical = 12.dp, horizontal = 16.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            DocumentCanvasPaper(
                document = document,
                focusedIndex = focusedIndex,
                onFocusParagraph = viewModel::setFocusedParagraph,
                onSelectionChanged = viewModel::setSelection,
                onColumnTextChanged = viewModel::onColumnTextChanged,
                onCellTextChanged = viewModel::onTableCellChanged
            )
        }
    }

    EditorDialogHost(dialog, viewModel, focusedIndex, onAiGenerate) { dialog = EditorDialog.None }
}

@Composable
private fun ToolbarPill(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, tint: Color = Color(0xFF1F2937), onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp), color = Color(0xFFF8F9FA), border = BorderStroke(1.dp, Color(0xFFD0D7DE)), modifier = Modifier.height(38.dp)) {
        Row(modifier = Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = tint, maxLines = 1)
            icon?.let { Icon(it, null, tint = tint, modifier = Modifier.size(14.dp)) }
        }
    }
}

@Composable
private fun ToolbarIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color = Color(0xFF1F2937), onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(10.dp), color = Color(0xFFF3F4F6), modifier = Modifier.size(38.dp)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ToolbarIconText(label: String, weight: FontWeight, italic: Boolean = false, underline: Boolean = false, strike: Boolean = false, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(10.dp), color = Color(0xFFF3F4F6), modifier = Modifier.size(38.dp)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(
                label, fontWeight = weight, fontSize = 15.sp,
                fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
                textDecoration = when { underline -> TextDecoration.Underline; strike -> TextDecoration.LineThrough; else -> TextDecoration.None }
            )
        }
    }
}

@Composable
private fun DocumentCanvasPaper(
    document: Document,
    focusedIndex: Int,
    onFocusParagraph: (Int) -> Unit,
    onSelectionChanged: (Int, Int) -> Unit,
    onColumnTextChanged: (Int, Int, String) -> Unit,
    onCellTextChanged: (Int, Int, Int, Int, String) -> Unit
) {
    val setup = document.pageSetup
    val aspect = if (setup.orientation == Orientation.PORTRAIT) setup.widthMm / setup.heightMm else setup.heightMm / setup.widthMm
    val marginTopDp = (setup.margin.topMm * 3.78f).dp
    val marginBottomDp = (setup.margin.bottomMm * 3.78f).dp
    val marginLeftDp = (setup.margin.leftMm * 3.78f).dp
    val marginRightDp = (setup.margin.rightMm * 3.78f).dp

    val section = document.sections.firstOrNull()

    // BUG UTAMA (fixed): dulu HANYA ADA SATU Card untuk seluruh dokumen — "Halaman Kosong"/
    // page-break cuma menyisipkan HorizontalDivider di dalam Card yang sama, jadi tampak
    // seperti jeda paragraf biasa, BUKAN halaman baru. Sekarang paragraf dipecah jadi
    // kelompok-per-halaman di titik InlineObject.PageBreak, dan tiap kelompok dirender sebagai
    // Card terpisah — halaman ke-2, ke-3, dst benar-benar muncul sebagai kartu baru di bawahnya.
    // Ini juga membuat efek orientasi/ukuran kertas benar-benar terlihat per halaman (dulu
    // aspect ratio cuma jadi heightIn(min=..) di SATU kartu elastis yang gampang ketutup oleh
    // tinggi konten asli, jadi terasa "tidak berfungsi").
    val pageGroups: List<Pair<Int, List<Paragraph>>> = remember(section?.paragraphs) {
        val groups = mutableListOf<MutableList<Paragraph>>(mutableListOf())
        section?.paragraphs?.forEach { p ->
            groups.last().add(p)
            if (p.inlineObjects.any { it is InlineObject.PageBreak }) groups.add(mutableListOf())
        }
        var offset = 0
        groups.map { g -> (offset).also { offset += g.size } to g }
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        pageGroups.forEachIndexed { pageIdx, (offset, pageParagraphs) ->
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val minHeightDp = (maxWidth.value / aspect).dp
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = minHeightDp)
                ) {
                    Column(
                        modifier = Modifier
                            .padding(top = marginTopDp, bottom = marginBottomDp, start = marginLeftDp, end = marginRightDp)
                            .fillMaxWidth()
                    ) {
                        Text(
                            text = if (pageIdx == 0) document.title.ifBlank { "test.docx" } else "Halaman ${pageIdx + 1}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF6B7280)
                        )
                        setup.pageNumber?.takeIf { it.position.name.startsWith("HEADER") }?.let {
                            Text("${it.startAt + pageIdx}", fontSize = 11.sp, color = Color(0xFF9CA3AF),
                                textAlign = when { it.position.name.endsWith("LEFT") -> TextAlign.Left; it.position.name.endsWith("RIGHT") -> TextAlign.Right; else -> TextAlign.Center },
                                modifier = Modifier.fillMaxWidth())
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        HorizontalDivider(color = Color(0xFFE5E7EB))
                        Spacer(modifier = Modifier.height(16.dp))

                        if (setup.columns > 1) {
                            // Kolom majemuk diterapkan per halaman (bukan lintas seluruh dokumen),
                            // konsisten dengan cara Word membagi kolom per halaman.
                            val chunkSize = (pageParagraphs.size / setup.columns).coerceAtLeast(1)
                            var startIdx = offset
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                repeat(setup.columns) { colIdx ->
                                    val isLast = colIdx == setup.columns - 1
                                    val pageEnd = offset + pageParagraphs.size
                                    val endIdx = if (isLast) pageEnd else (startIdx + chunkSize).coerceAtMost(pageEnd)
                                    val chunk = (section?.paragraphs ?: emptyList()).subList(startIdx.coerceAtMost(endIdx), endIdx.coerceAtLeast(startIdx))
                                    val colOffset = startIdx
                                    Column(modifier = Modifier.weight(1f)) {
                                        if (chunk.isNotEmpty()) {
                                            SectionTextEditor(
                                                paragraphs = chunk,
                                                paragraphIndexOffset = colOffset,
                                                onTextChanged = { text -> onColumnTextChanged(colOffset, endIdx, text) },
                                                onFocusParagraph = onFocusParagraph,
                                                onSelectionChanged = onSelectionChanged,
                                                onCellTextChanged = onCellTextChanged
                                            )
                                        }
                                    }
                                    startIdx = endIdx
                                }
                            }
                        } else {
                            SectionTextEditor(
                                paragraphs = pageParagraphs,
                                paragraphIndexOffset = offset,
                                onTextChanged = { text -> onColumnTextChanged(offset, offset + pageParagraphs.size, text) },
                                onFocusParagraph = onFocusParagraph,
                                onSelectionChanged = onSelectionChanged,
                                onCellTextChanged = onCellTextChanged
                            )
                        }

                        setup.pageNumber?.takeIf { it.position.name.startsWith("FOOTER") }?.let {
                            Spacer(modifier = Modifier.height(16.dp))
                            HorizontalDivider(color = Color(0xFFE5E7EB))
                            Text("${it.startAt + pageIdx}", fontSize = 11.sp, color = Color(0xFF9CA3AF),
                                textAlign = when { it.position.name.endsWith("LEFT") -> TextAlign.Left; it.position.name.endsWith("RIGHT") -> TextAlign.Right; else -> TextAlign.Center },
                                modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

/**
 * Engine dokumen: satu BasicTextField berkelanjutan untuk seluruh isi section (paragraf
 * digabung dengan "\n"). Ini menggantikan pendekatan lama (satu BasicTextField per paragraf)
 * yang menyebabkan Backspace berhenti tiap ganti baris & Enter memunculkan field baru yang
 * kadang tak fokus — karena fokus/kursor berpindah antar composable berbeda.
 *
 * Dengan satu buffer teks, Android/Compose menangani kursor, seleksi, Backspace-tahan, dan
 * Enter memakai mesin teks native sepenuhnya — sama seperti aplikasi editor teks pada umumnya.
 * Formatting per-paragraf (bold/italic/underline/strikethrough/warna/ukuran/highlight) tetap
 * tampil lewat VisualTransformation berbasis AnnotatedString per baris.
 */
@Composable
private fun SectionTextEditor(
    paragraphs: List<Paragraph>,
    paragraphIndexOffset: Int,
    onTextChanged: (String) -> Unit,
    onFocusParagraph: (Int) -> Unit,
    onSelectionChanged: (Int, Int) -> Unit,
    onCellTextChanged: (Int, Int, Int, Int, String) -> Unit
) {
    val joinedText = remember(paragraphs) {
        paragraphs.joinToString("\n") { p -> p.runs.joinToString("") { it.text } }
    }
    var fieldValue by remember { mutableStateOf(TextFieldValue(joinedText, TextRange(joinedText.length))) }
    LaunchedEffect(joinedText) {
        if (fieldValue.text != joinedText) {
            // Sinkronisasi dari luar (undo/redo, format dialog, dsb) — pertahankan posisi kursor terdekat.
            val pos = fieldValue.selection.start.coerceIn(0, joinedText.length)
            fieldValue = TextFieldValue(joinedText, TextRange(pos))
        }
    }
    val firstRun = paragraphs.firstOrNull()?.runs?.firstOrNull()

    BasicTextField(
        value = fieldValue,
        onValueChange = { new ->
            fieldValue = new
            onTextChanged(new.text)
            val cursor = new.selection.start.coerceIn(0, new.text.length)
            val line = new.text.substring(0, cursor).count { it == '\n' }
            onFocusParagraph(paragraphIndexOffset + line)
            onSelectionChanged(new.selection.start, new.selection.end)
        },
        visualTransformation = { input -> TransformedText(styledParagraphText(input.toString(), paragraphs), OffsetMapping.Identity) },
        textStyle = TextStyle(
            color = Color(firstRun?.colorArgb ?: 0xFF000000.toInt()),
            fontSize = (firstRun?.fontSizePt ?: 11f).sp,
            lineHeight = ((firstRun?.fontSizePt ?: 11f) * 1.6f).sp
        ),
        decorationBox = { innerTextField ->
            Box(modifier = Modifier.fillMaxWidth()) {
                if (fieldValue.text.isEmpty()) {
                    Text(
                        text = "Ketik dokumen Anda di sini...",
                        color = Color(0xFF9CA3AF),
                        fontSize = (firstRun?.fontSizePt ?: 11f).sp
                    )
                }
                innerTextField()
            }
        },
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 200.dp)
    )

    // Objek inline (gambar/tabel/bentuk) — keterbatasan diketahui: engine single-field ini
    // menampilkan objek berurutan setelah teks per paragraf pemiliknya, belum benar-benar
    // "mengalir" di tengah baris teks seperti Word (butuh custom text renderer penuh). Tabel
    // kini editable langsung (migrasi dari preview statis) lewat onCellTextChanged.
    paragraphs.forEachIndexed { localIdx, p ->
        if (p.inlineObjects.isNotEmpty()) {
            val globalParagraphIdx = paragraphIndexOffset + localIdx
            Column(modifier = Modifier.fillMaxWidth()) {
                p.inlineObjects.forEachIndexed { objIdx, obj ->
                    InlineObjectView(
                        obj = obj,
                        onCellChanged = { r, c, t -> onCellTextChanged(globalParagraphIdx, objIdx, r, c, t) }
                    )
                }
            }
        }
    }
}

private fun styledParagraphText(text: String, paragraphs: List<Paragraph>): AnnotatedString {
    // Dibangun dari paragraphs.runs langsung (bukan cuma run pertama) supaya format granular per
    // karakter (hasil seleksi + toolbar Bold/Italic/dll) benar-benar tampil, bukan cuma tersimpan di model.
    return buildAnnotatedString {
        var pos = 0
        val lines = text.split("\n")
        lines.forEachIndexed { i, line ->
            val runs = paragraphs.getOrNull(i)?.runs.orEmpty()
            var consumed = 0
            for (run in runs) {
                if (consumed >= line.length) break
                val segment = run.text.take(line.length - consumed)
                if (segment.isEmpty()) continue
                withStyle(
                    SpanStyle(
                        fontWeight = if (run.bold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (run.italic) FontStyle.Italic else FontStyle.Normal,
                        textDecoration = when {
                            run.underline != UnderlineStyle.NONE && run.strikethrough ->
                                TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                            run.underline != UnderlineStyle.NONE -> TextDecoration.Underline
                            run.strikethrough -> TextDecoration.LineThrough
                            else -> TextDecoration.None
                        },
                        color = Color(run.colorArgb),
                        fontSize = run.fontSizePt.sp,
                        background = run.highlightArgb?.let { Color(it) } ?: Color.Unspecified
                    )
                ) { append(line.substring(consumed, consumed + segment.length)) }
                consumed += segment.length
            }
            if (consumed < line.length) append(line.substring(consumed))
            pos += line.length
            if (i != lines.lastIndex) { append("\n"); pos += 1 }
        }
    }
}

@Composable
private fun InlineObjectView(obj: InlineObject, onCellChanged: (Int, Int, String) -> Unit) {
    when (obj) {
        is InlineObject.PageBreak -> HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
        is InlineObject.Image -> ImageView(obj)
        is InlineObject.Table -> EditableTableView(obj, onCellChanged)
        is InlineObject.Shape -> ShapeView(obj)
        is InlineObject.Hyperlink -> Text(
            obj.text.ifBlank { obj.url }, color = Color(0xFF1976D2),
            textDecoration = TextDecoration.Underline, modifier = Modifier.padding(vertical = 4.dp)
        )
    }
}

@Composable
private fun ImageView(image: InlineObject.Image) {
    val bitmap = remember(image.localPath) {
        runCatching { android.graphics.BitmapFactory.decodeFile(image.localPath)?.asImageBitmap() }.getOrNull()
    }
    Box(modifier = Modifier.padding(vertical = 6.dp)) {
        if (bitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = bitmap, contentDescription = null,
                modifier = Modifier.width((image.widthMm * 3.78f).dp).height((image.heightMm * 3.78f).dp)
            )
        } else {
            Box(
                modifier = Modifier.width((image.widthMm * 3.78f).dp).height((image.heightMm * 3.78f).dp)
                    .background(Color(0xFFF3F4F6)).border(1.dp, Color(0xFFE5E7EB)),
                contentAlignment = Alignment.Center
            ) { Text("Gambar tidak ditemukan", fontSize = 11.sp, color = Color(0xFF9CA3AF)) }
        }
    }
}

@Composable
private fun ShapeView(shape: InlineObject.Shape) {
    val widthDp = (shape.widthMm * 3.78f).dp
    val heightDp = (shape.heightMm * 3.78f).dp
    val color = Color(shape.colorArgb)
    Box(modifier = Modifier.padding(vertical = 6.dp).width(widthDp).height(heightDp)) {
        when (shape.kind) {
            ShapeKind.RECTANGLE -> Box(modifier = Modifier.fillMaxSize().border(2.dp, color, RoundedCornerShape(2.dp)))
            ShapeKind.CIRCLE -> Box(modifier = Modifier.fillMaxSize().border(2.dp, color, androidx.compose.foundation.shape.CircleShape))
            ShapeKind.LINE -> HorizontalDivider(modifier = Modifier.align(Alignment.CenterStart), thickness = 2.dp, color = color)
            ShapeKind.ARROW -> Row(modifier = Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
                HorizontalDivider(modifier = Modifier.weight(1f), thickness = 2.dp, color = color)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Migrasi dari TablePreview (Text statis, tidak bisa diedit) ke sel yang benar-benar
 * editable. Tiap sel pakai BasicTextField buffer native langsung (sejalan dengan prinsip
 * SectionTextEditor: biarkan Android/Compose menangani cursor & IME, bukan rekonstruksi
 * manual per keystroke) — perubahan dilaporkan lewat onCellChanged(row, col, text).
 */
@Composable
private fun EditableTableView(table: InlineObject.Table, onCellChanged: (Int, Int, String) -> Unit) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        table.rows.forEachIndexed { rowIdx, row ->
            Row {
                row.forEachIndexed { colIdx, cell ->
                    var value by remember(rowIdx, colIdx, cell) { mutableStateOf(cell) }
                    BasicTextField(
                        value = value,
                        onValueChange = { new -> value = new; onCellChanged(rowIdx, colIdx, new) },
                        textStyle = TextStyle(fontSize = 12.sp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(2.dp)
                            .background(Color(0xFFF3F4F6))
                            .border(1.dp, Color(0xFFE5E7EB))
                            .padding(6.dp)
                    )
                }
            }
        }
    }
}

private fun handleAction(
    action: ToolbarAction,
    vm: EditorViewModel,
    focusedIndex: Int,
    onPickImage: () -> Unit = {},
    openDialog: (EditorDialog) -> Unit
) {
    when (action) {
        ToolbarAction.Bold -> vm.toggleBold(focusedIndex)
        ToolbarAction.Italic -> vm.toggleItalic(focusedIndex)
        ToolbarAction.Underline -> vm.toggleUnderline(focusedIndex)
        ToolbarAction.Strikethrough -> vm.toggleStrikethrough(focusedIndex)
        ToolbarAction.Highlight -> vm.toggleHighlight(focusedIndex)
        ToolbarAction.FontColor -> openDialog(EditorDialog.FontColor)
        ToolbarAction.ClearFormat -> vm.clearFormatting(focusedIndex)

        ToolbarAction.BlankPage -> vm.insertPageBreak(focusedIndex)
        ToolbarAction.Table -> openDialog(EditorDialog.InsertTable)
        ToolbarAction.Image -> onPickImage()
        ToolbarAction.Shape -> openDialog(EditorDialog.InsertShape)
        ToolbarAction.TextBox -> vm.insertParagraphAfter(focusedIndex)
        ToolbarAction.Link -> openDialog(EditorDialog.InsertLink)
        ToolbarAction.Comment -> openDialog(EditorDialog.Comment)
        ToolbarAction.HeaderFooter -> openDialog(EditorDialog.HeaderFooter)
        ToolbarAction.PageNumber -> openDialog(EditorDialog.PageNumberPicker)
        ToolbarAction.Footnote -> vm.insertParagraphAfter(focusedIndex)
        ToolbarAction.VoiceToText -> Unit

        ToolbarAction.Margin -> openDialog(EditorDialog.MarginPicker)
        ToolbarAction.Orientation -> vm.setOrientation(
            if (vm.currentSnapshot().pageSetup.orientation == Orientation.PORTRAIT) Orientation.LANDSCAPE else Orientation.PORTRAIT
        )
        ToolbarAction.PageSize -> openDialog(EditorDialog.PageSizePicker)
        ToolbarAction.Columns -> openDialog(EditorDialog.ColumnsPicker)
        ToolbarAction.Break -> vm.insertPageBreak(focusedIndex)

        ToolbarAction.Spelling -> Unit
        ToolbarAction.WordCount -> openDialog(EditorDialog.WordCount)
        ToolbarAction.NewComment -> openDialog(EditorDialog.Comment)
        ToolbarAction.TrackChanges -> Unit
        ToolbarAction.GrammarCheck -> Unit
        ToolbarAction.Find -> openDialog(EditorDialog.WordCount) // TODO: dialog find & replace nyata
        ToolbarAction.DrawTouch, ToolbarAction.DrawEraser, ToolbarAction.DrawPen, ToolbarAction.DrawHighlighter -> Unit // TODO: mode ink drawing
        ToolbarAction.MobileView, ToolbarAction.PrintLayoutView, ToolbarAction.ZoomIn, ToolbarAction.ZoomOut -> Unit // TODO: kontrol zoom canvas
        else -> Unit
    }
}

sealed class EditorDialog {
    data object None : EditorDialog()
    data object MarginPicker : EditorDialog()
    data object PageSizePicker : EditorDialog()
    data object InsertTable : EditorDialog()
    data object InsertImage : EditorDialog()
    data object InsertLink : EditorDialog()
    data object FontColor : EditorDialog()
    data object Comment : EditorDialog()
    data object HeaderFooter : EditorDialog()
    data object WordCount : EditorDialog()
    data object AiPrompt : EditorDialog()
    data object PageNumberPicker : EditorDialog()
    data object ColumnsPicker : EditorDialog()
    data object InsertShape : EditorDialog()
}

@Composable
private fun EditorDialogHost(dialog: EditorDialog, vm: EditorViewModel, focusedIndex: Int, onAiGenerate: (String) -> Unit, onDismiss: () -> Unit) {
    when (dialog) {
        EditorDialog.None -> Unit
        EditorDialog.AiPrompt -> AiPromptDialog(onConfirm = { onAiGenerate(it); onDismiss() }, onDismiss = onDismiss)
        EditorDialog.PageNumberPicker -> PageNumberDialog(
            onPick = { pos -> vm.setPageNumber(PageNumberConfig(pos)) }, onRemove = { vm.setPageNumber(null) }, onDismiss = onDismiss
        )
        EditorDialog.ColumnsPicker -> PresetPickerDialog(
            title = "Kolom", options = listOf("1 Kolom", "2 Kolom", "3 Kolom"),
            onPick = { idx -> vm.setColumns(idx + 1) }, onDismiss = onDismiss
        )
        EditorDialog.InsertShape -> ShapePickerDialog(
            onPick = { kind -> vm.insertShape(focusedIndex, kind) }, onDismiss = onDismiss
        )
        EditorDialog.MarginPicker -> MarginDialog(
            current = vm.currentSnapshot().pageSetup.margin,
            onApplyPreset = { vm.setMargin(it) },
            onApplyCustom = { t, b, l, r -> vm.setMargin(Margin(t, b, l, r)) },
            onDismiss = onDismiss
        )
        EditorDialog.PageSizePicker -> PageSizeDialog(
            current = vm.currentSnapshot().pageSetup,
            onPickPreset = { vm.setPaperSize(it) },
            onApplyCustom = { w, h -> vm.setCustomPaperSize(w, h) },
            onDismiss = onDismiss
        )
        EditorDialog.InsertTable -> TableSizeDialog(
            onConfirm = { r, c -> vm.insertTable(focusedIndex, r, c); onDismiss() }, onDismiss = onDismiss
        )
        EditorDialog.InsertImage -> TextInputDialog(
            title = "Sisipkan Gambar (path lokal)", label = "Path file",
            onConfirm = { path -> vm.insertImage(focusedIndex, path); onDismiss() }, onDismiss = onDismiss
        )
        EditorDialog.InsertLink -> LinkInputDialog(
            onConfirm = { text, url -> vm.insertHyperlink(focusedIndex, text, url); onDismiss() }, onDismiss = onDismiss
        )
        EditorDialog.FontColor -> ColorPickerDialog(
            onPick = { c -> vm.setFontColor(focusedIndex, c) }, onDismiss = onDismiss
        )
        EditorDialog.Comment -> TextInputDialog(
            title = "Komentar (belum tersimpan — fitur dalam pengembangan)", label = "Isi komentar",
            onConfirm = { onDismiss() }, onDismiss = onDismiss
        )
        EditorDialog.HeaderFooter -> AlertDialog(
            onDismissRequest = onDismiss, confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
            title = { Text("Header & Footer") },
            text = { Text("Editor header/footer visual belum tersedia di versi ini — gunakan fitur Nomor Halaman untuk kebutuhan dasar header/footer sederhana. Lihat DOKUMENTASI.md.") }
        )
        EditorDialog.WordCount -> {
            val (words, chars) = vm.wordCount()
            AlertDialog(
                onDismissRequest = onDismiss, confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
                title = { Text("Hitungan Kata") }, text = { Text("$words kata, $chars karakter") }
            )
        }
    }
}

@Composable
private fun AiPromptDialog(onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var prompt by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tulis dengan AI") },
        text = {
            Column {
                Text("Jelaskan dokumen yang ingin dibuat, mis. \"Buat surat lamaran kerja posisi staff admin\"", fontSize = 12.sp, color = Color(0xFF6B7280))
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = prompt, onValueChange = { prompt = it }, modifier = Modifier.fillMaxWidth(), minLines = 3, label = { Text("Prompt") })
            }
        },
        confirmButton = { TextButton(onClick = { if (prompt.isNotBlank()) onConfirm(prompt) }) { Text("Buat Dokumen") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun MarginDialog(
    current: Margin,
    onApplyPreset: (Margin) -> Unit,
    onApplyCustom: (Float, Float, Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    var customMode by remember { mutableStateOf(false) }
    var top by remember { mutableStateOf(current.topMm.toString()) }
    var bottom by remember { mutableStateOf(current.bottomMm.toString()) }
    var left by remember { mutableStateOf(current.leftMm.toString()) }
    var right by remember { mutableStateOf(current.rightMm.toString()) }

    val presets = listOf(
        "Normal (2.54cm)" to Margin.default(),
        "Sempit (1.27cm)" to Margin.narrow(),
        "Sedang (1.9cm kiri-kanan)" to Margin.moderate(),
        "Luas (5.08cm kiri-kanan)" to Margin.wide(),
        "Berdampingan" to Margin.mirrored()
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Margin Halaman") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !customMode, onClick = { customMode = false }, label = { Text("Preset") })
                    FilterChip(selected = customMode, onClick = { customMode = true }, label = { Text("Kustom") })
                }
                Spacer(Modifier.height(12.dp))
                if (!customMode) {
                    Column {
                        presets.forEach { (label, margin) ->
                            TextButton(onClick = { onApplyPreset(margin); onDismiss() }) { Text(label) }
                        }
                    }
                } else {
                    OutlinedTextField(value = top, onValueChange = { top = it }, label = { Text("Atas (mm)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = bottom, onValueChange = { bottom = it }, label = { Text("Bawah (mm)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = left, onValueChange = { left = it }, label = { Text("Kiri (mm)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = right, onValueChange = { right = it }, label = { Text("Kanan (mm)") }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (customMode) {
                TextButton(onClick = {
                    onApplyCustom(
                        top.toFloatOrNull() ?: 25.4f, bottom.toFloatOrNull() ?: 25.4f,
                        left.toFloatOrNull() ?: 25.4f, right.toFloatOrNull() ?: 25.4f
                    )
                    onDismiss()
                }) { Text("Terapkan") }
            } else {
                TextButton(onClick = onDismiss) { Text("Tutup") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun PageSizeDialog(
    current: PageSetup,
    onPickPreset: (PaperSize) -> Unit,
    onApplyCustom: (Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    var customMode by remember { mutableStateOf(current.size == PaperSize.CUSTOM) }
    var width by remember { mutableStateOf((current.customWidthMm ?: current.widthMm).toString()) }
    var height by remember { mutableStateOf((current.customHeightMm ?: current.heightMm).toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ukuran Kertas") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !customMode, onClick = { customMode = false }, label = { Text("Preset") })
                    FilterChip(selected = customMode, onClick = { customMode = true }, label = { Text("Kustom") })
                }
                Spacer(Modifier.height(12.dp))
                if (!customMode) {
                    Column {
                        PaperSize.values().filter { it != PaperSize.CUSTOM }.forEach { size ->
                            TextButton(onClick = { onPickPreset(size); onDismiss() }) { Text(size.label) }
                        }
                    }
                } else {
                    OutlinedTextField(value = width, onValueChange = { width = it }, label = { Text("Lebar (mm)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = height, onValueChange = { height = it }, label = { Text("Tinggi (mm)") }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (customMode) {
                TextButton(onClick = {
                    onApplyCustom(width.toFloatOrNull() ?: 210f, height.toFloatOrNull() ?: 297f)
                    onDismiss()
                }) { Text("Terapkan") }
            } else {
                TextButton(onClick = onDismiss) { Text("Tutup") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun ShapePickerDialog(onPick: (ShapeKind) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sisipkan Bentuk") },
        text = {
            Column {
                listOf("Persegi" to ShapeKind.RECTANGLE, "Lingkaran" to ShapeKind.CIRCLE, "Garis" to ShapeKind.LINE, "Panah" to ShapeKind.ARROW).forEach { (label, kind) ->
                    TextButton(onClick = { onPick(kind); onDismiss() }) { Text(label) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun PageNumberDialog(onPick: (PageNumberPosition) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nomor Halaman") },
        text = {
            Column {
                val options = listOf(
                    "Header - Kiri" to PageNumberPosition.HEADER_LEFT, "Header - Tengah" to PageNumberPosition.HEADER_CENTER,
                    "Header - Kanan" to PageNumberPosition.HEADER_RIGHT, "Footer - Kiri" to PageNumberPosition.FOOTER_LEFT,
                    "Footer - Tengah" to PageNumberPosition.FOOTER_CENTER, "Footer - Kanan" to PageNumberPosition.FOOTER_RIGHT
                )
                options.forEach { (label, pos) ->
                    TextButton(onClick = { onPick(pos); onDismiss() }) { Text(label) }
                }
                TextButton(onClick = { onRemove(); onDismiss() }) { Text("Hapus Nomor Halaman", color = Color(0xFFD32F2F)) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
private fun ColorPickerDialog(onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    var hex by remember { mutableStateOf("") }
    val palette = listOf(
        0xFF000000, 0xFF424242, 0xFF9E9E9E, 0xFFFFFFFF,
        0xFFD32F2F, 0xFFE64A19, 0xFFF57C00, 0xFFFBC02D,
        0xFF388E3C, 0xFF00897B, 0xFF1976D2, 0xFF3949AB,
        0xFF7B1FA2, 0xFFC2185B, 0xFF5D4037, 0xFF455A64
    ).map { it.toInt() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Warna Font") },
        text = {
            Column {
                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                    palette.chunked(4).forEach { row ->
                        Column(modifier = Modifier.weight(1f)) {
                            row.forEach { c ->
                                Box(
                                    modifier = Modifier
                                        .padding(3.dp)
                                        .size(36.dp)
                                        .background(Color(c), RoundedCornerShape(6.dp))
                                        .border(1.dp, Color(0xFFD1D5DB), RoundedCornerShape(6.dp))
                                        .clickable { onPick(c); onDismiss() }
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Custom (hex, mis. FF5733)", fontSize = 12.sp, color = Color(0xFF6B7280))
                OutlinedTextField(
                    value = hex, onValueChange = { hex = it.filter { ch -> ch.isLetterOrDigit() }.take(6) },
                    modifier = Modifier.fillMaxWidth(), placeholder = { Text("RRGGBB") }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = hex.padStart(6, '0').toLongOrNull(16)
                if (parsed != null) { onPick((0xFF000000 or parsed).toInt()); onDismiss() }
            }) { Text("Terapkan Custom") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

@Composable
private fun PresetPickerDialog(title: String, options: List<String>, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tutup") } },
        title = { Text(title) },
        text = {
            Column {
                options.forEachIndexed { idx, label ->
                    TextButton(onClick = { onPick(idx); onDismiss() }) { Text(label) }
                }
            }
        }
    )
}

@Composable
private fun TableSizeDialog(onConfirm: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var rows by remember { mutableStateOf("2") }
    var cols by remember { mutableStateOf("2") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onConfirm(rows.toIntOrNull() ?: 2, cols.toIntOrNull() ?: 2) }) { Text("Sisipkan") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
        title = { Text("Sisipkan Tabel") },
        text = {
            Column {
                OutlinedTextField(value = rows, onValueChange = { rows = it }, label = { Text("Baris") })
                OutlinedTextField(value = cols, onValueChange = { cols = it }, label = { Text("Kolom") })
            }
        }
    )
}

@Composable
private fun TextInputDialog(title: String, label: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onConfirm(value) }) { Text("OK") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
        title = { Text(title) },
        text = { OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text(label) }) }
    )
}

@Composable
private fun LinkInputDialog(onConfirm: (String, String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onConfirm(text, url) }) { Text("Sisipkan") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
        title = { Text("Sisipkan Tautan") },
        text = {
            Column {
                OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Teks tampilan") })
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL") })
            }
        }
    )
}
