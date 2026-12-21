package ve.cobrolab.app;

import org.junit.Test;
import static org.junit.Assert.*;
import static ve.cobrolab.app.BankEngine.*;

public class QuickMatchTest {
    private final long now=1000000L;
    private Receipt receipt(String bank){return new Receipt(12300,"000000000123","2026-12-19","08:00",bank,null,null);}
    private Payment payment(long amount){return new Payment(Bank.BDV,amount,"000000000123","2026-12-19","08:00");}
    @Test public void exactBankDateReference(){QuickMatch q=new QuickMatch();Payment p=payment(12300);q.offer(p,now);assertSame(p,q.find(Bank.BDV,receipt(Bank.BDV.label),now));}
    @Test public void unknownOrWrongBankCannotAutoMatch(){QuickMatch q=new QuickMatch();q.offer(payment(12300),now);assertNull(q.find(Bank.BDV,receipt(null),now));assertNull(q.find(Bank.BDV,receipt(Bank.MERCANTIL.label),now));assertNull(q.find(Bank.BANESCO,receipt(Bank.BANESCO.label),now));}
    @Test public void ambiguityRequiresManualReview(){QuickMatch q=new QuickMatch();q.offer(payment(12300),now);q.offer(payment(12500),now);assertNull(q.find(Bank.BDV,receipt(Bank.BDV.label),now));}
    @Test public void mismatchIsNotSilentlyHidden(){QuickMatch q=new QuickMatch();Payment p=payment(12400);q.offer(p,now);assertSame(p,q.find(Bank.BDV,receipt(Bank.BDV.label),now));assertTrue(compareDetails(receipt(Bank.BDV.label),p).different());}
    @Test public void expiryAndClear(){QuickMatch q=new QuickMatch();q.offer(payment(12300),now);assertNull(q.find(Bank.BDV,receipt(Bank.BDV.label),now+QuickMatch.TTL_MS));q.offer(payment(12300),now+QuickMatch.TTL_MS);q.clear();assertNull(q.find(Bank.BDV,receipt(Bank.BDV.label),now+QuickMatch.TTL_MS));}
    @Test public void repeatedNotificationDoesNotRenewLifetime(){QuickMatch q=new QuickMatch();q.offer(payment(12300),now);q.offer(payment(12300),now+1000);assertNull(q.find(Bank.BDV,receipt(Bank.BDV.label),now+QuickMatch.TTL_MS));}
    @Test public void onlyKnownSenders(){assertTrue(QuickMatch.knownSender(Bank.BDV,"2662"));assertTrue(QuickMatch.knownSender(Bank.BANESCO,"823"));assertTrue(QuickMatch.knownSender(Bank.MERCANTIL,"500"));assertFalse(QuickMatch.knownSender(Bank.BDV,"+582662"));assertFalse(QuickMatch.knownSender(Bank.BANCARIBE,"500"));}
}
