package ve.cobrolab.app;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.DocumentsContract;
import android.provider.Telephony;
import android.content.pm.ResolveInfo;
import android.content.pm.PackageManager;
import androidx.core.content.FileProvider;
import java.io.File;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.time.LocalDate;
import java.util.*;

public class MainActivity extends Activity {
    private static final int PICK_IMAGE=20, TAKE_PHOTO=21;
    private static final int INK=0xff162635, MUTED=0xff4a5d6c, TEAL=0xff075e54, BG=0xfff5f7f9, ORANGE=0xff895707;
    private LinearLayout root, resultRows;
    private EditText amount, reference, date, proofTime, receiverBank, originBank, payerPhone, manualSms;
    private TextView bankNote, verdict, ocrState, smsState, smsHint;
    private Spinner selector;
    private TextRecognizer recognizer;
    private BankEngine.Bank selected, imageBank;
    private boolean ocrParsed=false, demoMode=false, lastCompare=false, receiptBlocked=false, ocrBusy=false, pendingAutoCompare=false;
    private File pendingPhoto;
    private int imageSequence=0, cameraImageSequence=-1;
    private Dialog photoReviewDialog, whatsappChoiceDialog;
    private final java.util.concurrent.ExecutorService photoWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private android.content.SharedPreferences prefs;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);prefs=getSharedPreferences("perfil",MODE_PRIVATE);
        try{selected=BankEngine.Bank.valueOf(prefs.getString("bank","BDV"));}catch(Exception ex){selected=BankEngine.Bank.BDV;}
        // Migrate old configuration: only the merchant's receiving bank is kept.
        SharedPreferences.Editor migration=prefs.edit().putString("bank",selected.name());
        for(String key:prefs.getAll().keySet())if(key.startsWith("senders_"))migration.remove(key);
        migration.apply();
        recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        if(state!=null){String path=state.getString("pendingPhoto");if(path!=null){File f=new File(path);if(f.getParentFile()!=null&&f.getParentFile().equals(photoDirectory())&&f.getName().startsWith("proof-"))pendingPhoto=f;}
            try{imageBank=BankEngine.Bank.valueOf(state.getString("imageBank",""));}catch(Exception ignored){imageBank=selected;}}
        purgeOldPhotos();
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        scroll.setClipToPadding(true);
        if(Build.VERSION.SDK_INT>=30)scroll.setOnApplyWindowInsetsListener((view,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
        });
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(18),dp(15),dp(18),dp(24));scroll.addView(root);setContentView(scroll);scroll.requestApplyInsets();
        root.addView(txt("COBRO LAB  •  PRUEBA 0.13",12,TEAL,true));
        root.addView(txt("Compara tus pagos",29,INK,true));
        root.addView(txt("Fotografía o captura · OCR local",14,MUTED,false));
        LinearLayout c=card("1. Mi banco receptor");
        String[] names=Arrays.stream(BankEngine.Bank.values()).map(b->b.label).toArray(String[]::new);
        selector=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);selector.setAdapter(a);
        selector.setSelection(selected.ordinal());c.addView(selector,new LinearLayout.LayoutParams(-1,dp(52)));
        bankNote=txt("",13,MUTED,false);c.addView(bankNote);
        LinearLayout proof=card("2. Comprobante del cliente");
        Button photo=button("Tomar fotografía",true,()->capture());
        photo.setMinHeight(dp(54));
        proof.addView(photo);
        LinearLayout sources=new LinearLayout(this);sources.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams sourcesParams=new LinearLayout.LayoutParams(-1,-2);sourcesParams.topMargin=dp(7);
        Button gallery=button("Importar imagen",false,()->pick());
        Button whatsapp=button("Buscar imagen de WhatsApp",false,()->chooseWhatsApp());
        gallery.setMinHeight(dp(58));whatsapp.setMinHeight(dp(58));
        gallery.setSingleLine(false);whatsapp.setSingleLine(false);
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-1,1f);left.rightMargin=dp(5);
        LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,-1,1f);right.leftMargin=dp(5);
        sources.addView(gallery,left);sources.addView(whatsapp,right);proof.addView(sources,sourcesParams);
        TextView shareHint=txt("También puedes abrir WhatsApp o tu álbum, elegir la imagen y tocar Compartir → CobroLab. Los datos se extraen automáticamente.",13,MUTED,false);
        String shareText=shareHint.getText().toString();
        android.text.SpannableString emphasis=new android.text.SpannableString(shareText);
        String action="Compartir → CobroLab";
        int actionAt=shareText.indexOf(action);
        emphasis.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),actionAt,actionAt+action.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        shareHint.setText(emphasis);shareHint.setPadding(0,dp(9),0,dp(9));proof.addView(shareHint);
        ocrState=txt("Revisa los datos extraídos antes de comparar.",13,MUTED,false);proof.addView(ocrState);
        proof.addView(txt("Monto exacto (Bs.)",13,INK,true));amount=field("Ej. 1250,00",false);proof.addView(amount);
        proof.addView(txt("Referencia completa",13,INK,true));reference=field("Conserva los ceros iniciales",false);reference.setInputType(InputType.TYPE_CLASS_NUMBER);proof.addView(reference);
        proof.addView(txt("Fecha",13,INK,true));date=field("DD/MM/AAAA o AAAA-MM-DD",false);proof.addView(date);
        proof.addView(txt("Hora de la operación (si aparece)",13,INK,true));proofTime=field("HH:MM o 10:15 AM",false);proof.addView(proofTime);
        proof.addView(txt("Banco destino indicado en el comprobante (OCR)",13,INK,true));receiverBank=bankField("No identificado");proof.addView(receiverBank);
        proof.addView(txt("Banco desde el que pagó el cliente (informativo)",13,INK,true));originBank=bankField("No identificado");proof.addView(originBank);
        proof.addView(txt("Teléfono del pagador (solo comparación)",13,INK,true));payerPhone=field("Opcional · lo extrae el OCR",false);payerPhone.setInputType(InputType.TYPE_CLASS_PHONE);proof.addView(payerPhone);
        LinearLayout sms=card("3. Mensaje del banco");
        smsHint=txt("",14,MUTED,false);sms.addView(smsHint);
        sms.addView(button("Buscar SMS por referencia",true,()->searchSms()));
        sms.addView(button("Pegar los datos",false,()->pasteSelectedSms()));
        manualSms=field("Pega solo el mensaje del pago recibido",true);sms.addView(manualSms);
        smsState=txt("Esperando texto seleccionado por ti.",13,MUTED,false);sms.addView(smsState);
        sms.addView(button("Comparar",true,()->compare()));
        verdict=txt("Todavía no hay una comparación.",15,ORANGE,true);verdict.setPadding(dp(4),dp(12),dp(4),dp(3));sms.addView(verdict);
        resultRows=new LinearLayout(this);resultRows.setOrientation(LinearLayout.VERTICAL);sms.addView(resultRows);
        LinearLayout manual=card("Herramientas de prueba");
        manual.addView(button("Cargar ejemplo ficticio",false,()->demo()));
        manual.addView(button("Limpiar datos de la pantalla",false,()->clear()));
        manual.addView(button("Compartir diagnóstico sin datos bancarios",false,()->shareReport()));
        root.addView(txt("CobroLab no lee SMS ni notificaciones en segundo plano, no utiliza credenciales ni entrega productos. Una coincidencia de texto no prueba que el dinero haya llegado. Verifica los movimientos del banco.",12,MUTED,false));
        selector.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,View view,int pos,long id){
                BankEngine.Bank b=BankEngine.Bank.values()[pos];
                if(b!=selected){selected=b;prefs.edit().putString("bank",b.name()).apply();clear();updateProfile();}
            }
            @Override public void onNothingSelected(AdapterView<?> p){}
        });
        android.text.TextWatcher changes=new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                lastCompare=false;resultRows.removeAllViews();verdict.setText("Datos modificados. Presiona Comparar.");updateSmsHint();
            }
            @Override public void afterTextChanged(android.text.Editable e){}
        };
        for(EditText field:new EditText[]{amount,reference,date,proofTime,receiverBank,originBank,payerPhone})field.addTextChangedListener(changes);
        manualSms.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                lastCompare=false;resultRows.removeAllViews();verdict.setText("Mensaje modificado. Presiona Comparar.");smsState.setText("Texto seleccionado por ti, pendiente de análisis.");
            }
            @Override public void afterTextChanged(android.text.Editable e){}
        });
        updateProfile();receiveShared(getIntent());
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
        e.setInputType(InputType.TYPE_CLASS_TEXT|(multi?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));e.setMaxLines(multi?6:1);e.setMinHeight(dp(multi?110:48));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(4);p.bottomMargin=dp(9);e.setLayoutParams(p);return e;
    }
    private Button button(String text,boolean primary,Runnable action){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(14);b.setTextColor(primary?Color.WHITE:TEAL);b.setBackground(shape(primary?TEAL:0xffe6f0ed,0));b.setMinHeight(dp(48));b.setPadding(dp(12),dp(8),dp(12),dp(8));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(7);b.setLayoutParams(p);b.setOnClickListener(v->action.run());return b;
    }
    private EditText bankField(String hint){
        EditText e=field(hint,false);e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);e.setMaxLines(2);return e;
    }
    private void updateProfile(){
        bankNote.setText(selected==BankEngine.Bank.BANCARIBE?"Banco guardado automáticamente. Formato de SMS de Bancaribe aún experimental.":"Banco donde recibes tus pagos. Se guarda automáticamente.");
        updateSmsHint();
    }
    private File photoDirectory(){return new File(getCacheDir(),"receipt_camera");}
    private void purgeOldPhotos(){String pending=pendingPhoto==null?"":pendingPhoto.getAbsolutePath();File[] files=photoDirectory().listFiles();if(files!=null)for(File f:files)if(f.isFile()&&!f.getAbsolutePath().equals(pending)&&System.currentTimeMillis()-f.lastModified()>3600000L)f.delete();}
    private boolean isAppInstalled(String packageName){
        try{getPackageManager().getApplicationInfo(packageName,0);return true;}
        catch(PackageManager.NameNotFoundException|SecurityException e){return false;}
    }
    private void pick(){
        openImagePicker(null);
    }
    private void dismissWhatsAppChoice(){
        if(whatsappChoiceDialog!=null){whatsappChoiceDialog.dismiss();whatsappChoiceDialog=null;}
    }
    private void chooseWhatsApp(){
        boolean business=isAppInstalled("com.whatsapp.w4b"),regular=isAppInstalled("com.whatsapp");
        if(!business||!regular){pickWhatsApp(business);return;}
        // Preserve the single WhatsApp shortcut even when both editions are installed.
        dismissWhatsAppChoice();
        final Dialog dialog=new Dialog(this);
        whatsappChoiceDialog=dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(20),dp(19),dp(20),dp(19));
        panel.setBackground(shape(Color.WHITE,0xffdce4e9));
        panel.addView(txt("¿Dónde recibiste la imagen?",20,INK,true));
        panel.addView(button("WhatsApp",true,()->{dialog.dismiss();pickWhatsApp(false);}));
        panel.addView(button("WhatsApp Business",false,()->{dialog.dismiss();pickWhatsApp(true);}));
        panel.addView(button("Cancelar",false,()->dialog.dismiss()));
        dialog.setContentView(panel);dialog.setCancelable(true);
        dialog.setOnDismissListener(d->{if(whatsappChoiceDialog==dialog)whatsappChoiceDialog=null;});
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setDimAmount(.48f);
            window.setGravity(Gravity.CENTER);
        }
        dialog.show();
        if(window!=null)window.setLayout(Math.min(dp(420),Math.max(dp(240),getResources().getDisplayMetrics().widthPixels-dp(40))),-2);
    }
    private void pickWhatsApp(boolean business){
        // Public Android document picker. The target directory is only a navigation hint;
        // it does not grant CobroLab access to WhatsApp or to the whole directory.
        Uri start=DocumentsContract.buildDocumentUri("com.android.externalstorage.documents",
                ReceiptMediaLocation.primaryDocumentId(Build.VERSION.SDK_INT,business));
        openImagePicker(start);
    }
    private void openImagePicker(Uri initial){
        imageBank=selected;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);
        if(initial!=null)i.putExtra(DocumentsContract.EXTRA_INITIAL_URI,initial);
        try{startActivityForResult(i,PICK_IMAGE);}
        catch(ActivityNotFoundException|SecurityException e){
            if(initial!=null){
                // Device picker may not support the requested location. Use its normal image selection.
                openImagePicker(null);
            }else{
                ocrState.setText("No hay un selector de imágenes disponible. Puedes tomar una fotografía.");
            }
        }
    }
    private void capture(){
        imageBank=selected;
        try{
            File dir=photoDirectory();if(!dir.exists()&&!dir.mkdirs())throw new java.io.IOException("cache");
            if(pendingPhoto!=null)pendingPhoto.delete();
            pendingPhoto=File.createTempFile("proof-",".jpg",dir);
            Uri uri=FileProvider.getUriForFile(this,getPackageName()+".photos",pendingPhoto);
            Intent camera=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            camera.putExtra(MediaStore.EXTRA_OUTPUT,uri);
            camera.setClipData(ClipData.newRawUri("Comprobante",uri));
            camera.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(camera,TAKE_PHOTO);
        }catch(Exception e){if(pendingPhoto!=null)pendingPhoto.delete();pendingPhoto=null;ocrState.setText("No se pudo abrir la cámara. Puedes importar una imagen.");}
    }
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);if(pendingPhoto!=null)out.putString("pendingPhoto",pendingPhoto.getAbsolutePath());if(imageBank!=null)out.putString("imageBank",imageBank.name());}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==TAKE_PHOTO){
            File photo=pendingPhoto;pendingPhoto=null;
            if(photo==null)return;
            Uri uri=FileProvider.getUriForFile(this,getPackageName()+".photos",photo);
            revokeUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if(result!=RESULT_OK){photo.delete();ocrState.setText("Fotografía cancelada.");return;}
            if(!photo.exists()||photo.length()==0){photo.delete();clear();ocrState.setText("La cámara no guardó la foto. Inténtalo otra vez o importa una imagen.");showPhotoReview("No se guardó la fotografía","Vuelve a capturar el comprobante completo. También puedes importar una imagen.",false);return;}
            readImage(uri,photo);
        }else if(request==PICK_IMAGE&&result==RESULT_OK&&data!=null&&data.getData()!=null){readImage(data.getData(),null);}
    }
    private BankEngine.Receipt parseOcr(Text resultText){
        List<ReceiptLayout.Line> lines=new ArrayList<>();
        for(Text.TextBlock block:resultText.getTextBlocks())for(Text.Line line:block.getLines()){
            android.graphics.Rect bounds=line.getBoundingBox();
            lines.add(bounds==null?null:new ReceiptLayout.Line(line.getText(),bounds.left,bounds.top,bounds.right,bounds.bottom));
        }
        return BankEngine.parseReceiptLayout(resultText.getText(),lines);
    }
    private boolean readingCurrent(int request,BankEngine.Bank receiving){
        return request==imageSequence&&!isDestroyed()&&selected==receiving;
    }
    private void dismissPhotoReview(){
        if(photoReviewDialog!=null){photoReviewDialog.dismiss();photoReviewDialog=null;}
    }
    private void showPhotoReview(String title,String guidance,boolean canReview){
        if(isFinishing()||isDestroyed())return;
        dismissPhotoReview();
        final Dialog dialog=new Dialog(this);
        photoReviewDialog=dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(20),dp(19),dp(20),dp(19));
        panel.setBackground(shape(Color.WHITE,0xffdce4e9));
        panel.addView(txt("CobroLab",13,TEAL,true));
        TextView heading=txt(title,22,INK,true);heading.setPadding(0,dp(9),0,dp(9));panel.addView(heading);
        TextView detail=txt(guidance,15,MUTED,false);detail.setPadding(0,0,0,dp(10));panel.addView(detail);
        panel.addView(button("Tomar otra fotografía",true,()->{dialog.dismiss();capture();}));
        panel.addView(button(canReview?"Revisar datos":"Cerrar",false,()->dialog.dismiss()));
        ScrollView dialogScroll=new ScrollView(this);dialogScroll.setFillViewport(false);dialogScroll.setClipToPadding(true);
        dialogScroll.addView(panel,new ScrollView.LayoutParams(-1,-2));dialog.setContentView(dialogScroll);
        dialog.setCancelable(true);
        dialog.setOnDismissListener(d->{if(photoReviewDialog==dialog)photoReviewDialog=null;});
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setDimAmount(.48f);
            window.setGravity(Gravity.CENTER);
        }
        dialog.show();
        if(window!=null)window.setLayout(Math.min(dp(420),Math.max(dp(240),getResources().getDisplayMetrics().widthPixels-dp(40))),-2);
    }
    private void showRetake(BankEngine.Receipt r){
        String missing=r==null?"":"Falta por reconocer: "+String.join(", ",PhotoReview.missingEssentials(r))+".\n\n";
        showPhotoReview("Necesitamos una foto más clara",missing+"Acerca el teléfono, encuadra el comprobante completo y evita reflejos. Luego vuelve a tomar la fotografía.",r!=null);
    }
    private void finishReceipt(int request,BankEngine.Bank receiving,BankEngine.Receipt r,boolean retried,boolean conflict){
        if(!readingCurrent(request,receiving))return;
        ocrBusy=false;
        if(r==null){
            receiptBlocked=true;ocrState.setText("Comprobante no apto: texto no válido o posible operación rechazada/pendiente. Usa otra imagen.");
            verdict.setText("No se puede comparar este comprobante.");
            if(request==cameraImageSequence)showPhotoReview("Comprobante no apto","No se pudo interpretar un comprobante válido. Comprueba que la operación figure como exitosa. Si la imagen no es legible, acerca el teléfono y captura todo el comprobante.",false);
            return;
        }
        fillReceipt(r);ocrParsed=r.basic();
        String message=r.basic()?"OCR: datos esenciales extraídos. Revisa los campos; los ausentes quedan sin comparar.":"OCR parcial. Revisa o completa solamente datos visibles en el comprobante.";
        if(retried)message="Doble lectura automática. "+message;
        if(conflict)message="Lecturas diferentes: revisa los campos que quedaron vacíos. "+message;
        ocrState.setText(message);
        verdict.setText("Comprobante listo. Busca y pega el SMS para comparar automáticamente.");
        if(pendingAutoCompare){pendingAutoCompare=false;compareWhenReady();}
        if(PhotoReview.prompt(request==cameraImageSequence,r))showRetake(r);
    }
    private void imageFailed(int request,BankEngine.Bank receiving){
        if(!readingCurrent(request,receiving))return;
        ocrBusy=false;ocrState.setText("No se pudo leer la imagen. Repite la fotografía o importa otra.");
        verdict.setText("Falta un comprobante legible.");
        if(request==cameraImageSequence)showRetake(null);
    }
    private void retryPhoto(File photo,int request,BankEngine.Bank receiving,BankEngine.Receipt first){
        ocrState.setText("Mejorando el contraste de la foto y reintentando automáticamente…");
        try{
            photoWorker.execute(()->{
                android.graphics.Bitmap enhanced=null;
                try{enhanced=PhotoEnhancer.prepare(photo);}catch(Exception|OutOfMemoryError ignored){}
                finally{photo.delete();}
                final android.graphics.Bitmap bitmap=enhanced;
                runOnUiThread(()->{
                    if(!readingCurrent(request,receiving)){if(bitmap!=null)bitmap.recycle();return;}
                    if(bitmap==null){if(first==null)imageFailed(request,receiving);else finishReceipt(request,receiving,first,false,false);return;}
                    try{
                        recognizer.process(InputImage.fromBitmap(bitmap,0)).addOnSuccessListener(resultText->{
                            if(!readingCurrent(request,receiving))return;
                            BankEngine.Receipt second=parseOcr(resultText);
                            // A rejection in either reading blocks comparison; never overwrite it with another reading.
                            if(second==null){finishReceipt(request,receiving,null,true,false);return;}
                            ReceiptMerge.Result merged=ReceiptMerge.combine(first,second);
                            finishReceipt(request,receiving,merged.receipt,true,merged.conflict);
                        }).addOnFailureListener(err->{
                            if(first==null)imageFailed(request,receiving);else finishReceipt(request,receiving,first,false,false);
                        }).addOnCompleteListener(t->bitmap.recycle());
                    }catch(RuntimeException e){
                        bitmap.recycle();if(first==null)imageFailed(request,receiving);else finishReceipt(request,receiving,first,false,false);
                    }
                });
            });
        }catch(java.util.concurrent.RejectedExecutionException e){
            photo.delete();if(first==null)imageFailed(request,receiving);else finishReceipt(request,receiving,first,false,false);
        }
    }
    private void readImage(Uri uri,File temporary){
        dismissPhotoReview();dismissWhatsAppChoice();
        final int request=++imageSequence;
        cameraImageSequence=temporary!=null?request:-1;
        final BankEngine.Bank receiving=imageBank==null?selected:imageBank;
        // New transaction: do not reuse old SMS or fields.
        clearReceiptFields();manualSms.setText("");smsState.setText("Esperando texto seleccionado por ti.");
        pendingAutoCompare=false;ocrParsed=false;demoMode=false;lastCompare=false;receiptBlocked=false;ocrBusy=true;
        resultRows.removeAllViews();verdict.setText("Leyendo el comprobante…");ocrState.setText("Reconociendo texto en el dispositivo…");
        try{
            InputImage img=InputImage.fromFilePath(this,uri);
            recognizer.process(img).addOnSuccessListener(resultText->{
                if(!readingCurrent(request,receiving)){if(temporary!=null)temporary.delete();return;}
                BankEngine.Receipt first=parseOcr(resultText);
                if(temporary!=null&&first!=null&&!ReceiptMerge.complete(first)){
                    retryPhoto(temporary,request,receiving,first);
                }else{
                    if(temporary!=null)temporary.delete();
                    finishReceipt(request,receiving,first,false,false);
                }
            }).addOnFailureListener(err->{
                if(!readingCurrent(request,receiving)){if(temporary!=null)temporary.delete();return;}
                if(temporary!=null)retryPhoto(temporary,request,receiving,null);else imageFailed(request,receiving);
            });
        }catch(Exception|OutOfMemoryError e){
            if(temporary!=null&&readingCurrent(request,receiving))retryPhoto(temporary,request,receiving,null);
            else{if(temporary!=null)temporary.delete();imageFailed(request,receiving);}
        }
    }
    private void clearReceiptFields(){if(amount!=null)for(EditText f:new EditText[]{amount,reference,date,proofTime,receiverBank,originBank,payerPhone})f.setText("");}
    private void fillReceipt(BankEngine.Receipt r){amount.setText(r.amount());reference.setText(r.reference==null?"":r.reference);date.setText(r.date==null?"":r.date);proofTime.setText(r.time==null?"":r.time);receiverBank.setText(r.receiver==null?"":r.receiver);originBank.setText(r.origin==null?"":r.origin);payerPhone.setText(r.payerPhone==null?"":r.payerPhone);}
    private void clear(){
        dismissPhotoReview();dismissWhatsAppChoice();cameraImageSequence=-1;
        imageSequence++;ocrBusy=false;receiptBlocked=false;ocrParsed=false;demoMode=false;lastCompare=false;pendingAutoCompare=false;
        clearReceiptFields();if(manualSms!=null)manualSms.setText("");resultRows.removeAllViews();
        ocrState.setText("Revisa los datos extraídos antes de comparar.");
        smsState.setText("Esperando texto seleccionado por ti.");verdict.setText("Todavía no hay una comparación.");
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);receiveShared(intent);}
    private void updateSmsHint(){
        if(smsHint==null||reference==null)return;
        String ref=BankEngine.searchReference(reference.getText().toString());
        smsHint.setText(ref==null?"Primero toma, importa o comparte una fotografía para obtener la referencia.":
            "Referencia: "+ref+"\nBusca el aviso de pago recibido en "+selected.label+". Copia solo ese SMS y pégalo aquí, o compártelo con CobroLab. La comparación es automática. Nunca copies códigos de seguridad.");
    }
    private void searchSms(){
        String ref=BankEngine.searchReference(reference.getText().toString());
        if(ref==null){smsState.setText("Primero toma la foto o importa el comprobante y revisa la referencia completa.");return;}
        // Clear any previous SMS so an old imported message is never mistaken for a new search result.
        manualSms.setText("");lastCompare=false;demoMode=false;pendingAutoCompare=false;
        // Explicit button action prepares only the search reference, not SMS data. It enables the fallback
        // when the user's messaging app does not expose a compatible search action or ignores the query.
        try{
            ClipboardManager clipboard=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
            if(clipboard!=null){ClipData clip=ClipData.newPlainText("Referencia para buscar",ref);
                if(Build.VERSION.SDK_INT>=33){PersistableBundle meta=new PersistableBundle();meta.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);clip.getDescription().setExtras(meta);}
                clipboard.setPrimaryClip(clip);
            }
        }catch(SecurityException ignored){}
        String pkg=null;
        try{pkg=Telephony.Sms.getDefaultSmsPackage(this);}catch(SecurityException ignored){}
        // Neither the app nor the provider reads SMS: the default messaging app performs its own search.
        if(pkg!=null&&(launchMessagingSearch(pkg,Intent.ACTION_SEARCH,ref)||launchMessagingSearch(pkg,"com.google.android.gms.actions.SEARCH_ACTION",ref))){
            smsState.setText("Consulta enviada a Mensajes. Si no se abrió la búsqueda, pega la referencia preparada en la lupa. Después copia el SMS y vuelve.");
            Toast.makeText(this,"Si no ves resultados, pega la referencia en la lupa de Mensajes.",Toast.LENGTH_LONG).show();return;
        }
        smsState.setText("Búsqueda directa no disponible en esta app de Mensajes. Referencia preparada: pégala en la lupa, copia el SMS y vuelve.");
        Toast.makeText(this,"Pega la referencia en la lupa de Mensajes. Luego copia el SMS del pago.",Toast.LENGTH_LONG).show();
        openMessages(pkg);
    }
    private boolean launchMessagingSearch(String pkg,String action,String query){
        Intent i=new Intent(action).setPackage(pkg).putExtra(SearchManager.QUERY,query);
        try{
            ResolveInfo target=getPackageManager().resolveActivity(i,PackageManager.MATCH_DEFAULT_ONLY);
            if(target==null||target.activityInfo==null||!target.activityInfo.exported||!pkg.equals(target.activityInfo.packageName))return false;
            startActivity(i);return true;
        }catch(ActivityNotFoundException|SecurityException e){return false;}
    }
    private void openMessages(String pkg){
        // Only launch the installed messaging user interface. No inbox query, overlay or accessibility.
        try{
            Intent launch=pkg==null?null:getPackageManager().getLaunchIntentForPackage(pkg);
            if(launch==null)launch=Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,Intent.CATEGORY_APP_MESSAGING);
            startActivity(launch);
        }catch(ActivityNotFoundException|SecurityException e){
            Toast.makeText(this,"Abre Mensajes desde el teléfono, pega la referencia en su buscador y copia el SMS.",Toast.LENGTH_LONG).show();
        }
    }
    private void pasteSelectedSms(){
        // Clipboard access is limited to this explicit user action while the app is in the foreground.
        ClipboardManager clipboard=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip=clipboard==null?null:clipboard.getPrimaryClip();
        if(clip==null||clip.getItemCount()!=1){rejectImport("No hay un mensaje de texto único copiado. Abre Mensajes y copia el aviso del pago.");return;}
        CharSequence value=clip.getItemAt(0).getText();
        importSelectedSms(value);
    }
    private void receiveShared(Intent intent){
        if(intent==null||!Intent.ACTION_SEND.equals(intent.getAction()))return;
        String mime=intent.getType();
        // Consume once: do not replay a share after activity recreation.
        setIntent(new Intent(this,MainActivity.class));
        if(mime!=null&&mime.startsWith("image/")){
            receiveSharedImage(intent);
        }else if("text/plain".equals(mime)){
            try{importSelectedSms(intent.getCharSequenceExtra(Intent.EXTRA_TEXT));}
            catch(RuntimeException e){rejectImport("No se pudo leer el texto compartido.");}
        }
    }
    private void receiveSharedImage(Intent intent){
        Uri uri=null;
        try{
            ClipData clip=intent.getClipData();
            if(clip!=null&&clip.getItemCount()>1){rejectSharedImage();return;}
            if(Build.VERSION.SDK_INT>=33)uri=intent.getParcelableExtra(Intent.EXTRA_STREAM,Uri.class);
            else{Object extra=intent.getParcelableExtra(Intent.EXTRA_STREAM);if(extra instanceof Uri)uri=(Uri)extra;}
            Uri clipUri=clip!=null&&clip.getItemCount()==1?clip.getItemAt(0).getUri():null;
            if(uri==null)uri=clipUri;
            else if(clipUri!=null&&!uri.equals(clipUri)){rejectSharedImage();return;}
            // Use only the selected content URI, never a path, URL or share caption.
            if(uri==null||!"content".equals(uri.getScheme())||uri.getAuthority()==null){rejectSharedImage();return;}
        }catch(RuntimeException e){rejectSharedImage();return;}
        clear();imageBank=selected;
        readImage(uri,null);
        Toast.makeText(this,"Imagen compartida recibida. Leyendo comprobante…",Toast.LENGTH_SHORT).show();
    }
    private void rejectSharedImage(){
        clear();receiptBlocked=true;
        ocrState.setText("No se recibió una imagen única compatible. Abre una foto y compártela con CobroLab.");
        verdict.setText("Falta un comprobante válido.");
    }
    private void rejectImport(String reason){
        manualSms.setText("");demoMode=false;lastCompare=false;pendingAutoCompare=false;
        smsState.setText(reason);verdict.setText("No hay un mensaje válido para comparar.");
    }
    private void importSelectedSms(CharSequence chosen){
        if(chosen==null||chosen.length()==0||chosen.length()>800){
            rejectImport("Texto vacío o demasiado largo. Copia solamente el SMS de un pago recibido.");return;
        }
        String value=chosen.toString();
        if(BankEngine.parseIncoming(selected,value)==null){
            for(BankEngine.Bank b:BankEngine.Bank.values()){
                if(b!=selected&&BankEngine.parseIncoming(b,value)!=null){
                    rejectImport("Este aviso corresponde a "+b.label+", no al banco seleccionado. Revisa el banco y vuelve a pegar el mensaje.");return;
                }
            }
            rejectImport("El texto no corresponde a un aviso de pago válido reconocido. No se guardó ni se mostró.");return;
        }
        manualSms.setText(value);demoMode=false;lastCompare=false;
        analyze();compareWhenReady();
    }
    private void compareWhenReady(){
        if(ocrBusy){pendingAutoCompare=true;verdict.setText("Mensaje listo. Se comparará al terminar el OCR.");return;}
        BankEngine.Receipt receipt=BankEngine.enteredDetails(amount.getText().toString(),reference.getText().toString(),date.getText().toString(),proofTime.getText().toString(),receiverBank.getText().toString(),originBank.getText().toString(),payerPhone.getText().toString());
        if(!receiptBlocked&&receipt.basic()){compare();return;}
        verdict.setText(receiptBlocked?"Comprobante no apto. Selecciona otra imagen.":"Mensaje preparado. Revisa los datos esenciales del comprobante y presiona Comparar.");
    }
    private BankEngine.Payment analyze(){
        BankEngine.Payment p=BankEngine.parseIncoming(selected,manualSms.getText().toString());
        if(p==null){smsState.setText("Formato no reconocido como pago recibido. No confirmado.");return null;}
        smsState.setText("Texto reconocido: Bs. "+p.amount()+" · Ref. ••••"+p.reference.substring(Math.max(0,p.reference.length()-4))+" · "+p.date+" "+p.time);
        return p;
    }
    private String present(String value,boolean maskPhone){
        if(value==null)return "No consta";
        if(maskPhone&&value.indexOf('*')>=0)return value;
        if(maskPhone&&value.length()>=4)return "••••"+value.substring(value.length()-4);
        return value;
    }
    private void compare(){
        lastCompare=false;resultRows.removeAllViews();
        if(ocrBusy){verdict.setText("Espera a que termine el OCR.");return;}
        if(receiptBlocked){verdict.setText("Comprobante no apto. Selecciona otra imagen.");return;}
        BankEngine.Receipt receipt=BankEngine.enteredDetails(amount.getText().toString(),reference.getText().toString(),date.getText().toString(),proofTime.getText().toString(),receiverBank.getText().toString(),originBank.getText().toString(),payerPhone.getText().toString());
        BankEngine.Payment sms=analyze();
        if(sms==null){verdict.setText("No hay mensaje de pago reconocido para comparar.");return;}
        BankEngine.Comparison comparison=BankEngine.compareDetails(receipt,sms);
        for(BankEngine.Check check:comparison.checks){
            boolean phone=check.label.equals("Teléfono del pagador");
            int color=check.status==BankEngine.Status.MATCH?TEAL:check.status==BankEngine.Status.DIFFERENT?0xffa83232:ORANGE;
            String status=check.status==BankEngine.Status.MATCH?"Coincide":check.status==BankEngine.Status.DIFFERENT?"No coincide":check.status==BankEngine.Status.PARTIAL?"Coincidencia parcial":"No comparable";
            LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);row.setPadding(dp(9),dp(8),dp(9),dp(8));row.setBackground(shape(BG,0xffdce4e9));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(5);resultRows.addView(row,lp);
            row.addView(txt(check.label+" · "+status,14,color,true));
            row.addView(txt("Comprobante: "+present(check.receipt,phone)+"\nSMS: "+present(check.sms,phone),13,MUTED,false));
        }
        resultRows.addView(txt("Banco del pagador (orientativo): "+present(receipt.origin,false)+". No debe coincidir necesariamente con tu banco.",13,MUTED,false));
        lastCompare=comparison.allMatch();
        String summary=comparison.different()?"Hay diferencias: revisa los datos.":!comparison.basicMatches()?"Resultado no concluyente: faltan datos esenciales.":comparison.allMatch()?"Todos los criterios comparables coinciden.":"Monto, fecha y referencia coinciden; hay criterios parciales o no comparables.";
        verdict.setText((demoMode?"SIMULACIÓN: ":"")+summary+" La coincidencia no confirma un abono ni autentica el remitente. Verifica los movimientos del banco.");
    }
    private void demo(){
        clear();String d=LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        String r="000000123456",m="125,50",text="";
        switch(selected){
            case BDV:text="Recibiste un PagomovilBDV por Bs. "+m+" del 0400-0000000 Ref: "+r+" en fecha: "+d+" hora: 10:15";break;
            case BANESCO:text="BANESCO REGISTRO: Pago recibido a traves de Pago Movil por Bs.125.50 el "+d+"; 10:15 REF "+r;break;
            case MERCANTIL:text="Mercantil informa, ha recibido un Tpago por Bs. "+m+" desde el celular 04000000000. Numero de referencia: "+r+", el "+d+" a las 10:15 AM";break;
            case BANCARIBE:text="Bancaribe Mi Pago: pago recibido por Bs. "+m+". Referencia: "+r+" el "+d+" 10:15";break;
        }
        manualSms.setText(text);BankEngine.Payment p=BankEngine.parseIncoming(selected,text);if(p!=null){amount.setText(p.amount());reference.setText(p.reference);date.setText(p.date);proofTime.setText(p.time);receiverBank.setText(selected.label);originBank.setText(selected==BankEngine.Bank.BANESCO?"Mercantil":"Banesco");payerPhone.setText(p.payerPhone==null?"":p.payerPhone);}
        demoMode=true;verdict.setText("Ejemplo ficticio preparado. Presiona Comparar.");
    }
    private void shareReport(){
        String report="CobroLab 0.13.0 — diagnóstico de importación voluntaria\nBanco: "+selected.label+"\nAndroid: "+Build.VERSION.RELEASE+
            "\nOCR reconocido: "+ocrParsed+"\nFormato SMS reconocido: "+(BankEngine.parseIncoming(selected,manualSms.getText().toString())!=null)+"\nCoincidencia anterior: "+lastCompare+
            "\nModo ficticio: "+demoMode+"\nSin importes, referencias, números personales ni contenido de SMS.";
        Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report);startActivity(Intent.createChooser(send,"Compartir resultado"));
    }
    @Override public void onDestroy(){dismissPhotoReview();dismissWhatsAppChoice();super.onDestroy();if(isFinishing()&&pendingPhoto!=null)pendingPhoto.delete();photoWorker.shutdown();if(recognizer!=null)recognizer.close();}
}
