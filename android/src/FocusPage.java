package cn.ddlradar.app;

import android.app.*;
import android.database.sqlite.*;
import android.graphics.Color;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.LocalDateTime;
import java.util.Locale;

final class FocusPage {
    private final MainActivity a;
    private final Runnable changed;
    private Dialog dialog;
    private final SQLiteDatabase db;
    private LinearLayout body;
    private final int boot;
    private FocusSession session;
    private TextView clock,status,toggle,save;
    private ProgressBar progress;
    private final Runnable tick=this::update;

    static void begin(MainActivity a,Task t,Runnable changed){
        if(a.store.focus()!=null){new FocusPage(a,changed);return;}
        int max=Math.min(120,t.estimate-t.studied);
        EditText amount=a.input("分钟",""+Math.min(max,25));
        amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        amount.setSelectAllOnFocus(true);
        AlertDialog start=new AlertDialog.Builder(a).setTitle("专注 · "+t.title)
            .setMessage("本次学习几分钟？可选 1 至 "+max+" 分钟。")
            .setView(amount).setNegativeButton("取消",null).setPositiveButton("开始专注",null).create();
        start.show();
        start.getButton(-1).setOnClickListener(v->{
            try{
                int n=Integer.parseInt(amount.getText().toString());
                if(n<1 || n>max)throw new NumberFormatException();
                FocusSession.start(a.store.getWritableDatabase(),t.id,n,SystemClock.elapsedRealtime(),boot(a));
                start.dismiss();changed.run();new FocusPage(a,changed);
            }catch(NumberFormatException invalid){amount.setError("请输入 1 至 "+max+" 的整数");}
            catch(IllegalArgumentException invalid){a.toast(invalid.getMessage());start.dismiss();changed.run();}
            catch(SQLiteException failed){a.toast("无法保存计时，请检查存储空间");}
        });
    }

    private static int boot(MainActivity a){
        return Settings.Global.getInt(a.getContentResolver(),Settings.Global.BOOT_COUNT,-1);
    }
    FocusPage(MainActivity a,Runnable changed){
        this.a=a;this.changed=changed;boot=boot(a);
        db=a.store.getWritableDatabase();session=FocusSession.load(db);
        Task t=session==null?null:a.store.find(session.taskId);
        if(t==null){a.toast("当前没有专注计时");changed.run();return;}
        body=a.box(false);
        dialog=a.sheet(body,"专注计时");
        a.gap(body,20);
        LinearLayout panel=a.box(false);panel.setBackground(a.shape(a.NAVY,20));
        a.pad(panel,18,20,18,22);panel.setGravity(Gravity.CENTER_HORIZONTAL);
        status=a.text("",15,a.MINT,true);panel.addView(status);
        clock=a.text("",54,Color.WHITE,true);clock.setGravity(Gravity.CENTER);
        clock.setTypeface(android.graphics.Typeface.MONOSPACE);
        a.gap(panel,12);panel.addView(clock);a.gap(panel,14);
        progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(a.MINT));
        progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff47639a));
        progress.setMax((int)session.limit());
        panel.addView(progress,-1,a.dp(7));a.gap(panel,16);
        panel.addView(a.text(t.course+" · "+t.title,17,Color.WHITE,true));
        a.gap(panel,6);panel.addView(a.text("已学习 "+t.studied+" / "+t.estimate+" 分钟",14,a.MINT,false));
        body.addView(panel);a.gap(body,18);
        toggle=a.button("",a.BLUE,a.PAPER,v->change(()->{
            long now=SystemClock.elapsedRealtime();
            session.setRunning(db,session.started<0 || session.interrupted(now,boot),now,boot);
            session=FocusSession.load(db);update();
        }));
        body.addView(toggle);a.gap(body,10);
        save=a.button("",a.AQUA,a.TEAL,v->confirm());body.addView(save);
        a.gap(body,12);
        body.addView(a.text("返回首页或锁屏后继续计时，达到目标后停止累计。请回到这里确认记录，按整分钟计入保存当天。",14,a.GREY,false));
        a.gap(body,16);
        body.addView(a.button("放弃本次专注",a.BG,a.TONE[0],v->
            new AlertDialog.Builder(a).setTitle("放弃这次计时？").setMessage("本次用时将不会写入作业进度。")
                .setNegativeButton("返回",null).setPositiveButton("放弃",(d,w)->change(()->{
                    session.discard(db);dialog.dismiss();
                })).show()));
        dialog.setOnDismissListener(d->{body.removeCallbacks(tick);if(!a.isDestroyed())changed.run();});
        body.getViewTreeObserver().addOnWindowFocusChangeListener(focused->{
            body.removeCallbacks(tick);
            if(focused)update();
        });
        dialog.show();update();
    }

    private void change(Runnable action){
        try{action.run();}
        catch(IllegalArgumentException stale){a.toast(stale.getMessage());dialog.dismiss();}
        catch(SQLiteException failed){a.toast("保存失败，计时仍保留，请重试");}
    }
    private void update(){
        body.removeCallbacks(tick);
        if(!dialog.isShowing() || a.isDestroyed())return;
        long now=SystemClock.elapsedRealtime(),used=session.elapsed(now,boot);
        long seconds=(session.limit()-used+999)/1000;
        boolean reset=session.interrupted(now,boot),paused=session.started<0 || reset;
        clock.setText(String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60));
        status.setText(reset?"设备已重启 · 仅保留上次暂停前的用时":
            (seconds==0?"目标达成":paused?"已暂停":"专注中")+"   ·   目标 "+session.minutes+" 分钟");
        progress.setProgress((int)used);
        toggle.setVisibility(seconds==0?View.GONE:View.VISIBLE);
        toggle.setText(paused?"继续计时":"暂停计时");
        save.setEnabled(used>=60000);save.setAlpha(used>=60000?1f:.65f);
        save.setText(used<60000?"满 1 分钟后可记录":"结束并记录 "+used/60000+" 分钟");
        if(!paused && seconds>0)body.postDelayed(tick,1000-used%1000);
    }

    private void confirm(){
        change(()->{
            session.setRunning(db,false,SystemClock.elapsedRealtime(),boot);
            session=FocusSession.load(db);update();
            new AlertDialog.Builder(a).setTitle("更新学习进度？")
                .setMessage("将 "+session.banked/60000+" 分钟计入本次作业并重新排期。作业仍需手动勾选完成。")
                .setNegativeButton("保持暂停",null).setPositiveButton("确认记录",(d,w)->change(()->{
                    int n=session.save(db,SystemClock.elapsedRealtime(),boot,LocalDateTime.now());
                    dialog.dismiss();a.toast("已记录 "+n+" 分钟");
                })).show();
        });
    }
}
