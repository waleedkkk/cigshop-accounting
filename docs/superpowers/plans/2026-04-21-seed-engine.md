# Seed Engine Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a local Python/Flask web tool with dark UI to generate realistic Arabic fake data and inject it directly into Supabase for testing CIGShop.

**Architecture:** Flask serves a single-page dark dashboard. The user picks a scenario and clicks Seed/Reset. The server streams SSE log lines back to the browser in real-time. All data is upserted into Supabase via supabase-py using the service_role key.

**Tech Stack:** Python 3.9+, Flask, supabase-py, Server-Sent Events (SSE)

---

## File Map

| File | Role |
|------|------|
| `scripts/seed/config.py` | Supabase URL + service_role key + owner_phone |
| `scripts/seed/generators/arabic_data.py` | Static lists: names, cities, product names, categories |
| `scripts/seed/generators/products.py` | `generate_products(n)` → list of product dicts |
| `scripts/seed/generators/parties.py` | `generate_customers(n)`, `generate_suppliers(n)` |
| `scripts/seed/generators/transactions.py` | `generate_transactions(products, parties, scenario)` |
| `scripts/seed/generators/payments.py` | `generate_payments(transactions)` |
| `scripts/seed/generators/expenses.py` | `generate_expenses(scenario)` |
| `scripts/seed/scenarios.py` | `SCENARIOS` dict with counts per scenario |
| `scripts/seed/seed_engine.py` | `reset(owner)`, `seed(scenario, owner, yield_log)` |
| `scripts/seed/app.py` | Flask app: `/`, `/seed`, `/reset`, `/stream` |
| `scripts/seed/templates/index.html` | Dark dashboard UI with SSE log |
| `scripts/seed/requirements.txt` | flask, supabase |
| `scripts/seed/.gitignore` | ignore config.py |

---

## Task 1: Project scaffold + config

**Files:**
- Create: `scripts/seed/config.py`
- Create: `scripts/seed/requirements.txt`
- Create: `scripts/seed/.gitignore`

- [ ] **Step 1: Create directory structure**

```bash
mkdir -p c:\test2\cig4\scripts\seed\generators
mkdir -p c:\test2\cig4\scripts\seed\templates
```

- [ ] **Step 2: Create requirements.txt**

```
flask>=2.3
supabase>=2.0
```

- [ ] **Step 3: Create config.py**

```python
# config.py — DO NOT COMMIT (in .gitignore)
SUPABASE_URL = "https://fazkschktvqzvcvgtmrw.supabase.co"
SUPABASE_SERVICE_KEY = "YOUR_SERVICE_ROLE_KEY_HERE"
OWNER_PHONE = "YOUR_OWNER_PHONE_HERE"  # e.g. "0599000000"
```

- [ ] **Step 4: Create .gitignore**

```
config.py
__pycache__/
*.pyc
```

- [ ] **Step 5: Install dependencies**

```bash
cd c:\test2\cig4\scripts\seed
pip install flask supabase
```

- [ ] **Step 6: Commit scaffold**

```bash
cd c:\test2\cig4
git add scripts/seed/requirements.txt scripts/seed/.gitignore
git commit -m "feat: seed engine scaffold"
```

---

## Task 2: Arabic data lists

**Files:**
- Create: `scripts/seed/generators/arabic_data.py`
- Create: `scripts/seed/generators/__init__.py`

- [ ] **Step 1: Create `__init__.py`**

```python
# empty
```

- [ ] **Step 2: Create `arabic_data.py`**

