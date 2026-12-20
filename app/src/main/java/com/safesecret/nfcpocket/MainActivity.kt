package com.safesecret.nfcpocket

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

private enum class Page { WALLET, CATALOG, REVIEW, DETAIL, READER, LICENSES }
private enum class Confirmation { DISABLE, DELETE }
private enum class ButtonStyle { PRIMARY, QUIET, DANGER }

private data class Notice(
    val message: String,
    val expiresAt: Long,
    val removed: WalletPass? = null,
    val position: Int = 0,
)

class MainActivity : Activity() {
    private val store by lazy { WalletStore(getSharedPreferences("demo_pass", MODE_PRIVATE)) }
    private var page = Page.WALLET
    private var selection: PassType? = null
    private var tapped = false
    private var walletScroll = 0
    private var notice: Notice? = null
    private var confirmation: Confirmation? = null
    private var confirmationDialog: Dialog? = null
    private lateinit var scroll: ScrollView

    private val ink = 0xFF23223A.toInt()
    private val muted = 0xFF5F6074.toInt()
    private val paper = 0xFFF6F5FA.toInt()
    private val line = 0xFFE3E0ED.toInt()
    private val brand = 0xFF4D3BC0.toInt()
    private val quiet = 0xFFECE8FC.toInt()
    private val danger = 0xFFA52E42.toInt()
    private val dangerTint = 0xFFFBE9ED.toInt()
    private val success = 0xFF1D634F.toInt()
    private val successTint = 0xFFDDF4E9.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) restore(savedInstanceState)
        render()
        confirmation?.let(::confirm)
    }

    private fun restore(state: Bundle) {
        page = state.getString("page")?.let(Page::valueOf) ?: Page.WALLET
        selection = PassType.fromId(state.getString("selection"))
        tapped = state.getBoolean("tapped")
        walletScroll = state.getInt("walletScroll")
        confirmation = state.getString("confirmation")?.let(Confirmation::valueOf)
        val expiresAt = state.getLong("noticeExpires")
        val message = state.getString("noticeMessage")
        if (message != null && expiresAt > SystemClock.elapsedRealtime()) {
            val removed = PassType.fromId(state.getString("removed"))?.let {
                WalletPass(it, state.getBoolean("removedActive"))
            }
            notice = Notice(message, expiresAt, removed, state.getInt("removedPosition"))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("page", page.name)
        outState.putString("selection", selection?.id)
        outState.putBoolean("tapped", tapped)
        outState.putInt("walletScroll", if (page == Page.WALLET) scroll.scrollY else walletScroll)
        outState.putString("confirmation", confirmation?.name)
        notice?.let {
            outState.putString("noticeMessage", it.message)
            outState.putLong("noticeExpires", it.expiresAt)
            outState.putString("removed", it.removed?.type?.id)
            outState.putBoolean("removedActive", it.removed?.active == true)
            outState.putInt("removedPosition", it.position)
        }
    }

    override fun onDestroy() {
        confirmationDialog?.dismiss()
        super.onDestroy()
    }

    @Deprecated("Handles Android system back on the wallet screens")
    override fun onBackPressed() {
        when (page) {
            Page.WALLET -> super.onBackPressed()
            Page.CATALOG, Page.DETAIL, Page.LICENSES -> open(Page.WALLET)
            Page.REVIEW -> open(Page.CATALOG)
            Page.READER -> open(Page.DETAIL, selection)
        }
    }

    private fun open(target: Page, type: PassType? = null, resetWalletScroll: Boolean = false) {
        if (page == Page.WALLET && ::scroll.isInitialized) walletScroll = scroll.scrollY
        if (resetWalletScroll) walletScroll = 0
        page = target
        selection = type
        tapped = false
        render()
    }

    private fun selectedPass() = store.cards.firstOrNull { it.type == selection }

    private fun render() {
        val pass = selectedPass()
        val missingPass = when (page) {
            Page.DETAIL, Page.READER -> pass == null
            Page.REVIEW -> selection == null
            else -> false
        }
        if (missingPass) {
            page = Page.WALLET
            selection = null
            confirmation = null
        }

        val shell = column().apply { setBackgroundColor(paper) }
        val body = column().apply {
            setPadding(dp(22), dp(10), dp(22), dp(28))
            when (page) {
                Page.WALLET -> wallet()
                Page.CATALOG -> catalog()
                Page.REVIEW -> review(checkNotNull(selection))
                Page.DETAIL -> details(checkNotNull(pass))
                Page.READER -> reader(checkNotNull(pass))
                Page.LICENSES -> licenses()
            }
        }
        scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = page == Page.LICENSES
            addView(body)
        }
        shell.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        if (page == Page.REVIEW) {
            val type = checkNotNull(selection)
            shell.append(column().apply {
                setPadding(dp(22), dp(8), dp(22), dp(14))
                append(button(R.string.confirm_add) {
                    store.add(type)
                    showNotice(getString(R.string.added_to_wallet, getString(type.nameRes)))
                    open(Page.WALLET, resetWalletScroll = true)
                })
            })
        }
        if (page == Page.WALLET) attachNotice(shell)
        setContentView(shell)
        if (page == Page.WALLET && walletScroll != 0) {
            scroll.post { scroll.scrollTo(0, walletScroll) }
        }
    }

    private fun LinearLayout.wallet() {
        val cards = store.cards
        append(row().apply {
            gravity = Gravity.CENTER_VERTICAL
            weight(column().apply {
                append(heading(R.string.wallet_title, 33))
                if (cards.isNotEmpty()) {
                    append(text(resources.getQuantityString(R.plurals.wallet_count, cards.size, cards.size),
                        13, muted), 3)
                }
            })
            if (cards.isNotEmpty()) {
                addView(button(R.string.add_pass_compact, ButtonStyle.QUIET) { open(Page.CATALOG) })
            }
        }, 12)
        val featured = cards.firstOrNull { it.active } ?: cards.firstOrNull()
        if (featured == null) {
            append(panel().apply {
                setPadding(dp(22), dp(30), dp(22), dp(24))
                gravity = Gravity.CENTER_HORIZONTAL
                addView(cardIcon(brand, quiet, 62), LinearLayout.LayoutParams(dp(62), dp(62)))
                append(heading(R.string.empty_wallet, 23).apply { gravity = Gravity.CENTER }, 16)
                append(text(getString(R.string.empty_wallet_hint), 14, muted).apply {
                    gravity = Gravity.CENTER
                }, 8)
                append(button(R.string.add_pass) { open(Page.CATALOG) }, 22)
            }, 24)
        } else {
            append(passCard(featured.type, featured.active) {
                open(Page.DETAIL, featured.type)
            }, 22)
            val otherCards = cards.filterNot { it.type == featured.type }
            if (otherCards.isNotEmpty()) {
                append(heading(R.string.other_passes, 17), 23)
                for (card in otherCards) {
                    append(cardRow(card.type, card.active) { open(Page.DETAIL, card.type) }, 9)
                }
            }
        }
        append(panel().apply {
            append(setting(R.string.tag_reader_title) {
                startActivity(Intent(this@MainActivity, TagReaderActivity::class.java))
            })
            append(View(context).apply { setBackgroundColor(line) }, height = 1)
            append(setting(R.string.third_party_licenses) { open(Page.LICENSES) })
        }, 18)
    }

    private fun LinearLayout.licenses() {
        header(R.string.third_party_licenses) { open(Page.WALLET) }
        append(panel().apply {
            setPadding(dp(16), dp(14), dp(16), dp(16))
            licenseText("attributions.txt")
            append(heading(R.string.apache_license_title, 18), 20)
            licenseText("apache-2.0.txt", 8)
            append(heading(R.string.boost_license_title, 18), 20)
            licenseText("boost-1.0.txt", 8)
        }, 15)
    }

    private fun LinearLayout.licenseText(filename: String, gap: Int = 0) {
        val contents = assets.open("licenses/$filename").bufferedReader().use { it.readText() }
        append(text(contents.trim(), 14, ink).apply { setTextIsSelectable(true) }, gap)
    }

    private fun LinearLayout.catalog() {
        header(R.string.add_pass) { open(Page.WALLET) }
        append(text(getString(R.string.catalog_hint), 15, muted), 7)
        for (type in PassType.values()) {
            val added = store.cards.any { it.type == type }
            append(cardRow(type, added = added, action = if (added) null else {
                { open(Page.REVIEW, type) }
            }), 10)
        }
    }

    private fun LinearLayout.review(type: PassType) {
        header(R.string.review_pass) { open(Page.CATALOG) }
        append(passCard(type), 15)
        append(cardFacts(type), 15)
        append(text(getString(R.string.review_hint), 14, muted), 12)
    }

    private fun LinearLayout.details(pass: WalletPass) {
        header(R.string.pass_detail) { open(Page.WALLET) }
        append(passCard(pass.type, pass.active), 15)
        append(cardFacts(pass.type), 15)
        if (!pass.active) {
            append(button(R.string.reissue_pass) {
                store.setActive(pass.type, true)
                render()
            }, 16)
        }
        append(button(R.string.try_tap, if (pass.active) ButtonStyle.PRIMARY else ButtonStyle.QUIET) {
            open(Page.READER, pass.type)
        }, if (pass.active) 16 else 8)
        append(panel().apply {
            setPadding(0, dp(2), 0, dp(2))
            if (pass.active) append(setting(R.string.stop_pass) { confirm(Confirmation.DISABLE) })
            append(setting(R.string.delete_pass, destructive = true) { confirm(Confirmation.DELETE) })
        }, 18)
    }

    private fun LinearLayout.reader(pass: WalletPass) {
        header(R.string.reader_title) { open(Page.DETAIL, pass.type) }
        append(passCard(pass.type, pass.active), 15)
        val result = when {
            !tapped -> R.string.reader_idle
            pass.active -> R.string.reader_allow
            else -> R.string.reader_deny
        }
        val explanation = when {
            !tapped -> R.string.reader_note
            !pass.active -> R.string.reader_deny_reason
            else -> null
        }
        val fill = when {
            !tapped -> quiet
            pass.active -> successTint
            else -> dangerTint
        }
        val color = when {
            !tapped -> brand
            pass.active -> success
            else -> danger
        }
        append(column().apply {
            background = shape(fill, 16)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            append(text(getString(pass.type.placeRes), 13, color))
            append(text(getString(result), 18, color, bold = true).apply {
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                if (tapped) post { announceForAccessibility(getString(result)) }
            }, 3)
            explanation?.let { append(text(getString(it), 14, color), 4) }
        }, 16)
        append(button(if (tapped) R.string.tap_again else R.string.try_tap) {
            tapped = true
            render()
        }, 16)
        append(button(R.string.done, ButtonStyle.QUIET) { open(Page.DETAIL, pass.type) }, 8)
    }

    private fun confirm(action: Confirmation) {
        val pass = selectedPass() ?: return
        val deleting = action == Confirmation.DELETE
        val label = if (deleting) R.string.delete_pass else R.string.stop_pass
        confirmation = action

        val dialog = Dialog(this)
        val sheet = column().apply {
            background = shape(Color.WHITE, 26)
            setPadding(dp(22), dp(20), dp(22), dp(20))
            append(heading(label, 23))
            append(text(getString(
                if (deleting) R.string.delete_description else R.string.disable_description,
                getString(pass.type.nameRes),
            ), 15, muted), 8)
            append(button(if (deleting) R.string.confirm_delete else R.string.stop_pass,
                ButtonStyle.DANGER) {
                dialog.dismiss()
                if (deleting) {
                    val position = store.cards.indexOf(pass)
                    store.remove(pass.type)
                    showNotice(getString(R.string.removed_from_wallet, getString(pass.type.nameRes)),
                        pass, position)
                    open(Page.WALLET)
                } else {
                    store.setActive(pass.type, false)
                    render()
                }
            }, 20)
            append(button(R.string.cancel, ButtonStyle.QUIET) { dialog.dismiss() }, 8)
        }
        dialog.setContentView(ScrollView(this).apply { addView(sheet) })
        dialog.setOnDismissListener {
            confirmation = null
            confirmationDialog = null
        }
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(minOf(resources.displayMetrics.widthPixels - dp(24), dp(460)),
                ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            setDimAmount(0.45f)
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            attributes = attributes.apply { y = dp(12) }
        }
        confirmationDialog = dialog
    }

    private fun showNotice(message: String, removed: WalletPass? = null, position: Int = 0) {
        val duration = if (removed == null) 3200 else 7500
        val accessibleDuration = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val manager = getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
            manager.getRecommendedTimeoutMillis(duration, AccessibilityManager.FLAG_CONTENT_TEXT or
                if (removed == null) 0 else AccessibilityManager.FLAG_CONTENT_CONTROLS)
        } else duration
        notice = Notice(message, SystemClock.elapsedRealtime() + accessibleDuration, removed, position)
    }

    private fun attachNotice(shell: LinearLayout) {
        val current = notice ?: return
        val remaining = current.expiresAt - SystemClock.elapsedRealtime()
        if (remaining <= 0) {
            notice = null
            return
        }
        val bar = row().apply {
            gravity = Gravity.CENTER_VERTICAL
            background = shape(ink, 15)
            setPadding(dp(14), dp(4), dp(8), dp(4))
            minimumHeight = dp(52)
            weight(text(current.message, 14, Color.WHITE).apply {
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            })
            current.removed?.let { pass ->
                addView(button(R.string.undo, ButtonStyle.QUIET) {
                    store.restore(pass, current.position)
                    notice = null
                    open(Page.WALLET)
                })
            }
        }
        shell.addView(bar, LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(16), dp(4), dp(16), dp(10))
        })
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()) {
            bar.alpha = 0f
            bar.translationY = dp(8).toFloat()
            bar.animate().alpha(1f).translationY(0f).setDuration(170).start()
        }
        bar.postDelayed({
            if (notice === current) notice = null
            shell.removeView(bar)
        }, remaining)
    }

    private fun LinearLayout.header(label: Int, back: () -> Unit) {
        addView(button(R.string.go_back, ButtonStyle.QUIET, back),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        append(heading(label, 28), 10)
    }

    private fun passCard(type: PassType, active: Boolean? = null,
                         onClick: (() -> Unit)? = null) = WalletArtwork(this).apply {
        val fill = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(type.color, type.highlight)).apply { cornerRadius = dp(23).toFloat() }
        background = fill
        clipToOutline = true
        setPadding(dp(18), dp(15), dp(18), dp(16))
        append(row().apply {
            weight(column().apply {
                append(text(getString(type.issuerRes), 13, type.tint))
                append(text(getString(type.nameRes), 24, Color.WHITE, bold = true), 5)
            })
            addView(cardIcon(type.color, type.tint, 44), LinearLayout.LayoutParams(dp(44), dp(44)))
        })
        if (active != null) {
            append(row().apply {
                addView(status(active))
                if (onClick != null) {
                    addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
                    addView(text(getString(R.string.view_pass), 13, Color.WHITE, bold = true))
                    addView(chevron(Color.WHITE))
                }
            }, 18)
        }
        if (onClick != null) {
            foreground = RippleDrawable(ColorStateList.valueOf(0x28FFFFFF), null, shape(Color.WHITE, 23))
            isFocusable = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isScreenReaderFocusable = true
            setOnClickListener { onClick() }
        }
    }

    private fun cardRow(type: PassType, active: Boolean? = null, added: Boolean = false,
                        action: (() -> Unit)? = null) = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        background = shape(Color.WHITE, 17, line)
        setPadding(dp(12), dp(11), dp(10), dp(11))
        minimumHeight = dp(68)
        addView(cardIcon(type.color, type.tint, 40), LinearLayout.LayoutParams(dp(40), dp(40)))
        weight(column().apply {
            setPadding(dp(11), 0, dp(6), 0)
            append(text(getString(type.nameRes), 16, ink, bold = true))
            append(text(getString(type.issuerRes), 13, muted), 2)
        })
        if (active != null) addView(status(active))
        if (added) addView(text(getString(R.string.already_added), 12, muted))
        action?.let {
            addView(chevron(muted))
            clickSurface(Color.WHITE, 17, line, it)
        }
    }

    private fun cardFacts(type: PassType): LinearLayout = panel().apply {
        fact(R.string.issuer_label, type.issuerRes)
        append(View(context).apply { setBackgroundColor(line) }, height = 1)
        fact(R.string.site_label, type.placeRes)
    }

    private fun LinearLayout.fact(label: Int, value: Int) {
        append(row().apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(11), dp(14), dp(11))
            weight(text(getString(label), 14, muted).apply { setPadding(0, 0, dp(8), 0) })
            addView(text(getString(value), 14, ink, bold = true))
        })
    }

    private fun setting(label: Int, destructive: Boolean = false, action: () -> Unit) = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(50)
        setPadding(dp(14), dp(7), dp(10), dp(7))
        val color = if (destructive) danger else ink
        weight(text(getString(label), 15, color, bold = destructive))
        addView(chevron(color))
        clickSurface(Color.WHITE, 14, action = action)
    }

    private fun status(active: Boolean) = text(getString(
        if (active) R.string.state_active else R.string.state_revoked), 12,
        if (active) success else danger, bold = true).apply {
        setPadding(dp(8), dp(3), dp(8), dp(3))
        background = shape(if (active) successTint else dangerTint, 12)
    }

    private fun cardIcon(color: Int, tint: Int, size: Int) = ImageView(this).apply {
        setImageResource(R.drawable.ic_wallet_card)
        setColorFilter(color)
        background = shape(tint, 13)
        val padding = dp(size / 4)
        setPadding(padding, padding, padding, padding)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun chevron(color: Int) = text("›", 21, color).apply {
        gravity = Gravity.CENTER
        minWidth = dp(17)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun heading(label: Int, size: Int) = text(getString(label), size, ink, bold = true).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isAccessibilityHeading = true
    }

    private fun panel() = column().apply { background = shape(Color.WHITE, 17, line) }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }

    private fun LinearLayout.weight(view: View) = addView(view, LinearLayout.LayoutParams(0, -2, 1f))

    private fun LinearLayout.append(view: View, gap: Int = 0, height: Int = -2) {
        addView(view, LinearLayout.LayoutParams(-1, if (height < 0) height else dp(height)).apply {
            topMargin = dp(gap)
        })
    }

    private fun text(label: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = label
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
        setLineSpacing(dp(2).toFloat(), 1f)
    }

    private fun button(label: Int, style: ButtonStyle = ButtonStyle.PRIMARY,
                       action: () -> Unit) = Button(this).apply {
        minHeight = dp(48)
        minimumWidth = 0
        setPadding(dp(15), dp(8), dp(15), dp(8))
        textSize = 15f
        isAllCaps = false
        stateListAnimator = null
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setText(label)
        setTextColor(if (style == ButtonStyle.QUIET) brand else Color.WHITE)
        val fill = when (style) {
            ButtonStyle.PRIMARY -> brand
            ButtonStyle.QUIET -> quiet
            ButtonStyle.DANGER -> danger
        }
        clickSurface(fill, 14, action = action)
    }

    private fun View.clickSurface(fill: Int, radius: Int, stroke: Int? = null, action: () -> Unit) {
        background = RippleDrawable(ColorStateList.valueOf(0x244D3BC0),
            shape(fill, radius, stroke), shape(Color.WHITE, radius))
        isFocusable = true
        setOnClickListener { action() }
    }

    private fun shape(fill: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        stroke?.let { setStroke(dp(1), it) }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
}
