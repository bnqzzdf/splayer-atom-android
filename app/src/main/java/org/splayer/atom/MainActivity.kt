package org.splayer.atom

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.ViewConfiguration
import android.view.Window
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.*
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import kotlin.math.abs
import android.window.OnBackInvokedDispatcher

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("atom", MODE_PRIVATE) }
    private val server get() = prefs.getString("server", null)
    private lateinit var root: FrameLayout
    private var page: WebView? = null
    private var dialog: AlertDialog? = null
    private var failed = false
    private var topInset = 0

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        // Android 15 enforces edge-to-edge for target SDK 35.
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 35) window.setDecorFitsSystemWindows(false)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        root = FrameLayout(this)
        setContentView(root)
        root.setOnApplyWindowInsetsListener { view, insets ->
            val safe = insets.getInsets(WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
            val top = maxOf(safe.top, insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top)
            val gestures = insets.getInsets(WindowInsets.Type.mandatorySystemGestures())
            if (topInset != top) {
                topInset = top
                page?.let { applyTopInset(it) }
            }
            view.setPadding(maxOf(safe.left, gestures.left), 0,
                maxOf(safe.right, gestures.right), maxOf(safe.bottom, gestures.bottom))
            WindowInsets.CONSUMED
        }
        if (Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, ::back
            )
        }
        if (server != null) connect(state?.getBundle("history"))
        if (server == null || intent.action == CONFIGURE) {
            configure()
        } else if (!prefs.getBoolean("shownServerHint", false)) {
            Toast.makeText(this, R.string.server_gesture, Toast.LENGTH_LONG).show()
            prefs.edit().putBoolean("shownServerHint", true).apply()
        }
        intent.action = Intent.ACTION_MAIN
    }

    private var press: MotionEvent? = null
    private val slop by lazy { ViewConfiguration.get(this).scaledTouchSlop }
    private val openServer = Runnable {
        val down = press ?: return@Runnable
        press = null
        // End the web gesture so lifting the finger cannot activate a page control.
        down.action = MotionEvent.ACTION_CANCEL
        super.dispatchTouchEvent(down)
        down.recycle()
        if (hasWindowFocus() && !failed && dialog?.isShowing != true) configure()
    }

    private fun cancelPress() {
        if (press == null) return
        root.removeCallbacks(openServer)
        press?.recycle()
        press = null
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelPress()
                val density = resources.displayMetrics.density
                if (page != null && !failed && abs(event.x - root.width / 2f) <= 60 * density &&
                    event.y <= topInset + 64 * density
                ) {
                    press = MotionEvent.obtain(event)
                    root.postDelayed(openServer, 2000L)
                }
            }
            MotionEvent.ACTION_MOVE -> press?.let {
                if (abs(event.x - it.x) > slop || abs(event.y - it.y) > slop) cancelPress()
            }
            else -> cancelPress()
        }
        if (event.actionMasked == MotionEvent.ACTION_UP) scheduleContrast()
        return super.dispatchTouchEvent(event)
    }

    override fun onNewIntent(newIntent: Intent) {
        super.onNewIntent(newIntent)
        if (newIntent.action == CONFIGURE) configure()
    }

    // A focused dialog owns a separate window and can bring the system bars back.
    private fun AlertDialog.Builder.showImmersive(): AlertDialog = show().also { alert ->
        alert.window?.let { immerse(it) }
    }

    private fun immerse(target: Window = dialog?.takeIf { it.isShowing }?.window ?: window) {
        target.insetsController?.apply {
            systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            show(WindowInsets.Type.statusBars())
            hide(WindowInsets.Type.navigationBars())
        }
    }

    // Sample the app window after theme or player transitions, never the system icons.
    private val updateContrast = Runnable {
        val web = page ?: return@Runnable
        if (!hasWindowFocus() || failed || !web.isAttachedToWindow) return@Runnable
        web.postVisualStateCallback(0, object : WebView.VisualStateCallback() {
            override fun onComplete(requestId: Long) {
                if (web !== page || !web.isAttachedToWindow) return
                // PixelCopy reads the last committed frame, not the pending WebView draw.
                web.viewTreeObserver.registerFrameCommitCallback { web.post { sampleStatusBar() } }
                web.invalidate()
            }
        })
    }

    private fun sampleStatusBar() {
        if (!hasWindowFocus() || failed || page == null || topInset <= 0 || root.width < 8 || !root.isAttachedToWindow) return
        val strip = Bitmap.createBitmap(8, 1, Bitmap.Config.ARGB_8888)
        val sample = Rect(root.width / 8, 0, root.width * 7 / 8, topInset)
        PixelCopy.request(window, sample, strip, { result ->
            if (result == PixelCopy.SUCCESS && hasWindowFocus() && !isDestroyed) {
                val light = (0 until strip.width).count { Color.luminance(strip.getPixel(it, 0)) > 0.18f }
                val mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                window.insetsController?.setSystemBarsAppearance(if (light >= 4) mask else 0, mask)
            }
            strip.recycle()
        }, root.handler)
    }

    private fun scheduleContrast() {
        root.removeCallbacks(updateContrast)
        root.postDelayed(updateContrast, 350)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            immerse()
            scheduleContrast()
        } else cancelPress()
    }

    override fun onConfigurationChanged(config: Configuration) {
        super.onConfigurationChanged(config)
        cancelPress()
        root.requestApplyInsets()
        scheduleContrast()
        immerse()
    }

    override fun onResume() {
        super.onResume()
        page?.onResume()
        immerse()
    }

    override fun onPause() {
        cancelPress()
        root.removeCallbacks(updateContrast)
        page?.onPause()
        super.onPause()
    }

    override fun onSaveInstanceState(out: Bundle) {
        super.onSaveInstanceState(out)
        if (!failed) page?.let { web ->
            val history = Bundle()
            if (web.saveState(history) != null) out.putBundle("history", history)
        }
    }

    override fun onDestroy() {
        dialog?.dismiss()
        releasePage()
        super.onDestroy()
    }

    private fun releasePage() {
        val old = page ?: return
        page = null
        root.removeView(old)
        old.destroy()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun connect(history: Bundle? = null) {
        val address = server ?: return
        releasePage()
        failed = false
        val web = WebView(this)
        // Avoid a text-selection menu competing with the server shortcut.
        web.setOnLongClickListener { press != null }
        page = web
        root.addView(web)
        CookieManager.getInstance().setAcceptCookie(true)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowContentAccess = false
            allowFileAccess = false
        }
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                if (view !== page) return
                if (topInset > 0) applyTopInset(view)
                scheduleContrast()
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                request.url.scheme !in listOf("http", "https")

            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) fail(view)
            }

            override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame) fail(view)
            }
        }
        if (history == null || web.restoreState(history) == null) web.loadUrl(address)
    }

    private fun fail(view: WebView) {
        if (view !== page || failed || isFinishing) return
        failed = true
        view.visibility = WebView.INVISIBLE
        if (dialog?.isShowing != true) showError()
    }

    private fun showError() {
        dialog = AlertDialog.Builder(this)
            .setTitle(R.string.error)
            .setPositiveButton(R.string.retry) { _, _ -> connect() }
            .setNeutralButton(R.string.change) { _, _ -> configure() }
            .setOnCancelListener { finish() }
            .showImmersive()
    }

    private fun configure() {
        dialog?.dismiss()
        val field = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
            setHint(R.string.hint)
            setText(server)
            selectAll()
        }
        val editor = AlertDialog.Builder(this)
            .setTitle(R.string.server)
            .setMessage(R.string.server_gesture)
            .setView(field)
            .setPositiveButton(R.string.connect, null)
            .setNegativeButton(android.R.string.cancel) { d, _ -> d.cancel() }
            .setOnCancelListener {
                if (server == null) finish() else if (failed) showError()
            }
            .showImmersive()
        dialog = editor
        editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val address = serverAddress(field.text.toString())
            if (address == null) {
                field.error = getString(R.string.invalid)
            } else {
                prefs.edit().putString("server", address).putBoolean("shownServerHint", true).apply()
                editor.dismiss()
                connect()
            }
        }
    }

    @Deprecated("Android 11–12 fallback")
    override fun onBackPressed() = back()

    // Extend Atom's own background behind the transparent status bar, keeping controls below it.
    private fun applyTopInset(web: WebView) {
        web.evaluateJavascript("""
            (() => {
              const id = 'atom-android-insets';
              let style = document.getElementById(id);
              if (!$topInset) { style?.remove(); return; }
              if (!document.head) return;
              if (!style) {
                style = document.createElement('style');
                style.id = id;
                document.head.appendChild(style);
              }
              const top = ($topInset / window.devicePixelRatio) + 'px';
              style.textContent = `
                :root { --atom-cutout: ${'$'}{top}; }
                .bg-app.fixed.inset-0, .fixed.inset-0.text-cover > .app-drag-region,
                [role="dialog"].fixed.top-0.bottom-0 { padding-top: var(--atom-cutout) !important; }
                .fixed.inset-0.text-cover > .app-drag-region { height: calc(3.5rem + var(--atom-cutout)); }
                [role="dialog"].fixed:not(.top-0) {
                  max-height: calc(100vh - 2 * var(--atom-cutout)) !important;
                }`;
            })()
        """.trimIndent(), null)
    }

    private fun back() {
        val web = page ?: return
        if (failed || dialog?.isShowing == true) return
        // Atom's Reka overlays and expanded player do not create history entries.
        web.evaluateJavascript("""
            (() => {
              const layers = document.querySelectorAll(
                '[role="dialog"],[role="alertdialog"],[role="menu"],[role="listbox"]'
              );
              const layer = Array.from(layers).reverse().find(el => el.getClientRects().length);
              if (layer) {
                if (layer.dataset.state !== 'closed') {
                  const target = layer.contains(document.activeElement) ? document.activeElement : layer;
                  target.dispatchEvent(new KeyboardEvent('keydown', {
                    key: 'Escape', code: 'Escape', bubbles: true, cancelable: true
                  }));
                }
                return true;
              }
              if (document.fullscreenElement) {
                document.exitFullscreen();
                return true;
              }
              const player = document.querySelector('.fixed.inset-0.text-cover > .app-drag-region');
              if (!player) return false;
              player.querySelector('.app-no-drag button[class~="md:hidden"]')?.click();
              return true;
            })()
        """.trimIndent()) { handled ->
            scheduleContrast()
            if (handled == "false" && web === page && !failed && web.canGoBack()) web.goBack()
        }
    }

    private companion object {
        const val CONFIGURE = "org.splayer.atom.CONFIGURE"
    }
}
