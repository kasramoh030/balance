# Age rating cheat-sheet — Bazaar + Myket (Step 7)

Both stores now integrate the ESRA (سامانه رده‌بندی سنی اسرا) self-declaration questionnaire:
a 10-question form in the ESRA portal — the store panel redirects you there, you answer, and the
system computes the age rating automatically and shows it as a label on the store page.
The ESRA criteria check harmful-content items: violence, fear, online interactions, violation of
Iranian/Islamic values, social anomalies, and inappropriate language.
If the app contains none of these, answering takes seconds. False self-declaration can get the
rating revoked, and stores re-check after publish — so answer exactly as in the tables below
(every "No" here is true for Jeyb).

## A) ESRA self-declaration — harm items → answer: NO to all

| # | Criterion (معیار) | Answer | Why it is true for Jeyb |
|---|---|---|---|
| 1 | خشونت (Violence) | خیر / No | No violent content, images, or gameplay of any kind. |
| 2 | ترس و وحشت (Fear / horror) | خیر / No | Calm finance UI; nothing frightening. |
| 3 | تعاملات آنلاین (Online interactions with other users) | خیر / No | No internet permission at all; no accounts, chat, or any networking. |
| 4 | نقض ارزش‌های ایرانی و اسلامی (Violation of Iranian/Islamic values) | خیر / No | Official bank logos and standard banking terms only. |
| 5 | ناهنجاری‌های اجتماعی (Social anomalies) | خیر / No | Personal money tracking; no social features. |
| 6 | الفاظ نامناسب (Inappropriate language) | خیر / No | UI texts are clean banking/finance wording in fa/en. |
| 7 | محتوای جنسی / برهنگی (Sexual content / nudity) — if asked | خیر / No | None. |
| 8 | مواد مخدر، الکل، دخانیات (Drugs, alcohol, tobacco) — if asked | خیر / No | None. |
| 9 | قمار و شرط‌بندی (Gambling) — if asked | خیر / No | No gambling; the app only displays the user's own bank data. |
| 10 | تبلیغات داخل برنامه (Contains ads) — if asked in panels | خیر / No | Zero ads. |

Expected ESRA outcome: the lowest age band (suitable for all ages). The system assigns the final
rating from the answers — if it returns a higher band for a finance/SMS app, accept it as shown.

## B) Generic store-panel questions (Bazaar / Myket) → answers

| Question | Answer | Note |
|---|---|---|
| خرید درون‌برنامه‌ای / پرداخت درون‌برنامه‌ای (In-app purchases)? | خیر / No | No IAP, no paid features. |
| تراکنش مالی با پول واقعی انجام می‌شود؟ (Real-money transactions in-app)? | خیر / No | No money moves through the app. It only <em>displays</em> balances/transactions parsed from the user's own bank SMS, on-device. |
| تبلیغات نمایش داده می‌شود؟ (Ads)? | خیر / No | No ads, no ad SDKs. |
| تعامل کاربر با کاربر / چت / اشتراک‌گذاری عمومی محتوا (Online interaction / public UGC)? | خیر / No | Users type private records (cash transactions, commitments) that stay on their phone; nothing is published or shared with other users. Monthly-report image sharing is a user-initiated OS share of their own data. |
| مکان‌یابی / اشتراک موقعیت (Location)? | خیر / No | No location permission or usage. |
| اطلاعات شخصی کاربر با دیگران/سرور به اشتراک گذاشته می‌شود؟ (Shares personal data)? | خیر / No | No INTERNET permission; personal/financial data never leaves the device except files the user exports themselves. See the privacy policy URL submitted in the listing. |
| محتوای پزشکی/سلامت (Medical claims)? | خیر / No | None. |
| محتوای سیاسی/مذهبی (Political/religious content)? | خیر / No | None. Official bank logos only. |
| دسترسی به پیامک (SMS access) — if a permission question appears | بله / Yes | Answer truthfully: bank SMS are read <em>locally on-device</em> to extract balances; explained in the privacy policy linked in the listing. |

## Reminders
- Answer truthfully: ESRA warns that a false self-declaration revokes the assigned rating, and
  both stores re-check ratings after publish.
- The final age label is assigned by the store/ESRA system from these answers — do not argue with
  a higher band if the system assigns one to a finance app.
- If the panel does not show the ESRA questionnaire for apps (phase 1 targeted games), tables A+B
  still cover the generic content questions the panels may ask.
