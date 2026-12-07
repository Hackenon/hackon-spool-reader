// HackOn Spool Reader
// Copyright (C) 2026 HackOn Systems
//
// This file is part of HackOn Spool Reader, licensed under the GNU Affero
// General Public License v3.0 or later. It comes with NO WARRANTY, to the extent
// permitted by law. See the LICENSE file or <https://www.gnu.org/licenses/>.

package com.hackonsystems.spoolreader

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class HomeActivity : AppCompatActivity() {
    private lateinit var countText: TextView
    private lateinit var cursor: View

    /** Blinks the amber block cursor like the hackonsystems.com hero (1.1 s, hard steps). */
    private val blink = object : Runnable {
        override fun run() {
            cursor.visibility = if (cursor.visibility == View.VISIBLE) View.INVISIBLE else View.VISIBLE
            cursor.postDelayed(this, 550)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_home)
        supportActionBar?.hide()
        countText = findViewById(R.id.inventoryCount)
        cursor = findViewById(R.id.cursor)
        findViewById<Button>(R.id.scanButton).setOnClickListener {
            startActivity(Intent(this, ScanActivity::class.java))
        }
        findViewById<Button>(R.id.inventoryButton).setOnClickListener {
            startActivity(Intent(this, InventoryActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        val n = InventoryStore.get(this).count()
        val prompt = getString(R.string.prompt)
        countText.text = SpannableStringBuilder(prompt + resources.getQuantityString(R.plurals.inventory_count, n, n)).apply {
            setSpan(ForegroundColorSpan(getColor(R.color.hackon_amber)), 0, prompt.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        cursor.visibility = View.VISIBLE
        if (!animationsOff()) cursor.postDelayed(blink, 550)
    }

    override fun onPause() {
        cursor.removeCallbacks(blink)
        super.onPause()
    }

    /** Respect "Remove animations" in accessibility settings, like prefers-reduced-motion on the site. */
    private fun animationsOff(): Boolean =
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}
