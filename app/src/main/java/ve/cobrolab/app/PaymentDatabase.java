package ve.cobrolab.app;
import androidx.room.*;
@Database(entities={PaymentEntry.class,UsedPayment.class},version=1,exportSchema=false)
public abstract class PaymentDatabase extends RoomDatabase { public abstract PaymentDao payments(); }