```python
import random

PRODUCT_NAMES = [
    "مياه معدنية 1.5L", "عصير برتقال 1L", "مياه غازية 330ml",
    "حليب طازج 1L", "جبنة بيضاء 500g", "زبدة 200g", "لبن 500ml",
    "أرز بسمتي 1kg", "سكر أبيض 1kg", "طحين 2kg", "زيت زيتون 750ml",
    "زيت نباتي 1.5L", "معكرونة 500g", "معلبات فول 400g", "تونة معلبة 170g",
    "بسكويت شاي 200g", "شيبس بطاطا 100g", "شوكولاتة داكنة 100g",
    "قهوة عربية 250g", "شاي أسود 100g", "نسكافيه 200g", "بيبسي 330ml",
    "كوكاكولا 500ml", "ريد بول 250ml", "عصير تفاح 200ml",
    "خبز توست 500g", "خبز عربي 6 حبات", "معجون أسنان 100ml",
    "شامبو 400ml", "صابون 100g", "مناديل ورقية 200 ورقة",
    "مطهر يدين 500ml", "كمامة طبية 50 حبة", "بطاريات AA 4 حبة",
    "ولاعة غاز", "قصب شرب 50 حبة", "أكياس بلاستيك كبير",
    "علكة نعناع 14 حبة", "حلويات مشكلة 500g", "لوز محمص 250g",
    "فستق حلبي 250g", "تمر مجدول 500g", "زبيب 250g",
    "معقم أسطح 1L", "إسفنجة غسيل 3 حبات", "مسحوق غسيل 1kg",
    "منظف أرضيات 1L", "قهوة تركي 200g", "شاي أخضر 50g",
    "ماء وردي 100ml", "كريم نيفيا 150ml",
]

CATEGORIES = ["مشروبات", "ألبان وأجبان", "مواد غذائية", "حلويات ومكسرات",
              "نظافة شخصية", "منظفات", "معلبات", "خبز ومعجنات"]

CUSTOMER_FIRST = ["أبو أحمد", "أم محمد", "أبو خالد", "أم سارة", "أبو علي",
                  "أم ريم", "أبو عمر", "أم لينا", "أبو يوسف", "أم نور",
                  "أبو رامي", "أم دانا", "أبو سامر", "أم تالا", "أبو فادي"]

CUSTOMER_LAST = ["الحمدان", "العمري", "النجار", "الخطيب", "صالح",
                 "إبراهيم", "محمود", "حسن", "عودة", "برغوث",
                 "شاهين", "قاسم", "زيدان", "عساف", "دراغمة"]

SUPPLIER_NAMES = [
    "شركة الوطنية للتوزيع", "مؤسسة النور للمواد الغذائية",
    "شركة الفجر للمشروبات", "مستودع الأمل", "شركة الريف للألبان",
    "توزيع الكرمل", "مؤسسة البركة التجارية", "شركة الشمال للتجارة",
    "مستودع الوسط", "شركة الجنوب للتوزيع",
    "مؤسسة القدس للتجارة", "شركة الغرب الغذائية",
]

CITIES = ["رام الله", "نابلس", "الخليل", "بيت لحم", "جنين",
          "طولكرم", "قلقيلية", "أريحا", "سلفيت", "طوباس"]

EXPENSE_CATEGORIES = ["إيجار", "كهرباء", "رواتب", "صيانة", "نقل وشحن", "متنوع"]


def random_phone():
    prefix = random.choice(["0599", "0598", "0597", "0568", "0569", "0592"])
    return f"{prefix}{random.randint(100000, 999999)}"


def random_customer_name():
    return f"{random.choice(CUSTOMER_FIRST)} {random.choice(CUSTOMER_LAST)}"


def random_supplier_name():
    return random.choice(SUPPLIER_NAMES)


def random_city():
    return random.choice(CITIES)
```

- [ ] **Step 3: Commit**

```bash
cd c:\test2\cig4
git add scripts/seed/generators/
git commit -m "feat: arabic data lists for seed engine"
```

---

## Task 3: Scenarios definition

**Files:**
- Create: `scripts/seed/scenarios.py`

- [ ] **Step 1: Create scenarios.py**

```python
SCENARIOS = {
    "small": {
        "label": "🏪 متجر صغير",
        "description": "30 منتج، 200 معاملة، 3 أشهر",
        "products": 30,
        "customers": 15,
        "suppliers": 6,
        "transactions": 200,
        "expenses": 20,
        "days_back": 90,
    },
    "large": {
        "label": "🏬 متجر كبير",
        "description": "150 منتج، 1500 معاملة، 12 شهر",
        "products": 150,
        "customers": 60,
        "suppliers": 20,
        "transactions": 1500,
        "expenses": 120,
        "days_back": 365,
    },
    "peak": {
        "label": "🔥 موسم ذروة",
        "description": "60 منتج، 900 معاملة في 45 يوم",
        "products": 60,
        "customers": 35,
        "suppliers": 10,
        "transactions": 900,
        "expenses": 40,
        "days_back": 45,
    },
}

# Transaction type distribution (must sum to 1.0)
TX_DISTRIBUTION = {
    "بيع_نقدي": 0.55,
    "بيع_آجل": 0.15,
    "بيع_جزئي": 0.10,
    "شراء": 0.12,
    "مرتجع_عميل": 0.05,
    "مرتجع_مورد": 0.03,
}
```

