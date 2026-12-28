#!/usr/bin/env python3
"""Fetch TWSE/TPEx OpenAPI ETF closing prices and dividend announcements.

Uses only the Python 3.12 standard library so it runs anywhere with zero
external dependencies. Outputs compact JSON files matching docs/MVP_SPEC.md:
  - meta.json
  - etf_prices.json
  - etf_dividends.json
"""

from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import json
import re
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any, Callable

TAIPEI_TZ = dt.timezone(dt.timedelta(hours=8))

TWSE_PRICES_URL = "https://openapi.twse.com.tw/v1/exchangeReport/STOCK_DAY_ALL"
TWSE_DIVIDENDS_URL = "https://openapi.twse.com.tw/v1/exchangeReport/TWT48U_ALL"
TPEX_PRICES_URL = "https://www.tpex.org.tw/openapi/v1/tpex_mainboard_daily_close_quotes"
TPEX_DIVIDENDS_URL = "https://www.tpex.org.tw/openapi/v1/tpex_exright_prepost"

DEFAULT_OUTPUT_DIR = Path(__file__).resolve().parent.parent / "docs" / "data"
USER_AGENT = "tw-etf-dividend-data-pipeline/1.0 (+https://github.com/)"

_MISSING_TOKENS = {"", "-", "--", "---", "----", "N/A", "NA", "NULL", "NONE", "NAN"}
_ROC_YMD_COMPACT_RE = re.compile(r"^(\d{2,3})(\d{2})(\d{2})$")
_ROC_YMD_SEP_RE = re.compile(r"^(\d{2,3})\s*[/\-\.年]\s*(\d{1,2})\s*[/\-\.月]\s*(\d{1,2})\s*日?$")
_ISO_DATE_RE = re.compile(r"^(\d{4})-(\d{2})-(\d{2})$")


def parse_roc_date(raw: Any) -> str | None:
    """Convert ROC date string (e.g. '1150731', '115/07/31', '115年7月31日') to ISO YYYY-MM-DD."""
    if raw is None:
        return None
    text = str(raw).strip()
    if not text or text.upper() in _MISSING_TOKENS:
        return None

    iso_match = _ISO_DATE_RE.match(text)
    if iso_match:
        year, month, day = (int(g) for g in iso_match.groups())
    else:
        sep_match = _ROC_YMD_SEP_RE.match(text)
        if sep_match:
            roc_year, month, day = (int(g) for g in sep_match.groups())
            year = roc_year + 1911
        else:
            compact_match = _ROC_YMD_COMPACT_RE.match(text)
            if not compact_match:
                return None
            roc_year, month, day = (int(g) for g in compact_match.groups())
            year = roc_year + 1911

    try:
        return dt.date(year, month, day).isoformat()
    except ValueError:
        return None


def parse_float(raw: Any, *, allow_x_zero: bool = False) -> float | None:
    """Safely parse numeric string with whitespace, commas, and placeholder guards."""
    if raw is None:
        return None
    text = str(raw).strip().replace(",", "")
    if not text or text.upper() in _MISSING_TOKENS:
        return None
    if text.upper().startswith("X"):
        return 0.0 if allow_x_zero else None
    # Strip trailing non-breaking spaces or leading '+' sign
    text = text.replace("\u3000", "").strip()
    if text.startswith("+"):
        text = text[1:].strip()
    if not text or text.upper() in _MISSING_TOKENS:
        return None
    try:
        value = float(text)
    except ValueError:
        return None
    # Guard against NaN / Inf without importing math
    if value != value or value in (float("inf"), float("-inf")):
        return None
    return value


def clean_str(raw: Any) -> str:
    """Strip normal and full-width whitespace from API string fields."""
    if raw is None:
        return ""
    return str(raw).replace("\u3000", " ").strip()


def is_target_security(code: str, *, include_all_stocks: bool = False) -> bool:
    """Filter securities by code. Defaults to ETFs (codes starting with '00')."""
    if not code:
        return False
    if include_all_stocks:
        return True
    return code.startswith("00")


def parse_twse_prices(
    rows: list[dict[str, Any]],
    *,
    include_all_stocks: bool = False,
) -> list[dict[str, Any]]:
    """Parse TWSE STOCK_DAY_ALL rows into normalized price dicts."""
    result: list[dict[str, Any]] = []
    for row in rows:
        if not isinstance(row, dict):
            continue
        code = clean_str(row.get("Code"))
        if not is_target_security(code, include_all_stocks=include_all_stocks):
            continue
        name = clean_str(row.get("Name"))
        close_price = parse_float(row.get("ClosingPrice"))
        trade_date = parse_roc_date(row.get("Date"))
        if not name or close_price is None or close_price <= 0 or not trade_date:
            continue
        change = parse_float(row.get("Change"), allow_x_zero=True)
        result.append(
            {
                "c": code,
                "n": name,
                "m": "TWSE",
                "p": round(close_price, 4),
                "chg": round(change if change is not None else 0.0, 4),
                "d": trade_date,
            }
        )
    return result


