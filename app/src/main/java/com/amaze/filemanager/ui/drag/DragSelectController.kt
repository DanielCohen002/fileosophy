/*
 * Copyright (C) 2014-2026 Arpit Khurana <arpitkh96@gmail.com>, Vishal Nehra <vishalmeham2@gmail.com>,
 * Emmanuel Messulam<emmanuelbendavid@gmail.com>, Raymond Lai <airwave209gt at gmail.com> and Contributors.
 *
 * This file is part of Amaze File Manager.
 *
 * Amaze File Manager is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.amaze.filemanager.ui.drag

import android.view.Choreographer
import android.view.DragEvent
import android.view.View
import androidx.recyclerview.widget.RecyclerView
import com.amaze.filemanager.adapters.RecyclerAdapter
import com.amaze.filemanager.adapters.RecyclerAdapter.ListItem
import com.amaze.filemanager.ui.fragments.MainFragment
import com.amaze.filemanager.utils.Haptics
import kotlin.math.max
import kotlin.math.min

/**
 * Drag-to-select as a range between the row the drag started on and the row under the finger.
 * Dragging back towards the start therefore unselects again, and the list scrolls by itself while
 * the finger sits near its top or bottom edge.
 */
class DragSelectController(
    private val adapter: RecyclerAdapter,
    private val mainFragment: MainFragment,
) : View.OnDragListener {
    private var anchor = NO_POSITION
    private var current = NO_POSITION
    private var appliedLow = NO_POSITION
    private var appliedHigh = NO_POSITION
    private var checkedBeforeDrag: Set<Int> = emptySet()
    private var pointerX = 0f
    private var pointerY = 0f
    private var scrolling = false
    private var originX = Float.NaN
    private var originY = 0f
    private var armed = false
    private var lastFrameNanos = 0L
    private var decorView: View? = null

    val isActive get() = anchor != NO_POSITION

    private val listView: RecyclerView? get() = mainFragment.listView

    private val frameCallback =
        object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!isActive) {
                    scrolling = false
                    return
                }
                val list = listView
                val dy = scrollStep(frameTimeNanos)
                if (list != null && dy != 0) {
                    list.scrollBy(0, dy)
                    // Rows moved under a stationary finger, so no drag event will report it
                    updateFromPointer()
                }
                if (dy != 0) {
                    Choreographer.getInstance().postFrameCallback(this)
                } else {
                    scrolling = false
                }
            }
        }

    /** Call before the row the drag starts on gets selected. */
    fun start(
        position: Int,
        windowView: View,
    ) {
        stop()
        anchor = position
        current = position
        appliedLow = position
        appliedHigh = position
        checkedBeforeDrag = adapter.getCheckedItemsIndex().toSet()
        originX = Float.NaN
        armed = false
        decorView = windowView.rootView.also { it.setOnDragListener(this) }
    }

    fun stop() {
        anchor = NO_POSITION
        scrolling = false
        decorView?.setOnDragListener(null)
        decorView = null
    }

    /** Pointer position in screen coordinates. */
    fun onPointerMoved(
        screenX: Float,
        screenY: Float,
    ) {
        if (!isActive) return
        pointerX = screenX
        pointerY = screenY
        if (originX.isNaN()) {
            originX = screenX
            originY = screenY
        }
        if (!armed) {
            // A long press near the list edge must not scroll by itself; wait for a real drag
            val slop = ARM_DISTANCE_DP * (listView?.resources?.displayMetrics?.density ?: 1f)
            val dx = screenX - originX
            val dy = screenY - originY
            armed = dx * dx + dy * dy > slop * slop
        }
        updateFromPointer()
        if (!scrolling && scrollStep(System.nanoTime()) != 0) {
            scrolling = true
            lastFrameNanos = 0L
            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    override fun onDrag(
        v: View,
        event: DragEvent,
    ): Boolean =
        when (event.action) {
            DragEvent.ACTION_DRAG_STARTED, DragEvent.ACTION_DROP -> true
            DragEvent.ACTION_DRAG_LOCATION -> {
                val location = IntArray(2)
                v.getLocationOnScreen(location)
                onPointerMoved(location[0] + event.x, location[1] + event.y)
                true
            }
            DragEvent.ACTION_DRAG_ENDED -> {
                stop()
                true
            }
            else -> false
        }

    private fun listLocation(): IntArray {
        val location = IntArray(2)
        listView?.getLocationOnScreen(location)
        return location
    }

    private fun updateFromPointer() {
        val list = listView ?: return
        val location = listLocation()
        val x = pointerX - location[0]
        val y = pointerY - location[1]
        val position = positionAt(list, x, y)
        if (position != NO_POSITION && position != current) {
            current = position
            applyRange()
        }
    }

    private fun positionAt(
        list: RecyclerView,
        x: Float,
        y: Float,
    ): Int {
        val layoutManager = list.layoutManager ?: return NO_POSITION
        if (list.childCount == 0) return NO_POSITION
        if (y < 0) return list.getChildAdapterPosition(list.getChildAt(0))
        if (y > list.height) {
            return list.getChildAdapterPosition(list.getChildAt(list.childCount - 1))
        }
        val view =
            list.findChildViewUnder(x, y)
                ?: list.findChildViewUnder(list.width / 2f, y)
                ?: return NO_POSITION
        return layoutManager.getPosition(view)
    }

    private fun applyRange() {
        val items = adapter.itemsDigested ?: return
        if (items.isEmpty()) return
        val low = max(0, min(anchor, current))
        val high = min(items.size - 1, max(anchor, current))
        var changed = false
        for (i in min(low, appliedLow)..max(high, appliedHigh)) {
            if (i !in items.indices) continue
            val item = items[i]
            if (item.checked == ListItem.UNCHECKABLE) continue
            val wanted = i in low..high || i in checkedBeforeDrag
            if ((item.checked == ListItem.CHECKED) != wanted) {
                adapter.toggleChecked(i, null)
                changed = true
            }
        }
        appliedLow = low
        appliedHigh = high
        if (changed) listView?.let { Haptics.click(it.context) }
    }

    /** Pixels to scroll this frame; negative scrolls up. */
    private fun scrollStep(frameTimeNanos: Long): Int {
        if (!armed) return 0
        val list = listView ?: return 0
        val density = list.resources.displayMetrics.density
        val edge = min(list.height / 4f, EDGE_DP * density)
        val relativeY = pointerY - listLocation()[1]
        val direction: Int
        val depth: Float
        if (relativeY < edge) {
            direction = -1
            depth = (edge - relativeY) / edge
        } else if (relativeY > list.height - edge) {
            direction = 1
            depth = (relativeY - (list.height - edge)) / edge
        } else {
            return 0
        }
        val clamped = depth.coerceIn(0f, 1f)
        val seconds =
            if (lastFrameNanos == 0L) {
                FIRST_FRAME_SECONDS
            } else {
                ((frameTimeNanos - lastFrameNanos) / NANOS_PER_SECOND).coerceAtMost(MAX_FRAME_SECONDS)
            }
        lastFrameNanos = frameTimeNanos
        val speed = (MIN_SPEED_DP + (MAX_SPEED_DP - MIN_SPEED_DP) * clamped * clamped) * density
        val pixels = (speed * seconds).toInt().coerceAtLeast(1)
        if (!list.canScrollVertically(direction)) return 0
        return direction * pixels
    }

    companion object {
        private const val NO_POSITION = -1
        private const val EDGE_DP = 96f
        private const val ARM_DISTANCE_DP = 24f
        private const val MIN_SPEED_DP = 120f
        private const val MAX_SPEED_DP = 1600f
        private const val NANOS_PER_SECOND = 1_000_000_000f
        private const val FIRST_FRAME_SECONDS = 1f / 60
        private const val MAX_FRAME_SECONDS = 1f / 20
    }
}
