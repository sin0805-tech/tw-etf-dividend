# 台股 ETF 跨券商配息日曆＋含息均價微工具 — MVP v1.0 技術與產品規格書

- **專案路徑**：`F:\AntigravityProjects\tw-etf-dividend\`
- **目標工期**：1–2 個週末完成 MVP 並進入 Google Play 12 人／14 天封閉測試
- **固定營運成本**：**NT$0 / 月**（Local-First 純本機 SQLite ＋ GitHub Actions / GitHub Pages 靜態資料管線）
- **建議技術棧**：Flutter（Dart）＋ Drift（SQLite）＋ `home_widget` ＋ `in_app_purchase`（單一 Google Play 商家收款池，首版不接 AdMob）

---

## 1. 核心功能範圍（MVP v1.0）

### 1.1 必做功能（In Scope）
1. **跨券商持股與交易紀錄**
   - 支援建立自訂券商（含券商名稱、代表色標籤、預設手續費折數如 `2.8 折`、最低手續費如 `NT$1` 或 `NT$20`）。
   - 3 秒快速新增交易：選擇 ETF 代號（從本地快取自動補全代號與名稱）、選擇券商、交易類型（買進 / 賣出）、成交日期、成交價、股數（支援零股與張數快捷鍵）、手續費（自動試算並可微調）。
   - 總覽頁提供「**合併所有券商**」與「**依單一券商篩選**」兩種視角。
2. **含息均價與報酬率計算**
   - 顯示每檔 ETF 及總投資組合的：持有股數、帳面均價、**含息均價**、最新盤後市值、帳面損益（元／%）、累積已領現金股利、**含息總損益（元／%）**。
3. **月度配息日曆與本月預估領息**
   - 頂部摘要卡片：**本月預估領息總額（NT$）**、今年累計已領股利。
   - 月曆／時間軸視圖：列出持有 ETF 的除息日與預估現金股利（除息日前持有股數 × 每股現金股利），點擊可標記「已入帳」或手動微調實領金額（扣除跨行匯費 NT$10 或補充保費）。
4. **桌面小工具（Home Screen Widget，1–2 款）**
   - **Widget A（領息小卡，2×2 或 4×2）**：顯示本月預估領息金額與下一檔除息 ETF 倒數。
   - **Widget B（資產含息摘要，4×2）**：顯示總市值、含息總報酬率與更新日期。
5. **單一 Play 商家一次性買斷（NT$190）**
   - **免費版**：最多新增 **3 檔 ETF**、**1 個券商帳戶**、查看當月配息與 1 款基礎桌面 Widget。
   - **Pro 一次性買斷（NT$190，Product ID：`pro_lifetime_unlock`）**：
     - 解鎖 **無限檔 ETF** 與 **無限個券商帳戶**
     - 解鎖 **完整年度配息月曆與每月現金流長條圖**
     - 解鎖 **進階桌面 Widget 主題（深色／透明／精簡）**
     - 解鎖 **本地 JSON 匯出／匯入備份**（換機零痛點）
   - 內建「恢復購買（Restore Purchase）」按鈕與 `In-App Review API`（完成第 3 筆紀錄或查看配息日曆後溫和觸發）。

### 1.2 明確不做清單（Out of Scope，嚴格守住週末工期與合規紅線）
- ❌ **不做盤中即時報價**（違反證交所交易資訊授權規定，僅做盤後收盤價）。
- ❌ **不做會員登入／雲端同步**（零後端成本與隱私風險）。
- ❌ **不做網銀／簡訊／通知自動解析**（避開敏感權限審核與各銀行格式維護黑洞）。
- ❌ **不接 AdMob 廣告**（避免營收拆分至雙 US$100 請款池卡死資金，同時維持工具極簡體驗）。

---

## 2. 核心財務計算公式

以單一 ETF（跨券商合併或單一券商）為計算單位（採台灣存股族最直覺的**移動加權平均成本法**）：

- **單筆買進總成本**：
  $$\text{BuyCost} = \lfloor \text{Price} \times \text{Shares} \rfloor + \text{Fee}$$
  - 預設手續費：$\max(\text{MinFee},\ \lfloor \text{Price} \times \text{Shares} \times 0.001425 \times \text{Discount} \rfloor)$
- **單筆賣出淨收入**（ETF 證交稅率為 `0.1%`，一般股票為 `0.3%`）：
  $$\text{SellProceeds} = \lfloor \text{Price} \times \text{Shares} \rfloor - \text{Fee} - \text{Tax}$$
- **目前持股成本（剩餘投入本金）**：
  - 買進時：$\text{TotalCost} \leftarrow \text{TotalCost} + \text{BuyCost}$，$\text{TotalShares} \leftarrow \text{TotalShares} + \text{Shares}$
  - 賣出時：按賣出比例扣減成本 $\text{TotalCost} \leftarrow \text{TotalCost} \times \frac{\text{TotalShares} - \text{SellShares}}{\text{TotalShares}}$
- **帳面均價（不含息）**：
  $$\text{AvgCost} = \frac{\text{TotalCost}}{\text{TotalShares}}$$
- **含息均價（扣除歷史累積實領股利）**：
  $$\text{DividendAdjustedAvgCost} = \frac{\text{TotalCost} - \text{CumulativeCashDividends}}{\text{TotalShares}}$$
  *(註：當累積股利大於投入本金時，含息均價可能 $\le 0$，UI 顯示為負值或標註「已零成本」)*
- **最新盤後市值**：
  $$\text{MarketValue} = \text{LatestClosePrice} \times \text{TotalShares}$$
- **含息總損益與報酬率**：
  $$\text{TotalReturn} = \text{MarketValue} + \text{CumulativeCashDividends} - \text{TotalCost}$$
  $$\text{TotalROI (\%)} = \frac{\text{TotalReturn}}{\text{TotalCost}} \times 100\%$$
- **單次預估領息**：
  $$\text{EstimatedPayout} = \lfloor \text{SharesHeldBeforeExDate} \times \text{CashDividendPerShare} \rfloor$$

---

## 3. TWSE / TPEx OpenAPI 查證與零成本資料管線

### 3.1 官方免費商用 JSON API 端點（免 Key、HTTP GET）

| 用途 | 交易所 | 官方 OpenAPI 端點 | 關鍵 JSON 欄位（皆為 String） |
|---|---|---|---|
| **上市盤後收盤價**（含上市 ETF，如 0050、0056、00878、00919） | 證交所 TWSE | `https://openapi.twse.com.tw/v1/exchangeReport/STOCK_DAY_ALL` | `Date`（民國年如 `1150731`）, `Code`, `Name`, `ClosingPrice`, `Change` |
| **上市除權息預告表** | 證交所 TWSE | `https://openapi.twse.com.tw/v1/exchangeReport/TWT48U_ALL` | `Date`（除息日民國年）, `Code`, `Name`, `Exdividend`（息/權/權息）, `CashDividend`, `StockDividendRatio` |
| **上櫃盤後收盤價**（含多數債券 ETF，如 00679B、00687B、00937B） | 櫃買中心 TPEx | `https://www.tpex.org.tw/openapi/v1/tpex_mainboard_daily_close_quotes` | `Date`（民國年）, `SecuritiesCompanyCode`, `CompanyName`, `Close` |
| **上櫃除權息預告表** | 櫃買中心 TPEx | `https://www.tpex.org.tw/openapi/v1/tpex_exright_prepost` | `SecuritiesCompanyCode`, `CompanyName`, `ExRrightsExDividendDate`（※官方拼寫多一個 `r`）, `CashDividend`, `StockDividendRatio` |

