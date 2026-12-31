package cn.ddlradar.app;

import android.app.Dialog;
import android.view.Gravity;
import android.widget.*;
import java.time.*;
import java.util.*;

final class CalendarPage {
    private final MainActivity a;
    private final LinearLayout body;
    private final Dialog dlg;
    private LocalDate selected=LocalDate.now();
    private boolean week;
    private Agenda agenda;

    CalendarPage(MainActivity activity){
        a=activity;
        LinearLayout page=a.box(false);
        dlg=a.sheet(page,"截止日历");
        body=a.box(false);page.addView(body);
        reload();dlg.show();
    }
    private void reload(){
        agenda=new Agenda(a.store.all());
        draw();
    }
    private void move(int step){
        selected=week?selected.plusWeeks(step):selected.plusMonths(step);
        draw();
    }
    private void draw(){
        body.removeAllViews();
        LocalDate today=LocalDate.now();
        LinearLayout nav=a.box(true);
        TextView prev=a.button("‹",a.PAPER,a.BLUE,v->move(-1));
        prev.setContentDescription(week?"上一周":"上个月");prev.setMinWidth(a.dp(44));nav.addView(prev);
        TextView month=a.text(selected.getYear()+" 年 "+selected.getMonthValue()+" 月",18,a.INK,true);
        month.setGravity(Gravity.CENTER);
        nav.addView(month,a.weight());
        TextView next=a.button("›",a.PAPER,a.BLUE,v->move(1));
        next.setContentDescription(week?"下一周":"下个月");next.setMinWidth(a.dp(44));nav.addView(next);
        a.gap(nav,6);
        nav.addView(a.button("今天",a.LIGHT,a.BLUE,v->{selected=LocalDate.now();draw();}));
        a.gap(body,10);body.addView(nav);
        LinearLayout tabs=a.box(true);
        for(int k=0;k<2;k++){
            boolean weekly=k==1;
            TextView tab=a.button(weekly?"周视图":"月视图",a.PAPER,a.BLUE,v->{week=weekly;draw();});
            a.markTab(tab,week==weekly,a.BLUE);
            if(weekly)a.gap(tabs,8);
            tabs.addView(tab,a.weight());
        }
        a.gap(body,10);body.addView(tabs);a.gap(body,10);
        LinearLayout labels=a.box(true);
        for(char c:"一二三四五六日".toCharArray()){
            TextView l=a.text(""+c,13,a.GREY,true);l.setGravity(Gravity.CENTER);
            labels.addView(l,a.weight());
        }
        body.addView(labels);
        LocalDate first=Agenda.start(selected,week);
        for(int i=0;i<(week?1:Agenda.weeks(selected));i++){
            LinearLayout row=a.box(true);a.gap(body,4);body.addView(row);
            for(int j=0;j<7;j++){
                LocalDate date=first.plusDays(i*7+j);
                int total=agenda.day(date).size(),open=agenda.pending(date);
                boolean active=date.equals(selected);
                int bg=active?a.BLUE:open>=2?(a.dark?0xff563539:0xffffe4df):open==1?a.LIGHT:a.PAPER;
                int fg=active?a.PAPER:!week && date.getMonth()!=selected.getMonth()?a.GREY:a.INK;
                LinearLayout cell=a.box(false);cell.setGravity(Gravity.CENTER);cell.setMinimumHeight(a.dp(54));
                android.graphics.drawable.GradientDrawable shape=a.shape(bg,10);
                if(date.equals(today))shape.setStroke(a.dp(2),a.TEAL);
                cell.setBackground(shape);cell.setSelected(active);
                TextView number=a.text(""+date.getDayOfMonth(),16,fg,true);
                number.setGravity(Gravity.CENTER);cell.addView(number);
                TextView count=a.text(total==0?" ":open==0?"✓":open+" 项",11,
                    active?a.PAPER:open>=2?a.TONE[0]:open==0?a.TEAL:a.BLUE,true);
                count.setGravity(Gravity.CENTER);cell.addView(count);
                cell.setContentDescription(date+"，"+total+" 项，待完成 "+open+" 项");
                cell.setFocusable(true);
                cell.setOnClickListener(v->{selected=date;draw();});
                if(j>0)a.gap(row,3);
                row.addView(cell,a.weight());
            }
        }
        a.gap(body,10);
        body.addView(a.text("数字为未完成数，✓ 表示全部完成。无期限 "+agenda.undated+" 项不显示。",12,a.GREY,false));
        LinearLayout header=a.box(true);a.gap(body,12);body.addView(header);
        List<Task> tasks=agenda.day(selected);
        header.addView(a.text(selected.getMonthValue()+" 月 "+selected.getDayOfMonth()+" 日 · "+tasks.size()+" 项",17,a.INK,true),a.weight());
        header.addView(a.button("＋ 当天添加",a.BLUE,a.PAPER,v->a.editor(null,null,this::reload,selected)));
        int open=agenda.pending(selected);
        if(open>=2)body.addView(a.text("当天有 "+open+" 项待办集中截止，建议提前安排。",14,a.TONE[0],true));
        if(tasks.isEmpty()){a.gap(body,16);body.addView(a.text("当天暂无截止任务",15,a.GREY,false));}
        for(Task t:tasks){
            LinearLayout item=a.box(false);item.setBackground(a.shape(a.PAPER,14));a.pad(item,14,10,14,10);
            a.gap(body,8);body.addView(item);
            int state=t.status(LocalDateTime.now());
            item.addView(a.text(t.due.substring(11)+"   "+(t.daily?"日常":t.course)+" · "+MainActivity.STATUS[state],13,a.TONE[state],true));
            item.addView(a.text(t.title,16,t.done?a.GREY:a.INK,true));
            item.setOnClickListener(v->a.editor(t,null,this::reload,null));
        }
    }
}