def parse_tpex_prices(
    rows: list[dict[str, Any]],
    *,
    include_all_stocks: bool = False,
) -> list[dict[str, Any]]:
    """Parse TPEx tpex_mainboard_daily_close_quotes rows into normalized price dicts."""
    result: list[dict[str, Any]] = []
    for row in rows:
        if not isinstance(row, dict):
            continue
        code = clean_str(row.get("SecuritiesCompanyCode"))
        if not is_target_security(code, include_all_stocks=include_all_stocks):
            continue
        name = clean_str(row.get("CompanyName"))
        close_price = parse_float(row.get("Close"))
        trade_date = parse_roc_date(row.get("Date"))
        if not name or close_price is None or close_price <= 0 or not trade_date:
            continue
        change = parse_float(row.get("Change"), allow_x_zero=True)
        result.append(
            {
                "c": code,
                "n": name,
                "m": "TPEX",
                "p": round(close_price, 4),
                "chg": round(change if change is not None else 0.0, 4),
                "d": trade_date,
            }
        )
    return result


def parse_twse_dividends(
    rows: list[dict[str, Any]],
    *,
    include_all_stocks: bool = False,
) -> list[dict[str, Any]]:
    """Parse TWSE TWT48U_ALL rows into normalized dividend dicts."""
    result: list[dict[str, Any]] = []
    for row in rows:
        if not isinstance(row, dict):
            continue
        code = clean_str(row.get("Code"))
        if not is_target_security(code, include_all_stocks=include_all_stocks):
            continue
        name = clean_str(row.get("Name"))
        ex_date = parse_roc_date(row.get("Date"))
        if not name or not ex_date:
            continue
        cash = parse_float(row.get("CashDividend"))
        stock = parse_float(row.get("StockDividendRatio"))
        cash_val = round(cash, 6) if cash is not None and cash > 0 else 0.0
        stock_val = round(stock, 6) if stock is not None and stock > 0 else 0.0
        if cash_val <= 0.0 and stock_val <= 0.0:
            continue
        result.append(
            {
                "c": code,
                "n": name,
                "ex": ex_date,
                "cash": cash_val,
                "stock": stock_val,
                "src": "TWSE",
            }
        )
    return result


def parse_tpex_dividends(
    rows: list[dict[str, Any]],
    *,
    include_all_stocks: bool = False,
) -> list[dict[str, Any]]:
    """Parse TPEx tpex_exright_prepost rows into normalized dividend dicts.

    Note: TPEx OpenAPI officially misspells the ex-date field as
    'ExRrightsExDividendDate' (extra 'r').
    """
    result: list[dict[str, Any]] = []
    for row in rows:
        if not isinstance(row, dict):
            continue
        code = clean_str(row.get("SecuritiesCompanyCode"))
        if not is_target_security(code, include_all_stocks=include_all_stocks):
            continue
        name = clean_str(row.get("CompanyName"))
        raw_ex_date = (
            row.get("ExRrightsExDividendDate")
            or row.get("ExRightsExDividendDate")
            or row.get("ExDividendDate")
        )
        ex_date = parse_roc_date(raw_ex_date)
        if not name or not ex_date:
            continue
        cash = parse_float(row.get("CashDividend"))
        stock = parse_float(row.get("StockDividendRatio"))
        cash_val = round(cash, 6) if cash is not None and cash > 0 else 0.0
        stock_val = round(stock, 6) if stock is not None and stock > 0 else 0.0
        if cash_val <= 0.0 and stock_val <= 0.0:
            continue
        result.append(
            {
                "c": code,
                "n": name,
                "ex": ex_date,
                "cash": cash_val,
                "stock": stock_val,
                "src": "TPEX",
            }
        )
    return result


def merge_prices(
    *price_lists: list[dict[str, Any]],
) -> list[dict[str, Any]]:
    """Merge price lists deduplicating by code (keeping the latest trade date)."""
    by_code: dict[str, dict[str, Any]] = {}
    for items in price_lists:
        for item in items:
            code = item["c"]
            existing = by_code.get(code)
            if existing is None or item["d"] >= existing["d"]:
                by_code[code] = item
    return [by_code[code] for code in sorted(by_code)]


