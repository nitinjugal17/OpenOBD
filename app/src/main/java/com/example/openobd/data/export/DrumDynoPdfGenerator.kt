package com.example.openobd.data.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.openobd.domain.anomaly.UnitSystem
import com.example.openobd.domain.dyno.DrumDynoCurvePoint
import com.example.openobd.domain.dyno.DrumDynoCurveSummary
import com.example.openobd.domain.dyno.DrumDynoReportMetadata
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

/**
 * Generates a print-ready, single-page US Letter (612 x 792 pt) vector PDF dyno sheet
 * using Android's built-in PdfDocument API — zero third-party PDF dependencies required.
 */
object DrumDynoPdfGenerator {

    private const val PAGE_WIDTH = 612
    private const val PAGE_HEIGHT = 792
    private const val MARGIN = 32f

    private val colorDarkHeader = Color.rgb(14, 18, 24)
    private val colorPanelBg = Color.rgb(245, 247, 250)
    private val colorBorder = Color.rgb(212, 219, 228)
    private val colorTextDark = Color.rgb(20, 26, 36)
    private val colorTextMuted = Color.rgb(92, 104, 122)
    private val colorHp = Color.rgb(220, 38, 60)
    private val colorTorque = Color.rgb(0, 152, 196)
    private val colorCrank = Color.rgb(214, 132, 0)
    private val colorLoad = Color.rgb(16, 155, 108)
    private val colorAmberBadge = Color.rgb(217, 119, 6)

