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
    "بيع_نقدي": 0.45,
    "بيع_آجل": 0.12,
    "بيع_جزئي": 0.08,
    "شراء_نقدي": 0.15,
    "شراء_آجل": 0.08,
    "شراء_جزئي": 0.05,
    "مرتجع_عميل": 0.04,
    "مرتجع_مورد": 0.03,
}
