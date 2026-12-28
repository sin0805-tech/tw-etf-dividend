"""Unit tests for data-pipeline/fetch_etf_data.py."""

from __future__ import annotations

import datetime as dt
import hashlib
import json
import sys
import tempfile
import unittest
from pathlib import Path

PIPELINE_DIR = Path(__file__).resolve().parent
if str(PIPELINE_DIR) not in sys.path:
    sys.path.insert(0, str(PIPELINE_DIR))

import fetch_etf_data as pipeline  # noqa: E402


class TestRocDateAndNumericParsing(unittest.TestCase):
    def test_parse_roc_date_formats(self) -> None:
        self.assertEqual(pipeline.parse_roc_date("1150731"), "2026-07-31")
        self.assertEqual(pipeline.parse_roc_date("115/07/31"), "2026-07-31")
        self.assertEqual(pipeline.parse_roc_date("115/7/5"), "2026-07-05")
        self.assertEqual(pipeline.parse_roc_date("115-12-26"), "2026-12-26")
        self.assertEqual(pipeline.parse_roc_date(" 115年11月18日 "), "2026-11-18")
        self.assertEqual(pipeline.parse_roc_date("990105"), "2010-01-05")
        self.assertEqual(pipeline.parse_roc_date("2026-12-26"), "2026-12-26")

    def test_parse_roc_date_invalid(self) -> None:
        for bad in (None, "", "   ", "--", "---", "1150230", "1151301", "invalid"):
            self.assertIsNone(pipeline.parse_roc_date(bad), f"Expected None for {bad!r}")

    def test_parse_float_dirty_values(self) -> None:
        self.assertEqual(pipeline.parse_float(" 195.50 "), 195.5)
        self.assertEqual(pipeline.parse_float("1,020.25"), 1020.25)
        self.assertEqual(pipeline.parse_float("+0.35"), 0.35)
        self.assertEqual(pipeline.parse_float("-0.10"), -0.1)
        self.assertEqual(pipeline.parse_float("X0.00", allow_x_zero=True), 0.0)
        self.assertIsNone(pipeline.parse_float("X0.00", allow_x_zero=False))
        for bad in (None, "", "  ", "-", "--", "---", "----", "N/A", "null", "除息", "NaN", "inf"):
            self.assertIsNone(pipeline.parse_float(bad), f"Expected None for {bad!r}")


