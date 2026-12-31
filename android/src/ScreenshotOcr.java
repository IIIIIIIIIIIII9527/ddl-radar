package cn.ddlradar.app;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;

/** On-device PP-OCRv4 for horizontal Chinese and Latin chat text. */
final class ScreenshotOcr {
    private final OrtEnvironment env=OrtEnvironment.getEnvironment();

    static Bitmap decode(Context c,Uri uri) throws IOException {
        if(uri==null || !"content".equals(uri.getScheme()))throw new IOException();
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inJustDecodeBounds=true;
        try(InputStream stream=c.getContentResolver().openInputStream(uri)){
            BitmapFactory.decodeStream(stream,null,opts);
        }
        int w=opts.outWidth,h=opts.outHeight;
        if(w<=0 || h<=0 || w>32000 || h>32000 || h>14*w)throw new IOException();
        opts.inJustDecodeBounds=false;
        int sample=1;
        while((long)w*h/sample/sample>6000000 || w/sample>1800 || h/sample>10000)sample*=2;
        opts.inSampleSize=sample;
        try(InputStream stream=c.getContentResolver().openInputStream(uri)){
            Bitmap image=BitmapFactory.decodeStream(stream,null,opts);
            if(image==null)throw new IOException();
            return image;
        }
    }

    private OrtSession load(Context c,String name) throws Exception {
        try(InputStream in=c.getAssets().open(name);OrtSession.SessionOptions opt=new OrtSession.SessionOptions()){
            byte[] model=new byte[in.available()];
            new DataInputStream(in).readFully(model);
            opt.setIntraOpNumThreads(2);opt.setInterOpNumThreads(1);
            opt.setMemoryPatternOptimization(false);
            opt.setCPUArenaAllocator(false);
            return env.createSession(model,opt);
        }
    }

    // Render into BGR channels in [-1,1]. Text lines are right padded with zeros.
    private FloatBuffer run(OrtSession session,Bitmap src,Rect area,int width,int height,int drawn) throws Exception {
        Bitmap scaled=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(scaled);
        canvas.drawColor(Color.WHITE);
        canvas.drawBitmap(src,area,new Rect(0,0,drawn,height),new Paint(Paint.FILTER_BITMAP_FLAG));
        int n=width*height;
        FloatBuffer input=ByteBuffer.allocateDirect(12*n).order(ByteOrder.nativeOrder()).asFloatBuffer();
        int[] row=new int[width];
        for(int y=0;y<height;y++){
            scaled.getPixels(row,0,width,0,y,width,1);
            for(int x=0;x<drawn;x++){
                int i=y*width+x,p=row[x];
                input.put(i,(p&255)/127.5f-1);
                input.put(n+i,((p>>8)&255)/127.5f-1);
                input.put(n*2+i,((p>>16)&255)/127.5f-1);
            }
        }
        scaled.recycle();
        try(OnnxTensor tensor=OnnxTensor.createTensor(env,input,new long[]{1,3,height,width});
            OrtSession.Result out=session.run(Collections.singletonMap(session.getInputNames().iterator().next(),tensor))){
            return ((OnnxTensor)out.get(0)).getFloatBuffer();
        }
    }

    private List<Rect> detect(OrtSession detector,Bitmap image,Rect tile) throws Exception {
        int w=640,h=32*Math.max(1,Math.round(20f*tile.height()/tile.width()));
        FloatBuffer scores=run(detector,image,tile,w,h,w);
        int[] queue=new int[w*h];
        List<Rect> boxes=new ArrayList<>();
        // Connected regions in the detector's shrunken text mask.
        for(int i=0;i<w*h;i++){
            if(scores.get(i)<.3f)continue;
            int head=0,tail=1,l=w,r=0,t=h,b=0;
            queue[0]=i;scores.put(i,0);
            while(head<tail){
                int pos=queue[head++],x=pos%w,y=pos/w;
                l=Math.min(l,x);r=Math.max(r,x);t=Math.min(t,y);b=Math.max(b,y);
                for(int v=Math.max(0,y-1);v<=Math.min(h-1,y+1);v++){
                    for(int u=Math.max(0,x-1);u<=Math.min(w-1,x+1);u++){
                        int j=v*w+u;
                        if(scores.get(j)>=.3f){scores.put(j,0);queue[tail++]=j;}
                    }
                }
            }
            if(tail<14 || b-t<3 || r-l<4 || r-l<(b-t)*.5)continue;
            int pad=Math.max(2,Math.round((b-t+1)*.66f));
            Rect line=new Rect(Math.max(0,l-pad)*tile.width()/w,
                tile.top+Math.max(0,t-pad)*tile.height()/h,
                Math.min(w,r+1+pad)*tile.width()/w,
                tile.top+Math.min(h,b+1+pad)*tile.height()/h);
            if(line.width()>2 && line.height()>2)boxes.add(line);
        }
        return boxes;
    }

    private String recognize(OrtSession rec,Bitmap image,Rect rect,String[] chars) throws Exception {
        int drawn=Math.max(8,Math.min(1600,Math.round(48f*rect.width()/rect.height())));
        int w=Math.max(320,(drawn+31)/32*32);
        FloatBuffer probs=run(rec,image,rect,w,48,drawn);
        int size=chars.length+2;
        if(probs.remaining()%size!=0)throw new IOException("dictionary mismatch");
        StringBuilder line=new StringBuilder();
        float confidence=0;
        int previous=-1,count=0;
        // CTC greedy decoding, with blank at 0 and a final space symbol.
        while(probs.hasRemaining()){
            int index=0;
            float best=probs.get();
            for(int j=1;j<size;j++){
                float p=probs.get();
                if(p>best){index=j;best=p;}
            }
            if(index>0 && index!=previous){
                line.append(index==size-1?" ":chars[index-1]);
                confidence+=best;count++;
            }
            previous=index;
        }
        return count==0 || confidence/count<.52f?"":line.toString().trim();
    }

    String read(Context c,Bitmap image) throws Exception {
        int width=image.getWidth(),height=image.getHeight(),step=width*2;
        List<Rect> lines=new ArrayList<>();
        try(OrtSession detector=load(c,"det.onnx")){
            for(int top=0;top<height;top+=step){
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                int overlap=width/9;
                Rect tile=new Rect(0,Math.max(0,top-overlap),width,Math.min(height,top+step+overlap));
                for(Rect r:detect(detector,image,tile)){
                    if(r.centerY()>=top && r.centerY()<top+step)lines.add(r);
                }
            }
        }
        if(lines.size()>180)throw new IOException("too long");
        lines.sort(Comparator.comparingInt(Rect::centerY));
        StringBuilder text=new StringBuilder();
        try(OrtSession rec=load(c,"rec.onnx")){
            String[] alphabet=rec.getMetadata().getCustomMetadataValue("character").get().split("\\r?\\n");
            for(Rect r:lines){
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                String line=recognize(rec,image,r,alphabet);
                if(!line.isEmpty())text.append(line).append('\n');
            }
        }
        return text.toString().trim();
    }
}
