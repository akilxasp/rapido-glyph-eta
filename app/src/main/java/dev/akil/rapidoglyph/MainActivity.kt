package dev.akil.rapidoglyph

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.res.ColorStateList
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import android.text.format.DateFormat
import java.util.Date
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var etaValue: TextView
    private lateinit var etaMeta: TextView
    private lateinit var etaUnit: TextView
    private lateinit var etaDisplay: WebView
    private lateinit var glyphPreview: GlyphMatrixPreviewView
    private lateinit var quickDemo: Button
    private lateinit var countdownPage: LinearLayout
    private lateinit var controlsPage: LinearLayout
    private lateinit var settingsButton: ImageButton
    private lateinit var backButton: Button
    private lateinit var appBarTitle: TextView
    private lateinit var glyphPage: LinearLayout
    private lateinit var diagnosticsPage: LinearLayout
    private var currentPage = Page.HOME
    private enum class Page { HOME, SETTINGS, GLYPH, DIAGNOSTICS }
    private lateinit var homeCard: LinearLayout
    private lateinit var homeHeading: TextView
    private lateinit var stepCard: LinearLayout
    private lateinit var stepTitle: TextView
    private lateinit var stepBody: TextView
    private lateinit var countdownCard: LinearLayout
    private lateinit var glyphLink: Button
    private var showingSettings = false
    private var setupDismissed = false
    private var lastHomeScreen: HomeScreen? = null
    private val closeSettings = OnBackInvokedCallback { goBack() }
    private fun goBack() = showPage(if (currentPage == Page.SETTINGS) Page.HOME else Page.SETTINGS)
    private lateinit var nextButton: Button
    private lateinit var appsNote: TextView
    private lateinit var pageScroll: ScrollView
    private var displayReady = false
    private var currentDigits = "--"
    private var currentMode = "idle"
    private var sentDigits: Pair<String, String>? = null
    private lateinit var notificationRow: SetupRow
    private lateinit var glyphRow: SetupRow
    private lateinit var rawText: TextView
    private lateinit var developerPanel: LinearLayout
    private lateinit var previewButton: Button
    private lateinit var restingGlyphStatus: TextView
    private lateinit var brightnessValue: TextView
    private lateinit var brightnessSeekBar: SeekBar
    private lateinit var store: EtaStore

    private val mainHandler = Handler(Looper.getMainLooper())
    private var brightnessDragging = false
    private var pendingBrightnessPercent = EtaStore.DEFAULT_GLYPH_BRIGHTNESS_PERCENT

    private val persistBrightness = Runnable {
        store.setGlyphBrightnessPercent(pendingBrightnessPercent)
    }

    private val preferenceListener =
        SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            mainHandler.post { refresh() }
        }

    private val foregroundTicker = object : Runnable {
        override fun run() {
            refresh()
            mainHandler.postDelayed(this, FOREGROUND_REFRESH_MILLIS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = EtaStore(this)
        setContentView(buildContent())
        setupDismissed = getPreferences(MODE_PRIVATE).getBoolean("screenOnly", false)
        savedInstanceState?.getString("page")?.let { showPage(Page.valueOf(it)) }
    }

    override fun onStart() {
        super.onStart()
        store.register(preferenceListener)
        mainHandler.post(foregroundTicker)
    }

    override fun onResume() {
        super.onResume()
        if (::etaDisplay.isInitialized) etaDisplay.onResume()
        refresh()
    }

    override fun onStop() {
        mainHandler.removeCallbacks(persistBrightness)
        if (::brightnessSeekBar.isInitialized) {
            store.setGlyphBrightnessPercent(brightnessSeekBar.progress)
        }
        mainHandler.removeCallbacks(foregroundTicker)
        store.unregister(preferenceListener)
        if (::etaDisplay.isInitialized) etaDisplay.onPause()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("page", currentPage.name)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (showingSettings) onBackInvokedDispatcher.unregisterOnBackInvokedCallback(closeSettings)
        if (::etaDisplay.isInitialized) {
            (etaDisplay.parent as? android.view.ViewGroup)?.removeView(etaDisplay)
            etaDisplay.destroy()
        }
        super.onDestroy()
    }

    @Deprecated("Deprecated in Android; retained because this app uses platform Activity APIs only")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_IMPORT_RESTING_GLYPH || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        runCatching {
            val json = contentResolver.openInputStream(uri)?.use(::readImportText)
                ?: throw IllegalArgumentException("Selected file could not be opened")
            store.setRestingGlyphFrame(GlyphDesignImporter.parse(json))
        }.onSuccess {
            DiagnosticLog.record(this, "Resting Glyph JSON imported: pixels=169 normalized=true")
            Toast.makeText(this, R.string.resting_glyph_imported_toast, Toast.LENGTH_LONG).show()
            refresh()
        }.onFailure { error ->
            DiagnosticLog.record(this, "Resting Glyph JSON import failed", error)
            Toast.makeText(
                this,
                getString(
                    R.string.resting_glyph_import_error,
                    error.message ?: error.javaClass.simpleName,
                ),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun buildContent(): View {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setOnApplyWindowInsetsListener { view, insets ->
                val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                insets
            }
        }
        content.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(12), 0)
            backButton = quietButton("‹") { goBack() }.apply {
                contentDescription = "Back"
                textSize = 30f
                gravity = Gravity.CENTER
                minWidth = dp(48)
                visibility = View.GONE
            }
            addView(backButton, LinearLayout.LayoutParams(dp(48), -1))
            appBarTitle = text("Any Minute Now", 20f, Color.WHITE).apply { isAccessibilityHeading = true }
            addView(appBarTitle, LinearLayout.LayoutParams(0, -2, 1f))
            settingsButton = ImageButton(this@MainActivity).apply {
                setImageResource(R.drawable.ic_settings_24)
                contentDescription = "Settings"
                background = setupRowBackground()
                setOnClickListener { showPage(Page.SETTINGS) }
            }
            addView(settingsButton, LinearLayout.LayoutParams(dp(48), dp(48)))
        }, LinearLayout.LayoutParams(-1, dp(56)))

        val pages = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        countdownPage = makePage()
        controlsPage = makePage()
        glyphPage = makePage()
        diagnosticsPage = makePage()
        listOf(countdownPage, controlsPage, glyphPage, diagnosticsPage).forEach { pages.addView(it) }

        homeCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            homeHeading = text("", 24f, Color.WHITE).apply {
                gravity = Gravity.CENTER
                isAccessibilityHeading = true
            }
            addView(homeHeading)
            appsNote = text("", 14f, MUTED).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, 0)
            }
            addView(appsNote)
        }
        countdownPage.addView(homeCard, LinearLayout.LayoutParams(-1, -2))
        countdownCard = etaCard()
        countdownPage.addView(countdownCard, LinearLayout.LayoutParams(-1, -2))

        stepCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(24), 0, 0)
            stepTitle = text("", 23f, Color.WHITE).apply {
                isAccessibilityHeading = true
                setPadding(0, 0, 0, dp(7))
            }
            addView(stepTitle)
            stepBody = text("", 14f, MUTED).apply { setPadding(0, 0, 0, dp(12)) }
            addView(stepBody)
            nextButton = Button(this@MainActivity).apply {
                minHeight = dp(50)
                isAllCaps = false
                setTextColor(BLACK)
                textSize = 15f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                background = RippleDrawable(ColorStateList.valueOf(0x33000000), rounded(FOREGROUND, 8), null)
                stateListAnimator = null
            }
            addView(nextButton, LinearLayout.LayoutParams(-1, -2))
        }
        countdownPage.addView(stepCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })

        glyphLink = quietButton("Use on screen only") {
            setupDismissed = true
            getPreferences(MODE_PRIVATE).edit().putBoolean("screenOnly", true).apply()
            refresh()
        }
        countdownPage.addView(glyphLink)
        quickDemo = quietButton("End test") {
            store.endPreview()
            refresh()
        }
        countdownPage.addView(quickDemo)

        controlsPage.addView(settingsRow("Watched apps", ::chooseApps))
        controlsPage.addView(divider())
        notificationRow = setupRow(getString(R.string.notification_access_title), ::showNotificationAccessExplanation)
        controlsPage.addView(notificationRow.container)
        controlsPage.addView(divider())
        controlsPage.addView(settingsRow("Glyph") { showPage(Page.GLYPH) })
        controlsPage.addView(divider())
        previewButton = settingsRow("Run 7-minute test") {
            runPreview()
            showPage(Page.HOME)
        }
        controlsPage.addView(previewButton)
        controlsPage.addView(divider())
        controlsPage.addView(settingsRow("Diagnostics") { showPage(Page.DIAGNOSTICS) })

        glyphRow = setupRow("Always-on Glyph", ::showGlyphToyInstructions)
        glyphPage.addView(glyphRow.container)
        glyphPage.addView(divider())
        glyphPage.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(8))
            glyphPreview = GlyphMatrixPreviewView(this@MainActivity).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(glyphPreview, LinearLayout.LayoutParams(dp(72), dp(72)))
        })
        glyphPage.addView(brightnessCard())
        glyphPage.addView(divider())
        glyphPage.addView(customGlyphCard())
        diagnosticsPage.addView(developerPanel())

        pageScroll = ScrollView(this).apply {
            setBackgroundColor(BLACK)
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(pages)
            addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if (bottom - top != oldBottom - oldTop) countdownPage.minimumHeight = bottom - top
            }
        }
        content.addView(pageScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        showPage(Page.HOME, resetScroll = false)
        return content
    }

    private fun makePage() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(8), dp(20), dp(24))
    }

    private fun settingsRow(title: String, action: () -> Unit) = quietButton(title, action).apply {
        minHeight = dp(60)
        textSize = 16f
        setPadding(dp(4), 0, dp(4), 0)
        layoutParams = LinearLayout.LayoutParams(-1, -2)
    }

    private fun quietButton(title: String, action: () -> Unit) = Button(this).apply {
        text = title
        isAllCaps = false
        textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        stateListAnimator = null
        minHeight = dp(48)
        setPadding(dp(10), 0, dp(10), 0)
        setTextColor(FOREGROUND)
        background = RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), rounded(BLACK, 10), null)
        setOnClickListener { action() }
    }

    private fun showPage(page: Page, resetScroll: Boolean = true) {
        countdownPage.visibility = if (page == Page.HOME) View.VISIBLE else View.GONE
        controlsPage.visibility = if (page == Page.SETTINGS) View.VISIBLE else View.GONE
        glyphPage.visibility = if (page == Page.GLYPH) View.VISIBLE else View.GONE
        diagnosticsPage.visibility = if (page == Page.DIAGNOSTICS) View.VISIBLE else View.GONE
        settingsButton.visibility = if (page == Page.HOME) View.VISIBLE else View.GONE
        backButton.visibility = if (page == Page.HOME) View.GONE else View.VISIBLE
        appBarTitle.text = when (page) {
            Page.HOME -> "Any Minute Now"
            Page.SETTINGS -> "Settings"
            Page.GLYPH -> "Glyph"
            Page.DIAGNOSTICS -> "Diagnostics"
        }
        val show = page != Page.HOME
        if (show != showingSettings) {
            if (show) {
                onBackInvokedDispatcher.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, closeSettings,
                )
            } else {
                onBackInvokedDispatcher.unregisterOnBackInvokedCallback(closeSettings)
            }
        }
        showingSettings = show
        currentPage = page
        if (resetScroll) pageScroll.scrollTo(0, 0)
    }

    private fun etaCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        addView(FrameLayout(this@MainActivity).apply {
            etaValue = text("– –", 78f, FOREGROUND).apply {
                gravity = Gravity.CENTER
                typeface = Typeface.create("monospace", Typeface.BOLD)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(etaValue, FrameLayout.LayoutParams(-1, -1))
            etaDisplay = WebView(this@MainActivity).apply {
                setBackgroundColor(DISPLAY)
                alpha = 0f
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                isFocusable = false
                isClickable = false
                isLongClickable = false
                settings.javaScriptEnabled = true
                settings.blockNetworkLoads = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.domStorageEnabled = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                    override fun onPageFinished(view: WebView, url: String) {
                        displayReady = true
                        syncDots()
                    }
                }
                val html = runCatching {
                    assets.open("amn/display.html").bufferedReader().use { it.readText() }
                }.getOrNull()
                if (html != null) loadDataWithBaseURL(DISPLAY_ORIGIN, html, "text/html", "UTF-8", null)
            }
            addView(etaDisplay, FrameLayout.LayoutParams(-1, -1))
        }, LinearLayout.LayoutParams(-1, dp(150)))
        etaUnit = text("", 20f, Color.WHITE).apply { gravity = Gravity.CENTER }
        addView(etaUnit)
        etaMeta = text("", 14f, MUTED).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(4))
        }
        addView(etaMeta)
    }

    private fun syncDots() {
        val state = currentDigits to currentMode
        if (!displayReady || state == sentDigits) return
        sentDigits = state
        etaDisplay.evaluateJavascript(
            "window.setDisplay?.('${state.first}', '${state.second}') === true",
        ) { result ->
            if (result == "true" && !isDestroyed) {
                if (etaDisplay.alpha == 0f) revealDots(attempt = 0)
            } else {
                sentDigits = null
            }
        }
    }

    private fun revealDots(attempt: Int) {
        if (isDestroyed || attempt >= 12 || etaDisplay.alpha != 0f) return
        etaDisplay.postDelayed({
            if (!isDestroyed) {
                etaDisplay.evaluateJavascript(
                    "Boolean(document.querySelector('canvas')?.width)",
                ) { painted ->
                    if (painted == "true" && !isDestroyed) etaDisplay.alpha = 1f
                    else revealDots(attempt + 1)
                }
            }
        }, 100L)
    }

    private fun setupRow(title: String, action: () -> Unit): SetupRow {
        val state = text("", 14f, MUTED).apply { gravity = Gravity.END }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(60)
            setPadding(dp(4), dp(8), dp(4), dp(8))
            background = setupRowBackground()
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
            addView(text(title, 16f, Color.WHITE), LinearLayout.LayoutParams(0, -2, 1f))
            addView(state)
            addView(text("›", 20f, MUTED).apply { setPadding(dp(12), 0, 0, 0) })
            accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = Button::class.java.name
                }
            }
        }
        return SetupRow(row, state, title)
    }

    private fun developerPanel() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(8), 0, dp(16))
        addView(secondaryButton(getString(R.string.copy_redacted_dump)) {
            copyDebugDump(includeRawPayload = false)
        })
        addView(secondaryButton(getString(R.string.copy_raw_dump)) {
            confirmRawDebugDump()
        })
        addView(label(getString(R.string.latest_payload_heading), MUTED).apply {
            setPadding(0, dp(22), 0, dp(8))
            isAccessibilityHeading = true
        })
        rawText = text("", 13f, MUTED).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextIsSelectable(true)
        }
        addView(rawText)
    }

    private fun customGlyphCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(4), dp(16), dp(4), dp(16))

        addView(text(getString(R.string.custom_glyph_title), 15f, Color.WHITE))
        addView(text(getString(R.string.custom_glyph_description), 14f, MUTED).apply {
            setPadding(0, dp(4), 0, dp(4))
        })
        restingGlyphStatus = label(getString(R.string.resting_glyph_builtin), MUTED).apply {
            setPadding(0, dp(8), 0, dp(2))
        }
        addView(restingGlyphStatus)
        addView(secondaryButton(getString(R.string.import_resting_glyph)) {
            openRestingGlyphImporter()
        })
        addView(secondaryButton(getString(R.string.restore_resting_glyph)) {
            store.clearRestingGlyphFrame()
            DiagnosticLog.record(this@MainActivity, "Built-in Resting Glyph restored")
            Toast.makeText(
                this@MainActivity,
                R.string.resting_glyph_restored_toast,
                Toast.LENGTH_SHORT,
            ).show()
        })
    }.apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = dp(18) }
    }

    private fun brightnessCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(4), dp(16), dp(4), dp(8))

        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(text(getString(R.string.glyph_brightness_app_output), 15f, Color.WHITE).apply {
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f,
                )
            })
            brightnessValue = label(
                getString(
                    R.string.glyph_brightness_value,
                    EtaStore.DEFAULT_GLYPH_BRIGHTNESS_PERCENT,
                ),
                Color.WHITE,
            )
            addView(brightnessValue)
        })
        addView(text(getString(R.string.glyph_brightness_description), 14f, MUTED).apply {
            setPadding(0, dp(4), 0, dp(8))
        })

        brightnessSeekBar = SeekBar(this@MainActivity).apply {
            min = EtaStore.MIN_GLYPH_BRIGHTNESS_PERCENT
            max = EtaStore.MAX_GLYPH_BRIGHTNESS_PERCENT
            progress = EtaStore.DEFAULT_GLYPH_BRIGHTNESS_PERCENT
            progressTintList = ColorStateList.valueOf(FOREGROUND)
            progressBackgroundTintList = ColorStateList.valueOf(STROKE)
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            contentDescription = getString(R.string.glyph_brightness_heading)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(
                    seekBar: SeekBar,
                    progress: Int,
                    fromUser: Boolean,
                ) {
                    updateBrightnessLabel(progress)
                    if (fromUser) scheduleBrightnessPersist(progress)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) {
                    brightnessDragging = true
                }

                override fun onStopTrackingTouch(seekBar: SeekBar) {
                    brightnessDragging = false
                    mainHandler.removeCallbacks(persistBrightness)
                    pendingBrightnessPercent = seekBar.progress
                    store.setGlyphBrightnessPercent(pendingBrightnessPercent)
                }
            })
        }
        addView(
            brightnessSeekBar,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48),
            ),
        )
    }.apply {
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = dp(18) }
    }

    private fun scheduleBrightnessPersist(percent: Int) {
        pendingBrightnessPercent = percent.coerceIn(
            EtaStore.MIN_GLYPH_BRIGHTNESS_PERCENT,
            EtaStore.MAX_GLYPH_BRIGHTNESS_PERCENT,
        )
        mainHandler.removeCallbacks(persistBrightness)
        mainHandler.postDelayed(persistBrightness, BRIGHTNESS_PERSIST_DELAY_MILLIS)
    }

    private fun updateBrightnessLabel(percent: Int) {
        val safePercent = percent.coerceIn(
            EtaStore.MIN_GLYPH_BRIGHTNESS_PERCENT,
            EtaStore.MAX_GLYPH_BRIGHTNESS_PERCENT,
        )
        val value = getString(R.string.glyph_brightness_value, safePercent)
        brightnessValue.text = value
        brightnessSeekBar.stateDescription = value
    }

    @Suppress("DEPRECATION")
    private fun openRestingGlyphImporter() {
        startActivityForResult(
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(
                    Intent.EXTRA_MIME_TYPES,
                    arrayOf("application/json", "text/plain", "application/octet-stream"),
                )
            },
            REQUEST_IMPORT_RESTING_GLYPH,
        )
    }

    private fun readImportText(input: java.io.InputStream): String {
        val result = StringBuilder()
        input.bufferedReader().use { reader ->
            val buffer = CharArray(4096)
            while (true) {
                val count = reader.read(buffer)
                if (count < 0) break
                result.append(buffer, 0, count)
                require(result.length <= MAX_IMPORT_CHARACTERS) { "Design file is too large" }
            }
        }
        return result.toString()
    }

    private fun secondaryButton(label: String, action: () -> Unit) =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 14f
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), 0)
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF),
                rounded(BLACK, 8), null)
            minHeight = dp(50)
            stateListAnimator = null
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(10) }
        }

    private fun label(value: String, color: Int) =
        text(value, 12f, color, Typeface.BOLD).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0f
        }

    private fun text(
        value: String,
        size: Float,
        color: Int,
        style: Int = Typeface.NORMAL,
    ) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        typeface = Typeface.create("sans-serif", style)
    }

    private fun divider() = View(this).apply {
        setBackgroundColor(STROKE)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(1),
        )
    }

    private fun rounded(fill: Int, radiusDp: Int, stroke: Int? = null) =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = dp(radiusDp).toFloat()
            stroke?.let { setStroke(dp(1), it) }
        }

    private fun setupRowBackground() = StateListDrawable().apply {
        addState(
            intArrayOf(android.R.attr.state_pressed),
            ColorDrawable(ROW_PRESSED),
        )
        addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
    }

    private fun showNotificationAccessExplanation() {
        AlertDialog.Builder(this)
            .setTitle(R.string.notification_dialog_title)
            .setMessage(getString(R.string.notification_dialog_message) +
                "\n\nIf Android says Restricted setting, tap App info, then ⋮ and Allow restricted settings. Return here to grant notification access.")
            .setNeutralButton("App info") { _, _ ->
                openFirstAvailable(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", packageName, null)))
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.continue_label) { _, _ ->
                openNotificationAccessSettings()
            }
            .show()
    }

    private fun showGlyphToyInstructions() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.glyph_dialog_title, getString(R.string.toy_name)))
            .setMessage(getString(R.string.glyph_dialog_message, getString(R.string.toy_name)))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.open_glyph_toys) { _, _ ->
                openGlyphToySettings()
            }
            .show()
    }

    private fun chooseApps() {
        WatchedAppsPicker(this).show(store.selectedApps()) { selected ->
            if (selected != store.selectedApps()) store.setSelectedApps(selected)
            getPreferences(MODE_PRIVATE).edit().putBoolean("sourcesReviewed", true).apply()
            refresh()
        }
    }

    private fun openNotificationAccessSettings() {
        val component = ComponentName(this, RapidoNotificationListener::class.java)
        if (!openFirstAvailable(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    component.flattenToString(),
                ),
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
            )
        ) {
            showSettingsError()
        }
    }

    private fun openGlyphToySettings() {
        val opened = openFirstAvailable(
            Intent().setComponent(GLYPH_TOY_MANAGER),
            packageManager.getLaunchIntentForPackage(GLYPH_TOY_PACKAGE),
        )
        if (!opened) {
            AlertDialog.Builder(this)
                .setTitle(R.string.glyph_settings_unavailable_title)
                .setMessage(getString(R.string.glyph_settings_unavailable_message, getString(R.string.toy_name)))
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }
    }

    private fun openFirstAvailable(vararg intents: Intent?): Boolean {
        intents.filterNotNull().forEach { intent ->
            if (runCatching { startActivity(intent) }.isSuccess) return true
        }
        return false
    }

    private fun showSettingsError() {
        Toast.makeText(this, R.string.settings_open_error, Toast.LENGTH_LONG).show()
    }

    private fun confirmRawDebugDump() {
        AlertDialog.Builder(this)
            .setTitle(R.string.raw_dump_warning_title)
            .setMessage(R.string.raw_dump_warning_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.copy_raw_dump) { _, _ ->
                copyDebugDump(includeRawPayload = true)
            }
            .show()
    }

    private fun copyDebugDump(includeRawPayload: Boolean) {
        val dump = DiagnosticLog.dump(this, store, includeRawPayload)
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.debug_dump_label), dump))
        DiagnosticLog.record(
            this,
            if (includeRawPayload) "Raw debug dump copied" else "Redacted debug dump copied",
        )
        Toast.makeText(
            this,
            getString(
                if (includeRawPayload) R.string.raw_dump_copied else R.string.redacted_dump_copied,
            ),
            Toast.LENGTH_LONG,
        ).show()
    }

    private fun refresh() {
        val nowMillis = System.currentTimeMillis()
        val state = store.read()
        val brightnessPercent = store.glyphBrightnessPercent()
        val notificationAccess = isNotificationAccessEnabled()
        val glyphConfirmed = state.glyphConfirmedAtMillis > 0L
        val watchedPackages = store.selectedApps().filter { pkg ->
            runCatching { packageManager.getApplicationInfo(pkg, 0) }.isSuccess
        }
        val watchedNames = watchedPackages.map(::notificationSourceName).sorted()
        val watchedApps = watchedNames.size
        val sourcesReviewed = getPreferences(MODE_PRIVATE).getBoolean("sourcesReviewed", false)
        val hasChosenApps = sourcesReviewed || notificationAccess || glyphConfirmed
        val sources = when (watchedApps) {
            0 -> "No installed apps selected"
            1, 2 -> watchedNames.joinToString(" and ")
            else -> "${watchedNames.take(2).joinToString(", ")} + ${watchedApps - 2} more"
        }
        val liveMinutes = state.liveMinutes(nowMillis)
            ?.takeIf { notificationAccess && state.rawNotification in watchedPackages }
        val displayEta = liveMinutes?.let { DisplayEta(it, DisplayEtaSource.RAPIDO) }
            ?: state.testMinutes(nowMillis)?.let { DisplayEta(it, DisplayEtaSource.TEST) }

        val proposed = homeScreen(
            hasChosenApps, watchedApps > 0, notificationAccess, glyphConfirmed,
            displayEta?.source,
        )
        val screen = if (proposed == HomeScreen.CONNECT_GLYPH && setupDismissed) {
            HomeScreen.WAITING
        } else {
            proposed
        }
        renderHome(screen, displayEta, state, sources)
        val activeMinutes = if (screen == HomeScreen.LIVE || screen == HomeScreen.DEMO) {
            displayEta?.minutes
        } else {
            null
        }
        glyphPreview.showMinutes(activeMinutes, brightnessPercent, store.restingGlyphFrame())

        if (!brightnessDragging && brightnessSeekBar.progress != brightnessPercent) {
            brightnessSeekBar.progress = brightnessPercent
        }
        updateBrightnessLabel(
            if (brightnessDragging) brightnessSeekBar.progress else brightnessPercent,
        )

        updateSetupRow(
            notificationRow,
            if (notificationAccess) {
                getString(R.string.status_enabled)
            } else {
                getString(R.string.status_required)
            },
        )
        updateSetupRow(
            glyphRow,
            if (glyphConfirmed) {
                getString(R.string.status_confirmed)
            } else {
                getString(R.string.status_required)
            },
        )
        previewButton.isEnabled = liveMinutes == null
        previewButton.alpha = if (liveMinutes == null) 1f else 0.45f
        previewButton.text = if (displayEta?.source == DisplayEtaSource.TEST) "Restart 7-minute test"
            else if (liveMinutes != null) "Test unavailable during a live ETA"
            else "Run 7-minute test"

        rawText.text = state.rawNotification.ifBlank {
            getString(R.string.no_payload)
        }
        restingGlyphStatus.text = getString(
            if (store.restingGlyphFrame() == null) {
                R.string.resting_glyph_builtin
            } else {
                R.string.resting_glyph_imported
            },
        )
    }

    private fun renderHome(
        screen: HomeScreen,
        eta: DisplayEta?,
        state: EtaState,
        sources: String,
    ) {
        val counting = screen == HomeScreen.LIVE || screen == HomeScreen.DEMO
        val waiting = screen == HomeScreen.WAITING
        countdownPage.gravity = if (counting || waiting) Gravity.CENTER else Gravity.TOP
        homeCard.visibility = if (waiting) View.VISIBLE else View.GONE
        stepCard.visibility = if (waiting || counting) View.GONE else View.VISIBLE
        countdownCard.visibility = if (counting) View.VISIBLE else View.GONE
        glyphLink.visibility = if (screen == HomeScreen.CONNECT_GLYPH) View.VISIBLE else View.GONE
        quickDemo.visibility = if (screen == HomeScreen.DEMO) View.VISIBLE else View.GONE

        when (screen) {
            HomeScreen.CHOOSE_APPS -> setupStep("Choose apps",
                "Pick the apps you want to watch for ETAs.",
                "Choose apps", ::chooseApps)
            HomeScreen.ALLOW_NOTIFICATIONS -> setupStep("Allow notification access",
                "Android needs this permission to read ETAs. Only the apps you choose are watched, and nothing leaves your phone.",
                "Continue", ::showNotificationAccessExplanation)
            HomeScreen.CONNECT_GLYPH -> setupStep("Set up Glyph",
                "Choose ${getString(R.string.toy_name)} as your Always-on Glyph Toy to see the ETA when your phone is face down.",
                "Open Glyph setup", ::showGlyphToyInstructions)
            HomeScreen.WAITING -> {
                homeHeading.text = "No active ETA"
                appsNote.text = "Watching $sources"
            }
            HomeScreen.LIVE -> {
                val minutes = requireNotNull(eta).minutes
                val due = DateFormat.getTimeFormat(this).format(Date(state.etaAtMillis))
                val source = notificationSourceName(state.rawNotification)
                updateEtaCard(minutes, "live", if (minutes == 0) source else "$source · Around $due")
            }
            HomeScreen.DEMO -> updateEtaCard(requireNotNull(eta).minutes, "demo", "Test countdown")
        }
        if (screen != lastHomeScreen) {
            if (!showingSettings && lastHomeScreen != null) pageScroll.scrollTo(0, 0)
            lastHomeScreen = screen
        }
    }

    private fun setupStep(title: String, body: String, button: String, action: () -> Unit) {
        stepTitle.text = title
        stepBody.text = body
        setNextAction(button, action)
    }

    private fun updateSetupRow(row: SetupRow, state: String) {
        row.state.text = state
        row.container.contentDescription = row.title
        row.container.stateDescription = state
    }

    private fun updateEtaCard(minutes: Int, mode: String, meta: String) {
        etaMeta.text = meta
        etaUnit.text = if (minutes == 0) "ETA reached" else "min"
        etaUnit.contentDescription = when (minutes) {
            0 -> "Estimated time reached"
            1 -> "1 minute remaining"
            else -> "$minutes minutes remaining"
        }
        currentDigits = minutes.toString()
        currentMode = mode
        etaValue.text = currentDigits
        syncDots()
    }

    private fun setNextAction(title: String, action: () -> Unit) {
        if (nextButton.text.toString() == title) return
        nextButton.text = title
        nextButton.setOnClickListener { action() }
    }

    private fun runPreview() {
        val state = store.read()
        if (isNotificationAccessEnabled() && state.rawNotification in store.selectedApps() &&
            state.liveMinutes(System.currentTimeMillis()) != null
        ) return
        store.requestPreview(7)
        DiagnosticLog.record(this, "7-minute demo requested")
        refresh()
    }

    private fun notificationSourceName(packageName: String): String = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString()
    }.getOrDefault("Notification")

    private fun isNotificationAccessEnabled(): Boolean =
        Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners",
        ).orEmpty().split(':').any {
            ComponentName.unflattenFromString(it)?.packageName == packageName
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private data class SetupRow(
        val container: LinearLayout,
        val state: TextView,
        val title: String,
    )

    private companion object {
        const val BLACK = 0xFF101010.toInt()
        const val DISPLAY = BLACK
        const val DISPLAY_ORIGIN = "https://appassets.androidplatform.net/amn/"
        const val MUTED = 0xFFB3B3B3.toInt()
        const val SURFACE = 0xFF202020.toInt()
        const val STROKE = 0xFF333333.toInt()
        const val ROW_PRESSED = 0xFF262626.toInt()
        const val FOREGROUND = 0xFFF2F2F2.toInt()
        const val FOREGROUND_REFRESH_MILLIS = 30_000L
        const val BRIGHTNESS_PERSIST_DELAY_MILLIS = 120L
        const val REQUEST_IMPORT_RESTING_GLYPH = 4107
        const val MAX_IMPORT_CHARACTERS = 256 * 1024

        const val GLYPH_TOY_PACKAGE = "com.nothing.thirdparty"

        val GLYPH_TOY_MANAGER = ComponentName(
            GLYPH_TOY_PACKAGE,
            "com.nothing.thirdparty.matrix.toys.manager.ToysManagerActivity",
        )
    }
}
