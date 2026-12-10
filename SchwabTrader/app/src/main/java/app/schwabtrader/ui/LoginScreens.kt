package app.schwabtrader.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.schwabtrader.AppVM

@Composable
fun LoginScreen(vm: AppVM) {
    var key by remember { mutableStateOf(vm.store.appKey) }
    var secret by remember { mutableStateOf(vm.store.appSecret) }
    var cb by remember { mutableStateOf(vm.store.callback) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Schwab Trader", fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("使用嘉信 Trader API。請先在 developer.schwab.com 建立 App，取得 App Key 與 Secret，並把下方的 Callback URL 設為相同值。", color = C.sub, fontSize = 13.sp)
        OutlinedTextField(key, { key = it }, label = { Text("App Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            secret, { secret = it }, label = { Text("App Secret") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(cb, { cb = it }, label = { Text("Callback URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Text("Secret 以 Android Keystore 加密保存在本機，不會寫進 APK。", color = C.sub, fontSize = 12.sp)
        Button(
            onClick = { vm.startWebLogin(key, secret, cb) },
            enabled = key.isNotBlank() && secret.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("前往嘉信登入授權") }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebLoginScreen(vm: AppVM) {
    BackHandler { vm.inWebLogin = false }
    val ctx = LocalContext.current
    var paste by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val u = request.url.toString()
                            return if (u.startsWith(vm.store.callback)) { vm.completeLogin(u); true } else false
                        }
                    }
                    loadUrl(vm.api.authorizeUrl())
                }
            },
            onRelease = { it.destroy() },
        )
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("若頁面登入後沒有自動返回，請把網址列中的完整網址（含 code=）貼到下方。", color = C.sub, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(paste, { paste = it }, singleLine = true, modifier = Modifier.weight(1f), placeholder = { Text("貼上網址或 code") })
                Button(onClick = { vm.completeLogin(paste) }, enabled = paste.isNotBlank() && !vm.busy) { Text("送出") }
            }
            OutlinedButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(vm.api.authorizeUrl()))) }, Modifier.fillMaxWidth()) {
                Text("改用手機瀏覽器登入")
            }
        }
    }
}
