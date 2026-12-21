package ve.cobrolab.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.HashSet;
import java.util.Set;

/** SQLite transaction commits the hash before the activity may enter the SMS step. No originals or SMS are retained. */
final class ReceiptLedger extends SQLiteOpenHelper {
    ReceiptLedger(Context context){super(context.getApplicationContext(),"receipt_guard.db",null,1);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE reads (operation_hash TEXT NOT NULL, bank_scope TEXT NOT NULL, PRIMARY KEY(operation_hash,bank_scope)) WITHOUT ROWID");
        db.execSQL("CREATE TABLE legacy_reads (id TEXT PRIMARY KEY NOT NULL) WITHOUT ROWID");
        db.execSQL("CREATE TABLE guard_meta (id INTEGER PRIMARY KEY)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){throw new IllegalStateException("Unsupported receipt ledger migration");}
    boolean migrate(Set<String> ids){
        try{
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
            try{
                if(!exists(db,"guard_meta","id", "1")){
                    for(String id:ids){
                        if(id==null||!id.matches("[a-f0-9]{64}"))continue;
                        ContentValues row=new ContentValues();row.put("id",id);
                        db.insertWithOnConflict("legacy_reads",null,row,SQLiteDatabase.CONFLICT_IGNORE);
                    }
                    db.execSQL("INSERT INTO guard_meta(id) VALUES(1)");
                }
                db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            return true;
        }catch(RuntimeException unavailable){return false;}
    }
    ReceiptReadGuard.Decision register(BankEngine.Receipt receipt){
        try{
            SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
            ReceiptReadGuard.Decision result;
            try{
                if(!exists(db,"guard_meta","id","1"))return ReceiptReadGuard.Decision.STORAGE_ERROR;
                result=ReceiptReadGuard.inspect(receipt,new ReceiptReadGuard.Records(){
                    @Override public Set<String> scopes(String id){
                        Set<String> values=new HashSet<>();
                        try(Cursor cursor=db.query("reads",new String[]{"bank_scope"},"operation_hash=?",new String[]{id},null,null,null)){
                            while(cursor.moveToNext())values.add(cursor.getString(0));
                        }
                        return values;
                    }
                    @Override public boolean hasLegacy(String id){return exists(db,"legacy_reads","id",id);}
                    @Override public void insert(String id,String scope){
                        ContentValues row=new ContentValues();row.put("operation_hash",id);row.put("bank_scope",scope);
                        db.insertOrThrow("reads",null,row);
                    }
                });
                if(result!=ReceiptReadGuard.Decision.STORAGE_ERROR)db.setTransactionSuccessful();
            }finally{db.endTransaction();}
            // Reaching here means the transaction (including any new registration) committed.
            return result;
        }catch(RuntimeException unavailable){return ReceiptReadGuard.Decision.STORAGE_ERROR;}
    }
    private static boolean exists(SQLiteDatabase db,String table,String column,String value){
        try(Cursor cursor=db.query(table,new String[]{column},column+"=?",new String[]{value},null,null,null,"1")){return cursor.moveToFirst();}
    }
}
