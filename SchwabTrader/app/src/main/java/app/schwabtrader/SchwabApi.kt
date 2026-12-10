package app.schwabtrader

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class AuthExpired : Exception("授權已過期")
class ApiError(val code: Int, body: String) : Exception(describe(code, body)) {
    companion object {
        fun describe(code: Int, body: String): String {
            val detail = try {
                val j = JSONObject(body)
                val parts = mutableListOf<String>()
                j.optString("message").takeIf { it.isNotEmpty() }?.let { parts += it }
                j.optJSONArray("errors")?.let { a -> for (i in 0 until a.length()) parts += a.opt(i).toString() }
                j.optString("error_description").takeIf { it.isNotEmpty() }?.let { parts += it }
                parts.joinToString("；").ifEmpty { body.take(200) }
            } catch (e: Exception) {
                body.take(200)
            }
            return "HTTP $code：$detail"
        }
    }
}

class SchwabApi(private val store: Store) {
    private val base = "https://api.schwabapi.com"
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val refreshLock = Mutex()
    @Volatile private var access: String? = null
    @Volatile private var accessExp = 0L

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun authorizeUrl(): String =
        "$base/v1/oauth/authorize?client_id=${enc(store.appKey)}&redirect_uri=${enc(store.callback)}"

    private fun basic(): String =
        "Basic " + Base64.encodeToString("${store.appKey}:${store.appSecret}".toByteArray(), Base64.NO_WRAP)

