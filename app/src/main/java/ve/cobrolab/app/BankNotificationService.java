package ve.cobrolab.app;

import android.app.Notification;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.provider.Telephony;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import androidx.core.app.NotificationManagerCompat;

/** Optional, user-authorized access. Discard notifications from every app except the default SMS app. */
public final class BankNotificationService extends NotificationListenerService {
    static final String ENABLED="notification_assist";
    static boolean hasAccess(Context c){
        return NotificationManagerCompat.getEnabledListenerPackages(c).contains(c.getPackageName());
    }
    @Override public void onNotificationPosted(StatusBarNotification sbn){
        SharedPreferences p=getSharedPreferences("perfil",MODE_PRIVATE);
        if(!p.getBoolean(ENABLED,false)||!p.getBoolean("bank_confirmed",false)||sbn==null)return;
        try{
            String smsPackage=Telephony.Sms.getDefaultSmsPackage(this);
            if(smsPackage==null||!smsPackage.equals(sbn.getPackageName()))return;
            BankEngine.Bank bank=BankEngine.Bank.valueOf(p.getString("bank","BDV"));
            Notification n=sbn.getNotification();
            if(n==null||(n.flags & Notification.FLAG_GROUP_SUMMARY)!=0)return;
            Bundle x=n.extras;if(x==null)return;
            CharSequence sender=x.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence body=x.getCharSequence(Notification.EXTRA_BIG_TEXT);
            if(body==null)body=x.getCharSequence(Notification.EXTRA_TEXT);
            // MessagingStyle exposes the most recent item; never scan previous messages.
            android.os.Parcelable[] messages=x.getParcelableArray(Notification.EXTRA_MESSAGES);
            if(messages!=null&&messages.length>0){
                android.os.Parcelable last=messages[messages.length-1];
                if(last instanceof Bundle){
                    Bundle message=(Bundle)last;
                    sender=message.getCharSequence("sender");body=message.getCharSequence("text");
                    if(android.os.Build.VERSION.SDK_INT>=28){
                        android.app.Person person=message.getParcelable("sender_person");
                        if(person!=null)sender=person.getName();
                    }
                }
            }
            if(!QuickMatch.knownSender(bank,sender==null?null:sender.toString())||body==null||body.length()>800)return;
            BankEngine.Payment payment=BankEngine.parseIncoming(bank,body.toString());
            long now=System.currentTimeMillis();
            // Require a recent notification, not an old restored notification.
            long posted=sbn.getPostTime();
            if(now<posted||now-posted>=QuickMatch.TTL_MS)return;
            if(payment!=null&&p.getBoolean(ENABLED,false)&&bank.name().equals(p.getString("bank","BDV"))){QuickMatch.SESSION.offer(payment,posted);new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->QuickMatch.SESSION.expire(System.currentTimeMillis()),QuickMatch.TTL_MS-(now-posted)+1);}
        }catch(RuntimeException ignored){/* Incomplete or unsupported notification: manual flow remains available. */}
    }
    @Override public void onDestroy(){QuickMatch.SESSION.clear();super.onDestroy();}
    @Override public void onListenerDisconnected(){QuickMatch.SESSION.clear();super.onListenerDisconnected();}
}
