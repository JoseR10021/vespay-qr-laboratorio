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
import java.util.*;

import static ve.cobrolab.app.AppPalette.*;

public class MainActivity extends Activity {
    private static final int PICK_IMAGE=20, TAKE_PHOTO=21;
    private LinearLayout root, resultRows, proofFields, bankStep, proofStep, smsStep;
    private ScrollView pageScroll;
    private final TextView[] stepNames=new TextView[3];
    private final View[] stepRules=new View[3];
    private LinearLayout stepTrack;
    private Button imageStepButton, imageResultButton, continueSmsButton, searchButton, pasteButton, manualSearchButton, keyboardPasteButton;
    private int currentStep=1;
    private android.graphics.Bitmap receiptPreview;
    private ReceiptFraming.Frame receiptFrame;
    private BankEngine.Comparison comparisonSnapshot;
    private ResultSummary comparisonSummary;
    private BankEngine.Receipt comparedReceipt;
    private Dialog viewerDialog, zoomDialog, keyboardPasteDialog, bankNoticeDialog;
    private TextView amount, reference, date, proofTime, receiverBank, originBank, payerPhone, manualSms;
    private BankEngine.Receipt currentReceipt;
    private BankEngine.Payment currentSms;
    private String lastSearchAction;
    private long clipboardStartedAt=System.currentTimeMillis();
    private int clipboardReadSequence=0;
    private TextView bankNote, verdict, ocrState, smsState, smsHint;
    private Spinner selector;
    private TextRecognizer recognizer;
    private BankEngine.Bank selected, imageBank;
    private boolean receiptBlocked=false, ocrBusy=false, pendingAutoCompare=false;
    private File pendingPhoto;
    private int imageSequence=0, cameraImageSequence=-1;
    private Dialog photoReviewDialog, whatsappChoiceDialog;
    private final java.util.concurrent.ExecutorService photoWorker=java.util.concurrent.Executors.newSingleThreadExecutor();
    private android.content.SharedPreferences prefs;
    private ComparisonHistory history;
    private ReceiptLedger receiptLedger;
    private ReceiptReadGuard.Decision readDecision=ReceiptReadGuard.Decision.INCOMPLETE;
    private int admittedSequence=-1;
    private TextView activeBank, receiptOnSms, duplicateDetails;
    private LinearLayout duplicateWarning;
    private CheckBox historySwitch;
    private boolean duplicateReceipt=false;
    private TextView listeningStatus, automaticStatus, captureDialogStatus;
    private Button proofManualButton, smsManualModeButton;
    private boolean manualThisReceipt=false, sourceReviewForReceipt=false;
    private Dialog captureDialog;
    private boolean returningFromSettings,activityResumed;
    private final Handler autoHandler=new Handler(Looper.getMainLooper());
    private int autoTicket=0;
    private boolean automaticResult=false, autoChecking=false, referenceChecking=false;
    private long autoDeadline;
    private final Runnable statusPoll=new Runnable(){@Override public void run(){refreshListening();autoHandler.postDelayed(this,3000);}};