    private suspend fun tokenCall(form: FormBody): JSONObject = withContext(Dispatchers.IO) {
        val req = Request.Builder().url("$base/v1/oauth/token")
            .header("Authorization", basic())
            .post(form).build()
        http.newCall(req).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw ApiError(r.code, body)
            JSONObject(body)
        }
    }

    private fun saveTokens(j: JSONObject) {
        val now = System.currentTimeMillis()
        access = j.getString("access_token")
        accessExp = now + (j.optLong("expires_in", 1800L) - 60L) * 1000L
        val rt = j.optString("refresh_token")
        if (rt.isNotEmpty()) {
            store.refreshToken = rt
            store.refreshAt = now
        }
    }

    /** Accepts the full redirect URL or just the code. */
    suspend fun exchangeCode(input: String) {
        var code = input.trim()
        val i = code.indexOf("code=")
        if (i >= 0) code = code.substring(i + 5).substringBefore('&')
        code = URLDecoder.decode(code, "UTF-8")
        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("code", code)
            .add("redirect_uri", store.callback)
            .build()
        saveTokens(tokenCall(form))
    }

    suspend fun token(): String {
        val a = access
        if (a != null && System.currentTimeMillis() < accessExp) return a
        return refreshLock.withLock {
            val again = access
            if (again != null && System.currentTimeMillis() < accessExp) return@withLock again
            val rt = store.refreshToken ?: throw AuthExpired()
            try {
                val form = FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", rt).build()
                saveTokens(tokenCall(form))
            } catch (e: ApiError) {
                if (e.code == 400 || e.code == 401) {
                    store.clearLogin()
                    access = null
                    throw AuthExpired()
                }
                throw e
            }
            access!!
        }
    }

    private class Resp(val code: Int, val body: String, val location: String?)

    private suspend fun request(method: String, url: String, body: String? = null): Resp {
        var retried = false
        while (true) {
            val t = token()
            val resp = withContext(Dispatchers.IO) {
                val b = Request.Builder().url(url)
                    .header("Authorization", "Bearer $t")
                    .header("Accept", "application/json")
                when (method) {
                    "POST" -> b.post((body ?: "").toRequestBody("application/json".toMediaType()))
                    "DELETE" -> b.delete()
                    else -> b.get()
                }
                http.newCall(b.build()).execute().use { r ->
                    Resp(r.code, r.body?.string().orEmpty(), r.header("Location"))
                }
            }
            if (resp.code == 401 && !retried) {
                retried = true
                access = null
                continue
            }
            return resp
        }
    }

    private suspend fun getJsonText(url: String): String {
        val r = request("GET", url)
        if (r.code !in 200..299) throw ApiError(r.code, r.body)
        return r.body
    }

    // ---------- market data ----------

    suspend fun quotes(symbols: List<String>): Map<String, Quote> {
        if (symbols.isEmpty()) return emptyMap()
        val url = "$base/marketdata/v1/quotes".toHttpUrl().newBuilder()
            .addQueryParameter("symbols", symbols.joinToString(","))
            .addQueryParameter("fields", "quote,reference")
            .build().toString()
        val j = JSONObject(getJsonText(url))
        val out = LinkedHashMap<String, Quote>()
        for (k in j.keys()) {
            val o = j.optJSONObject(k) ?: continue
            parseQuote(k, o)?.let { out[k] = it }
        }
        return out
    }

    suspend fun history(symbol: String, tf: TF): List<Candle> {
        val url = "$base/marketdata/v1/pricehistory".toHttpUrl().newBuilder()
            .addQueryParameter("symbol", symbol)
            .addQueryParameter("periodType", tf.periodType)
            .addQueryParameter("period", tf.period.toString())
            .addQueryParameter("frequencyType", tf.freqType)
            .addQueryParameter("frequency", tf.freq.toString())
            .addQueryParameter("needExtendedHoursData", if (tf.intraday) "true" else "false")
            .build().toString()
        val arr = JSONObject(getJsonText(url)).optJSONArray("candles") ?: return emptyList()
        val out = ArrayList<Candle>(arr.length())
        for (i in 0 until arr.length()) {
            val c = arr.getJSONObject(i)
            out += Candle(c.optLong("datetime"), c.d("open"), c.d("high"), c.d("low"), c.d("close"), c.d("volume"))
        }
        return out
    }

    suspend fun movers(index: String, sort: String): List<String> {
        val url = "$base/marketdata/v1/movers".toHttpUrl().newBuilder()
            .addPathSegment(index)
            .addQueryParameter("sort", sort)
            .addQueryParameter("frequency", "0")
            .build().toString()
        val arr = JSONObject(getJsonText(url)).optJSONArray("screeners") ?: return emptyList()
        val out = ArrayList<String>()
        for (i in 0 until arr.length()) arr.getJSONObject(i).optString("symbol").takeIf { it.isNotEmpty() }?.let { out += it }
        return out
    }

    // ---------- account ----------

    suspend fun accountNumbers(): List<Acct> {
        val arr = JSONArray(getJsonText("$base/trader/v1/accounts/accountNumbers"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Acct(o.optString("accountNumber"), o.optString("hashValue"))
        }
    }

    suspend fun account(hash: String): Pair<Balances, List<Position>> {
        val j = JSONObject(getJsonText("$base/trader/v1/accounts/$hash?fields=positions"))
        val sa = j.getJSONObject("securitiesAccount")
        val cb = sa.optJSONObject("currentBalances")
        val ib = sa.optJSONObject("initialBalances")
        val liq = cb?.d("liquidationValue").takeIf { it != null && it != 0.0 } ?: ib?.d("accountValue") ?: 0.0
        val avail = listOf("cashAvailableForTrading", "availableFunds", "buyingPower")
            .firstNotNullOfOrNull { k -> cb?.d(k)?.takeIf { it != 0.0 } } ?: 0.0
        val cash = cb?.d("cashBalance") ?: 0.0
        val pos = ArrayList<Position>()
        val arr = sa.optJSONArray("positions")
        if (arr != null) for (i in 0 until arr.length()) {
            val p = arr.getJSONObject(i)
            val ins = p.optJSONObject("instrument")
            val qty = p.d("longQuantity") - p.d("shortQuantity")
            pos += Position(
                symbol = ins?.optString("symbol").orEmpty(),
                desc = ins?.optString("description").orEmpty(),
                qty = qty,
                avg = p.d("averagePrice"),
                value = p.d("marketValue"),
                pl = p.d("longOpenProfitLoss") + p.d("shortOpenProfitLoss"),
                dayPl = p.d("currentDayProfitLoss"),
                dayPlPct = p.d("currentDayProfitLossPercentage"),
            )
        }
        return Balances(liq, avail, cash) to pos.sortedByDescending { kotlin.math.abs(it.value) }
    }

    suspend fun orders(hash: String): List<OrderInfo> {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val now = System.currentTimeMillis()
        val url = "$base/trader/v1/accounts/$hash/orders".toHttpUrl().newBuilder()
            .addQueryParameter("fromEnteredTime", fmt.format(Date(now - 30L * 24 * 3600 * 1000)))
            .addQueryParameter("toEnteredTime", fmt.format(Date(now + 24L * 3600 * 1000)))
            .build().toString()
        val arr = JSONArray(getJsonText(url))
        val out = ArrayList<OrderInfo>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val leg = o.optJSONArray("orderLegCollection")?.optJSONObject(0)
            out += OrderInfo(
                id = o.optLong("orderId"),
                symbol = leg?.optJSONObject("instrument")?.optString("symbol").orEmpty(),
                instruction = leg?.optString("instruction").orEmpty(),
                qty = o.d("quantity"),
                filled = o.d("filledQuantity"),
                type = o.optString("orderType"),
                price = if (o.has("price")) o.d("price") else null,
                status = o.optString("status"),
                time = o.optString("enteredTime"),
                cancelable = o.optBoolean("cancelable"),
            )
        }
        return out.sortedByDescending { it.time }
    }

    suspend fun placeOrder(hash: String, json: String): String {
        val r = request("POST", "$base/trader/v1/accounts/$hash/orders", json)
        if (r.code !in 200..299) throw ApiError(r.code, r.body)
        return r.location?.substringAfterLast('/') ?: "?"
    }

    suspend fun cancelOrder(hash: String, id: Long) {
        val r = request("DELETE", "$base/trader/v1/accounts/$hash/orders/$id")
        if (r.code !in 200..299) throw ApiError(r.code, r.body)
    }

    suspend fun streamerInfo(): StreamerInfo {
        val j = JSONObject(getJsonText("$base/trader/v1/userPreference"))
        val s = j.getJSONArray("streamerInfo").getJSONObject(0)
        return StreamerInfo(
            s.getString("streamerSocketUrl"), s.getString("schwabClientCustomerId"),
            s.getString("schwabClientCorrelId"), s.getString("schwabClientChannel"),
            s.getString("schwabClientFunctionId"),
        )
    }
}

