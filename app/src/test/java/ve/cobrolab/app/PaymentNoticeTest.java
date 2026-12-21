package ve.cobrolab.app;
import org.junit.Test;
import static org.junit.Assert.*;
import static ve.cobrolab.app.BankEngine.Bank.*;
public class PaymentNoticeTest {
    // Three deliberately fictitious receipt formats per catalog bank; not claims of live template validation.
    @Test public void threeSyntheticFormatsForEveryBank(){
        int count=0;
        for(BankEngine.Bank bank:BankEngine.Bank.values())for(String phrase:new String[]{"Pago móvil recibido","Transferencia recibida","Depósito recibido"}){
            String raw=bank.label+": "+phrase+" por Bs. 1.234,56 el 15/01/2026 10:20 Referencia: 000000123456";
            PaymentNotice event=PaymentNotice.fromKnownSource(bank,raw,PaymentNotice.Origin.BANK_PUSH,1000);
            assertNotNull(bank.label+phrase,event);assertNotNull(bank.label+phrase,event.payment);
            assertEquals(123456,event.payment.cents);assertEquals("000000123456",event.payment.reference);assertTrue(event.hash.matches("[0-9a-f]{64}"));count++;
        }
        assertEquals(81,count);
    }
    @Test public void genericReferenceLengthAndProfiles(){
        for(BankEngine.Bank b:BankEngine.Bank.values()){
            assertNotNull(BankParserCatalog.forBank(b).version);
            for(String ref:new String[]{"123456","000000000000123456"}){
                PaymentNotice n=PaymentNotice.fromKnownSource(b,b.label+": Transferencia recibida por Bs. 1.234,56 el 15/01/2026 10:20 Referencia: "+ref,PaymentNotice.Origin.BANK_PUSH,1000);
                assertNotNull(n);assertNotNull(n.payment);assertEquals(ref,n.payment.reference);
            }
        }
    }
    @Test public void onlyKnownSourceAndIncomingOperation(){
        String raw="Pago móvil recibido por Bs. 30,00 el 15/01/2026 10:20 Referencia: 000000123456";
        assertNull(PaymentNotice.fromKnownSource(null,raw,PaymentNotice.Origin.BANK_PUSH,1000));
        assertNotNull(PaymentNotice.fromKnownSource(BDV,raw,PaymentNotice.Origin.BANK_PUSH,1000).payment);
        assertNull(PaymentNotice.fromKnownSource(BDV,"Banesco: "+raw,PaymentNotice.Origin.BANK_PUSH,1000));
        assertNull(PaymentNotice.fromKnownSource(BDV,raw+" Código de seguridad 123654",PaymentNotice.Origin.BANK_PUSH,1000));
        assertNull(PaymentNotice.fromKnownSource(BDV,"Te enviaste un Pago móvil "+raw,PaymentNotice.Origin.SMS_RECEIVER,1000));
        assertNull(PaymentNotice.fromKnownSource(BDV,"Clave temporal: 123654",PaymentNotice.Origin.SMS_RECEIVER,1000));
        assertNull(PaymentNotice.fromKnownSource(BDV,raw,PaymentNotice.Origin.MANUAL,1000));
    }
    @Test public void unknownOnlyHasSafeReviewMarker(){PaymentNotice event=PaymentNotice.fromKnownSource(BDV,"Pago móvil recibido, consulta tu cuenta.",PaymentNotice.Origin.BANK_PUSH,1000);assertNotNull(event);assertNull(event.payment);assertNotNull(event.review);assertFalse(event.review.contains("consulta tu cuenta"));}
    @Test public void dedupAcrossChannels(){String raw="BDV: Pago móvil recibido por Bs. 10,00 el 15/01/2026 10:20 Referencia: 000000123456";assertEquals(PaymentNotice.fromKnownSource(BDV,raw,PaymentNotice.Origin.BANK_PUSH,1000).hash,PaymentNotice.fromKnownSource(BDV,raw,PaymentNotice.Origin.SMS_RECEIVER,2000).hash);}
    @Test public void newSenderIsReviewOnlyAndCannotReserveReference(){
        String raw="BDV: Pago móvil recibido por Bs. 10,00 el 15/01/2026 10:20 Referencia: 000000123456";
        PaymentNotice unknown=PaymentNotice.fromUnverifiedSms(BDV,raw,1000);
        assertNotNull(unknown);assertEquals(PaymentNotice.Origin.UNVERIFIED_SMS,unknown.origin);
        PaymentEntry row=PaymentEntry.from(unknown);
        assertEquals("por revisar",row.state);assertNull(row.reference);assertNull(row.phone);
        assertEquals(1000,row.cents);assertEquals(PaymentNotice.reviewKey(BDV,"000000123456"),row.textHash);
        assertFalse(row.review.contains("000000123456"));
        PaymentNotice trusted=PaymentNotice.fromKnownSource(BDV,raw,PaymentNotice.Origin.BANK_PUSH,2000);
        assertNotNull(trusted);assertNotEquals(trusted.hash,unknown.hash);
        assertEquals("000000123456",PaymentEntry.from(trusted).reference);
        assertNull(PaymentNotice.fromKnownSource(BDV,raw,PaymentNotice.Origin.UNVERIFIED_SMS,1000));
    }
    @Test public void unknownSenderRequiresExplicitBankAndCompleteIncomingFormat(){
        String raw="Pago móvil recibido por Bs. 10,00 el 15/01/2026 10:20 Referencia: 000000123456";
        assertNull(PaymentNotice.fromUnverifiedSms(BDV,raw,1000));
        assertNull(PaymentNotice.fromUnverifiedSms(BDV,"Banesco: "+raw,1000));
        assertNull(PaymentNotice.fromUnverifiedSms(BDV,"BDV: "+raw+" Clave temporal 456789",1000));
        assertNull(PaymentNotice.fromUnverifiedSms(BDV,"BDV: Pago móvil recibido",1000));
        assertNull(PaymentNotice.fromUnverifiedSms(BDV,"Nos vemos a las 10:20",1000));
    }
}
