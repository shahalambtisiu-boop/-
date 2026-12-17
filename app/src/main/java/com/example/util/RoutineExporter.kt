package com.example.util

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import com.example.model.RoutineAppState
import com.example.solver.RoutineSolverEngine
import com.example.util.BengaliUtils.DAYS
import com.example.util.BengaliUtils.DAYS_SHORT
import com.example.util.BengaliUtils.bn
import java.io.File
import java.io.FileOutputStream

object RoutineExporter {

    fun formatRoutineAsText(state: RoutineAppState, type: String, id: String): String {
        val routine = state.routine ?: return ""
        val periods = state.getActivePeriods()
        val lines = mutableListOf<String>()
        if (type == "class") {
            val cls = state.getClass(id) ?: return ""
            lines.add("📚 *${state.settings.instName}*")
            lines.add("শ্রেণি: *${cls.name}*")
            val ctId = state.classTeachers[cls.id]
            if (!ctId.isNullOrBlank()) {
                lines.add("শ্রেণি শিক্ষক: ${state.getTeacher(ctId)?.name ?: ""}")
            }
            lines.add("-------------------------")
            for (d in 0 until 5) {
                lines.add("\n*${DAYS[d]}:*")
                val dMax = state.getClassDayMax(cls, d)
                for (p in 0 until dMax) {
                    val cell = routine.grid[id]?.getOrNull(d)?.getOrNull(p)
                    val txt = if (cell.isNullOrEmpty()) "—" else cell.mapNotNull { aid ->
                        state.assignments.find { it.id == aid }?.let { a ->
                            "${state.getSubject(a.classId, a.subjectId)?.name ?: ""} (${state.getTeacher(a.teacherId)?.shortName ?: ""})"
                        }
                    }.joinToString(" / ")
                    lines.add("${periods[p].short} (${periods[p].time}): $txt")
                }
            }
        } else {
            val t = state.getTeacher(id) ?: return ""
            lines.add("👨‍🏫 *${state.settings.instName}*")
            lines.add("শিক্ষক: *${t.name}* (${t.desig})")
            lines.add("-------------------------")
            for (d in 0 until 5) {
                val dayItems = mutableListOf<String>()
                for (p in 0 until 8) {
                    val matches = mutableListOf<String>()
                    state.classes.forEach { cls ->
                        val cell = routine.grid[cls.id]?.getOrNull(d)?.getOrNull(p) ?: return@forEach
                        cell.forEach { aid ->
                            val a = state.assignments.find { it.id == aid }
                            if (a != null && a.teacherId == id) {
                                matches.add("${cls.shortName}: ${state.getSubject(cls.id, a.subjectId)?.shortName ?: ""}")
                            }
                        }
                    }
                    if (matches.isNotEmpty()) {
                        dayItems.add("${periods[p].short} (${periods[p].time}): ${matches.joinToString(" + ")}")
                    }
                }
                if (dayItems.isNotEmpty()) {
                    lines.add("\n*${DAYS[d]}:*")
                    lines.addAll(dayItems)
                }
            }
        }
        return lines.joinToString("\n")
    }