/** Builds Schwab order JSON. BUY orders may carry an attached take-profit / stop-loss (TRIGGER + OCO). */
object OrderBuilder {
    private fun px(p: Double) = if (p >= 1.0) String.format(Locale.US, "%.2f", p) else String.format(Locale.US, "%.4f", p)

    private fun leg(instruction: String, symbol: String, qty: Int) = JSONObject()
        .put("instruction", instruction).put("quantity", qty)
        .put("instrument", JSONObject().put("symbol", symbol).put("assetType", "EQUITY"))

    private fun exit(type: String, symbol: String, qty: Int, price: Double): JSONObject {
        val o = JSONObject().put("orderType", type).put("session", "NORMAL").put("duration", "GTC")
            .put("orderStrategyType", "SINGLE")
            .put("orderLegCollection", JSONArray().put(leg("SELL", symbol, qty)))
        if (type == "LIMIT") o.put("price", px(price)) else o.put("stopPrice", px(price))
        return o
    }

    fun build(
        symbol: String, buy: Boolean, qty: Int, limit: Double?, extended: Boolean, tp: Double?, sl: Double?,
    ): String {
        val o = JSONObject()
            .put("orderType", if (limit != null) "LIMIT" else "MARKET")
            .put("session", if (limit != null && extended) "SEAMLESS" else "NORMAL")
            .put("duration", "DAY")
            .put("orderStrategyType", "SINGLE")
            .put("orderLegCollection", JSONArray().put(leg(if (buy) "BUY" else "SELL", symbol, qty)))
        if (limit != null) o.put("price", px(limit))
        if (buy && (tp != null || sl != null)) {
            o.put("orderStrategyType", "TRIGGER")
            val exits = JSONArray()
            if (tp != null) exits.put(exit("LIMIT", symbol, qty, tp))
            if (sl != null) exits.put(exit("STOP", symbol, qty, sl))
            val child = if (exits.length() > 1)
                JSONObject().put("orderStrategyType", "OCO").put("childOrderStrategies", exits)
            else exits.getJSONObject(0)
            o.put("childOrderStrategies", JSONArray().put(child))
        }
        return o.toString()
    }
}
