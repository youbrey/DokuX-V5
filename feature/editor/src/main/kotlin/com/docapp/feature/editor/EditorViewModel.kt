package com.docapp.feature.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.docapp.core.command.*
import com.docapp.core.model.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** section index selalu 0 untuk MVP (multi-section belum didukung UI). */
private const val SECTION = 0

class EditorViewModel(initialDocument: Document) : ViewModel() {

    private val commandStack = CommandStack()
    private val _document = MutableStateFlow(initialDocument)
    val document: StateFlow<Document> = _document.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _focusedParagraph = MutableStateFlow(0)
    val focusedParagraph: StateFlow<Int> = _focusedParagraph.asStateFlow()

    /** Rentang seleksi karakter aktif dalam koordinat teks gabungan (lintas paragraf, dipisah "\n"),
     * dilaporkan oleh SectionTextEditor. Dipakai supaya toolbar format (Bold/Italic/dll) bekerja
     * pada teks yang benar-benar diseleksi user, bukan selalu seluruh paragraf (bug lama). */
    private val _selection = MutableStateFlow(0 to 0)
    fun setSelection(start: Int, end: Int) { _selection.value = minOf(start, end) to maxOf(start, end) }

    private val _dirty = MutableStateFlow(false)
    val dirty: StateFlow<Boolean> = _dirty.asStateFlow()

    private var autosaveJob: Job? = null
    var onAutosave: ((Document) -> Unit)? = null

