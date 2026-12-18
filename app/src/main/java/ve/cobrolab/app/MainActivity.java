package ve.cobrolab.app;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.time.LocalDate;
import java.util.*;

public class MainActivity extends Activity {
    private static final int PICK_IMAGE=20, ASK_SMS=21;
    private static final int INK=0xff162635, MUTED=0xff4a5d6c, TEAL=0xff075e54, BG=0xfff5f7f9, ORANGE=0xff895707;
    private Store store;
    private LinearLayout root, history;
    private EditText aliases, amount, reference, date, manualSms;
    private TextView status, bankNote, verdict, ocrState, listCount;
    private Button toggle;
    private Spinner selector;
    private TextRecognizer recognizer;
    private BankEngine.Bank imageBank, selected;
    private BankEngine.Payment simulated;
    private boolean ocrParsed=false;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable refreshTask=new Runnable(){public void run(){ refreshHistory();handler.postDelayed(this,2500); }};
    @Override public void onCreate(Bundle state) {
        super.onCreate(state); store=new Store(this);selected=store.bank();
        recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        scroll.setClipToPadding(false);
        if(Build.VERSION.SDK_INT>=30)scroll.setOnApplyWindowInsetsListener((view,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars());
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
        });
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(18),dp(15),dp(18),dp(24));scroll.addView(root);setContentView(scroll);
        TextView tag=txt("COBRO LAB  •  PRUEBA 0.1",12,TEAL,true);root.addView(tag);
        root.addView(txt("Compara tus pagos",29,INK,true));
        root.addView(txt("OCR + SMS · todo local. No confirma saldos ni mueve dinero.",14,MUTED,false));
        LinearLayout c=card("1. Banco receptor");
        String[] names=Arrays.stream(BankEngine.Bank.values()).map(b->b.label).toArray(String[]::new);
        selector=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);selector.setAdapter(a);
        selector.setSelection(selected.ordinal());c.addView(selector,new LinearLayout.LayoutParams(-1,dp(52)));
        c.addView(txt("Remitentes SMS (separados por coma)",13,INK,true));
        aliases=field("Ej. 2662", false);aliases.setSingleLine(true);c.addView(aliases);aliases.setText(store.senders(selected));
        bankNote=txt("",13,MUTED,false);c.addView(bankNote);
        c.addView(button("Guardar remitentes",false,()->saveAliases()));
        status=txt("",14,TEAL,true);c.addView(status);
        toggle=button("Activar lectura de nuevos SMS",true,()->toggle());c.addView(toggle);
        c.addView(txt("Solo recibirá SMS nuevos del remitente elegido; no lee el historial ni guarda el texto del mensaje.",12,MUTED,false));
        selector.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,View view,int pos,long id){
                BankEngine.Bank b=BankEngine.Bank.values()[pos]; if(b!=selected){selected=b;store.setBank(b);
                    aliases.setText(store.senders(b));simulated=null;verdict.setText("Selecciona o ingresa un comprobante.");clearFields();refreshHistory();}
                updateStatus();
            }
            @Override public void onNothingSelected(AdapterView<?> p){}
        });
        LinearLayout proof=card("2. Comprobante del cliente");
        proof.addView(button("Elegir captura (OCR local)",true,()->pick()));
        ocrState=txt("Los datos incompletos se corrigen manualmente.",13,MUTED,false);proof.addView(ocrState);
        proof.addView(txt("Monto exacto (Bs.)",13,INK,true));amount=field("Ej. 1250,00",false);proof.addView(amount);
        proof.addView(txt("Referencia completa",13,INK,true));reference=field("Conserva los ceros iniciales",false);reference.setInputType(InputType.TYPE_CLASS_NUMBER);proof.addView(reference);
        proof.addView(txt("Fecha",13,INK,true));date=field("DD/MM/AAAA",false);proof.addView(date);
        proof.addView(button("Comparar con SMS recibidos",true,()->compare(false)));
        verdict=txt("Todavía no hay una comparación.",15,ORANGE,true);verdict.setPadding(dp(4),dp(12),dp(4),dp(3));proof.addView(verdict);
        LinearLayout events=card("3. SMS detectados");
        listCount=txt("",13,MUTED,false);events.addView(listCount);
        history=new LinearLayout(this);history.setOrientation(LinearLayout.VERTICAL);events.addView(history);
        events.addView(button("Actualizar registro",false,()->refreshHistory()));
        events.addView(button("Borrar registros locales",false,()->new AlertDialog.Builder(this).setTitle("Borrar registros de prueba")
            .setMessage("Se borrarán las operaciones guardadas en este teléfono.").setNegativeButton("Cancelar",null)
            .setPositiveButton("Borrar",(d,w)->{store.clear();refreshHistory();}).show()));
        LinearLayout manual=card("Laboratorio manual");
        manual.addView(txt("Pega un SMS con datos ficticios o anonimizados para probar el analizador. No se registra como SMS recibido.",13,MUTED,false));
        manualSms=field("Texto del SMS para ensayo",true);manual.addView(manualSms);
        manual.addView(button("Usar ejemplo ficticio",false,()->demo()));
        manual.addView(button("Comparar texto de prueba",false,()->{simulated=BankEngine.parseIncoming(selected,manualSms.getText().toString());
            if(simulated==null){verdict.setText("Formato de prueba no reconocido. No se registró ningún pago.");return;}
            compare(true);
        }));
        manual.addView(button("Compartir diagnóstico sin datos bancarios",false,()->shareReport()));
        root.addView(txt("No entregues productos ni marques el dinero como confirmado solo por un SMS. Verifica los movimientos bancarios. Los perfiles iniciales son provisionales; Bancaribe no tiene plantilla real comprobada.",12,MUTED,false));
        updateStatus();refreshHistory();
    }
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    private TextView txt(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setLineSpacing(dp(2),1f);return t;
    }
    private GradientDrawable shape(int color,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(15));if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    private LinearLayout card(String title){
        LinearLayout ll=new LinearLayout(this);ll.setOrientation(LinearLayout.VERTICAL);ll.setPadding(dp(15),dp(14),dp(15),dp(14));ll.setBackground(shape(Color.WHITE,0xffdce4e9));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(15);root.addView(ll,lp);
        TextView h=txt(title,19,INK,true);h.setPadding(0,0,0,dp(8));ll.addView(h);return ll;
    }
    private EditText field(String hint,boolean multi){
        EditText e=new EditText(this);e.setHint(hint);e.setTextColor(INK);e.setHintTextColor(0xff667b88);e.setTextSize(15);
        e.setBackground(shape(BG,0xffdce4e9));e.setPadding(dp(12),dp(10),dp(12),dp(10));
        e.setInputType(InputType.TYPE_CLASS_TEXT|(multi?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));e.setMaxLines(multi?6:1);e.setMinHeight(dp(multi?100:48));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(4);p.bottomMargin=dp(9);e.setLayoutParams(p);return e;
    }
    private Button button(String text,boolean primary,Runnable action){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(14);b.setTextColor(primary?Color.WHITE:TEAL);b.setBackground(shape(primary?TEAL:0xffe6f0ed,0));b.setMinHeight(dp(48));b.setPadding(dp(12),dp(8),dp(12),dp(8));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);b.setLayoutParams(p);b.setOnClickListener(v->action.run());return b;
    }
    private void updateStatus(){
        bankNote.setText(selected==BankEngine.Bank.BANCARIBE?"Bancaribe: introduce el remitente observado y confirmado por el titular. El 22741 es un canal de envío, no un remitente verificado. Formato experimental.":"Remitentes candidatos. Verifica el remitente real en el teléfono del titular antes de activar.");
        boolean active=store.enabled()&&checkSelfPermission(Manifest.permission.RECEIVE_SMS)==PackageManager.PERMISSION_GRANTED;
        status.setText(active?"●  Recepción de prueba activa":"○  Recepción desactivada");
        toggle.setText(active?"Desactivar recepción de SMS":"Activar lectura de nuevos SMS");
    }
    private void saveAliases(){
        String s=aliases.getText().toString().trim();if(!BankEngine.validSenders(s)){Toast.makeText(this,"Introduce remitentes exactos, separados por comas.",Toast.LENGTH_LONG).show();return;}
        store.setSenders(selected,s);updateStatus();Toast.makeText(this,"Perfil guardado; recepción desactivada.",Toast.LENGTH_SHORT).show();
    }
    private void toggle(){
        if(store.enabled()){store.setEnabled(false);updateStatus();return;}
        String s=aliases.getText().toString().trim();
        if(!BankEngine.validSenders(s)){Toast.makeText(this,"Configura el remitente exacto antes de activar.",Toast.LENGTH_LONG).show();return;}
        store.setSenders(selected,s);
        new AlertDialog.Builder(this).setTitle("Permiso de recepción de SMS")
            .setMessage("CobroLab escuchará SMS nuevos del remitente configurado, procesará montos, fechas y referencias localmente y descartará los demás. No lee mensajes anteriores ni envía SMS. Confirma que has revisado el remitente en tu banco. Es una prueba, no una confirmación bancaria.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Entiendo y activo",(dialog,which)->{
                if(checkSelfPermission(Manifest.permission.RECEIVE_SMS)==PackageManager.PERMISSION_GRANTED){store.setEnabled(true);updateStatus();}
                else requestPermissions(new String[]{Manifest.permission.RECEIVE_SMS},ASK_SMS);
            }).show();
    }
    @Override public void onRequestPermissionsResult(int code,String[] perms,int[] results){
        super.onRequestPermissionsResult(code,perms,results);
        if(code==ASK_SMS){store.setEnabled(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED);updateStatus();}
    }
    private void pick(){
        imageBank=selected;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i,PICK_IMAGE);
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=PICK_IMAGE||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();clearFields();ocrState.setText("Leyendo imagen en el dispositivo…");
        try{
            InputImage img=InputImage.fromFilePath(this,uri);
            recognizer.process(img).addOnSuccessListener(resultText->{
                if(selected!=imageBank){ocrState.setText("El banco cambió durante la lectura. Selecciona de nuevo la imagen.");return;}
                BankEngine.Payment p=BankEngine.parseReceipt(selected,resultText.getText());
                if(p!=null){fill(p);ocrParsed=true;ocrState.setText("OCR: datos extraídos. Revísalos contra la imagen original.");}
                else{ocrParsed=false;ocrState.setText("OCR: no se pudo identificar una combinación única. Introduce los tres datos manualmente.");}
            }).addOnFailureListener(err->{ocrState.setText("No se pudo leer la imagen. Puedes ingresar los datos manualmente.");});
        }catch(Exception e){ocrState.setText("La imagen no está disponible o no es compatible.");}
    }
    private void fill(BankEngine.Payment p){amount.setText(p.amount());reference.setText(p.reference);date.setText(p.date);}
    private void clearFields(){ocrParsed=false;if(amount!=null){amount.setText("");reference.setText("");date.setText("");}}
    private void compare(boolean test){
        BankEngine.Payment p=BankEngine.entered(selected,amount.getText().toString(),reference.getText().toString(),date.getText().toString());
        if(p==null){verdict.setText("Revisa monto, referencia completa y fecha.");return;}
        if(test){
            verdict.setText(BankEngine.matches(p,simulated)?"SIMULACIÓN: coincide monto, fecha y referencia. No es un SMS real.":"SIMULACIÓN: los datos no coinciden.");
            return;
        }
        List<BankEngine.Payment> events=store.list();int count=0;
        for(BankEngine.Payment e:events)if(BankEngine.matches(p,e))count++;
        if(count==1)verdict.setText("Coincide con un SMS detectado. Corrobora el abono en el banco antes de liberar el servicio.");
        else if(count>1)verdict.setText("Coincidencia ambigua. Revisión bancaria necesaria.");
        else verdict.setText("Sin coincidencia exacta. Revisa los datos o espera el SMS. No confirmado.");
    }
    private void refreshHistory(){
        if(history==null)return;
        history.removeAllViews();int count=0;
        for(BankEngine.Payment p:store.list())if(p.bank==selected){
            count++;if(count>8)continue;
            String mask=p.reference.substring(Math.max(0,p.reference.length()-4));
            TextView t=txt("Bs. "+p.amount()+"  ·  Ref. ••••"+mask+"\n"+p.date+" "+p.time+"  ·  SMS detectado",14,INK,false);
            t.setPadding(0,dp(9),0,dp(9));history.addView(t);
        }
        listCount.setText(count+" registros del banco seleccionado • "+store.unrecognized()+" mensajes del remitente que no coincidieron con plantilla (todos los bancos).");
        if(count==0)history.addView(txt("Esperando nuevos SMS autorizados.",14,MUTED,false));
        updateStatus();
    }
    private void demo(){
        // Fabricated references, amounts and dates. Never inserted in live records.
        String d=LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        String r="000000123456", m="125,50", text="";
        switch(selected){
            case BDV:text="Recibiste un PagomovilBDV por Bs. "+m+" del 0400-0000000 Ref: "+r+" en fecha: "+d+" hora: 10:15";break;
            case BANESCO:text="BANESCO REGISTRO: Pago recibido a traves de Pago Movil por Bs.125.50 el "+d+"; 10:15 REF "+r;break;
            case MERCANTIL:text="Mercantil informa, ha recibido un Tpago por Bs. "+m+" desde el celular 04000000000. Numero de referencia: "+r+", el "+d+" a las 10:15 AM";break;
            case BANCARIBE:text="Bancaribe Mi Pago: pago recibido por Bs. "+m+". Referencia: "+r+" el "+d+" 10:15";break;
        }
        manualSms.setText(text);simulated=BankEngine.parseIncoming(selected,text);if(simulated!=null)fill(simulated);
        verdict.setText("Ejemplo ficticio preparado. Presiona Comparar texto de prueba.");
    }
    private void shareReport(){
        int n=0;for(BankEngine.Payment p:store.list())if(p.bank==selected)n++;
        String report="CobroLab 0.1.0 — diagnóstico de laboratorio\nBanco: "+selected.label+"\nAndroid: "+Build.VERSION.RELEASE+
            "\nRecepción activa: "+store.enabled()+"\nRegistros detectados: "+n+"\nMensajes no reconocidos: "+store.unrecognized()+
            "\nÚltimo OCR reconocido: "+ocrParsed+"\nSin importes, referencias, números personales ni contenido de SMS.";
        Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report);startActivity(Intent.createChooser(send,"Compartir resultado"));
    }
    @Override public void onResume(){super.onResume();handler.post(refreshTask);}
    @Override public void onPause(){super.onPause();handler.removeCallbacks(refreshTask);}
    @Override public void onDestroy(){super.onDestroy();if(recognizer!=null)recognizer.close();}
}