def upsert_dividends(
    existing: list[dict[str, Any]],
    incoming: list[dict[str, Any]],
) -> list[dict[str, Any]]:
    """Upsert dividend records keyed by (c, ex), preserving historical entries."""
    records: dict[tuple[str, str], dict[str, Any]] = {}
    for item in existing:
        if not isinstance(item, dict):
            continue
        code = clean_str(item.get("c"))
        ex_date = parse_roc_date(item.get("ex"))
        if not code or not ex_date:
            continue
        cash = parse_float(item.get("cash"))
        stock = parse_float(item.get("stock"))
        records[(code, ex_date)] = {
            "c": code,
            "n": clean_str(item.get("n")),
            "ex": ex_date,
            "cash": round(cash if cash is not None and cash > 0 else 0.0, 6),
            "stock": round(stock if stock is not None and stock > 0 else 0.0, 6),
            "src": clean_str(item.get("src")) or "TWSE",
        }

    for item in incoming:
        if not isinstance(item, dict):
            continue
        code = clean_str(item.get("c"))
        ex_date = parse_roc_date(item.get("ex"))
        if not code or not ex_date:
            continue
        cash = parse_float(item.get("cash"))
        stock = parse_float(item.get("stock"))
        records[(code, ex_date)] = {
            "c": code,
            "n": clean_str(item.get("n")),
            "ex": ex_date,
            "cash": round(cash if cash is not None and cash > 0 else 0.0, 6),
            "stock": round(stock if stock is not None and stock > 0 else 0.0, 6),
            "src": clean_str(item.get("src")) or "TWSE",
        }

    return [records[key] for key in sorted(records, key=lambda k: (k[1], k[0]))]


def dump_compact_json_bytes(data: Any) -> bytes:
    """Serialize JSON deterministically as compact UTF-8 bytes."""
    text = json.dumps(data, ensure_ascii=False, separators=(",", ":")) + "\n"
    return text.encode("utf-8")


def dump_pretty_json_bytes(data: Any) -> bytes:
    """Serialize JSON deterministically as readable UTF-8 bytes."""
    text = json.dumps(data, ensure_ascii=False, indent=2) + "\n"
    return text.encode("utf-8")


def sha256_hex(payload: bytes) -> str:
    return hashlib.sha256(payload).hexdigest()


def build_meta(
    prices: list[dict[str, Any]],
    dividends: list[dict[str, Any]],
    prices_bytes: bytes,
    dividends_bytes: bytes,
    *,
    now: dt.datetime | None = None,
    previous_meta: dict[str, Any] | None = None,
    force_version: bool = False,
) -> dict[str, Any]:
    """Build meta.json content aligned with docs/MVP_SPEC.md section 3.2 & 3.3."""
    current_time = now.astimezone(TAIPEI_TZ) if now else dt.datetime.now(TAIPEI_TZ)
    prices_sha = sha256_hex(prices_bytes)
    dividends_sha = sha256_hex(dividends_bytes)

    prices_date = max(
        (item["d"] for item in prices if item.get("d")),
        default=current_time.date().isoformat(),
    )

    version = current_time.replace(microsecond=0).isoformat()
    if (
        not force_version
        and isinstance(previous_meta, dict)
        and previous_meta.get("prices_sha256") == prices_sha
        and previous_meta.get("dividends_sha256") == dividends_sha
        and previous_meta.get("version")
    ):
        version = str(previous_meta["version"])

    return {
        "version": version,
        "prices_date": prices_date,
        "prices_count": len(prices),
        "dividends_count": len(dividends),
        "prices_sha256": prices_sha,
        "dividends_sha256": dividends_sha,
    }


def load_json_file(path: Path, default: Any) -> Any:
    """Load JSON file if it exists, otherwise return default."""
    if not path.exists():
        return default
    with path.open("r", encoding="utf-8") as handle:
        return json.load(handle)


def fetch_json_url(url: str, *, timeout: int = 30, retries: int = 2) -> list[dict[str, Any]]:
    """Fetch JSON array from an official OpenAPI endpoint with retry."""
    last_error: Exception | None = None
    for attempt in range(retries + 1):
        req = urllib.request.Request(
            url,
            headers={
                "User-Agent": USER_AGENT,
                "Accept": "application/json",
            },
            method="GET",
        )
        try:
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                raw_bytes = resp.read()
            payload = json.loads(raw_bytes.decode("utf-8-sig"))
            if not isinstance(payload, list):
                raise ValueError(f"Expected JSON list from {url}, got {type(payload).__name__}")
            return payload
        except (urllib.error.URLError, TimeoutError, json.JSONDecodeError, ValueError) as exc:
            last_error = exc
            if attempt < retries:
                time.sleep(1.5 * (attempt + 1))
    raise RuntimeError(f"Failed to fetch {url}: {last_error}")


