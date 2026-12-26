"""Prices seen in Portuguese shops (Open Prices, ODbL) -> assets/open_prices.json. The app reads the same fields and refreshes them itself (Prices.kt).
Run from the project root: python3 tools/fetch_prices.py"""
import json, urllib.request
URL = "https://prices.openfoodfacts.org/api/v1/prices?location__osm_address_country_code=PT&size=100&order_by=-date&page="
KEEP = ("type", "product_code", "category_tag", "price", "price_is_discounted", "price_without_discount", "price_per", "currency", "date")
out, page, pages = [], 1, 1
while page <= pages:
    d = json.load(urllib.request.urlopen(urllib.request.Request(URL + str(page), headers={"User-Agent": "CavyLife-tools"}), timeout=60))
    pages = d["pages"]
    out += [{k: x[k] for k in KEEP if x.get(k) is not None} | {"location": {"osm_name": (x.get("location") or {}).get("osm_name") or ""}} for x in d["items"]]
    page += 1
json.dump(out, open("app/src/main/assets/open_prices.json", "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
print(len(out), "prices")
