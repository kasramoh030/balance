package com.ashkanrafiee.balance;

import java.util.Locale;

/** Keyword-based categorization of a money movement from its SMS/manual text.
 *
 *  <p>Pure Java (no Android types) so the rules are unit-testable off-device.
 *  Matching runs over a compacted form of the text (Arabic letters folded to
 *  Persian, ZWNJ/spaces/hyphens removed), so "کارت‌به‌کارت", "کارت به کارت" and
 *  "کارت‌هاى" style variants all hit the same keywords. First matching category
 *  in rule order wins; salary is checked before transfer because a salary SMS
 *  usually also says it was transferred/deposited. */
final class MoneyCategories {
    static final String SALARY = "salary";
    static final String FOOD = "food";
    static final String TRANSPORT = "transport";
    static final String BILLS = "bills";
    static final String HEALTH = "health";
    static final String EDUCATION = "education";
    static final String SHOPPING = "shopping";
    static final String ENTERTAINMENT = "entertainment";
    static final String TRANSFER = "transfer";
    static final String OTHER = "other";

    /** Display order used by the categories screen; OTHER is always last. */
    static final String[] ALL = {SALARY, FOOD, TRANSPORT, BILLS, HEALTH,
            EDUCATION, SHOPPING, ENTERTAINMENT, TRANSFER, OTHER};

    private MoneyCategories() {}

    static String classify(String text, long amountRials) {
        if (text == null) return OTHER;
        String t = compact(text);
        if (t.isEmpty()) return OTHER;
        if (containsAny(t, "حقوق", "مستمری", "salary", "payroll", "حقوقی")) return SALARY;
        if (containsAny(t, "قبض", "قبوض", "برق", "گاز", "اینترنت", "همراهاول",
                "ایرانسل", "تلفن", "مخابرات", "عوارض", "بیمه", "شارژ")) return BILLS;
        if (containsAny(t, "بیمارستان", "داروخانه", "درمان", "پزشک", "کلینیک",
                "آزمایشگاه", "دندانپزشک", "دارو")) return HEALTH;
        if (containsAny(t, "دانشگاه", "مدرسه", "شهریه", "آموزش", "کتابفروشی",
                "کتابخانه")) return EDUCATION;
        if (containsAny(t, "اسنپفود", "سوپرمارکت", "هایپرمارکت", "رستوران", "کافه",
                "نانوایی", "فستفود", "موادغذایی", "میوهفروشی", "قصابی")) return FOOD;
        if (containsAny(t, "اسنپ", "تپسی", "تاکسی", "بنزین", "سوخت", "مترو",
                "اتوبوس", "پرواز", "بلیط")) return TRANSPORT;
        if (containsAny(t, "سینما", "تئاتر", "فیلیمو", "نماوا", "اسپاتیفای",
                "کنسرت", "بازی")) return ENTERTAINMENT;
        if (containsAny(t, "خرید", "دیجیکالا", "digikala", "پوشاک", "بازار")) return SHOPPING;
        if (containsAny(t, "انتقال", "کارتبکارت", "حواله", "ساتنا", "پایا",
                "واریز", "برداشت")) return TRANSFER;
        return OTHER;
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String k : keywords) if (text.contains(k)) return true;
        return false;
    }

    /** Folds Arabic letters to Persian, lowercases Latin, drops separators. */
    static String compact(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case 'ي': c = 'ی'; break;
                case 'ك': c = 'ک'; break;
                case 'ة': c = 'ه'; break;
                case 'ؤ': c = 'و'; break;
                case 'إ':
                case 'أ': c = 'ا'; break;
                case '‌': // ZWNJ
                case ' ': case '\t': case '\n': case '-': case '_': case '/':
                    continue;
                default:
                    break;
            }
            out.append(Character.toLowerCase(c));
        }
        return out.toString();
    }
}
