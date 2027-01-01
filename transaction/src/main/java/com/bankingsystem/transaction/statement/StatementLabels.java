package com.bankingsystem.transaction.statement;

import java.util.Map;

import com.bankingsystem.transaction.biller.BillerCatalogue;

/**
 * Every word a statement prints, in the language it is printed in. The Arabic follows the words
 * the screen already uses, so a customer who reads the statement in Arabic meets the same terms
 * there and on the page.
 */
final class StatementLabels {

    private static final Map<String, String> TYPES_EN = Map.of(
            "DEPOSIT", "Deposit",
            "DEPOSIT_REVERSAL", "Deposit reversal",
            "WITHDRAWAL", "Withdrawal",
            "TRANSFER", "Transfer",
            "BILL_PAYMENT", "Bill payment",
            "LOAN_DISBURSEMENT", "Loan paid out",
            "LOAN_REPAYMENT", "Loan repayment");

    private static final Map<String, String> TYPES_AR = Map.of(
            "DEPOSIT", "إيداع",
            "DEPOSIT_REVERSAL", "عكس إيداع",
            "WITHDRAWAL", "سحب",
            "TRANSFER", "تحويل",
            "BILL_PAYMENT", "سداد فاتورة",
            "LOAN_DISBURSEMENT", "صرف قرض",
            "LOAN_REPAYMENT", "سداد قرض");

    private static final Map<String, String> SOURCES_EN = Map.of(
            "CASH", "Cash at branch",
            "CHEQUE", "Cheque",
            "INCOMING_TRANSFER", "Incoming transfer");

    private static final Map<String, String> SOURCES_AR = Map.of(
            "CASH", "نقدا بالفرع",
            "CHEQUE", "شيك",
            "INCOMING_TRANSFER", "تحويل وارد");

    private static final Map<String, String> NARRATION_EN = Map.of(
            "bill_payment", "Bill payment to {0}, reference {1}",
            "transfer_to", "Transfer to account {0}",
            "teller_deposit_cash", "Cash deposit of {0} EGP at the branch",
            "teller_deposit_cheque", "Cheque deposit of {0} EGP",
            "teller_deposit_incoming_transfer", "Deposit of {0} EGP by transfer",
            "teller_withdrawal", "Cash withdrawal of {0} EGP at the branch",
            "teller_reversal", "Reversal of {0}",
            "loan_payout", "Loan {0} paid out",
            "loan_installment", "Loan {0} installment {1}");

    private static final Map<String, String> NARRATION_AR = Map.of(
            "bill_payment", "سداد فاتورة {0} برقم {1}",
            "transfer_to", "تحويل إلى الحساب {0}",
            "teller_deposit_cash", "إيداع نقدي بمبلغ {0} ج.م في الفرع",
            "teller_deposit_cheque", "إيداع بشيك بمبلغ {0} ج.م",
            "teller_deposit_incoming_transfer", "إيداع بتحويل بمبلغ {0} ج.م",
            "teller_withdrawal", "سحب نقدي بمبلغ {0} ج.م من الفرع",
            "teller_reversal", "عكس القيد رقم {0}",
            "loan_payout", "صرف قرض رقم {0}",
            "loan_installment", "القسط رقم {1} من قرض رقم {0}");

    private static final Map<String, String> STATUSES_EN = Map.of(
            "PENDING", "Pending",
            "COMPLETED", "Completed",
            "REJECTED", "Rejected",
            "REVERSED", "Reversed");

    private static final Map<String, String> STATUSES_AR = Map.of(
            "PENDING", "قيد التنفيذ",
            "COMPLETED", "مكتملة",
            "REJECTED", "مرفوضة",
            "REVERSED", "مرتجعة");

    final String bankName;
    final String documentTitle;
    final String customer;
    final String account;
    final String period;
    final String allTime;
    final String transactions;
    final String openingBalance;
    final String closingBalance;
    final String generated;
    final String page;
    final String of;
    final String date;
    final String direction;
    final String type;
    final String status;
    final String reference;
    final String amount;
    final String signedAmount;
    final String runningBalance;
    final String incoming;
    final String outgoing;
    final String currency;
    final String empty;
    final String truncated;
    private final Map<String, String> types;
    private final Map<String, String> statuses;

