package app.schwabtrader

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Preferences. Secrets are AES-GCM encrypted with a non-exportable Android Keystore key. */
class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("schwab_trader", Context.MODE_PRIVATE)
    private val alias = "schwab_trader_aes"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun putSecret(k: String, v: String?) {
        if (v == null) { sp.edit().remove(k).apply(); return }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.iv + c.doFinal(v.toByteArray(Charsets.UTF_8))
        sp.edit().putString(k, Base64.encodeToString(out, Base64.NO_WRAP)).apply()
    }

    private fun getSecret(k: String): String? {
        val s = sp.getString(k, null) ?: return null
        return try {
            val raw = Base64.decode(s, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
            String(c.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    var appKey: String
        get() = sp.getString("appKey", "") ?: ""
        set(v) { sp.edit().putString("appKey", v).apply() }
    var appSecret: String
        get() = getSecret("appSecret") ?: ""
        set(v) = putSecret("appSecret", v)
    var callback: String
        get() = sp.getString("callback", "https://127.0.0.1") ?: "https://127.0.0.1"
        set(v) { sp.edit().putString("callback", v).apply() }
    var refreshToken: String?
        get() = getSecret("refreshToken")
        set(v) = putSecret("refreshToken", v)
    var refreshAt: Long
        get() = sp.getLong("refreshAt", 0L)
        set(v) { sp.edit().putLong("refreshAt", v).apply() }
    var accountHash: String?
        get() = sp.getString("accountHash", null)
        set(v) { sp.edit().putString("accountHash", v).apply() }
    var tradingEnabled: Boolean
        get() = sp.getBoolean("tradingEnabled", false)
        set(v) { sp.edit().putBoolean("tradingEnabled", v).apply() }
    var redUp: Boolean
        get() = sp.getBoolean("redUp", false)
        set(v) { sp.edit().putBoolean("redUp", v).apply() }
    var watchlist: String
        get() = sp.getString("watchlist", "NVDA,AAPL,MSFT,TSLA,AMZN,SPY,QQQ") ?: ""
        set(v) { sp.edit().putString("watchlist", v).apply() }
    var lastSymbol: String
        get() = sp.getString("lastSymbol", "NVDA") ?: "NVDA"
        set(v) { sp.edit().putString("lastSymbol", v).apply() }

    fun clearLogin() {
        refreshToken = null
        refreshAt = 0L
    }
}