> **開發避坑註記**：
> 1. **數值與日期處理**：四個端點回傳數值皆為字串且可能帶空白，需先 `.trim()` 再轉 `double`；民國年 `YYYMMDD` 轉換公式為 `西元年 = int(YYY) + 1911`。
> 2. **歷史配息累積**：OpenAPI `TWT48U_ALL` 與 `tpex_exright_prepost` 僅提供即將到來的除息預告（TWSE OpenAPI v1 無 `TWT49U_ALL` 端點）。因此 **GitHub Actions 須將每日新公告 Upsert 合併進歷史 JSON 檔案**（以 `(code, ex_date)` 為複合主鍵），自動累積完整年度配息資料庫。
> 3. **ETF 篩選規則**：為縮減檔案體積，管線可保留 `Code` 以 `00` 開頭（如 `0050`、`00679B`、`00919`）的上市櫃 ETF，或依需求一併保留常見存股個股（全部上市櫃精簡後仍僅約 150–250 KB，極輕量）。
> 4. **授權合規（政府資料開放授權條款第 1 版）**：支援免費商用，但**強制要求顯名標示來源**且**禁止使用證交所／櫃買中心官方 Logo**（見第 5 節文案）。

### 3.2 零成本資料管線架構（GitHub Actions → GitHub Pages）