    private boolean quick(){return prefs.getBoolean("quick_mode",true);}
    private boolean historyEnabled(){return prefs.getBoolean("history_enabled",false);}
    private boolean canAdvanceSms(){
        return !referenceChecking&&ReceiptSearchGate.canAdvance(ocrBusy,receiptBlocked,readDecision,admittedSequence,imageSequence,currentReceipt);
    }
    private boolean canSearchSms(){
        return !referenceChecking&&ReceiptSearchGate.canOpen(currentStep,ocrBusy,receiptBlocked,readDecision,admittedSequence,imageSequence,currentReceipt);
    }
    private int startStep(){return quick()&&prefs.getBoolean("bank_confirmed",false)?2:1;}
    private void confirmBank(){prefs.edit().putBoolean("bank_confirmed",true).apply();}

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);prefs=getSharedPreferences("perfil",MODE_PRIVATE);history=new ComparisonHistory(this);
        receiptLedger=new ReceiptLedger(this);receiptLedger.migrate(history.legacyReceiptIds());
        try{selected=BankEngine.Bank.valueOf(prefs.getString("bank","BDV"));}catch(Exception ex){selected=BankEngine.Bank.BDV;}
        // Migrate old configuration: only the merchant's receiving bank is kept.
        SharedPreferences.Editor migration=prefs.edit().putString("bank",selected.name()).remove("notification_assist");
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
        listeningStatus=txt("",13,MUTED,true);listeningStatus.setPadding(dp(2),dp(8),dp(2),dp(4));root.addView(listeningStatus);
        listeningStatus.setOnClickListener(v->showCaptureSettings());
        PaymentRepository.get(this).cleanup();PaymentCleanupJob.schedule(this);
        LinearLayout c=card("Banco receptor");bankStep=c;
        c.addView(txt("El banco en el cual vas a recibir es:",15,MUTED,false));
        String[] names=Arrays.stream(BankEngine.Bank.values()).map(BankEngine.Bank::displayName).toArray(String[]::new);
        selector=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,names){
            private TextView bankText(int position,boolean dropDown){
                TextView view=txt(getItem(position),15,INK,!dropDown);
                view.setPadding(dp(10),dp(13),dp(10),dp(13));
                view.setMinHeight(dp(48));view.setGravity(Gravity.CENTER_VERTICAL);return view;
            }
            @Override public View getView(int position,View convertView,android.view.ViewGroup parent){return bankText(position,false);}
            @Override public View getDropDownView(int position,View convertView,android.view.ViewGroup parent){return bankText(position,true);}
        };
        selector.setAdapter(a);selector.setPopupBackgroundDrawable(shape(PAPER,LINE));
        selector.setBackgroundTintList(android.content.res.ColorStateList.valueOf(BRAND));
        selector.setSelection(selected.ordinal());c.addView(selector,new LinearLayout.LayoutParams(-1,-2));selector.setMinimumHeight(dp(56));
        bankNote=txt("",13,MUTED,false);c.addView(bankNote);
        c.addView(button("Continuar (comprobante)",true,()->{confirmBank();showStep(2);}));
        CheckBox quickMode=new CheckBox(this);quickMode.setText("Modo rápido: recordar banco y avanzar al SMS");quickMode.setTextColor(INK);quickMode.setChecked(quick());
        c.addView(quickMode);quickMode.setOnCheckedChangeListener((v,checked)->prefs.edit().putBoolean("quick_mode",checked).apply());
        CheckBox saveHistory=new CheckBox(this);historySwitch=saveHistory;saveHistory.setText("Guardar historial de comparaciones (30 días)");saveHistory.setTextColor(INK);saveHistory.setChecked(historyEnabled());c.addView(saveHistory);
        saveHistory.setOnCheckedChangeListener((v,checked)->{
            prefs.edit().putBoolean("history_enabled",checked).apply();
            if(!checked)history.clear();
            refreshViewerButtons();
        });
        c.addView(txt("El bloqueo de comprobantes repetidos siempre está activo. Guarda solo identificadores locales, incluso con el historial desactivado. El historial de resultados es opcional; no guarda fotos ni SMS completos.",12,MUTED,false));
        c.addView(button(BuildConfig.AUTO_CAPTURE?"Activar / configurar detección automática":"Detección automática / ajustes",true,()->showCaptureSettings()));
        c.addView(button("Pagos recibidos",false,()->showReceivedPayments()));
        c.addView(button("Ver historial de comparaciones",false,()->showHistory()));

        LinearLayout proof=card("Comprobante del cliente");proofStep=proof;
        activeBank=txt("",14,BRAND,true);proof.addView(activeBank);
        // Visible at the top of step 2, before any navigation or SMS controls.
        duplicateWarning=new LinearLayout(this);duplicateWarning.setOrientation(LinearLayout.VERTICAL);
        duplicateWarning.setBackground(shape(DUPLICATE_SURFACE,DUPLICATE_RED));duplicateWarning.setPadding(dp(13),dp(13),dp(13),dp(13));
        LinearLayout.LayoutParams warningParams=new LinearLayout.LayoutParams(-1,-2);warningParams.topMargin=dp(12);warningParams.bottomMargin=dp(8);
        proof.addView(duplicateWarning,warningParams);
        LinearLayout warningTitle=new LinearLayout(this);warningTitle.setGravity(Gravity.CENTER_VERTICAL);duplicateWarning.addView(warningTitle);
        TextView warningIcon=txt("!",20,Color.WHITE,true);warningIcon.setGravity(Gravity.CENTER);
        GradientDrawable circle=new GradientDrawable();circle.setShape(GradientDrawable.OVAL);circle.setColor(DUPLICATE_RED);warningIcon.setBackground(circle);
        warningIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        warningTitle.addView(warningIcon,new LinearLayout.LayoutParams(dp(32),dp(32)));
        TextView warningHeading=txt("Comprobante ya leído",18,DUPLICATE_RED,true);warningHeading.setPadding(dp(10),0,0,0);
        warningTitle.addView(warningHeading,new LinearLayout.LayoutParams(0,-2,1));
        duplicateDetails=txt("",14,DUPLICATE_RED,true);duplicateDetails.setPadding(0,dp(8),0,dp(4));duplicateWarning.addView(duplicateDetails);
        duplicateWarning.addView(txt("Este comprobante ya fue leído o comparado anteriormente. No puedes continuar al paso del SMS. Selecciona o captura un comprobante diferente.",14,DUPLICATE_RED,false));
        duplicateWarning.setVisibility(View.GONE);
        duplicateWarning.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE);
        proof.addView(button("Cambiar banco / ajustes",false,()->showStep(1)));
        proof.addView(button("Pagos recibidos",false,()->showReceivedPayments()));
        Button photo=button("Escanear comprobante",true,()->capture());
        photo.setMinHeight(dp(54));
        proof.addView(photo);
        if(BuildConfig.AUTO_CAPTURE){
            proofManualButton=button("Comparar SMS manualmente",false,()->chooseManual());
            proof.addView(proofManualButton);
        }
        proof.addView(txt("Escaneo asistido: acerca y encuadra el comprobante. También puedes tomar la foto manualmente.",12,MUTED,false));
        proof.addView(button("Cámara normal",false,()->captureNormal()));
        LinearLayout sources=new LinearLayout(this);sources.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams sourcesParams=new LinearLayout.LayoutParams(-1,-2);sourcesParams.topMargin=dp(7);
        Button gallery=button("Subir capture",false,()->pick());
        Button whatsapp=button("Buscar imagen de WhatsApp",false,()->chooseWhatsApp());
        gallery.setMinHeight(dp(58));whatsapp.setMinHeight(dp(58));
        gallery.setSingleLine(false);whatsapp.setSingleLine(false);
        LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-1,1f);left.rightMargin=dp(5);
        LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,-1,1f);right.leftMargin=dp(5);
        sources.addView(gallery,left);sources.addView(whatsapp,right);proof.addView(sources,sourcesParams);
        TextView shareHint=txt("También puedes abrir WhatsApp o tu álbum, elegir la imagen y tocar Compartir → CuadraYA. Los datos se extraen automáticamente.",13,MUTED,false);
        String shareText=shareHint.getText().toString();
        android.text.SpannableString emphasis=new android.text.SpannableString(shareText);
        String action="Compartir → CuadraYA";
        int actionAt=shareText.indexOf(action);
        emphasis.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),actionAt,actionAt+action.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        shareHint.setText(emphasis);shareHint.setPadding(0,dp(9),0,dp(9));proof.addView(shareHint);
        ocrState=txt("Selecciona o fotografía el capture del pago.",13,MUTED,false);proof.addView(ocrState);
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
        proof.addView(button("Historial de comparaciones",false,()->showHistory()));
        LinearLayout sms=card("Mensaje del banco");smsStep=sms;
        receiptOnSms=txt("",14,INK,true);receiptOnSms.setPadding(0,0,0,dp(9));sms.addView(receiptOnSms);
        automaticStatus=txt("",15,BRAND,true);automaticStatus.setPadding(dp(12),dp(10),dp(12),dp(10));automaticStatus.setBackground(shape(SECONDARY,LINE));automaticStatus.setVisibility(View.GONE);sms.addView(automaticStatus);
        if(BuildConfig.AUTO_CAPTURE){
            smsManualModeButton=button("Comparar SMS manualmente",false,()->chooseManual());sms.addView(smsManualModeButton);
        }
        smsHint=txt("",14,MUTED,false);sms.addView(smsHint);
        searchButton=button("Buscar SMS por referencia",true,()->searchSms());sms.addView(searchButton);
        manualSearchButton=button("Abrir Mensajes (búsqueda manual)",false,()->manualSmsSearch());sms.addView(manualSearchButton);manualSearchButton.setVisibility(View.GONE);
        pasteButton=button("Pegar mensaje copiado",false,()->pasteSelectedSms());sms.addView(pasteButton);
        keyboardPasteButton=button("Pegar desde el teclado",false,()->showKeyboardPaste());sms.addView(keyboardPasteButton);keyboardPasteButton.setVisibility(View.GONE);
        TextView rawLabel=txt("Mensaje recibido · solo lectura",14,INK,true);rawLabel.setPadding(0,dp(10),0,dp(4));sms.addView(rawLabel);
        manualSms=txt("",14,INK,false);manualSms.setHint("Aquí aparecerá el SMS copiado.");manualSms.setHintTextColor(MUTED);
        manualSms.setBackground(shape(SMS_SURFACE,ACCENT));manualSms.setPadding(dp(12),dp(10),dp(12),dp(10));manualSms.setMinHeight(dp(74));manualSms.setMaxHeight(dp(180));
        manualSms.setVerticalScrollBarEnabled(true);manualSms.setMovementMethod(new android.text.method.ScrollingMovementMethod());
        sms.addView(manualSms,new LinearLayout.LayoutParams(-1,-2));
        smsState=txt("Sin SMS para comparar. Busca el mensaje del banco y pega el texto.",13,MUTED,false);sms.addView(smsState);
        verdict=txt("Todavía no hay una comparación.",15,NOTICE,true);verdict.setPadding(dp(4),dp(12),dp(4),dp(3));sms.addView(verdict);
        resultRows=new LinearLayout(this);resultRows.setOrientation(LinearLayout.VERTICAL);sms.addView(resultRows);
        imageResultButton=button("Ver comprobante (imagen) y comparación",false,()->showViewer());sms.addView(imageResultButton);
        if(BuildConfig.AUTO_CAPTURE)sms.addView(button("Buscar automáticamente",false,()->{
            if(automaticResult||currentSms!=null){Toast.makeText(this,"Inicia una nueva comparación para otro pago.",Toast.LENGTH_SHORT).show();return;}
            if(!CaptureSettings.enabled(this)){showCaptureSettings();return;}
            manualThisReceipt=false;startAutomatic();
        }));
        sms.addView(button("Volver atrás (comprobante)",false,()->showStep(2)));
        sms.addView(button("Listo / Nueva comparación",true,()->{if(autoChecking)return;clear();showStep(startStep());}));
        sms.addView(txt(BuildConfig.AUTO_CAPTURE?"Con tu autorización, CuadraYA procesa avisos bancarios localmente. El pegado manual sigue disponible. Ninguna coincidencia acredita fondos.":"Esta versión manual solo compara el mensaje compartido o pegado y no confirma fondos.",12,MUTED,false));
        selector.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(AdapterView<?> parent,View view,int pos,long id){
                BankEngine.Bank b=BankEngine.Bank.values()[pos];
                if(b!=selected){selected=b;prefs.edit().putString("bank",b.name()).putBoolean("bank_confirmed",false).apply();clear();updateProfile();}
            }
            @Override public void onNothingSelected(AdapterView<?> p){}
        });
        updateProfile();searchActionState(false);refreshViewerButtons();showStep(startStep());welcomeOrReceive(getIntent());
    }
    private Dialog welcomeDialog;
    private void welcomeOrReceive(Intent intent){
        if(prefs.getBoolean("welcome_accepted_v1",false)){receiveShared(intent);return;}
        if(welcomeDialog!=null&&welcomeDialog.isShowing())return;
        Dialog dialog=new Dialog(this);welcomeDialog=dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(shape(PAPER,0)); panel.setPadding(dp(23),dp(22),dp(23),dp(22));
        panel.addView(txt("Bienvenido a CuadraYA",24,BRAND,true));
        TextView intro=txt("Compara el capture con tu SMS al toque.",16,INK,true);intro.setPadding(0,dp(9),0,dp(13));panel.addView(intro);
        panel.addView(txt("CuadraYA lee el capture de Pago Móvil con OCR y compara sus datos con un aviso bancario. El modo automático, si está disponible, exige tu consentimiento.",15,INK,false));
        String[] points={
            "No somos un banco ni tenemos conexión con entidades bancarias.",
            "La coincidencia no garantiza que los fondos estén acreditados en tu cuenta.",
            "La lectura ocurre en tu teléfono. No enviamos datos a terceros. El bloqueo de comprobantes repetidos conserva identificadores locales. El historial de resultados es opcional. Puedes revisar y autorizar por separado la detección de avisos bancarios."
        };
        for(String point:points){TextView item=txt("•  "+point,15,INK,false);item.setPadding(0,dp(12),0,0);panel.addView(item);}
        TextView note=txt("La verificación definitiva del saldo es responsabilidad del comercio a través de su banca.",14,MUTED,false);
        note.setPadding(0,dp(14),0,dp(12));panel.addView(note);
        panel.addView(button("Entendido, empezar",true,()->{
            prefs.edit().putBoolean("welcome_accepted_v1",true).apply();
            dialog.dismiss();receiveShared(getIntent());
        }));
        scroll.addView(panel);dialog.setContentView(scroll);dialog.setCancelable(false);
        dialog.setOnDismissListener(d->{if(welcomeDialog==dialog)welcomeDialog=null;});
        dialog.show();Window window=dialog.getWindow();
        if(window!=null){window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));window.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels-dp(26),dp(460)),-2);}
    }
    private void showStep(int step){
        // Central guard: every route, including external shares and fast mode, must pass the same checks.
        if(autoChecking&&step!=3)return;
        if(step==3&&!canAdvanceSms())step=2;
        if(step!=3){if(!automaticResult)autoTicket++;dismissKeyboardPaste();dismissBankNotice();}
        currentStep=step;updateSmsHint();
        bankStep.setVisibility(step==1?View.VISIBLE:View.GONE);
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
        if(duplicateWarning!=null){
            duplicateWarning.setVisibility(duplicateReceipt?View.VISIBLE:View.GONE);
            if(duplicateReceipt&&currentReceipt!=null)duplicateDetails.setText("Referencia: "+present(currentReceipt.reference,false)+" · Fecha: "+present(currentReceipt.date,false));
        }
        if(proofManualButton!=null)proofManualButton.setEnabled(!duplicateReceipt&&!receiptBlocked&&!autoChecking&&!automaticResult);
        if(continueSmsButton!=null){
            continueSmsButton.setEnabled(canAdvanceSms());
            continueSmsButton.setText(duplicateReceipt?"Continuar (bloqueado)":"Continuar (SMS banco)");
        }
    }
    private void invalidateComparison(){
        comparisonSnapshot=null;comparisonSummary=null;comparedReceipt=null;if(verdict!=null){verdict.setVisibility(View.VISIBLE);verdict.setTextColor(NOTICE);}
        if(resultRows!=null)resultRows.removeAllViews();refreshViewerButtons();dismissViewer();
    }
    private void goToSmsStep(){
        if(!canAdvanceSms()){
            showStep(2);
            if(!duplicateReceipt)ocrState.setText(ocrBusy||referenceChecking?"Espera a que termine la verificación.":
                "Faltan datos legibles para continuar. Captura o importa nuevamente el comprobante.");
            return;
        }
        showStep(3);
        if(currentSms!=null)compareWhenReady();else if(CaptureSettings.enabled(this)&&!manualThisReceipt)startAutomatic();
    }
    private void searchActionState(boolean alreadySearched){
        if(searchButton==null||pasteButton==null)return;
        if(!alreadySearched){lastSearchAction=null;if(manualSearchButton!=null)manualSearchButton.setVisibility(View.GONE);}
        searchButton.setText(alreadySearched?"Buscar SMS nuevamente":"Buscar SMS por referencia");
        styleButton(searchButton,!alreadySearched);
        styleButton(pasteButton,alreadySearched);
    }
    @Override public void onBackPressed(){
        if(autoChecking)return;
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
        LinearLayout brand=new LinearLayout(this);brand.setOrientation(LinearLayout.HORIZONTAL);brand.setGravity(Gravity.CENTER_VERTICAL);brand.setBackground(shape(BRAND,0));brand.setPadding(dp(13),dp(14),dp(13),dp(14));
        ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.ic_cuadraya);mark.setContentDescription(null);
        brand.addView(mark,new LinearLayout.LayoutParams(dp(46),dp(46)));
        LinearLayout wording=new LinearLayout(this);wording.setOrientation(LinearLayout.VERTICAL);
        wording.setPadding(dp(12),0,0,0);
        TextView wordmark=txt("CuadraYA",27,PAPER,true);wordmark.setIncludeFontPadding(false);wordmark.setLetterSpacing(-0.035f);
        wording.addView(wordmark);wording.addView(txt("Compara el capture con tu SMS al toque.",12,PAPER,false));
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
        int foreground=primary?INK:BRAND;
        android.content.res.ColorStateList textColor=new android.content.res.ColorStateList(
            new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
            new int[]{DISABLED_INK,foreground});
        b.setTextColor(textColor);b.setBackgroundTintList(null);
        android.graphics.drawable.StateListDrawable background=new android.graphics.drawable.StateListDrawable();
        background.addState(new int[]{-android.R.attr.state_enabled},shape(DISABLED,0));
        background.addState(new int[]{},new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x261b365d),
            shape(primary?ACCENT:SECONDARY,primary?0:LINE),null));
        b.setBackground(background);b.setStateListAnimator(null);
    }
    private Button button(String text,boolean primary,Runnable action){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(14);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));b.setLetterSpacing(0);
        styleButton(b,primary);b.setMinHeight(dp(48));b.setPadding(dp(12),dp(9),dp(12),dp(9));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(8);b.setLayoutParams(p);b.setOnClickListener(v->action.run());return b;
    }
    @Override protected void onResume(){super.onResume();activityResumed=true;CaptureSettings.maybeRebind(this);refreshListening();autoHandler.removeCallbacks(statusPoll);autoHandler.post(statusPoll);if(returningFromSettings){returningFromSettings=false;if(captureDialog!=null&&captureDialog.isShowing())showCaptureSettings();}}
    @Override protected void onPause(){super.onPause();activityResumed=false;autoHandler.removeCallbacks(statusPoll);}
    private void refreshListening(){
        if(listeningStatus==null)return;
        boolean active=CaptureSettings.active(this);
        String status=BuildConfig.AUTO_CAPTURE?(active?"● Detección automática activa":"○ Detección automática desactivada · Activar"):"Modo manual · Ajustes";
        if(BuildConfig.AUTO_CAPTURE&&CaptureSettings.enabled(this)&&!active)status="○ Conectando detección automática…";
        listeningStatus.setText(status);
        if(captureDialogStatus!=null&&captureDialog!=null&&captureDialog.isShowing()){
            captureDialogStatus.setText(active?"✓ Detección activa · modo manual disponible":CaptureSettings.enabled(this)?"Conectando… puedes usar el modo manual":"Modo manual disponible");
            captureDialogStatus.setTextColor(active?MATCH:MUTED);
        }
        listeningStatus.setTextColor(active?MATCH:MUTED);
    }
    private void stopAutomatic(){autoTicket++;autoChecking=false;setManualButtons(true);}
    private void setManualButtons(boolean enabled){
        for(Button b:new Button[]{searchButton,pasteButton,manualSearchButton,keyboardPasteButton,proofManualButton,smsManualModeButton})if(b!=null)b.setEnabled(enabled);
    }
    private boolean manualAllowed(){
        if(automaticResult){Toast.makeText(this,"Este aviso ya fue conciliado. Inicia una nueva comparación.",Toast.LENGTH_SHORT).show();return false;}
        if(autoChecking){Toast.makeText(this,"Espera a que termine la búsqueda local.",Toast.LENGTH_SHORT).show();return false;}
        autoTicket++;manualThisReceipt=true;
        clearAutomaticReview();
        if(automaticStatus!=null){if(sourceReviewForReceipt)automaticMessage("! Origen no verificado. Comprueba el movimiento en el banco antes de aceptar.",NOTICE);else automaticStatus.setVisibility(View.GONE);}
        return true;
    }
    private void chooseManual(){
        if(!manualAllowed())return;
        if(duplicateReceipt){showStep(2);return;}
        if(canAdvanceSms()){
            showStep(3);
            automaticMessage(sourceReviewForReceipt?"! Origen no verificado. Comprueba los fondos en tu banco antes de aceptar.":"Modo manual para esta comparación. Busca, comparte o pega el SMS recibido.",sourceReviewForReceipt?NOTICE:BRAND);
        }else{
            showStep(2);
            ocrState.setText("Modo manual: escanea o importa el comprobante para buscar su SMS.");
            Toast.makeText(this,"Primero escanea el comprobante",Toast.LENGTH_SHORT).show();
        }
    }
    private void startAutomatic(){
        if(!CaptureSettings.enabled(this)||manualThisReceipt||!canAdvanceSms()||automaticResult||autoChecking||currentSms!=null)return;
        clearAutomaticReview();
        int ticket=++autoTicket;autoDeadline=SystemClock.elapsedRealtime()+15000;
        automaticMessage("Buscando pago recibido…",BRAND);
        automaticAttempt(ticket,imageSequence,currentReceipt,selected);
    }
    private void automaticMessage(String msg,int color){
        automaticStatus.setVisibility(View.VISIBLE);automaticStatus.setText(msg);automaticStatus.setTextColor(color);
        automaticStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    }
    private void automaticAttempt(int ticket,int seq,BankEngine.Receipt receipt,BankEngine.Bank bank){
        if(ticket!=autoTicket||seq!=imageSequence||!canAdvanceSms()||!CaptureSettings.enabled(this)||currentSms!=null||isFinishing()||isDestroyed())return;
        autoChecking=true;setManualButtons(false);
        PaymentRepository.get(this).match(receipt,bank,res->runOnUiThread(()->{
            if(ticket!=autoTicket||seq!=imageSequence||isFinishing()||isDestroyed())return;
            autoChecking=false;setManualButtons(true);
            // Review details only when a single, trusted, received candidate is available.
            // No currentSms, ledger consume, history record or automaticResult flag for rejects.
            if(res.status!=PaymentMatcher.Status.MATCH&&res.status!=PaymentMatcher.Status.ALREADY_USED){
                BankEngine.Comparison review=PaymentMatcher.reviewDetails(receipt,res);
                if(review!=null)displayComparison(receipt,review,ResultSummary.fromAutomaticReview(review,res.status));
                else clearAutomaticReview();
            }
            switch(res.status){
                case MATCH:
                    automaticResult=true;sourceReviewForReceipt=false;currentSms=res.candidate.payment();setManualButtons(false);
                    manualSms.setText("Aviso detectado · "+bank.label+"\nMonto: Bs. "+currentSms.amount()+"\nReferencia: "+currentSms.reference+"\n"+currentSms.date+" "+currentSms.time);
                    automaticMessage("✓ COINCIDENCIA DE AVISO: referencia exacta, monto exacto y fecha/hora dentro de la ventana configurada. Verifica los fondos en tu banco.",MATCH);
                    showStep(3);compareWhenReady();if(!activityResumed)CaptureSettings.alertLateMatch(this);break;
                case ALREADY_USED:
                    clearAutomaticReview();duplicateReceipt=true;receiptBlocked=true;readDecision=ReceiptReadGuard.Decision.DUPLICATE;
                    ocrState.setText("Referencia ya utilizada. No puedes pasar al paso 3.");showStep(2);break;
                case NOT_FOUND:
                    if(SystemClock.elapsedRealtime()<autoDeadline){
                        automaticMessage("No encontrado todavía. Volveremos a buscar durante unos segundos. También puedes buscar el SMS manualmente.",MUTED);
                        autoHandler.postDelayed(()->automaticAttempt(ticket,seq,receipt,bank),3000);
                    }else automaticMessage("NO ENCONTRADO TODAVÍA · Usa el SMS manual o vuelve a buscar.",NOTICE);
                    break;
                case AMOUNT_DIFFERENT:automaticMessage("! MONTO DIFERENTE · No entregues el producto sin verificar el pago en tu banco.",DUPLICATE_RED);break;
                case TIME_DIFFERENT:automaticMessage("! FECHA/HORA FUERA DE LA VENTANA · Revisa el aviso original.",DUPLICATE_RED);break;
                case UNVERIFIED_SOURCE:
                    sourceReviewForReceipt=true;
                    automaticMessage("! AVISO POR REVISAR · El remitente no está verificado. Comprueba el movimiento directamente en tu banco. Puedes comparar el SMS manualmente.",NOTICE);
                    if(SystemClock.elapsedRealtime()<autoDeadline)autoHandler.postDelayed(()->automaticAttempt(ticket,seq,receipt,bank),3000);
                    break;
                case PARTIAL_REVIEW:automaticMessage("Referencia parcial encontrada. Comprueba el aviso original; no se concilia automáticamente.",NOTICE);break;
                case NEEDS_REVIEW:automaticMessage("! DATOS POR REVISAR · No se concilió el aviso. Verifica los datos en tu banco.",DUPLICATE_RED);break;
                case SOURCE_CONFLICT:case AMBIGUOUS:automaticMessage("! Avisos contradictorios o múltiples. Comprueba el banco.",DUPLICATE_RED);break;
                default:automaticMessage("No se pudo conciliar automáticamente. Revisa los datos o usa el SMS manual.",NOTICE);
            }
        }));
    }
    private void openSystemSettings(String action){
        try{returningFromSettings=true;startActivity(new Intent(action));}catch(Exception e){returningFromSettings=false;Toast.makeText(this,"Consulta los ajustes del sistema.",Toast.LENGTH_LONG).show();}
    }
    private void dialogPanel(Dialog dialog,LinearLayout panel){
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);dialog.setContentView(scroll);dialog.show();
        if(dialog.getWindow()!=null){dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));dialog.getWindow().setLayout(Math.min(dp(460),getResources().getDisplayMetrics().widthPixels-dp(24)),Math.min(dp(660),getResources().getDisplayMetrics().heightPixels-dp(64)));}
    }
    private LinearLayout settingsPanel(String title){
        LinearLayout p=new LinearLayout(this);p.setOrientation(LinearLayout.VERTICAL);p.setPadding(dp(18),dp(18),dp(18),dp(18));p.setBackground(shape(PAPER,LINE));p.addView(txt(title,22,BRAND,true));return p;
    }
    private void setupLine(LinearLayout p,String label,boolean ok){TextView t=txt((ok?"✓ ":"○ ")+label,14,ok?MATCH:DUPLICATE_RED,true);t.setPadding(0,dp(12),0,dp(4));p.addView(t);}
    private void showCaptureSettings(){
        if(captureDialog!=null&&captureDialog.isShowing())captureDialog.dismiss();
        Dialog d=new Dialog(this);captureDialog=d;d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout p=settingsPanel("Detección automática");
        p.addView(txt("Banco receptor: "+selected.label,16,BRAND,true));
        captureDialogStatus=txt("",14,MUTED,true);captureDialogStatus.setPadding(0,dp(8),0,dp(8));p.addView(captureDialogStatus);
        if(!BuildConfig.AUTO_CAPTURE){
            p.addView(txt("Esta compilación conserva la comparación manual.",14,MUTED,false));
            p.addView(button("Cerrar",true,d::dismiss));dialogPanel(d,p);refreshListening();return;
        }
        if(!CaptureSettings.consent(this)){
            p.addView(txt("Autoriza una sola vez. Android entrega notificaciones a CuadraYA; la app filtra localmente los avisos de recepción del banco elegido. Descarta códigos y mensajes ajenos, no guarda el SMS completo ni envía datos. Si el remitente es desconocido, el aviso queda por revisar. Se reconoce la app bancaria del catálogo instalada desde Play y se conserva su firma. Una coincidencia de aviso no acredita fondos.",14,INK,false));
            p.addView(button("Aceptar y activar detección",true,()->{
                CaptureSettings.enable(this);
                if(CaptureSettings.notificationAccess(this)){CaptureSettings.maybeRebind(this);showCaptureSettings();}
                else openSystemSettings(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            }));
            p.addView(button("Continuar en modo manual",false,()->{confirmBank();d.dismiss();if(currentStep==1)showStep(2);}));
            dialogPanel(d,p);refreshListening();return;
        }
        if(!CaptureSettings.notificationAccess(this)){
            p.addView(txt("Falta activar el acceso a notificaciones. Elige CuadraYA en los ajustes de Android. Si el sistema no lo permite, puedes seguir en modo manual.",14,INK,false));
            p.addView(button("Autorizar notificaciones",true,()->openSystemSettings(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        }else{
            p.addView(txt("No tienes que introducir números de teléfono. Los avisos reconocidos se comparan al escanear; los remitentes nuevos quedan por revisar. Siempre puedes usar la comparación manual.",14,INK,false));
        }
        p.addView(button("Empezar a comparar",true,()->{confirmBank();d.dismiss();if(currentStep==1)showStep(2);}));
        p.addView(button("Probar detección local",false,()->runCaptureDemo()));
        p.addView(button("Ajustes avanzados",false,()->{d.dismiss();showAdvancedCaptureSettings();}));
        p.addView(button("Desactivar detección",false,()->{
            if(autoChecking){Toast.makeText(this,"Espera a que termine la búsqueda local.",Toast.LENGTH_SHORT).show();return;}
            CaptureSettings.prefs(this).edit().putBoolean("consent",false).putBoolean("sms_consent",false).remove("consent_at").apply();
            stopAutomatic();if(automaticResult)setManualButtons(false);refreshListening();d.dismiss();
        }));
        p.addView(button("Cerrar",false,d::dismiss));dialogPanel(d,p);refreshListening();
    }
    private void showAdvancedCaptureSettings(){
        if(captureDialog!=null&&captureDialog.isShowing())captureDialog.dismiss();
        Dialog d=new Dialog(this);captureDialog=d;captureDialogStatus=null;d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout p=settingsPanel("Ajustes avanzados");
        p.addView(txt("Estas opciones no son necesarias para empezar.",13,MUTED,false));
        PowerManager pm=getSystemService(PowerManager.class);
        setupLine(p,"Estado de batería",pm!=null&&pm.isIgnoringBatteryOptimizations(getPackageName()));
        p.addView(button("Revisar ajustes de batería",false,()->openSystemSettings(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)));
        p.addView(txt("Úsalo solo si el sistema suspende la detección. El modo manual no depende de este ajuste.",13,MUTED,false));
        if(BuildConfig.SMS_CAPTURE){
            setupLine(p,"Recepción directa de nuevos SMS (opcional)",CaptureSettings.smsAccess(this));
            p.addView(button("Autorizar recepción SMS",false,()->new AlertDialog.Builder(this).setTitle("Recepción SMS opcional")
                .setMessage("Android entrega los nuevos SMS. Solo se reconocen avisos de recepción del banco elegido. Los remitentes no verificados quedan por revisar; no se lee la bandeja de entrada.")
                .setNegativeButton("Cancelar",null).setPositiveButton("Autorizar",(x,y)->{CaptureSettings.prefs(this).edit().putBoolean("sms_consent",true).apply();requestPermissions(new String[]{"android.permission.RECEIVE_SMS"},302);}).show()));
        }
        PaymentRepository repo=PaymentRepository.get(this);
        EditText retention=new EditText(this);retention.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);retention.setText(String.valueOf(repo.retentionDays()));p.addView(txt("Retención local (días, 1–90)",13,MUTED,true));p.addView(retention);
        EditText window=new EditText(this);window.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);window.setText(String.valueOf(repo.window()));p.addView(txt("Ventana de conciliación (minutos, 1–120)",13,MUTED,true));p.addView(window);
        p.addView(button("Guardar ajustes",false,()->{try{int n=Integer.parseInt(retention.getText().toString()),w=Integer.parseInt(window.getText().toString());if(n<1||n>90||w<1||w>120)throw new NumberFormatException();repo.options().edit().putInt("retention",n).putInt("window",w).apply();repo.cleanup();Toast.makeText(this,"Ajustes guardados",Toast.LENGTH_SHORT).show();}catch(NumberFormatException e){Toast.makeText(this,"Revisa los valores permitidos",Toast.LENGTH_SHORT).show();}}));
        long last=CaptureSettings.heartbeat(this);p.addView(txt("Último aviso bancario procesable: "+(last==0?"ninguno todavía":new java.text.SimpleDateFormat("dd/MM HH:mm:ss",Locale.getDefault()).format(new Date(last))),13,MUTED,false));
        CheckBox lateAlert=new CheckBox(this);lateAlert.setText("Avisarme si la coincidencia llega con la app en segundo plano");lateAlert.setTextColor(INK);lateAlert.setChecked(CaptureSettings.prefs(this).getBoolean("late_alert",false));p.addView(lateAlert);
        lateAlert.setOnCheckedChangeListener((v,checked)->{
            CaptureSettings.prefs(this).edit().putBoolean("late_alert",checked).apply();
            if(checked&&Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},303);
        });
        p.addView(button("Volver",true,()->{d.dismiss();showCaptureSettings();}));dialogPanel(d,p);
    }
    private void runCaptureDemo(){
        Toast.makeText(this,"Verificando motor y almacenamiento aislado…",Toast.LENGTH_SHORT).show();
        PaymentRepository.get(this).demo(selected,ok->runOnUiThread(()->{
            if(isFinishing()||isDestroyed())return;
            new AlertDialog.Builder(this).setTitle(ok?"Prueba local correcta":"La prueba no coincidió").setMessage("Simulación de extracción, persistencia Room temporal, conciliación y bloqueo de reutilización. No genera un pago real ni verifica la entrega de notificaciones del banco.").setPositiveButton("Cerrar",null).show();
        }));
    }
    private void showReceivedPayments(){
        Dialog d=new Dialog(this);d.requestWindowFeature(Window.FEATURE_NO_TITLE);LinearLayout p=settingsPanel("Pagos recibidos");
        p.addView(txt("Hoy · hora de Venezuela. Avisos locales, no certificación de fondos.",13,MUTED,false));
        EditText query=new EditText(this);query.setSingleLine();query.setHint("Buscar banco o referencia");p.addView(query);
        LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);p.addView(list);
        list.addView(txt("Cargando…",14,MUTED,false));
        PaymentRepository repo=PaymentRepository.get(this);
        java.util.List<PaymentEntry> rows=new ArrayList<>();
        Runnable render=()->{
            list.removeAllViews();String q=BankEngine.normalized(query.getText().toString());int shown=0;
            for(PaymentEntry row:rows){String bank=BankEngine.Bank.valueOf(row.bank).label;String ref=row.reference==null?"No consta":row.reference;
                if(!BankEngine.normalized(bank+" "+ref+" "+row.state+" "+(row.review==null?"":row.review)).contains(q))continue;shown++;
                list.addView(rule());String amount=row.cents<=0?"Sin interpretar":"Bs. "+String.format(Locale.US,"%d,%02d",row.cents/100,row.cents%100);
                list.addView(txt(amount+" · "+bank,15,BRAND,true));
                if("por revisar".equals(row.state))list.addView(txt("! POR REVISAR · Origen no verificado · "+(row.time==null?"Hora no consta":row.time),13,DUPLICATE_RED,true));
                else list.addView(txt("Ref. "+ref+" · "+(row.time==null?"Hora no consta":row.time)+" · "+row.state,13,"conciliado".equals(row.state)?MATCH:MUTED,false));
                if(row.review!=null)list.addView(txt(row.review,12,MUTED,false));
            }if(shown==0)list.addView(txt("No hay avisos para mostrar.",14,MUTED,false));
        };
        query.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){render.run();}public void afterTextChanged(android.text.Editable e){}});
        p.addView(button("Borrar avisos por revisar / sin interpretar",false,()->repo.deleteUnknown(()->runOnUiThread(()->{d.dismiss();showReceivedPayments();}))));
        p.addView(button("Borrar lista local",false,()->new AlertDialog.Builder(this).setTitle("Borrar datos de pagos").setMessage("Se borrará la lista local. Los identificadores de referencias ya utilizadas seguirán bloqueados.").setNegativeButton("Cancelar",null).setPositiveButton("Borrar",(x,y)->repo.deleteAll(()->runOnUiThread(()->{d.dismiss();showReceivedPayments();}))).show()));
        p.addView(button("Cerrar",true,d::dismiss));dialogPanel(d,p);
        repo.today(result->runOnUiThread(()->{if(!d.isShowing())return;if(result==null){list.removeAllViews();list.addView(txt("No se pudo abrir la lista local.",14,DUPLICATE_RED,true));return;}rows.addAll(result);render.run();}));
    }
    private void updateProfile(){
        bankNote.setText("Banco donde recibes tus pagos. Se guarda automáticamente.");if(activeBank!=null)activeBank.setText("Banco receptor: "+selected.label);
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
        // it does not grant CuadraYA access to WhatsApp or to the whole directory.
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
    private void capture(){openCamera(true);}
    private void captureNormal(){
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{android.Manifest.permission.CAMERA},29);return;
        }
        openCamera(false);
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code==303){if(results.length==0||results[0]!=PackageManager.PERMISSION_GRANTED)CaptureSettings.prefs(this).edit().putBoolean("late_alert",false).apply();if(captureDialog!=null&&captureDialog.isShowing())showCaptureSettings();return;}
        if(code==302){refreshListening();if(captureDialog!=null&&captureDialog.isShowing()){captureDialog.dismiss();showCaptureSettings();}return;}
        if(code==29){
            if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)openCamera(false);
            else ocrState.setText("Sin permiso de cámara. Importa una imagen desde la galería o comparte el comprobante.");
        }
    }
    private void openCamera(boolean smart){
        imageBank=selected;
        try{
            File dir=photoDirectory();if(!dir.exists()&&!dir.mkdirs())throw new java.io.IOException("cache");
            if(pendingPhoto!=null)pendingPhoto.delete();
            pendingPhoto=File.createTempFile("proof-",".jpg",dir);
            Uri uri=FileProvider.getUriForFile(this,getPackageName()+".photos",pendingPhoto);
            Intent camera=smart?new Intent(this,SmartCaptureActivity.class):new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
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
            if(result!=RESULT_OK){photo.delete();ocrState.setText("Fotografía cancelada.");if(data!=null&&data.getBooleanExtra("normal_camera",false))captureNormal();return;}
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
        panel.addView(txt("CuadraYA",13,BRAND,true));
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
        showPhotoReview("Necesitamos una foto más clara",missing+"Encuadra el comprobante completo, acerca el teléfono, toca los números para enfocar y espera a que se vean nítidos. Evita reflejos y usa la cámara sin flash al fotografiar otra pantalla.",r!=null);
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
        // A valid scan must claim the operation before exposing a route into the SMS step.
        // The SQLite commit and legacy migration are independent of the history switch.
        admittedSequence=-1;
        if(receiptLedger.migrate(history.legacyReceiptIds()))readDecision=receiptLedger.register(r);
        else readDecision=ReceiptReadGuard.Decision.STORAGE_ERROR;
        duplicateReceipt=readDecision==ReceiptReadGuard.Decision.DUPLICATE;
        if(readDecision==ReceiptReadGuard.Decision.NEW_READ)admittedSequence=request;
        referenceChecking=readDecision==ReceiptReadGuard.Decision.NEW_READ;
        fillReceipt(r);
        if(duplicateReceipt){
            pendingAutoCompare=false;clearSelectedSms();
            ocrState.setText("Comprobante ya registrado. Esta operación está bloqueada.");
            verdict.setText("Comprobante ya leído. Operación bloqueada.");
            showStep(2);return;
        }
        if(readDecision!=ReceiptReadGuard.Decision.NEW_READ){
            receiptBlocked=true;pendingAutoCompare=false;
            if(readDecision==ReceiptReadGuard.Decision.STORAGE_ERROR){
                ocrState.setText("No se pudo comprobar el registro local de duplicados. Por seguridad, no puedes continuar. Vuelve a abrir CuadraYA e inténtalo otra vez.");
            }else{
                ocrState.setText("No se pudo identificar con seguridad el monto, la referencia y la fecha. Repite el comprobante para continuar.");
            }
            verdict.setText("Falta un comprobante nuevo y legible.");
            showStep(2);
            if(readDecision==ReceiptReadGuard.Decision.INCOMPLETE&&request==cameraImageSequence)showRetake(r);
            return;
        }
        ocrState.setText("Comprobando referencias ya utilizadas…");
        BankEngine.Bank receiptBank=ReceiptHistoryKey.receivingBank(receiving,r);
        PaymentRepository.get(this).checkUsed(receiptBank,r.reference,used->runOnUiThread(()->{
            if(!readingCurrent(request,receiving))return;
            referenceChecking=false;
            if(used==null||used){
                receiptBlocked=true;duplicateReceipt=Boolean.TRUE.equals(used);
                readDecision=duplicateReceipt?ReceiptReadGuard.Decision.DUPLICATE:ReceiptReadGuard.Decision.STORAGE_ERROR;
                ocrState.setText(duplicateReceipt?"Referencia ya utilizada. No puedes pasar al paso 3.":"No fue posible verificar la referencia local. Operación bloqueada.");
                refreshViewerButtons();showStep(2);return;
            }
            finishAdmittedReceipt(request,r,retried,conflict);
        }));
    }
    private void finishAdmittedReceipt(int request,BankEngine.Receipt r,boolean retried,boolean conflict){
        String message="Comprobante nuevo registrado. Consulta los datos y pulsa Continuar (SMS banco).";
        if(retried)message="Lecturas automáticas de la foto. "+message;
        if(conflict)message="Lecturas diferentes: los campos dudosos quedan sin identificar. "+message;
        ocrState.setText(message);
        verdict.setText("Comprobante listo. Busca y pega el SMS en el paso 3.");
        updateSmsHint();refreshViewerButtons();
        if(pendingAutoCompare){pendingAutoCompare=false;if(currentStep==3)compareWhenReady();}
        if(currentStep==2&&PhotoReview.prompt(request==cameraImageSequence,r)){showRetake(r);return;}
        // Preserve the visible extraction in assisted mode. Quick mode shows a read-only summary on the next step.
        if(currentStep==2&&r.basic()&&!conflict&&canAdvanceSms()&&CaptureSettings.enabled(this)&&!manualThisReceipt){showStep(3);startAutomatic();}
        else if(currentStep==2&&manualThisReceipt&&canAdvanceSms()){showStep(3);automaticMessage("Modo manual para esta comparación. Busca o comparte el SMS recibido.",BRAND);}
        else if(currentStep==2&&quick()&&prefs.getBoolean("bank_confirmed",false)&&r.basic()&&!conflict&&canAdvanceSms()){showStep(3);}

    }
    private void imageFailed(int request,BankEngine.Bank receiving){
        if(!readingCurrent(request,receiving))return;
        ocrBusy=false;refreshViewerButtons();if(currentStep!=1)showStep(2);ocrState.setText("No se pudo leer la imagen. Repite la fotografía o importa otra.");
        verdict.setText("Falta un comprobante legible.");
        if(currentStep==2&&request==cameraImageSequence)showRetake(null);
    }
    // Camera-only pipeline. Retain the file until the final pass; process one
    // bounded bitmap at a time and never overwrite conflicting OCR evidence.
    private void cameraPass(File photo,int request,BankEngine.Bank receiving,List<BankEngine.Receipt> readings,int pass){
        if(!readingCurrent(request,receiving)){photo.delete();return;}
        PhotoEnhancer.Mode mode=PhotoEnhancer.Mode.values()[pass];
        if(pass==1)ocrState.setText("Mejorando el contraste y leyendo de nuevo…");
        if(pass==2)ocrState.setText("Ajustando la lectura de la pantalla en la misma foto…");
        try{
            photoWorker.execute(()->{
                android.graphics.Bitmap decoded=null;
                try{decoded=PhotoEnhancer.prepare(photo,mode);}catch(Exception|OutOfMemoryError ignored){}
                final android.graphics.Bitmap bitmap=decoded;
                runOnUiThread(()->{
                    if(!readingCurrent(request,receiving)){if(bitmap!=null)bitmap.recycle();photo.delete();return;}
                    if(bitmap==null){nextCameraPass(photo,request,receiving,readings,pass);return;}
                    try{
                        recognizer.process(InputImage.fromBitmap(bitmap,0)).addOnCompleteListener(task->{
                            try{
                                if(!readingCurrent(request,receiving)){photo.delete();return;}
                                if(task.isSuccessful()){
                                    BankEngine.Receipt receipt=parseOcr(task.getResult());
                                    // A rejected/unsafe transcription never becomes valid by enhancement.
                                    if(receipt==null){photo.delete();finishReceipt(request,receiving,null,pass>0,false);return;}
                                    readings.add(receipt);
                                }
                            }catch(RuntimeException e){
                                photo.delete();imageFailed(request,receiving);return;
                            }finally{bitmap.recycle();}
                            nextCameraPass(photo,request,receiving,readings,pass);
                        });
                    }catch(RuntimeException|OutOfMemoryError e){
                        bitmap.recycle();nextCameraPass(photo,request,receiving,readings,pass);
                    }
                });
            });
        }catch(java.util.concurrent.RejectedExecutionException e){photo.delete();imageFailed(request,receiving);}
    }
    private void nextCameraPass(File photo,int request,BankEngine.Bank receiving,List<BankEngine.Receipt> readings,int pass){
        if(!readingCurrent(request,receiving)){photo.delete();return;}
        ReceiptMerge.Result merged=ReceiptMerge.combineAll(readings);
        // Try contrast for an incomplete first reading. A third, screen-oriented
        // pass is only needed if the essential data remain missing.
        if(PhotoReview.shouldRetry(pass,merged.receipt)){
            cameraPass(photo,request,receiving,readings,pass+1);return;
        }
        photo.delete();
        if(merged.receipt==null)imageFailed(request,receiving);
        else finishReceipt(request,receiving,merged.receipt,pass>0,merged.conflict);
    }
    private void readImage(Uri uri,File temporary){
        if(autoChecking){if(temporary!=null)temporary.delete();Toast.makeText(this,"Espera a que termine la búsqueda local.",Toast.LENGTH_SHORT).show();return;}
        dismissPhotoReview();dismissWhatsAppChoice();
        final int request=++imageSequence;
        clipboardStartedAt=System.currentTimeMillis();
        cameraImageSequence=temporary!=null?request:-1;
        final BankEngine.Bank receiving=imageBank==null?selected:imageBank;
        // New transaction: do not reuse old SMS or fields.
        clearReceiptFields();clearSelectedSms();smsState.setText("Sin SMS para comparar. Busca el mensaje del banco y pega el texto.");
        pendingAutoCompare=false;receiptBlocked=false;ocrBusy=true;
        searchActionState(false);forgetPreview();invalidateComparison();showStep(2);
        verdict.setText("Leyendo el capture…");ocrState.setText("Reconociendo texto en el dispositivo…");
        try{
            photoWorker.execute(()->{
                android.graphics.Bitmap loaded=null;
                try{loaded=ReceiptPreview.load(this,uri);}catch(Exception|OutOfMemoryError ignored){}
                final android.graphics.Bitmap preview=loaded;
                ReceiptFraming.Frame detected=null;
                if(preview!=null)try{
                    detected=ReceiptFraming.find(preview.getWidth(),preview.getHeight(),
                        (y,pixels)->preview.getPixels(pixels,0,preview.getWidth(),0,y,preview.getWidth(),1));
                }catch(RuntimeException|OutOfMemoryError ignored){}
                final ReceiptFraming.Frame frame=detected;
                runOnUiThread(()->{
                    if(!readingCurrent(request,receiving)){if(preview!=null)preview.recycle();if(temporary!=null)temporary.delete();return;}
                    receiptPreview=preview;receiptFrame=frame;refreshViewerButtons();
                    startImageOcr(uri,temporary,request,receiving);
                });
            });
        }catch(java.util.concurrent.RejectedExecutionException e){if(temporary!=null)temporary.delete();imageFailed(request,receiving);}
    }
    private void startImageOcr(Uri uri,File temporary,int request,BankEngine.Bank receiving){
        if(temporary!=null){cameraPass(temporary,request,receiving,new ArrayList<>(),0);return;}
        // Imported screenshots retain their original OCR pipeline.
        try{
            InputImage img=InputImage.fromFilePath(this,uri);
            recognizer.process(img).addOnSuccessListener(resultText->{
                if(!readingCurrent(request,receiving))return;
                finishReceipt(request,receiving,parseOcr(resultText),false,false);
            }).addOnFailureListener(err->imageFailed(request,receiving));
        }catch(Exception|OutOfMemoryError e){imageFailed(request,receiving);}
    }
    private void clearReceiptFields(){sourceReviewForReceipt=false;referenceChecking=false;currentReceipt=null;duplicateReceipt=false;readDecision=ReceiptReadGuard.Decision.INCOMPLETE;admittedSequence=-1;if(amount!=null)for(TextView f:new TextView[]{amount,reference,date,proofTime,receiverBank,originBank,payerPhone})f.setText("No consta");updateSmsHint();refreshViewerButtons();}
    private void fillReceipt(BankEngine.Receipt r){
        currentReceipt=r;
        amount.setText(r.cents>0?r.amount():"No consta");
        reference.setText(present(r.reference,false));date.setText(present(r.date,false));proofTime.setText(present(r.time,false));
        receiverBank.setText(present(r.receiver,false));originBank.setText(present(r.origin,false));payerPhone.setText(present(r.payerPhone,false));
        updateSmsHint();refreshViewerButtons();
    }
    private void clearSelectedSms(){
        stopAutomatic();automaticResult=false;if(automaticStatus!=null)automaticStatus.setVisibility(View.GONE);
        clipboardReadSequence++;dismissKeyboardPaste();dismissBankNotice();
        if(keyboardPasteButton!=null)keyboardPasteButton.setVisibility(View.GONE);
        currentSms=null;
        if(manualSms!=null)manualSms.setText("");
        invalidateComparison();
    }
    private void clear(){
        if(autoChecking)return;
        manualThisReceipt=false;
        dismissPhotoReview();dismissWhatsAppChoice();forgetPreview();searchActionState(false);cameraImageSequence=-1;
        imageSequence++;clipboardStartedAt=System.currentTimeMillis();ocrBusy=false;receiptBlocked=false;pendingAutoCompare=false;
        clearReceiptFields();clearSelectedSms();
        ocrState.setText("Selecciona o fotografía el capture del pago.");
        smsState.setText("Sin SMS para comparar. Busca el mensaje del banco y pega el texto.");verdict.setText("Todavía no hay una comparación.");
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);welcomeOrReceive(intent);}
    private void updateSmsHint(){
        if(smsHint==null)return;
        if(receiptOnSms!=null){
            BankEngine.Receipt r=currentReceipt;
            receiptOnSms.setText(r==null?"":"Comprobante leído · "+(r.cents>0?"Bs. "+r.amount():"Monto no consta")+"\nRef. "+present(r.reference,false)+" · "+present(r.date,false)+" "+present(r.time,false)+"\nBanco receptor: "+present(r.receiver,false)+"\nBanco pagador: "+present(r.origin,false)+" · Tel.: "+present(r.payerPhone,false));
            receiptOnSms.setVisibility(r==null?View.GONE:View.VISIBLE);
        }
        String ref=currentReceipt==null?null:BankEngine.searchReference(currentReceipt.reference);
        smsHint.setText(ref==null?"Primero toma, importa o comparte una fotografía para obtener la referencia.":
            "Referencia: "+ref+"\nBanco receptor: "+selected.label+"\nMantén pulsado el SMS recibido. Si Mensajes ofrece Compartir, elige CuadraYA para comparar directamente. Si no, copia el mensaje y vuelve para pegarlo. Nunca copies códigos de seguridad.");
    }
    private static final String GOOGLE_SEARCH="com.google.android.gms.actions.SEARCH_ACTION";
    private void searchSms(){
        if(!manualAllowed())return;
        String ref=currentReceipt==null?null:BankEngine.searchReference(currentReceipt.reference);
        if(!canSearchSms()){
            smsState.setText("Falta un comprobante con referencia legible.");return;
        }
        searchActionState(true);manualSearchButton.setVisibility(View.GONE);
        clipboardStartedAt=System.currentTimeMillis();
        copySearchReference(ref);
        clearSelectedSms();pendingAutoCompare=false;verdict.setText("Todavía no hay una comparación.");
        String pkg=null;
        try{pkg=Telephony.Sms.getDefaultSmsPackage(this);}catch(SecurityException ignored){}
        // Try the public in-app action first; on a second request try the other public action.
        String first=GOOGLE_SEARCH.equals(lastSearchAction)?Intent.ACTION_SEARCH:GOOGLE_SEARCH;
        String second=GOOGLE_SEARCH.equals(first)?Intent.ACTION_SEARCH:GOOGLE_SEARCH;
        if(pkg!=null&&(launchMessagingSearch(pkg,first,ref)||launchMessagingSearch(pkg,second,ref))){
            smsState.setText("Referencia enviada a Mensajes. Comparte el SMS completo con CuadraYA o cópialo y vuelve para pegarlo.");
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
    // A user-triggered search deliberately places the NEW reference on the clipboard.
    // This replaces the old SMS without reading any clipboard data in the background.
    private void copySearchReference(String ref){
        try{
            ClipboardManager clipboard=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
            if(clipboard!=null){ClipData clip=ClipData.newPlainText("Referencia para buscar",ref);
                if(Build.VERSION.SDK_INT>=33){PersistableBundle meta=new PersistableBundle();meta.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);clip.getDescription().setExtras(meta);}
                clipboard.setPrimaryClip(clip);
            }
        }catch(SecurityException ignored){}
    }
    private void manualSmsSearch(){
        if(!manualAllowed())return;
        
        String ref=currentReceipt==null?null:BankEngine.searchReference(currentReceipt.reference);
        if(!canSearchSms())return;
        clipboardStartedAt=System.currentTimeMillis();
        clearSelectedSms();pendingAutoCompare=false;verdict.setText("Todavía no hay una comparación.");
        copySearchReference(ref);
        String pkg=null;
        try{pkg=Telephony.Sms.getDefaultSmsPackage(this);}catch(SecurityException ignored){}
        try{
            Intent launch=pkg==null?null:getPackageManager().getLaunchIntentForPackage(pkg);
            if(launch==null)launch=Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,Intent.CATEGORY_APP_MESSAGING);
            startActivity(launch);smsState.setText("Búsqueda manual: pega la referencia en la lupa de Mensajes y copia el SMS recibido.");
        }catch(ActivityNotFoundException|SecurityException e){smsState.setText("No se pudo abrir Mensajes. Selecciona el aviso bancario desde la aplicación de tu teléfono.");}
    }
    private void rejectClipboard(String reason){
        rejectImport(reason);
        keyboardPasteButton.setVisibility(View.VISIBLE);
    }
    private void pasteSelectedSms(){
        if(!manualAllowed())return;
        
        String ref=currentReceipt==null?null:BankEngine.searchReference(currentReceipt.reference);
        if(!canSearchSms()){
            rejectImport("Primero necesitas un comprobante con la referencia legible.");return;
        }
        // Some keyboards or clipboard overlays temporarily keep window focus.
        // Retry at most once after the user's explicit tap, never in the background.
        int ticket=++clipboardReadSequence;
        readClipboard(ticket,imageSequence,clipboardStartedAt,ref,false);
    }
    private void readClipboard(int ticket,int request,long started,String ref,boolean retried){
        if(ticket!=clipboardReadSequence||request!=imageSequence||started!=clipboardStartedAt
            ||currentStep!=3||isFinishing()||isDestroyed())return;
        try{
            ClipboardManager clipboard=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip=hasWindowFocus()&&clipboard!=null?clipboard.getPrimaryClip():null;
            if(clip==null&&!retried){
                smsState.setText("Recuperando el mensaje copiado…");
                pasteButton.postDelayed(()->readClipboard(ticket,request,started,ref,true),250);
                return;
            }
            if(clip==null||clip.getItemCount()!=1){
                rejectClipboard("Android no ha entregado un SMS único para pegar. Si está en el portapapeles del teclado, toca Pegar desde el teclado.");return;
            }
            CharSequence value=clip.getItemAt(0).getText();
            if(value==null||value.length()==0){
                rejectClipboard("El elemento copiado no contiene texto accesible. Selecciona el SMS completo desde el teclado o compártelo con CuadraYA.");return;
            }
            if(ClipboardFreshness.referenceOnly(value,ref)){
                rejectClipboard("Solo está copiada la referencia de búsqueda. Copia el SMS completo o selecciónalo desde el portapapeles del teclado.");return;
            }
            if(!ClipboardFreshness.fresh(clip.getDescription().getTimestamp(),started,System.currentTimeMillis())){
                rejectClipboard("No se pudo confirmar que el texto se copió durante esta comparación. Puedes seleccionar el SMS desde el teclado; se comprobará que corresponda a la referencia y fecha actuales.");return;
            }
            importSelectedSms(value);
        }catch(RuntimeException e){
            rejectClipboard("Android no permitió leer el portapapeles. Selecciona el SMS desde el teclado o compártelo con CuadraYA.");
        }
    }
    private void dismissKeyboardPaste(){
        if(keyboardPasteDialog!=null){Dialog d=keyboardPasteDialog;keyboardPasteDialog=null;d.dismiss();}
    }
    private void showKeyboardPaste(){
        if(!manualAllowed())return;
        
        String ref=currentReceipt==null?null:BankEngine.searchReference(currentReceipt.reference);
        if(!canSearchSms())return;
        dismissKeyboardPaste();
        int request=imageSequence;long started=clipboardStartedAt;
        BankEngine.Bank receiving=selected;
        final Dialog dialog=new Dialog(this);keyboardPasteDialog=dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(shape(PAPER,0));panel.setPadding(dp(18),dp(18),dp(18),dp(18));
        panel.addView(txt("Pegar desde el teclado",22,BRAND,true));
        TextView hint=txt("Abre el portapapeles del teclado y toca el SMS completo que copiaste. También puedes mantener pulsado el recuadro y elegir Pegar. El mensaje se importará sin edición.",14,MUTED,false);
        hint.setPadding(0,dp(9),0,dp(10));panel.addView(hint);
        EditText input=new EditText(this);
        input.setHint("Toca aquí y selecciona el SMS");
        input.setTextColor(INK);input.setHintTextColor(MUTED);input.setTextSize(15);
        input.setBackground(shape(SMS_SURFACE,ACCENT));input.setPadding(dp(12),dp(10),dp(12),dp(10));
        input.setMinHeight(dp(90));input.setMaxLines(5);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        // Temporary receiver for a single pasted block. Typing one character at a time,
        // truncation, and editing an imported SMS are not supported.
        input.setFilters(new android.text.InputFilter[]{(source,start,end,dest,dstart,dend)->{
            if(ClipboardFreshness.wholeBlock(dest.length(),end-start))return null;
            if(end>start)hint.setText("Selecciona el SMS completo en el portapapeles del teclado. No escribas la referencia ni edites los datos.");
            return dest.subSequence(dstart,dend);
        }});
        final boolean[] delivered={false};
        input.addTextChangedListener(new android.text.TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){}
            @Override public void afterTextChanged(android.text.Editable text){
                if(delivered[0]||text.length()==0)return;
                delivered[0]=true;String value=text.toString();input.setEnabled(false);
                input.post(()->{
                    if(keyboardPasteDialog!=dialog||request!=imageSequence||started!=clipboardStartedAt
                        ||receiving!=selected||currentStep!=3)return;
                    dismissKeyboardPaste();
                    // The keyboard selection has unknown copy time. Bind it to the
                    // current receipt, rather than automatically importing old history.
                    IncomingSmsFilter.Result filtered=IncomingSmsFilter.inspect(receiving,value);
                    if(filtered.status==IncomingSmsFilter.Status.WRONG_BANK){rejectWrongBank(filtered.detectedBank);return;}
                    if(filtered.status!=IncomingSmsFilter.Status.RECOGNIZED){rejectImport(incomingFilterMessage(filtered.status));return;}
                    if(!ClipboardFreshness.sameReceipt(currentReceipt,filtered.payment,receiving)){
                        rejectClipboard("Ese SMS del teclado no coincide con la referencia y fecha del comprobante actual o no tiene un formato reconocido. Copia el aviso correcto desde Mensajes.");return;
                    }
                    importSelectedSms(value);
                });
            }
        });
        panel.addView(input,new LinearLayout.LayoutParams(-1,-2));
        panel.addView(button("Cancelar",false,()->dismissKeyboardPaste()));
        dialog.setContentView(panel);dialog.setCancelable(true);
        dialog.setOnDismissListener(d->{if(keyboardPasteDialog==dialog)keyboardPasteDialog=null;});
        dialog.show();Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            window.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels-dp(26),dp(460)),-2);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        input.requestFocus();
        input.postDelayed(()->{
            if(keyboardPasteDialog==dialog&&input.hasFocus()){
                android.view.inputmethod.InputMethodManager keyboard=(android.view.inputmethod.InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);
                if(keyboard!=null)keyboard.showSoftInput(input,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }
        },150);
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
        ocrState.setText("No se recibió una imagen única compatible. Abre una foto y compártela con CuadraYA.");
        verdict.setText("Falta un comprobante válido.");
    }
    private void rejectImport(String reason){
        if(!canAdvanceSms()){
            showStep(2);
            if(!duplicateReceipt)ocrState.setText(ocrBusy?"Espera a que termine el OCR antes de compartir el SMS.":reason);
            return;
        }
        showStep(3);
        clearSelectedSms();pendingAutoCompare=false;
        smsState.setText(reason);verdict.setText("No hay un mensaje válido para comparar.");
    }
    private void dismissBankNotice(){
        if(bankNoticeDialog!=null){Dialog d=bankNoticeDialog;bankNoticeDialog=null;d.dismiss();}
    }
    private void addNoticeBank(LinearLayout panel,String label,BankEngine.Bank bank){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);
        row.setBackground(shape(BG,LINE));row.setPadding(dp(13),dp(10),dp(13),dp(10));
        row.addView(txt(label,13,MUTED,false));
        TextView value=txt(bank.label,17,BRAND,true);value.setPadding(0,dp(3),0,0);row.addView(value);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(8);panel.addView(row,lp);
    }
    private void rejectWrongBank(BankEngine.Bank detected){
        BankEngine.Bank configured=selected;
        rejectImport("El mensaje no pertenece al banco receptor configurado ("+configured.label+"). El SMS corresponde a "+detected.label+". No se realizó la comparación.");
        if(isFinishing()||isDestroyed())return;
        final Dialog dialog=new Dialog(this);bankNoticeDialog=dialog;
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(shape(PAPER,LINE));panel.setPadding(dp(20),dp(19),dp(20),dp(19));
        panel.addView(txt("CuadraYA",13,BRAND,true));
        TextView heading=txt("SMS de otro banco",22,BRAND,true);heading.setPadding(0,dp(9),0,dp(9));panel.addView(heading);
        TextView message=txt("El mensaje no pertenece al banco configurado como receptor de tus pagos móviles.",16,INK,false);panel.addView(message);
        addNoticeBank(panel,"Banco receptor configurado",configured);
        addNoticeBank(panel,"Banco detectado en el SMS",detected);
        TextView warning=txt("No se realizó la comparación. Busca un aviso de tu banco receptor o revisa el banco configurado.",14,INK,false);
        warning.setBackground(shape(SMS_SURFACE,ACCENT));warning.setPadding(dp(12),dp(11),dp(12),dp(11));
        LinearLayout.LayoutParams warningParams=new LinearLayout.LayoutParams(-1,-2);warningParams.topMargin=dp(12);panel.addView(warning,warningParams);
        panel.addView(button("Entendido",true,()->dialog.dismiss()));
        panel.addView(button("Revisar banco receptor",false,()->{dialog.dismiss();showStep(1);}));
        ScrollView scroll=new ScrollView(this);scroll.addView(panel,new ScrollView.LayoutParams(-1,-2));dialog.setContentView(scroll);
        dialog.setCancelable(true);dialog.setOnDismissListener(d->{if(bankNoticeDialog==dialog)bankNoticeDialog=null;});
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setDimAmount(.48f);
            window.setGravity(Gravity.CENTER);
        }
        dialog.show();
        if(window!=null)window.setLayout(Math.min(dp(420),Math.max(dp(240),getResources().getDisplayMetrics().widthPixels-dp(40))),-2);
    }
    private String incomingFilterMessage(IncomingSmsFilter.Status status){
        if(status==IncomingSmsFilter.Status.NOT_INCOMING)return "Mensaje descartado: no identifica un Pago Móvil recibido o contiene palabras de seguridad, envío, rechazo o pago pendiente. Copia solamente el aviso de recepción.";
        return "No pudimos identificar un único aviso de pago recibido con banco, monto, referencia, fecha y hora claros. Copia el SMS correcto o verifica el movimiento en tu banca.";
    }
    private void importSelectedSms(CharSequence chosen){
        if(!manualAllowed())return;
        // A shared text Intent cannot bypass the receipt/history gate, including while OCR is running.
        if(!canAdvanceSms()){
            showStep(2);
            if(!duplicateReceipt)ocrState.setText(ocrBusy?"Espera a que termine el OCR antes de compartir el SMS.":"Primero importa un comprobante con los datos necesarios.");
            return;
        }
        clipboardReadSequence++;dismissKeyboardPaste();dismissBankNotice();keyboardPasteButton.setVisibility(View.GONE);
        showStep(3);
        if(chosen==null||chosen.length()==0||chosen.length()>800){
            rejectImport("Texto vacío o demasiado largo. Copia solamente el SMS de un pago recibido.");return;
        }
        String value=chosen.toString();
        IncomingSmsFilter.Result filtered=IncomingSmsFilter.inspect(selected,value);
        if(filtered.status==IncomingSmsFilter.Status.WRONG_BANK){rejectWrongBank(filtered.detectedBank);return;}
        if(filtered.status!=IncomingSmsFilter.Status.RECOGNIZED){rejectImport(incomingFilterMessage(filtered.status));return;}
        BankEngine.Payment parsed=filtered.payment;
        if(currentReceipt==null&&!ocrBusy){rejectImport("Primero importa el comprobante y después comparte este SMS. CuadraYA no reutiliza un mensaje de otra operación.");return;}
        invalidateComparison();currentSms=parsed;manualSms.setText(value);
        searchActionState(true);manualSearchButton.setVisibility(View.GONE);analyze();compareWhenReady();
    }
    private void compareWhenReady(){
        if(!canAdvanceSms()){showStep(2);return;}
        if(currentReceipt!=null&&currentSms!=null){compare();return;}
        verdict.setText("Mensaje preparado. Falta un comprobante legible.");
    }
    private BankEngine.Payment analyze(){
        if(currentSms==null){smsState.setText("No hay un SMS reconocido.");return null;}
        smsState.setText(automaticResult?"Aviso detectado localmente desde un origen configurado. No acredita fondos.":"Aviso de pago reconocido por su contenido. El texto se conserva sin cambios; no se autentica el remitente.");
        return currentSms;
    }
    private String present(String value,boolean maskPhone){
        if(value==null)return "No consta";
        if(maskPhone&&value.indexOf('*')>=0)return value;
        if(maskPhone&&value.length()>=4)return "••••"+value.substring(value.length()-4);
        return value;
    }
    private void compare(){
        if(!canAdvanceSms()){showStep(2);return;}
        invalidateComparison();
        BankEngine.Receipt receipt=currentReceipt;
        BankEngine.Payment sms=analyze();
        if(sms==null){verdict.setText("No hay mensaje de pago reconocido para comparar.");return;}
        BankEngine.Comparison comparison=automaticResult?PaymentMatcher.acceptedDetails(receipt,sms):BankEngine.compareDetails(receipt,sms);
        ResultSummary summary=automaticResult?ResultSummary.fromAutomatic(comparison):sourceReviewForReceipt?ResultSummary.fromReview(comparison):ResultSummary.from(comparison);
        if(historyEnabled())history.record(selected,receipt,summary);
        if(!automaticResult&&!sourceReviewForReceipt&&comparison.basicMatches()&&!comparison.different())PaymentRepository.get(this).manualCompared(sms,historyEnabled());
        displayComparison(receipt,comparison,summary);
    }
    private void clearAutomaticReview(){
        if(comparisonSummary!=null&&comparisonSummary.tone==ResultSummary.Tone.AUTOMATIC_REVIEW)invalidateComparison();
    }
    private void displayComparison(BankEngine.Receipt receipt,BankEngine.Comparison comparison,ResultSummary summary){
        invalidateComparison();
        comparisonSnapshot=comparison;comparedReceipt=receipt;comparisonSummary=summary;
        resultRows.addView(new ResultCard(this,summary),new LinearLayout.LayoutParams(-1,-2));
        verdict.setVisibility(View.GONE);
        refreshViewerButtons();
        // Bring the result into view automatically; the original SMS remains above it.
        pageScroll.post(()->{
            if(currentStep!=3||comparisonSnapshot!=comparison)return;
            android.graphics.Rect area=new android.graphics.Rect();
            resultRows.getDrawingRect(area);
            pageScroll.offsetDescendantRectToMyCoords(resultRows,area);
            pageScroll.smoothScrollTo(0,Math.max(0,area.top-dp(8)));
        });
    }
    private void showHistory(){
        Dialog dialog=new Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(this);LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(shape(PAPER,LINE));panel.setPadding(dp(18),dp(18),dp(18),dp(18));
        panel.addView(txt("Historial de comparaciones",22,BRAND,true));
        panel.addView(txt("Resúmenes en este dispositivo durante 30 días (máximo 200). No son confirmaciones de pago.",13,MUTED,false));
        if(!historyEnabled())panel.addView(button("Activar historial local",true,()->{
            prefs.edit().putBoolean("history_enabled",true).apply();historySwitch.setChecked(true);dialog.dismiss();showHistory();
        }));
        java.util.List<String> records=history.rows();if(records.isEmpty())panel.addView(txt("Aún no hay comparaciones guardadas.",15,INK,false));
        for(String row:records){panel.addView(rule());TextView item=txt(row,14,INK,false);item.setPadding(0,dp(11),0,dp(11));panel.addView(item);}
        if(!records.isEmpty())panel.addView(button("Borrar historial",false,()->new AlertDialog.Builder(this).setTitle("Borrar historial local")
            .setMessage("Se eliminarán solo los resúmenes guardados. El bloqueo de comprobantes repetidos seguirá activo.").setNegativeButton("Cancelar",null)
            .setPositiveButton("Borrar",(d,w)->{history.clear();dialog.dismiss();showHistory();}).show()));
        panel.addView(button("Cerrar",true,()->dialog.dismiss()));scroll.addView(panel);dialog.setContentView(scroll);dialog.show();
        if(dialog.getWindow()!=null){dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));dialog.getWindow().setLayout(Math.min(dp(460),getResources().getDisplayMetrics().widthPixels-dp(26)),Math.min(dp(600),getResources().getDisplayMetrics().heightPixels-dp(80)));}
    }
    private void dismissViewer(){
        if(zoomDialog!=null){zoomDialog.dismiss();zoomDialog=null;}
        if(viewerDialog!=null){viewerDialog.dismiss();viewerDialog=null;}
    }
    private void forgetPreview(){
        dismissViewer();receiptPreview=null;receiptFrame=null;refreshViewerButtons();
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
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        // Framing only affects this preview. Ampliar imagen always opens
        // the complete original bitmap and preserves every edge.
        ReceiptFraming.Frame frame=receiptFrame==null?new ReceiptFraming.Frame(0,receiptPreview.getHeight()):receiptFrame;
        image.setImageDrawable(new ReceiptFrameDrawable(receiptPreview,frame));
        image.setPadding(dp(3),dp(3),dp(3),dp(3));
        image.setClipToOutline(true);
        image.setBackground(shape(PAPER,LINE));image.setContentDescription("Vista previa del comprobante. Toca para ver la imagen original completa.");
        int previewHeight=Math.min(dp(320),Math.max(dp(150),(int)(getResources().getDisplayMetrics().heightPixels*.36f)));
        panel.addView(image,new LinearLayout.LayoutParams(-1,previewHeight));image.setOnClickListener(v->showZoom());
        panel.addView(button("Ampliar imagen",false,()->showZoom()));
        ScrollView details=new ScrollView(this);details.setFillViewport(false);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(0,dp(9),0,dp(9));
        if(comparisonSnapshot!=null&&comparedReceipt!=null&&comparisonSummary!=null){
            content.addView(txt("Comparación con el aviso del banco",18,INK,true));
            content.addView(new ResultCard(this,comparisonSummary),new LinearLayout.LayoutParams(-1,-2));
            TextView payerNote=txt("Banco del pagador (informativo): "+present(comparedReceipt.origin,false)+". No debe coincidir necesariamente con tu banco.",13,MUTED,false);
            payerNote.setPadding(0,dp(9),0,0);content.addView(payerNote);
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
    @Override public void onDestroy(){autoHandler.removeCallbacksAndMessages(null);if(captureDialog!=null)captureDialog.dismiss();dismissKeyboardPaste();dismissBankNotice();if(welcomeDialog!=null)welcomeDialog.dismiss();dismissPhotoReview();dismissWhatsAppChoice();forgetPreview();super.onDestroy();if(isFinishing()&&pendingPhoto!=null)pendingPhoto.delete();photoWorker.shutdown();if(recognizer!=null)recognizer.close();if(receiptLedger!=null)receiptLedger.close();}
}
