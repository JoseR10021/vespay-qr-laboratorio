package ve.cobrolab.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.os.Build;
import java.io.File;
import java.io.IOException;

/** Creates a bounded, temporary in-memory contrast-enhanced view of a captured photo. */
final class PhotoEnhancer {
    private static final int MAX_SIDE=3600;
    enum Mode { ORIGINAL, CONTRAST, SCREEN }
    private PhotoEnhancer(){}
    static Bitmap prepare(File photo,Mode mode)throws IOException{
        Bitmap bmp=decode(photo,mode==Mode.ORIGINAL?4000:MAX_SIDE);
        if(bmp==null)throw new IOException("No bitmap");
        if(mode==Mode.ORIGINAL)return bmp;
        try{
            if(!bmp.isMutable()||bmp.getConfig()!=Bitmap.Config.ARGB_8888){
                Bitmap copy=bmp.copy(Bitmap.Config.ARGB_8888,true);bmp.recycle();bmp=copy;
                if(bmp==null)throw new IOException("No mutable bitmap");
            }
            enhance(bmp,mode==Mode.SCREEN);
            return bmp;
        }catch(RuntimeException|IOException e){if(bmp!=null)bmp.recycle();throw e;}
    }
    private static Bitmap decode(File file,int maxSide)throws IOException{
        if(Build.VERSION.SDK_INT>=28){
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file),(decoder,info,source)->{
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                decoder.setMutableRequired(true);
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                double scale=Math.min(1.0,maxSide/(double)Math.max(w,h));
                if(scale<1)decoder.setTargetSize(Math.max(1,(int)Math.round(w*scale)),Math.max(1,(int)Math.round(h*scale)));
            });
        }
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getAbsolutePath(),opts);
        if(opts.outWidth<=0||opts.outHeight<=0)throw new IOException("No image");
        int sample=1;while(Math.max(opts.outWidth,opts.outHeight)/sample>maxSide)sample*=2;
        opts.inJustDecodeBounds=false;opts.inSampleSize=sample;opts.inMutable=true;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
        Bitmap bmp=BitmapFactory.decodeFile(file.getAbsolutePath(),opts);
        if(bmp==null)return null;
        try{
            int orientation=new ExifInterface(file.getAbsolutePath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
            Matrix m=new Matrix();
            switch(orientation){
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:m.setScale(-1,1);break;
                case ExifInterface.ORIENTATION_ROTATE_180:m.setRotate(180);break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL:m.setScale(1,-1);break;
                case ExifInterface.ORIENTATION_TRANSPOSE:m.setRotate(90);m.postScale(-1,1);break;
                case ExifInterface.ORIENTATION_ROTATE_90:m.setRotate(90);break;
                case ExifInterface.ORIENTATION_TRANSVERSE:m.setRotate(-90);m.postScale(-1,1);break;
                case ExifInterface.ORIENTATION_ROTATE_270:m.setRotate(-90);break;
                default:break;
            }
            if(!m.isIdentity()){
                Bitmap rotated=Bitmap.createBitmap(bmp,0,0,bmp.getWidth(),bmp.getHeight(),m,true);
                if(rotated!=bmp){bmp.recycle();bmp=rotated;}
            }
            return bmp;
        }catch(IOException|RuntimeException e){bmp.recycle();throw e;}
    }
    static int luma(int p){return (77*((p>>16)&255)+150*((p>>8)&255)+29*(p&255))>>8;}
    private static int clamp(int x){return Math.max(0,Math.min(255,x));}
    private static int percentile(int[] histogram,int count,int percent){
        int target=Math.max(1,count*percent/100),sum=0;
        for(int i=0;i<256;i++){sum+=histogram[i];if(sum>=target)return i;}
        return 255;
    }
    private static void enhance(Bitmap bmp,boolean screen){
        int w=bmp.getWidth(),h=bmp.getHeight();
        int[] line=new int[w],histogram=new int[256];int n=0;
        int stride=Math.max(1,Math.max(w,h)/600);
        for(int y=0;y<h;y+=stride){
            bmp.getPixels(line,0,w,0,y,w,1);
            for(int x=0;x<w;x+=stride){histogram[luma(line[x])]++;n++;}
        }
        int low=percentile(histogram,n,screen?4:2),high=percentile(histogram,n,screen?96:98);
        boolean invert=screen&&percentile(histogram,n,50)<108;
        // Keep the tonal curve moderate to avoid turning faint digits into artifacts.
        int span=Math.max(60,high-low);
        int[] lut=new int[256];
        for(int i=0;i<256;i++){
            int stretched=clamp((i-low)*255/span);
            int v=screen?clamp((i+stretched*4)/5):clamp((i*2+stretched*3)/5);
            lut[i]=invert?255-v:v;
        }
        // Mild unsharp mask in grayscale, using only three scanlines as working memory.
        int[] prev=new int[w],curr=new int[w],next=new int[w];
        bmp.getPixels(curr,0,w,0,0,w,1);System.arraycopy(curr,0,prev,0,w);
        if(h>1)bmp.getPixels(next,0,w,0,1,w,1);else System.arraycopy(curr,0,next,0,w);
        for(int y=0;y<h;y++){
            for(int x=0;x<w;x++){
                int v=lut[luma(curr[x])],l=lut[luma(curr[Math.max(0,x-1)])],r=lut[luma(curr[Math.min(w-1,x+1)])];
                int u=lut[luma(prev[x])],d=lut[luma(next[x])];
                // Screen photos can exhibit pixel-grid patterns; use a very gentle
                // smoothing in this alternate reading rather than sharpening the grid.
                int out=screen?clamp((v*12+l+r+u+d)/16):clamp(v+(4*v-l-r-u-d)/10);
                line[x]=0xff000000|(out<<16)|(out<<8)|out;
            }
            bmp.setPixels(line,0,w,0,y,w,1);
            int[] tmp=prev;prev=curr;curr=next;next=tmp;
            if(y+2<h)bmp.getPixels(next,0,w,0,y+2,w,1);else System.arraycopy(curr,0,next,0,w);
        }
    }
}
