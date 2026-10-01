import json
import time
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
            sb.table(table).delete().eq("owner_phone", owner_phone).execute()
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
            yield_log(f"❌ خطأ في {label} batch {i // batch_size + 1}: {e}")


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
    li_id = 1
    for tx in transactions:
        items = tx.pop("line_items", [])
        tx_rows.append(tx)
        for li in items:
            line_items.append({
                "id": str(li_id),
                "tx_id": tx["id"],
                "product_id": li["product_id"],
                "product_name": li["product_name"],
                "quantity": li["quantity"],
                "unit_price": li["unit_price"],
                "cost_at_sale": li["cost_at_sale"],
                "updated_at": tx["updated_at"],
                "owner_phone": owner_phone,
            })
            li_id += 1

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