package ve.cobrolab.app;
import org.junit.Test;
import static org.junit.Assert.*;
import static ve.cobrolab.app.BankEngine.*;

public class BankEngineTest {
    private static final String BDV="Recibiste un PagomovilBDV por Bs. 30,00 del 0400-0000000 Ref: 000000000101 en fecha: 18-12-26 hora: 18:16";
    private static final String BAN="BANESCO REGISTRO: Pago recibido a traves de Pago Movil de LABORATORIO por Bs.123.27 18/12/2026 10:19 REF:000000000102. Para mas inf.";
    private static final String BAN2="BANESCO REGISTRO: Pago recibido a traves de Pago Movil por Bs.1750.00 el 18/12/2026; 10:46 REF 000000000103.";
    private static final String MER="Mercantil informa, ha recibido un Tpago por Bs. 1148,00 desde el celular 04000000000. Numero de referencia: 000000000104, el 18/12/2026 a las 07:36 AM";
    private static final String CAR="Bancaribe Mi Pago: pago recibido por Bs. 125,50. Referencia: 000000000105 el 18/12/2026 10:15";
    @Test public void wrongBankNoticeNamesConfiguredAndDetectedBank(){
        assertEquals(Bank.BANESCO,otherIncomingBank(Bank.BDV,BAN));
        assertEquals(Bank.BANESCO,otherIncomingBank(Bank.BDV,BAN2));
        assertEquals(Bank.BDV,otherIncomingBank(Bank.BANESCO,BDV));
        assertEquals(Bank.MERCANTIL,otherIncomingBank(Bank.BDV,MER));
        assertEquals(Bank.BANCARIBE,otherIncomingBank(Bank.BDV,CAR));
        assertNull(parseIncoming(Bank.BDV,BAN));
    }
    @Test public void noWrongBankNoticeForValidUnknownOrUnsafeSms(){
        assertNull(otherIncomingBank(Bank.BANESCO,BAN));
        assertNull(otherIncomingBank(Bank.BDV,BDV));
        assertNull(otherIncomingBank(Bank.BDV,"Texto sin formato bancario"));
        assertNull(otherIncomingBank(Bank.BDV,BAN+" Clave 123456"));
        assertNull(otherIncomingBank(Bank.BDV,BAN+" rechazado"));
        assertNull(otherIncomingBank(Bank.BDV,null));
    }
    @Test public void ambiguousWrongBankNoticeDoesNotGuess(){
        String ambiguous=BAN+" Mercantil informa, ha recibido un Tpago";
        assertNotNull(parseIncoming(Bank.BANESCO,ambiguous));
        assertNotNull(parseIncoming(Bank.MERCANTIL,ambiguous));
        assertNull(otherIncomingBank(Bank.BDV,ambiguous));
    }
    @Test public void bdv(){Payment p=parseIncoming(Bank.BDV,BDV);assertNotNull(p);assertEquals(3000,p.cents);assertEquals("000000000101",p.reference);assertEquals("2026-12-18",p.date);assertEquals("18:16",p.time);}
    @Test public void banescoBoth(){assertEquals(12327,parseIncoming(Bank.BANESCO,BAN).cents);assertEquals(175000,parseIncoming(Bank.BANESCO,BAN2).cents);}
    @Test public void mercantil(){Payment p=parseIncoming(Bank.MERCANTIL,MER);assertEquals(114800,p.cents);assertEquals("07:36",p.time);}
    @Test public void experimentalBancaribe(){assertEquals(12550,parseIncoming(Bank.BANCARIBE,CAR).cents);}
    @Test public void receivingBankAloneDeterminesSmsTemplate(){assertNotNull(parseIncoming(Bank.BDV,BDV));assertNull(parseIncoming(Bank.BANESCO,BDV));assertNull(parseIncoming(Bank.BDV,BAN));assertNotNull(parseIncoming(Bank.BANESCO,BAN));assertNull(parseIncoming(Bank.MERCANTIL,BAN));assertNotNull(parseIncoming(Bank.MERCANTIL,MER));}
    @Test public void invalid(){assertNull(parseIncoming(Bank.BDV,BDV.replace("recibiste","enviaste").replace("Recibiste","Enviaste")));assertNull(parseIncoming(Bank.BDV,BDV+" Clave 123456"));assertNull(parseIncoming(Bank.BDV,BDV.replace("30,00","30,00 rechazado")));assertNull(parseIncoming(Bank.BDV,BDV.replace("18-12-26","31-02-26")));assertNull(parseIncoming(Bank.MERCANTIL,BDV));}
    @Test public void localeAmounts(){assertEquals(125050,cents("1.250,50"));assertEquals(125050,cents("1,250.50"));assertEquals(125050,cents("1250,50"));assertEquals(-1,cents("1,250,50"));assertEquals(-1,cents("0,00"));}
    @Test public void receiptAndMatch(){Payment r=parseReceipt(Bank.BDV,"Pago enviado\nMonto: Bs. 30,00\nReferencia: 000000000101\nFecha: 18/12/2026");assertNotNull(r);assertTrue(matches(r,parseIncoming(Bank.BDV,BDV)));assertFalse(matches(entered(Bank.BDV,"30,00","999999000101","18/12/2026"),parseIncoming(Bank.BDV,BDV)));}
    @Test public void ambiguity(){assertNull(parseReceipt(Bank.BDV,"Bs. 30,00 Bs. 50,00 Ref: 000000000101 Fecha 18/12/2026"));assertNull(parseReceipt(Bank.BDV,"Bs. 30,00 Ref: 000000000101 Ref: 000000000102 Fecha 18/12/2026"));}