class TestExchangeParsers(unittest.TestCase):
    def test_parse_twse_prices_filters_etf_and_skips_dirty(self) -> None:
        rows = [
            {
                "Date": "1151226",
                "Code": " 0050 ",
                "Name": " 元大台灣50　",
                "ClosingPrice": " 195.50 ",
                "Change": " 1.2000 ",
            },
            {
                "Date": "1151226",
                "Code": "2330",
                "Name": "台積電",
                "ClosingPrice": "1,050.00",
                "Change": "10.00",
            },
            {
                "Date": "1151226",
                "Code": "00878",
                "Name": "國泰永續高股息",
                "ClosingPrice": "---",
                "Change": "X0.00",
            },
            {
                "Date": "1151226",
                "Code": "0056",
                "Name": "元大高股息",
                "ClosingPrice": "38.25",
                "Change": "X0.00",
            },
        ]
        etfs = pipeline.parse_twse_prices(rows, include_all_stocks=False)
        self.assertEqual(
            etfs,
            [
                {"c": "0050", "n": "元大台灣50", "m": "TWSE", "p": 195.5, "chg": 1.2, "d": "2026-12-26"},
                {"c": "0056", "n": "元大高股息", "m": "TWSE", "p": 38.25, "chg": 0.0, "d": "2026-12-26"},
            ],
        )

        all_stocks = pipeline.parse_twse_prices(rows, include_all_stocks=True)
        self.assertEqual(len(all_stocks), 3)
        self.assertEqual(all_stocks[1]["c"], "2330")
        self.assertEqual(all_stocks[1]["p"], 1050.0)

    def test_parse_tpex_prices(self) -> None:
        rows = [
            {
                "Date": "115/12/26",
                "SecuritiesCompanyCode": "00679B",
                "CompanyName": " 元大美債20年 ",
                "Close": "30.15",
                "Change": "-0.10",
            },
            {
                "Date": "115/12/26",
                "SecuritiesCompanyCode": "00687B",
                "CompanyName": "國泰20年美債",
                "Close": "--",
                "Change": "--",
            },
            {
                "Date": "115/12/26",
                "SecuritiesCompanyCode": "8069",
                "CompanyName": "元太",
                "Close": "280.00",
                "Change": "+2.50",
            },
        ]
        parsed = pipeline.parse_tpex_prices(rows)
        self.assertEqual(
            parsed,
            [{"c": "00679B", "n": "元大美債20年", "m": "TPEX", "p": 30.15, "chg": -0.1, "d": "2026-12-26"}],
        )

    def test_parse_twse_dividends(self) -> None:
        rows = [
            {
                "Date": "1151118",
                "Code": "00878",
                "Name": "國泰永續高股息",
                "Exdividend": "息",
                "CashDividend": " 0.550000 ",
                "StockDividendRatio": "",
            },
            {
                "Date": "1151118",
                "Code": "00919",
                "Name": "群益台灣精選高息",
                "Exdividend": "息",
                "CashDividend": "--",
                "StockDividendRatio": "0.0",
            },
            {
                "Date": "1151120",
                "Code": "2330",
                "Name": "台積電",
                "Exdividend": "息",
                "CashDividend": "4.5",
                "StockDividendRatio": "0",
            },
        ]
        parsed = pipeline.parse_twse_dividends(rows)
        self.assertEqual(
            parsed,
            [{"c": "00878", "n": "國泰永續高股息", "ex": "2026-11-18", "cash": 0.55, "stock": 0.0, "src": "TWSE"}],
        )

    def test_parse_tpex_dividends_handles_official_typo(self) -> None:
        rows = [
            {
                "SecuritiesCompanyCode": "00679B",
                "CompanyName": "元大美債20年",
                "ExRrightsExDividendDate": "115/11/19",
                "CashDividend": " 0.2800 ",
                "StockDividendRatio": "---",
            },
            {
                "SecuritiesCompanyCode": "00937B",
                "CompanyName": "群益ESG投等債20+",
                "ExRrightsExDividendDate": "1151203",
                "CashDividend": "0.082",
                "StockDividendRatio": "",
            },
            {
                "SecuritiesCompanyCode": "00751B",
                "CompanyName": "元大AAA至A公司債",
                "ExRrightsExDividendDate": "",
                "CashDividend": "0.45",
                "StockDividendRatio": "0",
            },
        ]
        parsed = pipeline.parse_tpex_dividends(rows)
        self.assertEqual(
            parsed,
            [
                {"c": "00679B", "n": "元大美債20年", "ex": "2026-11-19", "cash": 0.28, "stock": 0.0, "src": "TPEX"},
                {"c": "00937B", "n": "群益ESG投等債20+", "ex": "2026-12-03", "cash": 0.082, "stock": 0.0, "src": "TPEX"},
            ],
        )