```text
[GitHub Actions Cron] (週一~週五 15:30 & 18:30 台北時間)
        │
        ├─ GET TWSE STOCK_DAY_ALL + TPEx daily_close_quotes
        │      └─ 清洗轉西元日期、去空白 → 產出 etf_prices.json (~80KB)
        │
        ├─ GET TWSE TWT48U_ALL + TPEx tpex_exright_prepost
        │      └─ 與既有的 etf_dividends.json 依 (code, ex_date) 合併 → 產出 etf_dividends.json (~50KB)
        │
        └─ 產出 meta.json (含 version / updated_at / sha256)
               │
               ▼
[GitHub Pages 靜態託管 ($0/月，自帶全球 CDN)]
   https://<username>.github.io/tw-etf-data/
     ├── meta.json
     ├── etf_prices.json
     └── etf_dividends.json
               │
               ▼
[Flutter App 啟動同步邏輯]
  1. 讀取本地 SQLite 快取立即渲染畫面（離線可用，0 等待）。
  2. 背景 GET meta.json，若 version > 本地版本（且距上次更新 > 4 小時），才下載對應 JSON 並寫入 SQLite。
```

### 3.3 靜態 JSON 精簡格式範例
- **`meta.json`**：
```json
{
  "version": "2026-12-26T18:30:00+08:00",
  "prices_date": "2026-12-26",
  "prices_count": 268,
  "dividends_count": 1420
}
```
- **`etf_prices.json`**（鍵值精簡以減少流量）：
```json
[
  {"c": "0050", "n": "元大台灣50", "m": "TWSE", "p": 195.50, "chg": 1.20, "d": "2026-12-26"},
  {"c": "00679B", "n": "元大美債20年", "m": "TPEX", "p": 30.15, "chg": -0.10, "d": "2026-12-26"}
]
```
- **`etf_dividends.json`**：
```json
[
  {"c": "00878", "n": "國泰永續高股息", "ex": "2026-11-18", "cash": 0.55, "stock": 0.0, "src": "TWSE"}
]
```

---

## 4. 本地 SQLite 資料表設計（Drift / SQLite）

```sql
-- 1. 券商帳戶表
CREATE TABLE brokers (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL,                  -- 例：國泰證券、富邦證券
  color_hex TEXT NOT NULL DEFAULT '#2E7D32',
  fee_discount REAL NOT NULL DEFAULT 0.28, -- 手續費折數 (0.28 = 2.8折)
  min_fee INTEGER NOT NULL DEFAULT 1,      -- 最低手續費（元）
  created_at TEXT NOT NULL
);

-- 2. 交易明細表（持股與均價由明細彙總計算，確保帳務精準且可回溯除息日持有股數）
CREATE TABLE transactions (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  broker_id INTEGER NOT NULL REFERENCES brokers(id) ON DELETE CASCADE,
  etf_code TEXT NOT NULL,              -- 例：00878、00679B
  tx_type TEXT NOT NULL CHECK(tx_type IN ('BUY', 'SELL')),
  tx_date TEXT NOT NULL,               -- ISO 8601: YYYY-MM-DD
  shares INTEGER NOT NULL,             -- 股數（整數，1 張 = 1000 股）
  price REAL NOT NULL,                 -- 成交單價
  fee INTEGER NOT NULL DEFAULT 0,      -- 手續費（元）
  tax INTEGER NOT NULL DEFAULT 0,      -- 證交稅（元，買進為 0）
  note TEXT,
  created_at TEXT NOT NULL
);
CREATE INDEX idx_tx_code_date ON transactions(etf_code, tx_date);

-- 3. 實際領息紀錄表（支援自動套用公告配息，或由用戶手動覆寫實領金額與匯費）
CREATE TABLE dividend_records (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  broker_id INTEGER NOT NULL REFERENCES brokers(id) ON DELETE CASCADE,
  etf_code TEXT NOT NULL,
  ex_date TEXT NOT NULL,               -- 除息日 YYYY-MM-DD
  pay_date TEXT,                       -- 預估/實際入帳日（選填）
  shares_held INTEGER NOT NULL,        -- 除息前持有股數
  cash_per_share REAL NOT NULL,        -- 每股現金股利
  gross_amount INTEGER NOT NULL,       -- 稅前股利總額
  remittance_fee INTEGER NOT NULL DEFAULT 10, -- 跨行匯費（預設 10，可改 0）
  net_amount INTEGER NOT NULL,         -- 實領淨額
  is_confirmed INTEGER NOT NULL DEFAULT 0,    -- 0=預估, 1=已確認入帳
  UNIQUE(broker_id, etf_code, ex_date)
);

-- 4. 盤後收盤價快取表（來自 GitHub Pages etf_prices.json）
CREATE TABLE cached_prices (
  etf_code TEXT PRIMARY KEY,
  name TEXT NOT NULL,
  market TEXT NOT NULL,                -- 'TWSE' | 'TPEX'
  close_price REAL NOT NULL,
  price_change REAL NOT NULL DEFAULT 0,
  trade_date TEXT NOT NULL             -- YYYY-MM-DD
);

-- 5. 除權息公告快取表（來自 GitHub Pages etf_dividends.json）
CREATE TABLE cached_dividends (
  etf_code TEXT NOT NULL,
  name TEXT NOT NULL,
  ex_date TEXT NOT NULL,               -- YYYY-MM-DD
  cash_dividend REAL NOT NULL DEFAULT 0,
  stock_dividend REAL NOT NULL DEFAULT 0,
  source TEXT NOT NULL,                -- 'TWSE' | 'TPEX'
  PRIMARY KEY (etf_code, ex_date)
);
CREATE INDEX idx_div_ex_date ON cached_dividends(ex_date);
```

