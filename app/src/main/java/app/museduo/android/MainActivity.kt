package app.museduo.android

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.File

/**
 * MuseDuo for Android: single-screen multi-account shell around muse.ai.
 * One account full-screen at a time; the bottom avatar bar switches
 * instantly. Each account gets its own AndroidX WebKit WebView profile
 * (isolated cookies/storage) when the device WebView supports MULTI_PROFILE.
 * The app never sees or stores passwords and sends no telemetry.
 */
class MainActivity : Activity() {

    private val prefs by lazy { getSharedPreferences("museduo", MODE_PRIVATE) }
    private var accounts: List<Account> = emptyList()
    private var activeId: String? = null

    private val webViews = mutableMapOf<String, WebView>()
    private val profiles = mutableMapOf<String, Profile>()
    private val keepAlive = LruKeepAlive(capacity = 3)

    private lateinit var container: FrameLayout
    private lateinit var emptyState: View
    private lateinit var avatarRow: LinearLayout
    private lateinit var banner: TextView

    private var popupView: WebView? = null
    private var popupOverlay: View? = null

    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var cameraImageUri: Uri? = null
    private var pendingPermissionRequest: PermissionRequest? = null

    private val multiProfileSupported: Boolean by lazy {
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    }

    private val nightMode: Boolean
        get() = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    // ------------------------------------------------------------------ UI

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        accounts = AccountCodec.decode(prefs.getString(KEY_ACCOUNTS, null))
        activeId = prefs.getString(KEY_ACTIVE, null)
            ?.takeIf { id -> accounts.any { it.id == id } }
            ?: accounts.firstOrNull()?.id

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (nightMode) Color.BLACK else Color.WHITE)
        }

        banner = TextView(this).apply {
            text = getString(R.string.isolation_unavailable)
            textSize = 13f
            setTextColor(Color.rgb(0x7A, 0x4A, 0x00))
            setBackgroundColor(Color.rgb(0xFF, 0xF3, 0xCD))
            setPadding(dp(12), dp(8), dp(12), dp(8))
            visibility = if (multiProfileSupported) View.GONE else View.VISIBLE
        }
        root.addView(banner)

        container = FrameLayout(this)
        root.addView(
            container,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f),
        )

        emptyState = buildEmptyState()
        container.addView(
            emptyState,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        val barScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setBackgroundColor(if (nightMode) Color.rgb(0x1C, 0x1C, 0x1E) else Color.rgb(0xF7, 0xF7, 0xF7))
        }
        avatarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        barScroll.addView(avatarRow)
        root.addView(barScroll)

        setContentView(root)
        refreshAvatarBar()
        activeId?.let { showAccount(it) }
        updateEmptyState()
    }

    private fun buildEmptyState(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(32), dp(48), dp(32), dp(32))
        }
        column.addView(ImageView(this).apply {
            setImageResource(R.drawable.ic_launcher_foreground)
            layoutParams = LinearLayout.LayoutParams(dp(160), dp(160))
        })
        column.addView(TextView(this).apply {
            text = getString(R.string.empty_title)
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(if (nightMode) Color.WHITE else Color.BLACK)
            setPadding(0, dp(16), 0, dp(8))
        })
        column.addView(TextView(this).apply {
            text = getString(R.string.empty_body)
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(if (nightMode) Color.LTGRAY else Color.DKGRAY)
        })
        column.addView(Button(this).apply {
            text = getString(R.string.add_account)
            setOnClickListener { promptAddAccount() }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(24) }
        })
        return ScrollView(this).apply { addView(column) }
    }

    private fun updateEmptyState() {
        emptyState.visibility = if (accounts.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun refreshAvatarBar() {
        avatarRow.removeAllViews()
        for (account in accounts) {
            avatarRow.addView(buildAvatar(account))
        }
        // Add-account button stays visible even when accounts exist, so adding
        // a second account works while a WebView is on screen.
        val add = TextView(this).apply {
            text = getString(R.string.add)
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(if (nightMode) Color.WHITE else Color.DKGRAY)
            background = circleDrawable(Color.TRANSPARENT, ringColor(), dp(1))
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                marginStart = dp(4); marginEnd = dp(4)
            }
            setOnClickListener { promptAddAccount() }
        }
        val addColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(add)
            addView(avatarLabel(getString(R.string.add_account)))
        }
        avatarRow.addView(addColumn)
    }

    private fun avatarLabel(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 11f
        maxLines = 1
        gravity = Gravity.CENTER
        setTextColor(if (nightMode) Color.LTGRAY else Color.DKGRAY)
        layoutParams = LinearLayout.LayoutParams(dp(64), ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun buildAvatar(account: Account): View {
        val selected = account.id == activeId
        val circle = TextView(this).apply {
            text = account.name.trim().firstOrNull()?.uppercase() ?: "?"
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = circleDrawable(
                PALETTE[account.colorIndex.mod(PALETTE.size)],
                if (selected) ringColor() else Color.TRANSPARENT,
                if (selected) dp(3) else 0,
            )
            alpha = if (selected) 1f else 0.55f
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                marginStart = dp(4); marginEnd = dp(4)
            }
            setOnClickListener { showAccount(account.id) }
            setOnLongClickListener { showAccountMenu(account); true }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            addView(circle)
            addView(avatarLabel(account.name))
        }
    }

    private fun ringColor(): Int = if (nightMode) Color.WHITE else Color.BLACK

    private fun circleDrawable(fill: Int, stroke: Int, strokeWidth: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(fill)
            if (strokeWidth > 0) setStroke(strokeWidth, stroke)
        }

    // ------------------------------------------------------------- accounts

    private fun persist() {
        prefs.edit()
            .putString(KEY_ACCOUNTS, AccountCodec.encode(accounts))
            .putString(KEY_ACTIVE, activeId)
            .apply()
    }

    private fun promptAddAccount() {
        val input = EditText(this).apply {
            hint = getString(R.string.account_name_hint)
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.add_account)
            .setView(input)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ ->
                val name = input.text.toString().trim().ifBlank {
                    getString(R.string.account_default_name, accounts.size + 1)
                }
                val account = AccountOps.newAccount(name, accounts)
                accounts = accounts + account
                persist()
                refreshAvatarBar()
                updateEmptyState()
                showAccount(account.id)
            }
            .show()
    }

    private fun showAccountMenu(account: Account) {
        val items = arrayOf(
            getString(R.string.rename),
            getString(R.string.change_color),
            getString(R.string.move_left),
            getString(R.string.move_right),
            getString(R.string.delete_account),
        )
        AlertDialog.Builder(this)
            .setTitle(account.name)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> promptRename(account)
                    1 -> promptColor(account)
                    2 -> { accounts = AccountOps.move(accounts, account.id, -1); persist(); refreshAvatarBar() }
                    3 -> { accounts = AccountOps.move(accounts, account.id, +1); persist(); refreshAvatarBar() }
                    4 -> promptDelete(account)
                }
            }
            .show()
    }

    private fun promptRename(account: Account) {
        val input = EditText(this).apply {
            setText(account.name)
            setSelection(account.name.length)
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.rename)
            .setView(input)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) {
                    accounts = AccountOps.rename(accounts, account.id, name)
                    persist(); refreshAvatarBar()
                }
            }
            .show()
    }

    private fun promptColor(account: Account) {
        val grid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        var dialog: AlertDialog? = null
        for (rowStart in PALETTE.indices step 4) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for (i in rowStart until minOf(rowStart + 4, PALETTE.size)) {
                row.addView(View(this).apply {
                    background = circleDrawable(PALETTE[i], Color.TRANSPARENT, 0)
                    layoutParams = LinearLayout.LayoutParams(dp(52), dp(52)).apply {
                        setMargins(dp(6), dp(6), dp(6), dp(6))
                    }
                    setOnClickListener {
                        accounts = AccountOps.recolor(accounts, account.id, i)
                        persist(); refreshAvatarBar(); dialog?.dismiss()
                    }
                })
            }
            grid.addView(row)
        }
        dialog = AlertDialog.Builder(this)
            .setTitle(R.string.change_color)
            .setView(grid)
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun promptDelete(account: Account) {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.delete_confirm_title, account.name))
            .setMessage(R.string.delete_confirm_body)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ -> deleteAccount(account) }
            .show()
    }

    private fun deleteAccount(account: Account) {
        val nextActive = AccountOps.activeAfterRemoval(accounts, account.id, activeId)
        destroyWebView(account.id)
        keepAlive.forget(account.id)
        accounts = AccountOps.remove(accounts, account.id)
        activeId = nextActive
        persist()
        refreshAvatarBar()
        updateEmptyState()
        // Clear the account's on-disk sign-in data. The profile can only be
        // deleted once no WebView uses it, hence the short delay + retry.
        if (multiProfileSupported) {
            profiles.remove(account.id)
            val handler = Handler(Looper.getMainLooper())
            var attempts = 0
            fun tryDelete() {
                val deleted = runCatching {
                    ProfileStore.getInstance().deleteProfile(account.profileName)
                }.getOrDefault(false)
                if (!deleted && ++attempts < 5) handler.postDelayed({ tryDelete() }, 400)
            }
            handler.postDelayed({ tryDelete() }, 200)
        }
        nextActive?.let { showAccount(it) }
    }

    // -------------------------------------------------------------- webview

    private fun showAccount(id: String) {
        val account = accounts.firstOrNull { it.id == id } ?: return
        activeId = id
        persist()
        val webView = webViews[id] ?: createWebView(account).also { webViews[id] = it }
        for ((otherId, other) in webViews) {
            other.visibility = if (otherId == id) View.VISIBLE else View.GONE
        }
        webView.bringToFront()
        for (evictedId in keepAlive.touch(id)) {
            if (evictedId != id) destroyWebView(evictedId)
        }
        refreshAvatarBar()
        updateEmptyState()
    }

    private fun destroyWebView(id: String) {
        val webView = webViews.remove(id) ?: return
        if (popupView != null) closePopup()
        container.removeView(webView)
        webView.stopLoading()
        webView.webChromeClient = null
        webView.webViewClient = WebViewClient()
        webView.destroy()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(account: Account): WebView {
        val webView = WebView(this)
        if (multiProfileSupported) {
            val profile = ProfileStore.getInstance().getOrCreateProfile(account.profileName)
            profiles[account.id] = profile
            // Profile must be set before any navigation.
            WebViewCompat.setProfile(webView, account.profileName)
        }
        configureWebView(webView, account)
        container.addView(
            webView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        webView.loadUrl(HOME_URL)
        return webView
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView(webView: WebView, account: Account) {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = true
            allowFileAccess = false
            allowContentAccess = true
            // Honest default WebView user agent; never spoofed.
        }
        webView.webViewClient = AccountWebViewClient()
        webView.webChromeClient = AccountChromeClient(account)
        webView.setDownloadListener(DownloadListener { url, userAgent, disposition, mime, _ ->
            startDownload(account, url, userAgent, disposition, mime)
        })
    }

    private inner class AccountWebViewClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest,
        ): Boolean {
            val url = request.url.toString()
            return when (UrlPolicy.decide(url)) {
                UrlPolicy.Decision.IN_APP -> false
                UrlPolicy.Decision.EXTERNAL_BROWSER -> { openExternal(url); true }
                UrlPolicy.Decision.EXTERNAL_APP -> { openExternal(url); true }
                UrlPolicy.Decision.BLOCK -> true
            }
        }
    }

    private inner class AccountChromeClient(
        private val account: Account,
    ) : WebChromeClient() {

        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message,
        ): Boolean {
            // Sign-in popups open in the same account profile so the login
            // state lands back in this account only.
            val popup = WebView(this@MainActivity)
            if (multiProfileSupported) {
                WebViewCompat.setProfile(popup, account.profileName)
            }
            configureWebView(popup, account)

            val overlay = FrameLayout(this@MainActivity).apply {
                setBackgroundColor(Color.WHITE)
                addView(
                    popup,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ),
                )
                addView(Button(this@MainActivity).apply {
                    text = "✕"
                    setOnClickListener { closePopup() }
                    layoutParams = FrameLayout.LayoutParams(dp(52), dp(52)).apply {
                        gravity = Gravity.TOP or Gravity.END
                    }
                })
            }
            container.addView(
                overlay,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
            popupView = popup
            popupOverlay = overlay
            val transport = resultMsg.obj as WebView.WebViewTransport
            transport.webView = popup
            resultMsg.sendToTarget()
            return true
        }

        override fun onCloseWindow(window: WebView) {
            closePopup()
        }

        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams,
        ): Boolean {
            fileChooserCallback?.onReceiveValue(null)
            fileChooserCallback = filePathCallback
            val accept = fileChooserParams.acceptTypes.filter { it.isNotBlank() }
            val wantsImage = accept.isEmpty() || accept.any {
                it.startsWith("image/") || it == "*/*"
            }
            val contentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = if (accept.size == 1) accept[0] else "*/*"
                if (accept.size > 1) putExtra(Intent.EXTRA_MIME_TYPES, accept.toTypedArray())
                if (fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }
            }
            val chooser = Intent.createChooser(contentIntent, null)
            if (wantsImage) {
                cameraIntent()?.let { chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(it)) }
            }
            return try {
                @Suppress("DEPRECATION")
                startActivityForResult(chooser, REQUEST_FILE_CHOOSER)
                true
            } catch (e: ActivityNotFoundException) {
                fileChooserCallback = null
                false
            }
        }

        override fun onPermissionRequest(request: PermissionRequest) {
            val wanted = request.resources.toList()
            val androidPermissions = mutableListOf<String>()
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE in wanted &&
                ContextCompat.checkSelfPermission(
                    this@MainActivity, Manifest.permission.RECORD_AUDIO,
                ) != PackageManager.PERMISSION_GRANTED
            ) androidPermissions.add(Manifest.permission.RECORD_AUDIO)
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE in wanted &&
                ContextCompat.checkSelfPermission(
                    this@MainActivity, Manifest.permission.CAMERA,
                ) != PackageManager.PERMISSION_GRANTED
            ) androidPermissions.add(Manifest.permission.CAMERA)

            if (androidPermissions.isEmpty()) {
                grantWebPermissions(request)
            } else {
                pendingPermissionRequest?.deny()
                pendingPermissionRequest = request
                requestPermissions(androidPermissions.toTypedArray(), REQUEST_WEB_PERMISSION)
            }
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String,
            callback: GeolocationPermissions.Callback,
        ) {
            callback.invoke(origin, false, false)
        }
    }

    private fun grantWebPermissions(request: PermissionRequest) {
        val granted = request.resources.filter { resource ->
            when (resource) {
                PermissionRequest.RESOURCE_AUDIO_CAPTURE ->
                    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                        PackageManager.PERMISSION_GRANTED
                PermissionRequest.RESOURCE_VIDEO_CAPTURE ->
                    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                        PackageManager.PERMISSION_GRANTED
                else -> false
            }
        }.toTypedArray()
        if (granted.isEmpty()) request.deny() else request.grant(granted)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_WEB_PERMISSION) {
            val request = pendingPermissionRequest
            pendingPermissionRequest = null
            if (request != null) {
                if (grantResults.any { it != PackageManager.PERMISSION_GRANTED }) {
                    Toast.makeText(this, R.string.mic_denied, Toast.LENGTH_SHORT).show()
                }
                grantWebPermissions(request)
            }
        }
    }

    private fun cameraIntent(): Intent? {
        val dir = File(cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "capture-${System.currentTimeMillis()}.jpg")
        val uri = runCatching {
            FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        }.getOrNull() ?: return null
        cameraImageUri = uri
        return Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, uri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_FILE_CHOOSER) return
        val callback = fileChooserCallback ?: return
        fileChooserCallback = null
        if (resultCode != RESULT_OK) {
            callback.onReceiveValue(null)
            return
        }
        val uris = mutableListOf<Uri>()
        data?.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { uris.add(it) }
        }
        data?.data?.let { if (uris.isEmpty()) uris.add(it) }
        if (uris.isEmpty()) cameraImageUri?.let { uris.add(it) }
        callback.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
    }

    private fun closePopup() {
        popupOverlay?.let { container.removeView(it) }
        popupView?.destroy()
        popupView = null
        popupOverlay = null
    }

    private fun startDownload(
        account: Account,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
    ) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            // blob:/data: downloads cannot go through DownloadManager.
            Toast.makeText(this, R.string.download_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
        val request = DownloadManager.Request(Uri.parse(url)).apply {
            setMimeType(mimeType)
            userAgent?.let { addRequestHeader("User-Agent", it) }
            val cookieManager: CookieManager =
                profiles[account.id]?.cookieManager ?: CookieManager.getInstance()
            cookieManager.getCookie(url)?.let { addRequestHeader("Cookie", it) }
            setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED,
            )
            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            setTitle(fileName)
        }
        val manager = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        runCatching { manager.enqueue(request) }
            .onSuccess {
                Toast.makeText(this, R.string.download_started, Toast.LENGTH_SHORT).show()
            }
            .onFailure {
                Toast.makeText(this, R.string.download_failed, Toast.LENGTH_SHORT).show()
            }
    }

    private fun openExternal(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.open_external_failed, Toast.LENGTH_SHORT).show()
        }
    }

    // -------------------------------------------------------------- lifecycle

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            popupView != null -> closePopup()
            activeId?.let { webViews[it] }?.canGoBack() == true ->
                webViews[activeId]?.goBack()
            else -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    override fun onPause() {
        super.onPause()
        webViews.values.forEach { it.onPause() }
        popupView?.onPause()
    }

    override fun onResume() {
        super.onResume()
        webViews.values.forEach { it.onResume() }
        popupView?.onResume()
    }

    override fun onDestroy() {
        closePopup()
        webViews.keys.toList().forEach { destroyWebView(it) }
        super.onDestroy()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val HOME_URL = "https://muse.ai/"
        private const val KEY_ACCOUNTS = "accounts"
        private const val KEY_ACTIVE = "active"
        private const val REQUEST_FILE_CHOOSER = 1001
        private const val REQUEST_WEB_PERMISSION = 1002
        private val PALETTE = intArrayOf(
            0xFF5B8DEF.toInt(), 0xFFE56B9F.toInt(), 0xFF3FA46A.toInt(), 0xFFF2994A.toInt(),
            0xFF9B6DD6.toInt(), 0xFF2BB3C0.toInt(), 0xFFD64545.toInt(), 0xFF7A8699.toInt(),
        )
    }
}
