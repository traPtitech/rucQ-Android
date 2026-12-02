package jp.trap.rucq.features.login

import android.annotation.SuppressLint
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import jp.trap.rucq.api.APIClient
import jp.trap.rucq.api.AppConfig

/** traQ の OAuth を WebView で通す。Cookie は WebViewCookieJar 経由で API クライアントと共有される。 */
@Composable
fun LoginScreen(onFinish: () -> Unit) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false, decorFitsSystemWindows = false),
    ) {
        AndroidView(
            // WRAP_CONTENT のままだと WebView 内の 100vh が 0 になり、traQ のログイン画面が描画されない。
            factory = { context ->
                WebView(context).also {
                    it.layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    setUp(it, onFinish)
                }
            },
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        )
    }
}

private val startUrl get() = APIClient.url("api/me")

@SuppressLint("SetJavaScriptEnabled")
private fun setUp(web: WebView, onFinish: () -> Unit) {
    web.settings.javaScriptEnabled = true
    web.settings.domStorageEnabled = true
    web.webViewClient = object : WebViewClient() {
        private var finished = false

        // traQの同意送信が4xx（bad sessionなど）になったら認可をやり直す。
        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
            if (request.isForMainFrame && request.url.path == "/api/v3/oauth2/authorize/decide" && errorResponse.statusCode in 400..499) {
                view.loadUrl(startUrl)
            }
        }

        override fun onPageFinished(view: WebView, url: String) {
            if (finished || Uri.parse(url).host != Uri.parse(AppConfig.baseURL).host) return
            finished = true
            CookieManager.getInstance().flush()
            onFinish()
        }
    }
    web.loadUrl(startUrl)
}
