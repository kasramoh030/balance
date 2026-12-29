package com.ashkanrafiee.balance;

import android.content.Context;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Matches duplicate deliveries of the same movement across the sender numbers
 *  of one bank, without changing stored fingerprints.
 *
 *  <p>A bank that re-sends every SMS from a second number delivers the same
 *  movement twice; the second copy parses under a different, sender-bound
 *  fingerprint and would otherwise be stored and counted as a second
 *  transaction. Only explicitly dated movements with the same full message
 *  (including references) qualify: an identical dated body — same stated
 *  time, amount, resulting balance and account text — arriving under another
 *  of the bank's sender numbers is the same event, never a second one.
 *  Clockless copies keep the existing short-window family rules elsewhere.
 *  (Originally built for Pasargad's sender transition, hence the name; the
 *  same duplicate-delivery pattern applies to every bank.) */
final class PasargadDeliveries {
    private final Map<Long, List<Transaction>> byDate = new HashMap<>();
    private final Map<String, Transaction> byMessage = new HashMap<>();
    private final Context context;
    private Map<String, String> sourceDigests;
    private final BackupEvidence backup;

    interface BackupEvidence {
        void visit(PasargadDeliveries deliveries) throws Exception;
    }

    PasargadDeliveries(Context context) {
        this(context, null);
    }

    PasargadDeliveries(Context context, BackupEvidence backup) {
        this.context = context;
        this.backup = backup;
    }

    static boolean eligible(Transaction t) {
        return t.bank != null && t.balance != null
            && t.content != null && t.sig != null && t.sig.startsWith("e2:") && t.sig.contains(":d:");
    }

    void remember(String sender, String body) {
        if (body == null || sender == null || BankRules.resolve(sender) == null) return;
        sourceDigests.put(BalanceData.contentHash(sender, body), BalanceData.contentHash("", body));
    }

    // Load only on an actual collision. Retain digests, never message bodies. This handles
    // historical address spellings (case, punctuation, numeric prefixes) without guessing.
    private String digest(String content) throws Exception {
        if (sourceDigests == null) {
            sourceDigests = new HashMap<>();
            SourceStore.forEachSource(context, 256, source -> remember(source.sender, source.rawBody));
            if (backup != null) backup.visit(this);
        }
        return sourceDigests.get(content);
    }

    boolean sameDelivery(Transaction a, Transaction b) throws Exception {
        if (!eligible(a) || !eligible(b) || a.date != b.date || !sameAmounts(a, b)) return false;
        String identity = digest(a.content);
        return identity != null && identity.equals(digest(b.content));
    }

    void index(Transaction t) {
        if (eligible(t)) byDate.computeIfAbsent(t.date, ignored -> new ArrayList<>()).add(t);
    }

    Transaction match(Transaction incoming, String sender, String body,
            Map<Transaction, Transaction> replacements) {
        if (!eligible(incoming)) return null;
        String identity = incoming.bank + "|" + incoming.date + "|"
            + BalanceData.contentHash("", body);
        Transaction previous = byMessage.putIfAbsent(identity, incoming);
        if (previous != null && !sameAmounts(previous, incoming)) return null;
        List<Transaction> candidates = byDate.get(incoming.date);
        if (candidates == null) return previous;
        // A previous scan retained only the sender-bound fingerprint. Check the original
        // alias against the new text rather than inferring a match from amount/time alone.
        for (Transaction old : candidates) {
            if (!sameAmounts(old, incoming)) continue;
            if (old.content.equals(incoming.content)) {
                if (previous != null && replacements != null) replacements.put(old, previous);
                continue;
            }
            boolean matched = false;
            for (String alias : BankRules.aliasesFor(incoming.bank)) {
                if (old.content.equals(BalanceData.contentHash(alias, body))) {
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                try { matched = BalanceData.contentHash("", body).equals(digest(old.content)); }
                catch (Exception unavailable) { sourceDigests = new HashMap<>(); }
            }
            if (!matched) continue;
            if (replacements != null) {
                replacements.put(old, previous == null ? incoming : previous);
                continue;
            }
            byMessage.put(identity, old);
            return old;
        }
        return previous;
    }

    private static boolean sameAmounts(Transaction a, Transaction b) {
        return java.util.Objects.equals(a.bank, b.bank)
            && java.util.Objects.equals(a.account, b.account)
            && a.amount == b.amount && java.util.Objects.equals(a.balance, b.balance);
    }
}