- [ ] **Step 2: Commit**

```bash
cd c:\test2\cig4
git add scripts/seed/scenarios.py
git commit -m "feat: seed scenarios definition"
```

---

## Task 4: Product generator

**Files:**
- Create: `scripts/seed/generators/products.py`

- [ ] **Step 1: Create products.py**

```python
import random
import uuid
from decimal import Decimal
from generators.arabic_data import PRODUCT_NAMES, CATEGORIES


def generate_barcode():
    return "".join([str(random.randint(0, 9)) for _ in range(13)])


def generate_products(n: int, owner_phone: str) -> list[dict]:
    names = random.sample(PRODUCT_NAMES, min(n, len(PRODUCT_NAMES)))
    # if n > available names, repeat with suffix
    while len(names) < n:
        base = random.choice(PRODUCT_NAMES)
        names.append(f"{base} ({random.randint(2,9)})")

    products = []
    now = int(__import__('time').time() * 1000)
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
            "image_path": "",
            "extra_barcodes": "[]",
            "updated_at": now,
            "owner_phone": owner_phone,
        })
    return products
```

- [ ] **Step 2: Commit**

```bash
cd c:\test2\cig4
git add scripts/seed/generators/products.py
git commit -m "feat: product generator"
```

---

## Task 5: Parties generator

**Files:**
- Create: `scripts/seed/generators/parties.py`

- [ ] **Step 1: Create parties.py**

```python
import random
from generators.arabic_data import random_customer_name, random_supplier_name, random_phone, random_city


def generate_customers(n: int, owner_phone: str) -> list[dict]:
    now = int(__import__('time').time() * 1000)
    customers = []
    for i in range(n):
        customers.append({
            "id": f"c-{i+1}",
            "name": random_customer_name(),
            "phone": random_phone(),
            "address": random_city(),
            "type": "customer",
            "credit_limit": str(random.choice([0, 500, 1000, 2000, 5000])),
            "updated_at": now,
            "owner_phone": owner_phone,
        })
    return customers


def generate_suppliers(n: int, owner_phone: str) -> list[dict]:
    now = int(__import__('time').time() * 1000)
    suppliers = []
    names = []
    from generators.arabic_data import SUPPLIER_NAMES
    pool = SUPPLIER_NAMES.copy()
    random.shuffle(pool)
    for i in range(n):
        name = pool[i % len(pool)]
        if i >= len(pool):
            name = f"{name} {i+1}"
        suppliers.append({
            "id": f"s-{i+1}",
            "name": name,
            "phone": random_phone(),
            "address": random_city(),
            "type": "supplier",
            "credit_limit": "0",
            "updated_at": now,
            "owner_phone": owner_phone,
        })
    return suppliers
```

- [ ] **Step 2: Commit**

```bash
cd c:\test2\cig4
git add scripts/seed/generators/parties.py
git commit -m "feat: parties generator"
```

---

## Task 6: Transactions generator

**Files:**
- Create: `scripts/seed/generators/transactions.py`

- [ ] **Step 1: Create transactions.py**

