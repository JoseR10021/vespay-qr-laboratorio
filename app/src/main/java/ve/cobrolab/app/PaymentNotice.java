package ve.cobrolab.app;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.util.Locale;

/** A bounded, already source-filtered financial event. Raw banking messages are not retained. */
final class PaymentNotice {
    enum Origin { BANK_PUSH, SMS_NOTIFICATION, SMS_RECEIVER, UNVERIFIED_SMS, MANUAL }
    static final ZoneId BANK_ZONE=ZoneId.of("America/Caracas");
    final BankEngine.Bank bank; final BankEngine.Payment payment; final Origin origin;
    final IncomingSmsFilter.Kind kind; final long receivedAt; final String hash,issuer,identitySuffix,review;
    private PaymentNotice(BankEngine.Bank bank,BankEngine.Payment payment,Origin origin,IncomingSmsFilter.Kind kind,long at,String hash,String issuer,String identitySuffix,String review){
        this.bank=bank;this.payment=payment;this.origin=origin;this.kind=kind;this.receivedAt=at;this.hash=hash;this.issuer=issuer;this.identitySuffix=identitySuffix;this.review=review;
    }
    static PaymentNotice fromKnownSource(BankEngine.Bank bank,String text,Origin origin,long at){
        if(bank==null||origin==null||(origin==Origin.MANUAL||origin==Origin.UNVERIFIED_SMS)||text==null||text.length()>800||!IncomingSmsFilter.paymentLike(text))return null;
        IncomingSmsFilter.Result parsed=IncomingSmsFilter.inspectFromSource(bank,text);
        if(parsed.status==IncomingSmsFilter.Status.WRONG_BANK||parsed.status==IncomingSmsFilter.Status.NOT_INCOMING)return null;
        BankEngine.Payment payment=parsed.payment;
        String review=payment==null?"Aviso de recepción bancario con formato no interpretado. Consulta el mensaje original en tu banco.":null;
        return new PaymentNotice(bank,payment,origin,IncomingSmsFilter.kind(text),at,hash(bank.name()+"|"+BankEngine.normalized(text)),
            payment==null?null:BankEngine.smsOriginBank(text),payment==null?null:BankEngine.smsIdentitySuffix(text),review);
    }
    /** Unknown or missing SMS sender: require a complete self-identifying bank receipt.
     * Never infer the bank from the user's selection or the notification title.
     * Store only the review marker, amount/time and hashed reference, not the SMS/phone.
     */
    static PaymentNotice fromUnverifiedSms(BankEngine.Bank bank,String text,long at){
        if(bank==null||text==null||text.length()>800)return null;
        IncomingSmsFilter.Result result=IncomingSmsFilter.inspect(bank,text);
        if(result.status!=IncomingSmsFilter.Status.RECOGNIZED||result.payment==null)return null;
        BankEngine.Payment p=result.payment;
        if(p.reference==null||p.reference.length()<6||transactionTime(p.date,p.time)<0)return null;
        return new PaymentNotice(bank,new BankEngine.Payment(bank,p.cents,p.reference,p.date,p.time),
            Origin.UNVERIFIED_SMS,IncomingSmsFilter.kind(text),at,reviewKey(bank,p.reference),null,null,
            "Remitente no verificado · ref. terminada en "+p.reference.substring(p.reference.length()-4));
    }
    static String reviewKey(BankEngine.Bank bank,String reference){return hash("review-v1|"+bank.name()+"|"+reference);}
    static PaymentNotice manual(BankEngine.Payment p,long now){
        return new PaymentNotice(p.bank,p,Origin.MANUAL,null,now,hash("manual|"+p.key()),null,null,null);
    }
    static long transactionTime(String date,String time){
        if(date==null||time==null)return -1;
        try{return LocalDateTime.of(LocalDate.parse(date),LocalTime.parse(time)).atZone(BANK_ZONE).toInstant().toEpochMilli();}catch(RuntimeException invalid){return -1;}
    }
    static String hash(String value){
        try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));StringBuilder out=new StringBuilder();for(byte b:bytes)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable",e);}
    }
    static String usedKey(BankEngine.Bank b,String reference){return hash("used-v1|"+b.name()+"|"+reference);}
}
