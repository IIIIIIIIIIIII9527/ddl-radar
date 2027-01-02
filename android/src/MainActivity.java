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
    int BG=0xfff3f6fc, INK=0xff142546, GREY=0xff566885, BLUE=0xff2958ce,
        PAPER=0xffffffff, LIGHT=0xffe6edfc, MINT=0xff92f1cf, NAVY=0xff152f68;
    static final String[] STATUS={"已逾期","即将截止","进行中","已完成"};
    int[] TONE={0xffc34046,0xffa35704,BLUE,0xff08775e};
    boolean dark;
    private boolean important, byPriority;
    private EditText search;
    private TextView star,clearSearch;
    private int pageIndex;
    private final Runnable refreshSearch=()->showPage(0);
    Store store;
    private Vault vault;
    private LinearLayout root, list;
    private ScrollView scroll;
    private int filter=-1;
    private int category=0;
    int TEAL=0xff007565, AQUA=0xffd9f6ef;
    private NoticePage notices;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Runnable tick=new Runnable(){
        public void run(){ render(); root.postDelayed(this,60000-System.currentTimeMillis()%60000); }
    };

    protected void onCreate(Bundle state) {
        super.onCreate(state);
        dark=(getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
            ==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        if(dark){
            BG=0xff101723;INK=0xffedf3ff;GREY=0xffafc0da;PAPER=0xff1b273a;
            LIGHT=0xff283d60;BLUE=0xffa4c5ff;TEAL=0xff80e6ca;AQUA=0xff163f40;
            TONE=new int[]{0xffff999d,0xffffce85,BLUE,TEAL};
        }
        byPriority=getPreferences(0).getBoolean("prioritySort",false);
        store=new Store(this);
        Reminders.setup(this);
        vault=new Vault(this);
        notices=new NoticePage(this,vault,worker);
        root=box(false);
        root.setBackgroundColor(BG);
        insets(root);
        setContentView(root);
        LinearLayout bar=box(true);
        pad(bar,12,10,12,10);
        ImageView icon=new ImageView(this);
        icon.setImageResource(R.drawable.radar);
        bar.addView(icon,dp(34),dp(34));
        TextView name=text("  DDL 雷达",18,INK,true);
        name.setSingleLine();name.setAutoSizeTextTypeUniformWithConfiguration(11,18,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        bar.addView(name,weight());
        bar.addView(button("计划",LIGHT,BLUE,v->new PlanPage(this)));
        gap(bar,6);
        bar.addView(button("日历",LIGHT,BLUE,v->new CalendarPage(this)));
        gap(bar,8);
        bar.addView(button("统计",LIGHT,BLUE,v->new StatsPage(this)));
        gap(bar,8);
        bar.addView(button("设置",LIGHT,BLUE,v->options()));
        for(int i=2;i<bar.getChildCount();i++)if(bar.getChildAt(i) instanceof TextView)pad(bar.getChildAt(i),8,8,8,8);
        root.addView(bar);
        LinearLayout tools=box(true);pad(tools,16,0,16,8);
        search=input("搜索课程、标题或备注","");
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        tools.addView(search,weight());
        clearSearch=button("清空",BG,BLUE,v->search.setText(""));
        clearSearch.setVisibility(View.GONE);tools.addView(clearSearch);
        gap(tools,8);
        star=button("★ 重要",PAPER,TONE[1],v->{important=!important;refreshSearch.run();});
        star.setContentDescription("只看重要和紧急");tools.addView(star);
        root.addView(tools);
        root.setFocusableInTouchMode(true);root.requestFocus();
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){
                clearSearch.setVisibility(s.length()==0?View.GONE:View.VISIBLE);
                root.removeCallbacks(refreshSearch);
                root.postDelayed(refreshSearch,180);
            }
        });
        scroll=new ScrollView(this);
        list=box(false);
        pad(list,16,4,16,12);
        scroll.addView(list);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=box(true);
        pad(actions,16,10,16,14);
        actions.addView(button("＋ 添加待办",LIGHT,BLUE,v->editor(null,null,null)),weight());
        gap(actions,10);
        actions.addView(button("✦  通知提取",BLUE,PAPER,v->notices.show()),weight());
        root.addView(actions);
        openNotification(getIntent());
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        openNotification(intent);
    }
    private void openNotification(Intent intent){
        long id=intent.getLongExtra("task",0);
        if(id<=0)return;
        intent.removeExtra("task");
        Task task=store.find(id);
        if(task!=null)editor(task,null,null);
    }
    private void options(){
        new AlertDialog.Builder(this).setTitle("设置").setItems(
            new String[]{"备份与恢复","提醒与免打扰","密钥设置"},(d,i)->{
                if(i==0)FilesPage.show(this);
                else if(i==1)alertOptions();
                else settings();
            }).show();
    }
    private String clock(int m){return String.format(Locale.ROOT,"%02d:%02d",m/60,m%60);}
    private void alertOptions(){
        android.content.SharedPreferences prefs=Reminders.preferences(this);
        int start=prefs.getInt("from",0),end=prefs.getInt("until",0);
        LinearLayout body=box(false);
        Dialog dialog=sheet(body,"提醒设置");
        gap(body,16);
        boolean enabled=Reminders.enabled(this);
        body.addView(button(enabled?"发送测试通知":"开启系统通知",BLUE,PAPER,v->{
            if(!Reminders.enabled(this)){dialog.dismiss();enableAlerts();return;}
            try{Reminders.test(this);toast("已发送测试通知");}
            catch(SecurityException denied){toast("请开启通知权限");}
        }));
        gap(body,18);
        body.addView(text("免打扰时段",17,INK,true));gap(body,8);
        body.addView(text(start==end?"未开启":clock(start)+" 至 "+clock(end),20,TEAL,true));
        gap(body,8);
        body.addView(text("按本地时间延后到时段结束。届时已截止则不发送。多阶段合并为一条，测试通知不受此设置限制。",14,GREY,false));
        gap(body,12);
        body.addView(button("选择开始和结束时间",LIGHT,BLUE,v->{
            int first=start==end?1320:start,last=start==end?480:end;
            TimePickerDialog begin=new TimePickerDialog(this,(p,h,m)->{
                TimePickerDialog finish=new TimePickerDialog(this,(q,h2,m2)->{
                    int from=h*60+m,until=h2*60+m2;
                    if(from==until){toast("开始和结束时间不能相同");return;}
                    prefs.edit().putInt("from",from).putInt("until",until).apply();
                    dialog.dismiss();changed(0);alertOptions();
                },last/60,last%60,true);
                finish.setTitle("结束时间");finish.show();
            },first/60,first%60,true);
            begin.setTitle("开始时间");begin.show();
        }));
        if(start!=end)body.addView(button("关闭免打扰",BG,BLUE,v->{
            prefs.edit().remove("from").remove("until").apply();
            dialog.dismiss();changed(0);alertOptions();
        }));
        dialog.show();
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
    void changed(long id){
        if(id>0)Reminders.dismiss(this,id);
        Reminders.sync(this,store);
        render();
    }
    protected void onPause(){ root.removeCallbacks(tick);root.removeCallbacks(refreshSearch); super.onPause(); }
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
    int dp(int value){ return Math.round(value*getResources().getDisplayMetrics().density); }
    void pad(View v,int l,int t,int r,int b){ v.setPadding(dp(l),dp(t),dp(r),dp(b)); }
    LinearLayout.LayoutParams weight(){ return new LinearLayout.LayoutParams(0,-2,1); }
    LinearLayout box(boolean row){
        LinearLayout b=new LinearLayout(this);
        b.setOrientation(row ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if(row) b.setGravity(Gravity.CENTER_VERTICAL);
        return b;
    }
    GradientDrawable shape(int color,int radius) {
        GradientDrawable d=new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    TextView text(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    TextView button(String s,int bg,int fg,View.OnClickListener click) {
        TextView t=text(s,15,fg,true);
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x222958ce),shape(bg,14),null));
        t.setGravity(Gravity.CENTER); t.setMinHeight(dp(48)); pad(t,12,8,12,8);
        t.setOnClickListener(click); t.setFocusable(true);
        return t;
    }
    void gap(LinearLayout box,int n){box.addView(new Space(this),dp(n),dp(n));}
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}

    void markTab(TextView tab,boolean chosen,int color){
        tab.setBackground(new RippleDrawable(ColorStateList.valueOf(0x222958ce),
            shape(chosen?color:PAPER,14),null));
        tab.setTextColor(chosen?PAPER:color);
        tab.setSelected(chosen);
    }

    private void showPage(int index){
        pageIndex=index;render();scroll.scrollTo(0,0);
    }
    void pager(LinearLayout target,PageSlice<?> slice,java.util.function.IntConsumer show){
        if(slice.pages==1)return;
        int current=slice.index;
        LinearLayout row=box(true);
        TextView back=button("上一页",LIGHT,BLUE,v->show.accept(current-1));
        TextView next=button("下一页",LIGHT,BLUE,v->show.accept(current+1));
        back.setEnabled(current>0);next.setEnabled(current+1<slice.pages);
        if(!back.isEnabled())back.setAlpha(.45f);
        if(!next.isEnabled())next.setAlpha(.45f);
        TextView label=text((current+1)+" / "+slice.pages,14,GREY,true);label.setGravity(Gravity.CENTER);
        row.addView(back,weight());row.addView(label,weight());row.addView(next,weight());
        target.addView(row);gap(target,10);
    }

    void render(){
        list.removeAllViews();
        LocalDateTime now=LocalDateTime.now();
        Dashboard view=new Dashboard(store.all(),now,search.getText().toString(),category,filter,important,byPriority);
        List<Task> all=view.visible;
        int[] count=view.counts, totals=view.totals;
        markTab(star,important,TONE[1]);
        boolean narrowed=important || search.length()>0;
        LinearLayout panel=box(false);
        panel.setBackground(shape(NAVY,22)); pad(panel,16,14,16,10);
        panel.addView(text(now.getMonthValue()+" 月 "+now.getDayOfMonth()+" 日  ·  星期"+"一二三四五六日".charAt(now.getDayOfWeek().getValue()-1),14,MINT,true));
        gap(panel,5);
        LinearLayout overview=box(true);
        overview.addView(text((totals[category]-count[3])+" 项待完成",24,Color.WHITE,true),weight());
        overview.addView(text(view.today==0?"今日无截止":"今日截止 · 已完成 "+view.finished+"/"+view.today,13,MINT,true));
        panel.addView(overview);
        gap(panel,8);
        if(view.today>0){
            ProgressBar progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            progress.setMax(view.today);progress.setProgress(view.finished);
            progress.setProgressTintList(ColorStateList.valueOf(MINT));
            progress.setProgressBackgroundTintList(ColorStateList.valueOf(0xff47639a));
            panel.addView(progress,-1,dp(6));gap(panel,6);
        }
        LinearLayout stats=box(true);
        String[] labels={"已逾期","24 小时内","进行中","已完成"};
        for(int k=0;k<4;k++){
            int index=k;
            LinearLayout item=box(false);
            item.setGravity(Gravity.CENTER);
            item.setBackground(shape(filter==k ? 0xff385596 : NAVY,12)); pad(item,0,4,0,4);
            item.addView(text(""+count[k],21,new int[]{0xffffaca5,0xffffd491,0xffbed4ff,MINT}[k],true));
            item.addView(text(labels[k],12,0xffd5e2fe,false));
            item.setOnClickListener(v->{filter=filter==index ? -1 : index; showPage(0);});
            stats.addView(item,weight());
        }
        panel.addView(stats); list.addView(panel);
        FocusSession active=store.focus();
        if(active!=null){
            gap(list,10);
            list.addView(button("查看专注计时  ·  目标 "+active.minutes+" 分钟",AQUA,TEAL,v->new FocusPage(this,this::render)));
        }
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
            int index=i,color=i==0?(dark?INK:NAVY):i==1?BLUE:TEAL;
            TextView tab=button(kinds[i]+" "+totals[i],PAPER,color,v->{category=index;showPage(0);});
            markTab(tab,category==i,color);
            if(i>0)gap(tabs,8);
            tabs.addView(tab,weight());
        }
        list.addView(tabs);
        LinearLayout heading=box(true);
        heading.addView(text(filter<0 ? "待办清单" : STATUS[filter],17,INK,true),weight());
        if(filter>=0) heading.addView(button("清除状态筛选",BG,BLUE,v->{filter=-1;showPage(0);}));
        else heading.addView(button(byPriority?"按优先级 ⇅":"按截止时间 ⇅",BG,BLUE,v->{
            byPriority=!byPriority;
            getPreferences(0).edit().putBoolean("prioritySort",byPriority).apply();
            showPage(0);
        }));
        heading.setMinimumHeight(dp(50)); list.addView(heading);
        if(all.isEmpty()){
            LinearLayout empty=box(false); empty.setGravity(Gravity.CENTER);
            empty.setBackground(shape(PAPER,18)); pad(empty,20,36,20,36);
            ImageView radar=new ImageView(this);
            radar.setImageResource(R.drawable.radar);
            empty.addView(radar,dp(52),dp(52)); gap(empty,16);
            empty.addView(text(narrowed?"没有匹配的待办":totals[category]==0 ? "添加第一项"+(category==2?"日常任务":category==1?"作业":"待办") : "这里暂时没有待办",19,INK,true));
            gap(empty,8);
            TextView hint=text(narrowed?"试试其他关键词或清除筛选":totals[category]==0 ? "可记录有截止时间的作业，\n也可以只写下今天想做的事。" : "点击上方数字切换状态",14,GREY,false);
            hint.setGravity(Gravity.CENTER); empty.addView(hint);
            if(narrowed)empty.addView(button("清除筛选",PAPER,BLUE,v->{
                important=false;category=0;filter=-1;search.setText("");
            }));
            list.addView(empty);
        }
        PageSlice<Task> slice=new PageSlice<>(all,pageIndex);
        pageIndex=slice.index;
        pager(list,slice,this::showPage);
        for(Task t:slice.items){
            int s=t.status(now);

            LinearLayout card=box(true);
            card.setBackground(shape(PAPER,18)); pad(card,4,12,14,12);
            CheckBox check=new CheckBox(this); check.setChecked(t.done);
            int accent=t.daily?TEAL:BLUE;
            check.setButtonTintList(ColorStateList.valueOf(accent));
            check.setContentDescription((t.done?"撤销完成 ":"完成 ")+t.title);
            check.setOnClickListener(v->{
                try{
                    Task next=store.toggle(t.id);
                    changed(t.id);
                    if(next!=null)toast("本期已完成，下一期 "+next.due.replace('T',' '));
                }catch(SQLiteConstraintException duplicate){
                    render();toast("下一期已有同名任务。请先调整期限或关闭重复。");
                }catch(IllegalArgumentException invalid){render();toast(invalid.getMessage());}
            });
            card.addView(check,dp(48),dp(52));
            LinearLayout info=box(false);
            LinearLayout line=box(true);
            TextView badge=text(t.category(),13,accent,true);
            badge.setBackground(shape(t.daily?AQUA:LIGHT,7));pad(badge,8,3,8,3);
            line.addView(badge);gap(line,7);
            line.addView(text(t.course,13,GREY,false),weight());
            if(t.priority!=Task.NORMAL){
                line.addView(text(Task.PRIORITIES[t.priority],13,t.priority==3?TONE[0]:t.priority==2?TONE[1]:GREY,true));
                gap(line,8);
            }
            line.addView(text(STATUS[s],13,TONE[s],true));
            info.addView(line); gap(info,5);
            TextView title=text(t.title,17,t.done?GREY:INK,true);
            if(t.done) title.setPaintFlags(title.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);
            info.addView(title); gap(info,6);
            info.addView(text(t.due.isEmpty()?"不限时间":t.due.replace('T',' ')+" 截止",13,GREY,false));
            if(t.estimate>0)info.addView(text("已学习 "+t.studied+" / "+t.estimate+" 分钟",13,TEAL,true));
            if(t.repeat.unit!=0)info.addView(text("↻ "+t.repeat.label(),13,accent,true));
            String remaining=Dashboard.countdown(t,now);
            if(!remaining.isEmpty())info.addView(text(remaining,14,TONE[s],true));
            card.addView(info,weight());
            if(!t.details.isEmpty()){
                TextView infoText=text(t.details,13,GREY,false);infoText.setMaxLines(2);
                infoText.setEllipsize(TextUtils.TruncateAt.END);info.addView(infoText);
            }
            if(!t.done && s!=0 && t.lead>0)info.addView(text(t.sent?"提醒已全部发送":Schedule.describe(t.schedule.pending())+"提醒",13,accent,false));
            card.setOnClickListener(v->editor(t,null,null));
            swipeToToggle(card,check);
            list.addView(card);gap(list,10);
        }
        pager(list,slice,this::showPage);
    }

    private void swipeToToggle(View card,CheckBox check){
        int slop=ViewConfiguration.get(this).getScaledTouchSlop();
        card.setOnTouchListener(new View.OnTouchListener(){
            float startX,startY;
            boolean sliding;
            public boolean onTouch(View v,MotionEvent e){
                float dx=e.getRawX()-startX,dy=e.getRawY()-startY;
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        startX=e.getRawX();startY=e.getRawY();sliding=false;break;
                    case MotionEvent.ACTION_MOVE:
                        if(Math.abs(dx)>slop && Math.abs(dx)>2*Math.abs(dy)){
                            sliding=true;v.getParent().requestDisallowInterceptTouchEvent(true);
                        }
                        if(sliding)v.setTranslationX(dx*0.45f);
                        break;
                    case MotionEvent.ACTION_UP:
                        v.setTranslationX(0);
                        if(sliding && Math.abs(dx)>v.getWidth()/3)check.performClick();
                        else if(!sliding && Math.hypot(dx,dy)<slop)v.performClick();
                        break;
                    case MotionEvent.ACTION_CANCEL:v.setTranslationX(0);break;
                }
                return true;
            }
        });
    }

    EditText input(String hint,String value) {
        EditText e=new EditText(this);
        e.setTextSize(16); e.setTextColor(INK); e.setHintTextColor(GREY);
        e.setText(value); e.setHint(hint); e.setSingleLine(true);
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setBackground(shape(PAPER,12)); e.setMinHeight(dp(50)); pad(e,12,10,12,10);
        return e;
    }
    void breakdown(EditText details,EditText estimate){Breakdown.show(this,vault,worker,details,estimate);}
    void settings(){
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

    Dialog sheet(LinearLayout body,String heading){
        Dialog dlg=new Dialog(this,dark?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
        ScrollView page=new ScrollView(this); insets(page); page.setBackgroundColor(BG);
        pad(body,18,14,18,24); page.addView(body);
        LinearLayout top=box(true);
        top.addView(text(heading,23,INK,true),weight());
        top.addView(button("返回",LIGHT,BLUE,v->dlg.dismiss())); body.addView(top);
        dlg.setContentView(page);
        dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN);
        return dlg;
    }

    void editor(Task old,DeepSeek.Draft draft,Runnable saved){
        editor(old,draft,saved,null);
    }
    void editor(Task old,DeepSeek.Draft draft,Runnable saved,LocalDate preset){
        new TaskEditor(this).show(old,draft,saved,preset,category==2);
    }

    void afterSave(Task task,Runnable saved){
        if(category!=0)category=task.daily?2:1;
        if(task.priority<2)important=false;
        if(search.length()>0)search.setText("");
        filter=-1;pageIndex=0;changed(task.id);scroll.scrollTo(0,0);
        if(saved!=null)saved.run();
        if(!task.done && task.status(LocalDateTime.now())!=0 && task.lead>0 && !Reminders.enabled(this)){
            if(!getPreferences(0).getBoolean("asked",false))enableAlerts();
            else toast("已保存。请在首页开启系统通知才能收到提醒。");
        }else toast(task.daily?"日常任务已保存":"作业已保存");
    }

    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code>=Transfer.JSON && code<=Transfer.IMPORT && result==RESULT_OK && data!=null && data.getData()!=null)
            FilesPage.process(this,worker,code,data.getData());
        if(code==NoticePage.PICK_SCREENSHOT && result==RESULT_OK && data!=null)
            notices.accept(data);
    }
}