    private static String proof(String receiver,String clock,String phone){return "Banesco\nPago realizado\nMonto: Bs. 30,00\nReferencia: 000000000101\nFecha: 18/12/2026\n"+(clock==null?"":"Hora: "+clock+"\n")+(receiver==null?"":"Banco destino: "+receiver+"\n")+(phone==null?"":"Teléfono del pagador: "+phone+"\n");}
    @Test public void actualRolesAndAllSix(){Receipt r=parseReceiptDetails(proof("Banco de Venezuela","6:16 PM","+58 400 000 0000"));assertNotNull(r);assertEquals("Banesco",r.origin);assertEquals("Banco de Venezuela",r.receiver);assertEquals("04000000000",r.payerPhone);Comparison c=compareDetails(r,parseIncoming(Bank.BDV,BDV));assertEquals(6,c.checks.size());assertTrue(c.allMatch());assertFalse(c.different());}
    @Test public void receiverMismatchEvenWhenOtherFieldsMatch(){Comparison c=compareDetails(parseReceiptDetails(proof("Mercantil","18:16","04000000000")),parseIncoming(Bank.BDV,BDV));assertEquals(Status.DIFFERENT,c.checks.get(0).status);assertTrue(c.different());assertTrue(c.basicMatches());}
    @Test public void missingReceiverTimePhoneAreNotComparable(){Receipt r=parseReceiptDetails(proof(null,null,null));assertNull(r.receiver);assertEquals("Banesco",r.origin);Comparison c=compareDetails(r,parseIncoming(Bank.BDV,BDV));assertEquals(Status.NOT_COMPARABLE,c.checks.get(0).status);assertEquals(Status.NOT_COMPARABLE,c.checks.get(4).status);assertEquals(Status.NOT_COMPARABLE,c.checks.get(5).status);assertTrue(c.basicMatches());assertFalse(c.allMatch());}
    @Test public void smsPhonesAndUnknown(){assertEquals("04000000000",parseIncoming(Bank.BDV,BDV).payerPhone);assertEquals("04000000000",parseIncoming(Bank.MERCANTIL,MER).payerPhone);assertNull(parseIncoming(Bank.BANESCO,BAN).payerPhone);}
    @Test public void statusBarNotTransactionTime(){Receipt r=parseReceiptDetails("09:30\n"+proof("BDV","18:16",null));assertEquals("18:16",r.time);Receipt missing=parseReceiptDetails("09:30\n"+proof("BDV",null,null));assertNull(missing.time);}
    @Test public void receiverPhoneNeverPayer(){Receipt r=parseReceiptDetails(proof("BDV","18:16",null)+"Teléfono del beneficiario: 04120000000");assertNull(r.payerPhone);}
    @Test public void actualPhoneAndTimeDifference(){Comparison c=compareDetails(parseReceiptDetails(proof("BDV","18:17","04120000000")),parseIncoming(Bank.BDV,BDV));assertEquals(Status.DIFFERENT,c.checks.get(4).status);assertEquals(Status.DIFFERENT,c.checks.get(5).status);}
    @Test public void splitReceiverAndNoFalseOrigin(){Receipt r=parseReceiptDetails("Banco destino:\nMercantil\nMonto: Bs. 30,00\nReferencia: 000000000101\nFecha: 18/12/2026");assertEquals("Mercantil",r.receiver);assertNull(r.origin);}
    @Test public void rejectedProofBlocked(){assertNull(parseReceiptDetails(proof("BDV","18:16",null)+"Operación rechazada"));}
    @Test public void manualEntryCanonical(){Receipt r=enteredDetails("30,00","000000000101","2026-12-18","6:16 PM","BDV","Banesco","+584000000000");assertTrue(compareDetails(r,parseIncoming(Bank.BDV,BDV)).allMatch());}
    @Test public void ambiguousBankNoMatch(){Receipt r=parseReceiptDetails(proof("Banco de Venezuela / Mercantil","18:16",null));assertNull(r.receiver);}
    @Test public void ambiguousTimeNotCompared(){Receipt r=parseReceiptDetails(proof("BDV","18:16",null)+"Hora: 18:17");assertNull(r.time);}
    @Test public void searchReferencePreservesLeadingZeros(){assertEquals("000000000101",searchReference(" 000000000101 "));assertEquals("123456",searchReference("123456"));}
    @Test public void searchRejectsMissingOrMixedContent(){assertNull(searchReference(null));assertNull(searchReference("12345"));assertNull(searchReference("ref: 000000000101"));assertNull(searchReference("1234567890123456789"));}

