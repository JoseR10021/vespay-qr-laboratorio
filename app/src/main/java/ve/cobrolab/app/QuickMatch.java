package ve.cobrolab.app;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** In-memory, bounded cache of parsed incoming SMS notifications. No raw text or OTP retention. */
final class QuickMatch {
    static final long TTL_MS=15*60*1000L;
    static final QuickMatch SESSION=new QuickMatch();
    private final List<Entry> entries=new ArrayList<>();
    private static final class Entry {
        final BankEngine.Payment payment;
        final long received;
        Entry(BankEngine.Payment payment,long received){this.payment=payment;this.received=received;}
    }
    static boolean knownSender(BankEngine.Bank bank, String title){
        if(title==null)return false;
        String t=title.trim();
        switch(bank){
            case BDV:return "2662".equals(t);
            case BANESCO:return "823".equals(t);
            case MERCANTIL:return "500".equals(t);
            default:return false;
        }
    }
    private void purge(long now){entries.removeIf(e->now<e.received||now-e.received>=TTL_MS);}
    static boolean sameEvidence(BankEngine.Payment p,BankEngine.Payment q){
        return p.bank==q.bank&&p.cents==q.cents&&Objects.equals(p.reference,q.reference)
            &&Objects.equals(p.date,q.date)&&Objects.equals(p.time,q.time)&&Objects.equals(p.payerPhone,q.payerPhone);
    }
    synchronized void offer(BankEngine.Payment p,long now){
        purge(now);if(p==null)return;
        // Reposted duplicate notifications do not refresh their lifetime.
        for(Entry e:entries)if(sameEvidence(e.payment,p))return;
        if(entries.size()>=30)entries.remove(0);
        entries.add(new Entry(p,now));
    }
    synchronized BankEngine.Payment find(BankEngine.Bank bank,BankEngine.Receipt r,long now){
        purge(now);
        if(r==null||!r.basic()||!bank.label.equals(BankEngine.bankName(r.receiver)))return null;
        BankEngine.Payment match=null;
        for(Entry e:entries){
            BankEngine.Payment p=e.payment;
            // Do not guess if the reference/date are missing, ambiguous or come from another bank.
            if(p.bank==bank&&r.reference.equals(p.reference)&&r.date.equals(p.date)){
                if(match!=null&&!sameEvidence(match,p))return null;
                match=p;
            }
        }
        // A disagreement in amount must be shown rather than silently ignored.
        return match;
    }
    synchronized void expire(long now){purge(now);}
    synchronized void clear(){entries.clear();}
}
