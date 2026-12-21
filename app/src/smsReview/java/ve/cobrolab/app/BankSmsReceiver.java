package ve.cobrolab.app;
import android.content.*;
import android.provider.Telephony;
import android.telephony.SmsMessage;

public class BankSmsReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i){
        if(!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(i.getAction())||!CaptureSettings.consent(c)||!CaptureSettings.smsAccess(c))return;
        SmsMessage[] parts=Telephony.Sms.Intents.getMessagesFromIntent(i);if(parts==null||parts.length==0)return;
        String sender=parts[0].getOriginatingAddress();
        BankEngine.Bank selected=CaptureSettings.selectedBank(c);
        BankEngine.Bank bank=BankSources.bySender(sender,BankSources.SENDERS);if(bank!=null&&bank!=selected)return;
        StringBuilder text=new StringBuilder();for(SmsMessage p:parts){
            if(!java.util.Objects.equals(sender,p.getOriginatingAddress())||p.getMessageBody()==null)return;
            text.append(p.getMessageBody());if(text.length()>800)return;
        }
        PaymentNotice event=bank==null?PaymentNotice.fromUnverifiedSms(selected,text.toString(),System.currentTimeMillis()):PaymentNotice.fromKnownSource(bank,text.toString(),PaymentNotice.Origin.SMS_RECEIVER,System.currentTimeMillis());if(event==null)return;
        CaptureSettings.beat(c);PendingResult pending=goAsync();PaymentRepository repo=PaymentRepository.get(c);
        repo.worker.execute(()->{try{repo.accept(event);}finally{pending.finish();}});
    }
}
