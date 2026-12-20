package com.safesecret.nfcpocket

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.roundToInt

private enum class PassState(val label: Int) {
    NEW(R.string.state_new), ACTIVE(R.string.state_active), REVOKED(R.string.state_revoked)
}

private enum class Page { WALLET, ACTIVATE, MANAGE, READER }

class MainActivity : Activity() {
    private val preferences by lazy { getSharedPreferences("demo_pass", MODE_PRIVATE) }
    private var passState = PassState.NEW
    private var page = Page.WALLET
    private var tapped = false

    private val ink = Color.rgb(22, 48, 45)
    private val muted = Color.rgb(69, 96, 90)
    private val paper = Color.rgb(246, 249, 246)
    private val forest = Color.rgb(17, 58, 54)
    private val mint = Color.rgb(188, 235, 215)
    private val pale = Color.rgb(226, 239, 232)
    private val rust = Color.rgb(132, 54, 43)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val storedState = preferences.getString("state", null)
        passState = PassState.values().firstOrNull { it.name == storedState } ?: PassState.NEW
        page = Page.values().firstOrNull { it.name == savedInstanceState?.getString("page") }
            ?: Page.WALLET
        tapped = savedInstanceState?.getBoolean("tapped") == true
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("page", page.name)
        outState.putBoolean("tapped", tapped)
        super.onSaveInstanceState(outState)
    }

    @Deprecated("Handles Android system back for the demo screens")
    override fun onBackPressed() {
        if (page == Page.WALLET) super.onBackPressed() else open(Page.WALLET)
    }

    private fun open(target: Page) {
        page = target
        tapped = false
        render()
    }

    private fun saveState(state: PassState) {
        passState = state
        preferences.edit().putString("state", state.name).apply()
        open(Page.WALLET)
    }

    private fun render() {
        val body = column().apply {
            setPadding(dp(24), dp(18), dp(24), dp(28))
            when (page) {
                Page.WALLET -> wallet()
                Page.ACTIVATE -> activation()
                Page.MANAGE -> management()
                Page.READER -> reader()
            }
        }
        setContentView(ScrollView(this).apply {
            setBackgroundColor(paper)
            isFillViewport = true
            addView(body)
        })
    }

    private fun LinearLayout.wallet() {
        heading(R.string.wallet_title)
        append(passCard(), 24)
        val description = when (passState) {
            PassState.NEW -> R.string.wallet_intro
            PassState.ACTIVE -> R.string.wallet_active_intro
            PassState.REVOKED -> R.string.wallet_revoked_intro
        }
        append(text(description, 15, muted), 16)
        when (passState) {
            PassState.NEW -> append(action(R.string.add_pass) { open(Page.ACTIVATE) }, 22)
            PassState.ACTIVE -> {
                append(action(R.string.try_tap) { open(Page.READER) }, 22)
                append(action(R.string.manage_pass, secondary = true) { open(Page.MANAGE) }, 10)
            }
            PassState.REVOKED -> {
                append(action(R.string.reissue_pass) { open(Page.ACTIVATE) }, 22)
                append(action(R.string.try_tap, secondary = true) { open(Page.READER) }, 10)
            }
        }
        append(action(R.string.tag_reader_title, secondary = true) {
            startActivity(Intent(this@MainActivity, TagReaderActivity::class.java))
        }, 24)
    }

    private fun LinearLayout.activation() {
        heading(R.string.add_pass, showBack = true)
        append(detailsPanel(), 22)
        append(text(R.string.activate_note, 15, muted), 16)
        append(action(R.string.activate_pass) {
            saveState(PassState.ACTIVE)
            Toast.makeText(this@MainActivity, R.string.activated_message, Toast.LENGTH_SHORT).show()
        }, 22)
    }

    private fun LinearLayout.management() {
        heading(R.string.manage_pass, showBack = true)
        append(detailsPanel(), 22)
        append(action(R.string.stop_pass, secondary = true) {
            AlertDialog.Builder(this@MainActivity)
                .setTitle(R.string.stop_pass)
                .setMessage(R.string.stop_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.stop_pass) { _, _ -> saveState(PassState.REVOKED) }
                .show()
        }, 22)
    }

    private fun LinearLayout.reader() {
        heading(R.string.reader_title, showBack = true)
        append(column().apply {
            background = shape(forest, 24)
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
            addView(passIcon(), LinearLayout.LayoutParams(dp(72), dp(72)))
            append(text(R.string.site_name, 22, Color.WHITE, bold = true).apply {
                gravity = Gravity.CENTER
            }, 8)
        }, 22)

        val accepted = passState == PassState.ACTIVE
        val result = when {
            !tapped -> R.string.reader_idle
            accepted -> R.string.reader_allow
            else -> R.string.reader_deny
        }
        val resultColor = if (tapped && !accepted) rust else ink
        val resultFill = if (tapped && !accepted) Color.rgb(250, 233, 229) else pale
        val resultText = text(result, 18, resultColor, bold = true).apply {
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            background = shape(resultFill, 16)
            setPadding(dp(16), dp(15), dp(16), dp(15))
        }
        append(resultText, 14)
        if (tapped) resultText.post { resultText.announceForAccessibility(getString(result)) }

        if (!tapped || !accepted) {
            val note = if (tapped) R.string.reader_deny_reason else R.string.reader_note
            append(text(note, 15, muted), 12)
        }
        append(action(if (tapped) R.string.tap_again else R.string.try_tap) {
            tapped = true
            render()
        }, 22)
        append(action(R.string.done, secondary = true) { open(Page.WALLET) }, 10)
    }

    private fun LinearLayout.heading(title: Int, showBack: Boolean = false) {
        if (showBack) {
            addView(
                action(R.string.go_back, secondary = true) { open(Page.WALLET) },
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(52))
            )
        }
        append(text(title, 32, ink, bold = true), if (showBack) 14 else 4)
        appendPill(R.string.demo_badge, pale, forest, 8)
    }

    private fun passCard() = column().apply {
        background = shape(forest, 24)
        setPadding(dp(22), dp(18), dp(22), dp(22))
        addView(LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(
                text(R.string.access_label, 14, mint, bold = true),
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            )
            addView(passIcon(), LinearLayout.LayoutParams(dp(52), dp(52)))
        })
        append(text(R.string.wallet_card_title, 25, Color.WHITE, bold = true), 10)
        append(text(R.string.wallet_issuer, 15, mint), 3)
        appendPill(passState.label, mint, forest, 19)
    }

    private fun detailsPanel() = column().apply {
        background = shape(Color.WHITE, 20)
        setPadding(dp(20), dp(18), dp(20), dp(18))
        append(text(R.string.wallet_card_title, 23, ink, bold = true))
        detail(R.string.issuer_label, R.string.wallet_issuer)
        detail(R.string.site_label, R.string.site_name)
        detail(R.string.pass_status_label, passState.label)
    }

    private fun LinearLayout.detail(label: Int, value: Int) {
        append(text(label, 13, muted), 15)
        append(text(value, 17, ink, bold = true), 2)
    }

    private fun LinearLayout.appendPill(label: Int, fill: Int, color: Int, gap: Int) {
        val pill = text(label, 13, color, bold = true).apply {
            background = shape(fill, 20)
            setPadding(dp(10), dp(5), dp(10), dp(5))
        }
        addView(pill, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(gap) })
    }

    private fun passIcon() = ImageView(this).apply {
        setImageResource(R.drawable.ic_pass)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun LinearLayout.append(view: View, gap: Int = 0) {
        addView(view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(gap) })
    }

    private fun text(label: Int, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        setText(label)
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(null, Typeface.BOLD)
        setLineSpacing(dp(2).toFloat(), 1f)
    }

    private fun action(label: Int, secondary: Boolean = false, click: () -> Unit) = Button(this).apply {
        minHeight = dp(52)
        setPadding(dp(16), dp(10), dp(16), dp(10))
        textSize = 16f
        isAllCaps = false
        stateListAnimator = null
        setText(label)
        setTextColor(if (secondary) forest else Color.WHITE)
        val fill = if (secondary) pale else forest
        background = RippleDrawable(ColorStateList.valueOf(0x33000000), shape(fill, 15), null)
        setOnClickListener { click() }
    }

    private fun shape(fill: Int, radius: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
}
