package ve.cobrolab.app;

/** Merge two OCR readings of the same photograph, without guessing conflicting values. */
final class ReceiptMerge {
    private ReceiptMerge(){}
    static boolean complete(BankEngine.Receipt r){
        return r!=null&&r.basic()&&r.time!=null&&r.receiver!=null&&r.origin!=null&&r.payerPhone!=null;
    }
    static final class Result {
        final BankEngine.Receipt receipt;
        final boolean conflict;
        Result(BankEngine.Receipt receipt,boolean conflict){this.receipt=receipt;this.conflict=conflict;}
    }
    private static final class MergeState {
        boolean conflict=false;
        String choose(String a,String b){
            if(a==null)return b;
            if(b==null)return a;
            if(a.equalsIgnoreCase(b))return a;
            conflict=true;return null;
        }
        long money(long a,long b){
            if(a<=0)return b;
            if(b<=0||a==b)return a;
            conflict=true;return -1;
        }
        String bank(String a,String b){
            String ka=BankEngine.bankName(a),kb=BankEngine.bankName(b);
            if(ka!=null&&ka.equals(kb))return ka;
            return choose(a,b);
        }
    }
    static Result combine(BankEngine.Receipt a,BankEngine.Receipt b){
        if(a==null)return new Result(b,false);
        if(b==null)return new Result(a,false);
        MergeState m=new MergeState();
        BankEngine.Receipt merged=new BankEngine.Receipt(m.money(a.cents,b.cents),m.choose(a.reference,b.reference),
            m.choose(a.date,b.date),m.choose(a.time,b.time),m.bank(a.receiver,b.receiver),m.bank(a.origin,b.origin),m.choose(a.payerPhone,b.payerPhone));
        return new Result(merged,m.conflict);
    }
}
