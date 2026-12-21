package ve.cobrolab.app;

import android.app.NotificationManager;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import android.provider.Settings;
import java.util.*;

final class CaptureSettings {
    private static volatile boolean connected;
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("capture_v1",Context.MODE_PRIVATE);}
    static boolean consent(Context c){return BuildConfig.AUTO_CAPTURE&&prefs(c).getBoolean("consent",false);}
    static boolean notificationAccess(Context c){
        if(!BuildConfig.AUTO_CAPTURE)return false;
        ComponentName component=new ComponentName(c,c.getPackageName()+".BankNoticeListener");
        if(Build.VERSION.SDK_INT>=27)return c.getSystemService(NotificationManager.class).isNotificationListenerAccessGranted(component);
        String enabled=Settings.Secure.getString(c.getContentResolver(),"enabled_notification_listeners");
        if(enabled!=null)for(String s:enabled.split(":"))if(component.equals(ComponentName.unflattenFromString(s)))return true;
        return false;
    }
    static boolean smsAccess(Context c){return BuildConfig.SMS_CAPTURE&&prefs(c).getBoolean("sms_consent",false)&&c.checkSelfPermission("android.permission.RECEIVE_SMS")==PackageManager.PERMISSION_GRANTED;}
    static boolean enabled(Context c){return consent(c)&&(notificationAccess(c)||smsAccess(c));}
    static boolean active(Context c){return consent(c)&&((notificationAccess(c)&&connected)||smsAccess(c));}
    static void connected(boolean b){connected=b;}
    private static long lastRebind=0;
    static void maybeRebind(Context c){
        long now=android.os.SystemClock.elapsedRealtime();
        if(BuildConfig.AUTO_CAPTURE&&consent(c)&&notificationAccess(c)&&!connected&&(lastRebind==0||now-lastRebind>60000)){
            lastRebind=now;android.service.notification.NotificationListenerService.requestRebind(new ComponentName(c,c.getPackageName()+".BankNoticeListener"));
        }
    }
    static long heartbeat(Context c){return prefs(c).getLong("last_allowed_event",0);}
    static void beat(Context c){prefs(c).edit().putLong("last_allowed_event",System.currentTimeMillis()).apply();}
    static String sender(Context c,BankEngine.Bank bank){return prefs(c).getString("sender_"+bank.name(),BankSources.SENDERS.get(bank));}
    static Map<BankEngine.Bank,String> senders(Context c){EnumMap<BankEngine.Bank,String> result=new EnumMap<>(BankEngine.Bank.class);for(BankEngine.Bank b:BankEngine.Bank.values()){String s=sender(c,b);if(s!=null&&!s.isEmpty())result.put(b,s);}return result;}
    static boolean setSender(Context c,BankEngine.Bank b,String value){
        String n=BankSources.normalizeSender(value);
        if(n==null&&!value.trim().isEmpty())return false;
        for(Map.Entry<BankEngine.Bank,String> e:senders(c).entrySet())if(e.getKey()!=b&&n!=null&&n.equals(BankSources.normalizeSender(e.getValue())))return false;
        prefs(c).edit().putString("sender_"+b.name(),n==null?"":n).apply();return true;
    }
    // A package must be on the fixed allowlist, installed from Play, and explicitly approved.
    static String installedSigner(Context c,String pkg){
        try{
            PackageManager pm=c.getPackageManager();
            String installer=Build.VERSION.SDK_INT>=30?pm.getInstallSourceInfo(pkg).getInstallingPackageName():pm.getInstallerPackageName(pkg);
            if(!"com.android.vending".equals(installer))return null;
            Signature[] signatures;
            if(Build.VERSION.SDK_INT>=28){
                PackageInfo info=pm.getPackageInfo(pkg,PackageManager.GET_SIGNING_CERTIFICATES);
                signatures=info.signingInfo==null?null:info.signingInfo.getApkContentsSigners();
            }else signatures=pm.getPackageInfo(pkg,PackageManager.GET_SIGNATURES).signatures;
            if(signatures==null||signatures.length==0)return null;
            List<String> certs=new ArrayList<>();for(Signature s:signatures)certs.add(PaymentNotice.hash(s.toCharsString()));Collections.sort(certs);
            return PaymentNotice.hash(String.join("|",certs));
        }catch(Exception e){return null;}
    }
    static boolean approvePush(Context c,BankEngine.Bank bank){
        String pkg=BankSources.PACKAGES.get(bank);if(pkg==null)return false;
        String signer=installedSigner(c,pkg);if(signer==null)return false;
        prefs(c).edit().putString("cert_"+bank.name(),signer).apply();return true;
    }
    static boolean trustedPush(Context c,BankEngine.Bank bank,String pkg){
        if(bank==null||!pkg.equals(BankSources.PACKAGES.get(bank)))return false;
        String expected=prefs(c).getString("cert_"+bank.name(),"");
        return !expected.isEmpty()&&expected.equals(installedSigner(c,pkg));
    }
}
