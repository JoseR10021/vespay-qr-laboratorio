package ve.cobrolab.app;

import java.util.regex.Pattern;

/**
 * Content-only classifier for a single message deliberately supplied by the user.
 * No Android permissions, sender-number requirements, storage, network or logging.
 * A candidate is not proof of authenticity, and must still be compared.
 */
final class IncomingSmsFilter {
    private IncomingSmsFilter() {}
    enum Kind { MOBILE, TRANSFER, DEPOSIT }
    enum Status { RECOGNIZED, WRONG_BANK, NOT_INCOMING, UNKNOWN_OR_AMBIGUOUS }
    static final class Result {
        final Status status;
        final BankEngine.Payment payment;
        final BankEngine.Bank detectedBank;
        Result(Status status,BankEngine.Payment payment,BankEngine.Bank detectedBank){
            this.status=status;this.payment=payment;this.detectedBank=detectedBank;
        }
    }
    // Normalized, accent-insensitive phrases. A generic format must also name the
    // receiving bank in its header and have an unambiguous amount/ref/date/time.
    static final String POSITIVE_HEADER="(?:pago\\s+movil\\s+(?:recibido|acreditado)|"
        +"(?:pago|abono)\\s+recibido\\s+(?:a traves de|mediante|por)\\s+pago movil|"
        +"(?:ha recibido|has recibido|recibiste|recibio)\\s+(?:un\\s+)?pago movil|"
        +"abono\\s+(?:por|mediante)\\s+pago movil\\s+(?:recibido|acreditado)|"
        +"(?:transferencia|deposito)\\s+(?:recibid[oa]|acreditad[oa])|"
        +"(?:ha recibido|has recibido|recibiste|recibio)\\s+(?:un[ao]?\\s+)?(?:transferencia|deposito))\\b";
    private static final Pattern RECEPTION=Pattern.compile("\\b(?:recibiste|recibio|ha recibido|has recibido|pago recibido|abono recibido|pago movil recibido|pago movil acreditado|abono por pago movil recibido|abono por pago movil acreditado|abono mediante pago movil recibido|abono mediante pago movil acreditado|transferencia recibida|transferencia acreditada|deposito recibido|deposito acreditado)\\b");
    private static final Pattern MOBILE_PAYMENT=Pattern.compile("\\b(?:pago\\s*movil(?:bdv)?|tpago|mi\\s*pago)\\b");
    private static final Pattern TRANSFER=Pattern.compile("\\btransferencia\\b");
    private static final Pattern DEPOSIT=Pattern.compile("\\bdeposito\\b");
    private static final Pattern EXCLUDED=Pattern.compile("\\b(?:otp|pin|contrasena|clave(?:s)?|codigo(?:s)?\\s+(?:de\\s+)?(?:seguridad|verificacion|autenticacion|confirmacion|temporal|acceso)|"
        +"rechazad[oa]|rechazo|fallid[oa]|fallo|revers[oa]|reversad[oa]|anulad[oa]|cancelad[oa]|no\\s+(?:se\\s+)?(?:ha[s]?\\s+)?(?:recibid[oa]|recibio|recibiste|recibido|procesad[oa]|acreditad[oa]|acredito|confirmad[oa])|"
        +"pendiente|debitad[oa]|enviaste|enviad[oa]|solicitud\\s+de\\s+pago|solicita\\s+(?:un\\s+)?pago|intento\\s+de\\s+pago|saldo\\s+disponible)\\b");
    static Result inspect(BankEngine.Bank configured,CharSequence raw){
        if(configured==null||raw==null||raw.length()==0||raw.length()>800)return rejected(Status.UNKNOWN_OR_AMBIGUOUS);
        String text=BankEngine.normalized(raw.toString());
        if(!paymentLike(text))return rejected(Status.NOT_INCOMING);
        BankEngine.Payment candidate=null;
        for(BankEngine.Bank bank:BankEngine.Bank.values()){
            BankEngine.Payment found=BankEngine.parseIncoming(bank,raw.toString());
            if(found==null)continue;
            if(candidate!=null)return rejected(Status.UNKNOWN_OR_AMBIGUOUS);
            candidate=found;
        }
        if(candidate==null)return rejected(Status.UNKNOWN_OR_AMBIGUOUS);
        if(candidate.bank!=configured)return new Result(Status.WRONG_BANK,null,candidate.bank);
        return new Result(Status.RECOGNIZED,candidate,candidate.bank);
    }
    static Kind kind(CharSequence raw){
        String t=BankEngine.normalized(raw==null?null:raw.toString());
        boolean mobile=MOBILE_PAYMENT.matcher(t).find(),transfer=TRANSFER.matcher(t).find(),deposit=DEPOSIT.matcher(t).find();
        if((mobile?1:0)+(transfer?1:0)+(deposit?1:0)!=1)return null;
        return mobile?Kind.MOBILE:transfer?Kind.TRANSFER:Kind.DEPOSIT;
    }
    static boolean paymentLike(String raw){
        String t=BankEngine.normalized(raw);
        return !t.isEmpty()&&t.length()<=800&&!EXCLUDED.matcher(t).find()&&RECEPTION.matcher(t).find()&&kind(t)!=null;
    }
    /** A verified external source can supply its bank identity only for an unambiguous received-payment phrase. */
    static Result inspectFromSource(BankEngine.Bank bank,String raw){
        Result original=inspect(bank,raw);
        if(original.status!=Status.UNKNOWN_OR_AMBIGUOUS||!paymentLike(raw))return original;
        String t=BankEngine.normalized(raw);
        if(!Pattern.compile("^"+POSITIVE_HEADER).matcher(t).find())return original;
        return inspect(bank,bank.label+": "+raw);
    }
    private static Result rejected(Status status){return new Result(status,null,null);}
}
