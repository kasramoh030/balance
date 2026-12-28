package com.ashkanrafiee.balance;

import java.util.ArrayList;
import java.util.List;

/** Annuity (equal-installment) loan math. Pure Java, JVM-testable.
 *  Amounts are rials; the monthly payment is rounded to the nearest rial. */
final class InstallmentCalculator {

    static final class Row {
        final int index;
        final long payment;
        final long interest;
        final long principalPart;
        final long balanceAfter;
        Row(int index, long payment, long interest, long principalPart, long balanceAfter) {
            this.index = index; this.payment = payment; this.interest = interest;
            this.principalPart = principalPart; this.balanceAfter = balanceAfter;
        }
    }

    private InstallmentCalculator() {}

    static double monthlyRate(double annualPercent) {
        return annualPercent / 1200.0;
    }

    static long monthlyPayment(long principalRials, double annualPercent, int months) {
        if (principalRials <= 0 || months <= 0 || annualPercent < 0
                || Double.isNaN(annualPercent) || Double.isInfinite(annualPercent)) return 0;
        double r = monthlyRate(annualPercent);
        if (r == 0) return Math.round((double) principalRials / months);
        double exact = principalRials * r / (1.0 - Math.pow(1.0 + r, -months));
        return Math.round(exact);
    }

    static long totalPayments(long principalRials, double annualPercent, int months) {
        return monthlyPayment(principalRials, annualPercent, months) * (long) months;
    }

    static long totalInterest(long principalRials, double annualPercent, int months) {
        long pay = monthlyPayment(principalRials, annualPercent, months);
        return pay == 0 ? 0 : pay * (long) months - principalRials;
    }

    /** Full amortization schedule; the last row settles the exact remaining balance. */
    static List<Row> schedule(long principalRials, double annualPercent, int months) {
        List<Row> out = new ArrayList<>();
        long pay = monthlyPayment(principalRials, annualPercent, months);
        if (pay == 0) return out;
        double r = monthlyRate(annualPercent);
        long balance = principalRials;
        for (int i = 1; i <= months; i++) {
            long interest = Math.round(balance * r);
            long principalPart;
            long payment;
            if (i == months) {
                principalPart = balance;
                payment = balance + interest;
            } else {
                principalPart = pay - interest;
                payment = pay;
            }
            balance -= principalPart;
            if (balance < 0) balance = 0;
            out.add(new Row(i, payment, interest, principalPart, balance));
        }
        return out;
    }
}
