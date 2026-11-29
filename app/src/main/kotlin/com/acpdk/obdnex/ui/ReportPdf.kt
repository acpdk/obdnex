package com.acpdk.obdnex.ui

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.graphics.withTranslation
import com.acpdk.obdnex.R
import com.acpdk.obdnex.core.FullScan
import java.io.File
import java.text.DateFormat
import java.util.Date

private class Line(val text: String, val size: Float = BODY, val bold: Boolean = false)

fun shareReport(context: Context, report: Report<FullScan>) = runCatching {
    val file = File(context.cacheDir, "reports/report.pdf").apply { parentFile?.mkdirs() }
    writePdf(file, lines(context.resources, report))
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/pdf")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, context.getString(R.string.share_report)))
}

private fun lines(resources: Resources, report: Report<FullScan>): List<Line> {
    val (scan, titles) = report
    fun heading(id: Int) = Line(resources.getString(id), HEADING, bold = true)
    fun fact(id: Int, value: String?) = value?.let { Line(resources.getString(R.string.report_fact, resources.getString(id), it)) }
    return buildList {
        add(Line(resources.getString(R.string.report_title), TITLE, bold = true))
        add(Line(DateFormat.getDateTimeInstance().format(Date())))
        add(Line(resources.getString(scan.verdict.title), HEADING, bold = true))
        add(Line(resources.getString(scan.verdict.summary)))
        add(heading(R.string.trouble_codes))
        if (scan.codes.isEmpty()) add(Line(resources.getString(R.string.no_trouble_codes)))
        scan.codes.forEach { code ->
            val title = titles[code.code] ?: resources.getString(R.string.unknown_code)
            add(Line(resources.getString(R.string.report_code, code.code, title, code.origin(resources))))
        }
        scan.status?.let { status ->
            add(heading(R.string.readiness))
            status.monitors.forEach { (monitor, complete) ->
                add(Line(resources.getString(R.string.report_fact, resources.getString(monitor.label), resources.getString(if (complete) R.string.ready else R.string.not_ready))))
            }
        }
        if (scan.tests.isNotEmpty()) add(heading(R.string.monitor_tests))
        scan.tests.forEach { test ->
            val verdict = resources.getString(if (test.passed) R.string.test_passed else R.string.test_failed)
            add(Line(resources.getString(R.string.report_test, test.target.text(resources), test.name(resources), test.result(resources), verdict)))
        }
        add(heading(R.string.vehicle))
        addAll(
            listOfNotNull(
                fact(R.string.vin, scan.info.vin),
                fact(R.string.calibration, scan.info.calibration),
                fact(R.string.calibration_check, scan.info.calibrationCheck),
                fact(R.string.battery, scan.battery?.let { resources.getString(R.string.volts, it) }),
                fact(R.string.protocol, scan.info.protocol),
            ),
        )
        add(Line(resources.getString(R.string.mechanic_disclaimer)))
    }
}

private fun writePdf(file: File, lines: List<Line>) {
    val pdf = PdfDocument()
    var page = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, 1).create())
    var y = MARGIN
    lines.forEach { line ->
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = line.size
            typeface = if (line.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        val layout = StaticLayout.Builder.obtain(line.text, 0, line.text.length, paint, WIDTH - 2 * MARGIN.toInt()).build()
        if (y + layout.height > HEIGHT - MARGIN) {
            pdf.finishPage(page)
            page = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, page.info.pageNumber + 1).create())
            y = MARGIN
        }
        page.canvas.withTranslation(MARGIN, y) { layout.draw(this) }
        y += layout.height + line.size / 2
    }
    pdf.finishPage(page)
    file.outputStream().use(pdf::writeTo)
    pdf.close()
}

private const val WIDTH = 595
private const val HEIGHT = 842
private const val MARGIN = 48f
private const val TITLE = 18f
private const val HEADING = 13f
private const val BODY = 10f
