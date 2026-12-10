package app.schwabtrader

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Quote(
    val symbol: String,
    val desc: String = "",
    val last: Double = 0.0,
    val bid: Double = 0.0,
    val ask: Double = 0.0,
    val bidSize: Double = 0.0,
    val askSize: Double = 0.0,
    val high: Double = 0.0,
    val low: Double = 0.0,
    val open: Double = 0.0,
    val close: Double = 0.0,
    val volume: Double = 0.0,
    val change: Double = 0.0,
    val changePct: Double = 0.0,
)

data class Candle(val t: Long, val o: Double, val h: Double, val lo: Double, val c: Double, val v: Double)
data class BookLevel(val price: Double, val size: Double)
data class Position(
    val symbol: String, val desc: String, val qty: Double, val avg: Double,
    val value: Double, val pl: Double, val dayPl: Double, val dayPlPct: Double,
)
data class Balances(val liquidation: Double, val available: Double, val cash: Double)
data class OrderInfo(
    val id: Long, val symbol: String, val instruction: String, val qty: Double, val filled: Double,
    val type: String, val price: Double?, val status: String, val time: String, val cancelable: Boolean,
)
data class Acct(val number: String, val hash: String)
data class StreamerInfo(val url: String, val customerId: String, val correlId: String, val channel: String, val functionId: String)

enum class Tab(val label: String) { HOME("主頁"), MARKET("市場"), TRADE("交易"), PORTFOLIO("投資組合") }
enum class TradeSub { ORDER, ORDERS }

enum class TF(val label: String, val periodType: String, val period: Int, val freqType: String, val freq: Int, val intraday: Boolean) {
    M1("1分", "day", 2, "minute", 1, true),
    M5("5分", "day", 5, "minute", 5, true),
    M15("15分", "day", 10, "minute", 15, true),
    M30("30分", "day", 10, "minute", 30, true),
    D1("日", "year", 1, "daily", 1, false),
    W1("週", "year", 5, "weekly", 1, false),
    MO("月", "year", 10, "monthly", 1, false),
}

fun JSONObject.d(key: String): Double = if (has(key) && !isNull(key)) optDouble(key, 0.0) else 0.0

fun fmtPrice(p: Double): String = if (kotlin.math.abs(p) >= 1.0 || p == 0.0) String.format(Locale.US, "%.2f", p) else String.format(Locale.US, "%.4f", p)
fun fmtMoney(v: Double): String = String.format(Locale.US, "%,.2f", v)
fun fmtPct(v: Double): String = String.format(Locale.US, "%+.2f%%", v)
fun fmtSigned(v: Double): String = String.format(Locale.US, "%+,.2f", v)
fun fmtQty(v: Double): String = if (v == Math.floor(v)) String.format(Locale.US, "%,.0f", v) else String.format(Locale.US, "%,.2f", v)
fun fmtVol(v: Double): String = when {
    v >= 1e8 -> String.format(Locale.US, "%.2f億", v / 1e8)
    v >= 1e4 -> String.format(Locale.US, "%.1f萬", v / 1e4)
    else -> String.format(Locale.US, "%.0f", v)
}

fun fmtOrderTime(iso: String): String = try {
    val d: Date = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).parse(iso)!!
    SimpleDateFormat("MM/dd HH:mm", Locale.US).format(d)
} catch (e: Exception) {
    iso.take(16).replace('T', ' ')
}

fun parseQuote(sym: String, o: JSONObject): Quote? {
    val q = o.optJSONObject("quote") ?: return null
    val ref = o.optJSONObject("reference")
    val last = q.d("lastPrice").let { if (it > 0) it else q.d("mark") }
    return Quote(
        symbol = o.optString("symbol", sym),
        desc = ref?.optString("description").orEmpty(),
        last = last,
        bid = q.d("bidPrice"), ask = q.d("askPrice"),
        bidSize = q.d("bidSize"), askSize = q.d("askSize"),
        high = q.d("highPrice"), low = q.d("lowPrice"),
        open = q.d("openPrice"), close = q.d("closePrice"),
        volume = q.d("totalVolume"),
        change = q.d("netChange"), changePct = q.d("netPercentChange"),
    )
}
