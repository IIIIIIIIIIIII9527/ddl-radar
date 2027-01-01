package cn.ddlradar.app;

import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.os.Build;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import android.net.Uri;
import java.time.LocalDate;
import java.util.concurrent.ExecutorService;

final class NoticePage {
    static final int PICK_SCREENSHOT=61;
    private final MainActivity a;
    private final Vault vault;
    private final ExecutorService worker;
    private java.util.function.Consumer<List<Uri>> selectedImage;

    NoticePage(MainActivity activity,Vault vault,ExecutorService worker){
        a=activity;
        this.vault=vault;
        this.worker=worker;
    }

    void accept(Intent data){
        Set<Uri> photos=new LinkedHashSet<>();
        if(data.getClipData()!=null){
            for(int i=0;i<data.getClipData().getItemCount() && photos.size()<=NoticeReview.MAX_IMAGES;i++)
                photos.add(data.getClipData().getItemAt(i).getUri());
        }else photos.add(data.getData());
        photos.remove(null);
        if(photos.size()>NoticeReview.MAX_IMAGES){a.toast("请一次最多选择 8 张图片");return;}
        if(photos.isEmpty())return;
        if(selectedImage==null)show();
        selectedImage.accept(new ArrayList<>(photos));
    }

    private void chooseImage(){
        if(Build.VERSION.SDK_INT>=33){
            try {
                a.startActivityForResult(new Intent(android.provider.MediaStore.ACTION_PICK_IMAGES)
                    .putExtra(android.provider.MediaStore.EXTRA_PICK_IMAGES_MAX,NoticeReview.MAX_IMAGES)
                    .setType("image/*"),PICK_SCREENSHOT);
                return;
            }catch(android.content.ActivityNotFoundException unavailable){ /* use documents picker */ }
        }
        try{
            a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),PICK_SCREENSHOT);
        }catch(android.content.ActivityNotFoundException unavailable){a.toast("无法打开相册，请改用粘贴文字");}
    }
    void show(){
        LinearLayout body=a.box(false);
        Dialog dlg=a.sheet(body,"通知提取");
        a.gap(body,16);
        TextView pick=a.button("选择通知截图 · 最多 8 张",a.BLUE,a.PAPER,null);
        body.addView(pick);
        TextView ocrStatus=a.text("微信 / QQ 群截图 · 手机本地识别，图片不上传",13,a.GREY,false);
        a.gap(body,6);body.addView(ocrStatus);a.gap(body,14);
        body.addView(a.text("粘贴或校对通知 · 最多 6000 字",16,a.INK,true));a.gap(body,6);
        EditText notice=a.input("例如：软件工程明晚八点前提交报告。","");
        notice.setSingleLine(false); notice.setMinLines(4); notice.setMaxLines(8);
        notice.setGravity(Gravity.TOP);body.addView(notice);a.gap(body,10);
        body.addView(a.button("在光标所在截图补充发布日期",a.BG,a.BLUE,v->{
            if(!notice.isEnabled())return;
            LocalDate today=LocalDate.now();
            new DatePickerDialog(a,(picker,y,m,d)->{
                String value=notice.getText().toString();
                int i=value.lastIndexOf(NoticeReview.DIVIDER,notice.getSelectionStart()-NoticeReview.DIVIDER.length());
                int start=i<0?0:i+NoticeReview.DIVIDER.length();
                notice.getText().insert(start,"发布日期："+LocalDate.of(y,m+1,d)+"\n");
            },today.getYear(),today.getMonthValue()-1,today.getDayOfMonth()).show();
        }));
        TextView local=a.button("手动补全作业",a.LIGHT,a.BLUE,null);
        body.addView(local);
        TextView info=a.text("本地识别时间，无需联网。未注明发布日期时以今天为准。",13,a.GREY,false);
        body.addView(info);
        LinearLayout suggestions=a.box(false);
        body.addView(suggestions);
        a.gap(body,18);
        body.addView(a.text("DeepSeek · 多项作业",17,a.INK,true));a.gap(body,6);
        body.addView(a.text("仅点击 AI 提取才发送上方文字和参考日期。请先删除个人信息。最多 8 项。",13,a.GREY,false));
        a.gap(body,10);
        LinearLayout controls=a.box(true);
        controls.addView(a.button("密钥设置",a.LIGHT,a.BLUE,v->a.settings()));a.gap(controls,8);
        TextView run=a.button("AI 提取草稿",a.NAVY,Color.WHITE,null);
        controls.addView(run,a.weight());body.addView(controls);a.gap(body,10);
        TextView feedback=a.text("",14,a.BLUE,false);body.addView(feedback);
        LinearLayout results=a.box(false);body.addView(results);
        java.util.concurrent.atomic.AtomicBoolean closed=new java.util.concurrent.atomic.AtomicBoolean();
        selectedImage=photos->{
            pick.setEnabled(false);run.setEnabled(false);local.setEnabled(false);notice.setEnabled(false);
            pick.setText("正在本地识别…");
            worker.execute(()->{
                List<String> pages=new ArrayList<>(),failed=new ArrayList<>();
                for(Uri uri:photos){
                    if(closed.get() || Thread.currentThread().isInterrupted())return;
                    int index=pages.size()+1;
                    a.runOnUiThread(()->ocrStatus.setText("本地识别 "+index+" / "+photos.size()));
                    Bitmap image=null;
                    String output="";
                    try{
                        if(!"content".equals(uri.getScheme()))throw new java.io.IOException();
                        image=ScreenshotOcr.decode(a,uri);
                        output=Notice.fromImage(new ScreenshotOcr().read(a,image));
                    }catch(Exception | LinkageError | OutOfMemoryError error){
                        android.util.Log.w("RadarOCR",error.getClass().getSimpleName());
                    }finally{if(image!=null)image.recycle();}
                    pages.add(output);
                    if(output.isEmpty())failed.add(""+index);
                }
                a.runOnUiThread(()->{
                    if(a.isDestroyed() || !dlg.isShowing())return;
                    pick.setText("选择通知截图 · 最多 8 张");
                    pick.setEnabled(true);run.setEnabled(true);local.setEnabled(true);notice.setEnabled(true);
                    if(failed.size()==photos.size()){
                        ocrStatus.setText("未识别到文字，请换清晰截图或裁剪后重试。原输入已保留。");
                    }else{
                        notice.setText(String.join(NoticeReview.DIVIDER,pages));
                        ocrStatus.setText("已识别 "+(pages.size()-failed.size())+" / "+pages.size()+" 张"+
                            (failed.isEmpty()?"":" · 未识别 "+failed)+" · 请核对文字和发布日期");
                    }
                });
            });
        };
        dlg.setOnDismissListener(d->{closed.set(true);selectedImage=null;});
        pick.setOnClickListener(v->{
            if(notice.length()==0)chooseImage();
            else new AlertDialog.Builder(a).setMessage("识别成功后会替换当前通知和草稿，继续吗？")
                .setPositiveButton("选择截图",(d,w)->chooseImage()).setNegativeButton("取消",null).show();
        });
        local.setOnClickListener(v->{
            String raw=notice.getText().toString();
            a.editor(null,new DeepSeek.Draft(Notice.suggest(raw),raw.length()<=160?raw:""),dlg::dismiss);
        });
        notice.addTextChangedListener(new TextWatcher(){
            int generation;
            public void beforeTextChanged(CharSequence s,int start,int b,int c){}
            public void onTextChanged(CharSequence s,int start,int b,int c){}
            public void afterTextChanged(Editable s){
                int version=++generation;
                results.removeAllViews();feedback.setText("");run.setTag(null);
                suggestions.removeAllViews();info.setTextColor(a.GREY);
                String raw=s.toString();
                local.setVisibility(raw.trim().isEmpty()?View.VISIBLE:View.GONE);
                if(raw.length()>6000){info.setText("通知超过 6000 字，请分批粘贴。");return;}
                info.setText("本地解析 · 未注明发布日期时以今天为准");
                notice.postDelayed(()->{
                    if(version!=generation || closed.get() || a.isDestroyed())return;
                    List<Task> existing=a.store.all();
                    worker.execute(()->{
                        try{
                            List<NoticeReview.Entry> rows=NoticeReview.parse(raw,existing);
                            a.runOnUiThread(()->{
                                if(version!=generation || closed.get() || a.isDestroyed())return;
                                if(rows.isEmpty()){local.setVisibility(View.VISIBLE);return;}
                                boolean batch=raw.contains(NoticeReview.DIVIDER) || rows.size()>1;
                                info.setText("本地识别 "+rows.size()+" 项 · 请核对期限和来源");
                                new ReviewCards(a,suggestions,rows,batch);
                            });
                        }catch(IllegalArgumentException ex){
                            a.runOnUiThread(()->{if(version==generation)info.setText("请分批输入，检查文字长度和格式");});
                        }
                    });
                },250);
            }
        });
        run.setOnClickListener(v->{
            String raw=Notice.clean(notice.getText().toString());
            if(raw.isEmpty() || notice.length()>6000){notice.setError("请输入 1 至 6000 字有效通知");return;}
            if(raw.equals(run.getTag())){a.toast("相同通知已提取，请查看下方草稿");return;}
            if(!vault.configured()){a.settings();return;}
            run.setEnabled(false);pick.setEnabled(false);run.setText("提取中…");notice.setEnabled(false);
            results.removeAllViews();feedback.setText("正在区分作业、提交要求和最终期限…");
            worker.execute(()->request(dlg,raw,run,feedback,notice,results,pick));
        });
        dlg.show();
    }

    private void request(Dialog dlg,String raw,TextView run,TextView feedback,EditText notice,LinearLayout results,TextView pick){
        List<DeepSeek.Draft> tasks=null;
        String message;
        try {
            DeepSeek.Reply reply=DeepSeek.extract(vault.read(),DeepSeek.read(a.getAssets().open("multi.txt")),raw);
            tasks=reply.drafts;
            message=(tasks.isEmpty()?"未找到明确作业，请手动补全。":"找到 "+tasks.size()+" 项作业，请逐项核对。")+reply.usage;
        }catch(DeepSeek.ApiError e){message=e.getMessage();}
        catch(java.net.SocketTimeoutException e){message="提取超时，请重试或手动填写。";}
        catch(java.io.IOException e){message="无法连接 DeepSeek，请检查网络或手动填写。";}
        catch(java.security.GeneralSecurityException e){message="无法读取密钥，请重新设置。";}
        catch(Exception e){message="返回内容或日期无效，请重试或手动填写。";}
        List<DeepSeek.Draft> drafts=tasks;
        String hint=message;
        boolean conflict=drafts!=null && Notice.conflict(raw,drafts);
        a.runOnUiThread(()->{
            if(a.isDestroyed() || !dlg.isShowing())return;
            run.setEnabled(true);pick.setEnabled(true);run.setText("AI 提取草稿");notice.setEnabled(true);
            if(drafts!=null && !drafts.isEmpty())run.setTag(raw);
            feedback.setText(drafts==null || drafts.isEmpty()?hint+" 上方本地草稿仍可用。":"AI 草稿 · "+hint);
            if(conflict)results.addView(a.text("本地与 AI 的截止时间不同，请对照原文核对。",14,a.TONE[1],true));
            if(drafts!=null && !drafts.isEmpty()){
                List<NoticeReview.Entry> rows=NoticeReview.fromAI(raw,drafts,a.store.all());
                new ReviewCards(a,results,rows,rows.size()>1 || raw.contains(NoticeReview.DIVIDER));
            }
        });
    }
}
