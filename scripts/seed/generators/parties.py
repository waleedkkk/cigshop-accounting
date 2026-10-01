import random
import time
from generators.arabic_data import random_customer_name, random_phone, random_city, SUPPLIER_NAMES


def generate_customers(n: int, owner_phone: str) -> list:
    now = int(time.time() * 1000)
    customers = []
    for i in range(n):
        customers.append({
            "id": f"c-{i+1}",
            "name": random_customer_name(),
            "phone": random_phone(),
            "address": random_city(),
            "type": "CUSTOMER",
            "credit_limit": str(random.choice([0, 500, 1000, 2000, 5000])),
            "updated_at": now,
            "owner_phone": owner_phone,
        })
    return customers


def generate_suppliers(n: int, owner_phone: str) -> list:
    now = int(time.time() * 1000)
    suppliers = []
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
            "type": "SUPPLIER",
            "credit_limit": "0",
            "updated_at": now,
            "owner_phone": owner_phone,
        })
    return suppliers
