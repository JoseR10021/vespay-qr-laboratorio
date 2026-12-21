package ve.cobrolab.app;
import org.junit.Test;
import static org.junit.Assert.*;
import static ve.cobrolab.app.BankEngine.Bank.*;
import static ve.cobrolab.app.IncomingSmsFilter.Status.*;

public class IncomingSmsFilterTest {
    private static final String FIELDS=" por Bs. 155,40 el 19/12/2026 10:15 Referencia: 00123456";
    private static final String BDV_MESSAGE="Recibiste un PagomovilBDV por Bs. 30,00 del 0400-0000000 Ref: 000000000101 en fecha: 18-12-26 hora: 18:16";
    private static final String BAN_MESSAGE="BANESCO REGISTRO: Pago recibido a traves de Pago Movil por Bs. 1750,00 el 18/12/2026 10:46 REF 000000000103.";
    private static final String MER_MESSAGE="Mercantil informa, ha recibido un Tpago por Bs. 1148,00 desde el celular 04000000000. Numero de referencia: 000000000104, el 18/12/2026 a las 07:36 AM";
    @Test public void recognizedByContentWithoutSenderNumber(){
        assertEquals(RECOGNIZED,IncomingSmsFilter.inspect(BDV,BDV_MESSAGE).status);
        assertEquals(RECOGNIZED,IncomingSmsFilter.inspect(BANESCO,BAN_MESSAGE).status);
        assertEquals(RECOGNIZED,IncomingSmsFilter.inspect(MERCANTIL,MER_MESSAGE).status);
        assertEquals(RECOGNIZED,IncomingSmsFilter.inspect(BANCARIBE,"Bancaribe Mi Pago: pago recibido"+FIELDS).status);
    }
    @Test public void synonymsAndAccents(){
        for(String phrase:new String[]{"PAGO MÓVIL RECIBIDO","Abono recibido por Pago Móvil","Has recibido un pago móvil","Pago móvil acreditado","Abono mediante Pago Móvil acreditado"}){
            IncomingSmsFilter.Result result=IncomingSmsFilter.inspect(BDT,"Banco Digital de los Trabajadores: "+phrase+FIELDS);
            assertEquals(phrase,RECOGNIZED,result.status);assertEquals("00123456",result.payment.reference);
        }
    }
    @Test public void rejectSecurityAndOutboundMessages(){
        for(String suffix:new String[]{" OTP 555555"," Código de verificación 123456"," Contraseña temporal 123456"," PIN 1234"," pendiente"," Operación rechazada"," No se ha recibido"," enviado"," reversion anulada"}){
            IncomingSmsFilter.Result result=IncomingSmsFilter.inspect(BDV,BDV_MESSAGE+suffix);
            assertEquals(suffix,NOT_INCOMING,result.status);assertNull(result.payment);
        }
        assertEquals(NOT_INCOMING,IncomingSmsFilter.inspect(BDT,"BDT: Solicitud de pago móvil"+FIELDS).status);
        assertEquals(NOT_INCOMING,IncomingSmsFilter.inspect(BDT,"Te espero a las 10:15, pagamos mañana").status);
    }
    @Test public void rejectKeywordsWithoutCompleteFields(){
        assertEquals(UNKNOWN_OR_AMBIGUOUS,IncomingSmsFilter.inspect(BDT,"BDT: Pago móvil recibido").status);
        assertEquals(UNKNOWN_OR_AMBIGUOUS,IncomingSmsFilter.inspect(BDT,"Pago móvil recibido desde BDT"+FIELDS).status);
        assertEquals(UNKNOWN_OR_AMBIGUOUS,IncomingSmsFilter.inspect(BDT,"BDT: Pago móvil recibido"+FIELDS+" Ref: 00999999").status);
        assertEquals(UNKNOWN_OR_AMBIGUOUS,IncomingSmsFilter.inspect(BDT,"BDT: Pago móvil recibido"+FIELDS+" Monto: 999,00").status);
    }
    @Test public void wrongBankAndAmbiguousContent(){
        IncomingSmsFilter.Result wrong=IncomingSmsFilter.inspect(BDV,BAN_MESSAGE);
        assertEquals(WRONG_BANK,wrong.status);assertEquals(BANESCO,wrong.detectedBank);assertNull(wrong.payment);
        assertEquals(UNKNOWN_OR_AMBIGUOUS,IncomingSmsFilter.inspect(BANESCO,BAN_MESSAGE+" Mercantil informa, ha recibido un Tpago").status);
    }
    @Test public void amountLabelWithoutCurrency(){
        assertEquals(RECOGNIZED,IncomingSmsFilter.inspect(BDT,"BDT: Pago móvil recibido Monto: 155,40 el 19/12/2026 10:15 Referencia: 00123456").status);
    }
}