```python
import random
from datetime import datetime, timedelta
from decimal import Decimal, ROUND_HALF_UP
from scenarios import TX_DISTRIBUTION


def fmt_date(d: datetime) -> str:
    return d.strftime("%d/%m/%Y")


def random_date(days_back: int) -> datetime:
    return datetime.now() - timedelta(days=random.randint(0, days_back))


def generate_transactions(products: list, customers: list, suppliers: list,
                          scenario: dict, owner_phone: str) -> list[dict]:
    n = scenario["transactions"]
    days_back = scenario["days_back"]
    now_ms = int(__import__('time').time() * 1000)

    # Weight customers: 20% are "regulars" with 5x more transactions
    regulars = random.sample(customers, max(1, len(customers) // 5))

    transactions = []
    tx_id = 1

    # Determine type counts
    types_pool = []
    for tx_type, ratio in TX_DISTRIBUTION.items():
        types_pool.extend([tx_type] * int(ratio * 1000))

    for _ in range(n):
        tx_type_key = random.choice(types_pool)
        date = random_date(days_back)
        date_str = fmt_date(date)

        # Pick items (1-5 products)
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

        # Apply optional discount
        discount = Decimal("0")
        if random.random() < 0.2:
            discount = (subtotal * Decimal(str(random.uniform(0.05, 0.15)))).quantize(Decimal("0.01"), ROUND_HALF_UP)

        after_discount = subtotal - discount

        # Apply optional VAT (15% on ~20% of sales)
        tax_percent = Decimal("0")
        tax = Decimal("0")
        if tx_type_key.startswith("بيع") and random.random() < 0.2:
            tax_percent = Decimal("15")
            tax = (after_discount * Decimal("0.15")).quantize(Decimal("0.01"), ROUND_HALF_UP)

        total = after_discount + tax

        # Determine party
        if tx_type_key in ("بيع_نقدي", "بيع_آجل", "بيع_جزئي", "مرتجع_عميل"):
            party_pool = regulars if random.random() < 0.4 else customers
            party = random.choice(party_pool)["name"]
            tx_type = "بيع" if "بيع" in tx_type_key else "مرتجع"
        else:
            party = random.choice(suppliers)["name"]
            tx_type = "شراء" if "شراء" in tx_type_key else "مرتجع"

        # Determine paid amount
        if tx_type_key == "بيع_نقدي" or tx_type_key == "شراء":
            paid = total
        elif tx_type_key == "بيع_آجل":
            paid = Decimal("0")
        elif tx_type_key == "بيع_جزئي":
            paid = (total * Decimal(str(random.uniform(0.2, 0.8)))).quantize(Decimal("0.01"), ROUND_HALF_UP)
        else:
            paid = total

        due = max(Decimal("0"), total - paid)
        status = "مدفوع" if due == 0 else ("جزئي" if paid > 0 else "آجل")
        status_label = status

        # Optional due date for unpaid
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
            "status_label": status_label,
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
```

- [ ] **Step 2: Commit**

```bash
cd c:\test2\cig4
git add scripts/seed/generators/transactions.py
git commit -m "feat: transactions generator"
```

---

## Task 7: Payments & Expenses generators

**Files:**
- Create: `scripts/seed/generators/payments.py`
- Create: `scripts/seed/generators/expenses.py`

- [ ] **Step 1: Create payments.py**

```python
import random
from decimal import Decimal, ROUND_HALF_UP
from datetime import datetime, timedelta


def fmt_date(d: datetime) -> str:
    return d.strftime("%d/%m/%Y")


def parse_date(s: str) -> datetime:
    try:
        return datetime.strptime(s, "%d/%m/%Y")
    except Exception:
        return datetime.now()


def generate_payments(transactions: list, owner_phone: str) -> list[dict]:
    """Generate partial payments for 70% of unpaid transactions."""
    now_ms = int(__import__('time').time() * 1000)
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
```

- [ ] **Step 2: Create expenses.py**

```python
import random
from datetime import datetime, timedelta
from decimal import Decimal
from generators.arabic_data import EXPENSE_CATEGORIES


def fmt_date(d: datetime) -> str:
    return d.strftime("%d/%m/%Y")


def generate_expenses(scenario: dict, owner_phone: str) -> list[dict]:
    now_ms = int(__import__('time').time() * 1000)
    n = scenario["expenses"]
    days_back = scenario["days_back"]
    expenses = []
    exp_id = 1

    # Regular monthly: rent + salaries
    months = max(1, days_back // 30)
    for m in range(months):
        base_date = datetime.now() - timedelta(days=m * 30)
        # Rent
        expenses.append({
            "id": str(exp_id), "date": fmt_date(base_date),
            "category": "إيجار", "amount": str(random.randint(2000, 5000)),
            "paid": str(random.randint(2000, 5000)), "due": "0",
            "status": "مدفوع", "status_label": "مدفوع",
            "payment_method": "تحويل", "notes": "إيجار شهري",
            "updated_at": now_ms, "owner_phone": owner_phone,
        })
        exp_id += 1
        # Salaries
        expenses.append({
            "id": str(exp_id), "date": fmt_date(base_date),
            "category": "رواتب", "amount": str(random.randint(3000, 8000)),
            "paid": str(random.randint(3000, 8000)), "due": "0",
            "status": "مدفوع", "status_label": "مدفوع",
            "payment_method": "تحويل", "notes": "رواتب موظفين",
            "updated_at": now_ms, "owner_phone": owner_phone,
        })
        exp_id += 1

    # Remaining random expenses
    remaining = max(0, n - len(expenses))
    other_cats = [c for c in EXPENSE_CATEGORIES if c not in ("إيجار", "رواتب")]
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
```

