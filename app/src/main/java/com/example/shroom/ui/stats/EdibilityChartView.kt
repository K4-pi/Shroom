package com.example.shroom.ui.stats

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.example.shroom.R
import kotlin.math.min

/**
 * Donut chart of saved finds split by edibility, with the total in the middle.
 */
class EdibilityChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private var edible = 0
    private var caution = 0
    private var poisonous = 0

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.ink_brown)
        textAlign = Paint.Align.CENTER
        typeface = ResourcesCompat.getFont(context, R.font.medievalsharp)
            ?: Typeface.create(Typeface.SERIF, Typeface.NORMAL)
    }
    private val colors = intArrayOf(
        ContextCompat.getColor(context, R.color.forest_moss),
        ContextCompat.getColor(context, R.color.caution_amber),
        ContextCompat.getColor(context, R.color.seal_wax),
    )
    private val emptyColor = ContextCompat.getColor(context, R.color.taupe)

    /**
     * @brief Sets the edibility counts drawn by the ring.
     * @param edible Number of edible finds.
     * @param caution Number of finds to treat with caution.
     * @param poisonous Number of poisonous finds.
     * @return Nothing.
     */
    fun setCounts(edible: Int, caution: Int, poisonous: Int) {
        this.edible = edible
        this.caution = caution
        this.poisonous = poisonous
        invalidate()
    }

    /**
     * @brief Draws one ring segment per edibility, proportional to its count.
     * @brief Draws a neutral ring and hides the total when nothing is saved.
     * @param canvas Canvas handed by the view system.
     * @return Nothing.
     */
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val stroke = resources.displayMetrics.density * 22f
        val radius = min(width, height) / 2f - stroke / 2f
        val cx = width / 2f
        val cy = height / 2f
        ringPaint.strokeWidth = stroke
        slicePaint.strokeWidth = stroke
        ringPaint.color = emptyColor
        canvas.drawCircle(cx, cy, radius, ringPaint)

        val counts = intArrayOf(edible, caution, poisonous)
        val total = counts.sum()
        if (total == 0) return

        var start = -90f
        counts.forEachIndexed { index, count ->
            if (count == 0) return@forEachIndexed
            val sweep = 360f * count / total
            slicePaint.color = colors[index]
            canvas.drawArc(
                cx - radius,
                cy - radius,
                cx + radius,
                cy + radius,
                start,
                if (sweep > 6f) sweep - 2f else sweep,
                false,
                slicePaint,
            )
            start += sweep
        }

        centerPaint.textSize = resources.displayMetrics.scaledDensity * 22f
        canvas.drawText(total.toString(), cx, cy + centerPaint.textSize / 3f, centerPaint)
    }
}
