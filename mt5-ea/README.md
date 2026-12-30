# TradePulseBridge.mq5 — Multi-Account Prop-Firm Safe MT5 Setup

Ye Expert Advisor aapke **official Windows MT5 terminal** ke andar chalta hai. Koi MetaApi token ya paid bridge subscription ki zaroorat nahi hai.

## Step 1: Server Start Karo (`mt5-backend`)
`METAAPI_TOKEN` set karne ki zaroorat **nahi** hai — sirf `mt5-backend` folder ko Render / Railway / VPS par start karo (`npm install && npm start`). Optional safety ke liye `BACKEND_ACCESS_TOKEN` set kar sakte ho.

## Step 2: Har MT5 Terminal me EA Lagao
1. Har prop firm account ke liye apna MT5 Terminal open karo (alag portable MT5 folder use kar sakte ho).
2. MT5 me `File -> Open Data Folder -> MQL5 -> Experts` kholo aur **`TradePulseBridge.mq5`** copy karo.
3. `MetaEditor` (F4) khol kar `TradePulseBridge.mq5` par **Compile** dabao (0 errors).
4. MT5 me `Tools -> Options -> Expert Advisors`:
   - **Allow algorithmic trading** tick karo.
   - **Allow WebRequest for listed URL** tick karo aur apna backend URL add karo (e.g. `https://your-app.onrender.com`).
5. Kisi bhi chart par `TradePulseBridge` drag karo:
   - `InpServerUrl` = tumhara backend URL
   - `InpBridgeSecret` = agar server par `BACKEND_ACCESS_TOKEN` lagaya hai to wahi token
   - `InpAccountTag` = e.g. `FTMO-100K` ya `FundingPips-50K`

## Step 3: App se Connect Karo
1. TradePulse app me **`EA Bridge`** mode select karo.
2. Apna backend URL paste karo aur **Connect MT5 Terminals** dabao.
3. Upar **Account Switcher** me saare connected MT5 terminals dikhenge—ek tap se switch karke trades lagao!
