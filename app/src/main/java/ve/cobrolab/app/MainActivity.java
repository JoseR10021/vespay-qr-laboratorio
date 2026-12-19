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
    private LinearLayout root, resultRows, proofFields, bankStep, proofStep, smsStep, toolsStep, toolsContent;
    private ScrollView pageScroll;
    private TextView stepLabel;
    private Button reviewProofButton, imageStepButton, imageResultButton, detailsButton, continueSmsButton, searchButton, pasteButton;
    private int currentStep=1;
    private boolean proofExpanded=false, detailsExpanded=false;
    private android.graphics.Bitmap receiptPreview;
    private BankEngine.Comparison comparisonSnapshot;
    private BankEngine.Receipt comparedReceipt;
    private Dialog viewerDialog, zoomDialog;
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
        ScrollView scroll=new ScrollView(this);pageScroll=scroll;scroll.setFillViewport(true);scroll.setBackgroundColor(BG);
        scroll.setClipToPadding(true);
        if(Build.VERSION.SDK_INT>=30)scroll.setOnApplyWindowInsetsListener((view,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
        });
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(18),dp(15),dp(18),dp(24));scroll.addView(root);setContentView(scroll);scroll.requestApplyInsets();
        root.addView(txt("COBRO LAB  •  PRUEBA 0.15",12,TEAL,true));
        root.addView(txt("Compara tus pagos",29,INK,true));
        stepLabel=txt("",14,TEAL,true);stepLabel.setPadding(0,dp(8),0,0);root.addView(stepLabel);
        LinearLayout c=card("Banco receptor");bankStep=c;
        c.addView(txt("El banco en el cual vas a recibir es:",15,MUTED,false));
        String[] names=Arrays.stream(BankEngine.Bank.values()).map(b->b.label).toArray(String[]::new);
        selector=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);selector.setAdapter(a);
        selector.setSelection(selected.ordinal());c.addView(selector,new LinearLayout.LayoutParams(-1,dp(52)));
        bankNote=txt("",13,MUTED,false);c.addView(bankNote);
        c.addView(button("Continuar",true,()->showStep(2)));
        LinearLayout proof=card("Comprobante del cliente");proofStep=proof;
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
        ocrState=txt("Selecciona o fotografía el comprobante.",13,MUTED,false);proof.addView(ocrState);
        imageStepButton=button("Ver comprobante",false,()->showViewer());proof.addView(imageStepButton);
        reviewProofButton=button("Revisar datos del comprobante",false,()->setProofExpanded(!proofExpanded));proof.addView(reviewProofButton);
        proofFields=new LinearLayout(this);proofFields.setOrientation(LinearLayout.VERTICAL);proof.addView(proofFields);
        proofFields.addView(txt("Monto exacto (Bs.)",13,INK,true));amount=field("Ej. 1250,00",false);proofFields.addView(amount);
        proofFields.addView(txt("Referencia completa",13,INK,true));reference=field("Conserva los ceros iniciales",false);reference.setInputType(InputType.TYPE_CLASS_NUMBER);proofFields.addView(reference);
        proofFields.addView(txt("Fecha",13,INK,true));date=field("DD/MM/AAAA o AAAA-MM-DD",false);proofFields.addView(date);
        proofFields.addView(txt("Hora de la operación (si aparece)",13,INK,true));proofTime=field("HH:MM o 10:15 AM",false);proofFields.addView(proofTime);
        proofFields.addView(txt("Banco destino indicado en el comprobante (OCR)",13,INK,true));receiverBank=bankField("No identificado");proofFields.addView(receiverBank);
        proofFields.addView(txt("Banco desde el que pagó el cliente (informativo)",13,INK,true));originBank=bankField("No identificado");proofFields.addView(originBank);
        proofFields.addView(txt("Teléfono del pagador (solo comparación)",13,INK,true));payerPhone=field("Opcional · lo extrae el OCR",false);payerPhone.setInputType(InputType.TYPE_CLASS_PHONE);proofFields.addView(payerPhone);
        continueSmsButton=button("Continuar al paso 3",true,()->goToSmsStep());proof.addView(continueSmsButton);
        proof.addView(button("Volver al banco receptor",false,()->showStep(1)));
        LinearLayout sms=card("Mensaje del banco");smsStep=sms;
        smsHint=txt("",14,MUTED,false);sms.addView(smsHint);
        searchButton=button("Buscar SMS por referencia",true,()->searchSms());sms.addView(searchButton);
        pasteButton=button("Pegar mensaje copiado",false,()->pasteSelectedSms());sms.addView(pasteButton);
        manualSms=field("Pega solo el mensaje del pago recibido",true);
        manualSms.setVisibility(View.GONE);
        Button smsTextToggle=button("Ver o editar mensaje",false,()->{
            boolean visible=manualSms.getVisibility()!=View.VISIBLE;manualSms.setVisibility(visible?View.VISIBLE:View.GONE);
        });sms.addView(smsTextToggle);sms.addView(manualSms);
        smsState=txt("Esperando texto seleccionado por ti.",13,MUTED,false);sms.addView(smsState);
        sms.addView(button("Comparar o volver a comparar",false,()->compare()));
        verdict=txt("Todavía no hay una comparación.",15,ORANGE,true);verdict.setPadding(dp(4),dp(12),dp(4),dp(3));sms.addView(verdict);
        detailsButton=button("Ver detalle de comparación",false,()->setDetailsExpanded(!detailsExpanded));sms.addView(detailsButton);
        imageResultButton=button("Ver comprobante y comparación",false,()->showViewer());sms.addView(imageResultButton);
        resultRows=new LinearLayout(this);resultRows.setOrientation(LinearLayout.VERTICAL);sms.addView(resultRows);
        sms.addView(button("Volver al comprobante",false,()->showStep(2)));
        sms.addView(button("Nueva comparación",true,()->{clear();showStep(1);}));
        LinearLayout manual=card("Herramientas de prueba");toolsStep=manual;
        toolsContent=new LinearLayout(this);toolsContent.setOrientation(LinearLayout.VERTICAL);
        toolsContent.setVisibility(View.GONE);
        Button toolsToggle=button("Mostrar opciones",false,()->{
            boolean visible=toolsContent.getVisibility()!=View.VISIBLE;toolsContent.setVisibility(visible?View.VISIBLE:View.GONE);
            ((Button)toolsStep.getChildAt(1)).setText(visible?"Ocultar opciones":"Mostrar opciones");
        });manual.addView(toolsToggle);manual.addView(toolsContent);
        toolsContent.addView(button("Cargar ejemplo ficticio",false,()->demo()));
        toolsContent.addView(button("Limpiar datos de la pantalla",false,()->{clear();showStep(1);}));
        toolsContent.addView(button("Compartir diagnóstico sin datos bancarios",false,()->shareReport()));
        sms.addView(txt("La coincidencia no confirma un abono. Verifica los movimientos del banco. CobroLab no lee SMS en segundo plano.",12,MUTED,false));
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
                invalidateComparison();verdict.setText("Datos modificados. Presiona Comparar.");updateSmsHint();
            }
            @Override public void afterTextChanged(android.text.Editable e){}
        };
        for(EditText field:new EditText[]{amount,reference,date,proofTime,receiverBank,originBank,payerPhone})field.addTextChangedListener(changes);
        manualSms.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                invalidateComparison();verdict.setText("Mensaje modificado. Presiona Comparar.");smsState.setText("Texto seleccionado por ti, pendiente de análisis.");
            }
            @Override public void afterTextChanged(android.text.Editable e){}
        });
        updateProfile();searchActionState(false);setProofExpanded(false);refreshViewerButtons();showStep(1);receiveShared(getIntent());
    }
    private void showStep(int step){
        currentStep=step;
        bankStep.setVisibility(step==1?View.VISIBLE:View.GONE);
        toolsStep.setVisibility(step==1?View.VISIBLE:View.GONE);
        proofStep.setVisibility(step==2?View.VISIBLE:View.GONE);
        smsStep.setVisibility(step==3?View.VISIBLE:View.GONE);
        stepLabel.setText("Paso "+step+" de 3");
        refreshViewerButtons();
        pageScroll.post(()->pageScroll.scrollTo(0,0));
    }
    private void setProofExpanded(boolean show){
        proofExpanded=show;
        if(proofFields!=null)proofFields.setVisibility(show?View.VISIBLE:View.GONE);
        if(reviewProofButton!=null)reviewProofButton.setText(show?"Ocultar datos del comprobante":"Revisar datos del comprobante");
    }
    private void setDetailsExpanded(boolean show){
        detailsExpanded=show&&comparisonSnapshot!=null;
        if(resultRows!=null)resultRows.setVisibility(detailsExpanded?View.VISIBLE:View.GONE);
        if(detailsButton!=null)detailsButton.setText(detailsExpanded?"Ocultar detalle de comparación":"Ver detalle de comparación");
    }
    private void refreshViewerButtons(){
        boolean hasImage=receiptPreview!=null;
        if(imageStepButton!=null)imageStepButton.setVisibility(hasImage?View.VISIBLE:View.GONE);
        if(imageResultButton!=null){
            imageResultButton.setVisibility(hasImage?View.VISIBLE:View.GONE);
            imageResultButton.setText(comparisonSnapshot!=null?"Ver comprobante y comparación":"Ver comprobante");
        }
        if(detailsButton!=null)detailsButton.setVisibility(comparisonSnapshot!=null?View.VISIBLE:View.GONE);
        if(continueSmsButton!=null)continueSmsButton.setEnabled(!ocrBusy&&!receiptBlocked);
    }
    private void invalidateComparison(){
        lastCompare=false;comparisonSnapshot=null;comparedReceipt=null;
        if(resultRows!=null)resultRows.removeAllViews();setDetailsExpanded(false);refreshViewerButtons();dismissViewer();
    }
    private void goToSmsStep(){
        if(ocrBusy){ocrState.setText("Espera a que termine el OCR.");return;}
        if(receiptBlocked||BankEngine.searchReference(reference.getText().toString())==null){
            setProofExpanded(true);ocrState.setText("Revisa la referencia completa del comprobante antes de continuar.");return;
        }
        showStep(3);
        if(manualSms.getText().length()!=0)compareWhenReady();
    }
    private void searchActionState(boolean alreadySearched){
        if(searchButton==null||pasteButton==null)return;
        searchButton.setText(alreadySearched?"Buscar SMS nuevamente":"Buscar SMS por referencia");
        searchButton.setTextColor(alreadySearched?TEAL:Color.WHITE);
        searchButton.setBackground(shape(alreadySearched?0xffe6f0ed:TEAL,0));
        pasteButton.setTextColor(alreadySearched?Color.WHITE:TEAL);
        pasteButton.setBackground(shape(alreadySearched?TEAL:0xffe6f0ed,0));
    }
    @Override public void onBackPressed(){
        if(currentStep>1){showStep(currentStep-1);return;}
        super.onBackPressed();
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
            if(!photo.exists()||photo.length()==0){photo.delete();clear();showStep(2);ocrState.setText("La cámara no guardó la foto. Inténtalo otra vez o importa una imagen.");showPhotoReview("No se guardó la fotografía","Vuelve a capturar el comprobante completo. También puedes importar una imagen.",false);return;}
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
            receiptBlocked=true;refreshViewerButtons();if(currentStep!=1)showStep(2);ocrState.setText("Comprobante no apto: texto no válido o posible operación rechazada/pendiente. Usa otra imagen.");
            verdict.setText("No se puede comparar este comprobante.");
            if(currentStep==2&&request==cameraImageSequence)showPhotoReview("Comprobante no apto","No se pudo interpretar un comprobante válido. Comprueba que la operación figure como exitosa. Si la imagen no es legible, acerca el teléfono y captura todo el comprobante.",false);
            return;
        }
        fillReceipt(r);ocrParsed=r.basic();
        String message=r.basic()?"OCR: datos esenciales extraídos. Revisa los campos; los ausentes quedan sin comparar.":"OCR parcial. Revisa o completa solamente datos visibles en el comprobante.";
        if(retried)message="Doble lectura automática. "+message;
        if(conflict)message="Lecturas diferentes: revisa los campos que quedaron vacíos. "+message;
        ocrState.setText(message);
        verdict.setText("Comprobante listo. Busca y pega el SMS para comparar automáticamente.");
        refreshViewerButtons();
        if(pendingAutoCompare){pendingAutoCompare=false;showStep(3);compareWhenReady();}
        else if(r.basic()&&currentStep==2){showStep(3);smsState.setText("Comprobante listo. Pulsa Buscar SMS por referencia para abrir Mensajes.");}
        else if(!r.basic()&&currentStep!=1){showStep(2);setProofExpanded(true);}
        if(currentStep==2&&PhotoReview.prompt(request==cameraImageSequence,r))showRetake(r);
    }
    private void imageFailed(int request,BankEngine.Bank receiving){
        if(!readingCurrent(request,receiving))return;
        ocrBusy=false;refreshViewerButtons();if(currentStep!=1)showStep(2);ocrState.setText("No se pudo leer la imagen. Repite la fotografía o importa otra.");
        verdict.setText("Falta un comprobante legible.");
        if(currentStep==2&&request==cameraImageSequence)showRetake(null);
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
        clearReceiptFields();manualSms.setText("");manualSms.setVisibility(View.GONE);smsState.setText("Esperando texto seleccionado por ti.");
        pendingAutoCompare=false;ocrParsed=false;demoMode=false;lastCompare=false;receiptBlocked=false;ocrBusy=true;
        searchActionState(false);forgetPreview();invalidateComparison();setProofExpanded(false);showStep(2);
        verdict.setText("Leyendo el comprobante…");ocrState.setText("Reconociendo texto en el dispositivo…");
        try{
            photoWorker.execute(()->{
                android.graphics.Bitmap loaded=null;
                try{loaded=ReceiptPreview.load(this,uri);}catch(Exception|OutOfMemoryError ignored){}
                final android.graphics.Bitmap preview=loaded;
                runOnUiThread(()->{
                    if(!readingCurrent(request,receiving)){if(preview!=null)preview.recycle();if(temporary!=null)temporary.delete();return;}
                    receiptPreview=preview;refreshViewerButtons();
                    startImageOcr(uri,temporary,request,receiving);
                });
            });
        }catch(java.util.concurrent.RejectedExecutionException e){if(temporary!=null)temporary.delete();imageFailed(request,receiving);}
    }
    private void startImageOcr(Uri uri,File temporary,int request,BankEngine.Bank receiving){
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
        dismissPhotoReview();dismissWhatsAppChoice();forgetPreview();searchActionState(false);cameraImageSequence=-1;
        imageSequence++;ocrBusy=false;receiptBlocked=false;ocrParsed=false;demoMode=false;lastCompare=false;pendingAutoCompare=false;
        clearReceiptFields();if(manualSms!=null){manualSms.setText("");manualSms.setVisibility(View.GONE);}invalidateComparison();setProofExpanded(false);
        ocrState.setText("Selecciona o fotografía el comprobante.");
        smsState.setText("Esperando texto seleccionado por ti.");verdict.setText("Todavía no hay una comparación.");
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);receiveShared(intent);}
    private void updateSmsHint(){
        if(smsHint==null||reference==null)return;
        String ref=BankEngine.searchReference(reference.getText().toString());
        smsHint.setText(ref==null?"Primero toma, importa o comparte una fotografía para obtener la referencia.":
            "Referencia: "+ref+"\nBanco receptor: "+selected.label+"\nSelecciona el SMS recibido. Cópialo y pégalo aquí, o compártelo con CobroLab. La comparación es automática. Nunca copies códigos de seguridad.");
    }
    private void searchSms(){
        String ref=BankEngine.searchReference(reference.getText().toString());
        if(ref==null){smsState.setText("Primero toma la foto o importa el comprobante y revisa la referencia completa.");return;}
        if(!ReceiptSearchGate.canOpen(currentStep,ocrBusy,receiptBlocked,ref)){smsState.setText("Espera un comprobante legible y pulsa Buscar SMS en el paso 3.");return;}
        searchActionState(true);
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
            smsState.setText("Búsqueda abierta en Mensajes. Si encuentras el aviso, cópialo o compártelo con CobroLab. Si no hay resultados, vuelve y revisa la referencia.");return;
        }
        smsState.setText("Búsqueda directa no disponible en esta app de Mensajes. Referencia preparada: pégala en la lupa, copia el SMS y vuelve.");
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
    }
    private void rejectSharedImage(){
        clear();receiptBlocked=true;showStep(2);
        ocrState.setText("No se recibió una imagen única compatible. Abre una foto y compártela con CobroLab.");
        verdict.setText("Falta un comprobante válido.");
    }
    private void rejectImport(String reason){
        showStep(3);
        manualSms.setText("");demoMode=false;lastCompare=false;pendingAutoCompare=false;
        smsState.setText(reason);verdict.setText("No hay un mensaje válido para comparar.");
    }
    private void importSelectedSms(CharSequence chosen){
        showStep(3);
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
        searchActionState(true);analyze();compareWhenReady();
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
        invalidateComparison();
        if(ocrBusy){verdict.setText("Espera a que termine el OCR.");return;}
        if(receiptBlocked){verdict.setText("Comprobante no apto. Selecciona otra imagen.");return;}
        BankEngine.Receipt receipt=BankEngine.enteredDetails(amount.getText().toString(),reference.getText().toString(),date.getText().toString(),proofTime.getText().toString(),receiverBank.getText().toString(),originBank.getText().toString(),payerPhone.getText().toString());
        BankEngine.Payment sms=analyze();
        if(sms==null){verdict.setText("No hay mensaje de pago reconocido para comparar.");return;}
        BankEngine.Comparison comparison=BankEngine.compareDetails(receipt,sms);
        comparisonSnapshot=comparison;comparedReceipt=receipt;
        renderComparison(resultRows,receipt,comparison);
        setDetailsExpanded(false);refreshViewerButtons();showStep(3);
        lastCompare=comparison.allMatch();
        String summary=comparison.different()?"Hay diferencias: revisa los datos.":!comparison.basicMatches()?"Resultado no concluyente: faltan datos esenciales.":comparison.allMatch()?"Todos los criterios comparables coinciden.":"Monto, fecha y referencia coinciden; hay criterios parciales o no comparables.";
        verdict.setText((demoMode?"SIMULACIÓN: ":"")+summary+" La coincidencia no confirma un abono ni autentica el remitente. Verifica los movimientos del banco.");
    }
    private void dismissViewer(){
        if(zoomDialog!=null){zoomDialog.dismiss();zoomDialog=null;}
        if(viewerDialog!=null){viewerDialog.dismiss();viewerDialog=null;}
    }
    private void forgetPreview(){
        dismissViewer();receiptPreview=null;refreshViewerButtons();
    }
    private void showViewer(){
        if(receiptPreview==null||isFinishing()||isDestroyed())return;
        dismissViewer();
        final Dialog dialog=new Dialog(this);
        viewerDialog=dialog;dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16),dp(12),dp(16),dp(12));panel.setBackgroundColor(BG);
        LinearLayout header=new LinearLayout(this);header.setOrientation(LinearLayout.HORIZONTAL);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView heading=txt("Comprobante original",20,INK,true);
        header.addView(heading,new LinearLayout.LayoutParams(0,-2,1f));
        Button close=button("Cerrar",false,()->dialog.dismiss());header.addView(close,new LinearLayout.LayoutParams(dp(82),dp(45)));
        panel.addView(header);
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setImageBitmap(receiptPreview);
        image.setBackground(shape(Color.WHITE,0xffdce4e9));image.setContentDescription("Imagen original del comprobante");
        int previewHeight=Math.min(dp(280),Math.max(dp(150),getResources().getDisplayMetrics().heightPixels/3));
        panel.addView(image,new LinearLayout.LayoutParams(-1,previewHeight));image.setOnClickListener(v->showZoom());
        panel.addView(button("Ampliar imagen",false,()->showZoom()));
        ScrollView details=new ScrollView(this);details.setFillViewport(false);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(0,dp(9),0,dp(9));
        if(comparisonSnapshot!=null&&comparedReceipt!=null){
            content.addView(txt("Comparación con el SMS",18,INK,true));
            content.addView(txt(verdict.getText().toString(),14,MUTED,false));
            renderComparison(content,comparedReceipt,comparisonSnapshot);
        }else content.addView(txt("Todavía no hay una comparación. Busca y selecciona el SMS del pago.",14,MUTED,false));
        details.addView(content);panel.addView(details,new LinearLayout.LayoutParams(-1,0,1f));
        dialog.setContentView(panel);dialog.setCancelable(true);
        dialog.setOnDismissListener(d->{image.setImageDrawable(null);if(viewerDialog==dialog)viewerDialog=null;});
        dialog.show();Window window=dialog.getWindow();
        if(window!=null){window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(BG));window.setLayout(-1,-1);}
    }
    private void showZoom(){
        if(receiptPreview==null||isFinishing()||isDestroyed())return;
        if(zoomDialog!=null)zoomDialog.dismiss();
        final Dialog dialog=new Dialog(this);zoomDialog=dialog;dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(10),dp(10),dp(10),dp(10));panel.setBackgroundColor(BG);
        panel.addView(txt("Pellizca para ampliar. Arrastra para recorrer.",14,MUTED,false));
        ReceiptZoomView zoom=new ReceiptZoomView(this,receiptPreview);zoom.setBackgroundColor(Color.WHITE);
        panel.addView(zoom,new LinearLayout.LayoutParams(-1,0,1f));
        panel.addView(button("Volver a la comparación",true,()->dialog.dismiss()));
        dialog.setContentView(panel);dialog.setCancelable(true);
        dialog.setOnDismissListener(d->{if(zoomDialog==dialog)zoomDialog=null;});
        dialog.show();Window window=dialog.getWindow();
        if(window!=null){window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(BG));window.setLayout(-1,-1);}
    }
    private void renderComparison(LinearLayout container,BankEngine.Receipt receipt,BankEngine.Comparison comparison){
        for(BankEngine.Check check:comparison.checks){
            boolean phone=check.label.equals("Teléfono del pagador");
            int color=check.status==BankEngine.Status.MATCH?TEAL:check.status==BankEngine.Status.DIFFERENT?0xffa83232:ORANGE;
            String status=check.status==BankEngine.Status.MATCH?"Coincide":check.status==BankEngine.Status.DIFFERENT?"No coincide":check.status==BankEngine.Status.PARTIAL?"Coincidencia parcial":"No comparable";
            LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);row.setPadding(dp(9),dp(8),dp(9),dp(8));row.setBackground(shape(BG,0xffdce4e9));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(5);container.addView(row,lp);
            row.addView(txt(check.label+" · "+status,14,color,true));
            row.addView(txt("Comprobante: "+present(check.receipt,phone)+"\nSMS: "+present(check.sms,phone),13,MUTED,false));
        }
        container.addView(txt("Banco del pagador (orientativo): "+present(receipt.origin,false)+". No debe coincidir necesariamente con tu banco.",13,MUTED,false));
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
        demoMode=true;showStep(3);verdict.setText("Ejemplo ficticio preparado. Presiona Comparar.");
    }
    private void shareReport(){
        String report="CobroLab 0.15.0 — diagnóstico de importación voluntaria\nBanco: "+selected.label+"\nAndroid: "+Build.VERSION.RELEASE+
            "\nOCR reconocido: "+ocrParsed+"\nFormato SMS reconocido: "+(BankEngine.parseIncoming(selected,manualSms.getText().toString())!=null)+"\nCoincidencia anterior: "+lastCompare+
            "\nModo ficticio: "+demoMode+"\nSin importes, referencias, números personales ni contenido de SMS.";
        Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report);startActivity(Intent.createChooser(send,"Compartir resultado"));
    }
    @Override public void onDestroy(){dismissPhotoReview();dismissWhatsAppChoice();forgetPreview();super.onDestroy();if(isFinishing()&&pendingPhoto!=null)pendingPhoto.delete();photoWorker.shutdown();if(recognizer!=null)recognizer.close();}
}