def run_pipeline(
    output_dir: Path,
    *,
    include_all_stocks: bool = False,
    timeout: int = 30,
    retries: int = 2,
    allow_partial: bool = False,
    force_version: bool = False,
    fetcher: Callable[[str], list[dict[str, Any]]] | None = None,
    now: dt.datetime | None = None,
) -> dict[str, Any]:
    """Execute full fetch -> normalize -> upsert -> write pipeline."""
    do_fetch = fetcher or (lambda url: fetch_json_url(url, timeout=timeout, retries=retries))

    def safe_fetch(url: str, label: str) -> list[dict[str, Any]]:
        try:
            return do_fetch(url)
        except Exception as exc:  # noqa: BLE001
            if allow_partial:
                print(f"[WARN] {label} fetch failed (continuing partial): {exc}", file=sys.stderr)
                return []
            raise

    twse_price_rows = safe_fetch(TWSE_PRICES_URL, "TWSE STOCK_DAY_ALL")
    tpex_price_rows = safe_fetch(TPEX_PRICES_URL, "TPEx daily_close_quotes")
    twse_div_rows = safe_fetch(TWSE_DIVIDENDS_URL, "TWSE TWT48U_ALL")
    tpex_div_rows = safe_fetch(TPEX_DIVIDENDS_URL, "TPEx tpex_exright_prepost")

    prices_path = output_dir / "etf_prices.json"
    dividends_path = output_dir / "etf_dividends.json"
    meta_path = output_dir / "meta.json"

    existing_prices = load_json_file(prices_path, [])
    existing_dividends = load_json_file(dividends_path, [])
    previous_meta = load_json_file(meta_path, None)

    twse_prices = parse_twse_prices(twse_price_rows, include_all_stocks=include_all_stocks)
    tpex_prices = parse_tpex_prices(tpex_price_rows, include_all_stocks=include_all_stocks)

    if allow_partial and (not twse_prices or not tpex_prices) and isinstance(existing_prices, list):
        # Preserve prior market quotes when one side temporarily fails
        fallback_twse = [r for r in existing_prices if r.get("m") == "TWSE"] if not twse_prices else []
        fallback_tpex = [r for r in existing_prices if r.get("m") == "TPEX"] if not tpex_prices else []
        prices = merge_prices(fallback_twse, fallback_tpex, twse_prices, tpex_prices)
    else:
        prices = merge_prices(twse_prices, tpex_prices)

    twse_divs = parse_twse_dividends(twse_div_rows, include_all_stocks=include_all_stocks)
    tpex_divs = parse_tpex_dividends(tpex_div_rows, include_all_stocks=include_all_stocks)
    dividends = upsert_dividends(
        existing_dividends if isinstance(existing_dividends, list) else [],
        twse_divs + tpex_divs,
    )

    output_dir.mkdir(parents=True, exist_ok=True)
    prices_bytes = dump_compact_json_bytes(prices)
    dividends_bytes = dump_compact_json_bytes(dividends)
    meta = build_meta(
        prices,
        dividends,
        prices_bytes,
        dividends_bytes,
        now=now,
        previous_meta=previous_meta if isinstance(previous_meta, dict) else None,
        force_version=force_version,
    )
    meta_bytes = dump_pretty_json_bytes(meta)

    prices_path.write_bytes(prices_bytes)
    dividends_path.write_bytes(dividends_bytes)
    meta_path.write_bytes(meta_bytes)

    return meta


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Fetch TWSE/TPEx OpenAPI data and generate static JSON files for GitHub Pages."
    )
    parser.add_argument(
        "--output-dir",
        type=Path,
        default=DEFAULT_OUTPUT_DIR,
        help=f"Directory to write meta.json, etf_prices.json, etf_dividends.json (default: {DEFAULT_OUTPUT_DIR})",
    )
    parser.add_argument(
        "--include-all-stocks",
        action="store_true",
        help="Include all listed/OTC stocks instead of only ETFs (codes starting with '00').",
    )
    parser.add_argument(
        "--timeout",
        type=int,
        default=30,
        help="HTTP request timeout in seconds (default: 30).",
    )
    parser.add_argument(
        "--retries",
        type=int,
        default=2,
        help="Number of retry attempts per API endpoint (default: 2).",
    )
    parser.add_argument(
        "--allow-partial",
        action="store_true",
        help="Continue if an individual endpoint fails, keeping prior market data.",
    )
    parser.add_argument(
        "--force-version",
        action="store_true",
        help="Always bump meta.json version timestamp even if data hashes are unchanged.",
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    meta = run_pipeline(
        args.output_dir,
        include_all_stocks=args.include_all_stocks,
        timeout=args.timeout,
        retries=args.retries,
        allow_partial=args.allow_partial,
        force_version=args.force_version,
    )
    print(json.dumps(meta, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
