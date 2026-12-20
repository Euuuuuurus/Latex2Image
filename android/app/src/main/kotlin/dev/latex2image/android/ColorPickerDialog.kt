package dev.latex2image.android

import android.content.Context
import android.text.InputType
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** 轻量颜色选择器：预设色板 + 自定义 Hex，自动适配 Material 深色对话框。 */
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
        val labels = ArrayList<String>()
        if (allowAuto) labels += context.getString(R.string.color_picker_auto)
        presets.forEach { labels += "${it.name}  #%06X".format(it.color and 0xFFFFFF) }
        labels += context.getString(R.string.color_picker_custom_hex)

        MaterialAlertDialogBuilder(context)
            .setTitle(title)
            .setItems(labels.toTypedArray()) { _, which ->
                if (allowAuto && which == 0) {
                    onAuto?.invoke()
                    return@setItems
                }
                val index = which - if (allowAuto) 1 else 0
                if (index in presets.indices) {
                    onPicked(presets[index].color)
                } else {
                    showHexDialog(context, title, current, onPicked)
                }
            }
            .setNegativeButton(R.string.color_picker_cancel, null)
            .show()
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
