import random
import time
from decimal import Decimal
from generators.arabic_data import PRODUCT_NAMES, CATEGORIES


def generate_barcode():
    return "".join([str(random.randint(0, 9)) for _ in range(13)])


def generate_products(n: int, owner_phone: str) -> list:
    names = random.sample(PRODUCT_NAMES, min(n, len(PRODUCT_NAMES)))
    while len(names) < n:
        base = random.choice(PRODUCT_NAMES)
        names.append(f"{base} ({random.randint(2, 9)})")

    products = []
    now = int(time.time() * 1000)
    for i, name in enumerate(names):
        price = round(random.uniform(2, 200), 2)
        cost_ratio = random.uniform(0.50, 0.80)
        cost = round(price * cost_ratio, 2)
        stock = random.randint(10, 500)
        low_threshold = 10
        products.append({
            "id": str(i + 1),
            "name": name,
            "sku": generate_barcode(),
            "price": str(price),
            "cost_price": str(cost),
            "stock": stock,
            "stock_unit": "قطعة",
            "mode": "قطعة",
            "category": random.choice(CATEGORIES),
            "is_low": stock < low_threshold,
            "offer_enabled": False,
            "offer_buy_qty": 0,
            "offer_get_qty": 0,
            "extra_barcodes": "[]",
            "updated_at": now,
            "owner_phone": owner_phone,
        })
    return products
