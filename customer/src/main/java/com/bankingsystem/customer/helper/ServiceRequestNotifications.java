package com.bankingsystem.customer.helper;

/**
 * The words a customer reads when the bank answers a service request. The request carries the
 * language it was filed in, so the answer comes back in that language with the bank's own reason
 * inside it rather than a sentence the reader has to translate for themselves.
 */
public final class ServiceRequestNotifications {

    private ServiceRequestNotifications() {
    }

    public record Text(String title, String message) {
    }

    public static Text chequeBookApproved(String reference, String accountNumber, String language) {
        if (RequestLanguage.isArabic(language)) {
            return new Text("تمت الموافقة على دفتر الشيكات",
                    "تمت الموافقة على طلبك " + reference + " لدفتر شيكات على الحساب " + accountNumber
                            + ". سيصلك الدفتر على العنوان المسجل لدينا.");
        }
        return new Text("Cheque book approved",
                "Your cheque book request " + reference + " for account " + accountNumber
                        + " was approved. The book will be posted to the address we hold for you.");
    }

    public static Text chequeBookRejected(String reference, String reason, String language) {
        boolean noReasonGiven = reason == null || reason.isBlank() || DecisionReason.REJECTED_BY_BANK.equals(reason);
        if (RequestLanguage.isArabic(language)) {
            return new Text("تم رفض طلب دفتر الشيكات", noReasonGiven
                    ? "تم رفض طلبك " + reference + " من البنك."
                    : "تم رفض طلبك " + reference + ". السبب: " + reason);
        }
        return new Text("Cheque book request rejected", noReasonGiven
                ? "Your cheque book request " + reference + " was rejected by the bank."
                : "Your cheque book request " + reference + " was rejected. Reason: " + reason);
    }

    public static Text ticketAnswered(String reference, String subject, String body, String language) {
        if (RequestLanguage.isArabic(language)) {
            return new Text("رد البنك على تذكرتك",
                    "التذكرة " + reference + " (" + subject + "):" + System.lineSeparator() + body);
        }
        return new Text("The bank replied to your ticket",
                "Ticket " + reference + " (" + subject + "):" + System.lineSeparator() + body);
    }

    public static Text ticketResolved(String reference, String subject, String language) {
        if (RequestLanguage.isArabic(language)) {
            return new Text("تم حل تذكرتك",
                    "التذكرة " + reference + " (" + subject + ") تم حلها من البنك. لو المشكلة لسه موجودة رد على التذكرة وهترجع للبنك تاني.");
        }
        return new Text("Your ticket was resolved",
                "Ticket " + reference + " (" + subject
                        + ") was resolved by the bank. If it is not settled, reply on the ticket and it goes back to the bank.");
    }

    public static Text ticketClosed(String reference, String subject, String language) {
        if (RequestLanguage.isArabic(language)) {
            return new Text("تم إغلاق تذكرتك",
                    "التذكرة " + reference + " (" + subject + ") تم إغلاقها من البنك. لو محتاج ترجعها تاني اعمل تذكرة جديدة واذكر الرقم " + reference + ".");
        }
        return new Text("Your ticket was closed",
                "Ticket " + reference + " (" + subject
                        + ") was closed by the bank. Open a new ticket and quote " + reference + " if you need to raise it again.");
    }
}
