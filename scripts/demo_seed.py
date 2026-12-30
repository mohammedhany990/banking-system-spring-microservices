#!/usr/bin/env python3
import argparse
import datetime as dt
import os
import subprocess
import sys
from decimal import Decimal, ROUND_HALF_UP

TODAY = dt.date.today()
MONTHS = 7
OPERATOR = "admin@admin.com"
DEMO_EMAIL = "nour.hassan@hanybank.example"
DEMO_PASSWORD = "Demo!Pass123"
DEMO_PASSWORD_HASH = "$2b$10$Ia.RqsB/4YfjTMvlnCi22uidX5K1MLyNzRHUussat/Po1wr1TS/Y."
CARD_PIN_HASH = "$2b$10$MJk/ZnS9gZOov7BM4glYa.XPnEZAZFMMyfDJn22D5HcKJFPdbQSuy"
USER_ID_BASE = 100
DB_ORDER = ("userdb", "customer", "bankaccount", "transaction", "card", "loan", "notification")


def money(value):
    return Decimal(str(value)).quantize(Decimal("0.01"), rounding=ROUND_HALF_UP)


def text_money(value):
    return f"{money(value):,.2f}"


def lit(value):
    if value is None:
        return "null"
    if isinstance(value, bool):
        return "true" if value else "false"
    if isinstance(value, (int, Decimal)):
        return str(value)
    return "'" + str(value).replace("'", "''") + "'"


def insert_sql(table, rows):
    if not rows:
        return ""
    columns = list(rows[0].keys())
    body = ",\n  ".join("(" + ", ".join(lit(row[column]) for column in columns) + ")" for row in rows)
    return f"insert into {table} ({', '.join(columns)}) values\n  {body};\n"


