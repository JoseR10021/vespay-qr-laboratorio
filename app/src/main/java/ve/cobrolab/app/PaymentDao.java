package ve.cobrolab.app;
import androidx.room.*;
import java.util.List;
@Dao
public interface PaymentDao {
    @Insert(onConflict=OnConflictStrategy.IGNORE) long insert(PaymentEntry row);
    @Insert(onConflict=OnConflictStrategy.IGNORE) long use(UsedPayment row);
    @Query("SELECT COUNT(*) FROM payments WHERE textHash=:hash AND receivedAt BETWEEN :lower AND :upper") int recentHash(String hash,long lower,long upper);
    @Query("SELECT * FROM payments WHERE state='recibido' AND reference IS NOT NULL AND origin IN ('SMS_NOTIFICATION','SMS_RECEIVER')") List<PaymentEntry> pendingLegacySms();
    @Query("UPDATE payments SET reference=NULL, state='por revisar', origin='UNVERIFIED_SMS', textHash=:hash, review=:note, phone=NULL, issuer=NULL, identitySuffix=NULL WHERE id=:id AND state='recibido'") int downgradeLegacySms(long id,String hash,String note);
    @Query("SELECT COUNT(*) FROM payments WHERE state='por revisar' AND textHash=:hash") int reviewExists(String hash);
    @Query("DELETE FROM payments WHERE state='por revisar' AND textHash=:hash") int clearReview(String hash);
    @Query("SELECT COUNT(*) FROM used_payments WHERE id=:key") int used(String key);
    @Query("SELECT * FROM payments WHERE bank=:bank AND reference=:ref LIMIT 1") PaymentEntry exact(String bank,String ref);
    @Query("SELECT * FROM payments WHERE bank=:bank AND reference IS NOT NULL AND (reference=:ref OR (length(reference)>=8 AND length(:ref)>=8 AND (reference LIKE '%'||:ref OR :ref LIKE '%'||reference)))") List<PaymentEntry> candidates(String bank,String ref);
    @Query("UPDATE payments SET state='conciliado' WHERE id=:id AND state='recibido'") int consume(long id);
    @Query("UPDATE payments SET state='conflicto' WHERE id=:id AND state='recibido'") int conflict(long id);
    @Query("DELETE FROM payments WHERE receivedAt<:before") int cleanup(long before);
    @Query("SELECT * FROM payments WHERE receivedAt>=:start AND receivedAt<:end ORDER BY receivedAt DESC LIMIT 1000") List<PaymentEntry> today(long start,long end);
    @Query("DELETE FROM payments WHERE state IN ('sin interpretar','por revisar')") int deleteUnknown();
    @Query("DELETE FROM payments") int deletePayments();
}
