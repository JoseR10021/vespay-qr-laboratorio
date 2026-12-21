package ve.cobrolab.app;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static ve.cobrolab.app.ReceiptReadGuard.Decision.*;
import static ve.cobrolab.app.BankEngine.Bank.*;

/** Synthetic receipts only. The same policy handles gallery, camera, WhatsApp and restart. */
public class ReceiptReadGuardTest {
    static class Records implements ReceiptReadGuard.Records {
        final Map<String,Set<String>> rows;
        final Set<String> legacy;
        boolean failWrite;
        Records(){this(new HashMap<>(),new HashSet<>());}
        Records(Map<String,Set<String>> persisted,Set<String> legacy){rows=persisted;this.legacy=legacy;}
        public Set<String> scopes(String hash){return rows.getOrDefault(hash,Collections.emptySet());}
        public boolean hasLegacy(String hash){return legacy.contains(hash);}
        public void insert(String hash,String scope){if(failWrite)throw new IllegalStateException("write failed");rows.computeIfAbsent(hash,ignored->new HashSet<>()).add(scope);}
    }
    static BankEngine.Receipt receipt(String bank,String ref,String date,long amount){return new BankEngine.Receipt(amount,ref,date,"10:20",bank,"Bancaribe",null);}
    static BankEngine.Receipt first(){return receipt(BDT.label,"00123456","2025-01-15",12500);}
    @Test public void newIsRecordedAtOcrBeforeAnySmsOrHistoryReport(){
        Records store=new Records();BankEngine.Receipt r=first();
        assertEquals(NEW_READ,ReceiptReadGuard.inspect(r,store));
        assertTrue(ReceiptSearchGate.canAdvance(false,false,NEW_READ,1,1,r));
        // No comparison or optional report was saved. Import the same receipt again.
        ReceiptReadGuard.Decision second=ReceiptReadGuard.inspect(first(),store);
        assertEquals(DUPLICATE,second);
        assertFalse(ReceiptSearchGate.canAdvance(false,false,second,2,2,r));
        assertFalse(ReceiptSearchGate.canOpen(3,false,false,second,2,2,r));
    }
    @Test public void reopenedStoreRetainsReadsAndDoesNotNeedOptionalReports(){
        Records store=new Records();assertEquals(NEW_READ,ReceiptReadGuard.inspect(first(),store));
        Records reopened=new Records(store.rows,store.legacy);
        assertEquals(DUPLICATE,ReceiptReadGuard.inspect(first(),reopened));
        assertTrue(reopened.legacy.isEmpty());
    }
    @Test public void photoOrShareWithAmountOrOtherTextChangesCannotUnblock(){
        Records store=new Records();assertEquals(NEW_READ,ReceiptReadGuard.inspect(first(),store));
        assertEquals(DUPLICATE,ReceiptReadGuard.inspect(receipt("Banco Bicentenario","00123456","2025-01-15",45000),store));
        assertEquals(DUPLICATE,ReceiptReadGuard.inspect(receipt(BDT.label,"00123456","2025-01-15",0),store));
    }
    @Test public void independentBankOrDateOrReferenceCanBeNew(){
        Records store=new Records();assertEquals(NEW_READ,ReceiptReadGuard.inspect(first(),store));
        assertEquals(NEW_READ,ReceiptReadGuard.inspect(receipt(BDV.label,"00123456","2025-01-15",12500),store));
        assertEquals(NEW_READ,ReceiptReadGuard.inspect(receipt(BDT.label,"00123456","2025-01-16",12500),store));
        assertEquals(NEW_READ,ReceiptReadGuard.inspect(receipt(BDT.label,"00123457","2025-01-15",12500),store));
    }
    @Test public void unreadableBankCannotBypassAnEarlierRead(){
        Records store=new Records();assertEquals(NEW_READ,ReceiptReadGuard.inspect(first(),store));
        assertEquals(DUPLICATE,ReceiptReadGuard.inspect(receipt(null,"00123456","2025-01-15",12500),store));
        Records unknownFirst=new Records();assertEquals(NEW_READ,ReceiptReadGuard.inspect(receipt(null,"00123456","2025-01-15",12500),unknownFirst));
        assertEquals(DUPLICATE,ReceiptReadGuard.inspect(first(),unknownFirst));
    }
    @Test public void legacyComparisonRecordedUnderWrongConfiguredBankStillBlocks(){
        Records store=new Records();store.legacy.add(ReceiptHistoryKey.key(BDV,"2025-01-15","00123456"));
        assertEquals(DUPLICATE,ReceiptReadGuard.inspect(first(),store));
        assertTrue(store.rows.isEmpty());
    }
    @Test public void incompleteFreshScanDoesNotConsumeOperation(){
        Records store=new Records();assertEquals(INCOMPLETE,ReceiptReadGuard.inspect(receipt(BDT.label,"00123456","2025-01-15",0),store));
        assertEquals(INCOMPLETE,ReceiptReadGuard.inspect(receipt(BDT.label,"00123456",null,12500),store));
        assertEquals(INCOMPLETE,ReceiptReadGuard.inspect(receipt(BDT.label,null,"2025-01-15",12500),store));
        assertEquals(INCOMPLETE,ReceiptReadGuard.inspect(receipt(BDT.label,"00123456","2025-02-31",12500),store));
        assertTrue(store.rows.isEmpty());assertEquals(NEW_READ,ReceiptReadGuard.inspect(first(),store));
    }
    @Test public void failedPersistenceCannotAdvance(){
        Records store=new Records();store.failWrite=true;
        ReceiptReadGuard.Decision result=ReceiptReadGuard.inspect(first(),store);
        assertEquals(STORAGE_ERROR,result);assertFalse(ReceiptSearchGate.canAdvance(false,false,result,1,1,first()));
        assertTrue(store.rows.isEmpty());store.failWrite=false;assertEquals(NEW_READ,ReceiptReadGuard.inspect(first(),store));
    }
    @Test public void onlyHashesAreKept(){
        Records store=new Records();assertEquals(NEW_READ,ReceiptReadGuard.inspect(first(),store));
        assertEquals(1,store.rows.size());String id=store.rows.keySet().iterator().next();
        assertTrue(id.matches("[a-f0-9]{64}"));assertTrue(store.rows.get(id).iterator().next().matches("[a-f0-9]{64}"));
    }
}
