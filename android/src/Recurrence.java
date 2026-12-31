package cn.ddlradar.app;

import java.time.*;
import java.time.temporal.ChronoUnit;

// The anchor is the original day of month, even when a short month clips it.
final class Recurrence {
    static final int DAY=1,WEEK=2,MONTH=3;
    static final Recurrence NONE=new Recurrence(0,0,0);
    final int unit,interval,anchor;

    private Recurrence(int unit,int interval,int anchor){
        this.unit=unit;
        this.interval=interval;
        this.anchor=anchor;
    }
    static Recurrence of(int unit,int interval,String due){
        if(unit==0)return NONE;
        if(due.isEmpty())throw new IllegalArgumentException("请先设置截止时间");
        if(unit<DAY || unit>MONTH || interval<1 || interval>365)
            throw new IllegalArgumentException("间隔需为 1 至 365 的整数");
        int day=LocalDateTime.parse(due,Task.FORMAT).getDayOfMonth();
        return new Recurrence(unit,interval,unit==MONTH?day:0);
    }
    String encode(){return unit==0?"":unit+":"+interval+":"+anchor;}
    static Recurrence decode(String value,String due){
        if(value.isEmpty())return NONE;
        String[] parts=value.split(":",-1);
        if(parts.length!=3)throw new IllegalArgumentException("重复规则无效");
        Recurrence rule=of(Integer.parseInt(parts[0]),Integer.parseInt(parts[1]),due);
        int anchor=Integer.parseInt(parts[2]);
        if(rule.unit==MONTH && anchor>=1 && anchor<=31 &&
                Math.min(anchor,YearMonth.from(LocalDateTime.parse(due,Task.FORMAT)).lengthOfMonth())==rule.anchor)
            rule=new Recurrence(rule.unit,rule.interval,anchor);
        if(!value.equals(rule.encode()))throw new IllegalArgumentException("重复规则无效");
        return rule;
    }
    String label(){
        if(unit==0)return "不重复";
        String suffix=new String[]{"","天","周","月"}[unit];
        return interval==1?"每"+suffix:"每 "+interval+" "+(unit==MONTH?"个":"")+suffix;
    }
    Recurrence forDate(String prior,String due){
        if(due.isEmpty())return NONE;
        if(unit==MONTH && !prior.startsWith(due.substring(0,10)))return of(unit,interval,due);
        return this;
    }

    LocalDateTime next(LocalDateTime due,LocalDateTime now){
        if(unit==0)throw new IllegalStateException("未设置重复");
        LocalDateTime candidate;
        if(unit==MONTH){
            YearMonth origin=YearMonth.from(due);
            long months=ChronoUnit.MONTHS.between(origin,YearMonth.from(now));
            long n=Math.max(1,months/interval);
            do{
                YearMonth target=origin.plusMonths(n++*interval);
                candidate=target.atDay(Math.min(anchor,target.lengthOfMonth())).atTime(due.toLocalTime());
            }while(!candidate.isAfter(now));
        }else{
            int days=unit==WEEK?7*interval:interval;
            long elapsed=ChronoUnit.DAYS.between(due,now);
            candidate=due.plusDays(Math.max(1,elapsed/days+1)*days);
        }
        if(candidate.getYear()>9999)throw new IllegalArgumentException("下一期超出日期范围，请关闭重复");
        return candidate;
    }
}