---

## 5. Google Play 商店上架素材草稿（繁體中文）

### 5.1 商店名稱（上限 30 字元）
- **主推版（21 字）**：`存息日曆 - 台股ETF配息月曆與跨券商含息均價`
- **備選版（20 字）**：`台股ETF配息日曆 - 跨券商存股記帳與含息均價`

### 5.2 簡短說明（上限 80 字元）
- **文案（67 字）**：
  > 免登入、零廣告的台股ETF存股工具！整合跨券商持股、自動算含息均價與每月預估領息，附桌面Widget小工具，一眼掌握你的被動現金流。

### 5.3 核心 ASO 關鍵字清單
- **核心詞**：台股 ETF、ETF 配息日曆、存股記帳、含息均價、跨券商記帳
- **長尾詞**：高股息配息表、月配息日曆、債券 ETF 配息、零股成本計算、領息計算機、存股 Widget、免登入記帳

### 5.4 必要資料來源顯名聲明與投資免責聲明
*(須放置於 Google Play 商店詳細說明底部 ＋ App 內「設定／關於與資料來源」頁面)*

> **【資料來源聲明】**
> 本應用程式之盤後收盤行情與除權息公告資料，取自「臺灣證券交易所（TWSE）」與「證券櫃檯買賣中心（TPEx）」所提供之政府開放資料（OpenAPI）。
> 本開放資料依「政府資料開放授權條款－第 1 版（Open Government Data License, version 1.0）」進行公眾釋出，使用者於遵守本條款各項規定之前提下，得利用之。授權條款網址：https://data.gov.tw/license
> 本應用程式為獨立開發之個人記帳與試算工具，與臺灣證券交易所及證券櫃檯買賣中心無任何隸屬、合作或背書關係。
>
> **【投資免責聲明】**
> 本應用程式僅提供盤後公開資料整理、個人記帳及試算參考，**不提供盤中即時報價，亦不構成任何形式之投資建議或買賣邀約**。實際配息金額、除息日、入帳日及交易成本請以各投信公司、證券商及公開資訊觀測站之正式公告為準，使用者應自行評估投資風險。

---

## 6. 1–2 週末開發里程碑（Checklist）

- **週末 1（資料管線 ＋ 核心記帳與計算）**
  - [ ] 建立資料儲存庫與 GitHub Actions Python 腳本，驗證產出 `meta.json`、`etf_prices.json`、`etf_dividends.json` 並啟用 GitHub Pages。
  - [ ] 建立 Flutter 專案、Drift SQLite Schema、啟動快取同步模組。
  - [ ] 完成 3 個核心頁面：總覽頁（含息均價＋總報酬）、新增交易頁、配息月曆頁。
- **週末 2（Widget ＋ 買斷付費 ＋ 封測送審）**
  - [ ] 實作 1–2 款 Android 桌面 Widget（`home_widget`）與本地 JSON 備份還原。
  - [ ] 串接 Google Play Billing（`in_app_purchase` 一次性買斷 `pro_lifetime_unlock` NT$190＋恢復購買），並在 Play Console 申請 15% 抽成計畫與填寫 W-8BEN。
  - [ ] 用 GitHub Pages 架設隱私權政策頁面，完成 4–6 張痛點大字截圖，打包 AAB 送入封閉測試軌道並啟動 12 人／14 天互測。
