package cn.ddlradar.app;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.Locale;

final class Task {
    static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm", Locale.ROOT)
            .withResolverStyle(ResolverStyle.STRICT);
    final String course, title, due;
    final long id;
    final boolean done;
    final String details;
    final Recurrence repeat;
    final String createdAt,updatedAt,completedAt;
    final Schedule schedule;
    final int lead;
    final boolean sent;
    final boolean daily;
    static final String[] PRIORITIES={"低","普通","重要","紧急"};
    static final int NORMAL=1;
    final int priority;
    final int estimate,studied;
    static final int DEFAULT_LEAD=120;

    Task(long id, String course, String title, String due, boolean done) {
        this(id,course,title,due,done,"",DEFAULT_LEAD,false);
    }

    Task(long id, String course, String title, String due, boolean done, String details, int lead, boolean sent) {
        this(id,course,title,due,done,details,lead,sent,false);
    }

    Task(long id, String course, String title, String due, boolean done, String details, int lead, boolean sent, boolean daily) {
        this(id,course,title,due,done,details,lead,sent,daily,NORMAL);
    }

    Task(long id,String course,String title,String due,boolean done,String details,int lead,boolean sent,boolean daily,int priority){
        this(id,course,title,due,done,details,Schedule.single(lead,sent),daily,priority);
    }

    Task(long id,String course,String title,String due,boolean done,String details,Schedule schedule,boolean daily,int priority){
        this(id,course,title,due,done,details,schedule,daily,priority,Recurrence.NONE,"","","");
    }

    Task(long id,String course,String title,String due,boolean done,String details,Schedule schedule,
         boolean daily,int priority,Recurrence repeat,String created,String updated,String completed){
        this(id,course,title,due,done,details,schedule,daily,priority,repeat,created,updated,completed,0,0);
    }
    Task(long id,String course,String title,String due,boolean done,String details,Schedule schedule,
         boolean daily,int priority,Recurrence repeat,String created,String updated,String completed,int estimate,int studied){
        if((daily && estimate!=0) || estimate<0 || estimate>60000 || studied<0 || studied>estimate)
            throw new IllegalArgumentException("预计时间需为 0 至 60000 分钟，已学习时间不能超过预计时间");
        this.estimate=estimate;
        this.studied=studied;
        if((done || due.isEmpty()) && repeat.unit!=0)throw new IllegalArgumentException("仅未完成且有期限的任务可重复");
        if(!done && !completed.isEmpty())throw new IllegalArgumentException("未完成任务不能有完成时间");
        this.repeat=repeat;
        this.createdAt=timestamp(created);
        this.updatedAt=timestamp(updated);
        this.completedAt=timestamp(completed);
        if(priority<0 || priority>=PRIORITIES.length)throw new IllegalArgumentException("优先级无效");
        this.priority=priority;
        this.daily=daily;
        this.details=details.trim();
        if(details.length()>500) throw new IllegalArgumentException("备注或提交要求不能超过 500 字");
        this.id = id;
        this.course = daily?"":course.trim();
        this.title = title.trim();
        this.due = due.trim();
        this.schedule=this.due.isEmpty()?Schedule.OFF:schedule;
        int mask=this.schedule.selected;
        this.lead=mask==0?0:Schedule.MINUTES[31-Integer.numberOfLeadingZeros(mask)];
        this.sent=mask!=0 && this.schedule.pending()==0;
        this.done = done;
        if (this.course.length() > 40 || title.length() > 100 || (this.course+this.title).matches("(?s).*\\p{Cntrl}.*"))
            throw new IllegalArgumentException("请检查课程、标题长度和换行");
        if (!this.due.isEmpty()) {
            LocalDateTime date = LocalDateTime.parse(this.due, FORMAT);
            if (this.due.length()!=16 || date.getYear()<1) throw new IllegalArgumentException("日期无效");
        }
    }

    boolean complete() {
        return !title.matches("[\\s\\p{Z}]*") && (daily || (!course.matches("[\\s\\p{Z}]*") && !due.isEmpty()));
    }

    private static String timestamp(String value){
        if(!value.isEmpty() && (value.length()!=16 || LocalDateTime.parse(value,FORMAT).getYear()<1))
            throw new IllegalArgumentException("时间记录无效");
        return value;
    }

    Task toggled(){return toggled(LocalDateTime.now());}

    Task toggled(LocalDateTime now){
        String stamp=now.format(FORMAT);
        return new Task(id,course,title,due,!done,details,schedule,daily,priority,
            Recurrence.NONE,createdAt,stamp,done?"":stamp,estimate,studied);
    }

    Task successor(LocalDateTime now){
        if(done || repeat.unit==0)return null;
        String next=repeat.next(LocalDateTime.parse(due,FORMAT),now).format(FORMAT);
        String stamp=now.format(FORMAT);
        return new Task(0,course,title,next,false,details,new Schedule(schedule.selected,0),
            daily,priority,repeat,stamp,stamp,"",estimate,0);
    }

    String category(){return daily?"日常":"作业";}

    long trigger(long now, java.time.ZoneId zone) {
        return trigger(now,zone,0,0);
    }

    long endMillis(java.time.ZoneId zone){
        return LocalDateTime.parse(due,FORMAT).atZone(zone).toInstant().toEpochMilli();
    }

    long trigger(long now,java.time.ZoneId zone,int from,int until){
        if(done || due.isEmpty())return Long.MAX_VALUE;
        return schedule.next(now,endMillis(zone),zone,from,until);
    }

    int status(LocalDateTime now) {
        if (done) return 3;
        if (due.isEmpty()) return 2;
        LocalDateTime end = LocalDateTime.parse(due, FORMAT);
        if (!end.isAfter(now)) return 0;
        return end.isAfter(now.plusHours(24)) ? 2 : 1;
    }
}
