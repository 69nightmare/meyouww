package com.meyouww.feature.cycle

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.meyouww.core.model.Condition
import com.meyouww.core.model.CycleChecks
import com.meyouww.core.model.CycleDiary
import com.meyouww.core.model.CycleInfo
import com.meyouww.core.model.CycleInsights
import com.meyouww.core.model.CycleOutlook
import com.meyouww.core.model.SignState
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

/** A plain page or two about her last cycles, to print or to show a doctor. Made on the phone and sent only where she sends it. */
internal object CycleReport {
    private const val W = 595
    private const val H = 842
    private const val LEFT = 44f

    private fun written(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))

    fun lines(context: Context, info: CycleInfo, diary: CycleDiary, outlook: CycleOutlook, today: LocalDate): List<Pair<Int, String>> = buildList {
        val cycles = CycleInsights.history(info.dates, diary.logs, today)
        val whole = cycles.filter { it.length != null }.takeLast(12)
        val lengths = whole.mapNotNull { it.length }
        add(3 to context.getString(R.string.cycle_report_title))
        add(0 to context.getString(R.string.cycle_report_made, written(today)))
        add(2 to context.getString(R.string.cycle_report_summary))
        add(1 to context.getString(R.string.cycle_report_last, written(outlook.lastStart)))
        if (lengths.isNotEmpty()) {
            add(1 to context.getString(R.string.cycle_report_length, lengths.average().let(::short), lengths.min(), lengths.max(), lengths.size))
            add(1 to context.getString(R.string.cycle_report_period, whole.map { it.period }.average().let(::short)))
        }
        val signs = CycleInsights.signs(cycles, diary.logs, outlook, today)
        if (signs.isNotEmpty()) {
            add(2 to context.getString(R.string.cycle_signs))
            signs.forEach { add(1 to "•  " + context.getString(CycleWordRes.signs.getValue(it).second)) }
        }
        if (whole.isNotEmpty()) {
            add(2 to context.getString(R.string.cycle_history))
            whole.asReversed().forEach { c ->
                val seen = c.ovulation?.let { ", " + context.getString(R.string.cycle_report_ovulation, written(it)) }.orEmpty()
                add(1 to context.getString(R.string.cycle_report_cycle, written(c.start), c.length, c.period) + seen)
            }
        }
        val patterns = CycleInsights.patterns(info.dates, diary.logs, outlook)
        if (patterns.isNotEmpty()) {
            add(2 to context.getString(R.string.cycle_patterns))
            patterns.forEach { p -> CycleWordRes.felt(p.name)?.let { add(1 to "•  " + context.getString(it.name) + ": " + context.resources.getQuantityString(R.plurals.cycle_patterns_times, p.total, p.total)) } }
        }
        val tests = diary.logs.filter { it.pregnancy != null || it.ovulation != null }.filter { it.date?.let { d -> ChronoUnit.DAYS.between(d, today) <= 180 } == true }
        if (tests.isNotEmpty()) {
            add(2 to context.getString(R.string.cycle_report_tests))
            tests.forEach { l ->
                l.ovulation?.let { w -> add(1 to written(l.date!!) + ": " + context.getString(R.string.cw_ovulation) + ", " + context.getString(CycleWordRes.word("ovulation", w)!!.name)) }
                l.pregnancy?.let { w -> add(1 to written(l.date!!) + ": " + context.getString(R.string.cw_pregnancy) + ", " + context.getString(CycleWordRes.word("pregnancy", w)!!.name)) }
            }
        }
        // The self-checks she answered: what she said, and never a verdict.
        val answers = diary.extras.answers
        val noticed = CycleChecks.noticed(cycles, diary.logs, today)
        Condition.entries.filter { c -> c.signs.any { it in answers } }.forEach { c ->
            val content = CycleShelf.of(context)
            val r = CycleChecks.result(c, noticed, answers, outlook.hormonal)
            add(2 to context.getString(R.string.checks_title) + ": " + content.checks[c.wire]?.title.orEmpty())
            r.signs.filterValues { it != SignState.Unknown }.forEach { (sign, state) ->
                add(1 to "•  " + content.signs[sign]?.name.orEmpty() + ": " + context.getString(when (state) { SignState.Noticed -> R.string.report_noticed; SignState.Confirmed -> R.string.report_yes; else -> R.string.report_no }))
            }
        }
        add(0 to context.getString(R.string.cycle_report_note))
    }

    fun share(context: Context, info: CycleInfo, diary: CycleDiary, outlook: CycleOutlook) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "meyouww-cycle-" + LocalDate.now() + ".pdf")
        write(file, lines(context, info, diary, outlook, LocalDate.now()))
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, context.getString(R.string.cycle_report)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    internal fun write(file: File, lines: List<Pair<Int, String>>) {
        val pdf = PdfDocument()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var number = 0
        var y = H.toFloat()
        for ((level, text) in lines) {
            paint.textSize = when (level) { 3 -> 22f; 2 -> 14f; 1 -> 11f; else -> 9f }
            paint.typeface = if (level >= 2) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            paint.color = if (level == 0) 0xFF6B6170.toInt() else 0xFF2B2530.toInt()
            y += when (level) { 3 -> 10f; 2 -> 14f; else -> 0f }
            var rest = text
            while (rest.isNotEmpty()) {
                val fits = paint.breakText(rest, true, W - 2 * LEFT, null)
                val cut = if (fits < rest.length) rest.lastIndexOf(' ', fits).takeIf { it > 0 } ?: fits else rest.length
                val height = paint.textSize * 1.5f
                if (y + height > H - 48) {
                    page?.let(pdf::finishPage)
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(W, H, ++number).create())
                    canvas = page.canvas
                    y = 52f
                }
                y += height
                canvas!!.drawText(rest.substring(0, cut), LEFT, y, paint)
                rest = rest.substring(cut).trimStart()
            }
        }
        page?.let(pdf::finishPage)
        file.outputStream().use(pdf::writeTo)
        pdf.close()
    }
}
