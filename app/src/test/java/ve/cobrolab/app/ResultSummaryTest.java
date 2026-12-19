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
        assertEquals(ResultSummary.Tone.FULL,s.tone);
        assertEquals("100 % de similitud",s.heading());
        assertEquals("6 de 6 criterios coinciden plenamente",s.explanation());
        List<String> labels=s.rows.stream().map(row->row.label).collect(Collectors.toList());
        assertEquals(Arrays.asList("Monto","Referencia bancaria","Fecha","Hora","Banco receptor","Teléfono del pagador"),labels);
        for(ResultSummary.Row r:s.rows){assertEquals("Coincide",r.status);assertFalse(r.showValues());}
    }
    @Test public void referenceMismatchDisplaysRedStateAndBothOriginalValues(){
        ResultSummary s=summary(receipt("00987654","04000000000","11:39"));
        assertEquals(ResultSummary.Tone.MISMATCH,s.tone);assertEquals("83 % de similitud",s.heading());
        ResultSummary.Row reference=s.rows.get(1);
        assertEquals("No coincide",reference.status);assertTrue(reference.showValues());
        assertEquals("00987654",reference.check.receipt);assertEquals("00123456",reference.check.sms);
    }
    @Test public void absentAndMaskedFieldsDoNotCountAsComplete(){
        ResultSummary s=summary(receipt("00123456","04*****0000",null));
        assertEquals(ResultSummary.Tone.UNCERTAIN,s.tone);assertEquals("67 % de similitud",s.heading());
        assertEquals("No comparable",s.rows.get(3).status);
        assertEquals("Coincidencia parcial",s.rows.get(5).status);assertTrue(s.rows.get(5).showValues());
    }
    @Test public void cautionIsShownEvenWithPerfectMatch(){
        assertTrue(ResultSummary.WARNING.contains("no garantiza"));
        assertTrue(ResultSummary.WARNING.contains("Consulta los movimientos"));
    }
}
