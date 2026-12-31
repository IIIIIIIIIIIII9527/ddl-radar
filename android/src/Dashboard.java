package cn.ddlradar.app;

import java.time.*;
import java.util.*;

final class Dashboard {
    final int[] totals=new int[3], counts=new int[4];
    final List<Task> visible=new ArrayList<>();
    int today, finished;

    // Store supplies deadline order. Stable sorting preserves it within each priority.
    Dashboard(List<Task> source,LocalDateTime now,String query,int category,int status,boolean important,boolean byPriority){
        String key=query.trim().toLowerCase(Locale.ROOT);
        String date=now.toLocalDate()+"T";
        for(Task t:source){
            if(important && t.priority<2)continue;
            if(!key.isEmpty() && !t.course.toLowerCase(Locale.ROOT).contains(key)
                && !t.title.toLowerCase(Locale.ROOT).contains(key)
                && !t.details.toLowerCase(Locale.ROOT).contains(key))continue;
            totals[0]++;
            totals[t.daily?2:1]++;
            if(category!=0 && t.daily!=(category==2))continue;
            if(t.due.startsWith(date)){
                today++;
                if(t.done)finished++;
            }
            int state=t.status(now);
            counts[state]++;
            if(status<0 || status==state)visible.add(t);
        }
        if(byPriority)visible.sort(Comparator.comparing((Task t)->t.done)
            .thenComparingInt(t->-t.priority));
    }

    static String countdown(Task t,LocalDateTime now){
        if(t.done || t.due.isEmpty())return "";
        long minutes=Duration.between(now.withSecond(0).withNano(0),LocalDateTime.parse(t.due,Task.FORMAT)).toMinutes();
        if(minutes==0)return "刚刚到期";
        long n=Math.abs(minutes);
        String value;
        if(n>=1440)value=n/1440+" 天"+(n%1440<60?"":" "+n%1440/60+" 小时");
        else if(n>=60)value=n/60+" 小时"+(n%60==0?"":" "+n%60+" 分");
        else value=n+" 分钟";
        return (minutes>0?"剩余 ":"逾期 ")+value;
    }
}
