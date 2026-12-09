# Schwab Pro Demo V0.1
非嘉信官方產品。完全離線；固定示意報價、合成K線、現金模擬買賣、持倉及目標曝險計算。沒有 API、真實交易、持久化、Vegas 或實際融資。關閉程序可能重置狀態。
將本資料夾內容（包含 .github）上傳至私人 GitHub repository，Actions → Build demo APK → Run workflow，完成後下載 artifact ZIP 並解壓 APK。或用 Android Studio / Gradle 8.9、JDK17、SDK35 執行 gradle :app:assembleDebug。
目前未編譯驗證。CI 預設 debug 簽章可能每次不同，後續覆蓋更新需固定簽章；不要把正式金鑰或嘉信憑證放進 repo。真實 API 接入需另行設計安全授權。
