package ve.cobrolab.app;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;
import static ve.cobrolab.app.BankEngine.*;

public class ReceiptLayoutTest {
    private static ReceiptLayout.Line l(String text,int left,int top,int right){
        return new ReceiptLayout.Line(text,left,top,right,top+20);
    }
    // A fictitious two-column receipt. The OCR block order groups the left
    // column independently of the right column; coordinates restore the rows.
    private static List<ReceiptLayout.Line> receipt(String header,String bank){
        return new ArrayList<>(Arrays.asList(
            l("Monto:",20,170,125),
            l("Referencia:",20,210,150),
            l("Celular de origen:",20,250,195),
            l("Celular de destino:",20,290,210),
            l("Banco del beneficiario:",20,330,260),
            l("Identificación del beneficiario:",20,390,310),
            l("Concepto:",20,430,115),
            l("Bs. 12.345,67",380,171,550),
            l("00123456",420,209,550),
            l("04000000000",400,251,550),
            l("04120000000",400,291,550),
            l(bank,340,330,550),
            l("LOS TRABAJADORES",340,353,550),
            l("V-00000000",420,390,550),
            l("ejemplo ficticio",360,430,550),
            l("10:52",10,10,75),
            l("Conversación de prueba",105,40,360),
            l("8 de diciembre, 17:01",105,64,350),
            l(header,170,100,430),
            l("¡Operación exitosa!",110,125,430),
            l("Fecha: 08-12-2026 11:39 AM",20,145,400)
        ));
    }
    private static String raw(List<ReceiptLayout.Line> lines){
        List<String> text=new ArrayList<>();
        for(ReceiptLayout.Line l:lines)text.add(l.text);
        return String.join("\n",text);
    }
    @Test public void twoColumnReferencePhoneAndWrappedBank(){
        List<ReceiptLayout.Line> lines=receipt("BANCARIBE","BANCO DIGITAL DE");
        String raw=raw(lines);
        assertNull(parseReceiptDetails(raw).reference); // Regression: block order loses field association.
        Receipt r=parseReceiptLayout(raw,lines);
        assertNotNull(r);assertTrue(r.basic());
        assertEquals(1234567,r.cents);
        assertEquals("00123456",r.reference);
        assertEquals("2026-12-08",r.date);
        assertEquals("11:39",r.time);
        assertEquals("Bancaribe",r.origin);
        assertEquals("Banco Digital de los Trabajadores",r.receiver);
        assertEquals("04000000000",r.payerPhone);
    }
    @Test public void sameLayoutDifferentOriginDoesNotRequireTemplate(){
        List<ReceiptLayout.Line> lines=receipt("MERCANTIL","BANCO DIGITAL DE");
        Receipt r=parseReceiptLayout(raw(lines),lines);
        assertEquals("Mercantil",r.origin);assertEquals("00123456",r.reference);assertEquals("04000000000",r.payerPhone);
    }
    @Test public void unknownNamedReceiverRemainsInformational(){
        List<ReceiptLayout.Line> lines=receipt("BANCO EJEMPLO DEL NORTE","BANCO EJEMPLO DEL SUR");
        lines.removeIf(l->l.text.equals("LOS TRABAJADORES"));
        Receipt r=parseReceiptLayout(raw(lines),lines);
        assertEquals("BANCO EJEMPLO DEL NORTE",r.origin);
        assertEquals("BANCO EJEMPLO DEL SUR",r.receiver);
        assertNull(bankName(r.receiver));
        assertEquals("00123456",r.reference);
    }
    @Test public void missingReferenceNeverInventedFromPhone(){
        List<ReceiptLayout.Line> lines=receipt("BANESCO","BANCO DIGITAL DE");
        lines.removeIf(l->l.text.equals("00123456"));
        Receipt r=parseReceiptLayout(raw(lines),lines);
        assertNull(r.reference);assertFalse(r.basic());assertEquals("04000000000",r.payerPhone);
    }
    @Test public void missingPayerNeverUsesDestination(){
        List<ReceiptLayout.Line> lines=receipt("BANESCO","BANCO DIGITAL DE");
        lines.removeIf(l->l.text.equals("04000000000"));
        Receipt r=parseReceiptLayout(raw(lines),lines);
        assertNull(r.payerPhone);assertEquals("00123456",r.reference);
    }
    @Test public void ambiguityAndUnsafeTextRetainSafeguards(){
        List<ReceiptLayout.Line> lines=receipt("BANCARIBE","BANCO DIGITAL DE");
        lines.add(l("Referencia: 00999999",20,470,330));
        assertNull(parseReceiptLayout(raw(lines),lines).reference);
        assertNull(parseReceiptLayout(raw(lines)+"\nOperación rechazada",lines));
    }
    @Test public void fallbackWhenCoordinatesUnavailable(){
        String raw="BANESCO\nReferencia: 00123456\nMonto: Bs. 12,34\nFecha: 08/12/2026";
        Receipt r=parseReceiptLayout(raw,Arrays.asList((ReceiptLayout.Line)null));
        assertTrue(r.basic());assertEquals("00123456",r.reference);
    }
    // A tilted screen: at this angle the right-hand value of one row may
    // appear on the next label's Y coordinate in the axis-aligned bounding boxes.
    private static ReceiptLayout.Line tilted(ReceiptLayout.Line line,double slope){
        int lt=(int)Math.round(line.top+slope*line.left);
        int rt=(int)Math.round(line.top+slope*line.right);
        int lb=(int)Math.round(line.bottom+slope*line.left);
        int rb=(int)Math.round(line.bottom+slope*line.right);
        return new ReceiptLayout.Line(line.text,line.left,Math.min(lt,rt),line.right,Math.max(lb,rb),
            new int[]{line.left,lt,line.right,rt,line.right,rb,line.left,lb});
    }
    @Test public void tiltedColumnsRecoverCorrectReferenceAndPhone(){
        for(double slope:new double[]{-.10,.10}){
            List<ReceiptLayout.Line> lines=new ArrayList<>();
            for(ReceiptLayout.Line line:receipt("BANCARIBE","BANCO DIGITAL DE"))lines.add(tilted(line,slope));
            Receipt r=parseReceiptLayout(raw(lines),lines);
            assertNotNull(r);assertTrue(r.basic());
            assertEquals("00123456",r.reference);
            assertEquals("04000000000",r.payerPhone);
            assertEquals("Banco Digital de los Trabajadores",r.receiver);
        }
    }
    @Test public void displacedPhoneCannotBecomeSearchableReference(){
        List<ReceiptLayout.Line> lines=receipt("BANCARIBE","BANCO DIGITAL DE");
        lines.removeIf(l->l.text.equals("00123456")||l.text.equals("Celular de origen:")||l.text.equals("04000000000"));
        lines.add(l("04000000000",400,210,550));
        Receipt r=parseReceiptLayout(raw(lines),lines);
        assertNotNull(r);assertNull(r.reference);assertFalse(r.basic());
        assertFalse(ReceiptSearchGate.canOpen(3,false,false,ReceiptReadGuard.Decision.NEW_READ,1,1,r));
    }
    @Test public void independentSecondReadingCanRecoverReferenceAndPhone(){
        List<ReceiptLayout.Line> bad=receipt("BANCARIBE","BANCO DIGITAL DE");
        bad.removeIf(l->l.text.equals("00123456")||l.text.equals("Celular de origen:")||l.text.equals("04000000000"));
        bad.add(l("04000000000",400,210,550));
        List<ReceiptLayout.Line> good=receipt("BANCARIBE","BANCO DIGITAL DE");
        Receipt first=parseReceiptLayout(raw(bad),bad),second=parseReceiptLayout(raw(good),good);
        ReceiptMerge.Result merged=ReceiptMerge.combine(first,second);
        assertFalse(merged.conflict);
        assertEquals("00123456",merged.receipt.reference);
        assertEquals("04000000000",merged.receipt.payerPhone);
    }
}
