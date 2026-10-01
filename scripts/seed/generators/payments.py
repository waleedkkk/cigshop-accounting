import random
import time
from decimal import Decimal, ROUND_HALF_UP
from datetime import datetime, timedelta


def fmt_date(d: datetime) -> str:
    return d.strftime("%d/%m/%Y")


def parse_date(s: str) -> datetime:
    try:
        return datetime.strptime(s, "%d/%m/%Y")
    except Exception:
        return datetime.now()


def generate_payments(transactions: list, owner_phone: str) -> list:
    now_ms = int(time.time() * 1000)
    payments = []
    pay_id = 1

    unpaid = [t for t in transactions if Decimal(t["due"]) > 0]
    to_pay = random.sample(unpaid, int(len(unpaid) * 0.7))

    for tx in to_pay:
        tx_date = parse_date(tx["date"])
        pay_date = tx_date + timedelta(days=random.randint(1, 30))
        amount = (Decimal(tx["due"]) * Decimal(str(random.uniform(0.3, 1.0)))).quantize(Decimal("0.01"), ROUND_HALF_UP)
        if amount <= 0:
            continue
        payments.append({
            "id": f"pay-{pay_id}",
            "date": fmt_date(pay_date),
            "party_name": tx["party"],
            "amount": str(amount),
            "method": random.choice(["نقدي", "تحويل", "شيك"]),
            "notes": "",
            "tx_id": tx["id"],
            "updated_at": now_ms,
            "owner_phone": owner_phone,
        })
        pay_id += 1

    return payments
