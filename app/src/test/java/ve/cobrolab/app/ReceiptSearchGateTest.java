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
}
