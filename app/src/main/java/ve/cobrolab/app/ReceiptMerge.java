package ve.cobrolab.app;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/** Merge independent OCR transcriptions; any conflicting field remains unknown, even after a third pass. */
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
        String choose(List<BankEngine.Receipt> receipts,Function<BankEngine.Receipt,String> field,boolean bank){
            String found=null;
            for(BankEngine.Receipt r:receipts){
                String v=field.apply(r);
                if(v==null)continue;
                if(bank){String name=BankEngine.bankName(v);if(name!=null)v=name;}
                if(found==null)found=v;
                else if(!found.equalsIgnoreCase(v)){conflict=true;return null;}
            }
            return found;
        }
        long money(List<BankEngine.Receipt> receipts){
            long found=-1;
            for(BankEngine.Receipt r:receipts)if(r.cents>0){
                if(found<=0)found=r.cents;else if(found!=r.cents){conflict=true;return -1;}
            }
            return found;
        }
    }
    static Result combine(BankEngine.Receipt a,BankEngine.Receipt b){return combineAll(Arrays.asList(a,b));}
    static Result combineAll(List<BankEngine.Receipt> readings){
        List<BankEngine.Receipt> receipts=new ArrayList<>();
        for(BankEngine.Receipt r:readings)if(r!=null)receipts.add(r);
        if(receipts.isEmpty())return new Result(null,false);
        if(receipts.size()==1)return new Result(receipts.get(0),false);
        MergeState m=new MergeState();
        BankEngine.Receipt result=new BankEngine.Receipt(m.money(receipts),
            m.choose(receipts,r->r.reference,false),m.choose(receipts,r->r.date,false),
            m.choose(receipts,r->r.time,false),m.choose(receipts,r->r.receiver,true),
            m.choose(receipts,r->r.origin,true),m.choose(receipts,r->r.payerPhone,false));
        return new Result(result,m.conflict);
    }
}
