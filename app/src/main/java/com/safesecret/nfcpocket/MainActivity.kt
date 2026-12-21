package com.safesecret.nfcpocket

import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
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
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.roundToInt

private enum class Page { WALLET, CATALOG, ENROLL, REVIEW, DETAIL, READER, LICENSES }
private enum class EnrollmentStage(val delay: Long = 0) {
    TAP, READING(2300), READ_ERROR, CHECKING(2600), ISSUING(2500), TIMEOUT, REJECTED, ISSUED
}
private enum class DemoOutcome(val label: Int) {
    SUCCESS(R.string.demo_success), UNREADABLE(R.string.demo_unreadable),
    TIMEOUT(R.string.demo_timeout), REJECTED(R.string.demo_rejected)
}
private enum class Confirmation { DISABLE, DELETE }
private enum class ButtonStyle { PRIMARY, QUIET, DANGER, OUTLINE }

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
    private var enrollmentStage = EnrollmentStage.TAP
    private var demoOutcome = DemoOutcome.SUCCESS
    private var enrollmentDeadline = 0L
    private val enrollmentHandler = Handler(Looper.getMainLooper())
    private val finishEnrollmentStage = Runnable { advanceEnrollment() }

    private val ink get() = getColor(R.color.wallet_ink)
    private val muted get() = getColor(R.color.wallet_muted)
    private val paper get() = getColor(R.color.wallet_paper)
    private val brand get() = getColor(R.color.wallet_brand)
    private val surface get() = getColor(R.color.wallet_surface)
    private val quiet get() = getColor(R.color.wallet_quiet)
    private val line = 0xFFE4E3DA.toInt()
    private val danger = 0xFF922E38.toInt()
    private val dangerTint = 0xFFF7E9E8.toInt()
    private val success = 0xFF28513D.toInt()
    private val successTint = 0xFFE2EDDE.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) restore(savedInstanceState)
        render()
        scheduleEnrollmentStage()
        confirmation?.let(::confirm)
    }

    private fun restore(state: Bundle) {
        page = state.getString("page")?.let(Page::valueOf) ?: Page.WALLET
        selection = PassType.fromId(state.getString("selection"))
        tapped = state.getBoolean("tapped")
        walletScroll = state.getInt("walletScroll")
        enrollmentStage = state.getString("enrollmentStage")?.let(EnrollmentStage::valueOf)
            ?: EnrollmentStage.TAP
        demoOutcome = state.getString("demoOutcome")?.let(DemoOutcome::valueOf) ?: DemoOutcome.SUCCESS
        enrollmentDeadline = state.getLong("enrollmentDeadline")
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
        outState.putString("enrollmentStage", enrollmentStage.name)
        outState.putString("demoOutcome", demoOutcome.name)
        outState.putLong("enrollmentDeadline", enrollmentDeadline)
        notice?.let {
            outState.putString("noticeMessage", it.message)
            outState.putLong("noticeExpires", it.expiresAt)
            outState.putString("removed", it.removed?.type?.id)
            outState.putBoolean("removedActive", it.removed?.active == true)
            outState.putInt("removedPosition", it.position)
        }
    }

    override fun onDestroy() {
        enrollmentHandler.removeCallbacks(finishEnrollmentStage)
        confirmationDialog?.dismiss()
        super.onDestroy()
    }

    @Deprecated("Handles Android system back on the wallet screens")
    override fun onBackPressed() {
        when (page) {
            Page.WALLET -> super.onBackPressed()
            Page.CATALOG, Page.DETAIL, Page.LICENSES -> open(Page.WALLET)
            Page.ENROLL -> leaveEnrollment()
            Page.REVIEW -> openEnrollment(checkNotNull(selection))
            Page.READER -> open(Page.DETAIL, selection)
        }
    }

    private fun open(target: Page, type: PassType? = null, resetWalletScroll: Boolean = false) {
        enrollmentHandler.removeCallbacks(finishEnrollmentStage)
        if (page == Page.WALLET && ::scroll.isInitialized) walletScroll = scroll.scrollY
        if (resetWalletScroll) walletScroll = 0
        page = target
        selection = type
        tapped = false
        render()
        if (target != Page.WALLET && animationsEnabled()) {
            scroll.getChildAt(0).apply {
                alpha = 0.9f
                translationY = dp(5).toFloat()
                animate().alpha(1f).translationY(0f).setDuration(190).start()
            }
        }
    }

    private fun selectedPass() = store.cards.firstOrNull { it.type == selection }

    private fun openEnrollment(type: PassType, startingAt: EnrollmentStage = EnrollmentStage.TAP) {
        enrollmentStage = startingAt
        enrollmentDeadline = SystemClock.elapsedRealtime() + startingAt.delay
        open(Page.ENROLL, type)
        scheduleEnrollmentStage()
    }

    private fun showEnrollmentStage(stage: EnrollmentStage) {
        enrollmentStage = stage
        enrollmentDeadline = SystemClock.elapsedRealtime() + stage.delay
        render()
        scheduleEnrollmentStage()
    }

    private fun scheduleEnrollmentStage() {
        enrollmentHandler.removeCallbacks(finishEnrollmentStage)
        if (page == Page.ENROLL && enrollmentStage.delay > 0) {
            enrollmentHandler.postDelayed(finishEnrollmentStage,
                (enrollmentDeadline - SystemClock.elapsedRealtime()).coerceAtLeast(0))
        }
    }

    private fun advanceEnrollment() {
        if (page != Page.ENROLL) return
        val type = selection ?: return
        when (enrollmentStage) {
            EnrollmentStage.READING -> {
                if (demoOutcome == DemoOutcome.UNREADABLE) {
                    demoOutcome = DemoOutcome.SUCCESS
                    showEnrollmentStage(EnrollmentStage.READ_ERROR)
                } else {
                    open(Page.REVIEW, type)
                }
            }
            EnrollmentStage.CHECKING -> {
                val next = when (demoOutcome) {
                    DemoOutcome.TIMEOUT -> EnrollmentStage.TIMEOUT
                    DemoOutcome.REJECTED -> EnrollmentStage.REJECTED
                    else -> EnrollmentStage.ISSUING
                }
                demoOutcome = DemoOutcome.SUCCESS
                showEnrollmentStage(next)
            }
            EnrollmentStage.ISSUING -> {
                store.add(type)
                showEnrollmentStage(EnrollmentStage.ISSUED)
            }
            else -> Unit
        }
    }

    private fun leaveEnrollment() {
        demoOutcome = DemoOutcome.SUCCESS
        if (enrollmentStage == EnrollmentStage.ISSUED) {
            open(Page.WALLET, resetWalletScroll = true)
        } else {
            open(Page.CATALOG)
        }
    }

    private fun render() {
        val pass = selectedPass()
        val missingPass = when (page) {
            Page.DETAIL, Page.READER -> pass == null
            Page.REVIEW, Page.ENROLL -> selection == null
            else -> false
        }
        if (missingPass) {
            page = Page.WALLET
            selection = null
            confirmation = null
        }

        val shell = column().apply { setBackgroundColor(paper) }
        val body = column().apply {
            setPadding(dp(22), dp(16), dp(22), dp(28))
            when (page) {
                Page.WALLET -> wallet()
                Page.CATALOG -> catalog()
                Page.ENROLL -> enrollment(checkNotNull(selection))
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
        when {
            page == Page.REVIEW -> shell.primaryFooter(R.string.confirm_add) {
                openEnrollment(checkNotNull(selection), EnrollmentStage.CHECKING)
            }
            page == Page.ENROLL && enrollmentStage == EnrollmentStage.TAP ->
                shell.primaryFooter(R.string.simulate_card_tap) {
                    showEnrollmentStage(EnrollmentStage.READING)
                }
            page == Page.ENROLL && enrollmentStage == EnrollmentStage.ISSUED ->
                shell.primaryFooter(R.string.back_to_wallet) { leaveEnrollment() }
        }
        if (page == Page.WALLET) attachNotice(shell)
        setContentView(shell)
        if (page == Page.WALLET && walletScroll != 0) {
            scroll.post { scroll.scrollTo(0, walletScroll) }
        }
    }

    private fun LinearLayout.primaryFooter(label: Int, action: () -> Unit) {
        divider()
        append(column().apply {
            setBackgroundColor(surface)
            setPadding(dp(22), dp(12), dp(22), dp(16))
            append(button(label, action = action))
        })
    }

    private fun LinearLayout.wallet() {
        val cards = store.cards
        append(row().apply {
            gravity = Gravity.CENTER_VERTICAL
            weight(column().apply {
                append(heading(R.string.wallet_title, 36))
                if (cards.isNotEmpty()) {
                    append(text(resources.getQuantityString(R.plurals.wallet_count, cards.size, cards.size),
                        14, muted), 4)
                }
            })
            if (cards.isNotEmpty()) {
                addView(button(R.string.add_pass_compact) { open(Page.CATALOG) })
            }
        }, 6)
        val featured = cards.firstOrNull { it.active } ?: cards.firstOrNull()
        if (featured == null) {
            append(panel().apply {
                setPadding(dp(22), dp(30), dp(22), dp(22))
                gravity = Gravity.CENTER_HORIZONTAL
                addView(emptyCardArtwork(), LinearLayout.LayoutParams(dp(122), dp(91)))
                append(heading(R.string.empty_wallet, 23).apply { gravity = Gravity.CENTER }, 16)
                append(text(getString(R.string.empty_wallet_hint), 14, muted).apply {
                    gravity = Gravity.CENTER
                }, 8)
                append(button(R.string.add_pass) { open(Page.CATALOG) }, 22)
            }, 24)
        } else {
            append(passCard(featured.type, featured.active) {
                open(Page.DETAIL, featured.type)
            }, 24)
            val otherCards = cards.filterNot { it.type == featured.type }
            if (otherCards.isNotEmpty()) {
                append(heading(R.string.other_passes, 19), 27)
                append(panel().apply {
                    otherCards.forEachIndexed { index, card ->
                        if (index > 0) divider(inset = 70)
                        append(cardRow(card.type, card.active) { open(Page.DETAIL, card.type) })
                    }
                }, 10)
            }
        }
        append(panel().apply {
            append(setting(R.string.tag_reader_title) {
                startActivity(Intent(this@MainActivity, TagReaderActivity::class.java))
            })
            divider(inset = 16)
            append(setting(R.string.third_party_licenses) { open(Page.LICENSES) })
        }, 24)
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
        append(text(getString(R.string.catalog_hint), 15, muted), 12)
        append(panel().apply {
            PassType.values().forEachIndexed { index, type ->
                if (index > 0) divider(inset = 70)
                val added = store.cards.any { it.type == type }
                append(cardRow(type, added = added, action = if (added) null else {
                    { openEnrollment(type) }
                }))
            }
        }, 20)
    }

    private fun LinearLayout.review(type: PassType) {
        header(R.string.review_pass) { openEnrollment(type) }
        enrollmentSteps(1)
        append(passCard(type), 22)
        append(cardFacts(type), 18)
        append(text(getString(R.string.review_hint), 14, muted), 14)
    }

    private fun LinearLayout.enrollment(type: PassType) {
        header(R.string.enrollment_title) { leaveEnrollment() }
        val stage = enrollmentStage
        val progress = when (stage) {
            EnrollmentStage.TAP, EnrollmentStage.READING, EnrollmentStage.READ_ERROR -> 0
            EnrollmentStage.CHECKING, EnrollmentStage.TIMEOUT, EnrollmentStage.REJECTED -> 1
            EnrollmentStage.ISSUING, EnrollmentStage.ISSUED -> 2
        }
        enrollmentSteps(progress, finished = stage == EnrollmentStage.ISSUED)
        if (stage == EnrollmentStage.ISSUED) {
            append(passCard(type, active = true), 20)
        } else {
            append(panel().apply { append(cardRow(type)) }, 20)
        }
        append(panel().apply {
            setPadding(dp(19), dp(19), dp(19), dp(19))
            if (stage == EnrollmentStage.ISSUED) background = shape(successTint, 20)
            if (stage == EnrollmentStage.TAP) {
                addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_enrollment_tap)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LinearLayout.LayoutParams(dp(148), dp(98)).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = dp(12)
                })
            }
            val (title, description) = when (stage) {
                EnrollmentStage.TAP -> R.string.tap_card_title to R.string.tap_card_hint
                EnrollmentStage.READING -> R.string.read_card_title to R.string.read_card_hint
                EnrollmentStage.READ_ERROR -> R.string.read_error_title to R.string.read_error_hint
                EnrollmentStage.CHECKING -> R.string.check_issuer_title to R.string.check_issuer_hint
                EnrollmentStage.ISSUING -> R.string.issue_pass_title to R.string.issue_pass_hint
                EnrollmentStage.TIMEOUT -> R.string.issuer_timeout_title to R.string.issuer_timeout_hint
                EnrollmentStage.REJECTED -> R.string.issuer_rejected_title to R.string.issuer_rejected_hint
                EnrollmentStage.ISSUED -> R.string.issued_title to R.string.issued_hint
            }
            append(heading(title, 22).apply {
                if (stage == EnrollmentStage.ISSUED) {
                    setTextColor(success)
                    text = getString(R.string.enrollment_step_complete, getString(title))
                }
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            })
            append(text(getString(description), 15, muted), 7)
            if (stage.delay > 0) {
                append(ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
                    isIndeterminate = true
                    indeterminateTintList = ColorStateList.valueOf(brand)
                }, 15, height = 5)
            }
        }, 14)
        when (stage) {
            EnrollmentStage.TAP -> {
                append(text(getString(R.string.enrollment_demo_notice), 13, muted), 14)
                if (BuildConfig.DEBUG && intent.getBooleanExtra("show_enrollment_debug", false)) {
                    append(button(R.string.demo_outcome, ButtonStyle.OUTLINE) {
                        chooseDemoOutcome()
                    }.apply { text = getString(R.string.demo_outcome, getString(demoOutcome.label)) }, 8)
                }
            }
            EnrollmentStage.READ_ERROR -> append(button(R.string.retry_card_tap) {
                showEnrollmentStage(EnrollmentStage.TAP)
            }, 18)
            EnrollmentStage.TIMEOUT -> append(button(R.string.retry_issuance) {
                showEnrollmentStage(EnrollmentStage.CHECKING)
            }, 18)
            EnrollmentStage.REJECTED -> append(button(R.string.choose_another_card) {
                leaveEnrollment()
            }, 18)
            EnrollmentStage.ISSUED -> Unit
            else -> append(button(R.string.cancel, ButtonStyle.OUTLINE) { leaveEnrollment() }, 18)
        }
    }

    private fun LinearLayout.enrollmentSteps(current: Int, finished: Boolean = false) {
        append(row().apply {
            val labels = listOf(R.string.step_tap_card, R.string.step_verify, R.string.step_issue)
            labels.forEachIndexed { index, label ->
                val completed = finished || index < current
                val highlighted = !finished && index == current
                val caption = if (completed) getString(R.string.enrollment_step_complete, getString(label))
                    else getString(label)
                val color = when {
                    highlighted -> Color.WHITE
                    completed -> success
                    else -> muted
                }
                val fill = when {
                    highlighted -> brand
                    completed -> successTint
                    else -> quiet
                }
                val item = text(caption, 13, color, bold = highlighted || completed).apply {
                    gravity = Gravity.CENTER
                    isSelected = highlighted
                    setPadding(dp(5), dp(8), dp(5), dp(8))
                    background = shape(fill, 13)
                }
                addView(item, LinearLayout.LayoutParams(0, -2, 1f).apply {
                    if (index > 0) marginStart = dp(7)
                })
            }
        }, 21)
    }

    private fun chooseDemoOutcome() {
        val outcomes = DemoOutcome.values()
        AlertDialog.Builder(this)
            .setTitle(R.string.demo_outcome_title)
            .setSingleChoiceItems(outcomes.map { getString(it.label) }.toTypedArray(), demoOutcome.ordinal) {
                    dialog, index ->
                demoOutcome = outcomes[index]
                dialog.dismiss()
                render()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun LinearLayout.details(pass: WalletPass) {
        header(R.string.pass_detail) { open(Page.WALLET) }
        append(passCard(pass.type, pass.active), 22)
        append(cardFacts(pass.type), 18)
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
            if (pass.active) {
                append(setting(R.string.stop_pass) { confirm(Confirmation.DISABLE) })
                divider(inset = 16)
            }
            append(setting(R.string.delete_pass, destructive = true) { confirm(Confirmation.DELETE) })
        }, 18)
    }

    private fun LinearLayout.reader(pass: WalletPass) {
        header(R.string.reader_title) { open(Page.DETAIL, pass.type) }
        append(passCard(pass.type, pass.active), 22)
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
            background = shape(fill, 20)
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
        append(button(R.string.done, ButtonStyle.OUTLINE) { open(Page.DETAIL, pass.type) }, 8)
    }

    private fun confirm(action: Confirmation) {
        val pass = selectedPass() ?: return
        val deleting = action == Confirmation.DELETE
        val label = if (deleting) R.string.delete_title else R.string.stop_pass
        confirmation = action

        val dialog = Dialog(this)
        val sheet = column().apply {
            background = shape(surface, 28)
            setPadding(dp(22), dp(20), dp(22), dp(20))
            append(heading(label, 25))
            val description = if (deleting) getString(R.string.delete_description)
                else getString(R.string.disable_description, getString(pass.type.nameRes))
            append(text(description, 15, muted), 7)
            if (deleting) {
                append(cardRow(pass.type).apply { background = shape(paper, 16) }, 15)
            }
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
            append(button(R.string.cancel, ButtonStyle.OUTLINE) { dialog.dismiss() }, 8)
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
            setDimAmount(0.43f)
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
            background = shape(ink, 19)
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
        if (animationsEnabled()) {
            bar.alpha = 0f
            bar.translationY = dp(8).toFloat()
            bar.animate().alpha(1f).translationY(0f).setDuration(170).start()
        }
        bar.postDelayed({
            if (notice === current) notice = null
            shell.removeView(bar)
        }, remaining)
    }

    private fun animationsEnabled() =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()

    private fun LinearLayout.header(label: Int, back: () -> Unit) {
        append(row().apply {
            val backIcon = ImageView(context).apply {
                setImageResource(R.drawable.ic_wallet_back)
                setColorFilter(ink)
                setPadding(dp(12), dp(12), dp(12), dp(12))
                contentDescription = getString(R.string.go_back)
                clickSurface(surface, 24, line, back)
            }
            addView(backIcon, LinearLayout.LayoutParams(dp(48), dp(48)))
            weight(heading(label, 28).apply { setPadding(dp(13), 0, 0, 0) })
        }, 2)
    }

    private fun passCard(type: PassType, active: Boolean? = null,
                         onClick: (() -> Unit)? = null) = WalletArtwork(this, type.artworkRes).apply {
        background = shape(type.color, 26)
        clipToOutline = true
        elevation = dp(2).toFloat()
        setPadding(dp(20), dp(17), dp(18), dp(17))
        append(row().apply {
            weight(text(getString(type.issuerRes), 14, type.tint, bold = true))
            addView(cardIcon(type.iconRes, type.tint, 0xB2181D20.toInt(), 40),
                LinearLayout.LayoutParams(dp(40), dp(40)))
        })
        append(text(getString(type.nameRes), 27, Color.WHITE, bold = true).apply {
            setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), 0xBF080B0B.toInt())
        }, 17)
        if (active != null) {
            append(row().apply {
                addView(status(active))
                if (onClick != null) {
                    addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
                    addView(row().apply {
                        background = shape(0xBF151B1C.toInt(), 20)
                        setPadding(dp(10), 0, dp(4), 0)
                        addView(text(getString(R.string.view_pass), 13, Color.WHITE, bold = true))
                        addView(chevron(Color.WHITE))
                    })
                }
            }, 18)
        }
        if (onClick != null) {
            foreground = RippleDrawable(ColorStateList.valueOf(0x28FFFFFF), null, shape(surface, 26))
            isFocusable = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) isScreenReaderFocusable = true
            setOnClickListener { onClick() }
        }
    }

    private fun cardRow(type: PassType, active: Boolean? = null, added: Boolean = false,
                        action: (() -> Unit)? = null) = row().apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(12), dp(12), dp(12))
        minimumHeight = dp(73)
        addView(cardIcon(type.iconRes, type.color, type.tint, 44), LinearLayout.LayoutParams(dp(44), dp(44)))
        weight(column().apply {
            setPadding(dp(11), 0, dp(6), 0)
            append(text(getString(type.nameRes), 16, ink, bold = true))
            append(text(getString(type.issuerRes), 13, muted), 2)
        })
        if (active != null) addView(status(active))
        if (added) addView(statusLabel(getString(R.string.already_added), muted, quiet))
        action?.let {
            addView(chevron(muted))
            clickSurface(Color.TRANSPARENT, 17, action = it)
        }
    }

    private fun cardFacts(type: PassType): LinearLayout = panel().apply {
        fact(R.string.issuer_label, type.issuerRes)
        divider(inset = 16)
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
        clickSurface(Color.TRANSPARENT, 14, action = action)
    }

    private fun status(active: Boolean): TextView {
        val color = if (active) success else danger
        val label = if (active) R.string.state_active else R.string.state_revoked
        return statusLabel(getString(label), color, if (active) successTint else dangerTint).apply {
            val dot = shape(color, 3).apply { setBounds(0, 0, dp(6), dp(6)) }
            setCompoundDrawablesRelative(dot, null, null, null)
            compoundDrawablePadding = dp(5)
        }
    }

    private fun statusLabel(label: String, color: Int, fill: Int) =
        text(label, 12, color, bold = true).apply {
            setPadding(dp(9), dp(3), dp(9), dp(3))
            background = shape(fill, 20)
        }

    private fun emptyCardArtwork() = FrameLayout(this).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addView(View(context).apply {
            background = shape(quiet, 14, line)
            rotation = -13f
        }, FrameLayout.LayoutParams(dp(82), dp(52), Gravity.CENTER).apply {
            rightMargin = dp(16)
            bottomMargin = dp(12)
        })
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_wallet_card)
            setColorFilter(0xFFDCE8D5.toInt())
            scaleType = ImageView.ScaleType.CENTER
            background = shape(brand, 14)
            rotation = 9f
        }, FrameLayout.LayoutParams(dp(82), dp(52), Gravity.CENTER).apply {
            leftMargin = dp(16)
            topMargin = dp(12)
        })
    }

    private fun cardIcon(icon: Int, color: Int, tint: Int, size: Int) = ImageView(this).apply {
        setImageResource(icon)
        setColorFilter(color)
        background = shape(tint, 14)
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

    private fun panel() = column().apply {
        background = shape(surface, 20, line)
        clipToOutline = true
    }
    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }

    private fun LinearLayout.weight(view: View) = addView(view, LinearLayout.LayoutParams(0, -2, 1f))

    private fun LinearLayout.append(view: View, gap: Int = 0, height: Int = -2) {
        addView(view, LinearLayout.LayoutParams(-1, if (height < 0) height else dp(height)).apply {
            topMargin = dp(gap)
        })
    }

    private fun LinearLayout.divider(inset: Int = 0) {
        addView(View(context).apply { setBackgroundColor(line) },
            LinearLayout.LayoutParams(-1, dp(1)).apply {
                marginStart = dp(inset)
                marginEnd = dp(if (inset > 0) 14 else 0)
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
        val outlined = style == ButtonStyle.OUTLINE
        setTextColor(if (style == ButtonStyle.QUIET || outlined) brand else Color.WHITE)
        val fill = when (style) {
            ButtonStyle.PRIMARY -> brand
            ButtonStyle.QUIET -> quiet
            ButtonStyle.DANGER -> danger
            ButtonStyle.OUTLINE -> surface
        }
        clickSurface(fill, 16, if (outlined) line else null, action)
    }

    private fun View.clickSurface(fill: Int, radius: Int, stroke: Int? = null, action: () -> Unit) {
        val ripple = if (fill == brand || fill == danger) 0x24FFFFFF else 0x20244134
        background = RippleDrawable(ColorStateList.valueOf(ripple),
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
