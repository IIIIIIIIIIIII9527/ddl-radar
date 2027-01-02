package cn.ddlradar.app;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.widget.LinearLayout;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ExecutorService;

final class FilesPage {
    static void show(MainActivity a){
        LinearLayout body=a.box(false);
        Dialog dlg=a.sheet(body,"备份与恢复");
        a.gap(body,18);
        body.addView(a.text("任务备份",18,a.INK,true));a.gap(body,8);
        body.addView(a.text("JSON 包含全部任务、备注、完成状态、优先级、学习进度和提醒记录。本机专注计时与每日统计不随备份迁移。文件为明文，不包含密钥、原始截图或应用设置，请保存在可信位置。",14,a.GREY,false));
        a.gap(body,14);
        body.addView(a.button("保存 JSON 备份",a.BLUE,a.PAPER,v->pick(a,Transfer.JSON)));
        a.gap(body,10);
        body.addView(a.button("从 JSON 恢复",a.LIGHT,a.BLUE,v->pick(a,Transfer.IMPORT)));
        a.gap(body,8);
        body.addView(a.text("恢复前先预览。课程、标题和期限相同的记录保留本机版本。最多 5000 项、8 MiB。",13,a.GREY,false));
        a.gap(body,22);
        body.addView(a.text("导出清单",18,a.INK,true));a.gap(body,8);
        body.addView(a.text("CSV 包含全部任务。ICS 仅包含有期限的日历事件，使用本地时间。两种格式均不能用于恢复。",14,a.GREY,false));
        a.gap(body,12);
        body.addView(a.button("导出 CSV 表格",a.PAPER,a.BLUE,v->pick(a,Transfer.CSV)));
        a.gap(body,10);
        body.addView(a.button("导出 ICS 日历",a.PAPER,a.BLUE,v->pick(a,Transfer.ICS)));
        dlg.show();
    }

    private static void pick(MainActivity a,int code){
        boolean read=code==Transfer.IMPORT;
        String ext=code==Transfer.CSV?"csv":code==Transfer.ICS?"ics":"json";
        String mime=code==Transfer.CSV?"text/csv":code==Transfer.ICS?"text/calendar":"application/json";
        Intent intent=new Intent(read?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(read?"*/*":mime);
        if(!read)intent.putExtra(Intent.EXTRA_TITLE,"DDL-Radar-"+LocalDate.now()+"."+ext);
        try{a.startActivityForResult(intent,code);}
        catch(ActivityNotFoundException e){a.toast("无法打开系统文件选择器");}
    }

    static void process(MainActivity a,ExecutorService worker,int code,Uri uri){
        if(!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())){a.toast("请选择系统文件");return;}
        ContentResolver resolver=a.getContentResolver();
        worker.execute(()->{
            try(Store store=new Store(a.getApplicationContext())){
                List<Task> tasks=store.all();
                if(code==Transfer.IMPORT){
                    List<Task> incoming;
                    try(InputStream in=resolver.openInputStream(uri)){
                        incoming=Transfer.read(in);
                    }
                    List<Task> additions=Transfer.additions(tasks,incoming);
                    a.runOnUiThread(()->preview(a,worker,additions,incoming.size()-additions.size()));
                    return;
                }
                String payload=code==Transfer.JSON?Transfer.json(tasks):
                    code==Transfer.CSV?Transfer.csv(tasks):Transfer.ics(tasks);
                byte[] data=payload.getBytes(StandardCharsets.UTF_8);
                if(code==Transfer.JSON && data.length>Transfer.LIMIT)throw new IOException();
                try(OutputStream out=resolver.openOutputStream(uri,"wt")){
                    out.write(data);
                }
                a.runOnUiThread(()->a.toast("文件已保存"));
            }catch(Exception e){
                a.runOnUiThread(()->a.toast(code==Transfer.IMPORT?
                    "无法读取备份，请检查格式、版本和大小。原任务未改动。":"导出失败，请检查存储位置和文件大小。"));
            }
        });
    }

    private static void preview(MainActivity a,ExecutorService worker,List<Task> additions,int skipped){
        if(a.isDestroyed() || a.isFinishing())return;
        StringBuilder msg=new StringBuilder("新增 "+additions.size()+" 项，跳过重复 "+skipped+" 项。保留本机已有任务。");
        for(int i=0;i<Math.min(3,additions.size());i++){
            Task t=additions.get(i);
            msg.append("\n\n").append(t.title).append("\n").append(t.due.isEmpty()?"不限时间":t.due.replace('T',' '));
        }
        AlertDialog.Builder dlg=new AlertDialog.Builder(a).setTitle("恢复预览").setMessage(msg)
            .setNegativeButton("关闭",null);
        if(!additions.isEmpty())dlg.setPositiveButton("合并恢复",(d,w)->worker.execute(()->{
            try(Store store=new Store(a.getApplicationContext())){
                int count=store.merge(additions);
                a.runOnUiThread(()->{
                    if(a.isDestroyed() || a.isFinishing()){
                        try(Store fresh=new Store(a.getApplicationContext())){Reminders.sync(a,fresh);}
                    }else{
                        a.changed(0);
                        a.toast("已恢复 "+count+" 项，重复记录已跳过");
                    }
                });
            }catch(Exception e){a.runOnUiThread(()->a.toast("恢复失败，新增操作已回滚"));}
        }));
        dlg.show();
    }
}
