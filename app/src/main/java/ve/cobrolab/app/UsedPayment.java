package ve.cobrolab.app;
import androidx.annotation.NonNull;
import androidx.room.*;
@Entity(tableName="used_payments")
public class UsedPayment {
    @PrimaryKey @NonNull public String id="";
    UsedPayment(){}
    @Ignore UsedPayment(String id){this.id=id;}
}