    // Synthetic example retaining the label layout, never a customer's actual transaction data.
    @Test public void multilineReceiptDigitalWorkersBank(){
        Receipt r=parseReceiptDetails("Operación Exitosa\nNÚMERO DE REFERENCIA\n000000000101\nFECHA\n18/12/2026 06:16PM\nNÚMERO CELULAR DE ORIGEN\n04**-***0000\nNÚMERO CELULAR DE DESTINO\n0412-0000000\nBANCO EMISOR\nBANESCO BANCO UNIVERSAL S.A.C.A.\nBANCO RECEPTOR\n\nBANCO DIGITAL DE LOS TRABAJADORES\nMONTO DE LA OPERACIÓN\nBs. 30,00");
        assertNotNull(r);assertTrue(r.basic());assertEquals("Banco Digital de los Trabajadores",r.receiver);assertEquals("Banesco",r.origin);assertEquals("04*****0000",r.payerPhone);assertEquals("18:16",r.time);
        assertEquals(Status.DIFFERENT,compareDetails(r,parseIncoming(Bank.BDV,BDV)).checks.get(0).status);
    }
    @Test public void oldBankAliasCanonical(){assertEquals("Banco Digital de los Trabajadores",bankName("Banco Bicentenario"));assertEquals("Banco Digital de los Trabajadores",bankName("BDT"));}
    @Test public void maskedPhonePartialAndMismatch(){Payment sms=parseIncoming(Bank.BDV,BDV);Receipt partial=parseReceiptDetails(proof("BDV","18:16","04**-***0000"));Comparison c=compareDetails(partial,sms);assertEquals(Status.PARTIAL,c.checks.get(5).status);assertFalse(c.allMatch());assertFalse(c.different());Receipt diff=parseReceiptDetails(proof("BDV","18:16","04**-***9999"));assertEquals(Status.DIFFERENT,compareDetails(diff,sms).checks.get(5).status);}
    @Test public void maskedPhoneTooFewDigitsNotComparable(){Receipt r=parseReceiptDetails(proof("BDV","18:16","04**-*****00"));assertEquals(Status.NOT_COMPARABLE,compareDetails(r,parseIncoming(Bank.BDV,BDV)).checks.get(5).status);}
    @Test public void maskedPhoneManualEntry(){Receipt r=enteredDetails("30,00","000000000101","2026-12-18","18:16","BDV","Banesco","04*****0000");assertEquals("04*****0000",r.payerPhone);assertEquals(Status.PARTIAL,compareDetails(r,parseIncoming(Bank.BDV,BDV)).checks.get(5).status);}
    @Test public void unknownNamedReceiverPreservedNotCompared(){Receipt r=parseReceiptDetails(proof("Banco Ejemplo del Centro","18:16",null));assertEquals("BANCO EJEMPLO DEL CENTRO",r.receiver);assertEquals(Status.NOT_COMPARABLE,compareDetails(r,parseIncoming(Bank.BDV,BDV)).checks.get(0).status);}
    @Test public void receiptPhoneShapedReferenceIsUncertain(){
        Receipt r=parseReceiptDetails("Bancaribe\nMonto: Bs. 12,34\nReferencia: 04120000000\nFecha: 08/12/2026");
        assertNotNull(r);assertNull(r.reference);assertFalse(r.basic());
        assertNull(receiptReference("Referencia:\n04120000000"));
        assertNull(receiptReference("Referencia: 584120000000"));
        assertNull(receiptReference("Referencia: 00584120000000"));
    }
    @Test public void correctReferencesRemainExact(){
        assertEquals("00123456",receiptReference("Referencia: 00123456"));
        assertEquals("000000000101",receiptReference("NÚMERO DE REFERENCIA\n000000000101"));
        assertEquals("041234567890",receiptReference("Ref: 041234567890 Fecha: 08/12/2026"));
        assertEquals("00123456",receiptReference("Ref: 00123456."));
        assertNull(receiptReference("Referencia: 00123456 99"));
        assertNull(receiptReference("Referencia: 00123456-99"));
        assertNull(receiptReference("Referencia: 00123456\nRef: 00999999"));
        assertNull(receiptReference("Referencia:\nCelular de origen: 04120000000"));
    }
    @Test public void correctlyLabelledPhoneStaysInItsOwnField(){
        Receipt r=parseReceiptDetails("Bancaribe\nMonto: Bs. 12,34\nReferencia: 00123456\nFecha: 08/12/2026\nCelular de origen: 04120000000");
        assertEquals("00123456",r.reference);assertEquals("04120000000",r.payerPhone);
    }
    @Test public void allCatalogBanksHaveUniqueCodesAndRecognizableNames(){
        java.util.Set<String> codes=new java.util.HashSet<>();
        for(Bank b:Bank.values()){
            assertTrue(b.code.matches("[0-9]{4}"));
            assertTrue(codes.add(b.code));
            assertEquals(b.label,bankName(b.label));
            assertTrue(b.displayName().startsWith(b.code+" · "));
        }
        assertEquals(27,codes.size());
        assertFalse(codes.contains("0001")); // central bank is not a consumer receiving bank
        assertEquals("R4 Banco Microfinanciero",bankName("Mi Banco"));
        assertEquals("Banco Digital de los Trabajadores",bankName("Banco Bicentenario"));
        assertEquals("N58 Banco Digital",bankName("N58"));
        assertEquals("Banco Internacional de Desarrollo",bankName("Banco Internacional de Desarrollo"));
        assertEquals("DelSur",bankName("Del Sur Banco Universal"));
        assertEquals("DelSur",bankName("Banco del Sur"));
        assertNull(bankName("Banco Ejemplo del Sur"));
    }
    // Synthetic fallback format, not a claim about a real bank's SMS.
    @Test public void genericFormatRequiresExplicitReceivingBankAndIncomingPayment(){
        for(Bank bank:Bank.values()){
            if(bank==Bank.BDV||bank==Bank.BANESCO||bank==Bank.MERCANTIL||bank==Bank.BANCARIBE)continue;
            String message=bank.label+": Pago móvil recibido por Bs. 155,40 el 19/12/2026 10:15 Referencia: 00123456 Celular de origen: 04000000000";
            Payment p=parseIncoming(bank,message);
            assertNotNull(bank.label,p);assertEquals(bank,p.bank);assertEquals("00123456",p.reference);
            assertEquals("04000000000",p.payerPhone);
            for(Bank other:Bank.values())if(other!=bank)assertNull(other.label,parseIncoming(other,message));
            assertNull(parseIncoming(bank,message.replace("recibido","enviado")));
            assertNull(parseIncoming(bank,message.replace(bank.label+": ","")));
            assertNull(parseIncoming(bank,message.replace("00123456","04000000000")));
            assertNull(parseIncoming(bank,message+" Clave 123456"));
            assertNull(parseIncoming(bank,message+" pendiente"));
            Receipt r=new Receipt(15540,"00123456","2026-12-19","10:15",bank.label,"Banesco","04000000000");
            assertTrue(compareDetails(r,p).allMatch());
        }
    }
    @Test public void genericDoesNotUsePayerBankOrMerchantSelectionAsIdentity(){
        assertNull(parseIncoming(Bank.BDT,"Pago móvil recibido desde Banco Digital de los Trabajadores por Bs. 155,40 el 19/12/2026 10:15 Referencia: 00123456"));
        assertNull(parseIncoming(Bank.R4,"R4: No recibió un pago móvil por Bs. 155,40 el 19/12/2026 10:15 Referencia: 00123456"));
        assertNull(parseIncoming(Bank.R4,"R4: Pago móvil recibido por Bs. 155,40 el 19/12/2026 10:15 Referencia: 00123456 Ref: 00999999"));
    }
}
