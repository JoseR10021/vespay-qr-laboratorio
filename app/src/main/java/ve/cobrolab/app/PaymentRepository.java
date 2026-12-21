package ve.cobrolab.app;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.room.Room;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Serialized, local I/O. Room transactions make the one-use decision durable before it is shown. */
final class PaymentRepository {
    private static volatile PaymentRepository instance;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final PaymentDatabase db;private final SharedPreferences options;
    private PaymentRepository(Context context){Context app=context.getApplicationContext();db=Room.databaseBuilder(app,PaymentDatabase.class,"cuadraya_payments.db").build();options=app.getSharedPreferences("payment_options",Context.MODE_PRIVATE);}
    static synchronized PaymentRepository get(Context c){if(instance==null)instance=new PaymentRepository(c);return instance;}
    SharedPreferences options(){return options;}
    int retentionDays(){return Math.max(1,Math.min(90,options.getInt("retention",30)));}
    int window(){return Math.max(1,Math.min(120,options.getInt("window",15)));}
    void cleanup(){worker.execute(()->{try{prune();}catch(RuntimeException ignored){}});}
    void pruneNow(){prune();}
    private void prune(){db.payments().cleanup(System.currentTimeMillis()-retentionDays()*86400000L);}
    boolean accept(PaymentNotice notice){
        if(notice==null)return false;
        try{return db.runInTransaction(()->{
            prune();PaymentDao dao=db.payments();PaymentEntry row=PaymentEntry.from(notice);
            if(row.reference!=null){
                // No replay of a consumed full reference, even if details have expired.
                if(dao.used(PaymentNotice.usedKey(notice.bank,row.reference))>0)return false;
                PaymentEntry old=dao.exact(row.bank,row.reference);
                if(old!=null){if(old.cents!=row.cents||!Objects.equals(old.date,row.date)||!Objects.equals(old.time,row.time))dao.conflict(old.id);return false;}
            }
            return dao.insert(row)>0;
        });}catch(RuntimeException error){return false;}
    }
    void ingest(PaymentNotice notice){worker.execute(()->accept(notice));}
    void checkUsed(BankEngine.Bank bank,String reference,Consumer<Boolean> callback){
        worker.execute(()->{Boolean used=null;try{used=db.payments().used(PaymentNotice.usedKey(bank,reference))>0;}catch(RuntimeException ignored){}callback.accept(used);});
    }
    void match(BankEngine.Receipt r,BankEngine.Bank bank,Consumer<PaymentMatcher.Result> callback){worker.execute(()->{
        PaymentMatcher.Result result;
        try{result=db.runInTransaction(()->{
            prune();if(r==null||bank==null||r.reference==null)return PaymentMatcher.result(PaymentMatcher.Status.NEEDS_REVIEW);
            PaymentDao dao=db.payments();String key=PaymentNotice.usedKey(bank,r.reference);
            List<PaymentMatcher.Candidate> candidates=new ArrayList<>();for(PaymentEntry p:dao.candidates(bank.name(),r.reference))candidates.add(p.candidate());
            PaymentMatcher.Result found=PaymentMatcher.match(r,bank,candidates,dao.used(key)>0,window());
            if(found.status==PaymentMatcher.Status.MATCH){
                String used=PaymentNotice.usedKey(bank,found.candidate.reference);
                if(dao.use(new UsedPayment(used))<0)return PaymentMatcher.result(PaymentMatcher.Status.ALREADY_USED);
                if(dao.consume(found.candidate.id)!=1)throw new IllegalStateException("consume transaction");
            }
            return found;
        });}catch(RuntimeException e){result=PaymentMatcher.result(PaymentMatcher.Status.ERROR);}
        callback.accept(result);
    });}
    // Manual content is not a trusted received event and can never be offered for automatic matching.
    void manualCompared(BankEngine.Payment p){if(p==null)return;worker.execute(()->{try{db.runInTransaction(()->{
        prune();PaymentDao dao=db.payments();String key=PaymentNotice.usedKey(p.bank,p.reference);
        if(dao.use(new UsedPayment(key))<0)return;
        PaymentEntry existing=dao.exact(p.bank.name(),p.reference);
        if(existing!=null){dao.consume(existing.id);return;}
        PaymentEntry row=PaymentEntry.from(PaymentNotice.manual(p,System.currentTimeMillis()));row.state="conciliado";dao.insert(row);
    });}catch(RuntimeException ignored){}});}
    void today(Consumer<List<PaymentEntry>> callback){worker.execute(()->{
        List<PaymentEntry> rows;
        try{prune();LocalDate d=LocalDate.now(PaymentNotice.BANK_ZONE);rows=db.payments().today(d.atStartOfDay(PaymentNotice.BANK_ZONE).toInstant().toEpochMilli(),d.plusDays(1).atStartOfDay(PaymentNotice.BANK_ZONE).toInstant().toEpochMilli());}catch(RuntimeException error){rows=null;}callback.accept(rows);
    });}
    void deleteUnknown(Runnable done){worker.execute(()->{try{db.payments().deleteUnknown();}finally{done.run();}});}
    void deleteAll(Runnable done){worker.execute(()->{try{db.payments().deletePayments();}finally{done.run();}});}
}
