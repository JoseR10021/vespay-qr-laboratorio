package ve.cobrolab.app;
import org.junit.Test;
import static org.junit.Assert.*;
import static ve.cobrolab.app.ReceiptReadGuard.Decision.*;

public class ReceiptSearchGateTest {
    private static final BankEngine.Receipt VALID=new BankEngine.Receipt(12500,"00123456","2025-01-15","10:20",BankEngine.Bank.BDT.label,null,null);
    @Test public void searchAllowedOnlyOnSmsStep(){
        assertFalse(ReceiptSearchGate.canOpen(1,false,false,NEW_READ,5,5,VALID));
        assertFalse(ReceiptSearchGate.canOpen(2,false,false,NEW_READ,5,5,VALID));
        assertTrue(ReceiptSearchGate.canOpen(3,false,false,NEW_READ,5,5,VALID));
    }
    @Test public void everyRouteFailsClosedForDuplicateIncompleteOrDatabaseFailure(){
        for(ReceiptReadGuard.Decision d:new ReceiptReadGuard.Decision[]{DUPLICATE,INCOMPLETE,STORAGE_ERROR}){
            assertFalse(ReceiptSearchGate.canAdvance(false,false,d,5,5,VALID));
            assertFalse(ReceiptSearchGate.canOpen(3,false,false,d,5,5,VALID));
        }
    }
    @Test public void newReceiptMustBeAdmittedByCurrentOcrRequest(){
        assertTrue(ReceiptSearchGate.canAdvance(false,false,NEW_READ,5,5,VALID));
        assertFalse(ReceiptSearchGate.canAdvance(false,false,NEW_READ,4,5,VALID));
        assertFalse(ReceiptSearchGate.canAdvance(false,false,NEW_READ,-1,5,VALID));
        assertFalse(ReceiptSearchGate.canAdvance(true,false,NEW_READ,5,5,VALID));
        assertFalse(ReceiptSearchGate.canAdvance(false,true,NEW_READ,5,5,VALID));
    }
    @Test public void essentialFieldsAreMandatoryRegardlessOfHistoryPreference(){
        assertFalse(ReceiptSearchGate.canAdvance(false,false,NEW_READ,5,5,null));
        assertFalse(ReceiptSearchGate.canAdvance(false,false,NEW_READ,5,5,new BankEngine.Receipt(0,"00123456","2025-01-15",null,null,null,null)));
        assertFalse(ReceiptSearchGate.canAdvance(false,false,NEW_READ,5,5,new BankEngine.Receipt(12500,"00123456",null,null,null,null,null)));
        assertFalse(ReceiptSearchGate.canAdvance(false,false,NEW_READ,5,5,new BankEngine.Receipt(12500,"Ref: 00123456","2025-01-15",null,null,null,null)));
        assertFalse(ReceiptSearchGate.canAdvance(false,false,NEW_READ,5,5,new BankEngine.Receipt(12500,"00123456","2025-02-31",null,null,null,null)));
    }
}
