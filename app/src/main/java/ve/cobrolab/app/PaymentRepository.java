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
    private final PaymentDatabase db;private final SharedPreferences options;private final Context appContext;
    private PaymentRepository(Context context){Context app=context.getApplicationContext();appContext=app;db=Room.databaseBuilder(app,PaymentDatabase.class,"cuadraya_payments.db").build();options=app.getSharedPreferences("payment_options",Context.MODE_PRIVATE);worker.execute(this::migrateLegacySms);}
    static synchronized PaymentRepository get(Context c){if(instance==null)instance=new PaymentRepository(c);return instance;}
    SharedPreferences options(){return options;}
    int retentionDays(){return Math.max(1,Math.min(90,options.getInt("retention",30)));}
    int window(){return Math.max(1,Math.min(120,options.getInt("window",15)));}
    void cleanup(){worker.execute(()->{try{prune();}catch(RuntimeException ignored){}});}
    void pruneNow(){prune();}
    private void prune(){db.payments().cleanup(System.currentTimeMillis()-retentionDays()*86400000L);}
    private void migrateLegacySms(){
        // 0.30 allowed manually supplied numbers. Do not silently trust those older pending rows.
        if(options.getBoolean("catalog_sender_migration_v2",false))return;
        try{
            db.runInTransaction(()->{
                PaymentDao dao=db.payments();
                for(PaymentEntry p:dao.pendingLegacySms()){
                    String ref=p.reference;
                    dao.downgradeLegacySms(p.id,PaymentNotice.reviewKey(BankEngine.Bank.valueOf(p.bank),ref),
                        "Aviso anterior: origen pendiente de revisión · ref. terminada en "+ref.substring(Math.max(0,ref.length()-4)));
                }
            });
            options.edit().putBoolean("catalog_sender_migration_v2",true).apply();
        }catch(RuntimeException ignored){/* no deletion of used references */}
    }
    boolean accept(PaymentNotice notice){
        if(notice==null)return false;
        if(!options.getBoolean("catalog_sender_migration_v2",false)){migrateLegacySms();if(!options.getBoolean("catalog_sender_migration_v2",false))return false;}
        try{return db.runInTransaction(()->{
            prune();PaymentDao dao=db.payments();PaymentEntry row=PaymentEntry.from(notice);
            if(notice.origin==PaymentNotice.Origin.UNVERIFIED_SMS){
                String ref=notice.payment.reference;
                if(dao.used(PaymentNotice.usedKey(notice.bank,ref))>0||dao.exact(row.bank,ref)!=null||dao.reviewExists(row.textHash)>0)return false;
                return dao.insert(row)>0;
            }
            if(dao.recentHash(row.textHash,row.receivedAt-300000L,row.receivedAt+300000L)>0)return false;
            if(row.reference!=null){
                // No replay of a consumed full reference, even if details have expired.
                if(dao.used(PaymentNotice.usedKey(notice.bank,row.reference))>0)return false;
                PaymentEntry old=dao.exact(row.bank,row.reference);
                if(old!=null){if(old.cents!=row.cents||!Objects.equals(old.date,row.date)||!Objects.equals(old.time,row.time))dao.conflict(old.id);return false;}
            }
            boolean inserted=dao.insert(row)>0;
            if(inserted&&row.reference!=null)dao.clearReview(PaymentNotice.reviewKey(notice.bank,row.reference));
            return inserted;
        });}catch(RuntimeException error){return false;}
    }
    void ingest(PaymentNotice notice){worker.execute(()->accept(notice));}
    void checkUsed(BankEngine.Bank bank,String reference,Consumer<Boolean> callback){
        worker.execute(()->{Boolean used=null;try{used=db.payments().used(PaymentNotice.usedKey(bank,reference))>0;}catch(RuntimeException ignored){}callback.accept(used);});
    }
    void match(BankEngine.Receipt r,BankEngine.Bank bank,Consumer<PaymentMatcher.Result> callback){worker.execute(()->{
        PaymentMatcher.Result result;
        if(!options.getBoolean("catalog_sender_migration_v2",false)){migrateLegacySms();if(!options.getBoolean("catalog_sender_migration_v2",false)){callback.accept(PaymentMatcher.result(PaymentMatcher.Status.ERROR));return;}}
        try{result=db.runInTransaction(()->{
            prune();if(r==null||bank==null||r.reference==null)return PaymentMatcher.result(PaymentMatcher.Status.NEEDS_REVIEW);
            PaymentDao dao=db.payments();String key=PaymentNotice.usedKey(bank,r.reference);
            List<PaymentMatcher.Candidate> candidates=new ArrayList<>();for(PaymentEntry p:dao.candidates(bank.name(),r.reference))candidates.add(p.candidate());
            PaymentMatcher.Result found=PaymentMatcher.match(r,bank,candidates,dao.used(key)>0,window());
            if(found.status==PaymentMatcher.Status.NOT_FOUND&&dao.reviewExists(PaymentNotice.reviewKey(bank,r.reference))>0)
                return PaymentMatcher.result(PaymentMatcher.Status.UNVERIFIED_SOURCE);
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
    void manualCompared(BankEngine.Payment p,boolean storeDetails){if(p==null)return;worker.execute(()->{try{db.runInTransaction(()->{
        prune();PaymentDao dao=db.payments();String key=PaymentNotice.usedKey(p.bank,p.reference);
        if(dao.reviewExists(PaymentNotice.reviewKey(p.bank,p.reference))>0)return; // manual text never upgrades unknown origin
        if(dao.use(new UsedPayment(key))<0)return;
        dao.clearReview(PaymentNotice.reviewKey(p.bank,p.reference));
        PaymentEntry existing=dao.exact(p.bank.name(),p.reference);
        if(existing!=null){dao.consume(existing.id);return;}
        if(!storeDetails)return;
        PaymentEntry row=PaymentEntry.from(PaymentNotice.manual(p,System.currentTimeMillis()));row.state="conciliado";dao.insert(row);
    });}catch(RuntimeException ignored){}});}
    void today(Consumer<List<PaymentEntry>> callback){worker.execute(()->{
        List<PaymentEntry> rows;
        try{prune();LocalDate d=LocalDate.now(PaymentNotice.BANK_ZONE);rows=db.payments().today(d.atStartOfDay(PaymentNotice.BANK_ZONE).toInstant().toEpochMilli(),d.plusDays(1).atStartOfDay(PaymentNotice.BANK_ZONE).toInstant().toEpochMilli());}catch(RuntimeException error){rows=null;}callback.accept(rows);
    });}
    void demo(BankEngine.Bank bank,Consumer<Boolean> callback){
        worker.execute(()->{
            boolean ok=false;
            PaymentDatabase test=Room.inMemoryDatabaseBuilder(appContext,PaymentDatabase.class).build();
            try{
                String raw=bank.label+": Pago móvil recibido por Bs. 1.234,56 el 15/01/2026 10:20 Referencia: 000000123456";
                PaymentNotice notice=PaymentNotice.fromKnownSource(bank,raw,PaymentNotice.Origin.BANK_PUSH,System.currentTimeMillis());
                if(notice!=null&&notice.payment!=null){
                    PaymentDao dao=test.payments();
                    PaymentNotice review=PaymentNotice.fromUnverifiedSms(bank,raw,System.currentTimeMillis());
                    if(review==null)throw new IllegalStateException("review parser");
                    PaymentEntry reviewRow=PaymentEntry.from(review);
                    if(reviewRow.reference!=null||dao.insert(reviewRow)<=0||dao.reviewExists(review.hash)!=1)throw new IllegalStateException("review");
                    long id=dao.insert(PaymentEntry.from(notice));
                    dao.clearReview(review.hash);
                    if(dao.reviewExists(review.hash)!=0)throw new IllegalStateException("review cleanup");
                    BankEngine.Receipt receipt=new BankEngine.Receipt(123456,"000000123456","2026-01-15","10:20",bank.label,null,null);
                    List<PaymentMatcher.Candidate> rows=new ArrayList<>();
                    for(PaymentEntry p:dao.candidates(bank.name(),receipt.reference))rows.add(p.candidate());
                    PaymentMatcher.Result found=PaymentMatcher.match(receipt,bank,rows,false,15);
                    if(id>0&&found.status==PaymentMatcher.Status.MATCH&&dao.insert(PaymentEntry.from(notice))<0){
                        String used=PaymentNotice.usedKey(bank,receipt.reference);
                        test.runInTransaction(()->{if(dao.use(new UsedPayment(used))<0||dao.consume(id)!=1)throw new IllegalStateException("demo");});
                        ok=dao.used(used)==1&&"conciliado".equals(dao.exact(bank.name(),receipt.reference).state)&&dao.use(new UsedPayment(used))<0;
                    }
                }
            }catch(RuntimeException e){ok=false;}finally{test.close();}
            callback.accept(ok);
        });
    }
    void deleteUnknown(Runnable done){worker.execute(()->{try{db.payments().deleteUnknown();}finally{done.run();}});}
    void deleteAll(Runnable done){worker.execute(()->{try{db.payments().deletePayments();}finally{done.run();}});}
}
