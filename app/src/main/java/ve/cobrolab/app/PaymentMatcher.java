package ve.cobrolab.app;

import java.util.*;

/** Exact amount/reference + verified bank + bounded local bank time. Partial references never auto-consume. */
final class PaymentMatcher {
    enum Status { MATCH, NOT_FOUND, ALREADY_USED, AMOUNT_DIFFERENT, TIME_DIFFERENT, PARTIAL_REVIEW, AMBIGUOUS, SOURCE_CONFLICT, UNVERIFIED_SOURCE, NEEDS_REVIEW, ERROR }
    static final class Candidate {
        final long id,cents;final BankEngine.Bank bank;final String reference,date,time,phone,state;final PaymentNotice.Origin origin;
        Candidate(long id,BankEngine.Bank bank,String ref,long cents,String date,String time,String phone,String state,PaymentNotice.Origin origin){
            this.id=id;this.bank=bank;this.reference=ref;this.cents=cents;this.date=date;this.time=time;this.phone=phone;this.state=state;this.origin=origin;
        }
        BankEngine.Payment payment(){return new BankEngine.Payment(bank,cents,reference,date,time,phone);}
    }
    static final class Result {
        final Status status; final Candidate candidate;
        Result(Status status,Candidate candidate){this.status=status;this.candidate=candidate;}
    }
    private PaymentMatcher(){}
    static Result result(Status s){return new Result(s,null);}
    static Result match(BankEngine.Receipt r,BankEngine.Bank configured,List<Candidate> rows,boolean exactUsed,int windowMinutes){
        if(r==null||!r.basic()||configured==null||!configured.label.equals(BankEngine.bankName(r.receiver))||PaymentNotice.transactionTime(r.date,r.time)<0)return result(Status.NEEDS_REVIEW);
        if(exactUsed)return result(Status.ALREADY_USED);
        long window=Math.max(1,Math.min(windowMinutes,120))*60000L, receiptAt=PaymentNotice.transactionTime(r.date,r.time);
        List<Candidate> exact=new ArrayList<>(),partial=new ArrayList<>();
        for(Candidate p:rows){
            if(p.bank!=configured||p.reference==null)continue;
            if(p.reference.equals(r.reference))exact.add(p);
            else if(Math.min(p.reference.length(),r.reference.length())>=8&&(p.reference.endsWith(r.reference)||r.reference.endsWith(p.reference))&&p.cents==r.cents&&within(receiptAt,p,window))partial.add(p);
        }
        if(exact.size()>1)return result(Status.AMBIGUOUS);
        if(exact.isEmpty())return partial.isEmpty()?result(Status.NOT_FOUND):partial.size()==1?new Result(Status.PARTIAL_REVIEW,partial.get(0)):result(Status.AMBIGUOUS);
        Candidate p=exact.get(0);
        if("conciliado".equals(p.state))return new Result(Status.ALREADY_USED,p);
        if("conflicto".equals(p.state))return new Result(Status.SOURCE_CONFLICT,p);
        if(p.origin==PaymentNotice.Origin.UNVERIFIED_SMS||"por revisar".equals(p.state))return result(Status.UNVERIFIED_SOURCE);
        if(!"recibido".equals(p.state)||p.origin==PaymentNotice.Origin.MANUAL)return result(Status.NOT_FOUND);
        if(p.cents!=r.cents)return new Result(Status.AMOUNT_DIFFERENT,p);
        if(!within(receiptAt,p,window))return new Result(Status.TIME_DIFFERENT,p);
        if(BankEngine.phoneCheck(r.payerPhone,p.phone).status==BankEngine.Status.DIFFERENT)return new Result(Status.NEEDS_REVIEW,p);
        return new Result(Status.MATCH,p);
    }
    /** Display exact-source values; accepted clock/date differences are not fraud alerts. */
    static BankEngine.Comparison acceptedDetails(BankEngine.Receipt r,BankEngine.Payment p){
        BankEngine.Comparison original=BankEngine.compareDetails(r,p);
        List<BankEngine.Check> checks=new ArrayList<>(original.checks);
        for(int i=3;i<=4;i++){
            BankEngine.Check c=checks.get(i);
            if(c.status==BankEngine.Status.DIFFERENT)checks.set(i,new BankEngine.Check(c.label,c.receipt,c.sms,BankEngine.Status.PARTIAL));
        }
        return new BankEngine.Comparison(checks);
    }
    /** A rejected but single trusted received candidate may be displayed, never consumed.
     *  Never reveal a manual, previously used, unverified or conflicting candidate as bank evidence. */
    static BankEngine.Comparison reviewDetails(BankEngine.Receipt r,Result result){
        if(r==null||result==null||result.candidate==null)return null;
        switch(result.status){
            case AMOUNT_DIFFERENT:case TIME_DIFFERENT:case PARTIAL_REVIEW:case NEEDS_REVIEW:break;
            default:return null;
        }
        Candidate p=result.candidate;
        if(!"recibido".equals(p.state)||p.origin==null||p.origin==PaymentNotice.Origin.MANUAL||p.origin==PaymentNotice.Origin.UNVERIFIED_SMS||p.bank==null||!p.bank.label.equals(BankEngine.bankName(r.receiver))||p.reference==null)return null;
        BankEngine.Comparison original=BankEngine.compareDetails(r,p.payment());
        if(result.status!=Status.PARTIAL_REVIEW)return original;
        List<BankEngine.Check> checks=new ArrayList<>(original.checks);
        BankEngine.Check ref=checks.get(2);
        // Suffix matches are explicitly partial, not exact or a rejection of every other field.
        if(ref.status==BankEngine.Status.DIFFERENT&&r.reference!=null&&Math.min(r.reference.length(),p.reference.length())>=8
                &&(r.reference.endsWith(p.reference)||p.reference.endsWith(r.reference)))
            checks.set(2,new BankEngine.Check(ref.label,ref.receipt,ref.sms,BankEngine.Status.PARTIAL));
        return new BankEngine.Comparison(checks);
    }
    private static boolean within(long at,Candidate p,long window){long t=PaymentNotice.transactionTime(p.date,p.time);return t>=0&&Math.abs(t-at)<=window;}
}
