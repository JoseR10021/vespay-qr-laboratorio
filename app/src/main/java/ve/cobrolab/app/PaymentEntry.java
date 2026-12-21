package ve.cobrolab.app;

import androidx.annotation.NonNull;
import androidx.room.*;

@Entity(tableName="payments",indices={@Index(value={"reference","bank"},unique=true),@Index(value={"textHash"}),@Index(value={"receivedAt"})})
public class PaymentEntry {
    @PrimaryKey(autoGenerate=true) public long id;
    @NonNull public String bank="",textHash="",state="recibido",origin="MANUAL";
    public String reference,date,time,kind,issuer,phone,identitySuffix,review;
    public long cents,receivedAt,transactionAt;
    static PaymentEntry from(PaymentNotice n){
        PaymentEntry e=new PaymentEntry();e.bank=n.bank.name();e.textHash=n.hash;e.origin=n.origin.name();e.receivedAt=n.receivedAt;
        e.kind=n.kind==null?null:n.kind.name();e.issuer=n.issuer;e.identitySuffix=n.identitySuffix;e.review=n.review;
        if(n.payment==null){e.state="sin interpretar";return e;}
        // No real reference in the UNIQUE column: a suspicious text must never occupy
        // the reference of a legitimate later bank alert. The review hash is separate.
        if(n.origin==PaymentNotice.Origin.UNVERIFIED_SMS){
            e.state="por revisar";e.cents=n.payment.cents;e.date=n.payment.date;e.time=n.payment.time;
            e.transactionAt=PaymentNotice.transactionTime(e.date,e.time);return e;
        }
        e.reference=n.payment.reference;e.cents=n.payment.cents;e.date=n.payment.date;e.time=n.payment.time;e.phone=n.payment.payerPhone;
        e.transactionAt=PaymentNotice.transactionTime(e.date,e.time);return e;
    }
    PaymentMatcher.Candidate candidate(){return new PaymentMatcher.Candidate(id,BankEngine.Bank.valueOf(bank),reference,cents,date,time,phone,state,PaymentNotice.Origin.valueOf(origin));}
}
