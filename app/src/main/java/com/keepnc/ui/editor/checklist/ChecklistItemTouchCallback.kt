package com.keepnc.ui.editor.checklist

import android.graphics.Canvas
import android.view.HapticFeedbackConstants
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import com.keepnc.R
import kotlin.math.abs

/**
 * Handles drag-and-drop reordering (by right-aligned drag handle) and
 * horizontal swipe-to-indent gestures without dismissing rows.
 */
class ChecklistItemTouchCallback(
    private val adapter: ChecklistAdapter
) : ItemTouchHelper.Callback() {

    private var activeDrag = false
    private var activeSwipeItemId: Long? = null
    private var pendingSwipeDelta: Int = 0
    private var hapticTriggeredForSwipe = false

    override fun isLongPressDragEnabled(): Boolean = false

    override fun isItemViewSwipeEnabled(): Boolean = adapter.isEditingEnabled

    override fun getMovementFlags(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder
    ): Int {
        if (viewHolder !is ChecklistAdapter.ItemViewHolder || !adapter.isEditingEnabled) {
            return makeMovementFlags(0, 0)
        }
        val dragFlags = ItemTouchHelper.UP or ItemTouchHelper.DOWN
        val swipeFlags = ItemTouchHelper.START or ItemTouchHelper.END
        return makeMovementFlags(dragFlags, swipeFlags)
    }

    override fun canDropOver(
        recyclerView: RecyclerView,
        current: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
    ): Boolean {
        val fromPos = current.bindingAdapterPosition
        val toPos = target.bindingAdapterPosition
        if (fromPos == RecyclerView.NO_POSITION || toPos == RecyclerView.NO_POSITION) return false
        return adapter.canMoveRow(fromPos, toPos)
    }

    override fun onMove(
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        target: RecyclerView.ViewHolder
    ): Boolean {
        val fromPos = viewHolder.bindingAdapterPosition
        val toPos = target.bindingAdapterPosition
        if (fromPos == RecyclerView.NO_POSITION || toPos == RecyclerView.NO_POSITION) return false
        return adapter.onRowMoved(fromPos, toPos)
    }

    override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
        // Never called because getSwipeThreshold / getSwipeEscapeVelocity prevent dismissal
    }

    override fun getSwipeThreshold(viewHolder: RecyclerView.ViewHolder): Float = 2.0f

    override fun getSwipeEscapeVelocity(defaultValue: Float): Float = Float.MAX_VALUE

    override fun getSwipeVelocityThreshold(defaultValue: Float): Float = Float.MAX_VALUE

    override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
        super.onSelectedChanged(viewHolder, actionState)
        if (viewHolder == null) return
        val pos = viewHolder.bindingAdapterPosition
        if (pos == RecyclerView.NO_POSITION) return

        when (actionState) {
            ItemTouchHelper.ACTION_STATE_DRAG -> {
                activeDrag = true
                val density = viewHolder.itemView.resources.displayMetrics.density
                viewHolder.itemView.elevation = 8f * density
                viewHolder.itemView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                adapter.beginDrag(pos)
            }
            ItemTouchHelper.ACTION_STATE_SWIPE -> {
                activeSwipeItemId = adapter.getItemAtRow(pos)?.id
                pendingSwipeDelta = 0
                hapticTriggeredForSwipe = false
            }
        }
    }

    override fun onChildDraw(
        c: Canvas,
        recyclerView: RecyclerView,
        viewHolder: RecyclerView.ViewHolder,
        dX: Float,
        dY: Float,
        actionState: Int,
        isCurrentlyActive: Boolean
    ) {
        if (actionState != ItemTouchHelper.ACTION_STATE_SWIPE) {
            super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
            return
        }

        val itemView = viewHolder.itemView
        val density = itemView.resources.displayMetrics.density
        val maxVisualDx = 72f * density
        val triggerThreshold = 48f * density

        val itemId = activeSwipeItemId
        val delta = if (dX > 0f) 1 else if (dX < 0f) -1 else 0
        val canMoveIndent = itemId != null && delta != 0 && adapter.canIndent(itemId, delta)

        val clampedDx = if (canMoveIndent) {
            dX.coerceIn(-maxVisualDx, maxVisualDx)
        } else {
            (dX * 0.15f).coerceIn(-20f * density, 20f * density)
        }

        if (isCurrentlyActive && canMoveIndent) {
            if (abs(clampedDx) >= triggerThreshold) {
                pendingSwipeDelta = delta
                if (!hapticTriggeredForSwipe) {
                    hapticTriggeredForSwipe = true
                    itemView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            } else {
                pendingSwipeDelta = 0
                hapticTriggeredForSwipe = false
            }
        }

        if (abs(clampedDx) > 4f * density && canMoveIndent) {
            val iconRes = if (delta > 0) R.drawable.ic_indent_increase else R.drawable.ic_indent_decrease
            val rawDrawable = ContextCompat.getDrawable(itemView.context, iconRes)
            if (rawDrawable != null) {
                val drawable = DrawableCompat.wrap(rawDrawable.mutate())
                val tintColor = if (abs(clampedDx) >= triggerThreshold) {
                    MaterialColors.getColor(itemView, com.google.android.material.R.attr.colorPrimary)
                } else {
                    MaterialColors.getColor(itemView, com.google.android.material.R.attr.colorOnSurfaceVariant)
                }
                DrawableCompat.setTint(drawable, tintColor)

                val iconSize = (24f * density).toInt()
                val iconTop = itemView.top + (itemView.height - iconSize) / 2
                val margin = (16f * density).toInt()
                if (delta > 0) {
                    val left = itemView.left + margin
                    drawable.setBounds(left, iconTop, left + iconSize, iconTop + iconSize)
                } else {
                    val right = itemView.right - margin
                    drawable.setBounds(right - iconSize, iconTop, right, iconTop + iconSize)
                }
                drawable.draw(c)
            }
        }

        itemView.translationX = clampedDx
    }

    override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
        super.clearView(recyclerView, viewHolder)
        viewHolder.itemView.elevation = 0f
        viewHolder.itemView.translationX = 0f

        if (activeDrag) {
            activeDrag = false
            recyclerView.post {
                adapter.endDrag()
            }
        }

        val swipeId = activeSwipeItemId
        val delta = pendingSwipeDelta
        activeSwipeItemId = null
        pendingSwipeDelta = 0
        hapticTriggeredForSwipe = false

        if (swipeId != null && delta != 0) {
            recyclerView.post {
                adapter.swipeIndent(swipeId, delta)
            }
        }
    }
}
