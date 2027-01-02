package cn.ddlradar.app;

import android.app.*;
import android.content.SharedPreferences;
import android.widget.*;
import java.time.*;
import java.util.*;

final class PlanPage {
    private final MainActivity a;
    private final LinearLayout body;
    private final SharedPreferences prefs;
    private int first,budget;
    private FocusSession active;
    private void refresh(){a.render();draw();}
    PlanPage(MainActivity activity){
        a=activity;
        prefs=a.getPreferences(0);
        first=prefs.getInt("studyStart",19*60);
        budget=prefs.getInt("studyMinutes",120);
        LinearLayout page=a.box(false);
        Dialog dlg=a.sheet(page,"学习计划");
        body=a.box(false);page.addView(body);
        draw();dlg.show();
    }
    private String time(int m){return String.format(Locale.ROOT,"%02d:%02d",m/60,m%60);}
    private void configure(){
        TimePickerDialog pick=new TimePickerDialog(a,(p,h,m)->{
            int start=h*60+m;
            EditText amount=a.input("每天分钟数",""+budget);
            amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            AlertDialog dialog=new AlertDialog.Builder(a).setTitle("每天从 "+time(start)+" 开始学习")
                .setMessage("可用分钟数，最晚到当天午夜").setView(amount)
                .setPositiveButton("应用",null).setNegativeButton("取消",null).create();
            dialog.show();
            dialog.getButton(-1).setOnClickListener(v->{
                int n;
                try{n=Integer.parseInt(amount.getText().toString());}
                catch(NumberFormatException bad){n=0;}
                if(n<1 || n>1440-start){amount.setError("请输入 1 至 "+(1440-start));return;}
                first=start;budget=n;
                prefs.edit().putInt("studyStart",first).putInt("studyMinutes",budget).apply();
                dialog.dismiss();draw();
            });
        },first/60,first%60,true);
        pick.setTitle("每天开始学习的时间");pick.show();
    }
    private void edit(Task t){a.editor(t,null,this::draw);}
    private void section(String label){
        a.gap(body,16);body.addView(a.text(label,17,a.INK,true));
    }
    private void task(Task t,String line,int color){
        LinearLayout card=a.box(false);card.setBackground(a.shape(a.PAPER,14));a.pad(card,14,11,14,11);
        card.addView(a.text(line,14,color,true));
        a.gap(card,3);card.addView(a.text(t.course+" · "+t.title,16,a.INK,true));
        card.addView(a.text(t.due.replace('T',' ')+" 截止 · "+Task.PRIORITIES[t.priority],13,a.GREY,false));
        if(t.estimate>t.studied){
            int remaining=t.estimate-t.studied;
            a.gap(card,8);
            if(active==null){
                card.addView(a.button("开始专注  ·  还需 "+remaining+" 分钟",a.AQUA,a.TEAL,
                    v->FocusPage.begin(a,t,this::refresh)));
            }else card.addView(a.text("已学习 "+t.studied+" / "+t.estimate+" 分钟",14,a.TEAL,true));
        }
        card.setOnClickListener(v->edit(t));a.gap(body,7);body.addView(card);
    }
    private final int[] pages=new int[4];
    private <T> List<T> page(List<T> items,int group){
        PageSlice<T> slice=new PageSlice<>(items,pages[group]);
        pages[group]=slice.index;
        a.pager(body,slice,index->{pages[group]=index;draw();});
        return slice.items;
    }
    private void draw(){
        body.removeAllViews();
        LocalDateTime now=LocalDateTime.now();
        StudyPlan plan=new StudyPlan(a.store.all(),now,first,budget);
        active=a.store.focus();
        a.gap(body,14);
        if(active!=null){
            Task task=a.store.find(active.taskId);
            if(task!=null)body.addView(a.button("查看专注计时 · "+task.title,a.AQUA,a.TEAL,v->new FocusPage(a,this::refresh)));
            a.gap(body,10);
        }
        LinearLayout panel=a.box(false);panel.setBackground(a.shape(a.NAVY,18));a.pad(panel,16,14,16,16);
        panel.addView(a.text("未来 7 天  ·  剩余工作量 "+plan.total+" 分钟",14,a.MINT,true));
        panel.addView(a.text("已安排 "+plan.scheduled+" 分钟",23,android.graphics.Color.WHITE,true));
        a.gap(panel,10);
        panel.addView(a.button("每天 "+time(first)+" – "+time(first+budget)+"   调整时段",a.LIGHT,a.BLUE,v->configure()));
        body.addView(panel);a.gap(body,8);
        body.addView(a.text("按作业期限从早到晚分配，同一截止时间优先安排高优先级任务。点击卡片填写预计用时和已学习分钟，保存后重新排期。",13,a.GREY,false));
        if(!plan.uncovered.isEmpty()){
            section("未排入 · "+(plan.total-plan.scheduled)+" 分钟");
            for(Map.Entry<Task,Integer> entry:page(new ArrayList<>(plan.uncovered.entrySet()),0)){
                Task t=entry.getKey();
                task(t,(t.status(now)==0?"已逾期":t.due.compareTo(now.toLocalDate().plusDays(7).toString())>=0?
                    "七天后仍需安排":"截止前时段不足")+" · "+entry.getValue()+" 分钟",a.TONE[0]);
            }
        }
        if(plan.blocks.size()>PageSlice.SIZE)section("已排入 · "+plan.blocks.size()+" 个时段");
        LocalDate last=null;
        for(StudyPlan.Block b:page(plan.blocks,1)){
            LocalDate d=b.start.toLocalDate();
            if(!d.equals(last)){
                section((d.equals(now.toLocalDate())?"今天 · ":"")+d.getMonthValue()+" 月 "+d.getDayOfMonth()+" 日  周"+"一二三四五六日".charAt(d.getDayOfWeek().getValue()-1));
                last=d;
            }
            int start=b.start.getHour()*60+b.start.getMinute();
            task(b.task,time(start)+" – "+time(start+b.minutes)+" · "+b.minutes+" 分钟",a.TEAL);
        }
        if(!plan.review.isEmpty()){
            section("已达到预计时间 · 待核对");
            for(Task t:page(plan.review,2))task(t,"请核对进度或在首页勾选完成",a.GREY);
        }
        if(!plan.unestimated.isEmpty()){
            section("待估时 · "+plan.unestimated.size()+" 项");
            for(Task t:page(plan.unestimated,3))task(t,"点击填写预计分钟",a.BLUE);
        }
        if(plan.total==0 && plan.unestimated.isEmpty() && plan.review.isEmpty()){
            section("暂无未完成作业");
            body.addView(a.button("添加课程作业",a.LIGHT,a.BLUE,v->new TaskEditor(a).show(null,null,this::draw,null,false)));
        }
    }
}
