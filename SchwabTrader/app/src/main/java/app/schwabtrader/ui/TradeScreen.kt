package app.schwabtrader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.schwabtrader.AppVM
import app.schwabtrader.BookLevel
import app.schwabtrader.OrderBuilder
import app.schwabtrader.TF
import app.schwabtrader.TradeSub
import app.schwabtrader.fmtMoney
import app.schwabtrader.fmtOrderTime
import app.schwabtrader.fmtPct
import app.schwabtrader.fmtPrice
import app.schwabtrader.fmtQty
import app.schwabtrader.fmtVol
import kotlin.math.floor
import kotlin.math.max

@Composable
fun TradeScreen(vm: AppVM) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            TopTab("現股", vm.tradeSub == TradeSub.ORDER) { vm.tradeSub = TradeSub.ORDER }
            TopTab("委託單", vm.tradeSub == TradeSub.ORDERS) { vm.tradeSub = TradeSub.ORDERS; vm.refreshOrdersNow() }
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(8.dp).background(if (vm.online) (if (vm.streamOn) C.green else C.sub) else C.red, RoundedCornerShape(4.dp)))
            Text(if (!vm.online) "離線" else if (vm.streamOn) "即時" else "輪詢", color = C.sub, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp))
        }
        when (vm.tradeSub) {
            TradeSub.ORDER -> OrderPage(vm)
            TradeSub.ORDERS -> OrdersPage(vm)
        }
    }
}

@Composable
private fun TopTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, fontSize = 18.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, color = if (selected) C.text else C.sub)
        Box(Modifier.padding(top = 4.dp).width(28.dp).height(2.dp).background(if (selected) C.text else Color.Transparent))
    }
}

@Composable
private fun OrderPage(vm: AppVM) {
    val ud = LocalUpDown.current
    val q = vm.quote
    var showSymbol by remember { mutableStateOf(false) }
    var showChart by remember { mutableStateOf(true) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // header
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable { showSymbol = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(vm.symbol, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("/USD", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = C.sub)
                    Icon(Icons.Filled.KeyboardArrowDown, null, tint = C.sub)
                }
                Text(q?.desc.orEmpty(), color = C.sub, fontSize = 13.sp, maxLines = 1)
                Row {
                    Text("成交量 ${fmtVol(q?.volume ?: 0.0)}", color = C.sub, fontSize = 13.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(fmtPct(q?.changePct ?: 0.0), color = pnlColor(q?.changePct ?: 0.0, ud), fontSize = 13.sp)
                }
            }
            Row(Modifier.background(C.card, RoundedCornerShape(12.dp)).padding(4.dp)) {
                Text("圖表", Modifier.clickable { showChart = true }.background(if (showChart) C.card2 else Color.Transparent, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 8.dp), color = if (showChart) C.text else C.sub, fontSize = 13.sp)
                Text("下單", Modifier.clickable { showChart = false }.background(if (!showChart) C.card2 else Color.Transparent, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 8.dp), color = if (!showChart) C.text else C.sub, fontSize = 13.sp)
            }
        }

        // stats
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("最後", q?.last, pnlColor(q?.change ?: 0.0, ud))
            Stat("今日最高", q?.high)
            Stat("今日最低", q?.low)
        }

        if (showChart) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp)) {
                for (t in TF.entries) Pill(t.label, vm.tf == t) { vm.setTf(t) }
            }
            CandleChart(vm.candles, q?.last ?: 0.0, vm.tf, Modifier.fillMaxWidth().height(260.dp).padding(horizontal = 8.dp))
        }

        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) { OrderForm(vm) }
            Column(Modifier.weight(1f)) { OrderBookView(vm) }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showSymbol) SymbolDialog("切換代號", "例如 AAPL", onDismiss = { showSymbol = false }) { vm.setSymbol(it); showSymbol = false }
}

