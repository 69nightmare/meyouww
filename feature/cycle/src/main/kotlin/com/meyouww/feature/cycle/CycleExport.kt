package com.meyouww.feature.cycle

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.meyouww.core.model.CycleDiary
import com.meyouww.core.model.CycleInfo
import java.io.File
import java.time.LocalDate

/** Everything she wrote as a table, one line for each day: opens in any spreadsheet. Made on the phone, sent only where she sends it. */
internal object CycleExport {
    private val COLUMNS = listOf("day", "period", "flow", "symptoms", "feelings", "discharge", "sex", "ovulation test", "pregnancy test", "pill", "activity", "life", "water", "sleep", "temperature", "weight", "note")

    fun table(info: CycleInfo, diary: CycleDiary?): String {
        val period = info.dates.toSet()
        val logs = diary?.logs.orEmpty().filter { it.date != null }.associateBy { it.date!! }
        return (listOf(COLUMNS) + (period + logs.keys).sorted().map { d ->
            val l = logs[d]
            listOf(
                d.toString(), if (d in period) "yes" else "", l?.flow, l?.symptoms?.joinToString(" "), l?.feelings?.joinToString(" "), l?.discharge, l?.sex?.joinToString(" "),
                l?.ovulation, l?.pregnancy, if (l?.pill == true) "yes" else "", l?.activity?.joinToString(" "), l?.life?.joinToString(" "), l?.water, l?.sleep, l?.temperature, l?.weight, l?.note,
            )
        }).joinToString("\r\n", postfix = "\r\n") { row -> row.joinToString(",") { cell(it?.toString().orEmpty()) } }
    }

    /** In quotes where it needs to be. A note that begins like a formula must stay words. */
    private fun cell(text: String): String {
        val safe = if (text.firstOrNull() in listOf('=', '+', '-', '@', '\t', '\r')) "'$text" else text
        return if (safe.any { it in ",\"\r\n" }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun share(context: Context, info: CycleInfo, diary: CycleDiary?) {
        val file = File(File(context.cacheDir, "shared").apply { mkdirs() }, "meyouww-cycle-" + LocalDate.now() + ".csv")
        file.writeText("\uFEFF" + table(info, diary))
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, context.getString(R.string.export_all)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
