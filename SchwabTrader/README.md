# Schwab Trader（嘉信 API 看盤／下單 APK）

介面參考 Bybit 風格的現貨交易頁：K 線 + 時間週期、買賣單（市價／限價、數量滑桿、TP/SL）、右側五檔深度、底部導覽。
資料與交易使用嘉信 Trader API（Market Data + Trader）。

## 取得 APK
1. 把整個資料夾（含 `.github`）推到你自己的 GitHub **私人** repo。
2. 到 Actions → Build APK → 跑完後下載 artifact `SchwabTrader-apk`，解壓得到 `app-release.apk`。
3. 手機安裝（需允許安裝未知來源 App）。

> `release.keystore` 放在 repo 內，只是為了讓每次編譯的簽名一致、可直接覆蓋更新。請用私人 repo。

## 嘉信開發者設定
1. developer.schwab.com 建立 App，API 產品選 Trader API – Individual（含行情與交易）。
2. Callback URL 設為 `https://127.0.0.1`（App 內預設值，需與嘉信後台完全一致）。
3. 等審核通過，取得 App Key / Secret，在 App 登入頁填入並登入授權。
4. Refresh token 約 7 天到期，到期後重新登入一次。

## 功能
- 主頁：大盤（SPX/DJI/COMP）與自選股，點進交易、長按移除
- 市場：指數成分漲跌幅榜
- 交易：K 線（雙指縮放、拖曳）、即時報價（WebSocket）、五檔（需 Level 2 權限，否則顯示最佳買賣價）、下單、委託單查詢與取消
- 投資組合：淨值、可用資金、持倉損益
- 設定：下單開關（預設關閉）、紅漲綠跌切換、多帳戶選擇

## 安全
- Secret 與 refresh token 以 Android Keystore（AES-GCM）加密後存本機，不會寫進 APK。
- 下單預設關閉，開啟後每筆委託都有二次確認。
- 先用小額、先關閉下單功能測試行情與持倉是否正確。