- [ ] **Step 3: Commit**

```bash
cd c:\test2\cig4
git add scripts/seed/generators/payments.py scripts/seed/generators/expenses.py
git commit -m "feat: payments and expenses generators"
```

---

## Task 8: Seed engine (Supabase integration)

**Files:**
- Create: `scripts/seed/seed_engine.py`

- [ ] **Step 1: Create seed_engine.py**

```python
import json
from supabase import create_client
from config import SUPABASE_URL, SUPABASE_SERVICE_KEY, OWNER_PHONE
from scenarios import SCENARIOS
from generators.products import generate_products
from generators.parties import generate_customers, generate_suppliers
from generators.transactions import generate_transactions
from generators.payments import generate_payments
from generators.expenses import generate_expenses


def get_client():
    return create_client(SUPABASE_URL, SUPABASE_SERVICE_KEY)


def reset(owner_phone: str, yield_log):
    """Delete all data for owner_phone in safe dependency order."""
    sb = get_client()
    tables = [
        "transaction_line_items",
        "transactions",
        "payments",
        "expenses",
        "parties",
        "products",
        "audit_log",
    ]
    yield_log("⚠️ بدء عملية المسح...")
    for table in tables:
        try:
            result = sb.table(table).delete().eq("owner_phone", owner_phone).execute()
            yield_log(f"✅ حذف {table}")
        except Exception as e:
            yield_log(f"❌ فشل حذف {table}: {e}")
    yield_log("✅ اكتملت عملية المسح")


def upsert_batch(sb, table: str, rows: list, yield_log, label: str):
    """Upsert rows in batches of 100."""
    batch_size = 100
    total = len(rows)
    for i in range(0, total, batch_size):
        batch = rows[i:i + batch_size]
        try:
            sb.table(table).upsert(batch).execute()
            yield_log(f"✅ {label}: {min(i + batch_size, total)}/{total}")
        except Exception as e:
            yield_log(f"❌ خطأ في {label} batch {i//batch_size + 1}: {e}")


def seed(scenario_key: str, owner_phone: str, yield_log):
    """Generate and inject all data for scenario."""
    scenario = SCENARIOS[scenario_key]
    sb = get_client()

    yield_log(f"🚀 بدء حقن بيانات: {scenario['label']}")

    # 1. Products
    yield_log("📦 توليد المنتجات...")
    products = generate_products(scenario["products"], owner_phone)
    upsert_batch(sb, "products", products, yield_log, "منتجات")

    # 2. Parties
    yield_log("👥 توليد العملاء والموردين...")
    customers = generate_customers(scenario["customers"], owner_phone)
    suppliers = generate_suppliers(scenario["suppliers"], owner_phone)
    all_parties = customers + suppliers
    upsert_batch(sb, "parties", all_parties, yield_log, "أطراف")

    # 3. Transactions
    yield_log("🛒 توليد المعاملات...")
    transactions = generate_transactions(products, customers, suppliers, scenario, owner_phone)
    # Separate line items from transactions
    line_items = []
    tx_rows = []
    for tx in transactions:
        items = tx.pop("line_items", [])
        tx_rows.append(tx)
        for li in items:
            line_items.append({
                "tx_id": tx["id"],
                "product_id": li["product_id"],
                "product_name": li["product_name"],
                "quantity": li["quantity"],
                "unit_price": li["unit_price"],
                "cost_at_sale": li["cost_at_sale"],
                "updated_at": tx["updated_at"],
                "owner_phone": owner_phone,
            })
    upsert_batch(sb, "transactions", tx_rows, yield_log, "معاملات")
    upsert_batch(sb, "transaction_line_items", line_items, yield_log, "بنود المعاملات")

    # 4. Payments
    yield_log("💳 توليد الدفعات...")
    payments = generate_payments(transactions, owner_phone)
    upsert_batch(sb, "payments", payments, yield_log, "دفعات")

    # 5. Expenses
    yield_log("💸 توليد المصاريف...")
    expenses = generate_expenses(scenario, owner_phone)
    upsert_batch(sb, "expenses", expenses, yield_log, "مصاريف")

    yield_log(f"🎉 اكتمل الحقن! المنتجات: {len(products)} | المعاملات: {len(tx_rows)} | الدفعات: {len(payments)} | المصاريف: {len(expenses)}")
```

