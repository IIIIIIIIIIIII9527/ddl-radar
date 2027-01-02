package cn.ddlradar.app;

import android.app.*;
import android.content.res.ColorStateList;
import android.database.sqlite.SQLiteConstraintException;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.time.*;

final class TaskEditor {
    private final MainActivity a;
    TaskEditor(MainActivity activity){a=activity;}

    private void setRepeat(TextView target,Recurrence rule){
        target.setTag(rule);
        target.setText(rule.label()+"  ▾");
    }

    private void chooseRepeat(TextView target,String due){
        new AlertDialog.Builder(a).setTitle("重复周期")
            .setItems(new String[]{"不重复","每天","每周","每月","自定义间隔"},(dlg,i)->{
                if(i<4){setRepeat(target,Recurrence.of(i,1,due));return;}
                Recurrence old=(Recurrence)target.getTag();
                LinearLayout body=a.box(false);
                a.pad(body,20,8,20,0);
                EditText interval=a.input("间隔 1 至 365",old.unit==0?"2":""+old.interval);
                interval.setInputType(InputType.TYPE_CLASS_NUMBER);
                body.addView(interval);
                Spinner units=new Spinner(a);
                units.setAdapter(new ArrayAdapter<String>(a,android.R.layout.simple_spinner_dropdown_item,
                    new String[]{"天","周","月"}));
                units.setSelection(Math.max(0,old.unit-1));
                body.addView(units,-1,a.dp(52));
                AlertDialog custom=new AlertDialog.Builder(a).setTitle("每隔").setView(body)
                    .setNegativeButton("取消",null).setPositiveButton("确定",null).create();
                custom.show();
                custom.getButton(-1).setOnClickListener(v->{
                    try{
                        int n=Integer.parseInt(interval.getText().toString());
                        setRepeat(target,Recurrence.of(units.getSelectedItemPosition()+1,n,due));
                        custom.dismiss();
                    }catch(IllegalArgumentException e){interval.setError("请输入 1 至 365 的整数");}
                });
            }).show();
    }

