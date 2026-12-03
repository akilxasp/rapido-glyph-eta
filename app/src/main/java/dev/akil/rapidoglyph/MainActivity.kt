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
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.graphics.drawable.RippleDrawable
import android.text.format.DateFormat
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebResourceRequest
import android.widget.ImageButton
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.util.Date

class MainActivity : Activity() {
    private enum class Page { HOME, SETTINGS, GLYPH, DIAGNOSTICS }
    private enum class Home { APPS, ACCESS, GLYPH, WAITING, LIVE, DEMO }
    private var page = Page.HOME
    private var lastHome: Home? = null
    private var screenOnly = false
    private lateinit var store: EtaStore
    private lateinit var scroll: ScrollView
    private lateinit var title: TextView
    private lateinit var gear: ImageButton
    private lateinit var back: Button
    private lateinit var home: LinearLayout
    private lateinit var settings: LinearLayout
    private lateinit var glyph: LinearLayout
    private lateinit var diagnostics: LinearLayout
    private lateinit var step: LinearLayout
    private lateinit var waiting: LinearLayout
    private lateinit var eta: LinearLayout
    private lateinit var stepTitle: TextView
    private lateinit var stepBody: TextView
    private lateinit var watchedNames: TextView
    private lateinit var next: Button
    private lateinit var skip: Button
    private lateinit var endTest: Button
    private lateinit var test: Button
    private lateinit var panel: WebView
    private lateinit var countText: TextView
    private lateinit var unit: TextView
    private lateinit var detail: TextView
    private lateinit var notificationState: TextView
    private lateinit var glyphState: TextView
    private lateinit var glyphMatrix: GlyphMatrixPreviewView
    private lateinit var brightnessValue: TextView
    private lateinit var brightnessSeekBar: SeekBar
    private lateinit var restingGlyphStatus: TextView
    private lateinit var rawText: TextView
    private var digits = "--"
    private var mode = "idle"
    private var panelReady = false
    private var lastDraw: Pair<String, String>? = null
    private var stepAction: () -> Unit = {}
    private val goBack = OnBackInvokedCallback { previousPage() }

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
        screenOnly = getPreferences(MODE_PRIVATE).getBoolean("screenOnly", false)
        setContentView(buildContent())
        savedInstanceState?.getString("page")?.let { showPage(Page.valueOf(it)) }
    }

    override fun onStart() {
        super.onStart()
        store.register(preferenceListener)
        mainHandler.post(foregroundTicker)
    }

    override fun onResume() {
        super.onResume()
        panel.onResume()
        refresh()
    }

    override fun onStop() {
        mainHandler.removeCallbacks(persistBrightness)
        if (::brightnessSeekBar.isInitialized) {
            store.setGlyphBrightnessPercent(brightnessSeekBar.progress)
        }
        mainHandler.removeCallbacks(foregroundTicker)
        store.unregister(preferenceListener)
        panel.onPause()
        super.onStop()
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

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("page", page.name)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (page != Page.HOME) onBackInvokedDispatcher.unregisterOnBackInvokedCallback(goBack)
        (panel.parent as? android.view.ViewGroup)?.removeView(panel)
        panel.destroy()
        super.onDestroy()
    }

    private fun buildContent(): View {
        val root = column().apply {
            setBackgroundColor(BLACK)
            setOnApplyWindowInsetsListener { v, i ->
                val safe = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.setPadding(safe.left, safe.top, safe.right, safe.bottom)
                i
            }
        }
        root.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, dp(12), 0)
            back = secondaryButton("‹", ::previousPage).apply {
                gravity = Gravity.CENTER
                textSize = 30f
                contentDescription = "Back"
            }
            addView(back, LinearLayout.LayoutParams(dp(48), -1))
            title = text("Any Minute Now", 20f, Color.WHITE).apply { isAccessibilityHeading = true }
            addView(title, LinearLayout.LayoutParams(0, -2, 1f))
            gear = ImageButton(this@MainActivity).apply {
                setImageResource(R.drawable.ic_settings_24)
                contentDescription = "Settings"
                background = setupRowBackground()
                setOnClickListener { showPage(Page.SETTINGS) }
            }
            addView(gear, LinearLayout.LayoutParams(dp(48), dp(48)))
        }, LinearLayout.LayoutParams(-1, dp(56)))
        val pages = column()
        home = body()
        settings = body()
        glyph = body()
        diagnostics = body()
        listOf(home, settings, glyph, diagnostics).forEach { pages.addView(it) }
        waiting = column().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(text("No active ETA", 24f, Color.WHITE).apply {
                gravity = Gravity.CENTER
                isAccessibilityHeading = true
            })
            watchedNames = text("", 14f, MUTED).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, 0)
            }
            addView(watchedNames)
        }
        home.addView(waiting, LinearLayout.LayoutParams(-1, -2))
        eta = countdown()
        home.addView(eta, LinearLayout.LayoutParams(-1, -2))
        step = column().apply {
            setPadding(0, dp(24), 0, 0)
            stepTitle = text("", 23f, Color.WHITE).apply {
                isAccessibilityHeading = true
                setPadding(0, 0, 0, dp(7))
            }
            addView(stepTitle)
            stepBody = text("", 14f, MUTED).apply { setPadding(0, 0, 0, dp(12)) }
            addView(stepBody)
            next = secondaryButton("") { stepAction() }.apply {
                gravity = Gravity.CENTER
                setTextColor(BLACK)
                background = RippleDrawable(ColorStateList.valueOf(0x22000000), rounded(RED, 8), null)
            }
            addView(next, LinearLayout.LayoutParams(-1, -2))
        }
        home.addView(step, LinearLayout.LayoutParams(-1, -2))
        skip = secondaryButton("Use on screen only") {
            screenOnly = true
            getPreferences(MODE_PRIVATE).edit().putBoolean("screenOnly", true).apply()
            refresh()
        }
        home.addView(skip, LinearLayout.LayoutParams(-2, -2))
        endTest = secondaryButton("End test") { store.endPreview(); refresh() }
        home.addView(endTest, LinearLayout.LayoutParams(-2, -2))

        settings.addView(settingsRow("Watched apps", ::chooseApps))
        settings.addView(divider())
        notificationState = text("", 14f, MUTED)
        settings.addView(statusRow("Notification access", notificationState, ::showNotificationAccessExplanation))
        settings.addView(divider())
        settings.addView(settingsRow("Glyph") { showPage(Page.GLYPH) })
        settings.addView(divider())
        test = settingsRow("Run 7-minute test") {
            if (store.read().liveMinutes() == null) {
                store.requestPreview(7)
                showPage(Page.HOME)
                refresh()
            }
        }
        settings.addView(test)
        settings.addView(divider())
        settings.addView(settingsRow("Diagnostics") { showPage(Page.DIAGNOSTICS) })
        glyphState = text("", 14f, MUTED)
        glyph.addView(statusRow("Always-on Glyph", glyphState, ::showGlyphToyInstructions))
        glyph.addView(divider())
        glyph.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(8))
            glyphMatrix = GlyphMatrixPreviewView(this@MainActivity).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(glyphMatrix, LinearLayout.LayoutParams(dp(72), dp(72)))
        })
        glyph.addView(brightnessCard())
        glyph.addView(divider())
        glyph.addView(customGlyphCard())
        diagnostics.addView(secondaryButton("Copy diagnostics") { copyDebugDump(false) })
        diagnostics.addView(secondaryButton("Copy raw diagnostics", ::confirmRawDebugDump))
        diagnostics.addView(text("Latest notification payload", 14f, MUTED).apply {
            setPadding(0, dp(20), 0, dp(8))
        })
        rawText = text("", 13f, MUTED).apply { setTextIsSelectable(true) }
        diagnostics.addView(rawText)

        scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(pages)
            addOnLayoutChangeListener { _, _, t, _, b, _, ot, _, ob ->
                if (b - t != ob - ot) home.minimumHeight = b - t
            }
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        showPage(Page.HOME)
        return root
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun body() = column().apply { setPadding(dp(20), dp(8), dp(20), dp(24)) }
    private fun visible(show: Boolean) = if (show) View.VISIBLE else View.GONE
    private fun previousPage() = showPage(if (page == Page.SETTINGS) Page.HOME else Page.SETTINGS)

    private fun secondaryButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 14f
        minHeight = dp(48)
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setPadding(dp(10), 0, dp(10), 0)
        setTextColor(Color.WHITE)
        stateListAnimator = null
        background = RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), rounded(BLACK, 8), null)
        setOnClickListener { action() }
    }

    private fun settingsRow(label: String, action: () -> Unit) = secondaryButton(label, action).apply {
        minHeight = dp(60)
        textSize = 16f
        setPadding(dp(4), 0, dp(4), 0)
        layoutParams = LinearLayout.LayoutParams(-1, -2)
    }

    private fun statusRow(label: String, state: TextView, action: () -> Unit) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), dp(8), dp(4), dp(8))
        minimumHeight = dp(60)
        background = setupRowBackground()
        isFocusable = true
        setOnClickListener { action() }
        contentDescription = label
        addView(text(label, 16f, Color.WHITE), LinearLayout.LayoutParams(0, -2, 1f))
        addView(state)
        addView(text("›", 20f, MUTED).apply { setPadding(dp(12), 0, 0, 0) })
    }

    private fun showPage(to: Page) {
        home.visibility = visible(to == Page.HOME)
        settings.visibility = visible(to == Page.SETTINGS)
        glyph.visibility = visible(to == Page.GLYPH)
        diagnostics.visibility = visible(to == Page.DIAGNOSTICS)
        gear.visibility = visible(to == Page.HOME)
        back.visibility = visible(to != Page.HOME)
        title.text = when (to) {
            Page.HOME -> "Any Minute Now"
            Page.SETTINGS -> "Settings"
            Page.GLYPH -> "Glyph"
            Page.DIAGNOSTICS -> "Diagnostics"
        }
        if (page == Page.HOME && to != Page.HOME) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, goBack)
        } else if (page != Page.HOME && to == Page.HOME) {
            onBackInvokedDispatcher.unregisterOnBackInvokedCallback(goBack)
        }
        page = to
        scroll.scrollTo(0, 0)
    }

    private fun countdown() = column().apply {
        gravity = Gravity.CENTER_HORIZONTAL
        addView(FrameLayout(this@MainActivity).apply {
            countText = text("", 78f, Color.WHITE).apply {
                gravity = Gravity.CENTER
                typeface = Typeface.MONOSPACE
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            addView(countText, FrameLayout.LayoutParams(-1, -1))
            panel = WebView(this@MainActivity).apply {
                setBackgroundColor(BLACK)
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
                        panelReady = true
                        syncPanel()
                    }
                }
                runCatching { assets.open("amn/display.html").bufferedReader().use { it.readText() } }
                    .getOrNull()?.let { loadDataWithBaseURL("https://appassets.androidplatform.net/amn/",
                        it, "text/html", "UTF-8", null) }
            }
            addView(panel, FrameLayout.LayoutParams(-1, -1))
        }, LinearLayout.LayoutParams(-1, dp(150)))
        unit = text("", 20f, Color.WHITE).apply { gravity = Gravity.CENTER }
        addView(unit)
        detail = text("", 14f, MUTED).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(4))
        }
        addView(detail)
    }

    private fun syncPanel() {
        val pair = digits to mode
        if (!panelReady || lastDraw == pair) return
        lastDraw = pair
        panel.evaluateJavascript("window.setDisplay?.('$digits', '$mode') === true") {
            if (it == "true" && panel.alpha == 0f) revealPanel(0)
            if (it != "true") lastDraw = null
        }
    }

    private fun revealPanel(attempt: Int) {
        if (isDestroyed || attempt >= 12 || panel.alpha != 0f) return
        panel.postDelayed({
            if (!isDestroyed) panel.evaluateJavascript("Boolean(document.querySelector('canvas')?.width)") {
                if (it == "true" && !isDestroyed) panel.alpha = 1f else revealPanel(attempt + 1)
            }
        }, 100L)
    }

    private fun refresh() {
        val now = System.currentTimeMillis()
        val state = store.read()
        val access = isNotificationAccessEnabled()
        val glyphReady = state.glyphConfirmedAtMillis > 0L
        val packages = store.selectedApps()
        val apps = packages.mapNotNull(::labelForPackage).sorted()
        val live = state.liveMinutes(now)?.takeIf { access && state.sourcePackage in packages }
        val demo = state.testMinutes(now)?.takeIf { live == null }
        val minutes = live ?: demo
        val screen = when {
            live != null -> Home.LIVE
            demo != null -> Home.DEMO
            apps.isEmpty() || !(access || getPreferences(MODE_PRIVATE).getBoolean("reviewedApps", false)) -> Home.APPS
            !access -> Home.ACCESS
            !glyphReady && !screenOnly -> Home.GLYPH
            else -> Home.WAITING
        }
        val setup = screen in setOf(Home.APPS, Home.ACCESS, Home.GLYPH)
        home.gravity = if (setup) Gravity.TOP else Gravity.CENTER
        step.visibility = visible(setup)
        waiting.visibility = visible(screen == Home.WAITING)
        eta.visibility = visible(minutes != null)
        skip.visibility = visible(screen == Home.GLYPH)
        endTest.visibility = visible(screen == Home.DEMO)
        watchedNames.text = "Watching " + if (apps.size <= 2) apps.joinToString(" and ")
            else apps.take(2).joinToString(", ") + " + ${apps.size - 2} more"
        when (screen) {
            Home.APPS -> setStep("Choose apps", "Pick the apps you want to watch for ETAs.",
                "Choose apps", ::chooseApps)
            Home.ACCESS -> setStep("Allow notification access",
                "Android needs this permission to read ETAs. Only the apps you choose are watched, and nothing leaves your phone.",
                "Continue", ::showNotificationAccessExplanation)
            Home.GLYPH -> setStep("Set up Glyph",
                "Choose ${getString(R.string.toy_name)} as your Always-on Glyph Toy to see the ETA when your phone is face down.",
                "Open Glyph setup", ::showGlyphToyInstructions)
            Home.WAITING -> Unit
            Home.LIVE, Home.DEMO -> {
                val count = requireNotNull(minutes)
                unit.text = if (count == 0) "ETA reached" else "min"
                unit.contentDescription = when (count) {
                    0 -> "Estimated time reached"
                    1 -> "1 minute remaining"
                    else -> "$count minutes remaining"
                }
                val source = labelForPackage(state.sourcePackage) ?: "Live ETA"
                val due = DateFormat.getTimeFormat(this).format(Date(state.etaAtMillis))
                detail.text = if (demo != null) "Test countdown"
                    else if (count == 0) source else "$source · Around $due"
                digits = count.toString()
                mode = if (demo != null) "demo" else "live"
                countText.text = digits
                syncPanel()
            }
        }
        if (page == Page.HOME && lastHome != screen) scroll.scrollTo(0, 0)
        lastHome = screen
        val brightness = store.glyphBrightnessPercent()
        glyphMatrix.showMinutes(minutes, brightness, store.restingGlyphFrame())
        if (!brightnessDragging && brightnessSeekBar.progress != brightness) {
            brightnessSeekBar.progress = brightness
        }
        updateBrightnessLabel(if (brightnessDragging) brightnessSeekBar.progress else brightness)
        notificationState.text = if (access) "Enabled" else "Required"
        (notificationState.parent as? View)?.stateDescription = notificationState.text
        glyphState.text = if (glyphReady) "Confirmed" else "Not set up"
        (glyphState.parent as? View)?.stateDescription = glyphState.text
        test.isEnabled = live == null
        test.alpha = if (live == null) 1f else 0.45f
        test.text = if (live != null) "Test unavailable during a live ETA"
            else if (demo != null) "Restart 7-minute test" else "Run 7-minute test"
        rawText.text = state.rawNotification.ifBlank { getString(R.string.no_payload) }
        restingGlyphStatus.text = getString(if (store.restingGlyphFrame() == null)
            R.string.resting_glyph_builtin else R.string.resting_glyph_imported)
    }

    private fun setStep(title: String, body: String, button: String, action: () -> Unit) {
        stepTitle.text = title
        stepBody.text = body
        next.text = button
        stepAction = action
    }

    private fun customGlyphCard() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(4), dp(16), dp(4), dp(18))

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
        setPadding(dp(4), dp(16), dp(4), dp(14))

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
            progressTintList = ColorStateList.valueOf(BLACK)
            progressBackgroundTintList = ColorStateList.valueOf(STROKE)
            thumbTintList = ColorStateList.valueOf(RED)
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
            .setMessage("Android grants access to notifications. Any Minute Now looks for ETAs only in the apps you select.\n\nIf Android says Restricted setting, open App info, tap ⋮ and Allow restricted settings, then return here.")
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
            .setTitle("Set up Glyph")
            .setMessage("In Glyph settings, choose " + getString(R.string.toy_name) + " as your Always-on Glyph Toy.")
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.open_glyph_toys) { _, _ ->
                openGlyphToySettings()
            }
            .show()
    }

    private fun chooseApps() {
        WatchedAppsPicker(this).show(store.selectedApps()) { selected ->
            store.setSelectedApps(selected)
            getPreferences(MODE_PRIVATE).edit().putBoolean("reviewedApps", true).apply()
            refresh()
        }
    }

    private fun labelForPackage(id: String): String? = runCatching {
        packageManager.getApplicationInfo(id, 0).loadLabel(packageManager).toString()
            .trim().takeUnless { it.isBlank() || it == id }
    }.getOrNull()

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
                .setMessage(R.string.glyph_settings_unavailable_message)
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

    private fun isNotificationAccessEnabled(): Boolean =
        Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners",
        ).orEmpty().split(':').any {
            ComponentName.unflattenFromString(it)?.packageName == packageName
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val BLACK = 0xFF101010.toInt()
        const val RED = 0xFFF2F2F2.toInt()
        const val MUTED = 0xFFB3B3B3.toInt()
        const val STROKE = 0xFF333333.toInt()
        const val ROW_PRESSED = 0xFF262626.toInt()
        const val FOREGROUND_REFRESH_MILLIS = 30_000L
        const val BRIGHTNESS_PERSIST_DELAY_MILLIS = 120L
        const val REQUEST_IMPORT_RESTING_GLYPH = 4107
        const val MAX_IMPORT_CHARACTERS = 256 * 1024
        const val GLYPH_TOY_PACKAGE = "com.nothing.thirdparty"
        val GLYPH_TOY_MANAGER = ComponentName(GLYPH_TOY_PACKAGE,
            "com.nothing.thirdparty.matrix.toys.manager.ToysManagerActivity")
    }
}
