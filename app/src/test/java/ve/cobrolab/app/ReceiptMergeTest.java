package ve.cobrolab.app;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReceiptMergeTest {
    private BankEngine.Receipt receipt(long money,String ref,String date,String time,String bank,String sender,String phone){
        return new BankEngine.Receipt(money,ref,date,time,bank,sender,phone);
    }
    @Test public void fillMissingFieldsFromIndependentReading(){
        BankEngine.Receipt a=receipt(1234,"00123456",null,"11:00",null,"Banesco","04000000000");
        BankEngine.Receipt b=receipt(-1,"00123456","2026-12-01",null,"Mercantil",null,null);
        ReceiptMerge.Result result=ReceiptMerge.combine(a,b);
        assertTrue(ReceiptMerge.complete(result.receipt));
        assertFalse(result.conflict);assertEquals(1234,result.receipt.cents);assertEquals("2026-12-01",result.receipt.date);
        assertEquals("Mercantil",result.receipt.receiver);
    }
    @Test public void conflictsRequireReview(){
        BankEngine.Receipt a=receipt(1234,"00123456","2026-12-01","11:00","Mercantil","Banesco","04000000000");
        BankEngine.Receipt b=receipt(9876,"00987654","2026-12-02","11:01","Bancaribe","BDV","04120000000");
        ReceiptMerge.Result result=ReceiptMerge.combine(a,b);
        assertTrue(result.conflict);assertFalse(result.receipt.basic());assertEquals(-1,result.receipt.cents);
        assertNull(result.receipt.reference);assertNull(result.receipt.date);assertNull(result.receipt.time);
        assertNull(result.receipt.receiver);assertNull(result.receipt.origin);assertNull(result.receipt.payerPhone);
    }
    @Test public void equivalentBankNamesNotConflicts(){
        BankEngine.Receipt a=receipt(1234,"00123456","2026-12-01","11:00","BDT","Banesco","04*****0000");
        BankEngine.Receipt b=receipt(1234,"00123456","2026-12-01","11:00","Banco Digital de los Trabajadores","BANESCO","04*****0000");
        ReceiptMerge.Result result=ReceiptMerge.combine(a,b);
        assertFalse(result.conflict);assertEquals("Banco Digital de los Trabajadores",result.receipt.receiver);
        assertEquals("04*****0000",result.receipt.payerPhone);
    }
    @Test public void noRetryNeededForCompleteReceipt(){
        assertTrue(ReceiptMerge.complete(receipt(1234,"00123456","2026-12-01","11:00","Mercantil","Banesco","04000000000")));
        assertFalse(ReceiptMerge.complete(receipt(1234,"00123456","2026-12-01","11:00","Mercantil","Banesco",null)));
    }
    @Test public void incompleteWithoutSecondPreserved(){
        BankEngine.Receipt a=receipt(1234,"00123456",null,"11:00",null,"Banesco",null);
        ReceiptMerge.Result r=ReceiptMerge.combine(a,null);
        assertFalse(r.conflict);assertEquals(a,r.receipt);
    }
    @Test public void thirdReadingFillsMissingCoreFieldsWithoutGuessing(){
        BankEngine.Receipt a=receipt(1234,null,null,"11:00",null,null,null);
        BankEngine.Receipt b=receipt(-1,"00123456",null,null,"Mercantil",null,null);
        BankEngine.Receipt c=receipt(-1,null,"2026-12-01",null,null,"Banesco","04000000000");
        ReceiptMerge.Result result=ReceiptMerge.combineAll(java.util.Arrays.asList(a,b,c));
        assertTrue(ReceiptMerge.complete(result.receipt));assertFalse(result.conflict);
        assertEquals("00123456",result.receipt.reference);
    }
    @Test public void thirdReadingCannotRestoreAConflictingReferenceOrAmount(){
        BankEngine.Receipt a=receipt(1234,"00123456",null,null,null,null,null);
        BankEngine.Receipt b=receipt(9999,"00999999","2026-12-01",null,null,null,null);
        BankEngine.Receipt c=receipt(1234,"00123456",null,"11:00",null,null,null);
        ReceiptMerge.Result result=ReceiptMerge.combineAll(java.util.Arrays.asList(a,b,c));
        assertTrue(result.conflict);assertEquals(-1,result.receipt.cents);assertNull(result.receipt.reference);
        assertEquals("2026-12-01",result.receipt.date);assertEquals("11:00",result.receipt.time);
    }
    @Test public void allTechnicalFailuresReturnNoReceipt(){
        assertNull(ReceiptMerge.combineAll(java.util.Arrays.asList(null,null,null)).receipt);
    }
}
