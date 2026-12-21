package ve.cobrolab.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.io.OutputStream;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Live preview is never saved; only a selected or stable captured image is written to app cache. */
public final class SmartCaptureActivity extends ComponentActivity {
    private PreviewView previewView;
    private TextView status;
    private Button shutter;
    private ImageCapture capture;
    private androidx.camera.core.Camera camera;
    private ProcessCameraProvider provider;
    private volatile boolean taking,stopped=true;private boolean finished;
    private volatile long lastRead;
    private int stableCount;
    private String previousKey;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private TextRecognizer recognizer;
    private Uri output;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        output=getIntent().getParcelableExtra(MediaStore.EXTRA_OUTPUT);
        if(output==null||!"content".equals(output.getScheme())||!getPackageName().concat(".photos").equals(output.getAuthority())){finish();return;}
        recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(AppPalette.BRAND);root.setPadding(dp(10),dp(10),dp(10),dp(10));
        if(android.os.Build.VERSION.SDK_INT>=30)root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            root.setPadding(dp(10)+bars.left,dp(10)+bars.top,dp(10)+bars.right,dp(10)+bars.bottom);return insets;});
        TextView title=new TextView(this);title.setText("Escanear comprobante");title.setGravity(Gravity.CENTER);title.setTextSize(20);title.setTextColor(Color.WHITE);title.setPadding(0,dp(8),0,dp(10));root.addView(title);
        previewView=new PreviewView(this);previewView.setScaleType(PreviewView.ScaleType.FIT_CENTER);root.addView(previewView,new LinearLayout.LayoutParams(-1,0,1));
        status=new TextView(this);status.setText("Encuadra el comprobante completo. Toca para enfocar.");status.setTextColor(Color.WHITE);status.setTextSize(15);status.setGravity(Gravity.CENTER);status.setPadding(dp(10),dp(12),dp(10),dp(12));root.addView(status);
        shutter=btn("Capturar ahora",()->shoot());shutter.setEnabled(false);root.addView(shutter);
        root.addView(btn("Cámara normal",()->fallback()));
        root.addView(btn("Cancelar",()->{if(!taking)finish();}));
        setContentView(root);root.requestApplyInsets();
        previewView.setOnTouchListener((v,event)->{
            if(event.getAction()==android.view.MotionEvent.ACTION_UP&&camera!=null&&!taking){
                previousKey=null;stableCount=0;
                try{camera.getCameraControl().startFocusAndMetering(new FocusMeteringAction.Builder(
                    previewView.getMeteringPointFactory().createPoint(event.getX(),event.getY())).setAutoCancelDuration(3,TimeUnit.SECONDS).build());}catch(RuntimeException ignored){}
                v.performClick();
            }return true;
        });
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)startCamera();
        else requestPermissions(new String[]{Manifest.permission.CAMERA},7);
    }
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private Button btn(String label,Runnable action){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setMinHeight(dp(48));b.setOnClickListener(v->action.run());return b;
    }
    @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){
        super.onRequestPermissionsResult(requestCode,permissions,results);
        if(requestCode==7&&results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)startCamera();
        else if(requestCode==7)status.setText("Permiso de cámara no concedido. Usa Cámara normal o importa una imagen.");
    }
    private void startCamera(){
        com.google.common.util.concurrent.ListenableFuture<ProcessCameraProvider> ready=ProcessCameraProvider.getInstance(this);
        ready.addListener(()->{
            if(isDestroyed()||isFinishing())return;
            try{
                provider=ready.get();
                Preview preview=new Preview.Builder().build();preview.setSurfaceProvider(previewView.getSurfaceProvider());
                capture=new ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build();
                ImageAnalysis analysis=new ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setTargetResolution(new android.util.Size(1280,720)).build();
                analysis.setAnalyzer(worker,this::analyzeFrame);
                camera=provider.bindToLifecycle(this,CameraSelector.DEFAULT_BACK_CAMERA,preview,capture,analysis);
                shutter.setEnabled(true);
            }catch(Exception e){capture=null;status.setText("Este equipo no admite el escáner. Usa Cámara normal.");}
        },ContextCompat.getMainExecutor(this));
    }
    @androidx.camera.core.ExperimentalGetImage
    private void analyzeFrame(ImageProxy image){
        long now=android.os.SystemClock.elapsedRealtime();
        if(isDestroyed()||stopped||taking||now-lastRead<550){image.close();return;}
        lastRead=now;
        android.media.Image media=image.getImage();
        if(media==null){image.close();return;}
        try{
            recognizer.process(InputImage.fromMediaImage(media,image.getImageInfo().getRotationDegrees()))
                .addOnSuccessListener(ContextCompat.getMainExecutor(this),result->{
                    if(stopped||taking||isFinishing())return;
                    BankEngine.Receipt r=BankEngine.parseReceiptDetails(result.getText());
                    String key=r!=null&&r.basic()?r.reference+"|"+r.date+"|"+r.cents:null;
                    if(key==null){previousKey=null;stableCount=0;status.setText("Acerca el comprobante y espera que se lean monto, referencia y fecha.");return;}
                    if(key.equals(previousKey))stableCount++;else{previousKey=key;stableCount=1;}
                    status.setText(stableCount>=2?"Datos estables. Capturando…":"Datos reconocidos. Mantén el teléfono quieto.");
                    if(stableCount>=2)shoot();
                })
                .addOnFailureListener(ContextCompat.getMainExecutor(this),e->{previousKey=null;stableCount=0;})
                .addOnCompleteListener(task->image.close());
        }catch(RuntimeException e){image.close();}
    }
    private void shoot(){
        if(capture==null||taking||stopped||finished)return;
        taking=true;shutter.setEnabled(false);status.setText("Capturando comprobante…");
        try{
            OutputStream stream=getContentResolver().openOutputStream(output,"wt");
            if(stream==null)throw new java.io.IOException("No output");
            capture.takePicture(new ImageCapture.OutputFileOptions.Builder(stream).build(),ContextCompat.getMainExecutor(this),new ImageCapture.OnImageSavedCallback(){
                private void close(){try{stream.close();}catch(Exception ignored){}}
                @Override public void onImageSaved(ImageCapture.OutputFileResults result){
                    close();if(isFinishing()||isDestroyed())return;finished=true;setResult(Activity.RESULT_OK);finish();
                }
                @Override public void onError(ImageCaptureException e){close();resetAfterFailure();}
            });
        }catch(Exception e){resetAfterFailure();}
    }
    private void resetAfterFailure(){taking=false;previousKey=null;stableCount=0;if(!isFinishing()){shutter.setEnabled(true);status.setText("No se pudo guardar la foto. Intenta de nuevo o usa Cámara normal.");}}
    private void fallback(){if(taking)return;setResult(Activity.RESULT_CANCELED,new Intent().putExtra("normal_camera",true));finish();}
    @Override public void onBackPressed(){if(!taking)super.onBackPressed();}
    @Override public void onStart(){super.onStart();stopped=false;}
    @Override public void onStop(){stopped=true;previousKey=null;stableCount=0;super.onStop();}
    @Override public void onDestroy(){stopped=true;if(provider!=null)provider.unbindAll();worker.shutdown();if(recognizer!=null)recognizer.close();super.onDestroy();}
}
