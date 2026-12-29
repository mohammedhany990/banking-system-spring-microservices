package com.bankingsystem.notification.email;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The wording of every email the bank sends, in both languages the bank speaks.
 *
 * <p>One message, one entry: the transfer code, the password reset code, the welcome, and the
 * security notices. The sender says which entry its message is and passes the few facts the entry
 * needs (the code, the amount, the device), so the same message reads the same way every time and
 * in both languages instead of being written out again in each service.
 *
 * <p>The English lines here are the same sentences those services already put in the customer's
 * inbox; the Arabic lines are the same message written for a customer who reads the bank in Arabic.
 */
public enum EmailMessage {

    TRANSFER_CODE(true),
    PASSWORD_RESET(true),
    EMAIL_VERIFICATION(true),
    WELCOME(false),
    PASSWORD_CHANGED(false),
    PASSWORD_RESET_DONE(false),
    TWO_FACTOR_ON(false),
    TWO_FACTOR_OFF(false),
    NEW_DEVICE(false),
    SESSION_ENDED(false),
    OTHER_SESSIONS_ENDED(false),
    /** A message no entry describes: the sender's own words, in the bank's one shell. */
    GENERIC(false);

    public static final String CODE = "code";
    public static final String AMOUNT = "amount";
    public static final String NAME = "name";
    public static final String ACCOUNT_NUMBER = "accountNumber";
    public static final String BALANCE = "balance";
    public static final String DEVICE = "device";
    public static final String LOCATION = "location";
    public static final String COUNT = "count";

    private final boolean carriesCode;

    EmailMessage(boolean carriesCode) {
        this.carriesCode = carriesCode;
    }

    /** Whether this message puts a code in its own box. */
    public boolean carriesCode() {
        return carriesCode;
    }

