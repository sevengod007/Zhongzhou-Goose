/*
 * SPDX-License-Identifier: LGPL-2.1-or-later
 * SPDX-FileCopyrightText: Copyright 2026 Fcitx5 for Android Contributors
 */
package org.fcitx.fcitx5.android.input.keyboard

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import org.fcitx.fcitx5.android.R
import org.fcitx.fcitx5.android.core.StrokeActionTarget
import org.fcitx.fcitx5.android.core.StrokeFilterState
import org.fcitx.fcitx5.android.core.StrokeOperation
import org.fcitx.fcitx5.android.data.theme.Theme
import splitties.dimensions.dp

/** Shared ordinary/expanded renderer. No syllable IDs, candidate indexes, or local sequence. */
class StrokeFilterBar(
    context: Context,
    private val theme: Theme,
    vertical: Boolean,
    private val dispatch: (StrokeActionTarget) -> Unit
) : LinearLayout(context) {
    private var state = StrokeFilterState()
    private val controls = linkedMapOf<StrokeOperation, TextView>()
    private val sequence = TextView(context).apply {
        gravity = Gravity.CENTER
        textSize = 11f
        setTextColor(theme.altKeyTextColor)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.START
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    init {
        orientation = VERTICAL
        val strokes = LinearLayout(context).apply { orientation = if (vertical) VERTICAL else HORIZONTAL }
        val commands = LinearLayout(context).apply { orientation = HORIZONTAL }
        val operations = listOf(
            Triple(StrokeOperation.HORIZONTAL, "一", R.string.stroke_filter_horizontal),
            Triple(StrokeOperation.VERTICAL, "丨", R.string.stroke_filter_vertical),
            Triple(StrokeOperation.LEFT_FALLING, "丿", R.string.stroke_filter_left_falling),
            Triple(StrokeOperation.DOT, "丶㇏", R.string.stroke_filter_dot),
            Triple(StrokeOperation.TURN, "㇕", R.string.stroke_filter_turn)
        )
        operations.forEach { (operation, glyph, label) ->
            strokes.addView(button(operation, glyph, context.getString(label)),
                if (vertical) LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
                else LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        }
        listOf(StrokeOperation.UNDO to R.string.stroke_filter_undo, StrokeOperation.CLEAR to R.string.stroke_filter_clear)
            .forEach { (operation, label) ->
                commands.addView(button(operation, context.getString(label), context.getString(label)),
                    LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            }
        if (vertical) {
            addView(sequence, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
            addView(strokes, LayoutParams(LayoutParams.MATCH_PARENT, 0, 5f))
            addView(commands, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        } else {
            val status = LinearLayout(context).apply { orientation = HORIZONTAL }
            status.addView(sequence, LayoutParams(0, LayoutParams.MATCH_PARENT, 2f))
            status.addView(commands, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
            addView(status, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
            addView(strokes, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        }
        bind(state)
    }

    private fun button(operation: StrokeOperation, label: String, description: String): TextView =
        TextView(context).apply {
            text = label
            textSize = if (operation == StrokeOperation.UNDO || operation == StrokeOperation.CLEAR) 11f else 19f
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(0, 0, 0, 0)
            setTextColor(theme.altKeyTextColor)
            contentDescription = description
            isFocusable = false
            background = GradientDrawable().apply {
                setColor(theme.altKeyBackgroundColor)
                cornerRadius = dp(4f)
            }
            // Capture on DOWN, not on release: a new composition must never inherit an old tap.
            var pressedTarget: StrokeActionTarget? = null
            var pressed = false
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        pressed = true
                        pressedTarget = StrokeActionTarget(state.context, operation).takeIf { isEnabled }
                    }
                    MotionEvent.ACTION_CANCEL -> { pressed = false; pressedTarget = null }
                    MotionEvent.ACTION_POINTER_DOWN -> { pressedTarget = null }
                }
                false
            }
            setOnClickListener {
                val target = if (pressed) pressedTarget else StrokeActionTarget(state.context, operation)
                pressed = false
                pressedTarget = null
                if (isEnabled && target != null) dispatch(target)
            }
            controls[operation] = this
        }

    fun bind(value: StrokeFilterState) {
        state = value
        val glyphs = value.sequence.map { when (it) {
            'h' -> '一'; 's' -> '丨'; 'p' -> '丿'; 'n' -> '丶'; 'z' -> '㇕'; else -> it
        } }.joinToString("")
        val status = when {
            glyphs.isNotEmpty() -> context.getString(R.string.stroke_filter_sequence, glyphs)
            value.available -> context.getString(R.string.stroke_filter_hint)
            else -> context.getString(R.string.stroke_filter_unavailable)
        }
        sequence.text = status + if (value.truncated) " · " + context.getString(R.string.stroke_filter_incomplete) else ""
        sequence.contentDescription = status + if (value.truncated) ", " + context.getString(R.string.stroke_filter_truncated) else ""
        controls.forEach { (operation, button) ->
            val enabled = if (operation == StrokeOperation.UNDO || operation == StrokeOperation.CLEAR)
                value.sequence.isNotEmpty() else value.available
            button.isEnabled = enabled
            button.alpha = if (enabled) 1f else 0.4f
        }
    }
}
