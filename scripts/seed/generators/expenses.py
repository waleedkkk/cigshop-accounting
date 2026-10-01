import random
import time
from datetime import datetime, timedelta
from decimal import Decimal
from generators.arabic_data import EXPENSE_CATEGORIES


def fmt_date(d: datetime) -> str:
    return d.strftime("%d/%m/%Y")


def generate_expenses(scenario: dict, owner_phone: str) -> list:
    now_ms = int(time.time() * 1000)
    n = scenario["expenses"]
    days_back = scenario["days_back"]
    expenses = []
    exp_id = 1

    months = max(1, days_back // 30)
    for m in range(months):
        base_date = datetime.now() - timedelta(days=m * 30)
        rent = random.randint(2000, 5000)
        expenses.append({
            "id": str(exp_id), "date": fmt_date(base_date),
            "category": "إيجار", "amount": str(rent),
            "paid": str(rent), "due": "0",
            "status": "مدفوع", "status_label": "مدفوع",
            "payment_method": "تحويل", "notes": "إيجار شهري",
            "updated_at": now_ms, "owner_phone": owner_phone,
        })
        exp_id += 1
        salary = random.randint(3000, 8000)
        expenses.append({
            "id": str(exp_id), "date": fmt_date(base_date),
            "category": "رواتب", "amount": str(salary),
            "paid": str(salary), "due": "0",
            "status": "مدفوع", "status_label": "مدفوع",
            "payment_method": "تحويل", "notes": "رواتب موظفين",
            "updated_at": now_ms, "owner_phone": owner_phone,
        })
        exp_id += 1

    other_cats = [c for c in EXPENSE_CATEGORIES if c not in ("إيجار", "رواتب")]
    remaining = max(0, n - len(expenses))
    for _ in range(remaining):
        date = datetime.now() - timedelta(days=random.randint(0, days_back))
        amount = random.randint(50, 1500)
        paid = amount if random.random() > 0.2 else random.randint(0, amount)
        due = amount - paid
        expenses.append({
            "id": str(exp_id), "date": fmt_date(date),
            "category": random.choice(other_cats),
            "amount": str(amount), "paid": str(paid), "due": str(due),
            "status": "مدفوع" if due == 0 else ("جزئي" if paid > 0 else "آجل"),
            "status_label": "مدفوع" if due == 0 else ("جزئي" if paid > 0 else "آجل"),
            "payment_method": "نقدي" if paid > 0 else "",
            "notes": "", "updated_at": now_ms, "owner_phone": owner_phone,
        })
        exp_id += 1

    return expenses
