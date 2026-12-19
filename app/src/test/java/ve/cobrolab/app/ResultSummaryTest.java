package ve.cobrolab.app;

import org.junit.Test;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import static org.junit.Assert.*;
import static ve.cobrolab.app.BankEngine.*;

public class ResultSummaryTest {
    private static final Payment SMS=new Payment(Bank.BDV,12550,"00123456","2026-12-19","11:39","04000000000");
    private Receipt receipt(String reference,String phone,String time){
        return new Receipt(12550,reference,"2026-12-19",time,"Banco de Venezuela","Mercantil",phone);
    }
    private ResultSummary summary(Receipt r){return ResultSummary.from(compareDetails(r,SMS));}
    @Test public void exactSameSixCriteriaInUserRequestedOrder(){
        ResultSummary s=summary(receipt("00123456","04000000000","11:39"));
        assertEquals(ResultSummary.Tone.FULL,s.tone);assertEquals("¡Cuadró!",s.verdictLabel());
        assertEquals("100 % de similitud",s.heading());
        assertEquals("6 de 6 criterios coinciden plenamente",s.explanation());
        List<String> labels=s.rows.stream().map(row->row.label).collect(Collectors.toList());
        assertEquals(Arrays.asList("Monto (Bs.)","Referencia bancaria","Fecha","Hora","Banco receptor","Teléfono del pagador"),labels);
        List<String> expected=Arrays.asList("125,50","00123456","2026-12-19","11:39","Banco de Venezuela","04000000000");
        for(int i=0;i<s.rows.size();i++){
            ResultSummary.Row r=s.rows.get(i);
            assertEquals("Coincide",r.status);
            assertEquals(expected.get(i),r.receiptValue);
            assertEquals(expected.get(i),r.smsValue);
        }
    }
    @Test public void referenceMismatchDisplaysRedStateAndBothOriginalValues(){
        ResultSummary s=summary(receipt("00987654","04000000000","11:39"));
        assertEquals(ResultSummary.Tone.MISMATCH,s.tone);assertEquals("¡Ojo! No cuadra",s.verdictLabel());assertEquals("83 % de similitud",s.heading());
        ResultSummary.Row reference=s.rows.get(1);
        assertEquals("No coincide",reference.status);
        assertEquals("00987654",reference.receiptValue);assertEquals("00123456",reference.smsValue);
    }
    @Test public void absentAndMaskedFieldsDoNotCountAsComplete(){
        ResultSummary s=summary(receipt("00123456","04*****0000",null));
        assertEquals(ResultSummary.Tone.UNCERTAIN,s.tone);assertEquals("Comparación incompleta",s.verdictLabel());assertEquals("67 % de similitud",s.heading());
        assertEquals("No comparable",s.rows.get(3).status);
        assertEquals("Coincidencia parcial",s.rows.get(5).status);
        assertEquals("No consta",s.rows.get(3).receiptValue);assertEquals("11:39",s.rows.get(3).smsValue);
        assertEquals("04*****0000",s.rows.get(5).receiptValue);assertEquals("04000000000",s.rows.get(5).smsValue);
    }
    @Test public void everyFieldShowsBothIndependentValuesWhenAllDiffer(){
        Receipt r=new Receipt(8750,"00987654","2026-12-18","10:30","Banesco","Mercantil","04120000000");
        ResultSummary s=summary(r);
        assertEquals("0 % de similitud",s.heading());assertEquals(ResultSummary.Tone.MISMATCH,s.tone);assertEquals("¡Ojo! No cuadra",s.verdictLabel());
        List<String> receipt=Arrays.asList("87,50","00987654","2026-12-18","10:30","Banesco","04120000000");
        List<String> sms=Arrays.asList("125,50","00123456","2026-12-19","11:39","Banco de Venezuela","04000000000");
        for(int i=0;i<s.rows.size();i++){
            assertEquals("No coincide",s.rows.get(i).status);
            assertEquals(receipt.get(i),s.rows.get(i).receiptValue);
            assertEquals(sms.get(i),s.rows.get(i).smsValue);
        }
    }
    @Test public void cautionIsShownEvenWithPerfectMatch(){
        assertTrue(ResultSummary.WARNING.contains("no garantiza"));
        assertTrue(ResultSummary.WARNING.contains("Consulta los movimientos"));
    }
}
