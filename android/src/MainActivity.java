package cn.ddlradar.app;

import android.app.*;
import android.os.*;
import android.content.res.ColorStateList;
import android.database.sqlite.SQLiteConstraintException;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.*;
import android.content.Intent;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    static final int BG=0xfff3f6fc, INK=0xff142546, GREY=0xff566885, BLUE=0xff2958ce,
        PAPER=0xffffffff, LIGHT=0xffe6edfc, MINT=0xff92f1cf, NAVY=0xff152f68;
    static final String[] STATUS={"已逾期","即将截止","进行中","已完成"};
    static final int[] TONE={0xffc34046,0xffa35704,BLUE,0xff08775e};
    private Store store;
    private Vault vault;
    private LinearLayout root, list;
    private ScrollView scroll;
    private int filter=-1;
    private int category=0;
    private static final int TEAL=0xff007565, AQUA=0xffd9f6ef;
    private java.util.function.Consumer<android.net.Uri> selectedImage;
    private static final int PICK_SCREENSHOT=61;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Runnable tick=new Runnable(){
        public void run(){ render(); root.postDelayed(this,60000-System.currentTimeMillis()%60000); }
    };

    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store=new Store(this);
        Reminders.setup(this);
        vault=new Vault(this);
        root=box(false);
        root.setBackgroundColor(BG);
        insets(root);
        setContentView(root);
        LinearLayout bar=box(true);
        pad(bar,18,10,18,10);
        ImageView icon=new ImageView(this);
        icon.setImageResource(R.drawable.radar);
        bar.addView(icon,dp(34),dp(34));
        TextView name=text("  DDL 雷达",21,INK,true);
        bar.addView(name,weight());
        bar.addView(button("密钥设置",LIGHT,BLUE,v->settings()));
        root.addView(bar);
        scroll=new ScrollView(this);
        list=box(false);
        pad(list,16,4,16,12);
        scroll.addView(list);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=box(true);
        pad(actions,16,10,16,14);
        actions.addView(button("＋ 添加待办",LIGHT,BLUE,v->editor(null,null,null)),weight());
        gap(actions,10);
        actions.addView(button("✦  通知提取",BLUE,PAPER,v->inbox()),weight());
        root.addView(actions);
    }
    protected void onResume(){ super.onResume(); Reminders.sync(this,store);root.removeCallbacks(tick); tick.run(); }
    private void enableAlerts(){
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Reminders.PERMISSION)!=0 &&
           (!getPreferences(0).getBoolean("asked",false) || shouldShowRequestPermissionRationale(Reminders.PERMISSION))){
            getPreferences(0).edit().putBoolean("asked",true).apply();
            requestPermissions(new String[]{Reminders.PERMISSION},20);
        }else{
            Intent intent=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName());
            if(getSystemService(NotificationManager.class).areNotificationsEnabled()){
                intent.setAction(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
                intent.putExtra(Settings.EXTRA_CHANNEL_ID,Reminders.CHANNEL);
            }
            startActivity(intent);
        }
    }
    private void changed(long id){
        if(id>0)Reminders.dismiss(this,id);
        Reminders.sync(this,store);
        render();
    }
    protected void onPause(){ root.removeCallbacks(tick); super.onPause(); }
    protected void onDestroy(){ worker.shutdownNow(); store.close(); super.onDestroy(); }

    private void insets(View view) {
        if (Build.VERSION.SDK_INT>=30) {
            view.setOnApplyWindowInsetsListener((v,w)->{
                Insets i=w.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(i.left,i.top,i.right,i.bottom);
                return WindowInsets.CONSUMED;
            });
        } else view.setFitsSystemWindows(true);
    }
    private int dp(int value){ return Math.round(value*getResources().getDisplayMetrics().density); }
    private void pad(View v,int l,int t,int r,int b){ v.setPadding(dp(l),dp(t),dp(r),dp(b)); }
    private LinearLayout.LayoutParams weight(){ return new LinearLayout.LayoutParams(0,-2,1); }
    private LinearLayout box(boolean row){
        LinearLayout b=new LinearLayout(this);
        b.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if(row) b.setGravity(Gravity.CENTER_VERTICAL);
        return b;
    }
    private GradientDrawable shape(int color,int radius) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private TextView text(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private TextView button(String s,int bg,int fg,View.OnClickListener click) {
        TextView t=text(s,15,fg,true);
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x222958ce),shape(bg,14),null));
        t.setGravity(Gravity.CENTER); t.setMinHeight(dp(48)); pad(t,12,8,12,8);
        t.setOnClickListener(click); t.setFocusable(true);
        return t;
    }
    private void gap(LinearLayout box,int n){box.addView(new Space(this),dp(n),dp(n));}
    private void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}

    private void markTab(TextView tab,boolean chosen,int color){
        tab.setBackground(new RippleDrawable(ColorStateList.valueOf(0x222958ce),
            shape(chosen?color:PAPER,14),null));
        tab.setTextColor(chosen?PAPER:color);
        tab.setSelected(chosen);
    }

    private void render(){
        list.removeAllViews();
        List<Task> all=store.all();
        int daily=0;
        for(Task t:all)if(t.daily)daily++;
        int[] totals={all.size(),all.size()-daily,daily};
        if(category!=0)all.removeIf(t->t.daily!=(category==2));
        LocalDateTime now=LocalDateTime.now();
        int[] count=new int[4];
        for(Task t:all)count[t.status(now)]++;
        LinearLayout panel=box(false);
        panel.setBackground(shape(NAVY,22)); pad(panel,18,18,18,16);
        panel.addView(text(now.getMonthValue()+" 月 "+now.getDayOfMonth()+" 日  ·  星期"+"一二三四五六日".charAt(now.getDayOfWeek().getValue()-1),14,MINT,true));
        gap(panel,5);
        panel.addView(text((all.size()-count[3])+" 项"+(category==0?"":category==1?"作业":"日常任务")+"待完成",27,PAPER,true));
        gap(panel,14);
        LinearLayout stats=box(true);
        String[] labels={"已逾期","24 小时内","进行中","已完成"};
        for(int k=0;k<4;k++){
            int index=k;
            LinearLayout item=box(false);
            item.setGravity(Gravity.CENTER);
            item.setBackground(shape(filter==k ? 0xff385596 : NAVY,12)); pad(item,0,4,0,4);
            item.addView(text(""+count[k],21,new int[]{0xffffaca5,0xffffd491,0xffbed4ff,MINT}[k],true));
            item.addView(text(labels[k],12,0xffd5e2fe,false));
            item.setOnClickListener(v->{filter=filter==index ? -1 : index; render();});
            stats.addView(item,weight());
        }
        panel.addView(stats); list.addView(panel);
        if(!Reminders.enabled(this)){
            for(Task t:all)if(t.lead>0 && !t.done && t.status(now)!=0){
                gap(list,10);
                list.addView(button("系统通知未开启 · 点击启用提醒",LIGHT,BLUE,v->enableAlerts()));
                break;
            }
        }
        gap(list,14);
        LinearLayout tabs=box(true);
        String[] kinds={"全部","作业","日常"};
        for(int i=0;i<kinds.length;i++){
            int index=i,color=i==0?NAVY:i==1?BLUE:TEAL;
            TextView tab=button(kinds[i]+" "+totals[i],PAPER,color,v->{category=index;render();});
            markTab(tab,category==i,color);
            if(i>0)gap(tabs,8);
            tabs.addView(tab,weight());
        }
        list.addView(tabs);
        LinearLayout heading=box(true);
        heading.addView(text(filter<0 ? "待办清单" : STATUS[filter],17,INK,true),weight());
        if(filter>=0) heading.addView(button("清除状态筛选",BG,BLUE,v->{filter=-1;render();}));
        else heading.addView(text("按截止时间排序 ↓",13,GREY,false));
        heading.setMinimumHeight(dp(50)); list.addView(heading);
        if(all.isEmpty() || (filter>=0 && count[filter]==0)){
            LinearLayout empty=box(false); empty.setGravity(Gravity.CENTER);
            empty.setBackground(shape(PAPER,18)); pad(empty,20,36,20,36);
            ImageView radar=new ImageView(this);
            radar.setImageResource(R.drawable.radar);
            empty.addView(radar,dp(52),dp(52)); gap(empty,16);
            empty.addView(text(all.isEmpty() ? "添加第一项"+(category==2?"日常任务":category==1?"作业":"待办") : "这里暂时没有待办",19,INK,true));
            gap(empty,8);
            TextView hint=text(all.isEmpty() ? "可记录有截止时间的作业，\n也可以只写下今天想做的事。" : "点击上方数字切换状态",14,GREY,false);
            hint.setGravity(Gravity.CENTER); empty.addView(hint); list.addView(empty);
        }
        for(Task t:all){
            int s=t.status(now);
            if(filter>=0 && filter!=s)continue;
            LinearLayout card=box(true);
            card.setBackground(shape(PAPER,18)); pad(card,4,12,14,12);
            CheckBox check=new CheckBox(this); check.setChecked(t.done);
            int accent=t.daily?TEAL:BLUE;
            check.setButtonTintList(ColorStateList.valueOf(accent));
            check.setContentDescription((t.done?"撤销完成 ":"完成 ")+t.title);
            check.setOnClickListener(v->{
                store.save(t.toggled());
                changed(t.id);
            });
            card.addView(check,dp(48),dp(52));
            LinearLayout info=box(false);
            LinearLayout line=box(true);
            TextView badge=text(t.category(),13,accent,true);
            badge.setBackground(shape(t.daily?AQUA:LIGHT,7));pad(badge,8,3,8,3);
            line.addView(badge);gap(line,7);
            line.addView(text(t.course,13,GREY,false),weight());
            line.addView(text(STATUS[s],13,TONE[s],true));
            info.addView(line); gap(info,5);
            TextView title=text(t.title,17,t.done?GREY:INK,true);
            if(t.done) title.setPaintFlags(title.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);
            info.addView(title); gap(info,6);
            info.addView(text(t.due.isEmpty()?"不限时间":t.due.replace('T',' ')+" 截止",13,GREY,false));
            card.addView(info,weight());
            if(!t.details.isEmpty()){
                TextView infoText=text(t.details,13,GREY,false);infoText.setMaxLines(2);
                infoText.setEllipsize(TextUtils.TruncateAt.END);info.addView(infoText);
            }
            if(!t.done && s!=0 && t.lead>0)info.addView(text(t.sent?"已发送提醒":leadName(t.lead),13,accent,false));
            card.setOnClickListener(v->editor(t,null,null)); list.addView(card); gap(list,10);
        }
    }

    private EditText input(String hint,String value) {
        EditText e=new EditText(this);
        e.setTextSize(16); e.setTextColor(INK); e.setHintTextColor(GREY);
        e.setText(value); e.setHint(hint); e.setSingleLine(true);
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setBackground(shape(PAPER,12)); e.setMinHeight(dp(50)); pad(e,12,10,12,10);
        return e;
    }
    private void settings(){
        LinearLayout body=box(false);
        pad(body,22,12,22,0);
        body.addView(text((vault.configured()?"已保存密钥，可替换或清除。":"还没有设置密钥。")+
            "\n使用你自己的 DeepSeek API Key，密钥加密存放在本机。提取按你的账户用量计费。",14,GREY,false));
        gap(body,12);
        EditText key=input("输入 API Key","");
        key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setBackground(shape(BG,12));
        body.addView(key);
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle("DeepSeek 密钥").setView(body)
            .setPositiveButton("保存",null).setNegativeButton("取消",null)
            .setNeutralButton(vault.configured()?"清除":null,(d,w)->{
                try {vault.clear();toast("本机密钥已清除");} catch(Exception e){toast("清除失败");}
            }).create();
        dlg.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dlg.show();
        dlg.getButton(-1).setOnClickListener(v->{
            String token=key.getText().toString().trim();
            if(!token.matches("[!-~]{12,256}")){key.setError("请检查密钥长度和空格");return;}
            try {vault.save(token);dlg.dismiss();toast("已保存在本机，首次提取时验证");}
            catch(Exception ex){toast("保存失败，请检查设备密钥库");}
        });
    }

    private static final int[] LEADS={0,15,30,60,120,360,1440};
    private String leadName(int n){
        if(n==0)return "不提醒";
        return "提前 "+(n>=60?n/60+" 小时":n+" 分钟")+"提醒";
    }
    private Dialog sheet(LinearLayout body,String heading){
        Dialog dlg=new Dialog(this,android.R.style.Theme_Material_Light_NoActionBar);
        ScrollView page=new ScrollView(this); insets(page); page.setBackgroundColor(BG);
        pad(body,18,14,18,24); page.addView(body);
        LinearLayout top=box(true);
        top.addView(text(heading,23,INK,true),weight());
        top.addView(button("返回",LIGHT,BLUE,v->dlg.dismiss())); body.addView(top);
        dlg.setContentView(page);
        dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        return dlg;
    }

    private void editor(Task old,DeepSeek.Draft draft,Runnable saved){
        LinearLayout body=box(false);
        Dialog dlg=sheet(body,old!=null?"编辑待办":draft!=null?"核对草稿":"添加待办");
        Task item=old!=null?old:draft!=null?draft.task:new Task(0,"","","",false);
        LinearLayout kinds=box(true);gap(body,10);body.addView(kinds);
        TextView study=button("课程作业",LIGHT,BLUE,null), daily=button("日常任务",AQUA,TEAL,null);
        kinds.addView(study,weight());gap(kinds,10);kinds.addView(daily,weight());
        if(draft!=null && !draft.evidence.isEmpty()){
            gap(body,12);body.addView(text("通知原文 · "+draft.evidence,14,BLUE,false));
        }
        EditText course=input("例如，软件工程",item.course);
        EditText title=input("例如，提交项目报告",item.title);
        TextView due=button(item.due.isEmpty()?"选择日期和时间":item.due.replace('T',' '),PAPER,BLUE,null);
        due.setTag(item.due);
        EditText details=input("提交平台、格式、命名要求等",item.details);
        details.setSingleLine(false); details.setMinLines(2); details.setMaxLines(6);
        details.setGravity(Gravity.TOP);
        int initialLead=old==null || item.due.isEmpty()?Task.DEFAULT_LEAD:item.lead;
        TextView lead=button(leadName(initialLead),PAPER,BLUE,null);
        lead.setTag(initialLead);
        lead.setOnClickListener(v->{
            String[] options=new String[LEADS.length];
            for(int i=0;i<options.length;i++)options[i]=leadName(LEADS[i]);
            new AlertDialog.Builder(this).setTitle("选择提醒时间").setItems(options,(dialog,i)->{
                lead.setTag(LEADS[i]);lead.setText(options[i]);
            }).show();
        });
        String[] labels={"课程 · 最多 40 字","作业名称 · 最多 100 字","截止时间 · 本地时间","到期提醒","提交要求 · 选填，最多 500 字"};
        LinearLayout dateRow=box(true);
        dateRow.addView(due,weight());
        TextView clear=button("清除",BG,TEAL,null);
        dateRow.addView(clear);
        View[] fields={course,title,dateRow,lead,details};
        LinearLayout[] groups=new LinearLayout[fields.length];
        TextView[] captions=new TextView[fields.length];
        for(int i=0;i<fields.length;i++){
            LinearLayout group=groups[i]=box(false);body.addView(group);
            gap(group,12);group.addView(captions[i]=text(labels[i],14,GREY,true));gap(group,5);group.addView(fields[i]);
            if(fields[i]==lead)group.addView(text("已进入提醒时段时会立即提醒。系统可能延迟通知，建议至少提前 2 小时。",12,GREY,false));
        }
        gap(body,18);
        TextView save=button(old==null?"确认添加":"保存修改",BLUE,PAPER,null);
        body.addView(save);
        Runnable refresh=()->{
            boolean personal=daily.isSelected(), dated=!due.getTag().equals("");
            markTab(study,!personal,BLUE);markTab(daily,personal,TEAL);
            groups[0].setVisibility(personal?View.GONE:View.VISIBLE);
            captions[1].setText(personal?"任务名称 · 最多 100 字":labels[1]);
            title.setHint(personal?"例如，取快递或去图书馆":"例如，提交项目报告");
            captions[2].setText(personal?"截止时间 · 选填":labels[2]);
            clear.setVisibility(personal && dated?View.VISIBLE:View.GONE);
            if(!dated)due.setText(personal?"不限时间 · 点击设置":"选择日期和时间");
            groups[3].setVisibility(personal && !dated?View.GONE:View.VISIBLE);
            captions[4].setText(personal?"备注 · 选填，最多 500 字":labels[4]);
            details.setHint(personal?"地点、物品或其他备忘":"提交平台、格式、命名要求等");
            int color=personal?TEAL:BLUE;
            due.setTextColor(color);lead.setTextColor(color);
            save.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(color,14),null));
        };
        daily.setSelected(item.daily || (old==null && draft==null && category==2));
        refresh.run();
        study.setOnClickListener(v->{daily.setSelected(false);refresh.run();});
        daily.setOnClickListener(v->{daily.setSelected(true);refresh.run();});
        clear.setOnClickListener(v->{due.setTag("");refresh.run();});
        due.setOnClickListener(v->pick(due,refresh));
        save.setOnClickListener(v->{
            try{
                int minutes=(int)lead.getTag();
                String end=(String)due.getTag();
                boolean sent=item.sent && end.equals(item.due) && minutes==item.lead;
                Task task=new Task(item.id,course.getText().toString(),title.getText().toString(),end,
                    item.done,details.getText().toString(),minutes,sent,daily.isSelected());
                store.save(task);
                if(category!=0)category=task.daily?2:1;
                dlg.dismiss();filter=-1;changed(task.id);scroll.scrollTo(0,0);
                if(saved!=null)saved.run();
                if(!task.done && task.status(LocalDateTime.now())!=0 && task.lead>0 && !Reminders.enabled(this)){
                    if(!getPreferences(0).getBoolean("asked",false))enableAlerts();
                    else toast("已保存。请在首页开启系统通知才能收到提醒。");
                }else toast(task.daily?"日常任务已保存":"作业已保存");
            }catch(SQLiteConstraintException e){toast("这项待办已存在");}
            catch(IllegalArgumentException e){toast(e.getMessage());}
        });
        if(old!=null)body.addView(button("删除待办",BG,TONE[0],v->new AlertDialog.Builder(this)
            .setMessage("确认删除「"+old.title+"」？").setNegativeButton("取消",null)
            .setPositiveButton("删除",(d,w)->{store.delete(old);dlg.dismiss();changed(old.id);}).show()));
        dlg.show();
    }

    private void chooseImage(){
        if(Build.VERSION.SDK_INT>=33){
            try {
                startActivityForResult(new Intent(android.provider.MediaStore.ACTION_PICK_IMAGES)
                    .setType("image/*"),PICK_SCREENSHOT);
                return;
            }catch(android.content.ActivityNotFoundException unavailable){ /* use documents picker */ }
        }
        try{
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),PICK_SCREENSHOT);
        }catch(android.content.ActivityNotFoundException unavailable){toast("无法打开相册，请改用粘贴文字");}
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==PICK_SCREENSHOT && result==RESULT_OK && data!=null && data.getData()!=null){
            if(selectedImage==null)inbox();
            selectedImage.accept(data.getData());
        }
    }
    private void inbox(){
        LinearLayout body=box(false);
        Dialog dlg=sheet(body,"通知提取");
        gap(body,16);
        TextView pick=button("从相册选择通知截图",BLUE,PAPER,null);
        body.addView(pick);
        TextView ocrStatus=text("微信 / QQ 群截图 · 手机本地识别，图片不上传",13,GREY,false);
        gap(body,6);body.addView(ocrStatus);gap(body,14);
        body.addView(text("粘贴或校对通知 · 最多 6000 字",16,INK,true));gap(body,6);
        EditText notice=input("例如：软件工程明晚八点前提交报告。","");
        notice.setSingleLine(false); notice.setMinLines(4); notice.setMaxLines(8);
        notice.setGravity(Gravity.TOP);body.addView(notice);gap(body,10);
        TextView local=button("手动补全作业",LIGHT,BLUE,null);
        body.addView(local);
        TextView info=text("本地识别时间，无需联网。未注明发布日期时以今天为准。",13,GREY,false);
        body.addView(info);
        LinearLayout suggestions=box(false);
        body.addView(suggestions);
        gap(body,18);
        body.addView(text("DeepSeek · 多项作业",17,INK,true));gap(body,6);
        body.addView(text("仅点击 AI 提取才发送上方文字和参考日期。请先删除个人信息。最多 8 项。",13,GREY,false));
        gap(body,10);
        LinearLayout controls=box(true);
        controls.addView(button("密钥设置",LIGHT,BLUE,v->settings()));gap(controls,8);
        TextView run=button("AI 提取草稿",NAVY,PAPER,null);
        controls.addView(run,weight());body.addView(controls);gap(body,10);
        TextView feedback=text("",14,BLUE,false);body.addView(feedback);
        LinearLayout results=box(false);body.addView(results);
        selectedImage=uri->{
            pick.setEnabled(false);run.setEnabled(false);local.setEnabled(false);notice.setEnabled(false);
            pick.setText("正在本地识别…");
            ocrStatus.setText("首次加载离线识别模型可能需要几秒");
            worker.execute(()->{
                Bitmap image=null;
                String output="";
                try{
                    image=ScreenshotOcr.decode(this,uri);
                    output=Notice.fromImage(new ScreenshotOcr().read(this,image));
                }catch(Exception | LinkageError | OutOfMemoryError error){
                    android.util.Log.w("RadarOCR",error.getClass().getSimpleName());
                }finally{if(image!=null)image.recycle();}
                String recognized=output;
                runOnUiThread(()->{
                    if(isDestroyed() || !dlg.isShowing())return;
                    pick.setText("从相册选择通知截图");
                    pick.setEnabled(true);run.setEnabled(true);local.setEnabled(true);notice.setEnabled(true);
                    if(recognized.isEmpty()){
                        ocrStatus.setText("未识别到文字，请换清晰截图或裁剪后重试。原输入已保留。");
                    }else{
                        notice.setText(recognized);
                        ocrStatus.setText("已本地识别 "+recognized.length()+" 字 · 请核对日期和数字");
                    }
                });
            });
        };
        dlg.setOnDismissListener(d->selectedImage=null);
        pick.setOnClickListener(v->{
            if(notice.length()==0)chooseImage();
            else new AlertDialog.Builder(this).setMessage("识别成功后会替换当前通知和草稿，继续吗？")
                .setPositiveButton("选择截图",(d,w)->chooseImage()).setNegativeButton("取消",null).show();
        });
        local.setOnClickListener(v->{
            String raw=notice.getText().toString();
            editor(null,new DeepSeek.Draft(Notice.suggest(raw),raw.length()<=160?raw:""),dlg::dismiss);
        });
        notice.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){
                results.removeAllViews();feedback.setText("");run.setTag(null);
                suggestions.removeAllViews();
                local.setVisibility(View.VISIBLE);
                List<DeepSeek.Draft> multiple=Notice.split(s.toString());
                if(!multiple.isEmpty()){
                    local.setVisibility(View.GONE);
                    info.setText("本地识别到 "+multiple.size()+" 项 · 0 token，请逐项核对");
                    for(DeepSeek.Draft draft:multiple)showDraft(suggestions,draft);
                    return;
                }
                Task suggestion=Notice.suggest(s.toString());
                local.setText(suggestion.due.isEmpty()?"本地草稿 · 手动补全":"核对草稿 · "+suggestion.due.replace('T',' ')+"  ›");
                String summary=TextUtils.join(" · ",new String[]{suggestion.course.isEmpty()?"课程待补充":suggestion.course,
                    suggestion.title.isEmpty()?"作业待补充":suggestion.title});
                info.setText(s.length()>6000?"通知超过 6000 字，请分段粘贴。":summary+"（本地 0 token）");
            }
        });
        run.setOnClickListener(v->{
            String raw=Notice.clean(notice.getText().toString());
            if(raw.isEmpty() || notice.length()>6000){notice.setError("请输入 1 至 6000 字有效通知");return;}
            if(raw.equals(run.getTag())){toast("相同通知已提取，请查看下方草稿");return;}
            if(!vault.configured()){settings();return;}
            run.setEnabled(false);pick.setEnabled(false);run.setText("提取中…");notice.setEnabled(false);
            suggestions.removeAllViews();local.setVisibility(View.VISIBLE);local.setText("手动补全作业");
            info.setText("如有误，可使用本地草稿补充信息。");
            results.removeAllViews();feedback.setText("正在区分作业、提交要求和最终期限…");
            worker.execute(()->request(dlg,raw,run,feedback,notice,results,pick));
        });
        dlg.show();
    }

    private void showDraft(LinearLayout results,DeepSeek.Draft draft){
        Task t=draft.task;
        gap(results,12);
        LinearLayout card=box(false);card.setBackground(shape(PAPER,16));pad(card,14,12,14,12);
        card.addView(text(t.course.isEmpty()?"课程待补充":t.course,14,GREY,false));
        card.addView(text(t.title,17,INK,true));gap(card,6);
        card.addView(text(t.due.isEmpty()?"期限待核对，请手动选择":t.due.replace('T',' ')+" 截止",15,BLUE,true));
        if(!draft.evidence.isEmpty())card.addView(text("原文 · "+draft.evidence,13,GREY,false));
        if(!t.details.isEmpty())card.addView(text(t.details,14,INK,false));
        gap(card,8);
        TextView confirm=button("核对并添加",LIGHT,BLUE,null);
        confirm.setOnClickListener(v->editor(null,draft,()->{
            confirm.setText("✓ 已添加");confirm.setEnabled(false);card.setAlpha(0.65f);
        }));
        card.addView(confirm);results.addView(card);
    }

    private void pick(TextView due,Runnable refresh) {
        String value=(String)due.getTag();
        LocalDateTime date=value.isEmpty()?LocalDate.now().atTime(23,59):LocalDateTime.parse(value,Task.FORMAT);
        new DatePickerDialog(this,(picker,y,m,d)->new TimePickerDialog(this,(clock,h,min)->{
            String result=LocalDateTime.of(y,m+1,d,h,min).format(Task.FORMAT);
            due.setTag(result);due.setText(result.replace('T',' '));refresh.run();
        },date.getHour(),date.getMinute(),true).show(),date.getYear(),date.getMonthValue()-1,date.getDayOfMonth()).show();
    }
    private void request(Dialog dlg,String raw,TextView run,TextView feedback,EditText notice,LinearLayout results,TextView pick){
        List<DeepSeek.Draft> tasks=null;
        String message;
        try {
            DeepSeek.Reply reply=DeepSeek.extract(vault.read(),DeepSeek.read(getAssets().open("multi.txt")),raw);
            tasks=reply.drafts;
            message=(tasks.isEmpty()?"未找到明确作业，请手动补全。":"找到 "+tasks.size()+" 项作业，请逐项核对。")+reply.usage;
        }catch(DeepSeek.ApiError e){message=e.getMessage();}
        catch(java.net.SocketTimeoutException e){message="提取超时，请重试或手动填写。";}
        catch(java.io.IOException e){message="无法连接 DeepSeek，请检查网络或手动填写。";}
        catch(java.security.GeneralSecurityException e){message="无法读取密钥，请重新设置。";}
        catch(Exception e){message="返回内容或日期无效，请重试或手动填写。";}
        List<DeepSeek.Draft> drafts=tasks;
        String hint=message;
        runOnUiThread(()->{
            if(isDestroyed() || !dlg.isShowing())return;
            run.setEnabled(true);pick.setEnabled(true);run.setText("AI 提取草稿");notice.setEnabled(true);
            if(drafts!=null)run.setTag(raw);
            feedback.setText(hint);
            if(drafts!=null)for(DeepSeek.Draft d:drafts)showDraft(results,d);
        });
    }
}
