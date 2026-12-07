// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AlertDialog

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

/** Fills [container] with round swatches for the given ARGB colors. */
fun LinearLayout.showSwatches(colors: List<Int>, sizeDp: Int) {
    removeAllViews()
    val size = context.dp(sizeDp)
    val margin = context.dp(6)
    colors.forEach { argb ->
        val v = View(context)
        v.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(argb)
            setStroke(context.dp(2), context.getColor(R.color.hackon_dim))
        }
        addView(v, LinearLayout.LayoutParams(size, size).apply { marginEnd = margin })
    }
}

/** A SeekBar and a number field that stay in sync, for choosing 0..100 % left. */
class PercentPicker(context: Context, initial: Int) {
    val view: LinearLayout
    private val seek: SeekBar
    private val number: EditText
    private var syncing = false

    val value: Int
        get() = number.text.toString().toIntOrNull()?.coerceIn(0, 100) ?: seek.progress

    init {
        val pad = context.dp(20)
        view = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, context.dp(8), pad, 0)
        }
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        seek = SeekBar(context).apply { max = 100; progress = initial.coerceIn(0, 100) }
        number = EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(initial.coerceIn(0, 100).toString())
            setEms(3)
            setSelectAllOnFocus(true)
        }
        val pct = TextView(context).apply { text = "%"; textSize = 18f; setTextColor(context.getColor(R.color.hackon_amber)) }
        row.addView(seek, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(number)
        row.addView(pct)
        view.addView(row)

        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                if (fromUser && !syncing) {
                    syncing = true; number.setText(p.toString()); syncing = false
                }
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        number.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(e: Editable?) {
                if (syncing) return
                val v = e.toString().toIntOrNull() ?: return
                syncing = true; seek.progress = v.coerceIn(0, 100); syncing = false
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
    }
}

/** Shows a "% left" dialog and calls [onOk] with the chosen value. */
fun Context.askPercent(title: String, initial: Int, onCancel: () -> Unit = {}, onOk: (Int) -> Unit): AlertDialog {
    val picker = PercentPicker(this, initial)
    return AlertDialog.Builder(this)
        .setTitle(title)
        .setMessage(R.string.percent_left_prompt)
        .setView(picker.view)
        .setPositiveButton(R.string.save) { _, _ -> onOk(picker.value) }
        .setNegativeButton(R.string.cancel) { _, _ -> onCancel() }
        .setOnCancelListener { onCancel() }
        .showSticky()
}

/** Loads Bambu's official color table from assets once; null if it cannot be read. */
object ColorTable {
    @Volatile private var table: BambuColors? = null
    @Volatile private var failed = false

    fun get(context: Context): BambuColors? {
        table?.let { return it }
        if (failed) return null
        return synchronized(this) {
            table ?: try {
                val json = context.applicationContext.assets.open("bambu_colors.json").bufferedReader().use { it.readText() }
                BambuColors(json).also { table = it }
            } catch (e: Exception) {
                failed = true
                null
            }
        }
    }

    fun language(): String = java.util.Locale.getDefault().language

    fun nameFor(context: Context, t: BambuTag): String =
        BambuColors.nameFor(get(context), t.materialId, t.variantId, t.colorHex, t.colors, language())
}

fun SpoolItem.colors(): List<Int> = colorHex.mapNotNull { InventoryJson.parseColor(it) }

/**
 * Shows the dialog so that a stray touch outside it does not close it.
 * Back still cancels, and the dialog's own buttons work as usual.
 */
fun AlertDialog.Builder.showSticky(): AlertDialog =
    create().apply {
        setCanceledOnTouchOutside(false)
        show()
    }
