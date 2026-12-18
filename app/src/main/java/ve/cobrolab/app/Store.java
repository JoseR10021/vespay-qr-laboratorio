package ve.cobrolab.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

final class Store {
    private final SharedPreferences prefs;
    Store(Context c){prefs=c.getSharedPreferences("laboratorio",Context.MODE_PRIVATE);}
    BankEngine.Bank bank() {try{return BankEngine.Bank.valueOf(prefs.getString("bank","BDV"));}catch(Exception e){return BankEngine.Bank.BDV;}}
    void setBank(BankEngine.Bank bank){prefs.edit().putString("bank",bank.name()).putBoolean("enabled",false).apply();}
    String senders(BankEngine.Bank bank){return prefs.getString("senders_"+bank.name(),bank.candidateSenders);}
    void setSenders(BankEngine.Bank bank,String senders){prefs.edit().putString("senders_"+bank.name(),senders).putBoolean("enabled",false).apply();}
    boolean enabled(){return prefs.getBoolean("enabled",false);}
    void setEnabled(boolean b){prefs.edit().putBoolean("enabled",b).apply();}
    int unrecognized(){return prefs.getInt("unrecognized",0);}
    void recordUnrecognized(){prefs.edit().putInt("unrecognized",unrecognized()+1).apply();}
    synchronized List<BankEngine.Payment> list(){
        ArrayList<BankEngine.Payment> a=new ArrayList<>();
        try{JSONArray rows=new JSONArray(prefs.getString("payments","[]"));
            for(int i=0;i<rows.length();i++){JSONObject o=rows.getJSONObject(i);
                a.add(new BankEngine.Payment(BankEngine.Bank.valueOf(o.getString("bank")),o.getLong("cents"),o.getString("ref"),o.getString("date"),o.optString("time","")));
            }
        }catch(JSONException|IllegalArgumentException e){/* fail closed */}
        return a;
    }
    synchronized void add(BankEngine.Payment p) {
        List<BankEngine.Payment> a=list();
        for(BankEngine.Payment old:a)if(old.key().equals(p.key()))return;
        a.add(0,p); if(a.size()>50)a=a.subList(0,50);
        JSONArray rows=new JSONArray();
        for(BankEngine.Payment row:a)try {
            JSONObject o=new JSONObject();
            o.put("bank",row.bank.name());o.put("cents",row.cents);o.put("ref",row.reference);o.put("date",row.date);o.put("time",row.time);rows.put(o);
        }catch(JSONException ignored){}
        prefs.edit().putString("payments",rows.toString()).apply();
    }
    void clear(){prefs.edit().remove("payments").remove("unrecognized").apply();}
}
