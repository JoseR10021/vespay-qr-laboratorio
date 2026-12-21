package ve.cobrolab.app;
import android.content.*;
public class CaptureBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())){BankNoticeListener.rebind(c);PaymentCleanupJob.schedule(c);}}
}
