package ve.cobrolab.app;

import org.junit.Test;
import static org.junit.Assert.*;
import static ve.cobrolab.app.BankEngine.*;

public class ReceiptHistoryKeyTest {
    private Receipt receipt(String bank,String ref,String date,long amount){
        return new Receipt(amount,ref,date,"08:04",bank,null,null);
    }
    @Test public void sameOperationAcrossImageSourcesAndBankSelection(){
        Receipt first=receipt(Bank.BDT.label,"000000123456","2025-01-15",10000);
        Receipt second=receipt(Bank.BDT.label,"000000123456","2025-01-15",10000);
        String stored=ReceiptHistoryKey.operationKey(Bank.BDV,first);
        assertEquals(stored,ReceiptHistoryKey.operationKey(Bank.BDT,second));
        assertTrue(ReceiptHistoryKey.matches(stored,stored,Bank.BDT,second));
    }
    @Test public void oldHistoryStillBlocksSameConfiguredBank(){
        Receipt r=receipt(Bank.BDT.label,"000000123456","2025-01-15",10000);
        String legacy=ReceiptHistoryKey.key(Bank.BDV,r.date,r.reference);
        assertTrue(ReceiptHistoryKey.matches(legacy,"",Bank.BDV,r));
    }
    @Test public void newReferencesDatesAndActualBanksAreDistinct(){
        Receipt r=receipt(Bank.BDT.label,"000000123456","2025-01-15",10000);
        String stored=ReceiptHistoryKey.operationKey(Bank.BDV,r);
        assertFalse(ReceiptHistoryKey.matches(stored,stored,Bank.BDV,receipt(Bank.BDT.label,"000000123457","2025-01-15",10000)));
        assertFalse(ReceiptHistoryKey.matches(stored,stored,Bank.BDV,receipt(Bank.BDT.label,"000000123456","2025-01-16",10000)));
        assertFalse(ReceiptHistoryKey.matches(stored,stored,Bank.BDV,receipt(Bank.BANESCO.label,"000000123456","2025-01-15",10000)));
    }
    @Test public void amountChangeDoesNotUnlockExistingReference(){
        Receipt first=receipt(Bank.BDV.label,"000000123456","2025-01-15",10000);
        Receipt second=receipt(Bank.BDV.label,"000000123456","2025-01-15",11000);
        assertEquals(ReceiptHistoryKey.operationKey(Bank.BDV,first),ReceiptHistoryKey.operationKey(Bank.BDV,second));
    }
    @Test public void missingDateOrReferenceCannotBeIndexed(){
        assertNull(ReceiptHistoryKey.operationKey(Bank.BDV,receipt(Bank.BDV.label,"000000123456",null,10000)));
        assertNull(ReceiptHistoryKey.operationKey(Bank.BDV,receipt(Bank.BDV.label,null,"2025-01-15",10000)));
    }
}
