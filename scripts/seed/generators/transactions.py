import random
import time
from datetime import datetime, timedelta
from decimal import Decimal, ROUND_HALF_UP
from scenarios import TX_DISTRIBUTION


def fmt_date(d: datetime) -> str:
    return d.strftime("%d/%m/%Y")


def random_date(days_back: int) -> datetime:
    return datetime.now() - timedelta(days=random.randint(0, days_back))


def generate_transactions(products: list, customers: list, suppliers: list,
                          scenario: dict, owner_phone: str) -> list:
    n = scenario["transactions"]
    days_back = scenario["days_back"]
    now_ms = int(time.time() * 1000)

    regulars = random.sample(customers, max(1, len(customers) // 5))

    types_pool = []
    for tx_type, ratio in TX_DISTRIBUTION.items():
        types_pool.extend([tx_type] * int(ratio * 1000))

    transactions = []
    tx_id = 1

    for _ in range(n):
        tx_type_key = random.choice(types_pool)
        date = random_date(days_back)
        date_str = fmt_date(date)

        item_count = random.randint(1, 5)
        selected = random.sample(products, min(item_count, len(products)))

        line_items = []
        subtotal = Decimal("0")
        for p in selected:
            qty = random.randint(1, 20)
            price = Decimal(str(p["price"]))
            cost = Decimal(str(p["cost_price"]))
            line_subtotal = price * qty
            subtotal += line_subtotal
            line_items.append({
                "product_id": p["id"],
                "product_name": p["name"],
                "quantity": qty,
                "unit_price": str(price),
                "cost_at_sale": str(cost),
            })

        discount = Decimal("0")
        if random.random() < 0.2:
            discount = (subtotal * Decimal(str(random.uniform(0.05, 0.15)))).quantize(Decimal("0.01"), ROUND_HALF_UP)

        after_discount = subtotal - discount

        tax_percent = Decimal("0")
        tax = Decimal("0")
        if tx_type_key.startswith("بيع") and random.random() < 0.2:
            tax_percent = Decimal("15")
            tax = (after_discount * Decimal("0.15")).quantize(Decimal("0.01"), ROUND_HALF_UP)

        total = after_discount + tax

        if tx_type_key in ("بيع_نقدي", "بيع_آجل", "بيع_جزئي", "مرتجع_عميل"):
            party_pool = regulars if random.random() < 0.4 else customers
            party = random.choice(party_pool)["name"]
            tx_type = "بيع" if "بيع" in tx_type_key else "مرتجع"
        else:
            party = random.choice(suppliers)["name"]
            tx_type = "شراء" if "شراء" in tx_type_key else "مرتجع"

        if tx_type_key in ("بيع_نقدي", "شراء_نقدي"):
            paid = total
        elif tx_type_key in ("بيع_آجل", "شراء_آجل"):
            paid = Decimal("0")
        elif tx_type_key in ("بيع_جزئي", "شراء_جزئي"):
            paid = (total * Decimal(str(random.uniform(0.2, 0.8)))).quantize(Decimal("0.01"), ROUND_HALF_UP)
        else:
            paid = total

        due = max(Decimal("0"), total - paid)
        status = "مدفوع" if due == 0 else ("جزئي" if paid > 0 else "آجل")

        due_date = ""
        if due > 0:
            due_dt = date + timedelta(days=random.randint(7, 60))
            due_date = fmt_date(due_dt)

        transactions.append({
            "id": str(tx_id),
            "date": date_str,
            "party": party,
            "type": tx_type,
            "subtotal": str(subtotal),
            "discount": str(discount),
            "tax": str(tax),
            "tax_percent": str(tax_percent),
            "total": str(total),
            "paid": str(paid),
            "due": str(due),
            "status": status,
            "status_label": status,
            "payment_method": random.choice(["نقدي", "تحويل", "شيك"]) if paid > 0 else "",
            "due_date": due_date,
            "discount_type": "مبلغ" if discount > 0 else "",
            "discount_value": str(discount),
            "line_items": line_items,
            "payment_history": "[]",
            "updated_at": now_ms,
            "owner_phone": owner_phone,
        })
        tx_id += 1

    return transactions
