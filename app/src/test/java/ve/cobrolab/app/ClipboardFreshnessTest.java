package ve.cobrolab.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class ClipboardFreshnessTest {
    @Test public void copiedBeforeNewComparisonIsRejected(){assertFalse(ClipboardFreshness.fresh(100,200,300));}
    @Test public void newCopyIsAccepted(){assertTrue(ClipboardFreshness.fresh(201,200,300));}
    @Test public void missingSameInstantAndFutureTimestampsAreRejected(){
        assertFalse(ClipboardFreshness.fresh(0,200,300));assertFalse(ClipboardFreshness.fresh(200,200,300));
        assertFalse(ClipboardFreshness.fresh(400,200,300));
    }
    @Test public void onlyReferenceIsNotTheSms(){
        assertTrue(ClipboardFreshness.referenceOnly(" 00123456 ","00123456"));
        assertFalse(ClipboardFreshness.referenceOnly("Ref: 00123456","00123456"));
    }
    @Test public void keyboardHistoryRequiresSameReceiptAndSelectedBank(){
        BankEngine.Receipt receipt=new BankEngine.Receipt(1200,"00123456","2026-12-19","11:10","Banco de Venezuela","Banesco",null);
        BankEngine.Payment correct=new BankEngine.Payment(BankEngine.Bank.BDV,1300,"00123456","2026-12-19","11:10");
        assertTrue(ClipboardFreshness.sameReceipt(receipt,correct,BankEngine.Bank.BDV));
        assertFalse(ClipboardFreshness.sameReceipt(receipt,new BankEngine.Payment(BankEngine.Bank.BDV,1200,"00987654","2026-12-19","11:10"),BankEngine.Bank.BDV));
        assertFalse(ClipboardFreshness.sameReceipt(receipt,new BankEngine.Payment(BankEngine.Bank.BDV,1200,"00123456","2026-12-18","11:10"),BankEngine.Bank.BDV));
        assertFalse(ClipboardFreshness.sameReceipt(receipt,correct,BankEngine.Bank.BANESCO));
        assertFalse(ClipboardFreshness.sameReceipt(receipt,null,BankEngine.Bank.BDV));
    }
    @Test public void singleBlockReceiverDoesNotAcceptTypingOrEditing(){
        assertFalse(ClipboardFreshness.wholeBlock(0,1));
        assertFalse(ClipboardFreshness.wholeBlock(0,12));
        assertTrue(ClipboardFreshness.wholeBlock(0,250));
        assertFalse(ClipboardFreshness.wholeBlock(0,801));
        assertFalse(ClipboardFreshness.wholeBlock(250,20));
    }
}