    void show(Task old,DeepSeek.Draft draft,Runnable saved,LocalDate preset,boolean personalDefault){
        LinearLayout body=a.box(false);
        Dialog dlg=a.sheet(body,old!=null?"编辑待办":draft!=null?"核对草稿":"添加待办");
        Task item=old!=null?old:draft!=null?draft.task:new Task(0,"","","",false);
        LinearLayout kinds=a.box(true);a.gap(body,10);body.addView(kinds);
        TextView study=a.button("课程作业",a.LIGHT,a.BLUE,null), daily=a.button("日常任务",a.AQUA,a.TEAL,null);
        kinds.addView(study,a.weight());a.gap(kinds,10);kinds.addView(daily,a.weight());
        if(draft!=null && !draft.evidence.isEmpty()){
            a.gap(body,12);body.addView(a.text("通知原文 · "+draft.evidence,14,a.BLUE,false));
        }
        EditText course=a.input("例如，软件工程",item.course);
        EditText title=a.input("例如，提交项目报告",item.title);
        TextView due=a.button(item.due.isEmpty()?"选择日期和时间":item.due.replace('T',' '),a.PAPER,a.BLUE,null);
        due.setTag(item.due);
        if(old!=null && draft!=null){
            due.setTag(draft.task.due);
            due.setText(draft.task.due.isEmpty()?"选择日期和时间":draft.task.due.replace('T',' '));
        }
        if(preset!=null){
            String value=preset.atTime(23,59).format(Task.FORMAT);
            due.setTag(value);due.setText(value.replace('T',' '));
        }
        EditText details=a.input("提交平台、格式、命名要求等",draft!=null?draft.task.details:item.details);
        details.setSingleLine(false); details.setMinLines(2); details.setMaxLines(6);
        details.setGravity(Gravity.TOP);
        int initial=old==null || item.due.isEmpty()?Schedule.bit(Task.DEFAULT_LEAD):item.schedule.selected;
        TextView lead=a.button(Schedule.describe(initial),a.PAPER,a.BLUE,null);
        lead.setTag(initial);
        lead.setOnClickListener(v->{
            String[] options=new String[Schedule.MINUTES.length];
            boolean[] checked=new boolean[options.length];
            for(int i=0;i<options.length;i++){
                options[i]="提前 "+Schedule.label(Schedule.MINUTES[i]);
                checked[i]=((int)lead.getTag() & (1<<i))!=0;
            }
            new AlertDialog.Builder(a).setTitle("提醒阶段 · 可多选")
                .setMultiChoiceItems(options,checked,(d,i,on)->checked[i]=on)
                .setPositiveButton("确定",(d,w)->{
                    int mask=0;
                    for(int i=0;i<checked.length;i++)if(checked[i])mask|=1<<i;
                    lead.setTag(mask);lead.setText(Schedule.describe(mask));
                }).setNeutralButton("不提醒",(d,w)->{lead.setTag(0);lead.setText("不提醒");})
                .setNegativeButton("取消",null).show();
        });
        String[] labels={"课程 · 最多 40 字","作业名称 · 最多 100 字","截止时间 · 本地时间","到期提醒","提交要求 · 选填，最多 500 字"};
        LinearLayout dateRow=a.box(true);
        dateRow.addView(due,a.weight());
        TextView clear=a.button("清除",a.BG,a.TEAL,null);
        dateRow.addView(clear);
        View[] fields={course,title,dateRow,lead,details};
        LinearLayout[] groups=new LinearLayout[fields.length];
        TextView[] captions=new TextView[fields.length];
        for(int i=0;i<fields.length;i++){
            LinearLayout group=groups[i]=a.box(false);body.addView(group);
            a.gap(group,12);group.addView(captions[i]=a.text(labels[i],14,a.GREY,true));a.gap(group,5);group.addView(fields[i]);
            if(fields[i]==lead)group.addView(a.text("可多选。已到达的阶段合并提醒一次，系统省电或免打扰可能延迟通知。",12,a.GREY,false));
        }
        a.gap(body,12);
        LinearLayout studyTime=a.box(false),times=a.box(true);
        LinearLayout captionsRow=a.box(true);
        captionsRow.addView(a.text("预计用时 · 分钟",14,a.GREY,true),a.weight());
        a.gap(captionsRow,8);
        captionsRow.addView(a.text("已学习 · 分钟",14,a.GREY,true),a.weight());
        studyTime.addView(captionsRow);
        EditText estimate=a.input("预计用时",item.estimate==0?"":""+item.estimate);
        EditText studied=a.input("已学习",item.studied==0?"":""+item.studied);
        for(EditText input:new EditText[]{estimate,studied})input.setInputType(InputType.TYPE_CLASS_NUMBER);
        times.addView(estimate,a.weight());a.gap(times,8);times.addView(studied,a.weight());
        a.gap(studyTime,5);studyTime.addView(times);
        studyTime.addView(a.button("AI 拆解学习步骤 · 可选",a.BG,a.BLUE,v->a.breakdown(details,estimate)));
        body.addView(studyTime);
        LinearLayout repeatGroup=a.box(false);
        TextView repeat=a.button(item.repeat.label()+"  ▾",a.PAPER,a.BLUE,null);
        repeat.setTag(item.repeat);
        repeatGroup.addView(a.text("重复周期",14,a.GREY,true));
        a.gap(repeatGroup,5);repeatGroup.addView(repeat);
        repeatGroup.addView(a.text("完成后生成下一期，跳过已过的日期。撤销完成保留下一期。",12,a.GREY,false));
        a.gap(repeatGroup,10);body.addView(repeatGroup);
        repeat.setOnClickListener(v->chooseRepeat(repeat,(String)due.getTag()));
        if(item.done && !item.completedAt.isEmpty())
            body.addView(a.text("完成于 "+item.completedAt.replace('T',' '),14,a.TEAL,true));
        LinearLayout priorities=a.box(true);
        priorities.addView(a.text("优先级",14,a.GREY,true),a.weight());
        TextView priority=a.button(Task.PRIORITIES[item.priority]+"  ▾",a.PAPER,a.BLUE,null);
        priority.setTag(item.priority);
        priority.setOnClickListener(v->new AlertDialog.Builder(a).setTitle("选择优先级")
            .setItems(Task.PRIORITIES,(dialog,i)->{
                priority.setTag(i);priority.setText(Task.PRIORITIES[i]+"  ▾");
            }).show());
        priorities.addView(priority,a.weight());body.addView(priorities);
        a.gap(body,18);
        TextView save=a.button(old==null?"确认添加":"保存修改",a.BLUE,a.PAPER,null);
        body.addView(save);
        Runnable refresh=()->{
            boolean personal=daily.isSelected(), dated=!due.getTag().equals("");
            a.markTab(study,!personal,a.BLUE);a.markTab(daily,personal,a.TEAL);
            groups[0].setVisibility(personal?View.GONE:View.VISIBLE);
            captions[1].setText(personal?"任务名称 · 最多 100 字":labels[1]);
            title.setHint(personal?"例如，取快递或去图书馆":"例如，提交项目报告");
            captions[2].setText(personal?"截止时间 · 选填":labels[2]);
            clear.setVisibility(personal && dated?View.VISIBLE:View.GONE);
            if(!dated)due.setText(personal?"不限时间 · 点击设置":"选择日期和时间");
            groups[3].setVisibility(personal && !dated?View.GONE:View.VISIBLE);
            studyTime.setVisibility(personal?View.GONE:View.VISIBLE);
            repeatGroup.setVisibility(dated && !item.done?View.VISIBLE:View.GONE);
            captions[4].setText(personal?"备注 · 选填，最多 500 字":labels[4]);
            details.setHint(personal?"地点、物品或其他备忘":"提交平台、格式、命名要求等");
            int color=personal?a.TEAL:a.BLUE;
            due.setTextColor(color);lead.setTextColor(color);
            save.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),a.shape(color,14),null));
        };
        daily.setSelected(item.daily || (old==null && draft==null && personalDefault));
        refresh.run();
        study.setOnClickListener(v->{daily.setSelected(false);refresh.run();});
        daily.setOnClickListener(v->{daily.setSelected(true);refresh.run();});
        clear.setOnClickListener(v->{due.setTag("");setRepeat(repeat,Recurrence.NONE);refresh.run();});
        due.setOnClickListener(v->pick(due,refresh));
        save.setOnClickListener(v->{
            try{
                int mask=(int)lead.getTag();
                String end=(String)due.getTag();
                Task current=old==null?item:a.store.find(item.id);
                if(current==null){a.toast("任务已删除");dlg.dismiss();return;}
                Schedule plan=current.schedule.edit(mask,end.equals(current.due));
                Recurrence rule=((Recurrence)repeat.getTag()).forDate(item.due,end);
                String stamp=LocalDateTime.now().format(Task.FORMAT);
                Task task=new Task(item.id,course.getText().toString(),title.getText().toString(),end,
                    current.done,details.getText().toString(),plan,daily.isSelected(),(int)priority.getTag(),
                    rule,item.id==0?stamp:current.createdAt,stamp,current.completedAt,
                    daily.isSelected()?0:minutes(estimate),daily.isSelected()?0:minutes(studied));
                a.store.save(task);
                dlg.dismiss();
                a.afterSave(task,saved);
            }catch(SQLiteConstraintException e){a.toast("这项待办已存在");}
            catch(IllegalArgumentException e){a.toast(e.getMessage());}
        });
        if(old!=null)body.addView(a.button("删除待办",a.BG,a.TONE[0],v->new AlertDialog.Builder(a)
            .setMessage("确认删除「"+old.title+"」？"+(old.daily?"":"本项专注计时和记录会一并删除。")+(old.repeat.unit==0?"":"删除后将停止重复。")).setNegativeButton("取消",null)
            .setPositiveButton("删除",(d,w)->{a.store.delete(old);dlg.dismiss();a.changed(old.id);if(saved!=null)saved.run();}).show()));
        dlg.show();
    }

    private int minutes(EditText value){
        if(value.length()==0)return 0;
        try{return Integer.parseInt(value.getText().toString());}
        catch(NumberFormatException e){throw new IllegalArgumentException("请输入 0 至 60000 分钟");}
    }
    private void pick(TextView due,Runnable refresh) {
        String value=(String)due.getTag();
        LocalDateTime date=value.isEmpty()?LocalDate.now().atTime(23,59):LocalDateTime.parse(value,Task.FORMAT);
        new DatePickerDialog(a,(picker,y,m,d)->new TimePickerDialog(a,(clock,h,min)->{
            String result=LocalDateTime.of(y,m+1,d,h,min).format(Task.FORMAT);
            due.setTag(result);due.setText(result.replace('T',' '));refresh.run();
        },date.getHour(),date.getMinute(),true).show(),date.getYear(),date.getMonthValue()-1,date.getDayOfMonth()).show();
    }
}
