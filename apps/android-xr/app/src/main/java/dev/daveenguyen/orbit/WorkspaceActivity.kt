package dev.daveenguyen.orbit

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Message
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.WebChromeClient
import android.webkit.PermissionRequest
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import org.json.JSONObject

class WorkspaceActivity : ComponentActivity() {
    private val prefs by lazy { getSharedPreferences("workspace", MODE_PRIVATE) }
    private lateinit var mainBrowser: WebView
    private lateinit var previewBrowser: WebView
    private lateinit var preview: LinearLayout
    private lateinit var previewSlot: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var status: TextView
    private lateinit var transcript: EditText
    private lateinit var mic: Button
    private lateinit var insert: Button
    private lateinit var spatial: SpatialWorkspace
    private lateinit var dictation: Dictation
    private var recording = false
    private var spatialActive = false
    private var previewVisible = false
    private var trustedOrigin: String? = null
    private var draftPage: String? = null
    private var beforeSpeech = ""
    private var pendingWebMicrophone: PermissionRequest? = null
    private var microphoneRequestedForWeb = false

    private val microphonePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val webRequest = pendingWebMicrophone
        val forWeb = microphoneRequestedForWeb
        microphoneRequestedForWeb = false
        pendingWebMicrophone = null
        if (forWeb) {
            if (webRequest != null) {
                if (granted && WorkspaceUrls.origin(webRequest.origin.toString()) == trustedOrigin) {
                    webRequest.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                } else webRequest.deny()
            }
        } else if (granted) beginDictation()
        if (!granted) status.text = "Microphone permission denied. You can enable it in Android Settings → Apps → Orbit Workspace."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        trustedOrigin = prefs.getString("origin", null)
        draftPage = prefs.getString("draftPage", null)
        val root = column()
        root.setPadding(dp(12), dp(12), dp(12), dp(8))
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
            view.setPadding(dp(12) + bars.left, dp(12) + bars.top, dp(12) + bars.right, dp(8) + bars.bottom)
            insets
        }
        root.addView(label("ORBIT  /  WORKSPACE", 20f))
        root.addView(toolbar(
            "Connect" to { urlDialog(false) },
            "Spatial" to { spatial.enter() },
            "Single window" to { spatial.home() },
            "Reset panels" to { if (spatialActive) spatial.reset() },
            "Preview" to { urlDialog(true) },
            "Show / hide preview" to { previewVisible = !previewVisible; updatePreview() },
            "Reload" to { mainBrowser.reload() },
        ))
        status = label("Connect using a T3 pairing URL reachable from your glasses. This is an unofficial client.", 14f)
        root.addView(status)

        body = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        mainBrowser = browser(false)
        body.addView(mainBrowser, LinearLayout.LayoutParams(0, -1, 1f))
        preview = column()
        preview.addView(label("PREVIEW / REFERENCE", 18f))
        preview.addView(toolbar(
            "Open URL" to { urlDialog(true) },
            "Back" to { if (previewBrowser.canGoBack()) previewBrowser.goBack() },
            "Reload" to { previewBrowser.reload() },
        ))
        previewSlot = column()
        previewBrowser = browser(true)
        previewSlot.addView(previewBrowser, LinearLayout.LayoutParams(-1, -1))
        preview.addView(previewSlot, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f))

        transcript = EditText(this).apply {
            hint = "Dictated draft — review here, then insert into chat"
            setText(prefs.getString("draft", ""))
            textSize = 18f
            minLines = 2
            maxLines = 4
            isSingleLine = false
            showSoftInputOnFocus = false
            contentDescription = "Dictated draft"
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    prefs.edit().putString("draft", s.toString()).apply()
                }
                override fun afterTextChanged(s: Editable?) = Unit
            })
        }
        root.addView(transcript, LinearLayout.LayoutParams(-1, -2))
        val controls = LinearLayout(this)
        mic = button("Dictate") {
            if (recording) dictation.stop()
            else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) beginDictation()
            else microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
        }
        insert = button("Insert into chat") { insertDraft() }
        controls.addView(mic)
        controls.addView(insert)
        controls.addView(button("Type") {
            transcript.showSoftInputOnFocus = true
            transcript.requestFocus()
            getSystemService(InputMethodManager::class.java).showSoftInput(transcript, InputMethodManager.SHOW_IMPLICIT)
        })
        controls.addView(button("Discard") {
            dictation.cancel()
            transcript.setText("")
            draftPage = null
            prefs.edit().remove("draftPage").apply()
        })
        root.addView(HorizontalScrollView(this).apply { addView(controls) })
        root.addView(label("Dictation uses your Android speech service, which may use the network. Insert never sends a message.", 12f))
        setContentView(root)
        root.isFocusableInTouchMode = true
        root.requestFocus()

        dictation = Dictation(this, { words ->
            transcript.setText(listOf(beforeSpeech, words).filter { it.isNotBlank() }.joinToString(" "))
        }, { active, message ->
            recording = active
            mic.text = if (active) "Stop" else "Dictate"
            insert.isEnabled = !active
            transcript.isEnabled = !active
            status.text = message
        })
        spatial = SpatialWorkspace(this, preview) { active, message ->
            spatialActive = active
            status.text = message
            updatePreview()
        }
        if (savedInstanceState == null || mainBrowser.restoreState(savedInstanceState) == null) {
            trustedOrigin?.let(mainBrowser::loadUrl)
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    recording -> dictation.cancel()
                    mainBrowser.canGoBack() -> mainBrowser.goBack()
                    spatialActive -> spatial.home()
                    else -> finish()
                }
            }
        })
    }

    private fun beginDictation() {
        beforeSpeech = transcript.text.toString()
        draftPage = mainBrowser.url
        prefs.edit().putString("draftPage", draftPage).apply()
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(transcript.windowToken, 0)
        transcript.showSoftInputOnFocus = false
        dictation.start()
    }

    private fun insertDraft() {
        val text = transcript.text.toString().trim()
        if (text.isEmpty()) return
        val page = mainBrowser.url
        if (trustedOrigin == null || WorkspaceUrls.origin(page.orEmpty()) != trustedOrigin) {
            status.text = "Open your connected T3 conversation before inserting a draft."
            return
        }
        if (draftPage != null && draftPage != page) {
            status.text = "The conversation changed. Return to the conversation where you started dictating; your draft is kept."
            return
        }
        val quoted = JSONObject.quote(text)
        val expectedPage = JSONObject.quote(page)
        insert.isEnabled = false
        mic.isEnabled = false
        transcript.isEnabled = false
        mainBrowser.evaluateJavascript("""
            (() => {
                if (location.href !== $expectedPage) return false;
                const editors = [...document.querySelectorAll('[data-testid="composer-editor"][contenteditable="true"]')]
                    .filter(e => e.getClientRects().length && e.getAttribute('aria-disabled') !== 'true'
                        && e.getAttribute('aria-readonly') !== 'true' && e.getAttribute('data-workspace-unavailable') !== 'true');
                if (editors.length !== 1) return false;
                const editor = editors[0];
                const inputMode = editor.getAttribute('inputmode');
                editor.setAttribute('inputmode', 'none');
                editor.focus({preventScroll:true});
                const range = document.createRange();
                range.selectNodeContents(editor); range.collapse(false);
                const selection = window.getSelection();
                selection.removeAllRanges(); selection.addRange(range);
                const ok = document.execCommand('insertText', false, (editor.innerText.trim() ? '\n' : '') + $quoted);
                editor.blur();
                if (inputMode === null) editor.removeAttribute('inputmode'); else editor.setAttribute('inputmode', inputMode);
                return ok;
            })()
        """.trimIndent()) { result ->
            insert.isEnabled = !recording
            mic.isEnabled = true
            transcript.isEnabled = !recording
            if (result == "true") {
                transcript.setText("")
                draftPage = null
                prefs.edit().remove("draftPage").apply()
                status.text = "Inserted into the chat draft. Review it there and tap Send when ready."
            } else {
                status.text = "Open one conversation with an editable composer, then retry. Your draft is kept."
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun browser(isPreview: Boolean): WebView = WebView(this).apply {
        setBackgroundColor(Color.rgb(17, 26, 37))
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.mediaPlaybackRequiresUserGesture = true
        settings.setSupportMultipleWindows(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        webViewClient = object : WebViewClient() {
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame && !recording) status.text = "Page could not load. Check the glasses' network connection and the server address."
            }
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (WorkspaceUrls.parse(url) == null) {
                    status.text = "This link needs another app. Open an HTTP or HTTPS page here."
                    return true
                }
                if (!isPreview && request.isForMainFrame && request.hasGesture() && WorkspaceUrls.origin(url) != trustedOrigin) {
                    openPreview(url)
                    return true
                }
                return false
            }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    if (isPreview || recording || WorkspaceUrls.origin(request.origin.toString()) != trustedOrigin ||
                        PermissionRequest.RESOURCE_AUDIO_CAPTURE !in request.resources) {
                        request.deny()
                    } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        request.grant(arrayOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE))
                    } else if (pendingWebMicrophone == null) {
                        pendingWebMicrophone = request
                        microphoneRequestedForWeb = true
                        microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                    } else request.deny()
                }
            }

            override fun onPermissionRequestCanceled(request: PermissionRequest) {
                if (pendingWebMicrophone === request) pendingWebMicrophone = null
            }

            override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
                if (!isUserGesture) return false
                val next = browser(true)
                previewSlot.removeAllViews()
                previewBrowser.destroy()
                previewBrowser = next
                previewSlot.addView(next, LinearLayout.LayoutParams(-1, -1))
                previewVisible = true
                updatePreview()
                (resultMsg.obj as WebView.WebViewTransport).webView = next
                resultMsg.sendToTarget()
                return true
            }
        }
    }

    private fun openPreview(url: String) {
        previewBrowser.loadUrl(url)
        previewVisible = true
        updatePreview()
    }

    private fun updatePreview() {
        if (spatialActive) return
        (preview.parent as? ViewGroup)?.removeView(preview)
        if (previewVisible) body.addView(preview, LinearLayout.LayoutParams(0, -1, 1f))
    }

    private fun urlDialog(reference: Boolean) {
        val content = column()
        val url = EditText(this).apply {
            hint = if (reference) "https://preview.example" else "Paste your full T3 pairing URL"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
            setSingleLine()
        }
        content.addView(url)
        content.addView(button("Paste link") {
            val clip = getSystemService(ClipboardManager::class.java).primaryClip
            url.setText(clip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty())
        })
        content.addView(label(if (reference) "Use an address reachable from the glasses. localhost refers to the glasses, not your computer." else "Use your existing server's browser pairing link. The server must be reachable from your glasses (for example over Tailscale).", 14f))
        val dialog = AlertDialog.Builder(this).setTitle(if (reference) "Open preview / reference" else "Connect to T3")
            .setView(content).setNegativeButton("Cancel", null).setPositiveButton("Open", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = url.text.toString().trim()
                val origin = WorkspaceUrls.origin(value)
                if (origin == null) { url.error = "Enter a full http:// or https:// URL"; return@setOnClickListener }
                if (reference) openPreview(value) else {
                    trustedOrigin = origin
                    // Pairing secrets live in the one-time URL, never in our saved connection URL.
                    prefs.edit().putString("origin", origin).apply()
                    mainBrowser.loadUrl(value)
                }
                dialog.dismiss()
            }
        }
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        dialog.show()
    }

    private fun column() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(Color.rgb(17, 26, 37))
    }
    private fun label(value: String, size: Float) = TextView(this).apply {
        text = value; textSize = size; setTextColor(Color.rgb(222, 232, 239)); setPadding(dp(8), dp(6), dp(8), dp(6))
    }
    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value; isAllCaps = false; minHeight = dp(56); setOnClickListener { action() }
    }
    private fun toolbar(vararg actions: Pair<String, () -> Unit>) = HorizontalScrollView(this).apply {
        addView(LinearLayout(this@WorkspaceActivity).apply { actions.forEach { (label, action) -> addView(button(label, action)) } })
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onSaveInstanceState(outState: Bundle) {
        mainBrowser.saveState(outState)
        super.onSaveInstanceState(outState)
    }
    override fun onPause() {
        if (recording) dictation.cancel()
        mainBrowser.onPause()
        previewBrowser.onPause()
        super.onPause()
    }
    override fun onResume() {
        super.onResume()
        if (::mainBrowser.isInitialized) mainBrowser.onResume()
        if (::previewBrowser.isInitialized) previewBrowser.onResume()
    }
    override fun onDestroy() {
        pendingWebMicrophone?.deny()
        pendingWebMicrophone = null
        dictation.close()
        spatial.close()
        mainBrowser.destroy()
        previewBrowser.destroy()
        super.onDestroy()
    }
}