    /** The entry a sender named, or the catch-all when it named none this bank knows. */
    public static EmailMessage from(String key) {
        if (key == null || key.isBlank()) {
            return GENERIC;
        }
        try {
            return valueOf(key.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException unknown) {
            return GENERIC;
        }
    }

    /**
     * The heading, as plain text: it goes in the html heading and in the subject line, so it
     * carries no markup of its own.
     */
    public String title(EmailLanguage language, Map<String, String> params) {
        boolean ar = language.isArabic();
        switch (this) {
            case TRANSFER_CODE:
                return ar
                        ? "تأكيد تحويل بمبلغ " + EmailText.isolated(EmailText.value(params, AMOUNT))
                        : "Confirm your transfer of " + EmailText.plain(EmailText.value(params, AMOUNT));
            case PASSWORD_RESET:
                return ar ? "إعادة تعيين كلمة المرور" : "Reset your Hany Bank password";
            case EMAIL_VERIFICATION:
                return ar ? "أكّد عنوان بريدك الإلكتروني" : "Confirm your email address";
            case WELCOME:
                return ar ? "أهلاً بك في بنك هاني" : "Welcome to Hany Bank";
            case PASSWORD_CHANGED:
                return ar ? "تم تغيير كلمة المرور" : "Your password was changed";
            case PASSWORD_RESET_DONE:
                return ar ? "تمت إعادة تعيين كلمة المرور" : "Your password was reset";
            case TWO_FACTOR_ON:
                return ar ? "تم تفعيل التحقق بخطوتين" : "Two-factor authentication is on";
            case TWO_FACTOR_OFF:
                return ar ? "تم إيقاف التحقق بخطوتين" : "Two-factor authentication is off";
            case NEW_DEVICE:
                return ar ? "تسجيل دخول من جهاز جديد" : "New device signed in";
            case SESSION_ENDED:
                return ar ? "تم تسجيل الخروج من جهاز" : "A device was signed out";
            case OTHER_SESSIONS_ENDED:
                return ar ? "تم تسجيل الخروج من أجهزة أخرى" : "Other devices were signed out";
            default:
                return ar ? "إشعار من بنك هاني" : "";
        }
    }

    /** The body, one entry per paragraph, already escaped. */
    public List<String> body(EmailLanguage language, Map<String, String> params) {
        List<String> paragraphs = new ArrayList<>();
        boolean ar = language.isArabic();
        switch (this) {
            case TRANSFER_CODE:
                paragraphs.add(ar
                        ? "استخدم هذا الرمز لتأكيد تحويلك بمبلغ " + EmailText.latin(EmailText.value(params, AMOUNT))
                                + ". صلاحية الرمز 10 دقائق، ويُستخدم مرة واحدة فقط."
                        : "Use this code to confirm your transfer of "
                                + EmailText.plain(EmailText.value(params, AMOUNT))
                                + ". It expires in 10 minutes and can be used once.");
                break;
            case PASSWORD_RESET:
                paragraphs.add(ar
                        ? "استخدم هذا الرمز لإعادة تعيين كلمة مرور حسابك في بنك هاني. صلاحية الرمز 10 دقائق، ويُستخدم مرة واحدة فقط."
                        : "Use this code to reset your Hany Bank password. It expires in 10 minutes and can be used once.");
                break;
            case EMAIL_VERIFICATION:
                paragraphs.add(ar
                        ? "استخدم هذا الرمز لتأكيد عنوان بريدك الإلكتروني وفتح حسابك في بنك هاني. صلاحية الرمز 10 دقائق، ويُستخدم مرة واحدة فقط."
                        : "Use this code to confirm your email address and open your Hany Bank account. It expires in 10 minutes and can be used once.");
                paragraphs.add(ar
                        ? "لا يُصدر البنك أي جلسة دخول قبل تأكيد العنوان، ولا يمكن فتح الحساب قبل ذلك."
                        : "The bank issues no sign-in session until the address is confirmed, and the account cannot be used before then.");
                break;
            case WELCOME:
                paragraphs.add(ar
                        ? "مرحبًا " + EmailText.isolatedText(EmailText.value(params, NAME))
                                + "، تم إنشاء حسابك بنجاح. نتمنى لك تجربة موفقة مع خدماتنا."
                        : "Hello " + EmailText.plain(EmailText.value(params, NAME))
                                + ", your account has been successfully created. Enjoy our services!");
                if (EmailText.has(params, ACCOUNT_NUMBER)) {
                    paragraphs.add(ar
                            ? "رقم حسابك البنكي: " + EmailText.latin(EmailText.value(params, ACCOUNT_NUMBER))
                            : "Your bank account number: " + EmailText.plain(EmailText.value(params, ACCOUNT_NUMBER)));
                }
                if (EmailText.has(params, BALANCE)) {
                    paragraphs.add(ar
                            ? "رصيد الحساب: " + EmailText.latin(EmailText.value(params, BALANCE))
                            : "Your balance: " + EmailText.plain(EmailText.value(params, BALANCE)));
                }
                break;
            case PASSWORD_CHANGED:
                paragraphs.add(ar
                        ? "تم تغيير كلمة المرور الخاصة بحسابك في بنك هاني، وتم تسجيل الخروج من كل الأجهزة الأخرى. إذا لم تقم بهذا التغيير، فأعد تعيين كلمة المرور الآن وتواصل مع البنك."
                        : "The password on your Hany Bank account was changed. Every other device was signed out. "
                                + "If this was not you, reset your password now and contact the bank.");
                break;
            case PASSWORD_RESET_DONE:
                paragraphs.add(ar
                        ? "تمت إعادة تعيين كلمة المرور الخاصة بحسابك في بنك هاني باستخدام رمز أُرسل إلى بريدك الإلكتروني، وتم تسجيل الخروج من كل الأجهزة الأخرى. إذا لم تقم بهذا، فتواصل مع البنك فورًا."
                        : "Your Hany Bank password was reset with a code sent to your email. Every other device was signed out. "
                                + "If this was not you, contact the bank immediately.");
                break;
            case TWO_FACTOR_ON:
                paragraphs.add(ar
                        ? "تم تفعيل التحقق بخطوتين لحسابك في بنك هاني. أصبح تسجيل الدخول يتطلب رمزًا من تطبيق المصادقة."
                        : "Two-factor authentication was switched on for your Hany Bank account. "
                                + "Signing in now needs a code from your authenticator app.");
                break;
            case TWO_FACTOR_OFF:
                paragraphs.add(ar
                        ? "تم إيقاف التحقق بخطوتين لحسابك في بنك هاني. أصبح تسجيل الدخول يتطلب كلمة المرور فقط. إذا لم تقم بهذا، فأعد تفعيله وغيّر كلمة المرور."
                        : "Two-factor authentication was switched off for your Hany Bank account. "
                                + "Signing in now needs only your password. If this was not you, switch it back on and change your password.");
                break;
            case NEW_DEVICE:
                paragraphs.add(ar
                        ? "تم تسجيل الدخول إلى حسابك في بنك هاني من "
                                + EmailText.latin(EmailText.value(params, DEVICE))
                                + locationAr(params)
                                + ". إذا لم تكن أنت، فغيّر كلمة المرور الآن؛ فذلك يسجّل الخروج من كل الأجهزة الأخرى."
                        : "Your Hany Bank account was signed in from "
                                + EmailText.plain(EmailText.value(params, DEVICE))
                                + locationEn(params)
                                + ". If this was not you, change your password now: it signs every other device out.");
                break;
            case SESSION_ENDED:
                paragraphs.add(ar
                        ? "تم تسجيل الخروج من " + EmailText.latin(EmailText.value(params, DEVICE))
                                + " على حسابك في بنك هاني. سيحتاج هذا الجهاز إلى تسجيل الدخول مرة أخرى."
                        : "You signed out " + EmailText.plain(EmailText.value(params, DEVICE))
                                + " from your Hany Bank account. That device has to sign in again.");
                break;
            case OTHER_SESSIONS_ENDED:
                String count = EmailText.value(params, COUNT);
                boolean one = "1".equals(count);
                paragraphs.add(ar
                        ? (one
                                ? "تم تسجيل الخروج من جهاز آخر على حسابك في بنك هاني. إذا لم تقم بذلك، فغيّر كلمة المرور الآن."
                                : "تم تسجيل الخروج من " + EmailText.latin(count)
                                        + " من الأجهزة الأخرى على حسابك في بنك هاني. إذا لم تقم بذلك، فغيّر كلمة المرور الآن.")
                        : count + (one ? " other device was" : " other devices were")
                                + " signed out of your Hany Bank account. If you did not do this, change your password now.");
                break;
            default:
                break;
        }
        return paragraphs;
    }

    /** The small print under the message, when this message has any. */
    public String note(EmailLanguage language, Map<String, String> params) {
        boolean ar = language.isArabic();
        switch (this) {
            case TRANSFER_CODE:
                return ar
                        ? "إذا لم تطلب هذا التحويل، فلا تشارك هذا الرمز مع أي شخص وتواصل مع البنك فورًا."
                        : "If you did not ask for this transfer, do not share this code with anyone and contact the bank.";
            case PASSWORD_RESET:
                return ar
                        ? "إذا لم تطلب إعادة تعيين كلمة المرور، فتجاهل هذه الرسالة؛ لن تتغير كلمة المرور."
                        : "If you did not ask to reset your password, ignore this email. Your password will not change.";
            case EMAIL_VERIFICATION:
                return ar
                        ? "إذا لم تنشئ حسابًا في بنك هاني، فتجاهل هذه الرسالة؛ لن يُفعّل أي حساب بهذا العنوان."
                        : "If you did not open a Hany Bank account, ignore this email. No account at this address will be activated.";
            case WELCOME:
                return ar
                        ? "إذا لم تفتح هذا الحساب، فتواصل مع البنك فورًا."
                        : "If you did not open this account, contact the bank.";
            default:
                return "";
        }
    }

    /** What the box around a code is called, so the reader knows what the six digits are for. */
    public String codeLabel(EmailLanguage language) {
        if (this == EMAIL_VERIFICATION) {
            return language.isArabic() ? "رمز تأكيد البريد" : "Your confirmation code";
        }
        return language.isArabic() ? "رمز التحقق" : "Your code";
    }

    private String locationAr(Map<String, String> params) {
        return EmailText.has(params, LOCATION)
                ? " في " + EmailText.isolated(EmailText.value(params, LOCATION))
                : "";
    }

    private String locationEn(Map<String, String> params) {
        return EmailText.has(params, LOCATION)
                ? " (roughly " + EmailText.plain(EmailText.value(params, LOCATION)) + ")"
                : "";
    }
}