    private StatementLabels(String bankName, String documentTitle, String customer, String account,
            String period, String allTime, String transactions, String openingBalance, String closingBalance,
            String generated, String page, String of, String date, String direction, String type, String status,
            String reference, String amount, String signedAmount, String runningBalance, String incoming,
            String outgoing, String currency, String empty, String truncated,
            Map<String, String> types, Map<String, String> statuses) {
        this.bankName = bankName;
        this.documentTitle = documentTitle;
        this.customer = customer;
        this.account = account;
        this.period = period;
        this.allTime = allTime;
        this.transactions = transactions;
        this.openingBalance = openingBalance;
        this.closingBalance = closingBalance;
        this.generated = generated;
        this.page = page;
        this.of = of;
        this.date = date;
        this.direction = direction;
        this.type = type;
        this.status = status;
        this.reference = reference;
        this.amount = amount;
        this.signedAmount = signedAmount;
        this.runningBalance = runningBalance;
        this.incoming = incoming;
        this.outgoing = outgoing;
        this.currency = currency;
        this.empty = empty;
        this.truncated = truncated;
        this.types = types;
        this.statuses = statuses;
    }

    static StatementLabels of(StatementLanguage language) {
        if (language.isArabic()) {
            return new StatementLabels("بنك هاني", "كشف حساب", "العميل", "الحساب", "الفترة",
                    "كل المعاملات حتى تاريخه", "الحركات", "رصيد بداية الفترة", "رصيد نهاية الفترة",
                    "صدر في", "صفحة", "من", "التاريخ", "الاتجاه", "النوع", "الحالة", "المرجع",
                    "المبلغ", "المبلغ بالإشارة", "الرصيد", "وارد", "صادر", "ج.م",
                    "لا توجد حركات في هذه الفترة.",
                    "هذه الفترة بها {total} حركة ويعرض الجدول أول {shown} منها، ورصيد بداية الفترة "
                            + "ورصيد نهايتها يخصان الفترة كاملة.",
                    TYPES_AR, STATUSES_AR);
        }
        return new StatementLabels("Hany Bank", "Account statement", "Customer", "Account", "Period",
                "All transactions to date", "Transactions", "Opening balance", "Closing balance",
                "Generated", "Page", "of", "Date", "Direction", "Type", "Status", "Reference",
                "Amount", "Signed amount", "Running balance", "In", "Out", "EGP",
                "No transactions in this period.",
                "This period holds {total} transactions and the table lists the first {shown}. "
                        + "The opening and closing balances cover the whole period.",
                TYPES_EN, STATUSES_EN);
    }

    String type(String value) {
        return value == null ? "" : types.getOrDefault(value, value);
    }

    /**
     * The row's own sentence in the language the statement is printed in, when the row carries the
     * code and the values for it; null when it does not, and the stored sentence is printed instead.
     */
    static String narration(StatementLanguage language, String code, String first, String second) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String key = code.trim().toLowerCase(java.util.Locale.ROOT);
        Map<String, String> table = language == StatementLanguage.AR ? NARRATION_AR : NARRATION_EN;
        String sentence = table.get(key);
        if (sentence == null) {
            return null;
        }
        // A bill payment keeps the biller's code, so the statement writes the biller's name in the
        // language it is being read in instead of carrying the name in whichever language it was paid.
        String biller = "bill_payment".equals(key)
                ? BillerCatalogue.name(first, language == StatementLanguage.AR)
                : (first == null ? "" : first);
        return sentence.replace("{0}", biller == null ? "" : biller)
                .replace("{1}", second == null ? "" : second);
    }

    static String source(StatementLanguage language, String value) {
        if (value == null) {
            return "";
        }
        Map<String, String> sources = language.isArabic() ? SOURCES_AR : SOURCES_EN;
        return sources.getOrDefault(value, value);
    }

    String status(String value) {
        return value == null ? "" : statuses.getOrDefault(value, value);
    }

    String direction(String value) {
        if ("IN".equals(value)) {
            return incoming;
        }
        if ("OUT".equals(value)) {
            return outgoing;
        }
        return value == null ? "" : value;
    }
}