    fun copyAndShareText(context: Context, text: String, title: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(title, text))

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            this.type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(sendIntent, "রুটিন শেয়ার করুন"))
    }

    fun exportRoutineToCsv(state: RoutineAppState): String {
        val routine = state.routine ?: return ""
        val periods = state.getActivePeriods()
        val sb = StringBuilder()
        // UTF-8 BOM for Excel Bengali support
        sb.append('\uFEFF')
        sb.append("শ্রেণি,দিন,").append(periods.joinToString(",") { "\"${it.label} (${it.time})\"" }).append("\n")
        state.classes.forEach { cls ->
            for (d in 0 until 5) {
                val cols = mutableListOf("\"${cls.name}\"", "\"${DAYS[d]}\"")
                val dMax = state.getClassDayMax(cls, d)
                for (p in 0 until 8) {
                    if (p >= dMax) {
                        cols.add("\"ছুটি\"")
                    } else {
                        val cell = routine.grid[cls.id]?.getOrNull(d)?.getOrNull(p)
                        val txt = if (cell.isNullOrEmpty()) "—" else cell.mapNotNull { aid ->
                            state.assignments.find { it.id == aid }?.let { a ->
                                "${state.getSubject(a.classId, a.subjectId)?.name ?: ""} (${state.getTeacher(a.teacherId)?.shortName ?: ""})"
                            }
                        }.joinToString(" / ")
                        cols.add("\"${txt.replace("\"", "\"\"")}\"")
                    }
                }
                sb.append(cols.joinToString(",")).append("\n")
            }
        }
        return sb.toString()
    }

    fun shareCacheFile(context: Context, fileName: String, mimeType: String, contentBytes: ByteArray) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { it.write(contentBytes) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "শেয়ার / সেভ করুন"))
    }

    fun shareRoutinePng(context: Context, state: RoutineAppState, type: String, id: String) {
        val bmp = renderRoutineToBitmap(state, type, id)
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "routine_${type}_${id}.png")
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            this.type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "রুটিনের ছবি শেয়ার করুন"))
    }

    fun renderRoutineToBitmap(state: RoutineAppState, type: String, id: String): Bitmap {
        val routine = state.routine!!
        val periods = state.getActivePeriods()
        val br = state.getActiveProfile().breakAfter
        val useShort = state.rules.useShortNamesInClass

        val width = 1600
        val height = 920
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0A4D35")
            textSize = 34f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 22f
            textAlign = Paint.Align.CENTER
        }
        val thBg = Paint().apply { color = Color.parseColor("#E8F5EF") }
        val brBg = Paint().apply { color = Color.parseColor("#FEF9C3") }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#475569")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val cellBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val cellSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 14f
            textAlign = Paint.Align.CENTER
        }

        val headerTitle = state.settings.instName
        val headerSub = if (type == "class") {
            val cls = state.getClass(id)
            val ct = state.classTeachers[id]?.let { state.getTeacher(it)?.name }
            "${state.settings.instSub} | শ্রেণি: ${cls?.name ?: ""}" + (if (ct != null) " | শ্রেণি শিক্ষক: $ct" else "")
        } else {
            val t = state.getTeacher(id)
            "${state.settings.instSub} | শিক্ষক: ${t?.name ?: ""} (${t?.desig ?: ""})"
        }

        canvas.drawText(headerTitle, width / 2f, 48f, titlePaint)
        canvas.drawText(headerSub, width / 2f, 82f, subPaint)

        val marginX = 30f
        val startY = 105f
        val tableW = width - 2 * marginX
        val colCount = if (br in 0..6) 10 else 9
        val dayColW = 120f
        val breakColW = if (br in 0..6) 52f else 0f
        val periodColW = (tableW - dayColW - breakColW) / 8f
        val headH = 68f
        val rowH = 140f

        var curX = marginX
        canvas.drawRect(curX, startY, curX + dayColW, startY + headH, thBg)
        canvas.drawRect(curX, startY, curX + dayColW, startY + headH, borderPaint)
        canvas.drawText("দিন", curX + dayColW / 2f, startY + 42f, cellBold)
        curX += dayColW

        for (p in 0 until 8) {
            canvas.drawRect(curX, startY, curX + periodColW, startY + headH, thBg)
            canvas.drawRect(curX, startY, curX + periodColW, startY + headH, borderPaint)
            canvas.drawText(periods[p].short, curX + periodColW / 2f, startY + 28f, cellBold)
            canvas.drawText(periods[p].time, curX + periodColW / 2f, startY + 52f, cellSub)
            curX += periodColW

            if (p == br && br in 0..6) {
                canvas.drawRect(curX, startY, curX + breakColW, startY + headH + 5 * rowH, brBg)
                canvas.drawRect(curX, startY, curX + breakColW, startY + headH + 5 * rowH, borderPaint)
                canvas.drawText("বিরতি", curX + breakColW / 2f, startY + headH + 2.5f * rowH, cellBold)
                curX += breakColW
            }
        }

        val clsObj = if (type == "class") state.getClass(id) else null
        for (d in 0 until 5) {
            val yTop = startY + headH + d * rowH
            var x = marginX
            canvas.drawRect(x, yTop, x + dayColW, yTop + rowH, thBg)
            canvas.drawRect(x, yTop, x + dayColW, yTop + rowH, borderPaint)
            canvas.drawText(DAYS[d], x + dayColW / 2f, yTop + rowH / 2f + 6f, cellBold)
            x += dayColW

            for (p in 0 until 8) {
                val rect = Rect(x.toInt(), yTop.toInt(), (x + periodColW).toInt(), (yTop + rowH).toInt())
                canvas.drawRect(rect, borderPaint)
                val cx = x + periodColW / 2f

                if (type == "class") {
                    if (clsObj != null && p >= state.getClassDayMax(clsObj, d)) {
                        canvas.drawText("ছুটি", cx, yTop + rowH / 2f, cellSub)
                    } else {
                        val cell = routine.grid[id]?.getOrNull(d)?.getOrNull(p)
                        if (cell.isNullOrEmpty()) {
                            canvas.drawText("—", cx, yTop + rowH / 2f, cellSub)
                        } else {
                            var ty = yTop + (if (cell.size == 1) 60f else 36f)
                            cell.take(2).forEach { aid ->
                                val a = state.assignments.find { it.id == aid }
                                if (a != null) {
                                    val sub = state.dispSub(a.classId, a.subjectId, useShort).take(14)
                                    val tea = state.dispTea(a.teacherId, useShort).take(14)
                                    canvas.drawText(sub, cx, ty, cellBold)
                                    canvas.drawText(tea, cx, ty + 22f, cellSub)
                                    ty += 56f
                                }
                            }
                        }
                    }
                } else {
                    val matches = mutableListOf<Pair<String, String>>()
                    state.classes.forEach { c ->
                        val cell = routine.grid[c.id]?.getOrNull(d)?.getOrNull(p) ?: return@forEach
                        cell.forEach { aid ->
                            val a = state.assignments.find { it.id == aid }
                            if (a != null && a.teacherId == id) {
                                matches.add(state.dispCls(c.id, useShort) to state.dispSub(c.id, a.subjectId, useShort))
                            }
                        }
                    }
                    if (matches.isEmpty()) {
                        canvas.drawText("—", cx, yTop + rowH / 2f, cellSub)
                    } else {
                        var ty = yTop + (if (matches.size == 1) 60f else 36f)
                        matches.take(2).forEach { (cn, sn) ->
                            canvas.drawText(cn.take(14), cx, ty, cellBold)
                            canvas.drawText(sn.take(14), cx, ty + 22f, cellSub)
                            ty += 56f
                        }
                    }
                }

                x += periodColW
                if (p == br && br in 0..6) x += breakColW
            }
        }

        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 16f
        }
        canvas.drawText(state.settings.sigLeft, marginX + 30f, height - 24f, footPaint)
        footPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(state.settings.sigRight, width - marginX - 30f, height - 24f, footPaint)
        return bmp
    }

    private fun esc(str: String): String =
        str.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    fun buildPrintableHtml(state: RoutineAppState, viewMode: String, filter: String): String {
        val routine = state.routine ?: return "<html><body>No routine</body></html>"
        val periods = state.getActivePeriods()
        val br = state.getActiveProfile().breakAfter
        val fSize = state.rules.masterFontSize
        val ps = state.rules.masterPageSize
        val margin = if (viewMode == "master" && state.rules.masterLayoutMode == "transposed") "5mm" else "9mm"

        val blocksHtml = StringBuilder()
        when (viewMode) {
            "class" -> {
                val targets = if (filter == "ALL") state.classes else state.classes.filter { it.id == filter }
                targets.forEach { cls ->
                    val ct = state.classTeachers[cls.id]?.let { state.getTeacher(it)?.name }
                    val maxP = (0 until 5).maxOf { state.getClassDayMax(cls, it) }
                    val ths = StringBuilder("<th>দিন / ঘণ্টা</th>")
                    for (p in 0 until maxP) {
                        ths.append("<th>${esc(periods[p].label)}<br><small>${esc(periods[p].time)}</small></th>")
                        if (p == br && maxP > br + 1) ths.append("<th class='brk'>${esc(state.getActiveProfile().breakLabel)}</th>")
                    }
                    val trs = StringBuilder()
                    for (d in 0 until 5) {
                        val dMax = state.getClassDayMax(cls, d)
                        trs.append("<tr><td><strong>${DAYS[d]}</strong></td>")
                        for (p in 0 until maxP) {
                            if (p >= dMax) {
                                trs.append("<td class='off'>ছুটি</td>")
                            } else {
                                val cell = routine.grid[cls.id]?.getOrNull(d)?.getOrNull(p)
                                val cellHtml = if (cell.isNullOrEmpty()) "—" else cell.mapIndexed { idx, aid ->
                                    val a = state.assignments.find { it.id == aid } ?: return@mapIndexed ""
                                    val sub = esc(state.dispSub(a.classId, a.subjectId, state.rules.useShortNamesInClass))
                                    val tea = esc(state.dispTea(a.teacherId, state.rules.useShortNamesInClass))
                                    "<div class='${if (idx > 0) "par" else ""}'><strong>$sub</strong><br><small>$tea</small></div>"
                                }.joinToString("")
                                trs.append("<td>$cellHtml</td>")
                            }
                            if (p == br && maxP > br + 1 && d == 0) trs.append("<td rowspan='5' class='brk'>বিরতি</td>")
                        }
                        trs.append("</tr>")
                    }
                    blocksHtml.append(
                        "<div class='block'>" +
                            "<div class='ph'><h2>${esc(state.settings.instName)}</h2>" +
                            "<p>${esc(state.settings.instSub)} | শ্রেণি: <strong>${esc(cls.name)}</strong>${if (ct != null) " | শ্রেণি শিক্ষক: ${esc(ct)}" else ""}</p></div>" +
                            "<table><thead><tr>$ths</tr></thead><tbody>$trs</tbody></table>" +
                            (if (state.settings.printNotice.isNotBlank()) "<div class='notice'>${esc(state.settings.printNotice)}</div>" else "") +
                            "<div class='pf'><span>${esc(state.settings.sigLeft)}</span><span>${esc(state.settings.sigRight)}</span></div>" +
                            "</div>"
                    )
                }
            }
            "teacher" -> {
                val lm = state.getTeacherLoadMap()
                val targets = when (filter) {
                    "ALL" -> state.teachers.filter { (lm[it.id] ?: 0) > 0 }.ifEmpty { state.teachers }
                    "ALL_INC_EMPTY" -> state.teachers
                    else -> state.teachers.filter { it.id == filter }
                }
                val perP = state.rules.teacherPrintPerPage
                val gridCls = when (perP) {
                    2 -> "tgrid m2"
                    4 -> "tgrid m4"
                    else -> "tgrid"
                }
                blocksHtml.append("<div class='$gridCls'>")
                targets.forEach { t ->
                    var total = 0
                    val ths = StringBuilder("<th>দিন</th>")
                    for (p in 0 until 8) {
                        ths.append("<th>${esc(periods[p].short)}<br><small>${esc(periods[p].time)}</small></th>")
                        if (p == br) ths.append("<th class='brk'>বিরতি</th>")
                    }
                    val trs = StringBuilder()
                    for (d in 0 until 5) {
                        trs.append("<tr><td><strong>${DAYS[d]}</strong></td>")
                        for (p in 0 until 8) {
                            val matches = mutableListOf<Pair<String, String>>()
                            state.classes.forEach { cls ->
                                val cell = routine.grid[cls.id]?.getOrNull(d)?.getOrNull(p) ?: return@forEach
                                cell.forEach { aid ->
                                    val a = state.assignments.find { it.id == aid }
                                    if (a != null && a.teacherId == t.id) {
                                        matches.add(state.dispCls(cls.id, state.rules.useShortNamesInClass) to state.dispSub(cls.id, a.subjectId, state.rules.useShortNamesInClass))
                                    }
                                }
                            }
                            if (matches.isNotEmpty()) total++
                            val cHtml = if (matches.isEmpty()) "—" else matches.joinToString("<hr>") { "<strong>${esc(it.first)}</strong><br><small>${esc(it.second)}</small>" }
                            trs.append("<td>$cHtml</td>")
                            if (p == br && d == 0) trs.append("<td rowspan='5' class='brk'>বিরতি</td>")
                        }
                        trs.append("</tr>")
                    }
                    blocksHtml.append(
                        "<div class='block'>" +
                            "<div class='ph'><h2>${esc(state.settings.instName)}</h2>" +
                            "<p>${esc(state.settings.instSub)} | শিক্ষক: <strong>${esc(t.name)}</strong> (${esc(t.desig)}) | মোট: ${bn(total)}</p></div>" +
                            "<table><thead><tr>$ths</tr></thead><tbody>$trs</tbody></table>" +
                            "<div class='pf'><span>${esc(state.settings.sigLeft)}</span><span>${esc(state.settings.sigRight)}</span></div>" +
                            "</div>"
                    )
                }
                blocksHtml.append("</div>")
            }
            "master" -> {
                val useShort = state.rules.useShortNamesInMaster
                val usedSub = linkedMapOf<String, String>()
                val usedTea = linkedMapOf<String, String>()
                val ths = StringBuilder("<th style='width:34px;'>দিন</th><th style='width:42px;'>ঘণ্টা</th>")
                state.classes.forEach { ths.append("<th>${esc(state.dispCls(it.id, useShort))}</th>") }
                val trs = StringBuilder()
                for (d in 0 until 5) {
                    val dayMaxAny = state.classes.maxOf { state.getClassDayMax(it, d) }
                    val hasBr = br >= 0 && dayMaxAny > br + 1
                    val totalRows = dayMaxAny + if (hasBr) 1 else 0
                    for (p in 0 until dayMaxAny) {
                        trs.append("<tr>")
                        if (p == 0) trs.append("<td rowspan='$totalRows' style='background:#e8f5ef;font-weight:700;'>${DAYS_SHORT[d]}</td>")
                        trs.append("<td style='background:#f8fafc;font-weight:700;'>${esc(periods[p].short)}<br><span style='font-weight:400;'>${esc(periods[p].time)}</span></td>")
                        state.classes.forEach { cls ->
                            if (p >= state.getClassDayMax(cls, d)) {
                                trs.append("<td class='off'>—</td>")
                            } else {
                                val cell = routine.grid[cls.id]?.getOrNull(d)?.getOrNull(p)
                                if (cell.isNullOrEmpty()) {
                                    trs.append("<td>—</td>")
                                } else {
                                    var catCls = ""
                                    val txt = cell.mapIndexed { idx, aid ->
                                        val a = state.assignments.find { it.id == aid } ?: return@mapIndexed ""
                                        val sObj = state.getSubject(a.classId, a.subjectId)
                                        val tObj = state.getTeacher(a.teacherId)
                                        if (idx == 0 && state.rules.masterColorCoding && sObj != null) {
                                            catCls = when (getSubjectCategory(sObj.name)) {
                                                SubjectCategory.KITAB -> "ck"
                                                SubjectCategory.SCIENCE -> "cs"
                                                SubjectCategory.GENERAL -> "cg"
                                            }
                                        }
                                        val sL = state.dispSub(a.classId, a.subjectId, useShort)
                                        val tL = state.dispTea(a.teacherId, useShort)
                                        if (useShort && sObj != null && sL != sObj.name) usedSub[sL] = sObj.name
                                        if (useShort && tObj != null && tL != tObj.name) usedTea[tL] = tObj.name
                                        "<div class='${if (idx > 0) "par" else ""}'><strong>${esc(sL)}</strong><br><span>${esc(tL)}</span></div>"
                                    }.joinToString("")
                                    trs.append("<td class='$catCls'>$txt</td>")
                                }
                            }
                        }
                        trs.append("</tr>")
                        if (hasBr && p == br) {
                            trs.append("<tr class='mbrk'><td colspan='${state.classes.size + 1}'>${esc(state.getActiveProfile().breakLabel)}</td></tr>")
                        }
                    }
                }
                val legend = if (useShort && state.rules.showMasterLegend && (usedSub.isNotEmpty() || usedTea.isNotEmpty())) {
                    val tStr = usedTea.entries.joinToString(" ") { "<b>${esc(it.key)}</b>=${esc(it.value)}" }
                    val sStr = usedSub.entries.joinToString(" ") { "<b>${esc(it.key)}</b>=${esc(it.value)}" }
                    "<div class='leg'>${if (tStr.isNotBlank()) "<div><u>শিক্ষক:</u> $tStr</div>" else ""}${if (sStr.isNotBlank()) "<div><u>বিষয়:</u> $sStr</div>" else ""}</div>"
                } else ""
                blocksHtml.append(
                    "<div class='block'>" +
                        "<div class='ph'><h2>${esc(state.settings.instName)}</h2><p>${esc(state.settings.instSub)} — সমন্বিত মাস্টার রুটিন (পুরো সপ্তাহ)</p></div>" +
                        "<table class='m1p'><thead><tr>$ths</tr></thead><tbody>$trs</tbody></table>$legend" +
                        (if (state.settings.printNotice.isNotBlank()) "<div class='notice'>${esc(state.settings.printNotice)}</div>" else "") +
                        "<div class='pf'><span>${esc(state.settings.sigLeft)}</span><span>${esc(state.settings.sigRight)}</span></div>" +
                        "</div>"
                )
            }
            "proxy" -> {
                val ths = StringBuilder("<th>দিন / ঘণ্টা</th>")
                for (p in 0 until 8) {
                    ths.append("<th>${esc(periods[p].short)}<br><small>${esc(periods[p].time)}</small></th>")
                    if (p == br) ths.append("<th class='brk'>বিরতি</th>")
                }
                val trs = StringBuilder()
                for (d in 0 until 5) {
                    trs.append("<tr><td><strong>${DAYS[d]}</strong></td>")
                    for (p in 0 until 8) {
                        val free = RoutineSolverEngine.getFreeTeachersForSlot(state, d, p)
                            .filter { !it.isBlocked && !it.causesThreeConsecutive }
                            .joinToString(", ") { it.teacher.shortName }
                        trs.append("<td style='text-align:left;font-size:9px;'>${if (free.isBlank()) "—" else esc(free)}</td>")
                        if (p == br && d == 0) trs.append("<td rowspan='5' class='brk'>বিরতি</td>")
                    }
                    trs.append("</tr>")
                }
                blocksHtml.append(
                    "<div class='block'>" +
                        "<div class='ph'><h2>${esc(state.settings.instName)}</h2><p>সাপ্তাহিক ফ্রি শিক্ষক / প্রক্সি সহায়ক চার্ট</p></div>" +
                        "<table><thead><tr>$ths</tr></thead><tbody>$trs</tbody></table>" +
                        "</div>"
                )
            }
        }

        return """
            <!DOCTYPE html>
            <html lang="bn">
            <head>
            <meta charset="UTF-8">
            <style>
              @page { size: $ps landscape; margin: $margin; }
              body { font-family: sans-serif; color: #0f172a; margin: 0; font-size: 11px; }
              .block { page-break-inside: avoid; page-break-after: always; }
              .block:last-child { page-break-after: auto; }
              .ph { text-align: center; border-bottom: 1.5px solid #000; padding-bottom: 3px; margin-bottom: 5px; }
              .ph h2 { margin: 0; font-size: 15px; }
              .ph p { margin: 1px 0 0; font-size: 11px; }
              table { width: 100%; border-collapse: collapse; }
              th, td { border: 1px solid #334155; padding: 4px 3px; text-align: center; vertical-align: middle; }
              th { background: #e2e8f0; }
              .brk { background: #f1f5f9; writing-mode: vertical-rl; font-weight: 700; width: 20px; }
              .off { background: #f1f5f9; color: #64748b; }
              .par { border-top: 1px dashed #64748b; margin-top: 2px; padding-top: 2px; }
              .m1p { table-layout: fixed; font-size: ${fSize}px; }
              .m1p th, .m1p td { padding: 2px; line-height: 1.15; word-wrap: break-word; }
              .mbrk td { background: #fef9c3; font-weight: 700; }
              .ck { background: #ecfdf5; } .cg { background: #eff6ff; } .cs { background: #fef3c7; }
              .leg { margin-top: 5px; padding: 4px 6px; border: 1px solid #cbd5e1; font-size: 9px; }
              .notice { text-align: center; font-size: 10px; font-weight: 600; margin-top: 4px; }
              .pf { display: flex; justify-content: space-between; margin-top: 14px; font-size: 10px; padding: 0 12px; }
              .tgrid.m2 { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
              .tgrid.m2 .block { page-break-after: auto; border: 1px solid #94a3b8; padding: 5px; }
              .tgrid.m4 { display: grid; grid-template-columns: 1fr 1fr; gap: 6px; }
              .tgrid.m4 .block { page-break-after: auto; border: 1px solid #94a3b8; padding: 4px; font-size: 8.5px; }
              .tgrid.m4 .pf { display: none; }
            </style>
            </head>
            <body>$blocksHtml</body>
            </html>
        """.trimIndent()
    }

    fun printViaAndroidPrintManager(activity: Activity, state: RoutineAppState, viewMode: String, filter: String) {
        val html = buildPrintableHtml(state, viewMode, filter)
        val webView = WebView(activity)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                val printManager = activity.getSystemService(Context.PRINT_SERVICE) as PrintManager
                val jobName = "${state.settings.instName} - রুটিন"
                val printAdapter = view.createPrintDocumentAdapter(jobName)
                val mediaSize = when (state.rules.masterPageSize) {
                    "legal" -> PrintAttributes.MediaSize.NA_LEGAL.asLandscape()
                    "A3" -> PrintAttributes.MediaSize.ISO_A3.asLandscape()
                    else -> PrintAttributes.MediaSize.ISO_A4.asLandscape()
                }
                printManager.print(
                    jobName,
                    printAdapter,
                    PrintAttributes.Builder().setMediaSize(mediaSize).build()
                )
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/HTML", "UTF-8", null)
    }
}
