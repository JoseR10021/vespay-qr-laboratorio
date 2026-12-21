package ve.cobrolab.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Private, bounded summaries only. No raw SMS, phone, receipt image or full reference. */
final class ComparisonHistory {
    private static final int LIMIT=200;
    private static final long TTL_MS=30L*24*60*60*1000;
    private final SharedPreferences store;
    ComparisonHistory(Context c){store=c.getSharedPreferences("comparison_history",Context.MODE_PRIVATE);}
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
    java.util.Set<String> legacyReceiptIds(){
        java.util.Set<String> ids=new java.util.HashSet<>();JSONArray list=read();
        for(int i=0;i<list.length();i++){
            JSONObject row=list.optJSONObject(i);
            for(String key:new String[]{"id","receipt_id"}){
                String value=row.optString(key);if(value.matches("[a-f0-9]{64}"))ids.add(value);
            }
        }
        return ids;
    }
    boolean record(BankEngine.Bank b,BankEngine.Receipt r,ResultSummary summary){
        String id=ReceiptHistoryKey.operationKey(b,r);if(id==null)return false;
        JSONArray list=read();int found=-1;
        for(int i=0;i<list.length();i++){
            JSONObject prior=list.optJSONObject(i);
            if(ReceiptHistoryKey.matches(prior.optString("id"),prior.optString("receipt_id"),b,r)){found=i;break;}
        }
        try{
            JSONObject row=new JSONObject();
            row.put("id",id);row.put("receipt_id",id);row.put("bank",ReceiptHistoryKey.receivingBank(b,r).label);row.put("date",r.date);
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