- [ ] **Step 2: Commit**

```bash
cd c:\test2\cig4
git add scripts/seed/seed_engine.py
git commit -m "feat: seed engine Supabase integration"
```

---

## Task 9: Flask web app

**Files:**
- Create: `scripts/seed/app.py`

- [ ] **Step 1: Create app.py**

```python
import threading
import queue
from flask import Flask, render_template, request, Response, jsonstream
from config import OWNER_PHONE
from seed_engine import reset, seed
from scenarios import SCENARIOS

app = Flask(__name__)
_log_queue = queue.Queue()
_stop_flag = threading.Event()


@app.route("/")
def index():
    return render_template("index.html", scenarios=SCENARIOS, owner_phone=OWNER_PHONE)


@app.route("/reset", methods=["POST"])
def do_reset():
    _stop_flag.clear()
    _log_queue.queue.clear()

    def run():
        def log(msg):
            _log_queue.put(msg)
        reset(OWNER_PHONE, log)

    threading.Thread(target=run, daemon=True).start()
    return jsonify({"status": "started"})


@app.route("/seed", methods=["POST"])
def do_seed():
    scenario_key = request.json.get("scenario", "small")
    _stop_flag.clear()
    _log_queue.queue.clear()

    def run():
        def log(msg):
            if _stop_flag.is_set():
                return
            _log_queue.put(msg)
        seed(scenario_key, OWNER_PHONE, log)

    threading.Thread(target=run, daemon=True).start()
    return jsonify({"status": "started"})


@app.route("/stop", methods=["POST"])
def do_stop():
    _stop_flag.set()
    _log_queue.put("⏹ تم إيقاف العملية")
    return jsonify({"status": "stopped"})


@app.route("/stream")
def stream():
    def generate():
        while True:
            try:
                msg = _log_queue.get(timeout=30)
                yield f"data: {msg}\n\n"
                if msg.startswith("🎉") or msg.startswith("✅ اكتملت") or msg.startswith("⏹"):
                    break
            except Exception:
                yield "data: ping\n\n"
    return Response(generate(), mimetype="text/event-stream",
                    headers={"Cache-Control": "no-cache", "X-Accel-Buffering": "no"})


if __name__ == "__main__":
    app.run(debug=True, port=5000, threaded=True)
```

> **ملاحظة:** استبدل `jsonstream` بـ `jsonify` في السطر 3:
```python
from flask import Flask, render_template, request, Response, jsonify
```

- [ ] **Step 2: Commit**

```bash
cd c:\test2\cig4
git add scripts/seed/app.py
git commit -m "feat: Flask web server for seed engine"
```

---

## Task 10: HTML Dashboard

**Files:**
- Create: `scripts/seed/templates/index.html`

- [ ] **Step 1: Create index.html**