def month_start(offset):
    total = TODAY.year * 12 + (TODAY.month - 1) + offset
    return dt.date(total // 12, total % 12 + 1, 1)


def month_of(index):
    return month_start(index - (MONTHS - 1))


def on(index, day, hour=9, minute=30):
    start = month_of(index)
    return dt.datetime.combine(dt.date(start.year, start.month, day), dt.time(hour, minute))


def days_ago(count):
    return dt.datetime.combine(TODAY - dt.timedelta(days=count), dt.time(10, 15))


def at(day, hour=10, minute=15):
    return dt.datetime.combine(day, dt.time(hour, minute))


def pick(values, index):
    if isinstance(values, (list, tuple)):
        return values[index % len(values)]
    return values


def luhn(base):
    total = 0
    for position, character in enumerate(reversed(base)):
        digit = int(character)
        if position % 2 == 0:
            digit *= 2
            if digit > 9:
                digit -= 9
        total += digit
    return str((10 - total % 10) % 10)


def account_number(kind, number):
    prefix = "20" if kind == "CURRENT" else "10"
    body = f"{prefix}{3141592653589 + number * 104729:014d}"
    return body + luhn(body)


def iban_for(number):
    basic = "0001" + "0001" + number
    rearranged = basic + "EG" + "00"
    digits = "".join(str(ord(character) - 55) if character.isalpha() else character for character in rearranged)
    remainder = 0
    for character in digits:
        remainder = (remainder * 10 + int(character)) % 97
    return "EG" + f"{98 - remainder:02d}" + basic


def card_number(number):
    return "4539" + f"{100000000000 + number * 7919:012d}"


class Seed:
    def __init__(self):
        self.tables = {}
        self.balance = {}
        self.movements = []
        self.tx_seq = 0
        self.entry_seq = 0
        self.ref_seq = 0
        self.key_seq = 0

    def rows(self, table):
        return self.tables.setdefault(table, [])

    def add(self, table, **row):
        self.rows(table).append(row)
        return row

    def reference(self, prefix):
        self.ref_seq += 1
        return f"{prefix}-{self.ref_seq:06d}"

    def key(self, prefix):
        self.key_seq += 1
        return f"demo-{prefix}-{self.key_seq:05d}"

    def move(self, when, kind, legs, treasury, rows):
        self.movements.append({"when": when, "kind": kind, "legs": legs, "treasury": treasury, "rows": rows})

    def post(self, when, kind, account, customer, amount, direction, tx_type, description,
             code=None, param=None, param2=None, related=None, counterparty=None,
             deposit_source=None, source_ref=None, operator=None, treasury=None,
             reference=None, legs=None):
        self.move(
            when=when,
            kind=kind,
            legs=legs or [(account, "DEBIT" if direction == "OUT" else "CREDIT")],
            treasury=treasury,
            rows=[{
                "account_id": account,
                "customer_id": customer,
                "when": when,
                "amount": money(amount),
                "type": tx_type,
                "direction": direction,
                "description": description,
                "code": code,
                "param": param,
                "param2": param2,
                "related": related,
                "counterparty": counterparty,
                "reference": reference or self.reference("TX"),
                "key": self.key(tx_type.lower()),
                "deposit_source": deposit_source,
                "source_ref": source_ref,
                "operator": operator,
            }],
        )

    def deposit(self, when, account, customer, amount, payer, narration=None, source="INCOMING_TRANSFER",
                reference=None, operator=OPERATOR):
        code = "teller_deposit_" + source.lower()
        treasury = {"CASH": "CASH_AT_BRANCH", "CHEQUE": "CHEQUE_CLEARING",
                    "INCOMING_TRANSFER": "INCOMING_TRANSFER_CLEARING"}[source]
        self.post(
            when, "TELLER_DEPOSIT", account, customer, amount, "IN", "DEPOSIT",
            narration or f"Deposit from {payer}",
            code=None if narration else code, param=None if narration else text_money(amount),
            deposit_source=source, source_ref=reference or self.reference(payer.split()[0].upper()[:4]),
            operator=operator,
            treasury=(treasury, "DEBIT"),
        )

    def spend(self, when, account, customer, amount, description, treasury="CASH_AT_BRANCH"):
        self.post(when, "WITHDRAWAL", account, customer, amount, "OUT", "WITHDRAWAL", description,
                  treasury=(treasury, "CREDIT"))

    def pay_bill(self, when, account, customer, amount, biller_code, biller_name, bill_reference):
        self.post(when, "BILL_PAYMENT", account, customer, amount, "OUT", "BILL_PAYMENT",
                  f"Bill payment to {biller_name}, reference {bill_reference}",
                  code="bill_payment", param=biller_code, param2=bill_reference,
                  treasury=("BILLERS_CLEARING", "CREDIT"))
        self.add("bill_payments", customer_id=customer, account_id=account, biller_code=biller_code,
                 biller_name=biller_name, bill_reference=bill_reference, amount=money(amount),
                 status="COMPLETED", paid_at=when, idempotency_key=self.key("bill"))

    def transfer(self, when, source, target, amount, narration, sender_customer, receiver_customer,
                 external=None):
        reference = self.reference("TRF")
        self.move(
            when=when,
            kind="TRANSFER",
            legs=[(source, "DEBIT"), (target, "CREDIT")] if target else [(source, "DEBIT")],
            treasury=("INCOMING_TRANSFER_CLEARING", "CREDIT") if external else None,
            rows=[
                {
                    "account_id": source, "customer_id": sender_customer, "when": when,
                    "amount": money(amount), "type": "TRANSFER", "direction": "OUT",
                    "description": narration, "code": None,
                    "param": None, "param2": None, "related": target,
                    "counterparty": external, "reference": reference, "key": self.key("transfer"),
                    "deposit_source": None, "source_ref": None, "operator": None,
                },
            ] + ([{
                "account_id": target, "customer_id": receiver_customer, "when": when,
                "amount": money(amount), "type": "TRANSFER", "direction": "IN",
                "description": f"Transfer from account {account_number_of(source)}", "code": None,
                "param": None, "param2": None, "related": source,
                "counterparty": None, "reference": reference, "key": None,
                "deposit_source": None, "source_ref": None, "operator": None,
            }] if target else []),
        )

    def loan_payout(self, when, account, customer, amount, loan_reference):
        self.post(when, "LOAN_DISBURSEMENT", account, customer, amount, "IN", "LOAN_DISBURSEMENT",
                  f"Loan {loan_reference} paid out", code="loan_payout", param=loan_reference,
                  treasury=("LOANS_RECEIVABLE", "DEBIT"))

    def loan_repayment(self, when, account, customer, amount, loan_reference, installment):
        self.post(when, "LOAN_REPAYMENT", account, customer, amount, "OUT", "LOAN_REPAYMENT",
                  f"Loan {loan_reference} installment {installment}", code="loan_installment",
                  param=loan_reference, param2=str(installment),
                  treasury=("LOANS_RECEIVABLE", "CREDIT"))

    def finalize(self):
        self.movements.sort(key=lambda movement: movement["when"])
        for movement in self.movements:
            self.entry_seq += 1
            entry = self.entry_seq
            ids = []
            for row in movement["rows"]:
                self.tx_seq += 1
                ids.append(self.tx_seq)
                signed = money(row["amount"]) * (1 if row["direction"] == "IN" else -1)
                self.balance[row["account_id"]] = self.balance.get(row["account_id"], Decimal("0")) + signed
                self.add(
                    "transactions", id=self.tx_seq, account_id=row["account_id"],
                    customer_id=row["customer_id"], transaction_date=row["when"],
                    amount=money(row["amount"]), type=row["type"], description=row["description"],
                    description_code=row["code"], description_param=row["param"],
                    description_param2=row["param2"], related_account_id=row["related"],
                    counterparty_account_number=row["counterparty"], direction=row["direction"],
                    status="COMPLETED", reference_number=row["reference"],
                    idempotency_key=row["key"], deposit_source=row["deposit_source"],
                    source_reference=row["source_ref"], operator_username=row["operator"],
                    ledger_entry_id=entry,
                )
            self.add("ledger_entries", id=entry, entry_number=f"LE-DEMO{entry:06d}",
                     entry_date=movement["when"], kind=movement["kind"], transaction_id=ids[0],
                     operator_username=OPERATOR, reason=None)
            postings = list(movement["legs"])
            if movement["treasury"]:
                postings.append(("TREASURY", movement["treasury"][1]))
            for account, side in postings:
                treasury = movement["treasury"][0] if account == "TREASURY" else None
                self.add("ledger_postings", entry_id=entry, side=side,
                         account_kind="TREASURY" if treasury else "CUSTOMER",
                         treasury_account=treasury, bank_account_id=None if treasury else account,
                         amount=money(movement["rows"][0]["amount"]), posted_at=movement["when"])
        for account, balance in self.balance.items():
            if balance < 0:
                raise SystemExit(f"demo plan drives account {account} to {balance}")


PEOPLE = [
    {
        "id": 1, "first": "Nour", "last": "Hassan Elsayed", "email": DEMO_EMAIL,
        "phone": "01001234567", "address": "14 Makram Ebeid Street, Nasr City", "city": "Cairo",
        "dob": "1994-03-18", "national_id": "29403181234567", "language": "en",
        "accounts": [
            {"id": 1, "type": "CURRENT", "opening": "8400.00"},
            {"id": 2, "type": "SAVINGS", "opening": "5000.00"},
        ],
    },
    {
        "id": 2, "first": "Ahmed", "last": "Mahmoud Fathy", "email": "ahmed.fathy@hanybank.example",
        "phone": "01122334455", "address": "22 El-Thawra Street, Heliopolis", "city": "Cairo",
        "dob": "1979-07-02", "national_id": "27907021234567", "language": "ar",
        "accounts": [
            {"id": 3, "type": "CURRENT", "opening": "41000.00"},
            {"id": 4, "type": "SAVINGS", "opening": "320000.00"},
            {"id": 5, "type": "FIXED_DEPOSIT", "opening": "0.00", "opened": (3, 12)},
        ],
    },
    {
        "id": 3, "first": "Mona", "last": "Ibrahim Abdelrahman", "email": "mona.ibrahim@hanybank.example",
        "phone": "01233445566", "address": "8 Ahmed Orabi Street, Shubra El-Kheima", "city": "Qalyubia",
        "dob": "1988-11-23", "national_id": "28811231234567", "language": "ar",
        "accounts": [
            {"id": 6, "type": "CURRENT", "opening": "3200.00"},
            {"id": 7, "type": "SAVINGS", "opening": "9000.00"},
        ],
    },
    {
        "id": 4, "first": "Karim", "last": "Adel Mostafa", "email": "karim.adel@hanybank.example",
        "phone": "01555667788", "address": "31 Road 9, Maadi", "city": "Cairo",
        "dob": "1991-05-14", "national_id": "29105141234567", "language": "en",
        "accounts": [
            {"id": 8, "type": "CURRENT", "opening": "6000.00"},
            {"id": 9, "type": "SAVINGS", "opening": "14000.00"},
        ],
    },
    {
        "id": 5, "first": "Sara", "last": "Tarek Elshamy", "email": "sara.tarek@hanybank.example",
        "phone": "01099887766", "address": "5 El-Hegaz Street, Heliopolis", "city": "Cairo",
        "dob": "1992-09-30", "national_id": "29209301234567", "language": "en",
        "accounts": [
            {"id": 10, "type": "CURRENT", "opening": "7600.00"},
            {"id": 11, "type": "SAVINGS", "opening": "22000.00"},
        ],
    },
    {
        "id": 6, "first": "Youssef", "last": "Samir Abdelaziz", "email": "youssef.samir@hanybank.example",
        "phone": "01277889900", "address": "12 El-Merghany Street, Heliopolis", "city": "Cairo",
        "dob": "1968-01-19", "national_id": "26801191234567", "language": "ar",
        "accounts": [
            {"id": 12, "type": "CURRENT", "opening": "180000.00"},
            {"id": 13, "type": "CURRENT", "opening": "60000.00"},
            {"id": 14, "type": "SAVINGS", "opening": "850000.00"},
            {"id": 15, "type": "FIXED_DEPOSIT", "opening": "0.00", "opened": (1, 12)},
        ],
    },
    {
        "id": 7, "first": "Fatma", "last": "Ali Elgendy", "email": "fatma.elgendy@hanybank.example",
        "phone": "01066778899", "address": "3 El-Saad Street, Shibin El-Qanater", "city": "Qalyubia",
        "dob": "1957-04-08", "national_id": "25704081234567", "language": "ar",
        "accounts": [
            {"id": 16, "type": "CURRENT", "opening": "2400.00"},
            {"id": 17, "type": "SAVINGS", "opening": "18000.00"},
        ],
    },
    {
        "id": 8, "first": "Omar", "last": "Khaled Hassan", "email": "omar.khaled@hanybank.example",
        "phone": "01188990011", "address": "27 El-Gish Street, Shibin El-Qanater", "city": "Qalyubia",
        "dob": "1999-12-05", "national_id": "29912051234567", "language": "ar",
        "accounts": [
            {"id": 18, "type": "CURRENT", "opening": "1800.00"},
        ],
    },
    {
        "id": 9, "first": "Hala", "last": "Mostafa Kamel", "email": "hala.kamel@hanybank.example",
        "phone": "01299001122", "address": "9 El-Nasr Road, Nasr City", "city": "Cairo",
        "dob": "1985-08-21", "national_id": "28508211234567", "language": "en",
        "accounts": [
            {"id": 19, "type": "CURRENT", "opening": "12500.00"},
            {"id": 20, "type": "SAVINGS", "opening": "40000.00"},
        ],
    },
]

CARDS = [
    {"id": 1, "account": 1, "customer": 1, "network": "VISA", "type": "DEBIT", "status": "ACTIVE",
     "per": "20000.00", "period": "60000.00", "international": True, "expires": (2029, 8)},
    {"id": 2, "account": 3, "customer": 2, "network": "MASTERCARD", "type": "CREDIT", "status": "ACTIVE",
     "per": "50000.00", "period": "200000.00", "international": True, "expires": (2030, 2)},
    {"id": 3, "account": 6, "customer": 3, "network": "MEEZA", "type": "DEBIT", "status": "FROZEN",
     "per": "10000.00", "period": "30000.00", "international": False, "expires": (2028, 5)},
    {"id": 4, "account": 6, "customer": 3, "network": "VISA", "type": "DEBIT", "status": "EXPIRED",
     "per": "10000.00", "period": "30000.00", "international": False, "expires": (2026, 9)},
    {"id": 5, "account": 8, "customer": 4, "network": "VISA", "type": "DEBIT", "status": "ACTIVE",
     "per": "15000.00", "period": "40000.00", "international": True, "expires": (2029, 3)},
    {"id": 6, "account": 8, "customer": 4, "network": "VISA", "type": "DEBIT", "status": "CANCELLED",
     "per": "10000.00", "period": "30000.00", "international": False, "expires": (2027, 11)},
    {"id": 7, "account": 10, "customer": 5, "network": "VISA", "type": "DEBIT", "status": "FROZEN",
     "per": "15000.00", "period": "50000.00", "international": True, "expires": (2029, 1)},
    {"id": 8, "account": 12, "customer": 6, "network": "VISA", "type": "DEBIT", "status": "ACTIVE",
     "per": "100000.00", "period": "400000.00", "international": True, "expires": (2029, 10)},
    {"id": 9, "account": 13, "customer": 6, "network": "MASTERCARD", "type": "CREDIT", "status": "BLOCKED",
     "per": "60000.00", "period": "250000.00", "international": True, "expires": (2030, 6)},
    {"id": 10, "account": 16, "customer": 7, "network": "MEEZA", "type": "DEBIT", "status": "ACTIVE",
     "per": "5000.00", "period": "15000.00", "international": False, "expires": (2028, 12)},
    {"id": 11, "account": 18, "customer": 8, "network": "VISA", "type": "DEBIT", "status": "ACTIVE",
     "per": "7500.00", "period": "20000.00", "international": False, "expires": (2029, 7)},
    {"id": 12, "account": 19, "customer": 9, "network": "MASTERCARD", "type": "CREDIT", "status": "ACTIVE",
     "per": "30000.00", "period": "90000.00", "international": True, "expires": (2030, 4)},
]

LOANS = [
    {"id": 1, "customer": 1, "account": 1, "amount": "60000.00", "term": 24, "rate": 19.50,
     "product": ("PERSONAL", "Personal loan"), "status": "ACTIVE", "applied": (3, 2), "disbursed": (3, 6),
     "paid": 3},
    {"id": 2, "customer": 2, "account": 3, "amount": "480000.00", "term": 60, "rate": 17.25,
     "product": ("AUTO", "Car finance"), "status": "ACTIVE", "applied": (0, 1), "disbursed": (0, 2),
     "paid": 6},
    {"id": 3, "customer": 3, "account": 6, "amount": "20000.00", "term": 18, "rate": 21.75,
     "product": ("PERSONAL_STARTER", "Starter personal loan"), "status": "ACTIVE", "applied": (0, 2),
     "disbursed": (0, 4), "paid": 6},
    {"id": 4, "customer": 5, "account": 10, "amount": "120000.00", "term": 36, "rate": 19.50,
     "product": ("PERSONAL", "Personal loan"), "status": "OVERDUE", "applied": (0, 3),
     "disbursed": (0, 5), "paid": 5},
    {"id": 5, "customer": 6, "account": 13, "amount": "15000.00", "term": 6, "rate": 21.75,
     "product": ("PERSONAL_STARTER", "Starter personal loan"), "status": "PAID", "applied": (0, 6),
     "disbursed": (0, 8), "paid": 6},
    {"id": 6, "customer": 7, "account": 16, "amount": "40000.00", "term": 24, "rate": 19.50,
     "product": ("PERSONAL", "Personal loan"), "status": "PENDING", "applied": (6, 27), "disbursed": None,
     "paid": 0},
    {"id": 7, "customer": 9, "account": 19, "amount": "300000.00", "term": 48, "rate": 19.50,
     "product": ("PERSONAL", "Personal loan"), "status": "REJECTED", "applied": (4, 12), "disbursed": None,
     "paid": 0},
]


def card_purchase(seed, when, card, amount, merchant, outcome="APPROVED"):
    reference = seed.reference("AUTH")
    if outcome == "APPROVED":
        seed.post(when, "WITHDRAWAL", card["account"], card["customer"], amount, "OUT", "WITHDRAWAL",
                  f"Card payment \u00b7 {merchant}", treasury=("CASH_AT_BRANCH", "CREDIT"),
                  reference=reference)
    seed.add("card_authorisations", card_id=card["id"], merchant=merchant, amount=money(amount),
             currency="EGP", exchange_rate=Decimal("1.000000"), amount_in_egp=money(amount),
             outcome=outcome,
             decline_code=None if outcome == "APPROVED" else "PERIOD_LIMIT_EXCEEDED",
             reference=reference, occurred_at=when)


def loan_quote(principal, term, rate):
    monthly = Decimal(str(rate)) / Decimal("100") / Decimal("12")
    r = float(monthly)
    payment = float(principal) * r / (1.0 - (1.0 + r) ** -term)
    schedule = []
    remaining = Decimal(str(principal))
    step = money(payment)
    for month in range(1, term + 1):
        interest = money(remaining * monthly)
        principal_part = step - interest
        amount = step
        if month == term:
            principal_part = remaining
            amount = principal_part + interest
        remaining = remaining - principal_part
        schedule.append(money(amount))
    return schedule


def build_structure(seed):
    opened = on(0, 1, 8, 45)
    application_id = 0
    for person in PEOPLE:
        full_name = f"{person['first']} {person['last']}"
        seed.add("users", id=USER_ID_BASE + person["id"], full_name=full_name, username=person["email"],
                 email=person["email"], password=DEMO_PASSWORD_HASH, role="CUSTOMER",
                 customer_id=person["id"], active=True, totp_secret=None, totp_enabled=False,
                 email_verified=True)
        seed.add("customers", id=person["id"], first_name=person["first"], last_name=person["last"],
                 username=person["email"], email=person["email"], phone=person["phone"],
                 address=f"{person['address']}, {person['city']}", active=True, status="ACTIVE",
                 status_reason=None, status_changed_by=None, status_changed_at=None,
                 preferred_language=person["language"])
        seed.add("device_sessions", user_id=USER_ID_BASE + person["id"], label="Chrome on Windows",
                 client_time_zone="Africa/Cairo", ip_address="41.33.18." + str(20 + person["id"]),
                 first_seen=opened, last_seen=days_ago(1), ended=False, ended_at=None)
        seed.add("sign_in_attempts", user_id=USER_ID_BASE + person["id"], username=person["email"], succeeded=True,
                 failure_code=None, device_label="Chrome on Windows",
                 ip_address="41.33.18." + str(20 + person["id"]), attempted_at=days_ago(1))
        seed.add("audit_log", occurred_at=opened, user_id=USER_ID_BASE + person["id"], username=person["email"],
                 event_type="REGISTER", details="Account registered", details_code="account_registered",
                 details_param=None, subject_customer_id=person["id"], subject_user_id=USER_ID_BASE + person["id"],
                 reason=None, ip_address="41.33.18." + str(20 + person["id"]))
        seed.add("audit_log", occurred_at=days_ago(1), user_id=USER_ID_BASE + person["id"],
                 username=person["email"], event_type="LOGIN_SUCCESS",
                 details="Signed in from Chrome on Windows", details_code="signed_in_from",
                 details_param="Chrome on Windows", subject_customer_id=person["id"],
                 subject_user_id=USER_ID_BASE + person["id"], reason=None,
                 ip_address="41.33.18." + str(20 + person["id"]))
        for account in person["accounts"]:
            number = account_number(account["type"], account["id"])
            when = on(account.get("opened", (0, 1))[0], account.get("opened", (0, 1))[1], 9, 5)
            application_id += 1
            seed.add("account_applications", id=application_id, customer_id=person["id"],
                     full_name=full_name, national_id=person["national_id"],
                     date_of_birth=person["dob"], address=person["address"], city=person["city"],
                     contact_phone=person["phone"], contact_email=person["email"],
                     account_type=account["type"], status="APPROVED",
                     submitted_at=when - dt.timedelta(days=3), review_started_at=when - dt.timedelta(days=2),
                     reviewed_by=OPERATOR, decided_at=when - dt.timedelta(hours=6),
                     decision_reason="Identity documents checked at the branch",
                     account_id=account["id"], account_number=number)
            frozen = account["id"] == 10
            seed.add("accounts", id=account["id"], customer_id=person["id"], account_number=number,
                     iban=iban_for(number), legacy_account_number=None, balance=Decimal("0.00"),
                     account_type=account["type"], active=not frozen,
                     deactivated_by="BANK" if frozen else None,
                     opening_status="OPEN", decision_reason="Identity documents checked at the branch",
                     application_id=application_id, decided_by=OPERATOR,
                     decided_at=when - dt.timedelta(hours=6))
            seed.add("account_audit_events", account_id=None, customer_id=person["id"],
                     action="ACCOUNT_APPLICATION_SUBMITTED",
                     details=f"Applied for a {account['type']} account",
                     details_code="account_application_submitted",
                     details_param=account["type"].lower(), reason=None, acting_username=person["email"],
                     acting_user_id=USER_ID_BASE + person["id"], occurred_at=when - dt.timedelta(days=3))
            seed.add("account_audit_events", account_id=account["id"], customer_id=person["id"],
                     action="ACCOUNT_OPENED", details=f"Opened account {number}",
                     details_code="account_opened", details_param=number, reason=None,
                     acting_username=OPERATOR, acting_user_id=1, occurred_at=when)
            if frozen:
                seed.add("account_audit_events", account_id=account["id"], customer_id=person["id"],
                         action="ACCOUNTS_FROZEN", details=f"Froze account {number}",
                         details_code="accounts_frozen", details_param=number,
                         reason="Court order received from the public prosecutor",
                         acting_username=OPERATOR, acting_user_id=1, occurred_at=FROZEN_AT)
                seed.add("audit_log", occurred_at=FROZEN_AT, user_id=1, username=OPERATOR,
                         event_type="ACCOUNTS_FROZEN", details=f"Froze account {number}",
                         details_code="accounts_frozen", details_param=number,
                         subject_customer_id=person["id"], subject_user_id=USER_ID_BASE + person["id"],
                         reason="Court order received from the public prosecutor",
                         ip_address="41.33.18.4")
            if Decimal(account["opening"]) > 0:
                seed.deposit(when, account["id"], person["id"], account["opening"],
                             "Opening deposit", narration="Opening deposit at the branch", source="CASH")
        person["application_count"] = application_id
    seed.add("account_applications", id=21, customer_id=8, full_name="Omar Khaled Hassan",
             national_id="29912051234567", date_of_birth="1999-12-05",
             address="27 El-Gish Street, Shibin El-Qanater", city="Qalyubia", contact_phone="01188990011",
             contact_email="omar.khaled@hanybank.example", account_type="SAVINGS", status="SUBMITTED",
             submitted_at=days_ago(2), review_started_at=None, reviewed_by=None, decided_at=None,
             decision_reason=None, account_id=None, account_number=None)
    seed.add("account_audit_events", account_id=None, customer_id=8,
             action="ACCOUNT_APPLICATION_SUBMITTED", details="Applied for a SAVINGS account",
             details_code="account_application_submitted", details_param="savings", reason=None,
             acting_username="omar.khaled@hanybank.example", acting_user_id=USER_ID_BASE + 8,
             occurred_at=days_ago(2))


def build_cards(seed):
    frozen_old = days_ago(35)
    for card in CARDS:
        person = next(item for item in PEOPLE if item["id"] == card["customer"])
        seed.add("cards", id=card["id"], card_number=card_number(card["id"]),
                 card_holder_name=f"{person['first']} {person['last']}".upper(),
                 expiry_date=dt.date(card["expires"][0], card["expires"][1], 28),
                 per_transaction_limit=money(card["per"]), period_limit=money(card["period"]),
                 period_type="MONTHLY", international_enabled=card["international"],
                 pin_hash=CARD_PIN_HASH, pin_attempts=0, pin_locked_until=None,
                 card_network=card["network"], card_type=card["type"], status=card["status"],
                 account_id=card["account"])
        seed.add("card_audit_events", card_id=card["id"], action="ISSUED",
                 actor_username=OPERATOR, actor_user_id=1,
                 detail=f"Card issued on account {card['account']}", occurred_at=opened_at())
        if card["status"] == "FROZEN":
            when = frozen_old if card["id"] == 3 else days_ago(12)
            seed.add("card_audit_events", card_id=card["id"], action="FROZEN",
                     actor_username=person["email"], actor_user_id=USER_ID_BASE + person["id"],
                     detail="Frozen from the app", occurred_at=when)
        if card["status"] == "CANCELLED":
            seed.add("card_audit_events", card_id=card["id"], action="CANCELLED",
                     actor_username=person["email"], actor_user_id=USER_ID_BASE + person["id"],
                     detail="Replaced by a new card", occurred_at=days_ago(120))
        if card["status"] == "BLOCKED":
            seed.add("card_audit_events", card_id=card["id"], action="BLOCKED",
                     actor_username=OPERATOR, actor_user_id=1,
                     detail="Reported lost and blocked by the contact centre", occurred_at=days_ago(30))


def opened_at():
    return on(0, 1, 8, 50)


def build_loans(seed):
    for loan in LOANS:
        person = next(item for item in PEOPLE if item["id"] == loan["customer"])
        applied = on(loan["applied"][0], loan["applied"][1], 11, 20)
        disbursed = on(loan["disbursed"][0], loan["disbursed"][1], 12, 5) if loan["disbursed"] else None
        created = applied.date()
        due = add_months(created, loan["term"])
        reference = f"LN-2026-{loan['id']:04d}"
        seed.add("loans", id=loan["id"], customer_id=loan["customer"], account_id=loan["account"],
                 amount=money(loan["amount"]), term_in_months=loan["term"],
                 interest_rate=loan["rate"], product_code=loan["product"][0],
                 product_name=loan["product"][1], status=loan["status"], created_at=created,
                 due_date=due, disbursed_at=disbursed.date() if disbursed else None,
                 disbursed_amount=money(loan["amount"]) if disbursed else None,
                 disbursement_reference=reference if disbursed else None)
        seed.add("loan_audit_events", loan_id=loan["id"], customer_id=loan["customer"],
                 action="LOAN_APPLIED",
                 details=f"Applied for a loan of {text_money(loan['amount'])} EGP over {loan['term']} months",
                 details_code=None, details_param=None, details_param_2=None, reason=None,
                 acting_username=person["email"], acting_user_id=USER_ID_BASE + person["id"], occurred_at=applied)
        if loan["status"] in ("ACTIVE", "OVERDUE", "PAID") and disbursed:
            seed.loan_payout(disbursed, loan["account"], loan["customer"], loan["amount"], reference)
            seed.add("loan_audit_events", loan_id=loan["id"], customer_id=loan["customer"],
                     action="LOAN_APPROVED",
                     details=f"Approved loan {loan['id']} for {text_money(loan['amount'])} EGP",
                     details_code="loan_approved", details_param=str(loan["id"]),
                     details_param_2=text_money(loan["amount"]), reason=None, acting_username=OPERATOR,
                     acting_user_id=1, occurred_at=disbursed)
            schedule = loan_quote(loan["amount"], loan["term"], loan["rate"])
            for number, amount in enumerate(schedule, start=1):
                due_date = add_months(disbursed.date(), number)
                paid = number <= loan["paid"]
                seed.add("loan_repayments", loan_id=loan["id"], due_date=due_date, amount=amount,
                         is_paid=paid, payment_date=due_date if paid else None,
                         amount_paid=amount if paid else None, late_fee=Decimal("0.00"),
                         created_at=disbursed.date())
                if paid:
                    seed.loan_repayment(at(due_date, 10, 40), loan["account"], loan["customer"], amount,
                                        reference, number)
        if loan["status"] == "REJECTED":
            seed.add("loan_audit_events", loan_id=loan["id"], customer_id=loan["customer"],
                     action="LOAN_REJECTED",
                     details=f"Rejected loan {loan['id']} for {text_money(loan['amount'])} EGP",
                     details_code="loan_rejected", details_param=str(loan["id"]),
                     details_param_2=text_money(loan["amount"]),
                     reason="The requested amount is above what the declared income supports",
                     acting_username=OPERATOR, acting_user_id=1, occurred_at=applied + dt.timedelta(days=2))


def add_months(value, count):
    total = value.year * 12 + (value.month - 1) + count
    return dt.date(total // 12, total % 12 + 1, value.day)


PLAN = {
    1: {
        "income": [{"account": 1, "day": 25, "amounts": ["24500.00"], "payer": "Cairo Digital Systems"}],
        "external": [{"account": 1, "day": 1, "amounts": ["6500.00"], "to": "1000077312",
                      "narration": "Rent - flat 7, El Rehab"}],
        "transfers": [{"from": 1, "to": 16, "day": 5, "amounts": ["1500.00"], "narration": "Family support"},
                      {"from": 1, "to": 2, "day": 26, "amounts": ["3000.00"], "narration": "Monthly saving"}],
        "bills": [{"account": 1, "day": 3, "code": "INTERNET", "name": "Home Internet", "ref": "INT-8841",
                   "amounts": ["450.00"]},
                  {"account": 1, "day": 9, "code": "ELEC", "name": "Electricity Company", "ref": "ELC-3310",
                   "amounts": ["385.50", "412.75", "368.20", "441.90", "399.35", "420.10", "388.60"]},
                  {"account": 1, "day": 12, "code": "MOBILE", "name": "Mobile Top-Up", "ref": "MOB-0910",
                   "amounts": ["250.00"]},
                  {"account": 1, "day": 16, "code": "WATER", "name": "Water Utility", "ref": "WTR-5520",
                   "amounts": ["132.40", "128.75", "141.20", "136.50", "129.90", "144.30", "133.85"]}],
        "card": [{"card": 1, "day": 7, "merchant": "Seoudi Market",
                  "amounts": ["412.75", "388.20", "456.90", "521.35", "398.60", "447.15", "505.80"]},
                 {"card": 1, "day": 14, "merchant": "Vodafone Egypt", "amounts": ["250.00"]},
                 {"card": 1, "day": 21, "merchant": "Uber Egypt",
                  "amounts": ["86.50", "124.00", "95.75", "142.30", "110.00", "78.90", "133.40"]},
                 {"card": 1, "day": 27, "merchant": "Amazon.eg",
                  "amounts": ["349.00", "1249.00", "189.50", "799.00", "459.75", "2150.00", "320.00"]}],
        "cash": [{"account": 1, "day": 20, "amounts": ["1500.00"],
                  "label": "ATM withdrawal - Nasr City branch"}],
        "extras": [{"month": 4, "day": 18, "kind": "deposit", "account": 2, "amount": "10000.00",
                    "payer": "Transfer from salary account", "source": "INCOMING_TRANSFER"},
                   {"month": 3, "day": 10, "kind": "external", "account": 1, "amount": "55000.00",
                    "to": "1000055117", "narration": "Transfer to El-Ahram Furniture"}],
    },
    2: {
        "income": [{"account": 3, "day": 25, "amounts": ["62000.00"], "payer": "Delta Import and Export"}],
        "external": [{"account": 3, "day": 1, "amounts": ["14000.00"], "to": "1000044815",
                      "narration": "Rent - villa 12, El Rehab"}],
        "transfers": [{"from": 3, "to": 4, "day": 26, "amounts": ["10000.00"], "narration": "Monthly saving"}],
        "bills": [{"account": 3, "day": 4, "code": "INTERNET", "name": "Home Internet", "ref": "INT-2201",
                   "amounts": ["650.00"]},
                  {"account": 3, "day": 10, "code": "ELEC", "name": "Electricity Company", "ref": "ELC-7742",
                   "amounts": ["1180.00", "1240.00", "1095.00", "1320.00", "1265.00", "1180.00", "1240.00"]},
                  {"account": 3, "day": 13, "code": "MOBILE", "name": "Mobile Top-Up", "ref": "MOB-4471",
                   "amounts": ["400.00"]},
                  {"account": 3, "day": 17, "code": "WATER", "name": "Water Utility", "ref": "WTR-1180",
                   "amounts": ["240.00", "255.00", "232.00", "268.00", "245.00", "238.00", "252.00"]}],
        "card": [{"card": 2, "day": 6, "merchant": "Carrefour City Centre",
                  "amounts": ["1240.50", "890.00", "1675.25", "1120.00", "980.40", "1410.75", "1050.00"]},
                 {"card": 2, "day": 15, "merchant": "Shell Heliopolis", "amounts": ["650.00"]},
                 {"card": 2, "day": 22, "merchant": "Four Seasons Nile Plaza",
                  "amounts": ["2450.00", "1890.00", "3120.00", "2050.00", "1760.00", "2880.00", "2140.00"]}],
        "cash": [{"account": 3, "day": 19, "amounts": ["3000.00"],
                  "label": "ATM withdrawal - Heliopolis branch"}],
        "extras": [{"month": 0, "day": 3, "kind": "external", "account": 3, "amount": "470000.00",
                    "to": "1000099120", "narration": "Transfer to Cairo Motors"},
                   {"month": 3, "day": 12, "kind": "transfer", "from": 4, "to": 5, "amount": "250000.00",
                    "narration": "Fixed deposit funding"},
                   {"month": 1, "day": 20, "kind": "deposit", "account": 4, "amount": "30000.00",
                    "payer": "Annual bonus", "source": "INCOMING_TRANSFER"},
                   {"month": 1, "day": 26, "kind": "deposit", "account": 3, "amount": "62000.00",
                    "payer": "Delta Import and Export", "source": "INCOMING_TRANSFER"}],
    },
    3: {
        "income": [{"account": 6, "day": 24, "amounts": ["12400.00"], "payer": "El-Nasr Preparatory School"}],
        "external": [{"account": 6, "day": 2, "amounts": ["3500.00"], "to": "1000066442",
                      "narration": "Rent - flat 3, Shubra"}],
        "transfers": [{"from": 6, "to": 7, "day": 26, "amounts": ["1000.00"], "narration": "Monthly saving"}],
        "bills": [{"account": 6, "day": 5, "code": "INTERNET", "name": "Home Internet", "ref": "INT-6603",
                   "amounts": ["300.00"]},
                  {"account": 6, "day": 9, "code": "ELEC", "name": "Electricity Company", "ref": "ELC-5591",
                   "amounts": ["245.00", "262.00", "238.00", "275.00", "251.00", "244.00", "259.00"]},
                  {"account": 6, "day": 11, "code": "MOBILE", "name": "Mobile Top-Up", "ref": "MOB-3318",
                   "amounts": ["150.00"]},
                  {"account": 6, "day": 14, "code": "WATER", "name": "Water Utility", "ref": "WTR-9940",
                   "amounts": ["96.00", "88.00", "102.00", "91.00", "87.00", "99.00", "93.00"]}],
        "card": [{"card": 3, "day": 13, "merchant": "El-Ezaby Pharmacy",
                  "amounts": ["180.00", "220.00", "165.00", "240.00", "195.00", "210.00", "0.00"]},
                 {"card": 3, "day": 18, "merchant": "Seoudi Market",
                  "amounts": ["310.00", "275.00", "340.00", "295.00", "320.00", "288.00", "0.00"]}],
        "cash": [{"account": 6, "day": 20, "amounts": ["800.00"],
                  "label": "ATM withdrawal - Shubra branch"}],
        "extras": [],
    },
}


PLAN[4] = {
    "income": [{"account": 8, "day": 9, "amounts": ["7500.00", "6000.00", "9800.00", "7200.00", "11500.00",
                                                      "8400.00", "10200.00"], "payer": "Studio Nahla",
                "label": "Payment from"},
               {"account": 8, "day": 22, "amounts": ["4500.00", "3500.00", "5600.00", "4600.00", "7100.00",
                                                       "4800.00", "6300.00"], "payer": "Cairo Brand House",
                "label": "Payment from"}],
    "external": [{"account": 8, "day": 3, "amounts": ["5200.00"], "to": "1000022119",
                  "narration": "Rent - studio 2, Maadi"}],
    "transfers": [{"from": 8, "to": 9, "day": 27, "amounts": ["2500.00"], "narration": "Monthly saving"}],
    "bills": [{"account": 8, "day": 6, "code": "INTERNET", "name": "Home Internet", "ref": "INT-7712",
               "amounts": ["450.00"]},
              {"account": 8, "day": 12, "code": "MOBILE", "name": "Mobile Top-Up", "ref": "MOB-2288",
               "amounts": ["300.00"]},
              {"account": 8, "day": 16, "code": "ELEC", "name": "Electricity Company", "ref": "ELC-8861",
               "amounts": ["380.00", "410.00", "365.00", "430.00", "395.00", "405.00", "420.00"]}],
    "card": [{"card": 5, "day": 8, "merchant": "Talabat",
              "amounts": ["245.50", "180.00", "320.75", "210.40", "275.00", "195.60", "260.30"]},
             {"card": 5, "day": 19, "merchant": "Adobe Systems", "amounts": ["1030.00"]}],
    "cash": [{"account": 8, "day": 25, "amounts": ["2000.00"], "label": "ATM withdrawal - Maadi branch"}],
    "extras": [],
}

PLAN[5] = {
    "income": [{"account": 10, "day": 24, "amounts": ["18900.00"], "payer": "El-Ezaby Pharmacy"}],
    "external": [{"account": 10, "day": 2, "amounts": ["5000.00"], "to": "1000011223",
                  "narration": "Rent - flat 9, Heliopolis"}],
    "transfers": [{"from": 10, "to": 11, "day": 26, "amounts": ["2000.00"], "narration": "Monthly saving"}],
    "bills": [{"account": 10, "day": 9, "code": "ELEC", "name": "Electricity Company", "ref": "ELC-1190",
               "amounts": ["520.00", "495.00", "540.00", "505.00", "515.00", "498.00", "530.00"]},
              {"account": 10, "day": 12, "code": "MOBILE", "name": "Mobile Top-Up", "ref": "MOB-8830",
               "amounts": ["300.00"]},
              {"account": 10, "day": 15, "code": "WATER", "name": "Water Utility", "ref": "WTR-3391",
               "amounts": ["110.00", "102.00", "118.00", "105.00", "108.00", "112.00", "106.00"]}],
    "card": [{"card": 7, "day": 13, "merchant": "El-Ezaby Pharmacy",
              "amounts": ["260.00", "310.00", "225.00", "290.00", "275.00", "240.00", "0.00"]}],
    "cash": [{"account": 10, "day": 21, "amounts": ["1500.00"],
              "label": "ATM withdrawal - Heliopolis branch"}],
    "extras": [{"month": 0, "day": 9, "kind": "external", "account": 10, "amount": "95000.00",
                "to": "1000077331", "narration": "Transfer to El-Shorouk Clinic"}],
}

PLAN[6] = {
    "income": [{"account": 12, "day": 5, "amounts": ["88500.00", "64200.00", "121750.00", "95300.00",
                                                      "143600.00", "78900.00", "112400.00"],
                "payer": "Nile Construction Group", "label": "Payment from"},
               {"account": 12, "day": 20, "amounts": ["42000.00", "38000.00", "51000.00", "46000.00",
                                                       "62000.00", "39500.00", "48000.00"],
                "payer": "El-Shorouk Developments", "label": "Payment from"}],
    "external": [{"account": 12, "day": 8, "amounts": ["42000.00", "31500.00", "58000.00", "46700.00",
                                                        "63200.00", "38900.00", "51400.00"],
                  "to": "1000033118", "narration": "Transfer to El-Mohandes Steel"},
                 {"account": 12, "day": 28, "amounts": ["28000.00"], "to": "1000055221",
                  "narration": "Payroll - 9 employees"},
                 {"account": 12, "day": 1, "amounts": ["9000.00"], "to": "1000044815",
                  "narration": "Rent - head office"}],
    "transfers": [{"from": 12, "to": 13, "day": 26, "amounts": ["25000.00"], "narration": "Monthly drawings"},
                  {"from": 13, "to": 14, "day": 27, "amounts": ["20000.00"], "narration": "Monthly saving"}],
    "bills": [{"account": 13, "day": 10, "code": "ELEC", "name": "Electricity Company", "ref": "ELC-6612",
               "amounts": ["1450.00"]},
              {"account": 13, "day": 12, "code": "MOBILE", "name": "Mobile Top-Up", "ref": "MOB-5540",
               "amounts": ["600.00"]}],
    "card": [{"card": 8, "day": 10, "merchant": "El-Mohandes Supplies",
              "amounts": ["5400.00", "3900.00", "7200.00", "4600.00", "6100.00", "5800.00", "4300.00"]},
             {"card": 9, "day": 7, "merchant": "Gourmet Egypt",
              "amounts": ["2100.00", "1850.00", "2600.00", "1950.00", "2300.00", "0.00", "0.00"]}],
    "cash": [],
    "extras": [{"month": 1, "day": 12, "kind": "transfer", "from": 14, "to": 15, "amount": "750000.00",
                "narration": "Fixed deposit funding"}],
}

PLAN[7] = {
    "income": [{"account": 16, "day": 21, "amounts": ["7200.00"], "payer": "Egyptian Social Insurance",
                "label": "Pension from"}],
    "external": [],
    "transfers": [{"from": 16, "to": 17, "day": 27, "amounts": ["500.00"], "narration": "Monthly saving"}],
    "bills": [{"account": 16, "day": 8, "code": "ELEC", "name": "Electricity Company", "ref": "ELC-2214",
               "amounts": ["180.00", "195.00", "175.00", "205.00", "188.00", "192.00", "199.00"]},
              {"account": 16, "day": 10, "code": "MOBILE", "name": "Mobile Top-Up", "ref": "MOB-6673",
               "amounts": ["100.00"]},
              {"account": 16, "day": 13, "code": "WATER", "name": "Water Utility", "ref": "WTR-4417",
               "amounts": ["70.00", "65.00", "75.00", "68.00", "72.00", "66.00", "71.00"]}],
    "card": [{"card": 10, "day": 14, "merchant": "Seoudi Market",
              "amounts": ["320.00", "285.00", "340.00", "310.00", "295.00", "330.00", "305.00"]},
             {"card": 10, "day": 20, "merchant": "El-Ezaby Pharmacy",
              "amounts": ["145.00", "210.00", "168.00", "190.00", "155.00", "175.00", "182.00"]}],
    "cash": [{"account": 16, "day": 23, "amounts": ["500.00"], "label": "ATM withdrawal - Shibin branch"}],
    "extras": [],
}

PLAN[8] = {
    "income": [{"account": 18, "day": 24, "amounts": ["9800.00"], "payer": "Nile Audit Office"}],
    "external": [{"account": 18, "day": 2, "amounts": ["3000.00"], "to": "1000088771",
                  "narration": "Rent - room 4, Shibin El-Qanater"},
                 {"account": 18, "day": 5, "amounts": ["1500.00"], "to": "1000099002",
                  "narration": "Family support"}],
    "transfers": [],
    "bills": [{"account": 18, "day": 9, "code": "ELEC", "name": "Electricity Company", "ref": "ELC-9910",
               "amounts": ["210.00", "225.00", "198.00", "232.00", "215.00", "208.00", "220.00"]},
              {"account": 18, "day": 11, "code": "MOBILE", "name": "Mobile Top-Up", "ref": "MOB-1105",
               "amounts": ["120.00"]}],
    "card": [{"card": 11, "day": 16, "merchant": "Talabat",
              "amounts": ["185.00", "240.00", "160.00", "205.00", "175.00", "190.00", "220.00"]},
             {"card": 11, "day": 22, "merchant": "Vodafone Egypt", "amounts": ["150.00"]}],
    "cash": [{"account": 18, "day": 19, "amounts": ["800.00"], "label": "ATM withdrawal - Shibin branch"}],
    "extras": [],
}

PLAN[9] = {
    "income": [{"account": 19, "day": 23, "amounts": ["27300.00"], "payer": "Smile Care Clinic"}],
    "external": [{"account": 19, "day": 1, "amounts": ["7000.00"], "to": "1000011330",
                  "narration": "Rent - clinic flat, Nasr City"}],
    "transfers": [{"from": 19, "to": 20, "day": 26, "amounts": ["4000.00"], "narration": "Monthly saving"}],
    "bills": [{"account": 19, "day": 6, "code": "INTERNET", "name": "Home Internet", "ref": "INT-3390",
               "amounts": ["500.00"]},
              {"account": 19, "day": 9, "code": "ELEC", "name": "Electricity Company", "ref": "ELC-4470",
               "amounts": ["620.00", "585.00", "655.00", "610.00", "590.00", "635.00", "600.00"]},
              {"account": 19, "day": 12, "code": "MOBILE", "name": "Mobile Top-Up", "ref": "MOB-7724",
               "amounts": ["350.00"]},
              {"account": 19, "day": 15, "code": "WATER", "name": "Water Utility", "ref": "WTR-2258",
               "amounts": ["140.00", "132.00", "148.00", "138.00", "135.00", "142.00", "137.00"]}],
    "card": [{"card": 12, "day": 7, "merchant": "Carrefour Maadi",
              "amounts": ["780.00", "920.00", "650.00", "1050.00", "860.00", "720.00", "940.00"]},
             {"card": 12, "day": 17, "merchant": "Amazon.eg",
              "amounts": ["450.00", "1890.00", "320.00", "760.00", "1240.00", "540.00", "980.00"]}],
    "cash": [{"account": 19, "day": 21, "amounts": ["2000.00"], "label": "ATM withdrawal - Nasr City branch"}],
    "extras": [],
}


FROZEN_ACCOUNT = 10
FROZEN_CARD = 7
FROZEN_AT = days_ago(12)
BLOCKED_CARD = 9
BLOCKED_AT = days_ago(30)


def stopped(account, when):
    return account == FROZEN_ACCOUNT and when > FROZEN_AT


def card_stopped(card, when):
    return (card["id"] == FROZEN_CARD and when > FROZEN_AT) or (
        card["id"] == BLOCKED_CARD and when > BLOCKED_AT)


def account_number_of(account_id):
    for person in PEOPLE:
        for account in person["accounts"]:
            if account["id"] == account_id:
                return account_number(account["type"], account_id)
    raise SystemExit(f"no account {account_id}")


def owner_of(account_id):
    for person in PEOPLE:
        for account in person["accounts"]:
            if account["id"] == account_id:
                return person["id"]
    raise SystemExit(f"no customer owns account {account_id}")


def build_money(seed):
    cards = {card["id"]: card for card in CARDS}
    for person_id in sorted(PLAN):
        plan = PLAN[person_id]
        for month in range(MONTHS):
            for item in plan["income"]:
                when = on(month, item["day"], 9, 25)
                if when.date() > TODAY or stopped(item["account"], when):
                    continue
                seed.deposit(when, item["account"], person_id, pick(item["amounts"], month),
                             item["payer"],
                             narration=f"{item.get('label', 'Salary')} - {item['payer']}")
            for item in plan["external"]:
                when = on(month, item["day"], 11, 10)
                if when.date() > TODAY or stopped(item["account"], when):
                    continue
                seed.transfer(when, item["account"], None, pick(item["amounts"], month),
                              item["narration"], person_id, None, external=item["to"])
            for item in plan["transfers"]:
                when = on(month, item["day"], 12, 40)
                if when.date() > TODAY or stopped(item["from"], when):
                    continue
                seed.transfer(when, item["from"], item["to"], pick(item["amounts"], month),
                              item["narration"], person_id, owner_of(item["to"]))
            for item in plan["bills"]:
                when = on(month, item["day"], 8, 15)
                if when.date() > TODAY or stopped(item["account"], when):
                    continue
                seed.pay_bill(when, item["account"], person_id, pick(item["amounts"], month),
                              item["code"], item["name"], item["ref"])
            for item in plan["card"]:
                when = on(month, item["day"], 18, 5)
                card = cards[item["card"]]
                if when.date() > TODAY or card_stopped(card, when):
                    continue
                amount = pick(item["amounts"], month)
                if Decimal(amount) <= 0:
                    continue
                card_purchase(seed, when, card, amount, item["merchant"])
            for item in plan["cash"]:
                when = on(month, item["day"], 17, 30)
                if when.date() > TODAY or stopped(item["account"], when):
                    continue
                seed.spend(when, item["account"], person_id, pick(item["amounts"], month), item["label"])
            for extra in plan["extras"]:
                if extra["month"] != month:
                    continue
                when = on(month, extra["day"], 13, 15)
                if when.date() > TODAY:
                    continue
                if extra["kind"] == "deposit":
                    seed.deposit(when, extra["account"], person_id, extra["amount"], extra["payer"],
                                 narration=extra["payer"], source=extra.get("source", "INCOMING_TRANSFER"))
                elif extra["kind"] == "transfer":
                    seed.transfer(when, extra["from"], extra["to"], extra["amount"],
                                  extra["narration"], person_id, owner_of(extra["to"]))
                elif extra["kind"] == "external":
                    seed.transfer(when, extra["account"], None, extra["amount"], extra["narration"],
                                  person_id, None, external=extra["to"])


def build_standing_orders(seed):
    active = [
        (1, 1, 13, "6500.00", "Rent - flat 7, El Rehab", 1),
        (1, 1, 2, "3000.00", "Monthly saving", 26),
        (2, 3, 4, "10000.00", "Monthly saving", 26),
        (3, 6, 7, "1000.00", "Monthly saving", 26),
        (6, 12, 13, "25000.00", "Monthly drawings", 26),
        (7, 16, 17, "500.00", "Monthly saving", 27),
        (9, 19, 20, "4000.00", "Monthly saving", 26),
    ]
    for order_id, (customer, source, target, amount, description, day) in enumerate(active, start=1):
        number = next(account_number(item["type"], item["id"]) for person in PEOPLE
                      for item in person["accounts"] if item["id"] == target)
        name = next(f"{person['first']} {person['last']}" for person in PEOPLE
                    if any(item["id"] == target for item in person["accounts"]))
        seed.add("standing_orders", id=order_id, customer_id=customer, from_account_id=source,
                 to_account_id=target, to_account_number=number, to_account_name=name,
                 amount=money(amount), description=description, frequency="MONTHLY",
                 next_execution_date=add_months(TODAY, 1).replace(day=day),
                 last_executed_date=month_of(MONTHS - 1).replace(day=day), scheduled_day=day,
                 active=True, failure_count=0, last_failure_reason=None, last_failure_at=None,
                 claimed_at=None, claimed_by=None)
    seed.add("standing_orders", id=8, customer_id=5, from_account_id=10, to_account_id=11,
             to_account_number=account_number("SAVINGS", 11), to_account_name="Sara Tarek Elshamy",
             amount=money("2000.00"), description="Monthly saving", frequency="MONTHLY",
             next_execution_date=add_months(TODAY, 1).replace(day=26),
             last_executed_date=month_of(2).replace(day=26), scheduled_day=26, active=False,
             failure_count=3, last_failure_reason="INSUFFICIENT_FUNDS",
             last_failure_at=days_ago(9), claimed_at=None, claimed_by=None)


def build_beneficiaries(seed):
    links = [
        (1, 13, "Landlord - flat 7"),
        (1, 16, "Mother"),
        (1, 18, "Brother Omar"),
        (3, 16, "Sister Fatma"),
        (8, 6, "Sister Mona"),
        (9, 6, "Mona"),
        (2, 13, "Youssef"),
    ]
    for index, (customer, account, nickname) in enumerate(links, start=1):
        number = next(account_number(item["type"], item["id"]) for person in PEOPLE
                      for item in person["accounts"] if item["id"] == account)
        seed.add("beneficiaries", id=index, customer_id=customer, account_number=number,
                 nickname=nickname, account_id=account, created_at=days_ago(60 - index))


def build_limits(seed):
    seed.add("transfer_limits", customer_id=1, daily_limit=money("20000.00"),
             monthly_limit=money("100000.00"), updated_at=days_ago(45), confirm_transfers=False)
    seed.add("transfer_limits", customer_id=6, daily_limit=money("200000.00"),
             monthly_limit=money("900000.00"), updated_at=days_ago(80), confirm_transfers=True)


def email_of(customer):
    return next(person["email"] for person in PEOPLE if person["id"] == customer)


def last_four(account_id):
    for person in PEOPLE:
        for account in person["accounts"]:
            if account["id"] == account_id:
                return account_number(account["type"], account_id)[-4:]
    raise SystemExit(f"no account {account_id}")


def facts(**values):
    return "\u001f".join(f"{name}={value}" for name, value in values.items())


def build_notifications(seed):
    rows = []
    rows.append((1, on(0, 1, 9, 10), "GENERAL", "Welcome to Hany Bank",
                 "Your account is open. Transfers, cards, loans and statements are ready when you are.",
                 None, False))
    rows.append((1, on(0, 1, 9, 12), "APPLICATION_APPROVED", "Your account is ready",
                 "Your current account is open. The account number is " + account_number("CURRENT", 1) + ".",
                 facts(accountType="CURRENT", accountNumber=account_number("CURRENT", 1)), True))
    rows.append((1, on(MONTHS - 1, 25, 9, 26), "DEPOSIT", "Deposit received",
                 "24,500.00 EGP was paid into your account " + last_four(1) + ".",
                 facts(amount="24,500.00", account=last_four(1)), False))
    rows.append((1, on(MONTHS - 1, 1, 11, 12), "TRANSFER_SENT", "Transfer sent",
                 "6,500.00 EGP left your account and is on its way to account " + last_four(13) + ".",
                 facts(amount="6,500.00", account=last_four(13)), True))
    rows.append((1, on(MONTHS - 1, 20, 17, 32), "WITHDRAWAL", "Withdrawal",
                 "1,500.00 EGP was withdrawn from your account " + last_four(1) + ".",
                 facts(amount="1,500.00", account=last_four(1)), True))
    rows.append((1, on(3, 6, 12, 7), "LOAN_PAYOUT", "Loan paid out",
                 "60,000.00 EGP has been paid into your account " + last_four(1) + ".",
                 facts(amount="60,000.00", account=last_four(1)), True))
    rows.append((2, on(0, 1, 9, 30), "GENERAL", "Welcome to Hany Bank",
                 "Your account is open. Transfers, cards, loans and statements are ready when you are.",
                 None, True))
    rows.append((2, on(0, 2, 12, 9), "LOAN_PAYOUT", "Loan paid out",
                 "480,000.00 EGP has been paid into your account " + last_four(3) + ".",
                 facts(amount="480,000.00", account=last_four(3)), True))
    rows.append((3, on(0, 1, 9, 30), "GENERAL", "Welcome to Hany Bank",
                 "Your account is open. Transfers, cards, loans and statements are ready when you are.",
                 None, True))
    rows.append((4, on(0, 1, 9, 30), "GENERAL", "Welcome to Hany Bank",
                 "Your account is open. Transfers, cards, loans and statements are ready when you are.",
                 None, True))
    rows.append((5, on(0, 1, 9, 30), "GENERAL", "Welcome to Hany Bank",
                 "Your account is open. Transfers, cards, loans and statements are ready when you are.",
                 None, True))
    rows.append((5, FROZEN_AT, "ACCOUNT_FROZEN", "Your accounts are frozen",
                 "We have frozen your account " + last_four(10) + ".",
                 facts(account=last_four(10)), False))
    rows.append((6, on(0, 1, 9, 30), "GENERAL", "Welcome to Hany Bank",
                 "Your account is open. Transfers, cards, loans and statements are ready when you are.",
                 None, True))
    rows.append((6, on(MONTHS - 1, 8, 10, 45), "LOAN_REPAYMENT", "Loan repayment received",
                 "2,667.00 EGP was received against your loan.",
                 facts(amount="2,667.00", account=last_four(13)), True))
    rows.append((7, on(0, 1, 9, 30), "GENERAL", "Welcome to Hany Bank",
                 "Your account is open. Transfers, cards, loans and statements are ready when you are.",
                 None, True))
    rows.append((8, on(0, 1, 9, 30), "GENERAL", "Welcome to Hany Bank",
                 "Your account is open. Transfers, cards, loans and statements are ready when you are.",
                 None, True))
    rows.append((8, days_ago(2), "APPLICATION_RECEIVED", "Application received",
                 "We have your application for a savings account and will write to you when it is decided.",
                 facts(accountType="SAVINGS"), False))
    rows.append((9, on(0, 1, 9, 30), "GENERAL", "Welcome to Hany Bank",
                 "Your account is open. Transfers, cards, loans and statements are ready when you are.",
                 None, True))
    rows.append((9, on(MONTHS - 1, 17, 18, 12), "CARD", "Card update",
                 "A card payment of 4,500.00 EGP was declined because it is above your monthly limit.",
                 facts(amount="4,500.00"), True))
    for index, (customer, when, kind, title, message, params, read) in enumerate(rows, start=1):
        seed.add("notifications", id=f"00000000-0000-4000-8000-{index:012d}", customer_id=customer,
                 customer_email=email_of(customer), title=title, message=message, type=kind,
                 reason_code=None, detail_params=params, is_read=read, created_at=when, updated_at=when)


def build_requests(seed):
    seed.add("cheque_book_requests", id=1, reference="CHQ-2026-0001", customer_id=1, account_id=1,
             account_number=account_number("CURRENT", 1), leaves=25, status="SUBMITTED",
             submitted_at=days_ago(3), decided_at=None, decision_reason=None, language="en")
    seed.add("support_tickets", id=1, reference="TKT-2026-0001", customer_id=1,
             subject="Card payment declined while travelling",
             description="My card was refused at a hotel in Dubai although I had enough balance.",
             category="CARD", status="CLOSED", created_at=days_ago(21), updated_at=days_ago(19),
             language="en")
    seed.add("ticket_replies", ticket_id=1, author="CUSTOMER",
             body="It happened twice on the same day, both times above 3,000 EGP.",
             created_at=days_ago(20))
    seed.add("ticket_replies", ticket_id=1, author="SUPPORT",
             body="The card was above its monthly limit for that period. The limit has been raised and the card works normally now.",
             created_at=days_ago(19))
    seed.add("support_tickets", id=2, reference="TKT-2026-0002", customer_id=4,
             subject="Statement for the savings account",
             description="I would like a stamped statement for the last six months for a visa application.",
             category="ACCOUNT", status="OPEN", created_at=days_ago(4), updated_at=days_ago(4),
             language="en")
    seed.add("personal_details_changes", id=1, reference="CHG-2026-0001", customer_id=1,
             status="PENDING", current_email="nour.hassan@hanybank.example",
             current_phone="01001234567", current_address="14 Makram Ebeid Street, Nasr City, Cairo",
             requested_email="nour.hassan@hanybank.example", requested_phone="01001112223",
             requested_address="14 Makram Ebeid Street, Nasr City, Cairo", submitted_at=days_ago(6),
             decided_at=None, decision_reason=None)


def build_scheduled(seed):
    seed.add("scheduled_transfers", id=1, customer_id=1, from_account_id=1, to_account_id=17,
             to_account_number=account_number("SAVINGS", 17), amount=money("5000.00"),
             description="Gift for my mother", execute_on=add_months(TODAY, 1).replace(day=5),
             status="SCHEDULED", failure_reason=None, reference_number=None,
             created_at=days_ago(7), executed_at=None, claimed_at=None)
    seed.add("scheduled_transfers", id=2, customer_id=6, from_account_id=12, to_account_id=13,
             to_account_number=account_number("CURRENT", 13), amount=money("40000.00"),
             description="Office petty cash", execute_on=month_of(MONTHS - 1).replace(day=18),
             status="EXECUTED", failure_reason=None, reference_number="TRF-EXEC-0002",
             created_at=days_ago(45), executed_at=on(MONTHS - 1, 18, 7, 5), claimed_at=None)


TABLES = {
    "userdb": ["users", "device_sessions", "sign_in_attempts", "audit_log"],
    "customer": ["customers", "cheque_book_requests", "support_tickets", "ticket_replies",
                 "personal_details_changes"],
    "bankaccount": ["account_applications", "accounts", "account_audit_events"],
    "transaction": ["beneficiaries", "bill_payments", "standing_orders", "scheduled_transfers",
                    "transfer_limits", "transactions", "ledger_entries", "ledger_postings"],
    "card": ["cards", "card_authorisations", "card_audit_events"],
    "loan": ["loans", "loan_repayments", "loan_audit_events"],
    "notification": ["notifications"],
}

SEQUENCES = {
    "userdb": ["users", "device_sessions", "sign_in_attempts", "audit_log"],
    "customer": ["cheque_book_requests", "support_tickets", "ticket_replies", "personal_details_changes"],
    "bankaccount": ["account_applications", "accounts", "account_audit_events"],
    "transaction": ["beneficiaries", "bill_payments", "standing_orders", "scheduled_transfers",
                    "transactions", "ledger_entries", "ledger_postings"],
    "card": ["cards", "card_authorisations", "card_audit_events"],
    "loan": ["loans", "loan_repayments", "loan_audit_events"],
    "notification": [],
}

RESET = {
    "userdb": "delete from refresh_tokens; delete from device_sessions; delete from sign_in_attempts;"
              " delete from audit_log; delete from users where role <> 'ADMIN';",
    "customer": "truncate cheque_book_requests, support_tickets, ticket_replies, personal_details_changes,"
                " customers restart identity;",
    "bankaccount": "truncate account_audit_events, accounts, account_applications restart identity;",
    "transaction": "truncate ledger_postings, ledger_entries, transactions, beneficiaries, bill_payments,"
                   " standing_orders, scheduled_transfers, transfer_limits, transfer_confirmations"
                   " restart identity;",
    "card": "truncate card_authorisations, card_audit_events, cards restart identity;",
    "loan": "truncate loan_repayments, loan_audit_events, loans restart identity;",
    "notification": "truncate notifications restart identity;",
}


def sql_for(database, seed):
    parts = ["begin;"]
    for table in TABLES[database]:
        parts.append(insert_sql(table, seed.rows(table)))
    if database == "customer":
        parts.append("select setval('customer_id_seq', coalesce((select max(id) from customers), 1));")
    for table in SEQUENCES[database]:
        parts.append(f"select setval(pg_get_serial_sequence('{table}', 'id'),"
                     f" coalesce((select max(id) from {table}), 1));")
    parts.append("commit;")
    return "\n".join(part for part in parts if part)


def psql(database, sql, user, capture=False):
    command = ["docker", "compose", "exec", "-T", "postgres", "psql", "-v", "ON_ERROR_STOP=1",
               "-U", user, "-d", database, "-q"]
    result = subprocess.run(command, input=sql, text=True, capture_output=True)
    if result.returncode != 0:
        sys.stderr.write(result.stderr)
        raise SystemExit(f"psql failed on {database}")
    return result.stdout


def build():
    seed = Seed()
    build_structure(seed)
    build_cards(seed)
    build_loans(seed)
    build_money(seed)
    build_standing_orders(seed)
    build_beneficiaries(seed)
    build_limits(seed)
    build_scheduled(seed)
    build_notifications(seed)
    build_requests(seed)
    seed.finalize()
    for row in seed.rows("accounts"):
        row["balance"] = money(seed.balance.get(row["id"], Decimal("0.00")))
    return seed


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--reset", action="store_true")
    parser.add_argument("--emit")
    arguments = parser.parse_args()
    seed = build()
    statements = {database: sql_for(database, seed) for database in DB_ORDER}
    if arguments.emit:
        os.makedirs(arguments.emit, exist_ok=True)
        for database, sql in statements.items():
            with open(os.path.join(arguments.emit, database + ".sql"), "w", encoding="utf-8") as handle:
                handle.write(sql)
        print("wrote the demo dataset for " + ", ".join(DB_ORDER))
        return
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    os.chdir(root)
    user = os.environ.get("DB_USERNAME", "banking")
    if not arguments.reset:
        existing = psql("customer", "select count(*) from customers;", user).strip().splitlines()
        if existing and existing[-1].strip() not in ("0", ""):
            raise SystemExit("The stack already holds customers. Use scripts/demo-reset.sh to wipe it first.")
    for database in DB_ORDER:
        if arguments.reset:
            psql(database, RESET[database], user)
        psql(database, statements[database], user)
        print(f"seeded {database}")
    print("the demo dataset is in place: " + DEMO_EMAIL)


if __name__ == "__main__":
    main()