    fun writePdfReport(
        outputFile: File,
        summary: DrumDynoCurveSummary,
        metadata: DrumDynoReportMetadata,
        baseline: DrumDynoCurveSummary? = null,
    ) {
        val doc = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
            val page = doc.startPage(pageInfo)
            drawPage(page.canvas, summary, metadata, baseline)
            doc.finishPage(page)

            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { out ->
                doc.writeTo(out)
            }
        } finally {
            doc.close()
        }
    }

    private fun drawPage(
        canvas: Canvas,
        summary: DrumDynoCurveSummary,
        metadata: DrumDynoReportMetadata,
        baseline: DrumDynoCurveSummary?,
    ) {
        val contentWidth = PAGE_WIDTH - MARGIN * 2
        val isMetric = metadata.unitSystem == UnitSystem.METRIC
        val torqueUnit = if (isMetric) "Nm" else "lb-ft"
        val isSim = metadata.isSimulated || summary.isSimulated
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(metadata.exportedAtMs))

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        // 1. Dark motorsport banner header
        val headerH = 66f
        fillPaint.color = colorDarkHeader
        canvas.drawRoundRect(RectF(MARGIN, MARGIN, PAGE_WIDTH - MARGIN, MARGIN + headerH), 10f, 10f, fillPaint)

        textPaint.color = Color.WHITE
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.textSize = 17f
        canvas.drawText("OPENOBD AI · VIRTUAL DRUM DYNO REPORT", MARGIN + 16f, MARGIN + 28f, textPaint)

        textPaint.color = Color.rgb(180, 192, 208)
        textPaint.typeface = Typeface.DEFAULT
        textPaint.textSize = 9.5f
        canvas.drawText(
            "${metadata.vehicleTitle}  ·  ${metadata.modeLabel}  ·  $dateStr",
            MARGIN + 16f,
            MARGIN + 46f,
            textPaint,
        )

        val badgeText = if (isSim) "SIMULATED" else "LIVE OBD"
        val badgeColor = if (isSim) colorAmberBadge else colorLoad
        val badgeW = 78f
        val badgeLeft = PAGE_WIDTH - MARGIN - badgeW - 14f
        fillPaint.color = badgeColor
        canvas.drawRoundRect(RectF(badgeLeft, MARGIN + 18f, badgeLeft + badgeW, MARGIN + 38f), 10f, 10f, fillPaint)
        textPaint.color = Color.WHITE
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.textSize = 8.5f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(badgeText, badgeLeft + badgeW / 2f, MARGIN + 31f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT

        // 2. Configuration strip
        var y = MARGIN + headerH + 10f
        val cfgH = 26f
        fillPaint.color = colorPanelBg
        canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + cfgH), 6f, 6f, fillPaint)
        strokePaint.color = colorBorder
        strokePaint.strokeWidth = 0.8f
        canvas.drawRoundRect(RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + cfgH), 6f, 6f, strokePaint)

        textPaint.color = colorTextDark
        textPaint.typeface = Typeface.DEFAULT
        textPaint.textSize = 8.5f
        val weightStr = if (isMetric) {
            String.format(Locale.US, "%.0f kg", metadata.totalWeightKg)
        } else {
            String.format(Locale.US, "%.0f lb", metadata.totalWeightKg * 2.20462262)
        }
        canvas.drawText(
            String.format(
                Locale.US,
                "Engine: %.1fL %s   |   Drivetrain: %s (-%.0f%%)   |   Weight: %s   |   SAE J1349: %s   |   Avg Load: %.0f%%",
                metadata.engineDisplacementL,
                metadata.fuelProfileLabel,
                metadata.drivetrainLabel,
                metadata.drivetrainLossPct,
                weightStr,
                if (metadata.saeCorrectionEnabled) "ON" else "OFF",
                summary.avgLoadPct,
            ),
            MARGIN + 10f,
            y + 16.5f,
            textPaint,
        )

        // 3. Peak Summary Cards (4 columns)
        y += cfgH + 12f
        val peakTq = if (isMetric) summary.peakWheelTorqueNm else summary.peakWheelTorqueFtLb
        val baseTq = baseline?.let { if (isMetric) it.peakWheelTorqueNm else it.peakWheelTorqueFtLb }
        val cardGap = 8f
        val cardW = (contentWidth - cardGap * 3) / 4f
        val cardH = 54f

        val cards = listOf(
            Triple("PEAK WHEEL HP", String.format(Locale.US, "%.0f WHP", summary.peakWheelHp),
                "@ ${summary.peakWheelHpRpm.toInt()} RPM" + (baseline?.let { String.format(Locale.US, " (%+.0f)", summary.peakWheelHp - it.peakWheelHp) }.orEmpty())) to colorHp,
            Triple("PEAK TORQUE", String.format(Locale.US, "%.0f %s", peakTq, torqueUnit),
                "@ ${summary.peakWheelTorqueRpm.toInt()} RPM" + (baseTq?.let { String.format(Locale.US, " (%+.0f)", peakTq - it) }.orEmpty())) to colorTorque,
            Triple("EST. CRANK BHP", String.format(Locale.US, "%.0f BHP", summary.peakCrankHp),
                String.format(Locale.US, "%.0f%% loss", metadata.drivetrainLossPct)) to colorCrank,
            Triple("CROSSOVER / PTS", if (summary.crossoverRpm != null) "5252 RPM" else "${summary.points.size} PTS",
                if (isSim) "Simulated BMEP" else "Live OBD Sweep") to colorLoad,
        )

        cards.forEachIndexed { idx, (triple, accent) ->
            val left = MARGIN + idx * (cardW + cardGap)
            fillPaint.color = colorPanelBg
            canvas.drawRoundRect(RectF(left, y, left + cardW, y + cardH), 8f, 8f, fillPaint)
            strokePaint.color = accent
            strokePaint.strokeWidth = 1.2f
            canvas.drawRoundRect(RectF(left, y, left + cardW, y + cardH), 8f, 8f, strokePaint)

            textPaint.color = colorTextMuted
            textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textPaint.textSize = 7.2f
            canvas.drawText(triple.first, left + 10f, y + 15f, textPaint)

            textPaint.color = accent
            textPaint.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textPaint.textSize = 14.5f
            canvas.drawText(triple.second, left + 10f, y + 34f, textPaint)

            textPaint.color = colorTextMuted
            textPaint.typeface = Typeface.DEFAULT
            textPaint.textSize = 7.5f
            canvas.drawText(triple.third, left + 10f, y + 46f, textPaint)
        }

        // 4. Vector Horsepower & Torque Curve Chart
        y += cardH + 14f
        textPaint.color = colorTextDark
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.textSize = 10f
        canvas.drawText("HORSEPOWER, TORQUE & ENGINE LOAD CURVE", MARGIN, y + 8f, textPaint)

        y += 14f
        val chartH = 225f
        val chartRect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + chartH)
        fillPaint.color = Color.WHITE
        canvas.drawRoundRect(chartRect, 8f, 8f, fillPaint)
        strokePaint.color = colorBorder
        strokePaint.strokeWidth = 1f
        canvas.drawRoundRect(chartRect, 8f, 8f, strokePaint)

        if (summary.points.size >= 2) {
            drawDynoChart(canvas, chartRect, summary.points, baseline?.points.orEmpty(), isMetric, torqueUnit)
        }

        // Legend row
        y += chartH + 14f
        val legends = listOf(
            "Wheel HP (WHP)" to colorHp,
            "Wheel Torque ($torqueUnit)" to colorTorque,
            "Crank BHP (dashed)" to colorCrank,
            "Engine Load % (dashed)" to colorLoad,
        )
        var lx = MARGIN
        legends.forEach { (label, col) ->
            fillPaint.color = col
            canvas.drawCircle(lx + 4f, y - 3f, 4f, fillPaint)
            textPaint.color = colorTextDark
            textPaint.typeface = Typeface.DEFAULT
            textPaint.textSize = 8f
            canvas.drawText(label, lx + 12f, y, textPaint)
            lx += 118f
        }

        // 5. Data Table (evenly sampled up to 16 rows for crisp single-page readability)
        y += 18f
        textPaint.color = colorTextDark
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.textSize = 10f
        canvas.drawText("SESSION DATA TABLE", MARGIN, y, textPaint)
        y += 8f

        val colHeaders = listOf("RPM", "LOAD %", "VE %", "WHP", "CRANK BHP", "TORQUE ($torqueUnit)", "kW")
        val colOffsets = listOf(8f, 76f, 146f, 218f, 292f, 386f, 488f)

        fillPaint.color = colorDarkHeader
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 18f, fillPaint)
        textPaint.color = Color.WHITE
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textPaint.textSize = 7.8f
        colHeaders.forEachIndexed { i, h ->
            canvas.drawText(h, MARGIN + colOffsets[i], y + 12f, textPaint)
        }
        y += 18f

        val tableRows = sampleEvenly(summary.points, 15)
        textPaint.typeface = Typeface.MONOSPACE
        textPaint.textSize = 8f
        tableRows.forEachIndexed { rowIdx, pt ->
            if (y + 15f > PAGE_HEIGHT - 44f) return@forEachIndexed
            if (rowIdx % 2 == 1) {
                fillPaint.color = colorPanelBg
                canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + 15f, fillPaint)
            }
            val tqVal = if (isMetric) pt.wheelTorqueNm else pt.wheelTorqueFtLb
            val vals = listOf(
                String.format(Locale.US, "%.0f", pt.rpm),
                String.format(Locale.US, "%.0f%%", pt.loadPct),
                String.format(Locale.US, "%.0f%%", pt.vePct),
                String.format(Locale.US, "%.1f", pt.wheelHp),
                String.format(Locale.US, "%.1f", pt.crankHp),
                String.format(Locale.US, "%.1f", tqVal),
                String.format(Locale.US, "%.1f", pt.wheelKw),
            )
            textPaint.color = colorTextDark
            vals.forEachIndexed { i, v ->
                canvas.drawText(v, MARGIN + colOffsets[i], y + 11f, textPaint)
            }
            y += 15f
        }

        // Footer
        strokePaint.color = colorBorder
        strokePaint.strokeWidth = 0.7f
        canvas.drawLine(MARGIN, PAGE_HEIGHT - 34f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 34f, strokePaint)
        textPaint.color = colorTextMuted
        textPaint.typeface = Typeface.DEFAULT
        textPaint.textSize = 7.5f
        val disclaimer = if (isSim) {
            "Generated by OpenOBD AI · Values are simulated from BMEP torque modeling and RPM/load inputs, not a certified chassis dyno."
        } else {
            "Generated by OpenOBD AI · Values are estimated from live OBD-II RPM & engine load telemetry, not a certified chassis dyno."
        }
        canvas.drawText(disclaimer, MARGIN, PAGE_HEIGHT - 20f, textPaint)
    }

    private fun drawDynoChart(
        canvas: Canvas,
        outer: RectF,
        points: List<DrumDynoCurvePoint>,
        basePoints: List<DrumDynoCurvePoint>,
        isMetric: Boolean,
        torqueUnit: String,
    ) {
        val padL = 38f
        val padR = 38f
        val padT = 18f
        val padB = 26f
        val plot = RectF(outer.left + padL, outer.top + padT, outer.right - padR, outer.bottom - padB)
        val w = plot.width()
        val h = plot.height()

        val torqueOf: (DrumDynoCurvePoint) -> Double = { if (isMetric) it.wheelTorqueNm else it.wheelTorqueFtLb }
        val minRpm = points.minOf { it.rpm }
        val maxRpm = points.maxOf { it.rpm }.coerceAtLeast(minRpm + 500.0)
        val shareScale = !isMetric

        val maxHpRaw = maxOf(points.maxOf { it.crankHp }, basePoints.maxOfOrNull { it.wheelHp } ?: 0.0).coerceAtLeast(30.0)
        val maxTqRaw = maxOf(points.maxOf(torqueOf), basePoints.maxOfOrNull(torqueOf) ?: 0.0).coerceAtLeast(40.0)
        val maxHpAxis = if (shareScale) niceCeil(maxOf(maxHpRaw, maxTqRaw) * 1.15) else niceCeil(maxHpRaw * 1.15)
        val maxTqAxis = if (shareScale) maxHpAxis else niceCeil(maxTqRaw * 1.15)

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(225, 230, 238)
            strokeWidth = 0.8f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorTextMuted
            textSize = 7.2f
        }

        // Horizontal grid & axis labels
        for (i in 0..4) {
            val frac = i / 4f
            val gy = plot.top + h * frac
            canvas.drawLine(plot.left, gy, plot.right, gy, gridPaint)

            val hpTick = (maxHpAxis * (1.0 - frac)).toInt()
            labelPaint.color = colorHp
            labelPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText("$hpTick", plot.left - 6f, gy + 2.5f, labelPaint)

            val tqTick = (maxTqAxis * (1.0 - frac)).toInt()
            labelPaint.color = colorTorque
            labelPaint.textAlign = Paint.Align.LEFT
            canvas.drawText("$tqTick", plot.right + 6f, gy + 2.5f, labelPaint)
        }
        // Vertical RPM grid & labels
        for (i in 0..4) {
            val frac = i / 4f
            val gx = plot.left + w * frac
            canvas.drawLine(gx, plot.top, gx, plot.bottom, gridPaint)
            val rpmTick = (minRpm + (maxRpm - minRpm) * frac).toInt()
            labelPaint.color = colorTextMuted
            labelPaint.textAlign = Paint.Align.CENTER
            canvas.drawText("$rpmTick", gx, plot.bottom + 13f, labelPaint)
        }
        labelPaint.textAlign = Paint.Align.LEFT
        labelPaint.color = colorHp
        canvas.drawText("HP", outer.left + 8f, outer.top + 11f, labelPaint)
        labelPaint.color = colorTorque
        labelPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText(torqueUnit, outer.right - 8f, outer.top + 11f, labelPaint)

        fun xOf(rpm: Double): Float = plot.left + (((rpm - minRpm) / (maxRpm - minRpm)).coerceIn(0.0, 1.0) * w).toFloat()
        fun yHp(hp: Double): Float = plot.bottom - ((hp / maxHpAxis).coerceIn(0.0, 1.0) * h).toFloat()
        fun yTq(tq: Double): Float = plot.bottom - ((tq / maxTqAxis).coerceIn(0.0, 1.0) * h).toFloat()
        fun yLoad(load: Double): Float = plot.bottom - ((load / 100.0).coerceIn(0.0, 1.0) * h).toFloat()

        // 5252 RPM crossover guide line
        if (shareScale && 5252.0 in minRpm..maxRpm) {
            val cx = xOf(5252.0)
            val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(150, 160, 175)
                strokeWidth = 1f
                pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
            }
            canvas.drawLine(cx, plot.top, cx, plot.bottom, crossPaint)
        }

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        // Baseline ghost curves
        if (basePoints.size >= 2) {
            linePaint.pathEffect = DashPathEffect(floatArrayOf(3f, 3f), 0f)
            linePaint.strokeWidth = 1.2f
            linePaint.color = Color.argb(110, 220, 38, 60)
            canvas.drawPath(buildPath(basePoints.map { xOf(it.rpm) to yHp(it.wheelHp) }), linePaint)
            linePaint.color = Color.argb(110, 0, 152, 196)
            canvas.drawPath(buildPath(basePoints.map { xOf(it.rpm) to yTq(torqueOf(it)) }), linePaint)
        }

        // Engine Load % overlay
        linePaint.pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
        linePaint.strokeWidth = 1.1f
        linePaint.color = colorLoad
        canvas.drawPath(buildPath(points.map { xOf(it.rpm) to yLoad(it.loadPct) }), linePaint)

        // Crank BHP overlay
        linePaint.pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f)
        linePaint.strokeWidth = 1.4f
        linePaint.color = colorCrank
        canvas.drawPath(buildPath(points.map { xOf(it.rpm) to yHp(it.crankHp) }), linePaint)

        // Wheel HP fill + line
        linePaint.pathEffect = null
        val hpPts = points.map { xOf(it.rpm) to yHp(it.wheelHp) }
        val hpPath = buildPath(hpPts)
        val fillPath = Path(hpPath).apply {
            lineTo(hpPts.last().first, plot.bottom)
            lineTo(hpPts.first().first, plot.bottom)
            close()
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(28, 220, 38, 60) }
        canvas.drawPath(fillPath, fill)
        linePaint.strokeWidth = 2.2f
        linePaint.color = colorHp
        canvas.drawPath(hpPath, linePaint)

        // Wheel Torque line
        linePaint.strokeWidth = 2.0f
        linePaint.color = colorTorque
        canvas.drawPath(buildPath(points.map { xOf(it.rpm) to yTq(torqueOf(it)) }), linePaint)

        // Peak dots
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val pkHp = points.maxBy { it.wheelHp }
        val pkTq = points.maxBy { it.wheelTorqueNm }
        dotPaint.color = colorHp
        canvas.drawCircle(xOf(pkHp.rpm), yHp(pkHp.wheelHp), 3.6f, dotPaint)
        dotPaint.color = colorTorque
        canvas.drawCircle(xOf(pkTq.rpm), yTq(torqueOf(pkTq)), 3.6f, dotPaint)
    }

    private fun buildPath(pts: List<Pair<Float, Float>>): Path {
        val p = Path()
        if (pts.isEmpty()) return p
        p.moveTo(pts[0].first, pts[0].second)
        for (i in 1 until pts.size) {
            p.lineTo(pts[i].first, pts[i].second)
        }
        return p
    }

    private fun sampleEvenly(points: List<DrumDynoCurvePoint>, maxRows: Int): List<DrumDynoCurvePoint> {
        if (points.size <= maxRows) return points
        return List(maxRows) { idx ->
            val pos = (idx.toDouble() * (points.size - 1)) / (maxRows - 1)
            points[pos.toInt().coerceIn(0, points.lastIndex)]
        }
    }

    private fun niceCeil(value: Double): Double {
        val step = when {
            value <= 120 -> 20.0
            value <= 300 -> 50.0
            value <= 800 -> 100.0
            else -> 200.0
        }
        return ceil(value / step) * step
    }
}