```html
<!DOCTYPE html>
<html lang="ar" dir="rtl">
<head>
<meta charset="UTF-8">
<title>🧪 محرك المحاكاة — CIGShop</title>
<style>
  * { box-sizing: border-box; margin: 0; padding: 0; }
  body { background: #0f0f1a; color: #e0e0e0; font-family: 'Segoe UI', Tahoma, sans-serif; }
  header { background: #1a1a2e; padding: 16px 24px; display: flex; justify-content: space-between; align-items: center; border-bottom: 1px solid #2a2a4a; }
  header h1 { font-size: 18px; color: #4ecca3; }
  .status { font-size: 13px; }
  .status.ok { color: #4ecca3; }
  .status.err { color: #e94560; }
  .container { max-width: 900px; margin: 24px auto; padding: 0 16px; }
  .scenarios { display: flex; gap: 16px; margin-bottom: 24px; }
  .scenario-card { flex: 1; background: #16213e; border: 2px solid #2a2a4a; border-radius: 10px; padding: 16px; cursor: pointer; transition: all 0.2s; }
  .scenario-card:hover { border-color: #4ecca3; }
  .scenario-card.selected { border-color: #4ecca3; background: #1a2a4a; }
  .scenario-card h3 { font-size: 15px; margin-bottom: 6px; }
  .scenario-card p { font-size: 12px; color: #888; }
  .stats { display: flex; gap: 8px; margin-top: 10px; flex-wrap: wrap; }
  .stat { background: #0f3460; border-radius: 4px; padding: 3px 8px; font-size: 11px; color: #4ecca3; }
  .controls { display: flex; gap: 12px; margin-bottom: 24px; }
  button { padding: 10px 24px; border: none; border-radius: 6px; cursor: pointer; font-size: 14px; font-family: inherit; font-weight: bold; }
  #btn-seed { background: #4ecca3; color: #0f0f1a; }
  #btn-reset { background: #e94560; color: white; }
  #btn-stop { background: #444; color: white; }
  button:disabled { opacity: 0.4; cursor: not-allowed; }
  .progress-section { margin-bottom: 16px; }
  .progress-label { font-size: 13px; color: #aaa; margin-bottom: 6px; }
  .progress-bar { background: #1a1a2e; border-radius: 4px; height: 8px; overflow: hidden; }
  .progress-fill { background: #4ecca3; height: 100%; width: 0%; transition: width 0.3s; border-radius: 4px; }
  .log-section summary { cursor: pointer; color: #4ecca3; font-size: 13px; padding: 8px 0; user-select: none; }
  .log-box { background: #0d0d1a; border: 1px solid #2a2a4a; border-radius: 6px; padding: 12px; max-height: 300px; overflow-y: auto; font-family: 'Courier New', monospace; font-size: 12px; margin-top: 8px; }
  .log-line { padding: 2px 0; line-height: 1.6; }
  .log-line.ok { color: #4ecca3; }
  .log-line.warn { color: #febc2e; }
  .log-line.err { color: #e94560; }
  .log-line.info { color: #aaa; }
</style>
</head>
<body>
<header>
  <h1>🧪 محرك المحاكاة — CIGShop</h1>
  <span class="status ok" id="conn-status">🟢 جاهز</span>
</header>

<div class="container">
  <div class="scenarios" id="scenarios">
    {% for key, s in scenarios.items() %}
    <div class="scenario-card {% if loop.first %}selected{% endif %}" data-key="{{ key }}" onclick="selectScenario('{{ key }}', this)">
      <h3>{{ s.label }}</h3>
      <p>{{ s.description }}</p>
      <div class="stats">
        <span class="stat">📦 {{ s.products }}</span>
        <span class="stat">👥 {{ s.customers + s.suppliers }}</span>
        <span class="stat">🛒 {{ s.transactions }}</span>
        <span class="stat">💸 {{ s.expenses }}</span>
      </div>
    </div>
    {% endfor %}
  </div>

  <div class="controls">
    <button id="btn-seed" onclick="startSeed()">▶ بدء الحقن</button>
    <button id="btn-reset" onclick="startReset()">🗑 مسح الكل</button>
    <button id="btn-stop" onclick="stopOp()" disabled>⏹ إيقاف</button>
  </div>

  <div class="progress-section">
    <div class="progress-label" id="progress-label">جاهز</div>
    <div class="progress-bar"><div class="progress-fill" id="progress-fill"></div></div>
  </div>

  <details class="log-section" open>
    <summary>📋 سجل العمليات</summary>
    <div class="log-box" id="log-box"></div>
  </details>
</div>

<script>
let selectedScenario = '{{ list(scenarios.keys())[0] }}';
let eventSource = null;
let logCount = 0;

function selectScenario(key, el) {
  selectedScenario = key;
  document.querySelectorAll('.scenario-card').forEach(c => c.classList.remove('selected'));
  el.classList.add('selected');
}

function setButtons(running) {
  document.getElementById('btn-seed').disabled = running;
  document.getElementById('btn-reset').disabled = running;
  document.getElementById('btn-stop').disabled = !running;
}

function addLog(msg) {
  const box = document.getElementById('log-box');
  const div = document.createElement('div');
  div.className = 'log-line ' + (msg.startsWith('✅') || msg.startsWith('🎉') || msg.startsWith('🚀') ? 'ok' : msg.startsWith('❌') ? 'err' : msg.startsWith('⚠️') ? 'warn' : 'info');
  div.textContent = msg;
  box.appendChild(div);
  box.scrollTop = box.scrollHeight;
  logCount++;
  // Update progress bar (rough estimate)
  const fills = {'منتجات': 20, 'أطراف': 35, 'معاملات': 70, 'بنود': 80, 'دفعات': 90, 'مصاريف': 95};
  for (const [key, pct] of Object.entries(fills)) {
    if (msg.includes(key)) document.getElementById('progress-fill').style.width = pct + '%';
  }
  if (msg.startsWith('🎉')) document.getElementById('progress-fill').style.width = '100%';
}

function listenStream() {
  if (eventSource) eventSource.close();
  eventSource = new EventSource('/stream');
  eventSource.onmessage = e => {
    if (e.data === 'ping') return;
    addLog(e.data);
    document.getElementById('progress-label').textContent = e.data;
    if (e.data.startsWith('🎉') || e.data.startsWith('✅ اكتملت') || e.data.startsWith('⏹')) {
      setButtons(false);
      eventSource.close();
    }
  };
}

function startSeed() {
  document.getElementById('log-box').innerHTML = '';
  document.getElementById('progress-fill').style.width = '0%';
  setButtons(true);
  fetch('/seed', { method: 'POST', headers: {'Content-Type':'application/json'}, body: JSON.stringify({scenario: selectedScenario}) });
  listenStream();
}

function startReset() {
  if (!confirm('هل أنت متأكد من مسح كل البيانات؟')) return;
  document.getElementById('log-box').innerHTML = '';
  document.getElementById('progress-fill').style.width = '0%';
  setButtons(true);
  fetch('/reset', { method: 'POST' });
  listenStream();
}

function stopOp() {
  fetch('/stop', { method: 'POST' });
}
</script>
</body>
</html>
```

