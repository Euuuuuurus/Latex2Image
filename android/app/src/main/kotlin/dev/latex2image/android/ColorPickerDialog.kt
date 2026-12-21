package dev.latex2image.android

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.latex2image.core.AutoPalette

/** 轻量颜色选择器：可视化色板网格 + 自定义 Hex，自动适配 Material 深色对话框。 */
object ColorPickerDialog {

    private data class Preset(val name: String, val color: Int)

    private val presets = listOf(
        Preset("深空蓝", 0xFF2563EB.toInt()),
        Preset("青蓝", 0xFF0891B2.toInt()),
        Preset("松石绿", 0xFF0D9488.toInt()),
        Preset("森林绿", 0xFF15803D.toInt()),
        Preset("紫罗兰", 0xFF7C3AED.toInt()),
        Preset("玫红", 0xFFDB2777.toInt()),
        Preset("日落橙", 0xFFEA580C.toInt()),
        Preset("朱红", 0xFFDC2626.toInt()),
        Preset("琥珀", 0xFFD97706.toInt()),
        Preset("石墨", 0xFF0F172A.toInt()),
        Preset("浅雾", 0xFFF8FAFC.toInt()),
        Preset("纯白", 0xFFFFFFFF.toInt()),
    )

    fun show(
        context: Context,
        title: String,
        current: Int,
        allowAuto: Boolean = false,
        onAuto: (() -> Unit)? = null,
        onPicked: (Int) -> Unit,
    ) {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
        }
        var dialog: AlertDialog? = null

        if (allowAuto) {
            val auto = MaterialButton(
                context,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle,
            ).apply {
                text = context.getString(R.string.color_picker_auto)
                isAllCaps = false
                textSize = 13f
                setOnClickListener {
                    dialog?.dismiss()
                    onAuto?.invoke()
                }
            }
            root.addView(
                auto,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { bottomMargin = dp(12) },
            )
        }

        val grid = GridLayout(context).apply {
            columnCount = 4
            alignmentMode = GridLayout.ALIGN_BOUNDS
            useDefaultMargins = false
        }
        val labelColor = resolveThemeColor(
            context,
            com.google.android.material.R.attr.colorOnSurfaceVariant,
            Color.GRAY,
        )
        val rippleAttr = TypedValue()
        val hasRipple = context.theme.resolveAttribute(
            android.R.attr.selectableItemBackgroundBorderless,
            rippleAttr,
            true,
        )

        presets.forEach { preset ->
            val cell = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true
                isFocusable = true
                contentDescription = preset.name
                if (hasRipple) setBackgroundResource(rippleAttr.resourceId)
                setOnClickListener {
                    dialog?.dismiss()
                    onPicked(preset.color)
                }
            }
            cell.layoutParams = GridLayout.LayoutParams().apply {
                width = 0
                height = ViewGroup.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                rowSpec = GridLayout.spec(GridLayout.UNDEFINED)
                setMargins(dp(4), dp(4), dp(4), dp(4))
            }

            val selected = (preset.color and 0xFFFFFF) == (current and 0xFFFFFF)
            val lightSwatch = AutoPalette.luminance(preset.color) > 0.58
            val ringColor = when {
                selected && lightSwatch -> Color.rgb(37, 99, 235)
                selected -> Color.WHITE
                lightSwatch -> 0x33000000
                else -> 0x33FFFFFF
            }
            val swatch = FrameLayout(context)
            val circle = android.view.View(context).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(preset.color)
                    setStroke(dp(if (selected) 3 else 1), ringColor)
                }
            }
            swatch.addView(
                circle,
                FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER),
            )
            if (selected) {
                val check = TextView(context).apply {
                    text = "✓"
                    gravity = Gravity.CENTER
                    textSize = 17f
                    setTextColor(
                        if (AutoPalette.luminance(preset.color) > 0.58) Color.rgb(15, 23, 42)
                        else Color.WHITE,
                    )
                }
                swatch.addView(
                    check,
                    FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER),
                )
            }
            cell.addView(
                swatch,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
            val label = TextView(context).apply {
                text = preset.name
                gravity = Gravity.CENTER
                textSize = 10f
                setTextColor(labelColor)
                maxLines = 1
            }
            cell.addView(
                label,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(2) },
            )
            grid.addView(cell)
        }
        root.addView(
            grid,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )

        val custom = MaterialButton(
            context,
            null,
            com.google.android.material.R.attr.materialButtonOutlinedStyle,
        ).apply {
            text = context.getString(R.string.color_picker_custom_hex)
            isAllCaps = false
            textSize = 13f
            setOnClickListener {
                dialog?.dismiss()
                showHexDialog(context, title, current, onPicked)
            }
        }
        root.addView(
            custom,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(8) },
        )

        dialog = MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setView(root)
            .setNegativeButton(R.string.color_picker_cancel, null)
            .create()
        dialog.show()
    }

    private fun resolveThemeColor(context: Context, attr: Int, fallback: Int): Int {
        val value = TypedValue()
        if (!context.theme.resolveAttribute(attr, value, true)) return fallback
        return if (value.resourceId != 0) {
            androidx.core.content.ContextCompat.getColor(context, value.resourceId)
        } else {
            value.data
        }
    }

    private fun showHexDialog(context: Context, title: String, current: Int, onPicked: (Int) -> Unit) {
        val density = context.resources.displayMetrics.density
        val edit = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine(true)
            hint = "RRGGBB"
            setText("#%06X".format(current and 0xFFFFFF))
            setSelection(text.length)
        }
        val box = FrameLayout(context).apply {
            setPadding((24 * density).toInt(), (8 * density).toInt(), (24 * density).toInt(), 0)
            addView(
                edit,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        MaterialAlertDialogBuilder(context)
            .setTitle(context.getString(R.string.color_picker_hex_title, title))
            .setView(box)
            .setPositiveButton(R.string.color_picker_apply) { _, _ ->
                val color = parseHex(edit.text.toString())
                if (color == null) {
                    Toast.makeText(context, R.string.color_picker_invalid, Toast.LENGTH_SHORT).show()
                } else {
                    onPicked(color)
                }
            }
            .setNegativeButton(R.string.color_picker_cancel, null)
            .show()
    }

    private fun parseHex(raw: String): Int? {
        val s = raw.trim().removePrefix("#")
        val hex = when (s.length) {
            3 -> s.map { "$it$it" }.joinToString("")
            6 -> s
            else -> return null
        }
        val rgb = hex.toLongOrNull(16)?.takeIf { it in 0..0xFFFFFF } ?: return null
        return 0xFF000000.toInt() or rgb.toInt()
    }
}