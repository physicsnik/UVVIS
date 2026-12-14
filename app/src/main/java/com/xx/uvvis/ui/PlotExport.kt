package com.xx.uvvis.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.content.FileProvider
import com.xx.uvvis.buildCitation
import com.xx.uvvis.buildSpectrumSvg
import com.xx.uvvis.data.PointEntity
import com.xx.uvvis.data.SpectrumEntity
import java.io.File
import java.io.FileOutputStream

fun shareSpectrumSvg(context: Context, spectrum: SpectrumEntity, points: List<PointEntity>) {
    val svg = buildSpectrumSvg(spectrum, points)
    val directory = File(context.cacheDir, "shared-plots").apply { mkdirs() }
    val file = File(directory, "spectrum-${spectrum.id}.svg")
    file.writeText(svg, Charsets.UTF_8)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/svg+xml"
        putExtra(Intent.EXTRA_SUBJECT, "${spectrum.formula} spectrum plot.svg")
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share SVG plot"))
}

fun shareSpectrumPng(context: Context, spectrum: SpectrumEntity, points: List<PointEntity>) {
    val sorted = points.sortedBy { it.wavelengthNm }
    if (sorted.size < 2) return
    val bitmap = Bitmap.createBitmap(1600, 1000, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(android.graphics.Color.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val left = 130f
    val top = 110f
    val right = 70f
    val bottom = 150f
    val plot = RectF(left, top, bitmap.width - right, bitmap.height - bottom)
    val minX = sorted.first().wavelengthNm
    val maxX = sorted.last().wavelengthNm
    val maxY = sorted.maxOf { it.value }.takeIf { it > 0.0 } ?: 1.0
    paint.color = android.graphics.Color.rgb(235, 239, 241)
    paint.strokeWidth = 1f
    for (i in 0..5) {
        val y = plot.top + plot.height() * i / 5f
        canvas.drawLine(plot.left, y, plot.right, y, paint)
    }
    paint.color = android.graphics.Color.rgb(83, 97, 104)
    paint.strokeWidth = 3f
    canvas.drawLine(plot.left, plot.top, plot.left, plot.bottom, paint)
    canvas.drawLine(plot.left, plot.bottom, plot.right, plot.bottom, paint)

    val path = Path()
    sorted.forEachIndexed { index, point ->
        val x = plot.left + ((point.wavelengthNm - minX) / (maxX - minX).coerceAtLeast(1e-12) * plot.width()).toFloat()
        val y = plot.bottom - (point.value / maxY * plot.height()).toFloat()
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    paint.color = android.graphics.Color.rgb(69, 90, 100)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 5f
    canvas.drawPath(path, paint)

    paint.style = Paint.Style.FILL
    paint.color = android.graphics.Color.rgb(32, 39, 43)
    paint.textSize = 36f
    canvas.drawText("${spectrum.formula} ${spectrum.speciesName}".trim(), left, 60f, paint)
    paint.textSize = 24f
    canvas.drawText("Wavelength (nm)", plot.centerX() - 95f, bitmap.height - 55f, paint)
    canvas.drawText("%.1f".format(minX), plot.left, plot.bottom + 38f, paint)
    canvas.drawText("%.1f".format(maxX), plot.right - 80f, plot.bottom + 38f, paint)
    paint.textSize = 16f
    canvas.drawText("Citation: ${buildCitation(spectrum).take(140)}", left, bitmap.height - 32f, paint)
    canvas.drawText("Record: ${spectrum.sourceFile.take(150)}", left, bitmap.height - 10f, paint)

    val directory = File(context.cacheDir, "shared-plots").apply { mkdirs() }
    val file = File(directory, "spectrum-${spectrum.id}.png")
    FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    bitmap.recycle()
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "${spectrum.formula} spectrum plot")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share PNG plot"))
}
