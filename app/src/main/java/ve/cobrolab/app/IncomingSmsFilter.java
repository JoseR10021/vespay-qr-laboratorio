package ve.cobrolab.app;

import java.util.regex.Pattern;

/**
 * Content-only classifier for a single message deliberately supplied by the user.
 * No Android permissions, sender-number requirements, storage, network or logging.
 * A candidate is not proof of authenticity, and must still be compared.
 */
final class IncomingSmsFilter {
    private IncomingSmsFilter() {}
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
        +"abono\\s+(?:por|mediante)\\s+pago movil\\s+(?:recibido|acreditado))\\b";
    private static final Pattern RECEPTION=Pattern.compile("\\b(?:recibiste|recibio|ha recibido|has recibido|pago recibido|abono recibido|pago movil recibido|pago movil acreditado|abono por pago movil recibido|abono por pago movil acreditado|abono mediante pago movil recibido|abono mediante pago movil acreditado)\\b");
    private static final Pattern MOBILE_PAYMENT=Pattern.compile("\\b(?:pago\\s*movil(?:bdv)?|tpago|mi\\s*pago)\\b");
    private static final Pattern EXCLUDED=Pattern.compile("\\b(?:otp|pin|contrasena|clave(?:s)?|codigo(?:s)?\\s+(?:de\\s+)?(?:seguridad|verificacion|autenticacion|confirmacion|temporal|acceso)|"
        +"rechazad[oa]|rechazo|fallid[oa]|fallo|revers[oa]|reversad[oa]|anulad[oa]|cancelad[oa]|no\\s+(?:se\\s+)?(?:ha\\s+)?(?:recibid[oa]|recibio|recibiste|recibido|procesad[oa]|acreditad[oa]|acredito|confirmad[oa])|"
        +"pendiente|debitad[oa]|enviaste|enviad[oa]|solicitud\\s+de\\s+pago|solicita\\s+(?:un\\s+)?pago|intento\\s+de\\s+pago|saldo\\s+disponible)\\b");
    static Result inspect(BankEngine.Bank configured,CharSequence raw){
        if(configured==null||raw==null||raw.length()==0||raw.length()>800)return rejected(Status.UNKNOWN_OR_AMBIGUOUS);
        String text=BankEngine.normalized(raw.toString());
        if(EXCLUDED.matcher(text).find()||!RECEPTION.matcher(text).find()||!MOBILE_PAYMENT.matcher(text).find())return rejected(Status.NOT_INCOMING);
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
    private static Result rejected(Status status){return new Result(status,null,null);}
}