@Composable
private fun Stat(label: String, v: Double?, color: Color = C.text) {
    Row {
        Text(label, color = C.sub, fontSize = 13.sp)
        Spacer(Modifier.width(4.dp))
        Text(if (v == null || v == 0.0) "--" else fmtPrice(v), color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun SymbolDialog(title: String, hint: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var s by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.card,
        title = { Text(title) },
        text = {
            androidx.compose.material3.OutlinedTextField(
                value = s, onValueChange = { s = it.uppercase() }, singleLine = true,
                placeholder = { Text(hint) },
            )
        },
        confirmButton = { TextButton(onClick = { onOk(s) }) { Text("確定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun OrderForm(vm: AppVM) {
    val ud = LocalUpDown.current
    val q = vm.quote
    val last = q?.last ?: 0.0

    var buy by remember(vm.symbol) { mutableStateOf(true) }
    var limitMode by remember(vm.symbol) { mutableStateOf(false) }
    var priceText by remember(vm.symbol) { mutableStateOf("") }
    var qtyText by remember(vm.symbol) { mutableStateOf("") }
    var pct by remember(vm.symbol) { mutableFloatStateOf(0f) }
    var ext by remember { mutableStateOf(false) }
    var tpOn by remember(vm.symbol) { mutableStateOf(false) }
    var tpText by remember(vm.symbol) { mutableStateOf("") }
    var slText by remember(vm.symbol) { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }

    val limit = priceText.toDoubleOrNull()?.takeIf { it > 0 }
    val ref = if (limitMode) (limit ?: last) else (if (buy) (q?.ask?.takeIf { it > 0 } ?: last) else (q?.bid?.takeIf { it > 0 } ?: last))
    val qty = qtyText.toIntOrNull() ?: 0
    val held = vm.positions.firstOrNull { it.symbol == vm.symbol }?.qty ?: 0.0
    val avail = vm.balances?.available ?: 0.0
    val sideColor = if (buy) ud.first else ud.second
    val tp = if (tpOn && buy) tpText.toDoubleOrNull() else null
    val sl = if (tpOn && buy) slText.toDoubleOrNull() else null

    fun qtyFor(p: Float): Int = if (ref <= 0) 0 else if (buy) floor(p * avail / ref).toInt() else floor(p * held).toInt()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().background(C.card, RoundedCornerShape(12.dp)).padding(4.dp)) {
            Text("買入", Modifier.weight(1f).clickable { buy = true; pct = 0f }.background(if (buy) C.buyBg else Color.Transparent, RoundedCornerShape(8.dp)).padding(vertical = 8.dp),
                color = if (buy) ud.first else C.sub, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text("賣出", Modifier.weight(1f).clickable { buy = false; pct = 0f; tpOn = false }.background(if (!buy) C.sellBg else Color.Transparent, RoundedCornerShape(8.dp)).padding(vertical = 8.dp),
                color = if (!buy) ud.second else C.sub, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("盤前盤後", color = C.sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Switch(ext, { ext = it; if (it) limitMode = true }, colors = SwitchDefaults.colors(checkedTrackColor = C.green))
        }

        Box {
            OutlinedButton(onClick = { menu = true }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Text(if (limitMode) "限價" else "市價", color = C.text, modifier = Modifier.weight(1f))
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = C.sub)
            }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text("市價") }, onClick = { limitMode = false; ext = false; menu = false })
                DropdownMenuItem(text = { Text("限價") }, onClick = { limitMode = true; menu = false })
            }
        }

        if (limitMode) NumField(priceText, { priceText = it }, "限價 USD", Modifier.fillMaxWidth())
        else Column(Modifier.fillMaxWidth().background(C.card, RoundedCornerShape(12.dp)).padding(12.dp)) {
            Text("市場價 USD", color = C.sub, fontSize = 11.sp)
            Text("≈ ${if (ref > 0) fmtPrice(ref) else "--"}", fontSize = 18.sp, fontWeight = FontWeight.Medium)
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StepButton("−") { val n = max(0, qty - 1); qtyText = n.toString() }
            NumField(qtyText, { qtyText = it.filter(Char::isDigit); pct = 0f }, "數量（股）", Modifier.weight(1f), decimal = false)
            StepButton("+") { qtyText = (qty + 1).toString() }
        }

        Slider(
            value = pct, onValueChange = { pct = it; qtyText = qtyFor(it).toString() },
            steps = 3, colors = SliderDefaults.colors(thumbColor = C.text, activeTrackColor = sideColor, inactiveTrackColor = C.card2),
        )

        Column(Modifier.fillMaxWidth().background(C.card, RoundedCornerShape(12.dp)).padding(12.dp)) {
            Text("合計 USD", color = C.sub, fontSize = 11.sp)
            Text(if (qty > 0 && ref > 0) fmtMoney(qty * ref) else "--", fontSize = 16.sp)
        }
        Row(Modifier.fillMaxWidth()) {
            Text(if (buy) "可用" else "持有", color = C.sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text(if (buy) "${fmtMoney(avail)} USD" else "${fmtQty(held)} 股", fontSize = 12.sp)
        }

        if (buy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(tpOn, { tpOn = it }, colors = CheckboxDefaults.colors(checkedColor = C.green))
                Text("TP/SL", color = C.text)
            }
            if (tpOn) {
                NumField(tpText, { tpText = it }, "止盈價（高於現價）", Modifier.fillMaxWidth())
                NumField(slText, { slText = it }, "止損價（低於現價）", Modifier.fillMaxWidth())
            }
        }

        val canSubmit = vm.tradingEnabled && qty > 0 && (!limitMode || limit != null) && !vm.busy
        Button(
            onClick = {
                when {
                    ext && !limitMode -> vm.message = "盤前盤後僅支援限價單"
                    tpOn && buy && tp == null && sl == null -> vm.message = "請輸入止盈或止損價"
                    tp != null && tp <= ref -> vm.message = "止盈價必須高於現價"
                    sl != null && sl >= ref -> vm.message = "止損價必須低於現價"
                    else -> confirm = true
                }
            },
            enabled = canSubmit,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = sideColor, contentColor = Color.White, disabledContainerColor = C.card2, disabledContentColor = C.sub),
        ) {
            Text(
                if (!vm.tradingEnabled) "下單未啟用（設定中開啟）" else (if (buy) "買入 " else "賣出 ") + vm.symbol,
                fontSize = 14.sp, fontWeight = FontWeight.Bold,
            )
        }
    }

    if (confirm) {
        val summary = buildString {
            append(if (buy) "買入 " else "賣出 ").append(vm.symbol).append(" × ").append(qty).append(" 股\n")
            append(if (limitMode) "限價 ${fmtPrice(limit ?: 0.0)}" else "市價（約 ${fmtPrice(ref)}）")
            if (ext) append("，含盤前盤後")
            append("\n預估金額 ${fmtMoney(qty * ref)} USD")
            if (tp != null) append("\n止盈 ${fmtPrice(tp)}")
            if (sl != null) append("\n止損 ${fmtPrice(sl)}")
        }
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = C.card,
            title = { Text("確認送出委託") },
            text = { Text(summary) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    vm.submitOrder(buy, qty, if (limitMode) limit else null, ext, tp, sl)
                }) { Text("確認下單", color = sideColor, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    Box(Modifier.size(32.dp).clickable(onClick = onClick).background(C.card, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
        Text(label, fontSize = 18.sp)
    }
}

@Composable
private fun OrderBookView(vm: AppVM) {
    val ud = LocalUpDown.current
    val q = vm.quote
    var a = vm.asks
    var b = vm.bids
    val fallback = a.isEmpty() && b.isEmpty()
    if (fallback && q != null) {
        if (q.ask > 0) a = listOf(BookLevel(q.ask, q.askSize))
        if (q.bid > 0) b = listOf(BookLevel(q.bid, q.bidSize))
    }
    val askRows = a.sortedBy { it.price }.take(7).reversed()
    val bidRows = b.sortedByDescending { it.price }.take(7)
    val maxSize = max(1.0, (askRows + bidRows).maxOfOrNull { it.size } ?: 1.0)

    Column {
        Row(Modifier.fillMaxWidth()) {
            Text("價格\nUSD", color = C.sub, fontSize = 11.sp, modifier = Modifier.weight(1f))
            Text("數量\n股", color = C.sub, fontSize = 11.sp, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
        Spacer(Modifier.height(4.dp))
        for (l in askRows) BookRow(l, maxSize, ud.second)
        Column(Modifier.padding(vertical = 8.dp)) {
            Text("最新成交價", color = C.sub, fontSize = 11.sp)
            Text(if ((q?.last ?: 0.0) > 0) fmtPrice(q!!.last) else "--", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = pnlColor(q?.change ?: 0.0, ud))
        }
        for (l in bidRows) BookRow(l, maxSize, ud.first)
        if (fallback) Text("未取得 Level 2，僅顯示最佳買賣價", color = C.sub, fontSize = 10.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun BookRow(l: BookLevel, maxSize: Double, color: Color) {
    val frac = (l.size / maxSize).toFloat().coerceIn(0f, 1f)
    Row(
        Modifier.fillMaxWidth().height(24.dp).drawBehind {
            drawRect(color.copy(alpha = 0.16f), Offset(size.width * (1 - frac), 0f), Size(size.width * frac, size.height))
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(fmtPrice(l.price), color = color, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(fmtQty(l.size), fontSize = 12.sp, modifier = Modifier.padding(end = 2.dp))
    }
}

@Composable
private fun OrdersPage(vm: AppVM) {
    val ud = LocalUpDown.current
    var cancelId by remember { mutableStateOf<Long?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("近 30 天委託", color = C.sub, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.refreshOrdersNow() }) { Text("重新整理") }
        }
        if (vm.orders.isEmpty()) Text("沒有委託紀錄", color = C.sub, modifier = Modifier.padding(24.dp))
        for (o in vm.orders) {
            CardBox(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(o.symbol, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.width(8.dp))
                    Text(if (o.instruction.startsWith("BUY")) "買入" else "賣出", color = if (o.instruction.startsWith("BUY")) ud.first else ud.second, fontSize = 13.sp)
                    Spacer(Modifier.weight(1f))
                    Text(o.status, color = C.sub, fontSize = 12.sp)
                }
                Text("${fmtQty(o.filled)} / ${fmtQty(o.qty)} 股　${o.type}${o.price?.let { " @ " + fmtPrice(it) } ?: ""}", color = C.sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(fmtOrderTime(o.time), color = C.sub, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    if (o.cancelable) TextButton(onClick = { cancelId = o.id }) { Text("取消委託", color = ud.second) }
                }
            }
        }
    }
    cancelId?.let { id ->
        AlertDialog(
            onDismissRequest = { cancelId = null },
            containerColor = C.card,
            title = { Text("取消委託 #$id？") },
            confirmButton = { TextButton(onClick = { vm.cancelOrder(id); cancelId = null }) { Text("確認取消") } },
            dismissButton = { TextButton(onClick = { cancelId = null }) { Text("返回") } },
        )
    }
}