- [ ] **Step 2: Commit**

```bash
cd c:\test2\cig4
git add scripts/seed/templates/index.html
git commit -m "feat: seed engine dark dashboard UI"
```

---

## Task 11: Test & verify end-to-end

- [ ] **Step 1: Update config.py with real values**

Edit `scripts/seed/config.py`:
```python
SUPABASE_URL = "https://fazkschktvqzvcvgtmrw.supabase.co"
SUPABASE_SERVICE_KEY = "sb_secret_1dpRAYW3odvc4TBQQz56Lg_k5kPHSzX"
OWNER_PHONE = "your_owner_phone"  # رقم حساب الاختبار
```

- [ ] **Step 2: Run the server**

```bash
cd c:\test2\cig4\scripts\seed
pip install flask supabase
python app.py
```

Expected output:
```
 * Running on http://127.0.0.1:5000
 * Debug mode: on
```

- [ ] **Step 3: Open browser and test**

1. افتح http://localhost:5000
2. اختر "🏪 متجر صغير"
3. اضغط "▶ بدء الحقن"
4. تحقق أن السجل يُحدَّث والشريط يتقدم
5. افتح التطبيق وتأكد ظهور البيانات

- [ ] **Step 4: Final commit**

```bash
cd c:\test2\cig4
git add scripts/seed/
git commit -m "feat: complete seed engine - dark web UI + Supabase injection

- Flask web server with dark Arabic dashboard
- 3 scenarios: small/large/peak
- Generates: products, parties, transactions, payments, expenses
- Real-time SSE log + progress bar
- Reset + Seed + Stop controls

Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>"
```
