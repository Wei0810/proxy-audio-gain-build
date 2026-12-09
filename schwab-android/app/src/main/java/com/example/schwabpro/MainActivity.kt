package com.example.schwabpro

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.*
import java.util.Locale

private val green = Color(0xFF43D5A0)
private val red = Color(0xFFFF7285)
private val prices = linkedMapOf("QQQ" to 500.0,"SOXX" to 230.0,"QLD" to 90.0,"TQQQ" to 75.0,"SOXL" to 35.0)
private fun money(x:Double) = String.format(Locale.US,"$%,.2f",x)
class MainActivity: ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MaterialTheme(colorScheme=darkColorScheme(primary=green,background=Color(0xFF10141D),surface=Color(0xFF1B2330))) { Surface(Modifier.fillMaxSize()) { Terminal() } } } }
}
@Composable private fun Terminal() {
 var symbol by remember { mutableStateOf("QQQ") }; var cash by remember { mutableDoubleStateOf(3300.0) }; val holdings=remember { mutableStateMapOf<String,Int>() }; var qty by remember { mutableStateOf("1") }; var message by remember { mutableStateOf("") }; var leverage by remember { mutableFloatStateOf(2f) }; var pending by remember { mutableStateOf<Boolean?>(null) }
 val price=prices.getValue(symbol); val exposure=holdings.entries.sumOf { prices.getValue(it.key)*it.value }; val equity=cash+exposure; val count=qty.toIntOrNull()?.takeIf { it in 1..100000 } ?: 0
 Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
 Text("Schwab Pro / V0.1",style=MaterialTheme.typography.headlineSmall); Text("離線模擬 · 非即時行情 · 不會送出真實訂單",color=Color(0xFFFFC66D))
 Card { Column(Modifier.padding(16.dp)) { Text("帳戶淨值"); Text(money(equity),style=MaterialTheme.typography.headlineMedium); Text("現金 ${money(cash)}  |  持倉 ${money(exposure)}") } }
 Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) { prices.keys.forEach { s -> FilterChip(selected=symbol==s,onClick={symbol=s;message=""},label={Text(s)}) } }
 Text("$symbol  ${money(price)}",style=MaterialTheme.typography.headlineSmall); Text("示意 K 線（合成資料）")
 Canvas(Modifier.fillMaxWidth().height(190.dp)) { val w=size.width/40; for(i in 0..4) { val y=size.height*i/4; drawLine(Color.DarkGray,Offset(0f,y),Offset(size.width,y)) }; for(i in 0..39) { val y=(size.height*(.72-.009*i+.09*sin(i*.75+symbol.length))).toFloat(); val h=(8+abs(sin(i.toDouble()))*15).toFloat(); val c=if(i%3==0) red else green; drawLine(c,Offset(w*i+w/2,y-9),Offset(w*i+w/2,y+h+9)); drawRect(c,Offset(w*i+w*.2f,y),Size(w*.6f,h)) } }
 Text("目標曝險 ${String.format(Locale.US,"%.1f",leverage)}×  ·  ${money(equity*leverage)}"); Slider(value=leverage,onValueChange={leverage=it},valueRange=1f..3f,steps=19); Text("目前曝險 ${if(equity>0) String.format(Locale.US,"%.2f",exposure/equity) else "0"}×；模擬交易僅允許現金買入")
 OutlinedTextField(value=qty,onValueChange={qty=it.filter(Char::isDigit).take(6)},label={Text("股數")},singleLine=true,modifier=Modifier.fillMaxWidth()); Text("預估成交額 ${money(count*price)}")
 Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { Button(onClick={pending=true},enabled=count>0&&count*price<=cash,modifier=Modifier.weight(1f)){Text("模擬買入")}; Button(onClick={pending=false},enabled=count>0&&count<=(holdings[symbol]?:0),modifier=Modifier.weight(1f),colors=ButtonDefaults.buttonColors(containerColor=red)){Text("模擬賣出")} }
 Text(message); HorizontalDivider(); Text("持倉",style=MaterialTheme.typography.titleLarge); if(holdings.values.none{it>0}) Text("尚無持倉"); holdings.filterValues{it>0}.forEach{(s,n)->Text("$s   $n 股   ${money(n*prices.getValue(s))}")}; TextButton(onClick={cash=3300.0;holdings.clear();message="已重置模擬帳戶"}){Text("重置模擬帳戶")}
 }
 pending?.let { buy -> AlertDialog(onDismissRequest={pending=null},title={Text("確認模擬${if(buy) "買入" else "賣出"}")},text={Text("$symbol $count 股 · ${money(count*price)}\n不會送出真實訂單")},confirmButton={TextButton(onClick={if(buy&&count*price<=cash){cash-=count*price;holdings[symbol]=(holdings[symbol]?:0)+count;message="模擬買入完成"}else if(!buy&&count<=(holdings[symbol]?:0)){cash+=count*price;holdings[symbol]=(holdings[symbol]?:0)-count;message="模擬賣出完成"};pending=null}){Text("確認")}},dismissButton={TextButton(onClick={pending=null}){Text("取消")}}) }
}
