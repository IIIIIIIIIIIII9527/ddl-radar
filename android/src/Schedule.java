package cn.ddlradar.app;

import java.time.*;
import java.util.*;

// Stage indices are persisted. Append new durations, never reorder existing ones.
final class Schedule {
    static final int[] MINUTES={15,30,60,120,360,1440,4320};
    static final Schedule OFF=new Schedule(0,0);
    final int selected, delivered;

    Schedule(int selected,int delivered){
        if(selected<0 || selected>=(1<<MINUTES.length) || (delivered & ~selected)!=0)
            throw new IllegalArgumentException("提醒阶段无效");
        this.selected=selected;
        this.delivered=delivered;
    }

    static int bit(int minutes){
        if(minutes==0)return 0;
        for(int i=0;i<MINUTES.length;i++)if(minutes==MINUTES[i])return 1<<i;
        throw new IllegalArgumentException("不支持的提醒时间");
    }

    static Schedule single(int minutes,boolean sent){
        int mask=bit(minutes);
        return new Schedule(mask,sent?mask:0);
    }

    Schedule edit(int mask,boolean sameDue){
        return new Schedule(mask,sameDue?delivered & mask:0);
    }

    int pending(){return selected & ~delivered;}

    static String label(int m){
        if(m>=1440)return m/1440+" 天";
        return m>=60?m/60+" 小时":m+" 分钟";
    }

    static String describe(int mask){
        List<String> parts=new ArrayList<>();
        for(int i=MINUTES.length-1;i>=0;i--)if((mask & (1<<i))!=0)parts.add(label(MINUTES[i]));
        return parts.isEmpty()?"不提醒":"提前 "+String.join("、",parts);
    }

    int reached(long now,long end){
        int mask=0;
        if(now<end)for(int i=0;i<MINUTES.length;i++)
            if(now>=end-MINUTES[i]*60000L)mask|=1<<i;
        return mask & pending();
    }

    long next(long now,long end,ZoneId zone,int from,int until){
        if(end<=now || pending()==0)return Long.MAX_VALUE;
        int index=31-Integer.numberOfLeadingZeros(pending());
        long next=Math.max(now,end-MINUTES[index]*60000L);
        if(from!=until){
            ZonedDateTime at=Instant.ofEpochMilli(next).atZone(zone);
            int minute=at.getHour()*60+at.getMinute();
            boolean quiet=from<until?minute>=from && minute<until:minute>=from || minute<until;
            if(quiet){
                LocalDate date=at.toLocalDate().plusDays(minute>=until?1:0);
                next=date.atTime(until/60,until%60).atZone(zone).toInstant().toEpochMilli();
            }
        }
        return next<end?next:Long.MAX_VALUE;
    }
}
