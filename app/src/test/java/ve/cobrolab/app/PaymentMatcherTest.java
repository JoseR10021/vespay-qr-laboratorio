package ve.cobrolab.app;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static ve.cobrolab.app.BankEngine.Bank.*;
import static ve.cobrolab.app.PaymentMatcher.Status.*;
public class PaymentMatcherTest {
    private static BankEngine.Receipt r(String bank,String ref,long cents,String date,String time){return new BankEngine.Receipt(cents,ref,date,time,bank,null,null);}
    private static PaymentMatcher.Candidate p(String ref,long cents,String date,String time,String state,PaymentNotice.Origin origin){return new PaymentMatcher.Candidate(1,BDV,ref,cents,date,time,null,state,origin);}
    private static BankEngine.Receipt receipt(){return r(BDV.label,"000000123456",123456,"2026-01-15","10:20");}
    private static PaymentMatcher.Result test(BankEngine.Receipt r,PaymentMatcher.Candidate p,boolean used){return PaymentMatcher.match(r,BDV,p==null?Collections.emptyList():Collections.singletonList(p),used,15);}
    @Test public void exactBankReferenceAmountAndWindow(){assertEquals(MATCH,test(receipt(),p("000000123456",123456,"2026-01-15","10:23","recibido",PaymentNotice.Origin.BANK_PUSH),false).status);}
    @Test public void rejectWrongAmountTimeAndBank(){
        assertEquals(AMOUNT_DIFFERENT,test(receipt(),p("000000123456",123455,"2026-01-15","10:23","recibido",PaymentNotice.Origin.SMS_RECEIVER),false).status);
        assertEquals(TIME_DIFFERENT,test(receipt(),p("000000123456",123456,"2026-01-15","11:23","recibido",PaymentNotice.Origin.SMS_RECEIVER),false).status);
        assertEquals(NEEDS_REVIEW,test(r(BANESCO.label,"000000123456",123456,"2026-01-15","10:20"),null,false).status);
        assertEquals(NEEDS_REVIEW,test(r(null,"000000123456",123456,"2026-01-15","10:20"),null,false).status);
        assertEquals(NEEDS_REVIEW,test(r(BDV.label,"000000123456",123456,"2026-01-15",null),null,false).status);
    }
    @Test public void noRepeatOrManualOrConflict(){
        assertEquals(ALREADY_USED,test(receipt(),null,true).status);
        assertEquals(ALREADY_USED,test(receipt(),p("000000123456",123456,"2026-01-15","10:20","conciliado",PaymentNotice.Origin.BANK_PUSH),false).status);
        assertEquals(NOT_FOUND,test(receipt(),p("000000123456",123456,"2026-01-15","10:20","recibido",PaymentNotice.Origin.MANUAL),false).status);
        assertEquals(SOURCE_CONFLICT,test(receipt(),p("000000123456",123456,"2026-01-15","10:20","conflicto",PaymentNotice.Origin.BANK_PUSH),false).status);
    }
    @Test public void suffixIsOnlyReviewAndSixDigitsDoNotMatch(){
        assertEquals(PARTIAL_REVIEW,test(receipt(),p("00123456",123456,"2026-01-15","10:20","recibido",PaymentNotice.Origin.BANK_PUSH),false).status);
        assertEquals(NOT_FOUND,test(receipt(),p("123456",123456,"2026-01-15","10:20","recibido",PaymentNotice.Origin.BANK_PUSH),false).status);
        assertEquals(AMBIGUOUS,PaymentMatcher.match(receipt(),BDV,Arrays.asList(p("00123456",123456,"2026-01-15","10:20","recibido",PaymentNotice.Origin.BANK_PUSH),p("000123456",123456,"2026-01-15","10:20","recibido",PaymentNotice.Origin.BANK_PUSH)),false,15).status);
    }
    @Test public void acceptedWindowDisplaysWithoutFalseMismatch(){
        BankEngine.Payment notice=p("000000123456",123456,"2026-01-15","10:23","recibido",PaymentNotice.Origin.BANK_PUSH).payment();
        BankEngine.Comparison details=PaymentMatcher.acceptedDetails(receipt(),notice);
        assertEquals(BankEngine.Status.PARTIAL,details.checks.get(4).status);
        assertEquals("10:20",details.checks.get(4).receipt);
        assertEquals("10:23",details.checks.get(4).sms);
        assertEquals(ResultSummary.Tone.AUTOMATIC,ResultSummary.fromAutomatic(details).tone);
        assertEquals("Aviso conciliado",ResultSummary.fromAutomatic(details).verdictLabel());
    }
    @Test public void bankTimeWorksAcrossMidnight(){assertEquals(MATCH,test(r(BDV.label,"000000123456",123456,"2026-01-16","00:03"),p("000000123456",123456,"2026-01-15","23:59","recibido",PaymentNotice.Origin.BANK_PUSH),false).status);}
    @Test public void unverifiedOriginNeverConciliatesEvenWithExactFields(){
        assertEquals(UNVERIFIED_SOURCE,test(receipt(),p("000000123456",123456,"2026-01-15","10:20","por revisar",PaymentNotice.Origin.UNVERIFIED_SMS),false).status);
        assertEquals(UNVERIFIED_SOURCE,test(receipt(),p("000000123456",123456,"2026-01-15","10:20","recibido",PaymentNotice.Origin.UNVERIFIED_SMS),false).status);
        BankEngine.Comparison comparison=BankEngine.compareDetails(receipt(),p("000000123456",123456,"2026-01-15","10:20","por revisar",PaymentNotice.Origin.UNVERIFIED_SMS).payment());
        assertEquals(ResultSummary.Tone.REVIEW,ResultSummary.fromReview(comparison).tone);
    }

