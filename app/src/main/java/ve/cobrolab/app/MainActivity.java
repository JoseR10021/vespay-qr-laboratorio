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
import android.view.*;
import android.widget.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.*;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.time.LocalDate;
import java.util.*;

public class MainActivity extends Activity {
    private static final int PICK_IMAGE=20, TAKE_PHOTO=21;
    // Warm paper, aubergine ink and amber: financial utility, not a generic teal dashboard.
    private static final int INK=0xff29232a, MUTED=0xff655c62, BRAND=0xff37263f,
        BG=0xfff5efe5, PAPER=0xfffffdf8, LINE=0xffd9cfc5, SECONDARY=0xfff0e5d7,
        ACCENT=0xffd4993f, ORANGE=0xff8a4c18, MATCH=0xff326246, DIFFERENT=0xffa13739,
        DISABLED=0xffe6dfd5, DISABLED_INK=0xff80776c;
    private LinearLayout root, resultRows, proofFields, bankStep, proofStep, smsStep, toolsStep, toolsContent;
    private ScrollView pageScroll;
    private final TextView[] stepNames=new TextView[3];
    private final View[] stepRules=new View[3];
    private LinearLayout stepTrack;
    private Button imageStepButton, imageResultButton, continueSmsButton, searchButton, pasteButton, manualSearchButton;
    private int currentStep=1;
    private android.graphics.Bitmap receiptPreview;
    private BankEngine.Comparison comparisonSnapshot;
    private BankEngine.Receipt comparedReceipt;
    private Dialog viewerDialog, zoomDialog;
    private TextView amount, reference, date, proofTime, receiverBank, originBank, payerPhone, manualSms;
    private BankEngine.Receipt currentReceipt;
    private BankEngine.Payment currentSms;
    private String lastSearchAction;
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
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(16),dp(20),dp(28));scroll.addView(root);setContentView(scroll);scroll.requestApplyInsets();
        buildBrandHeader();
        LinearLayout c=card("Banco receptor");bankStep=c;
        c.addView(txt("El banco en el cual vas a recibir es:",15,MUTED,false));
        String[] names=Arrays.stream(BankEngine.Bank.values()).map(b->b.label).toArray(String[]::new);
        selector=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);selector.setAdapter(a);
        selector.setBackgroundTintList(android.content.res.ColorStateList.valueOf(BRAND));
        selector.setSelection(selected.ordinal());c.addView(selector,new LinearLayout.LayoutParams(-1,dp(56)));
        bankNote=txt("",13,MUTED,false);c.addView(bankNote);
        c.addView(button("Continuar (comprobante)",true,()->showStep(2)));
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
        TextView shareHint=txt("También puedes abrir WhatsApp o tu álbum, elegir la imagen y tocar Compartir → CuadraVE. Los datos se extraen automáticamente.",13,MUTED,false);
        String shareText=shareHint.getText().toString();
        android.text.SpannableString emphasis=new android.text.SpannableString(shareText);
        String action="Compartir → CuadraVE";
        int actionAt=shareText.indexOf(action);
        emphasis.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),actionAt,actionAt+action.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        shareHint.setText(emphasis);shareHint.setPadding(0,dp(9),0,dp(9));proof.addView(shareHint);
        ocrState=txt("Selecciona o fotografía el comprobante.",13,MUTED,false);proof.addView(ocrState);
        imageStepButton=button("Ver comprobante (imagen capturada)",false,()->showViewer());proof.addView(imageStepButton);
        TextView extracted=txt("Datos extraídos · solo lectura",15,INK,true);extracted.setPadding(0,dp(9),0,dp(5));proof.addView(extracted);
        proofFields=new LinearLayout(this);proofFields.setOrientation(LinearLayout.VERTICAL);proof.addView(proofFields);
        amount=receiptValue(proofFields,"Monto (Bs.)");
        reference=receiptValue(proofFields,"Referencia completa");
        date=receiptValue(proofFields,"Fecha");
        proofTime=receiptValue(proofFields,"Hora de la operación");
        receiverBank=receiptValue(proofFields,"Banco receptor (imagen)");
        originBank=receiptValue(proofFields,"Banco del pagador");
        payerPhone=receiptValue(proofFields,"Teléfono del pagador");
        continueSmsButton=button("Continuar (SMS banco)",true,()->goToSmsStep());proof.addView(continueSmsButton);
        proof.addView(button("Volver atrás (banco receptor)",false,()->showStep(1)));
        LinearLayout sms=card("Mensaje del banco");smsStep=sms;
        smsHint=txt("",14,MUTED,false);sms.addView(smsHint);
        searchButton=button("Buscar SMS por referencia",true,()->searchSms());sms.addView(searchButton);
        manualSearchButton=button("Abrir Mensajes (búsqueda manual)",false,()->manualSmsSearch());sms.addView(manualSearchButton);manualSearchButton.setVisibility(View.GONE);
        pasteButton=button("Pegar mensaje copiado",false,()->pasteSelectedSms());sms.addView(pasteButton);
        TextView rawLabel=txt("Mensaje recibido · solo lectura",14,INK,true);rawLabel.setPadding(0,dp(10),0,dp(4));sms.addView(rawLabel);
        manualSms=txt("",14,INK,false);manualSms.setHint("Aquí aparecerá el SMS copiado.");manualSms.setHintTextColor(MUTED);
        manualSms.setBackground(shape(BG,LINE));manualSms.setPadding(dp(12),dp(10),dp(12),dp(10));manualSms.setMinHeight(dp(74));manualSms.setMaxHeight(dp(180));
        manualSms.setVerticalScrollBarEnabled(true);manualSms.setMovementMethod(new android.text.method.ScrollingMovementMethod());
        sms.addView(manualSms,new LinearLayout.LayoutParams(-1,-2));
        smsState=txt("Esperando texto seleccionado por ti.",13,MUTED,false);sms.addView(smsState);
        verdict=txt("Todavía no hay una comparación.",15,ORANGE,true);verdict.setPadding(dp(4),dp(12),dp(4),dp(3));sms.addView(verdict);
        resultRows=new LinearLayout(this);resultRows.setOrientation(LinearLayout.VERTICAL);sms.addView(resultRows);
        imageResultButton=button("Ver comprobante (imagen) y comparación",false,()->showViewer());sms.addView(imageResultButton);
        sms.addView(button("Volver atrás (comprobante)",false,()->showStep(2)));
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
        sms.addView(txt("CuadraVE no lee SMS en segundo plano.",12,MUTED,false));
        selector.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,View view,int pos,long id){
                BankEngine.Bank b=BankEngine.Bank.values()[pos];
                if(b!=selected){selected=b;prefs.edit().putString("bank",b.name()).apply();clear();updateProfile();}
            }
            @Override public void onNothingSelected(AdapterView<?> p){}
        });
        updateProfile();searchActionState(false);refreshViewerButtons();showStep(1);receiveShared(getIntent());
    }
    private void showStep(int step){
        currentStep=step;
        bankStep.setVisibility(step==1?View.VISIBLE:View.GONE);
        toolsStep.setVisibility(step==1?View.VISIBLE:View.GONE);
        proofStep.setVisibility(step==2?View.VISIBLE:View.GONE);
        smsStep.setVisibility(step==3?View.VISIBLE:View.GONE);
        updateStepTrack(step);
        refreshViewerButtons();
        pageScroll.post(()->pageScroll.scrollTo(0,0));
    }
    private void refreshViewerButtons(){
        boolean hasImage=receiptPreview!=null;
        if(imageStepButton!=null)imageStepButton.setVisibility(hasImage?View.VISIBLE:View.GONE);
        if(imageResultButton!=null){
            imageResultButton.setVisibility(hasImage?View.VISIBLE:View.GONE);
            imageResultButton.setText(comparisonSnapshot!=null?"Ver comprobante (imagen) y comparación":"Ver comprobante (imagen)");
        }
        if(continueSmsButton!=null)continueSmsButton.setEnabled(!ocrBusy&&!receiptBlocked&&currentReceipt!=null&&BankEngine.searchReference(currentReceipt.reference)!=null);
    }
    private void invalidateComparison(){
        lastCompare=false;comparisonSnapshot=null;comparedReceipt=null;if(verdict!=null){verdict.setVisibility(View.VISIBLE);verdict.setTextColor(ORANGE);}
        if(resultRows!=null)resultRows.removeAllViews();refreshViewerButtons();dismissViewer();
    }
    private void goToSmsStep(){
        if(ocrBusy){ocrState.setText("Espera a que termine el OCR.");return;}
        if(receiptBlocked||currentReceipt==null||BankEngine.searchReference(currentReceipt.reference)==null){
            ocrState.setText("Falta una referencia legible. Captura o importa nuevamente el comprobante.");return;
        }
        showStep(3);
        if(currentSms!=null)compareWhenReady();
    }
    private void searchActionState(boolean alreadySearched){
        if(searchButton==null||pasteButton==null)return;
        if(!alreadySearched){lastSearchAction=null;if(manualSearchButton!=null)manualSearchButton.setVisibility(View.GONE);}
        searchButton.setText(alreadySearched?"Buscar SMS nuevamente":"Buscar SMS por referencia");
        styleButton(searchButton,!alreadySearched);
        styleButton(pasteButton,alreadySearched);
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
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(8));if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    private void buildBrandHeader(){
        LinearLayout brand=new LinearLayout(this);brand.setOrientation(LinearLayout.HORIZONTAL);brand.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.ic_cuadrave);mark.setContentDescription(null);
        brand.addView(mark,new LinearLayout.LayoutParams(dp(46),dp(46)));
        LinearLayout wording=new LinearLayout(this);wording.setOrientation(LinearLayout.VERTICAL);
        wording.setPadding(dp(12),0,0,0);
        TextView wordmark=txt("CuadraVE",27,BRAND,true);wordmark.setIncludeFontPadding(false);wordmark.setLetterSpacing(-0.035f);
        wording.addView(wordmark);wording.addView(txt("Compara comprobantes y SMS",12,MUTED,false));
        brand.addView(wording,new LinearLayout.LayoutParams(0,-2,1f));
        root.addView(brand,new LinearLayout.LayoutParams(-1,-2));
        stepTrack=new LinearLayout(this);stepTrack.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams track=new LinearLayout.LayoutParams(-1,-2);track.topMargin=dp(21);
        root.addView(stepTrack,track);
        String[] names={"Banco","Comprobante","SMS banco"};
        for(int i=0;i<names.length;i++){
            LinearLayout segment=new LinearLayout(this);segment.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams weights=new LinearLayout.LayoutParams(0,-2,i==1?1.25f:1f);
            if(i<2)weights.rightMargin=dp(6);
            stepTrack.addView(segment,weights);
            stepNames[i]=txt(names[i],12,MUTED,true);stepNames[i].setGravity(Gravity.START);
            stepNames[i].setPadding(0,0,0,dp(6));segment.addView(stepNames[i]);
            stepRules[i]=new View(this);segment.addView(stepRules[i],new LinearLayout.LayoutParams(-1,dp(3)));
        }
        updateStepTrack(1);
    }
    private void updateStepTrack(int step){
        for(int i=0;i<stepNames.length;i++){
            boolean active=i+1==step,done=i+1<step;
            stepNames[i].setTextColor(active?BRAND:MUTED);
            stepNames[i].setTypeface(Typeface.DEFAULT,active?Typeface.BOLD:Typeface.NORMAL);
            stepRules[i].setBackgroundColor(active?ACCENT:done?BRAND:LINE);
            stepNames[i].setContentDescription("Paso "+(i+1)+" de 3: "+stepNames[i].getText()+(active?", actual":done?", anterior":""));
        }
    }
    private View rule(){
        View line=new View(this);line.setBackgroundColor(LINE);
        line.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(1)));return line;
    }
    private LinearLayout card(String title){
        LinearLayout ll=new LinearLayout(this);ll.setOrientation(LinearLayout.VERTICAL);ll.setPadding(dp(16),dp(16),dp(16),dp(16));ll.setBackground(shape(PAPER,LINE));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(17);root.addView(ll,lp);
        TextView h=txt(title,23,BRAND,true);h.setTypeface(Typeface.create("serif",Typeface.BOLD));h.setPadding(0,0,0,dp(13));ll.addView(h);return ll;
    }
    private TextView receiptValue(LinearLayout parent,String label){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0,dp(11),0,dp(11));
        parent.addView(rule());
        parent.addView(row,new LinearLayout.LayoutParams(-1,-2));
        TextView name=txt(label,13,MUTED,false);row.addView(name,new LinearLayout.LayoutParams(0,-2,1f));
        TextView value=txt("No consta",14,INK,true);value.setGravity(Gravity.END);value.setPadding(dp(10),0,0,0);
        row.addView(value,new LinearLayout.LayoutParams(0,-2,1.25f));return value;
    }
    private void styleButton(Button b,boolean primary){
        int foreground=primary?Color.WHITE:BRAND;
        android.content.res.ColorStateList textColor=new android.content.res.ColorStateList(
            new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
            new int[]{DISABLED_INK,foreground});
        b.setTextColor(textColor);b.setBackgroundTintList(null);
        android.graphics.drawable.StateListDrawable background=new android.graphics.drawable.StateListDrawable();
        background.addState(new int[]{-android.R.attr.state_enabled},shape(DISABLED,0));
        background.addState(new int[]{},new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(primary?0x33ffffff:0x2637263f),
            shape(primary?BRAND:SECONDARY,primary?0:LINE),null));
        b.setBackground(background);b.setStateListAnimator(null);
    }
    private Button button(String text,boolean primary,Runnable action){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(14);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setLetterSpacing(0);
        styleButton(b,primary);b.setMinHeight(dp(48));b.setPadding(dp(12),dp(9),dp(12),dp(9));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);b.setLayoutParams(p);b.setOnClickListener(v->action.run());return b;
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
        panel.setBackground(shape(PAPER,LINE));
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
        // it does not grant CuadraVE access to WhatsApp or to the whole directory.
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
            android.graphics.Point[] points=line.getCornerPoints();
            int[] corners=null;
            if(points!=null&&points.length==4){
                corners=new int[8];
                for(int i=0;i<4;i++){if(points[i]==null){corners=null;break;}corners[2*i]=points[i].x;corners[2*i+1]=points[i].y;}
            }
            lines.add(bounds==null?null:new ReceiptLayout.Line(line.getText(),bounds.left,bounds.top,bounds.right,bounds.bottom,corners));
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
        panel.setBackground(shape(PAPER,LINE));
        panel.addView(txt("CuadraVE",13,BRAND,true));
        TextView heading=txt(title,22,INK,true);heading.setPadding(0,dp(9),0,dp(9));panel.addView(heading);
        TextView detail=txt(guidance,15,MUTED,false);detail.setPadding(0,0,0,dp(10));panel.addView(detail);
        panel.addView(button("Tomar otra fotografía",true,()->{dialog.dismiss();capture();}));
        panel.addView(button(canReview?"Ver datos extraídos":"Cerrar",false,()->dialog.dismiss()));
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
        String message=r.basic()?"Datos esenciales extraídos. Consulta los datos y pulsa Continuar (SMS banco).":
            r.reference==null?"OCR parcial. No se pudo identificar la referencia con seguridad. Captura o importa otra imagen para continuar.":
            "OCR parcial. Los datos no identificados quedan sin comparar. Puedes repetir la imagen o continuar.";
        if(retried)message="Doble lectura automática. "+message;
        if(conflict)message="Lecturas diferentes: los campos dudosos quedan sin identificar. "+message;
        ocrState.setText(message);
        verdict.setText("Comprobante listo. Busca y pega el SMS en el paso 3.");
        refreshViewerButtons();
        // Keep the extracted receipt visible in step 2; only the Continue button advances.
        if(pendingAutoCompare){pendingAutoCompare=false;if(currentStep==3)compareWhenReady();}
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
        clearReceiptFields();clearSelectedSms();smsState.setText("Esperando texto seleccionado por ti.");
        pendingAutoCompare=false;ocrParsed=false;demoMode=false;lastCompare=false;receiptBlocked=false;ocrBusy=true;
        searchActionState(false);forgetPreview();invalidateComparison();showStep(2);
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
    private void clearReceiptFields(){currentReceipt=null;if(amount!=null)for(TextView f:new TextView[]{amount,reference,date,proofTime,receiverBank,originBank,payerPhone})f.setText("No consta");updateSmsHint();}
    private void fillReceipt(BankEngine.Receipt r){
        currentReceipt=r;
        amount.setText(r.cents>0?r.amount():"No consta");
        reference.setText(present(r.reference,false));date.setText(present(r.date,false));proofTime.setText(present(r.time,false));
        receiverBank.setText(present(r.receiver,false));originBank.setText(present(r.origin,false));payerPhone.setText(present(r.payerPhone,false));
        updateSmsHint();refreshViewerButtons();
    }
    private void clearSelectedSms(){
        currentSms=null;
        if(manualSms!=null)manualSms.setText("");
        invalidateComparison();
    }
    private void clear(){
        dismissPhotoReview();dismissWhatsAppChoice();forgetPreview();searchActionState(false);cameraImageSequence=-1;
        imageSequence++;ocrBusy=false;receiptBlocked=false;ocrParsed=false;demoMode=false;lastCompare=false;pendingAutoCompare=false;
        clearReceiptFields();clearSelectedSms();
        ocrState.setText("Selecciona o fotografía el comprobante.");
        smsState.setText("Esperando texto seleccionado por ti.");verdict.setText("Todavía no hay una comparación.");
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);receiveShared(intent);}
    private void updateSmsHint(){
        if(smsHint==null)return;
        String ref=currentReceipt==null?null:BankEngine.searchReference(currentReceipt.reference);
        smsHint.setText(ref==null?"Primero toma, importa o comparte una fotografía para obtener la referencia.":
            "Referencia: "+ref+"\nBanco receptor: "+selected.label+"\nSelecciona el SMS recibido. Cópialo y pégalo aquí, o compártelo con CuadraVE. La comparación es automática. Nunca copies códigos de seguridad.");
    }
    private static final String GOOGLE_SEARCH="com.google.android.gms.actions.SEARCH_ACTION";
    private void searchSms(){
        String ref=currentReceipt==null?null:BankEngine.searchReference(currentReceipt.reference);
        if(!ReceiptSearchGate.canOpen(currentStep,ocrBusy,receiptBlocked,ref)){
            smsState.setText("Falta un comprobante con referencia legible.");return;
        }
        searchActionState(true);manualSearchButton.setVisibility(View.GONE);
        clearSelectedSms();demoMode=false;pendingAutoCompare=false;verdict.setText("Todavía no hay una comparación.");
        String pkg=null;
        try{pkg=Telephony.Sms.getDefaultSmsPackage(this);}catch(SecurityException ignored){}
        // Try the public in-app action first; on a second request try the other public action.
        String first=GOOGLE_SEARCH.equals(lastSearchAction)?Intent.ACTION_SEARCH:GOOGLE_SEARCH;
        String second=GOOGLE_SEARCH.equals(first)?Intent.ACTION_SEARCH:GOOGLE_SEARCH;
        if(pkg!=null&&(launchMessagingSearch(pkg,first,ref)||launchMessagingSearch(pkg,second,ref))){
            smsState.setText("Referencia enviada al buscador de Mensajes. Copia el SMS encontrado y vuelve para pegarlo.");
            return;
        }
        smsState.setText("La aplicación de Mensajes instalada no ofrece una búsqueda directa compatible. Puedes usar la opción manual si lo necesitas.");
        manualSearchButton.setVisibility(View.VISIBLE);
    }
    private boolean launchMessagingSearch(String pkg,String action,String query){
        Intent i=new Intent(action).setPackage(pkg).putExtra(SearchManager.QUERY,query);
        try{
            List<ResolveInfo> matches=getPackageManager().queryIntentActivities(i,0);
            ResolveInfo target=null;
            // Only choose among exported activities which advertise this exact public action.
            for(ResolveInfo candidate:matches){
                if(candidate.activityInfo==null||!candidate.activityInfo.exported||!pkg.equals(candidate.activityInfo.packageName))continue;
                if(target==null)target=candidate;
                if(candidate.activityInfo.name.toLowerCase(Locale.ROOT).contains("search")){target=candidate;break;}
            }
            if(target==null){
                ResolveInfo resolved=getPackageManager().resolveActivity(i,PackageManager.MATCH_DEFAULT_ONLY);
                if(resolved==null||resolved.activityInfo==null||!resolved.activityInfo.exported||!pkg.equals(resolved.activityInfo.packageName))return false;
                target=resolved;
            }
            i.setComponent(new ComponentName(pkg,target.activityInfo.name));
            startActivity(i);lastSearchAction=action;return true;
        }catch(ActivityNotFoundException|SecurityException e){return false;}
    }
    private void manualSmsSearch(){
        String ref=currentReceipt==null?null:BankEngine.searchReference(currentReceipt.reference);
        if(!ReceiptSearchGate.canOpen(currentStep,ocrBusy,receiptBlocked,ref))return;
        // Only this explicit fallback copies the reference, not the normal search.
        try{
            ClipboardManager clipboard=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
            if(clipboard!=null){ClipData clip=ClipData.newPlainText("Referencia para buscar",ref);
                if(Build.VERSION.SDK_INT>=33){PersistableBundle meta=new PersistableBundle();meta.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);clip.getDescription().setExtras(meta);}
                clipboard.setPrimaryClip(clip);
            }
        }catch(SecurityException ignored){}
        String pkg=null;
        try{pkg=Telephony.Sms.getDefaultSmsPackage(this);}catch(SecurityException ignored){}
        try{
            Intent launch=pkg==null?null:getPackageManager().getLaunchIntentForPackage(pkg);
            if(launch==null)launch=Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,Intent.CATEGORY_APP_MESSAGING);
            startActivity(launch);smsState.setText("Búsqueda manual: pega la referencia en la lupa de Mensajes y copia el SMS recibido.");
        }catch(ActivityNotFoundException|SecurityException e){smsState.setText("No se pudo abrir Mensajes. Selecciona el aviso bancario desde la aplicación de tu teléfono.");}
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
        ocrState.setText("No se recibió una imagen única compatible. Abre una foto y compártela con CuadraVE.");
        verdict.setText("Falta un comprobante válido.");
    }
    private void rejectImport(String reason){
        showStep(3);
        clearSelectedSms();demoMode=false;lastCompare=false;pendingAutoCompare=false;
        smsState.setText(reason);verdict.setText("No hay un mensaje válido para comparar.");
    }
    private void importSelectedSms(CharSequence chosen){
        showStep(3);
        if(chosen==null||chosen.length()==0||chosen.length()>800){
            rejectImport("Texto vacío o demasiado largo. Copia solamente el SMS de un pago recibido.");return;
        }
        String value=chosen.toString();
        BankEngine.Payment parsed=BankEngine.parseIncoming(selected,value);
        if(parsed==null){
            for(BankEngine.Bank b:BankEngine.Bank.values()){
                if(b!=selected&&BankEngine.parseIncoming(b,value)!=null){
                    rejectImport("Este aviso corresponde a "+b.label+", no al banco seleccionado. Revisa el banco y vuelve a pegar el mensaje.");return;
                }
            }
            rejectImport("El texto no corresponde a un aviso de pago válido reconocido. No se guardó ni se mostró.");return;
        }
        invalidateComparison();currentSms=parsed;manualSms.setText(value);demoMode=false;lastCompare=false;
        searchActionState(true);manualSearchButton.setVisibility(View.GONE);analyze();compareWhenReady();
    }
    private void compareWhenReady(){
        if(ocrBusy){pendingAutoCompare=true;verdict.setText("Mensaje listo. Se comparará al terminar el OCR.");return;}
        if(!receiptBlocked&&currentReceipt!=null&&currentSms!=null){compare();return;}
        verdict.setText(receiptBlocked?"Comprobante no apto. Selecciona otra imagen.":"Mensaje preparado. Falta un comprobante legible.");
    }
    private BankEngine.Payment analyze(){
        if(currentSms==null){smsState.setText("No hay un SMS reconocido.");return null;}
        smsState.setText("SMS recibido y reconocido. El texto se conserva tal como fue copiado.");
        return currentSms;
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
        if(receiptBlocked||currentReceipt==null){verdict.setText("No hay comprobante apto. Selecciona otra imagen.");return;}
        BankEngine.Receipt receipt=currentReceipt;
        BankEngine.Payment sms=analyze();
        if(sms==null){verdict.setText("No hay mensaje de pago reconocido para comparar.");return;}
        BankEngine.Comparison comparison=BankEngine.compareDetails(receipt,sms);
        comparisonSnapshot=comparison;comparedReceipt=receipt;
        ResultSummary summary=ResultSummary.from(comparison);
        resultRows.addView(new ResultCard(this,summary,demoMode),new LinearLayout.LayoutParams(-1,-2));
        verdict.setVisibility(View.GONE);
        refreshViewerButtons();
        lastCompare=comparison.allMatch();
        // Bring the result into view automatically; the original SMS remains above it.
        pageScroll.post(()->{
            if(currentStep!=3||comparisonSnapshot!=comparison)return;
            android.graphics.Rect area=new android.graphics.Rect();
            resultRows.getDrawingRect(area);
            pageScroll.offsetDescendantRectToMyCoords(resultRows,area);
            pageScroll.smoothScrollTo(0,Math.max(0,area.top-dp(8)));
        });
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
        image.setBackground(shape(PAPER,LINE));image.setContentDescription("Imagen original del comprobante");
        int previewHeight=Math.min(dp(280),Math.max(dp(150),getResources().getDisplayMetrics().heightPixels/3));
        panel.addView(image,new LinearLayout.LayoutParams(-1,previewHeight));image.setOnClickListener(v->showZoom());
        panel.addView(button("Ampliar imagen",false,()->showZoom()));
        ScrollView details=new ScrollView(this);details.setFillViewport(false);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(0,dp(9),0,dp(9));
        if(comparisonSnapshot!=null&&comparedReceipt!=null){
            content.addView(txt("Comparación con el SMS",18,INK,true));
            content.addView(new ResultCard(this,ResultSummary.from(comparisonSnapshot),demoMode),new LinearLayout.LayoutParams(-1,-2));
            TextView detailHeading=txt("Datos de ambas fuentes",16,INK,true);detailHeading.setPadding(0,dp(14),0,dp(4));content.addView(detailHeading);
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
            int color=check.status==BankEngine.Status.MATCH?MATCH:check.status==BankEngine.Status.DIFFERENT?DIFFERENT:ORANGE;
            String status=check.status==BankEngine.Status.MATCH?"Coincide":check.status==BankEngine.Status.DIFFERENT?"No coincide":check.status==BankEngine.Status.PARTIAL?"Coincidencia parcial":"No comparable";
            LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);row.setPadding(0,dp(10),0,dp(10));container.addView(rule());
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(2);container.addView(row,lp);
            row.addView(txt(check.label+" · "+status,14,color,true));
            row.addView(txt("Comprobante: "+present(check.receipt,false)+"\nSMS: "+present(check.sms,false),13,MUTED,false));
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
        BankEngine.Payment p=BankEngine.parseIncoming(selected,text);
        if(p!=null){
            fillReceipt(new BankEngine.Receipt(p.cents,p.reference,p.date,p.time,selected.label,selected==BankEngine.Bank.BANESCO?"Mercantil":"Banesco",p.payerPhone));
            currentSms=p;manualSms.setText(text);demoMode=true;showStep(3);compareWhenReady();
        }
    }
    private void shareReport(){
        String report="CuadraVE 0.19.0 — diagnóstico de importación voluntaria\nBanco: "+selected.label+"\nAndroid: "+Build.VERSION.RELEASE+
            "\nOCR reconocido: "+ocrParsed+"\nFormato SMS reconocido: "+(currentSms!=null)+"\nCoincidencia anterior: "+lastCompare+
            "\nModo ficticio: "+demoMode+"\nSin importes, referencias, números personales ni contenido de SMS.";
        Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report);startActivity(Intent.createChooser(send,"Compartir resultado"));
    }
    @Override public void onDestroy(){dismissPhotoReview();dismissWhatsAppChoice();forgetPreview();super.onDestroy();if(isFinishing()&&pendingPhoto!=null)pendingPhoto.delete();photoWorker.shutdown();if(recognizer!=null)recognizer.close();}
}