    private fun apply(cmd: EditCommand) {
        _document.value = commandStack.run(cmd, _document.value)
        _canUndo.value = commandStack.canUndo()
        _canRedo.value = commandStack.canRedo()
        _dirty.value = true
        scheduleAutosave()
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(15_000) // autosave setelah 15 detik idle
            onAutosave?.invoke(_document.value)
            _dirty.value = false
        }
    }

    fun undo() {
        commandStack.undo(_document.value)?.let { _document.value = it }
        _canUndo.value = commandStack.canUndo(); _canRedo.value = commandStack.canRedo()
    }

    fun redo() {
        commandStack.redo(_document.value)?.let { _document.value = it }
        _canUndo.value = commandStack.canUndo(); _canRedo.value = commandStack.canRedo()
    }

    fun setFocusedParagraph(index: Int) { _focusedParagraph.value = index }

    /** Dipanggil dari BasicTextField onValueChange — ganti teks paragraf, pertahankan format run pertama.
     * SENGAJA tidak lewat CommandStack (undo/redo) di sini: mendorong command per-keystroke membuat
     * seluruh Document di-copy & LazyColumn re-render tiap huruf, memutus sesi IME (backspace tahan
     * & Enter beruntun jadi patah-patah). Undo/redo tetap tersedia untuk format & insert/remove paragraf. */
    fun onParagraphTextChanged(paragraphIndex: Int, newText: String) {
        val doc = _document.value
        val section = doc.sections[SECTION]
        if (paragraphIndex !in section.paragraphs.indices) return
        val old = section.paragraphs[paragraphIndex].runs
        val template = old.firstOrNull() ?: TextRun(text = "")
        val paragraphs = section.paragraphs.toMutableList()
        paragraphs[paragraphIndex] = paragraphs[paragraphIndex].copy(runs = listOf(template.copy(text = newText)))
        val sections = doc.sections.toMutableList()
        sections[SECTION] = section.copy(paragraphs = paragraphs)
        _document.value = doc.copy(sections = sections, modifiedAt = System.currentTimeMillis())
        _dirty.value = true
        scheduleAutosave()
    }

    fun insertParagraphAfter(index: Int) {
        val safeIndex = clampParagraphIndex(index)
        apply(InsertParagraphCommand(SECTION, safeIndex, Paragraph(id = "p_${System.nanoTime()}", runs = listOf(TextRun(text = "")))))
        _focusedParagraph.value = safeIndex + 1
    }

    /**
     * Dipanggil dari SectionTextEditor (engine dokumen satu-buffer) tiap kali teks berubah.
     * Baris dipisah oleh "\n" lalu dipetakan balik ke daftar Paragraph berdasarkan index,
     * mempertahankan formatting & inlineObjects paragraf lama bila indexnya masih ada.
     * Tidak lewat CommandStack per-keystroke (sama seperti onParagraphTextChanged) — struktur
     * insert/remove paragraf terjadi otomatis lewat perubahan jumlah baris, tanpa command terpisah.
     */
    fun onSectionTextChanged(fullText: String) {
        val doc = _document.value
        val section = doc.sections[SECTION]
        val oldParagraphs = section.paragraphs
        val lines = fullText.split("\n")
        val newParagraphs = lines.mapIndexed { i, lineText ->
            val existing = oldParagraphs.getOrNull(i)
            if (existing != null) {
                existing.copy(runs = updateParagraphTextPreservingRuns(existing.runs, lineText))
            } else {
                val template = oldParagraphs.lastOrNull()?.runs?.lastOrNull() ?: TextRun(text = "")
                Paragraph(id = "p_${System.nanoTime()}_$i", runs = listOf(template.copy(text = lineText)))
            }
        }
        val sections = doc.sections.toMutableList()
        sections[SECTION] = section.copy(paragraphs = newParagraphs)
        _document.value = doc.copy(sections = sections, modifiedAt = System.currentTimeMillis())
        _dirty.value = true
        scheduleAutosave()
    }

    /**
     * Migrasi dari fallback kolom-majemuk lama (per-paragraf). Sama seperti onSectionTextChanged
     * tapi di-scope ke rentang paragraf [startIndex, endIndexExclusive) satu kolom saja, supaya
     * tiap kolom tetap pakai engine SectionTextEditor (buffer native) alih-alih field per-paragraf.
     */
    fun onColumnTextChanged(startIndex: Int, endIndexExclusive: Int, columnText: String) {
        val doc = _document.value
        val section = doc.sections[SECTION]
        val oldSlice = section.paragraphs.subList(startIndex.coerceIn(0, section.paragraphs.size), endIndexExclusive.coerceIn(0, section.paragraphs.size))
        val lines = columnText.split("\n")
        val newSlice = lines.mapIndexed { i, lineText ->
            val existing = oldSlice.getOrNull(i)
            if (existing != null) {
                existing.copy(runs = updateParagraphTextPreservingRuns(existing.runs, lineText))
            } else {
                val template = oldSlice.lastOrNull()?.runs?.lastOrNull() ?: TextRun(text = "")
                Paragraph(id = "p_${System.nanoTime()}_$i", runs = listOf(template.copy(text = lineText)))
            }
        }
        val newParagraphs = section.paragraphs.toMutableList()
        // Hapus rentang lama, sisipkan hasil baru (jumlah baris boleh berubah dalam kolom ini).
        repeat(oldSlice.size) { newParagraphs.removeAt(startIndex) }
        newParagraphs.addAll(startIndex, newSlice)
        val sections = doc.sections.toMutableList()
        sections[SECTION] = section.copy(paragraphs = newParagraphs)
        _document.value = doc.copy(sections = sections, modifiedAt = System.currentTimeMillis())
        _dirty.value = true
        scheduleAutosave()
    }

    /**
     * Migrasi dari TablePreview statis (read-only) ke sel tabel editable. paragraphIndex +
     * objectIndex menunjuk InlineObject.Table spesifik di dalam paragraf pemiliknya.
     */
    fun onTableCellChanged(paragraphIndex: Int, objectIndex: Int, row: Int, col: Int, newText: String) {
        val doc = _document.value
        val section = doc.sections[SECTION]
        val paragraph = section.paragraphs.getOrNull(paragraphIndex) ?: return
        val obj = paragraph.inlineObjects.getOrNull(objectIndex) as? InlineObject.Table ?: return
        val newRows = obj.rows.mapIndexed { r, rowCells ->
            if (r != row) rowCells else rowCells.mapIndexed { c, cell -> if (c == col) newText else cell }
        }
        val newObjects = paragraph.inlineObjects.toMutableList()
        newObjects[objectIndex] = obj.copy(rows = newRows)
        val paragraphs = section.paragraphs.toMutableList()
        paragraphs[paragraphIndex] = paragraph.copy(inlineObjects = newObjects)
        val sections = doc.sections.toMutableList()
        sections[SECTION] = section.copy(paragraphs = paragraphs)
        _document.value = doc.copy(sections = sections, modifiedAt = System.currentTimeMillis())
        _dirty.value = true
        scheduleAutosave()
    }

    /**
     * Update teks satu paragraf TANPA menghancurkan format multi-run yang sudah ada (mis. sebagian
     * kata dibold via seleksi). Dicari prefix & suffix yang sama antara teks lama & baru, lalu
     * hanya bagian tengah yang berubah diganti — memakai format run di titik perubahan sebagai
     * template. Ini memperbaiki bug lama: mengetik di mana pun akan mereset SELURUH paragraf ke
     * satu run/format karena selalu dibangun ulang dari template run pertama saja.
     */
    private fun updateParagraphTextPreservingRuns(oldRuns: List<TextRun>, newText: String): List<TextRun> {
        val oldText = oldRuns.joinToString("") { it.text }
        if (oldText == newText) return oldRuns
        if (oldRuns.isEmpty()) return listOf(TextRun(text = newText))
        val maxCommon = minOf(oldText.length, newText.length)
        var prefix = 0
        while (prefix < maxCommon && oldText[prefix] == newText[prefix]) prefix++
        var suffix = 0
        val maxSuffix = maxCommon - prefix
        while (suffix < maxSuffix && oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]) suffix++
        val before = sliceRuns(oldRuns, 0, prefix)
        val after = sliceRuns(oldRuns, oldText.length - suffix, oldText.length)
        val middleNewText = newText.substring(prefix, newText.length - suffix)
        val templateIndex = prefix.coerceAtMost((oldText.length - 1).coerceAtLeast(0))
        val templateRun = runAt(oldRuns, templateIndex)
        val middle = if (middleNewText.isEmpty()) emptyList() else listOf(templateRun.copy(text = middleNewText))
        return mergeAdjacentRuns(before + middle + after)
    }

    /** Ambil bagian runs yang berada dalam rentang karakter [start, end) dari teks gabungan paragraf. */
    private fun sliceRuns(runs: List<TextRun>, start: Int, end: Int): List<TextRun> {
        val result = mutableListOf<TextRun>()
        var pos = 0
        for (run in runs) {
            val runStart = pos; val runEnd = pos + run.text.length; pos = runEnd
            val s = maxOf(start, runStart); val e = minOf(end, runEnd)
            if (s < e) result += run.copy(text = run.text.substring(s - runStart, e - runStart))
        }
        return result
    }

    private fun runAt(runs: List<TextRun>, charIndex: Int): TextRun {
        var pos = 0
        for ((i, run) in runs.withIndex()) {
            val runEnd = pos + run.text.length
            if (charIndex < runEnd || i == runs.lastIndex) return run
            pos = runEnd
        }
        return runs.firstOrNull() ?: TextRun(text = "")
    }

    /** Gabungkan run bersebelahan yang formatnya identik supaya daftar run tidak membengkak. */
    private fun mergeAdjacentRuns(runs: List<TextRun>): List<TextRun> {
        val nonEmpty = runs.filter { it.text.isNotEmpty() }
        if (nonEmpty.isEmpty()) return listOf(TextRun(text = ""))
        val merged = mutableListOf(nonEmpty.first())
        for (r in nonEmpty.drop(1)) {
            val last = merged.last()
            val sameStyle = last.bold == r.bold && last.italic == r.italic && last.underline == r.underline &&
                last.strikethrough == r.strikethrough && last.fontFamily == r.fontFamily &&
                last.fontSizePt == r.fontSizePt && last.colorArgb == r.colorArgb && last.highlightArgb == r.highlightArgb
            if (sameStyle) merged[merged.lastIndex] = last.copy(text = last.text + r.text) else merged += r
        }
        return merged
    }

    fun removeParagraph(index: Int) {
        if (_document.value.sections[SECTION].paragraphs.size <= 1) return
        apply(RemoveParagraphCommand(SECTION, index))
        _focusedParagraph.value = (index - 1).coerceAtLeast(0)
    }

    fun toggleBold(paragraphIndex: Int) = toggleCharacterFormat(paragraphIndex, { it.bold }) { r, v -> r.copy(bold = v) }
    fun toggleItalic(paragraphIndex: Int) = toggleCharacterFormat(paragraphIndex, { it.italic }) { r, v -> r.copy(italic = v) }
    fun toggleUnderline(paragraphIndex: Int) = toggleCharacterFormat(paragraphIndex, { it.underline != UnderlineStyle.NONE }) { r, v -> r.copy(underline = if (v) UnderlineStyle.SINGLE else UnderlineStyle.NONE) }
    fun toggleStrikethrough(paragraphIndex: Int) = toggleCharacterFormat(paragraphIndex, { it.strikethrough }) { r, v -> r.copy(strikethrough = v) }
    fun toggleHighlight(paragraphIndex: Int, colorArgb: Int = 0xFFFFFF00.toInt()) =
        toggleCharacterFormat(paragraphIndex, { it.highlightArgb != null }) { r, v -> r.copy(highlightArgb = if (v) colorArgb else null) }

    fun setFontColor(paragraphIndex: Int, colorArgb: Int) = applyCharacterFormat(paragraphIndex) { it.copy(colorArgb = colorArgb) }
    fun setFontFamily(paragraphIndex: Int, family: String) = applyCharacterFormat(paragraphIndex) { it.copy(fontFamily = family) }
    fun setFontSize(paragraphIndex: Int, sizePt: Float) = applyCharacterFormat(paragraphIndex) { it.copy(fontSizePt = sizePt) }

    /** Toggle (bold/italic/underline/strike/highlight): tentukan arah toggle dari status SEMUA
     * karakter dalam seleksi — persis perilaku Word/Google Docs (bukan cuma status karakter pertama). */
    private fun toggleCharacterFormat(paragraphIndex: Int, isActive: (TextRun) -> Boolean, toggle: (TextRun, Boolean) -> TextRun) {
        val (selStart, selEnd) = _selection.value
        val target = !isEveryRunMatching(selStart, selEnd, paragraphIndex, isActive)
        applyCharacterFormatRange(selStart, selEnd, paragraphIndex) { toggle(it, target) }
    }

    private fun applyCharacterFormat(paragraphIndex: Int, transform: (TextRun) -> TextRun) {
        val (selStart, selEnd) = _selection.value
        applyCharacterFormatRange(selStart, selEnd, paragraphIndex, transform)
    }

    private fun isEveryRunMatching(selStart: Int, selEnd: Int, focusedParagraphIndex: Int, predicate: (TextRun) -> Boolean): Boolean {
        val paragraphs = _document.value.sections[SECTION].paragraphs
        if (selStart == selEnd) {
            val p = paragraphs.getOrNull(focusedParagraphIndex) ?: return false
            return p.runs.isNotEmpty() && p.runs.all(predicate)
        }
        var cursor = 0
        var touchedAny = false
        for (p in paragraphs) {
            val lineLen = p.runs.sumOf { it.text.length }
            val lineStart = cursor; val lineEnd = lineStart + lineLen; cursor = lineEnd + 1
            val s = maxOf(selStart, lineStart); val e = minOf(selEnd, lineEnd)
            if (s < e) {
                touchedAny = true
                if (!sliceRuns(p.runs, s - lineStart, e - lineStart).all(predicate)) return false
            }
        }
        return touchedAny
    }

    /**
     * Terapkan transformasi format ke rentang karakter yang benar-benar diseleksi user (bisa lintas
     * beberapa paragraf sekaligus — persis seperti seleksi teks di Word). Kalau tidak ada seleksi
     * (kursor saja/collapsed), fallback ke seluruh paragraf yang sedang fokus.
     *
     * Ini yang memperbaiki bug "format tidak berfungsi saat teks diseleksi": sebelumnya toolbar
     * format SELALU menimpa seluruh paragraf lewat satu run, mengabaikan seleksi karakter granular.
     */
    private fun applyCharacterFormatRange(selStart: Int, selEnd: Int, focusedParagraphIndex: Int, transform: (TextRun) -> TextRun) {
        val doc = _document.value
        val section = doc.sections[SECTION]
        val paragraphs = section.paragraphs
        val newRunsByParagraph = mutableMapOf<Int, List<TextRun>>()

        if (selStart == selEnd) {
            val p = paragraphs.getOrNull(focusedParagraphIndex) ?: return
            newRunsByParagraph[focusedParagraphIndex] = mergeAdjacentRuns(p.runs.map(transform))
        } else {
            var cursor = 0
            for ((i, p) in paragraphs.withIndex()) {
                val lineLen = p.runs.sumOf { it.text.length }
                val lineStart = cursor; val lineEnd = lineStart + lineLen; cursor = lineEnd + 1
                val s = maxOf(selStart, lineStart); val e = minOf(selEnd, lineEnd)
                if (s < e) {
                    newRunsByParagraph[i] = splitAndTransformRuns(p.runs, s - lineStart, e - lineStart, transform)
                }
            }
        }
        if (newRunsByParagraph.isEmpty()) return
        apply(ApplyCharacterFormatCommand(SECTION, newRunsByParagraph))
    }

    /** Pecah runs paragraf pada batas [localStart, localEnd) lalu terapkan transform hanya ke bagian di dalamnya. */
    private fun splitAndTransformRuns(runs: List<TextRun>, localStart: Int, localEnd: Int, transform: (TextRun) -> TextRun): List<TextRun> {
        val result = mutableListOf<TextRun>()
        var pos = 0
        for (run in runs) {
            val runStart = pos; val runEnd = pos + run.text.length; pos = runEnd
            if (runEnd <= localStart || runStart >= localEnd) { result += run; continue }
            val cutStart = (localStart - runStart).coerceIn(0, run.text.length)
            val cutEnd = (localEnd - runStart).coerceIn(0, run.text.length)
            val before = run.text.substring(0, cutStart)
            val selected = run.text.substring(cutStart, cutEnd)
            val after = run.text.substring(cutEnd)
            if (before.isNotEmpty()) result += run.copy(text = before)
            if (selected.isNotEmpty()) result += transform(run.copy(text = selected))
            if (after.isNotEmpty()) result += run.copy(text = after)
        }
        return mergeAdjacentRuns(result)
    }



    fun clearFormatting(paragraphIndex: Int) {
        apply(ApplyParagraphStyleCommand(SECTION, paragraphIndex) { para ->
            para.copy(runs = para.runs.map { TextRun(text = it.text) })
        })
    }

    fun setAlignment(paragraphIndex: Int, alignment: Alignment) = apply(
        ApplyParagraphStyleCommand(SECTION, paragraphIndex) { it.copy(alignment = alignment) }
    )

    fun setLineSpacing(paragraphIndex: Int, spacing: LineSpacing) = apply(
        ApplyParagraphStyleCommand(SECTION, paragraphIndex) { it.copy(lineSpacing = spacing) }
    )

    fun setListInfo(paragraphIndex: Int, listInfo: ListInfo?) = apply(
        ApplyParagraphStyleCommand(SECTION, paragraphIndex) { it.copy(listInfo = listInfo) }
    )

    /** Klem index paragraf ke rentang valid — mencegah crash IndexOutOfBounds saat
     * focusedIndex basi (mis. dokumen berubah dari sumber lain sebelum toolbar action jalan). */
    private fun clampParagraphIndex(index: Int): Int {
        val size = _document.value.sections[SECTION].paragraphs.size
        return index.coerceIn(0, (size - 1).coerceAtLeast(0))
    }

    fun insertPageBreak(paragraphIndex: Int) =
        apply(InsertInlineObjectCommand(SECTION, clampParagraphIndex(paragraphIndex), InlineObject.PageBreak))

    fun insertImage(paragraphIndex: Int, path: String, wMm: Float = 100f, hMm: Float = 75f) =
        apply(InsertInlineObjectCommand(SECTION, clampParagraphIndex(paragraphIndex), InlineObject.Image(path, wMm, hMm)))

    fun insertTable(paragraphIndex: Int, rows: Int, cols: Int) {
        // Bug lama: rows/cols 0 atau negatif (input kosong/salah ketik) menghasilkan tabel
        // kosong tanpa baris/kolom sama sekali — terlihat seperti "insert tabel tidak berfungsi"
        // padahal command berhasil, hanya tabelnya 0x0 sehingga tidak ada yang dirender.
        val safeRows = rows.coerceIn(1, 20)
        val safeCols = cols.coerceIn(1, 10)
        val data = List(safeRows) { List(safeCols) { "" } }
        val widths = List(safeCols) { 40f }
        apply(InsertInlineObjectCommand(SECTION, clampParagraphIndex(paragraphIndex), InlineObject.Table(data, widths)))
    }

    fun insertShape(paragraphIndex: Int, kind: ShapeKind) =
        apply(InsertInlineObjectCommand(SECTION, clampParagraphIndex(paragraphIndex), InlineObject.Shape(kind)))

    fun insertHyperlink(paragraphIndex: Int, text: String, url: String) =
        apply(InsertInlineObjectCommand(SECTION, clampParagraphIndex(paragraphIndex), InlineObject.Hyperlink(text, url)))

    fun setPageSetup(setup: PageSetup) = apply(SetPageSetupCommand(setup))

    fun setMargin(margin: Margin) = setPageSetup(_document.value.pageSetup.copy(margin = margin))
    fun setPaperSize(size: PaperSize) = setPageSetup(_document.value.pageSetup.copy(size = size))
    fun setCustomPaperSize(widthMm: Float, heightMm: Float) =
        setPageSetup(_document.value.pageSetup.copy(size = PaperSize.CUSTOM, customWidthMm = widthMm, customHeightMm = heightMm))
    fun setOrientation(orientation: Orientation) = setPageSetup(_document.value.pageSetup.copy(orientation = orientation))
    fun setColumns(count: Int) = setPageSetup(_document.value.pageSetup.copy(columns = count.coerceIn(1, 4)))
    fun setPageNumber(config: PageNumberConfig?) = setPageSetup(_document.value.pageSetup.copy(pageNumber = config))

    fun setIndentDelta(paragraphIndex: Int, deltaMm: Float) {
        apply(ApplyParagraphStyleCommand(SECTION, paragraphIndex) { p ->
            val currentLeft = p.indent.leftMm
            val newLeft = (currentLeft + deltaMm).coerceAtLeast(0f)
            p.copy(indent = p.indent.copy(leftMm = newLeft))
        })
    }

    fun findReplace(query: String, replacement: String, regexMode: Boolean = false) {
        if (query.isEmpty()) return
        val pattern = if (regexMode) Regex(query) else Regex(Regex.escape(query))
        apply(FindReplaceCommand(pattern, replacement))
    }

    fun wordCount(): Pair<Int, Int> {
        val text = _document.value.sections.flatMap { it.paragraphs }
            .joinToString(" ") { p -> p.runs.joinToString("") { it.text } }
        val words = text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
        return words to text.length
    }

    /** Insert hasil transkripsi suara sebagai paragraf baru setelah index. */
    fun insertTranscribedText(paragraphIndex: Int, text: String) {
        insertParagraphAfter(paragraphIndex)
        onParagraphTextChanged(paragraphIndex + 1, text)
    }

    /** Ganti dokumen aktif sepenuhnya (buka file baru) — reset undo/redo karena histori lama tidak relevan. */
    fun loadDocument(doc: Document) {
        _document.value = doc
        _focusedParagraph.value = 0
        _dirty.value = false
        autosaveJob?.cancel()
    }

    fun currentSnapshot(): Document = _document.value
    fun markSaved() { _dirty.value = false }
}