class TestUpsertAndPipeline(unittest.TestCase):
    def test_upsert_dividends_preserves_history_and_updates_matches(self) -> None:
        existing = [
            {"c": "00878", "n": "國泰永續高股息", "ex": "2026-08-18", "cash": 0.50, "stock": 0.0, "src": "TWSE"},
            {"c": "00878", "n": "國泰永續高股息", "ex": "2026-11-18", "cash": 0.52, "stock": 0.0, "src": "TWSE"},
        ]
        incoming = [
            {"c": "00878", "n": "國泰永續高股息", "ex": "2026-11-18", "cash": 0.55, "stock": 0.0, "src": "TWSE"},
            {"c": "00679B", "n": "元大美債20年", "ex": "2026-11-19", "cash": 0.28, "stock": 0.0, "src": "TPEX"},
        ]
        merged = pipeline.upsert_dividends(existing, incoming)
        self.assertEqual(len(merged), 3)
        # Sorted by (ex, c) ascending
        self.assertEqual(merged[0]["ex"], "2026-08-18")
        self.assertEqual(merged[0]["cash"], 0.50)
        self.assertEqual(merged[1]["c"], "00878")
        self.assertEqual(merged[1]["ex"], "2026-11-18")
        self.assertEqual(merged[1]["cash"], 0.55)
        self.assertEqual(merged[2]["c"], "00679B")
        self.assertEqual(merged[2]["src"], "TPEX")

    def test_run_pipeline_writes_outputs_and_stable_meta(self) -> None:
        fixtures = {
            pipeline.TWSE_PRICES_URL: [
                {"Date": "1151226", "Code": "0050", "Name": "元大台灣50", "ClosingPrice": "195.50", "Change": "1.20"},
            ],
            pipeline.TPEX_PRICES_URL: [
                {"Date": "115/12/26", "SecuritiesCompanyCode": "00679B", "CompanyName": "元大美債20年", "Close": "30.15", "Change": "-0.10"},
            ],
            pipeline.TWSE_DIVIDENDS_URL: [
                {"Date": "1151118", "Code": "00878", "Name": "國泰永續高股息", "CashDividend": "0.55", "StockDividendRatio": "0"},
            ],
            pipeline.TPEX_DIVIDENDS_URL: [
                {"SecuritiesCompanyCode": "00679B", "CompanyName": "元大美債20年", "ExRrightsExDividendDate": "115/11/19", "CashDividend": "0.28", "StockDividendRatio": ""},
            ],
        }
        fixed_now = dt.datetime(2026, 12, 26, 18, 30, 0, tzinfo=pipeline.TAIPEI_TZ)

        with tempfile.TemporaryDirectory() as tmp:
            out_dir = Path(tmp)
            # Seed existing historical dividend
            (out_dir / "etf_dividends.json").write_text(
                json.dumps(
                    [{"c": "0056", "n": "元大高股息", "ex": "2026-10-22", "cash": 1.07, "stock": 0.0, "src": "TWSE"}],
                    ensure_ascii=False,
                ),
                encoding="utf-8",
            )

            meta1 = pipeline.run_pipeline(
                out_dir,
                fetcher=lambda url: fixtures[url],
                now=fixed_now,
            )

            prices_bytes = (out_dir / "etf_prices.json").read_bytes()
            divs_bytes = (out_dir / "etf_dividends.json").read_bytes()
            meta_disk = json.loads((out_dir / "meta.json").read_text(encoding="utf-8"))

            self.assertEqual(meta1, meta_disk)
            self.assertEqual(meta1["version"], "2026-12-26T18:30:00+08:00")
            self.assertEqual(meta1["prices_date"], "2026-12-26")
            self.assertEqual(meta1["prices_count"], 2)
            self.assertEqual(meta1["dividends_count"], 3)
            self.assertEqual(meta1["prices_sha256"], hashlib.sha256(prices_bytes).hexdigest())
            self.assertEqual(meta1["dividends_sha256"], hashlib.sha256(divs_bytes).hexdigest())

            # Re-running with identical data preserves version timestamp
            later = fixed_now + dt.timedelta(hours=3)
            meta2 = pipeline.run_pipeline(
                out_dir,
                fetcher=lambda url: fixtures[url],
                now=later,
            )
            self.assertEqual(meta2["version"], "2026-12-26T18:30:00+08:00")

            # Force version bumps timestamp
            meta3 = pipeline.run_pipeline(
                out_dir,
                fetcher=lambda url: fixtures[url],
                now=later,
                force_version=True,
            )
            self.assertEqual(meta3["version"], "2026-12-26T21:30:00+08:00")


if __name__ == "__main__":
    unittest.main()
