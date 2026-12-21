package ve.cobrolab.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

/** Private, bounded summaries only. No raw SMS, phone, receipt image or full reference. */
final class ComparisonHistory {
    private static final int LIMIT=200;
    private static final long TTL_MS=30L*24*60*60*1000;
    private final SharedPreferences store;
    ComparisonHistory(Context c){store=c.getSharedPreferences("comparison_history",Context.MODE_PRIVATE);}
    private static String key(BankEngine.Bank b,String date,String ref){
        if(date==null||BankEngine.searchReference(ref)==null)return null;
        try{
            byte[] bytes=MessageDigest.getInstance("SHA-256").digest((b.name()+"|"+date+"|"+ref).getBytes(StandardCharsets.UTF_8));
            StringBuilder result=new StringBuilder();for(byte v:bytes)result.append(String.format(java.util.Locale.ROOT,"%02x",v & 255));return result.toString();
        }catch(java.security.NoSuchAlgorithmException e){return null;}
    }
    private JSONArray read(){
        JSONArray data,result=new JSONArray();long now=System.currentTimeMillis();
        try{data=new JSONArray(store.getString("entries","[]"));}catch(Exception e){return result;}
        for(int i=0;i<data.length()&&result.length()<LIMIT;i++){
            JSONObject row=data.optJSONObject(i);if(row==null)continue;
            long ts=row.optLong("ts",0);
            if(ts<=now&&now-ts<TTL_MS)result.put(row);
        }
        if(result.length()!=data.length())store.edit().putString("entries",result.toString()).apply();
        return result;
    }
    boolean previouslyCompared(BankEngine.Bank b,BankEngine.Receipt r){
        String id=r==null?null:key(b,r.date,r.reference);if(id==null)return false;
        JSONArray list=read();
        for(int i=0;i<list.length();i++)if(id.equals(list.optJSONObject(i).optString("id")))return true;
        return false;
    }
    boolean record(BankEngine.Bank b,BankEngine.Receipt r,ResultSummary summary){
        String id=key(b,r.date,r.reference);if(id==null)return false;
        JSONArray list=read();int found=-1;
        for(int i=0;i<list.length();i++)if(id.equals(list.optJSONObject(i).optString("id"))){found=i;break;}
        try{
            JSONObject row=new JSONObject();
            row.put("id",id);row.put("bank",b.label);row.put("date",r.date);
            row.put("suffix",r.reference.substring(r.reference.length()-4));
            row.put("amount",r.amount());row.put("score",summary.score.percent);
            row.put("result",summary.verdictLabel());row.put("ts",System.currentTimeMillis());
            JSONArray updated=new JSONArray();updated.put(row);
            for(int i=0;i<list.length()&&updated.length()<LIMIT;i++)if(i!=found)updated.put(list.optJSONObject(i));
            store.edit().putString("entries",updated.toString()).apply();
            return found>=0;
        }catch(Exception e){return false;}
    }
    List<String> rows(){
        List<String> results=new ArrayList<>();JSONArray list=read();
        for(int i=0;i<list.length();i++){
            JSONObject r=list.optJSONObject(i);
            results.add(r.optString("bank")+" · "+r.optString("date")+"\nReferencia ••••"+r.optString("suffix")+" · Bs. "+r.optString("amount","No consta")+"\n"+r.optInt("score")+" % · "+r.optString("result"));
        }
        return results;
    }
    void clear(){store.edit().remove("entries").apply();}
}
