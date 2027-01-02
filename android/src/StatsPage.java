package cn.ddlradar.app;

import android.app.Dialog;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.time.*;
import java.util.*;

final class StatsPage {
    private final MainActivity a;
    private final LinearLayout body;
    private int category=1;

    StatsPage(MainActivity activity){
        a=activity;
        LinearLayout page=a.box(false);
        Dialog dlg=a.sheet(page,"学习统计");
        body=a.box(false);page.addView(body);
        draw();
        Runnable update=new Runnable(){
            public void run(){
                if(!dlg.isShowing())return;
                draw();
                body.postDelayed(this,60000-System.currentTimeMillis()%60000);
            }
        };
        dlg.setOnDismissListener(d->body.removeCallbacks(update));
        dlg.show();
        body.postDelayed(update,60000-System.currentTimeMillis()%60000);
    }

    private String date(LocalDate day){return day.getMonthValue()+"/"+day.getDayOfMonth();}
    private void draw(){
        body.removeAllViews();
        LearningStats s=new LearningStats(a.store.all(),LocalDateTime.now(),category);
        LinearLayout tabs=a.box(true);
        String[] kinds={"全部","作业","日常"};
        for(int i=0;i<3;i++){
            int index=i;
            TextView tab=a.button(kinds[i],a.PAPER,a.BLUE,v->{category=index;draw();});
            a.markTab(tab,category==i,i==2?a.TEAL:a.BLUE);
            if(i>0)a.gap(tabs,6);
            tabs.addView(tab,a.weight());
        }
        a.gap(body,10);body.addView(tabs);a.gap(body,12);
        LinearLayout summary=a.box(false);
        summary.setBackground(a.shape(a.NAVY,19));a.pad(summary,14,14,14,14);
        summary.addView(a.text("本周进度   "+date(s.monday)+" – "+date(s.today),14,a.MINT,true));
        a.gap(summary,12);
        LinearLayout row=a.box(true);
        metric(row,"本周完成",""+s.weekDone,Color.WHITE);
        metric(row,"本周按时率",LearningStats.percent(s.onTime,s.weekDated),a.MINT);
        metric(row,"当前逾期",""+s.overdue,0xffffc1b4);
        summary.addView(row);a.gap(summary,12);
        summary.addView(a.text(s.weekDated==0?"本周还没有完成有期限的任务":"本周有期限的完成项中，"+s.onTime+" / "+s.weekDated+" 项按时完成",13,0xffd5e2fe,false));
        body.addView(summary);
        if(category!=2){
            FocusStats f=new FocusStats(a.store.getReadableDatabase(),s.today);
            LinearLayout card=chart("近 7 天专注",f.recent,s.today.minusDays(6),a.TEAL," 分钟");
            a.gap(card,12);
            card.addView(a.text("今天 "+f.recent[6]+" 分钟  ·  本周 "+f.week+" 分钟  ·  近 7 天 "+f.sessions+" 次",14,a.INK,true));
            for(Map.Entry<String,Integer> e:f.courses.entrySet()){
                a.gap(card,6);
                LinearLayout line=a.box(true);
                line.addView(a.text(e.getKey(),14,a.GREY,false),a.weight());
                line.addView(a.text(e.getValue()+" 分钟",14,a.TEAL,true));
                card.addView(line);
            }
            a.gap(card,8);
            card.addView(a.text("从「计划」开始专注。只统计本机确认记录的整分钟，按保存日汇总，不含手动填写的进度。",13,a.GREY,false));
        }
        if(s.total==0){
            a.gap(body,16);body.addView(a.text("暂无记录，添加待办后可在这里查看进度。",15,a.GREY,false));
            return;
        }
        chart("最近 7 天完成",s.recent,s.today.minusDays(6),a.TEAL," 项");
        chart("未来 7 天截止",s.upcoming,s.today,a.BLUE," 项");
        if(s.assignments>0){
            LinearLayout card=section("课程占比","共 "+s.assignments+" 项作业");
            List<String> names=new ArrayList<>(s.courses.keySet());
            names.sort((x,y)->Integer.compare(s.courses.get(y),s.courses.get(x)));
            for(String name:names){
                int n=s.courses.get(name);
                a.gap(card,10);
                LinearLayout label=a.box(true);
                label.addView(a.text(name,14,a.INK,true),a.weight());
                label.addView(a.text(n+" 项 · "+LearningStats.percent(n,s.assignments),13,a.GREY,false));
                card.addView(label);a.gap(card,5);
                LinearLayout bar=a.box(true);bar.setBackground(a.shape(a.LIGHT,4));
                View fill=new View(a);fill.setBackground(a.shape(a.BLUE,4));
                bar.setWeightSum(s.assignments);bar.addView(fill,new LinearLayout.LayoutParams(0,a.dp(6),n));
                card.addView(bar);
            }
        }
        a.gap(body,12);
        body.addView(a.text("共 "+s.total+" 项，未完成 "+s.open+" 项。按时率按完成分钟不晚于截止分钟计算。未来 7 天含今天，仅统计尚未到期的待办。",13,a.GREY,false));
        if(s.unknown>0)body.addView(a.text(s.unknown+" 项历史记录缺少完成时间，未计入完成趋势和按时率。",13,a.GREY,false));
    }
    private void metric(LinearLayout row,String title,String value,int color){
        LinearLayout column=a.box(false);
        TextView n=a.text(value,23,color,true),label=a.text(title,13,0xffd5e2fe,false);
        n.setGravity(Gravity.CENTER);label.setGravity(Gravity.CENTER);
        column.addView(n);column.addView(label);row.addView(column,a.weight());
    }
    private LinearLayout section(String title,String total){
        LinearLayout card=a.box(false),row=a.box(true);
        card.setBackground(a.shape(a.PAPER,16));a.pad(card,14,12,14,14);
        row.addView(a.text(title,16,a.INK,true),a.weight());
        row.addView(a.text(total,13,a.GREY,false));card.addView(row);
        a.gap(body,12);body.addView(card);
        return card;
    }
    private LinearLayout chart(String title,int[] counts,LocalDate first,int color,String unit){
        int max=1,total=0;
        for(int n:counts){max=Math.max(max,n);total+=n;}
        LinearLayout card=section(title,total+unit),row=a.box(true);
        row.setGravity(Gravity.BOTTOM);a.gap(card,8);
        for(int i=0;i<7;i++){
            LocalDate day=first.plusDays(i);
            LinearLayout col=a.box(false);col.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView value=a.text(""+counts[i],13,counts[i]==0?a.GREY:color,true);
            value.setGravity(Gravity.CENTER);col.addView(value);
            View bar=new View(a);
            bar.setBackground(a.shape(counts[i]==0?a.LIGHT:color,5));
            col.addView(bar,a.dp(18),a.dp(3+54*counts[i]/max));a.gap(col,4);
            boolean today=day.equals(LocalDate.now());
            TextView label=a.text(today?"今天":date(day),11,today?color:a.GREY,today);
            label.setGravity(Gravity.CENTER);col.addView(label);
            row.addView(col,a.weight());
        }
        card.addView(row);
        return card;
    }
}
