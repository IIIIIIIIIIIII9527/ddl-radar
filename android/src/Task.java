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
    final int lead;
    final boolean sent;
    final boolean daily;
    static final int DEFAULT_LEAD=120;

    Task(long id, String course, String title, String due, boolean done) {
        this(id,course,title,due,done,"",DEFAULT_LEAD,false);
    }

    Task(long id, String course, String title, String due, boolean done, String details, int lead, boolean sent) {
        this(id,course,title,due,done,details,lead,sent,false);
    }

    Task(long id, String course, String title, String due, boolean done, String details, int lead, boolean sent, boolean daily) {
        this.daily=daily;
        this.details=details.trim();
        if(details.length()>500) throw new IllegalArgumentException("备注或提交要求不能超过 500 字");
        this.id = id;
        this.course = daily?"":course.trim();
        this.title = title.trim();
        this.due = due.trim();
        this.lead=this.due.isEmpty()?0:lead;
        this.sent=this.lead>0 && sent;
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

    Task toggled() {
        return new Task(id,course,title,due,!done,details,lead,false,daily);
    }

    String category(){return daily?"日常":"作业";}

    long trigger(long now, java.time.ZoneId zone) {
        if(done || sent || lead<=0 || due.isEmpty()) return Long.MAX_VALUE;
        long end=LocalDateTime.parse(due,FORMAT).atZone(zone).toInstant().toEpochMilli();
        if(end<=now) return Long.MAX_VALUE;
        return Math.max(now,end-lead*60000L);
    }

    int status(LocalDateTime now) {
        if (done) return 3;
        if (due.isEmpty()) return 2;
        LocalDateTime end = LocalDateTime.parse(due, FORMAT);
        if (!end.isAfter(now)) return 0;
        return end.isAfter(now.plusHours(24)) ? 2 : 1;
    }
}
