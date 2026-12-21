package ve.cobrolab.app;

import android.app.Notification;
import androidx.core.app.Person;
import androidx.core.app.NotificationCompat;
import android.content.ComponentName;
import android.os.*;
import android.provider.Telephony;
import android.service.notification.*;
import java.util.*;

/** Notification content never leaves this process. No blanket notification history scan. */
public class BankNoticeListener extends NotificationListenerService {
    private static long rebindAt;
    @Override public void onListenerConnected(){super.onListenerConnected();CaptureSettings.connected(true);PaymentRepository.get(this).cleanup();}
    @Override public void onListenerDisconnected(){CaptureSettings.connected(false);super.onListenerDisconnected();rebind(this);}
    static void rebind(android.content.Context c){
        long now=android.os.SystemClock.elapsedRealtime();
        if(CaptureSettings.consent(c)&&CaptureSettings.notificationAccess(c)&&(rebindAt==0||now-rebindAt>60000)){
            rebindAt=now;requestRebind(new ComponentName(c,BankNoticeListener.class));
        }
    }
    @Override public void onNotificationPosted(StatusBarNotification sbn){
        try{process(sbn);}catch(RuntimeException malformed){/* Ignore malformed or inaccessible notification extras, never log content. */}
    }
    private void process(StatusBarNotification sbn){
        if(sbn==null||!CaptureSettings.consent(this)||!CaptureSettings.notificationAccess(this))return;
        String pkg=sbn.getPackageName();
        BankEngine.Bank selected=CaptureSettings.selectedBank(this);
        if(BankSources.SMS_PACKAGES.contains(pkg)&&pkg.equals(Telephony.Sms.getDefaultSmsPackage(this))){
            // An Android messaging notification can omit the real sender URI.
            // Never elevate title/display name to a trusted sender.
            NotificationCompat.MessagingStyle style=NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(sbn.getNotification());
            if(style!=null){
                for(NotificationCompat.MessagingStyle.Message msg:style.getMessages()){
                    Person sender=msg.getPerson();
                    if(sender==null)continue; // own/outgoing messages
                    String uri=sender.getUri();
                    BankEngine.Bank known=uri!=null&&uri.startsWith("tel:")?BankSources.bySender(uri,BankSources.SENDERS):null;
                    if(known!=null&&known!=selected)continue;
                    capture(selected,msg.getText(),known==selected?PaymentNotice.Origin.SMS_NOTIFICATION:PaymentNotice.Origin.UNVERIFIED_SMS,msg.getTimestamp());
                }
            }else{
                // Plain notification fallback: only self-identifying bank receipt text, review only.
                // No title or sender-name inference and no history scan.
                Bundle extras=sbn.getNotification().extras;
                if(extras!=null){
                    CharSequence body=extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
                    if(body==null)body=extras.getCharSequence(Notification.EXTRA_TEXT);
                    capture(selected,body,PaymentNotice.Origin.UNVERIFIED_SMS,sbn.getPostTime());
                }
            }
            return;
        }
        BankEngine.Bank bank=BankSources.byPackage(pkg);
        if(bank==null||bank!=selected||!CaptureSettings.trustedPush(this,bank,pkg))return;
        Notification n=sbn.getNotification();Bundle x=n.extras;if(x==null)return;
        long at=sbn.getPostTime();if(at<CaptureSettings.prefs(this).getLong("consent_at",Long.MAX_VALUE))return;
        String title=value(x.getCharSequence(Notification.EXTRA_TITLE));
        String body=value(x.getCharSequence(Notification.EXTRA_TEXT));
        String big=value(x.getCharSequence(Notification.EXTRA_BIG_TEXT));
        LinkedHashSet<String> variants=new LinkedHashSet<>();
        if(!big.isEmpty())variants.add(big);if(!body.isEmpty())variants.add(body);
        if(!title.isEmpty()){variants.add(title+" "+body);if(!big.isEmpty())variants.add(title+" "+big);}
        CharSequence[] lines=x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if(lines!=null&&lines.length>0&&lines.length<=8){
            StringBuilder joined=new StringBuilder();for(CharSequence line:lines){String part=value(line);if(!part.isEmpty()){variants.add(part);joined.append(part).append(' ');}}
            if(joined.length()<=800){variants.add(joined.toString());if(!title.isEmpty())variants.add(title+" "+joined);}
        }
        PaymentNotice chosen=null;
        for(String candidate:variants){
            PaymentNotice event=PaymentNotice.fromKnownSource(bank,candidate,PaymentNotice.Origin.BANK_PUSH,at);
            if(event==null)continue;
            if(chosen!=null&&chosen.payment!=null&&event.payment!=null&&!chosen.payment.key().equals(event.payment.key()))return;
            if(chosen==null||chosen.payment==null)chosen=event;
        }
        if(chosen!=null){CaptureSettings.beat(this);PaymentRepository.get(this).ingest(chosen);}
    }
    private static String value(CharSequence x){return x==null?"":x.toString();}
    private void capture(BankEngine.Bank bank,CharSequence text,PaymentNotice.Origin origin,long at){
        if(text==null||at<CaptureSettings.prefs(this).getLong("consent_at",Long.MAX_VALUE)||at>System.currentTimeMillis()+60000)return;
        PaymentNotice event=origin==PaymentNotice.Origin.UNVERIFIED_SMS?PaymentNotice.fromUnverifiedSms(bank,text.toString(),at):PaymentNotice.fromKnownSource(bank,text.toString(),origin,at);
        if(event!=null){CaptureSettings.beat(this);PaymentRepository.get(this).ingest(event);}
    }
}
