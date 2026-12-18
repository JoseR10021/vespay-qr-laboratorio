package ve.cobrolab.app;

import android.content.*;
import android.provider.Telephony;
import android.telephony.SmsMessage;

public class BankSmsReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
        Store store=new Store(context);
        if(!store.enabled())return;
        BankEngine.Bank bank=store.bank();
        String selected=store.senders(bank);
        SmsMessage[] parts=Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if(parts==null||parts.length==0)return;
        String sender=parts[0].getOriginatingAddress();
        if(!BankEngine.senderAllowed(selected,sender))return;
        StringBuilder text=new StringBuilder();
        for(SmsMessage part:parts) {
            if(!BankEngine.senderAllowed(selected,part.getOriginatingAddress())||
                !java.util.Objects.equals(sender,part.getOriginatingAddress()))return;
            text.append(part.getMessageBody());
        }
        // No persistence of raw SMS, unrelated messages or one-time codes.
        BankEngine.Payment p=BankEngine.parseIncoming(bank,text.toString());
        if(p!=null)store.add(p); else store.recordUnrecognized();
    }
}
