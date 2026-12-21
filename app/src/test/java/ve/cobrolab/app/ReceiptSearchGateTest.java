package ve.cobrolab.app;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReceiptSearchGateTest {
    @Test public void searchAllowedOnlyOnSmsStep(){
        assertFalse(ReceiptSearchGate.canOpen(1,false,false,"00123456"));
        assertFalse(ReceiptSearchGate.canOpen(2,false,false,"00123456"));
        assertTrue(ReceiptSearchGate.canOpen(3,false,false,"00123456"));
    }
    @Test public void busyOcrCannotLaunch(){
        assertFalse(ReceiptSearchGate.canOpen(3,true,false,"00123456"));
    }
    @Test public void blockedReceiptCannotLaunch(){
        assertFalse(ReceiptSearchGate.canOpen(3,false,true,"00123456"));
    }
    @Test public void noReferenceCannotLaunch(){
        assertFalse(ReceiptSearchGate.canOpen(3,false,false,null));
    }
    @Test public void mixedReferenceCannotLaunch(){
        assertFalse(ReceiptSearchGate.canOpen(3,false,false,"Ref: 00123456"));
    }
    @Test public void exactReferencePreservesLeadingZeros(){
        assertEquals("00123456",BankEngine.searchReference("00123456"));
        assertTrue(ReceiptSearchGate.canOpen(3,false,false,"00123456"));
    }
    @Test public void duplicateBlocksEveryAdvanceEvenWithValidFields(){
        assertFalse(ReceiptSearchGate.canAdvance(false,false,true,true,"00123456","2025-01-15"));
        assertFalse(ReceiptSearchGate.canOpen(3,false,false,true,true,"00123456","2025-01-15"));
        assertFalse(ReceiptSearchGate.canAdvance(false,false,true,false,"00123456","2025-01-15"));
    }
    @Test public void historyNeedsDateToCheckForDuplicates(){
        assertFalse(ReceiptSearchGate.canAdvance(false,false,false,true,"00123456",null));
        assertTrue(ReceiptSearchGate.canAdvance(false,false,false,true,"00123456","2025-01-15"));
        assertTrue(ReceiptSearchGate.canAdvance(false,false,false,false,"00123456",null));
    }
    @Test public void newReceiptCanAdvanceWhileBusyOrInvalidCannot(){
        assertTrue(ReceiptSearchGate.canAdvance(false,false,false,true,"00123456","2025-01-15"));
        assertFalse(ReceiptSearchGate.canAdvance(true,false,false,true,"00123456","2025-01-15"));
        assertFalse(ReceiptSearchGate.canAdvance(false,true,false,true,"00123456","2025-01-15"));
        assertFalse(ReceiptSearchGate.canAdvance(false,false,false,true,null,"2025-01-15"));
    }
}
