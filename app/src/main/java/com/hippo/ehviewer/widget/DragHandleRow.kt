package com.hippo.ehviewer.widget

import android.content.Context
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.descendants
import androidx.core.view.isInvisible
import com.google.android.material.chip.Chip
import com.hippo.ehviewer.R

/** Hides the drag artwork when it meets displayed text, while leaving the drag target in place. */
class DragHandleRow(context: Context, attrs: AttributeSet) : FrameLayout(context, attrs) {
    private lateinit var icon: View
    private lateinit var labels: List<TextView>
    private val dots = RectF()
    private val labelBounds = Rect()
    private val checkBeforeDraw = ViewTreeObserver.OnPreDrawListener {
        updateIconVisibility()
        true
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        icon = findViewById(R.id.drag_handle_icon)
        labels = descendants.filterIsInstance<TextView>().toList()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // Text can reflow without relaying out the row. Check the layout before it draws.
        viewTreeObserver.addOnPreDrawListener(checkBeforeDraw)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(checkBeforeDraw)
        super.onDetachedFromWindow()
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        updateIconVisibility()
    }

    private fun updateIconVisibility() {
        // The visible dots in v_drag_dots_x24 occupy only this part of its 24x24 viewport.
        val scaleX = icon.width / 24f
        val scaleY = icon.height / 24f
        dots.set(
            icon.left + 7.5f * scaleX, icon.top + 4.4f * scaleY,
            icon.left + 16.5f * scaleX, icon.top + 19.6f * scaleY
        )
        val hideIcon = labels.any(::overlapsDots)
        if (icon.isInvisible != hideIcon) icon.isInvisible = hideIcon
    }

    private fun overlapsDots(label: TextView): Boolean {
        if (label.visibility != VISIBLE || label.text.isEmpty()) return false
        label.getDrawingRect(labelBounds)
        offsetDescendantRectToMyCoords(label, labelBounds)
        if (label is Chip) {
            // The chip background also occupies space over the dots.
            return dots.intersects(
                labelBounds.left.toFloat(), labelBounds.top.toFloat(),
                labelBounds.right.toFloat(), labelBounds.bottom.toFloat()
            )
        }

        val textLayout = label.layout ?: return false
        val contentLeft = (labelBounds.left + label.compoundPaddingLeft).toFloat()
        val contentRight = (labelBounds.right - label.compoundPaddingRight).toFloat()
        val textX = contentLeft - label.scrollX
        val textY = labelBounds.top + label.totalPaddingTop - label.scrollY
        val maxLines = label.maxLines.takeIf { it >= 0 } ?: Int.MAX_VALUE
        for (line in 0 until minOf(textLayout.lineCount, maxLines)) {
            // Read the laid-out line, including any ellipsis drawn at the end.
            val lineLeft = maxOf(contentLeft, textX + textLayout.getLineLeft(line))
            val lineRight = minOf(contentRight, textX + textLayout.getLineRight(line))
            if (lineLeft < lineRight && dots.intersects(
                    lineLeft, (textY + textLayout.getLineTop(line)).toFloat(),
                    lineRight, (textY + textLayout.getLineBottom(line)).toFloat()
                )
            ) return true
        }
        return false
    }
}