    @Test public void automaticShowsAllSixIndependentValuesIncludingMissingPhone(){
        PaymentMatcher.Candidate bankNotice=p("000000123456",123456,"2026-01-15","10:23","recibido",PaymentNotice.Origin.BANK_PUSH);
        assertEquals(MATCH,test(receipt(),bankNotice,false).status);
        ResultSummary summary=ResultSummary.fromAutomatic(PaymentMatcher.acceptedDetails(receipt(),bankNotice.payment()));
        assertEquals("Aviso del banco",summary.sourceLabel);
        assertEquals(6,summary.rows.size());
        assertEquals("1234,56",summary.rows.get(0).receiptValue);
        assertEquals("1234,56",summary.rows.get(0).smsValue);
        assertEquals("Dentro de ventana",summary.rows.get(3).status);
        assertEquals("10:20",summary.rows.get(3).receiptValue);
        assertEquals("10:23",summary.rows.get(3).smsValue);
        assertEquals("Coincide",summary.rows.get(4).status);
        assertEquals("No comparable",summary.rows.get(5).status);
        assertEquals("No consta",summary.rows.get(5).smsValue);
        assertEquals("67 % de similitud",summary.heading());
    }
    @Test public void rejectedAmountShowsAllRowsAndNeverSaysConciliated(){
        PaymentMatcher.Result found=test(receipt(),p("000000123456",123455,"2026-01-15","10:20","recibido",PaymentNotice.Origin.BANK_PUSH),false);
        assertEquals(AMOUNT_DIFFERENT,found.status);
        ResultSummary summary=ResultSummary.fromAutomaticReview(PaymentMatcher.reviewDetails(receipt(),found),found.status);
        assertEquals(ResultSummary.Tone.AUTOMATIC_REVIEW,summary.tone);
        assertEquals("Monto diferente · no conciliado",summary.verdictLabel());
        assertEquals("No coincide",summary.rows.get(0).status);
        assertEquals("1234,56",summary.rows.get(0).receiptValue);
        assertEquals("1234,55",summary.rows.get(0).smsValue);
        assertEquals("Coincide",summary.rows.get(1).status);
        assertEquals("Coincide",summary.rows.get(2).status);
        assertEquals("Coincide",summary.rows.get(3).status);
        assertEquals("Coincide",summary.rows.get(4).status);
        assertEquals("No comparable",summary.rows.get(5).status);
    }
    @Test public void rejectedTimeDoesNotPretendToBeWithinWindow(){
        PaymentMatcher.Result found=test(receipt(),p("000000123456",123456,"2026-01-15","11:23","recibido",PaymentNotice.Origin.SMS_NOTIFICATION),false);
        assertEquals(TIME_DIFFERENT,found.status);
        ResultSummary summary=ResultSummary.fromAutomaticReview(PaymentMatcher.reviewDetails(receipt(),found),found.status);
        assertEquals("Fecha/hora fuera de ventana · no conciliado",summary.verdictLabel());
        assertEquals("No coincide",summary.rows.get(3).status);
        assertEquals("11:23",summary.rows.get(3).smsValue);
    }
    @Test public void partialReferenceShowsSuffixAndNoConciliation(){
        PaymentMatcher.Result found=test(receipt(),p("00123456",123456,"2026-01-15","10:20","recibido",PaymentNotice.Origin.BANK_PUSH),false);
        assertEquals(PARTIAL_REVIEW,found.status);
        ResultSummary summary=ResultSummary.fromAutomaticReview(PaymentMatcher.reviewDetails(receipt(),found),found.status);
        assertEquals("Referencia parcial · no conciliado",summary.verdictLabel());
        assertEquals("Coincidencia parcial",summary.rows.get(1).status);
        assertEquals("000000123456",summary.rows.get(1).receiptValue);
        assertEquals("00123456",summary.rows.get(1).smsValue);
    }
    @Test public void phoneMismatchIsReviewNotAutomaticSuccess(){
        BankEngine.Receipt r=new BankEngine.Receipt(123456,"000000123456","2026-01-15","10:20",BDV.label,null,"04000000000");
        PaymentMatcher.Candidate notice=new PaymentMatcher.Candidate(1,BDV,r.reference,r.cents,r.date,r.time,"04100000000","recibido",PaymentNotice.Origin.BANK_PUSH);
        PaymentMatcher.Result found=test(r,notice,false);
        assertEquals(NEEDS_REVIEW,found.status);
        ResultSummary summary=ResultSummary.fromAutomaticReview(PaymentMatcher.reviewDetails(r,found),found.status);
        assertEquals("No coincide",summary.rows.get(5).status);
        assertEquals("Datos por revisar · no conciliado",summary.verdictLabel());
    }
    @Test public void unsafeOrUnavailableCandidateNeverBecomesEvidence(){
        for(PaymentNotice.Origin origin:Arrays.asList(PaymentNotice.Origin.MANUAL,PaymentNotice.Origin.UNVERIFIED_SMS)){
            PaymentMatcher.Result invalid=new PaymentMatcher.Result(AMOUNT_DIFFERENT,p("000000123456",123455,"2026-01-15","10:20","recibido",origin));
            assertNull(PaymentMatcher.reviewDetails(receipt(),invalid));
        }
        for(String state:Arrays.asList("conciliado","conflicto","por revisar")){
            PaymentMatcher.Result invalid=new PaymentMatcher.Result(PARTIAL_REVIEW,p("00123456",123456,"2026-01-15","10:20",state,PaymentNotice.Origin.BANK_PUSH));
            assertNull(PaymentMatcher.reviewDetails(receipt(),invalid));
        }
        for(PaymentMatcher.Status status:Arrays.asList(MATCH,NOT_FOUND,ALREADY_USED,UNVERIFIED_SOURCE,SOURCE_CONFLICT,AMBIGUOUS,ERROR)){
            assertNull(PaymentMatcher.reviewDetails(receipt(),PaymentMatcher.result(status)));
        }
    }
}
