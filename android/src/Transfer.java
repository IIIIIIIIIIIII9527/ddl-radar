package cn.ddlradar.app;

import android.util.JsonReader;
import android.util.JsonToken;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.*;

// Only explicit task fields cross the file boundary. No app preferences, IDs or credentials.
final class Transfer {
    static final int JSON=71, CSV=72, ICS=73, IMPORT=74;
    static final int LIMIT=8*1024*1024, MAX_TASKS=5000;

    static JSONArray minutes(int mask){
        JSONArray a=new JSONArray();
        for(int m:Schedule.MINUTES)if((mask & Schedule.bit(m))!=0)a.put(m);
        return a;
    }

    static String json(List<Task> tasks)throws JSONException{
        if(tasks.size()>MAX_TASKS)throw new IllegalArgumentException();
        JSONArray rows=new JSONArray();
        for(Task t:tasks){
            rows.put(new JSONObject().put("course",t.course).put("title",t.title).put("due",t.due)
                .put("daily",t.daily).put("done",t.done).put("priority",t.priority).put("details",t.details)
                .put("estimate",t.estimate).put("studied",t.studied)
                .put("repeat",t.repeat.encode()).put("created",t.createdAt)
                .put("updated",t.updatedAt).put("completed",t.completedAt)
                .put("minutes",minutes(t.schedule.selected)).put("delivered",minutes(t.schedule.delivered)));
        }
        return new JSONObject().put("format","ddl-radar").put("version",3).put("tasks",rows).toString();
    }

    private static void require(boolean ok)throws IOException{
        if(!ok)throw new IOException("无效的备份");
    }

    private static int number(JsonReader r)throws IOException{
        require(r.peek()==JsonToken.NUMBER);
        return Integer.parseInt(r.nextString());
    }

    private static int mask(JsonReader r)throws IOException{
        int value=0;
        r.beginArray();
        while(r.hasNext()){
            int bit=Schedule.bit(number(r));
            require(bit!=0 && (value & bit)==0);
            value|=bit;
        }
        r.endArray();
        return value;
    }

    private static Task readTask(JsonReader r,Set<Integer> schemas)throws IOException{
        Set<String> fields=new HashSet<>();
        String repeat="",created="",updated="",completed="";
        String course="",title="",due="",details="";
        int priority=0,selected=0,sent=0,estimate=0,studied=0;
        boolean daily=false,done=false;
        r.beginObject();
        while(r.hasNext()){
            String key=r.nextName();
            require(fields.add(key));
            switch(key){
                case "estimate":estimate=number(r);break;
                case "studied":studied=number(r);break;
                case "repeat":require(r.peek()==JsonToken.STRING);repeat=r.nextString();break;
                case "created":require(r.peek()==JsonToken.STRING);created=r.nextString();break;
                case "updated":require(r.peek()==JsonToken.STRING);updated=r.nextString();break;
                case "completed":require(r.peek()==JsonToken.STRING);completed=r.nextString();break;
                case "course":require(r.peek()==JsonToken.STRING);course=r.nextString();break;
                case "title":require(r.peek()==JsonToken.STRING);title=r.nextString();break;
                case "details":require(r.peek()==JsonToken.STRING);details=r.nextString();break;
                case "due":require(r.peek()==JsonToken.STRING);due=r.nextString();break;
                case "daily":require(r.peek()==JsonToken.BOOLEAN);daily=r.nextBoolean();break;
                case "done":require(r.peek()==JsonToken.BOOLEAN);done=r.nextBoolean();break;
                case "priority":priority=number(r);break;
                case "minutes":selected=mask(r);break;
                case "delivered":sent=mask(r);break;
                default:throw new IOException();
            }
        }
        r.endObject();
        require(fields.containsAll(Arrays.asList("course","title","details","due","daily","done","priority","minutes","delivered")));
        if(fields.size()>9)require(fields.containsAll(Arrays.asList("created","updated","completed","repeat")));
        schemas.add(fields.size()==9?1:fields.size()==13?2:3);
        require((fields.size()==9 || fields.size()==13 || fields.size()==15) && (!daily || course.isEmpty()) && (selected==0 || !due.trim().isEmpty()));
        Task t=new Task(0,course,title,due,done,details,new Schedule(selected,sent),daily,priority,
            Recurrence.decode(repeat,due),created,updated,completed,estimate,studied);
        require(t.complete());
        return t;
    }

    static List<Task> read(InputStream in)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        byte[] buf=new byte[8192];
        int n;
        while((n=in.read(buf))!=-1){
            require(bytes.size()+n<=LIMIT);
            bytes.write(buf,0,n);
        }
        List<Task> tasks=new ArrayList<>();
        int version=0;
        Set<Integer> schemas=new HashSet<>();
        Set<String> fields=new HashSet<>();
        try(JsonReader r=new JsonReader(new InputStreamReader(new ByteArrayInputStream(bytes.toByteArray()),
                StandardCharsets.UTF_8.newDecoder()))){
            r.beginObject();
            while(r.hasNext()){
                String key=r.nextName();
                require(fields.add(key));
                switch(key){
                    case "format":require("ddl-radar".equals(r.nextString()));break;
                    case "version":version=number(r);require(version>=1 && version<=3);break;
                    case "tasks":
                        r.beginArray();
                        while(r.hasNext()){
                            require(tasks.size()<MAX_TASKS);
                            tasks.add(readTask(r,schemas));
                        }
                        r.endArray();
                        break;
                    default:throw new IOException();
                }
            }
            r.endObject();
            require(schemas.isEmpty() || schemas.equals(Collections.singleton(version)));
            require(fields.size()==3 && r.peek()==JsonToken.END_DOCUMENT);
        }
        return tasks;
    }

    private static List<String> key(Task t){return Arrays.asList(t.course,t.title,t.due);}
    static List<Task> additions(List<Task> existing,List<Task> incoming){
        Set<List<String>> seen=new HashSet<>();
        for(Task t:existing)seen.add(key(t));
        List<Task> result=new ArrayList<>();
        for(Task t:incoming)if(seen.add(key(t)))result.add(t);
        return result;
    }

    static String csv(List<Task> tasks){
        StringBuilder out=new StringBuilder("\ufeff类别,课程,标题,截止时间,状态,优先级,提醒,备注,重复,创建时间,修改时间,完成时间,预计分钟,已学习分钟\r\n");
        for(Task t:tasks){
            String[] row={t.category(),t.course,t.title,t.due.replace('T',' '),t.done?"完成":"未完成",
                Task.PRIORITIES[t.priority],Schedule.describe(t.schedule.selected),t.details,t.repeat.label(),t.createdAt,t.updatedAt,t.completedAt,""+t.estimate,""+t.studied};
            for(int i=0;i<row.length;i++){
                if(i!=0)out.append(',');
                String field=row[i];
                if(field.matches("(?s)^[\\s\\p{Z}]*[=+@-].*"))field="'"+field;
                out.append('"').append(field.replace("\"","\"\"")).append('"');
            }
            out.append("\r\n");
        }
        return out.toString();
    }

    private static String escape(String s){
        return s.replace("\\","\\\\").replace(";","\\;").replace(",","\\,")
            .replace("\r\n","\n").replace('\r','\n').replace("\n","\\n");
    }
    private static void line(StringBuilder out,String text){
        int bytes=0;
        for(int i=0;i<text.length();){
            int cp=text.codePointAt(i);
            int n=cp<128?1:cp<2048?2:cp<65536?3:4;
            if(bytes+n>75){out.append("\r\n ");bytes=1;}
            out.appendCodePoint(cp);
            bytes+=n;
            i+=Character.charCount(cp);
        }
        out.append("\r\n");
    }

    static String ics(List<Task> tasks){
        StringBuilder out=new StringBuilder("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//DDL Radar//Tasks//ZH\r\n");
        DateTimeFormatter fmt=DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss",Locale.ROOT);
        String stamp=LocalDateTime.now(ZoneOffset.UTC).format(fmt)+"Z";
        for(Task t:tasks){
            if(t.due.isEmpty())continue;
            line(out,"BEGIN:VEVENT");
            line(out,"UID:"+UUID.nameUUIDFromBytes(("ddl-radar:"+t.id+":"+t.due+":"+t.title)
                .getBytes(StandardCharsets.UTF_8))+"@ddl-radar.local");
            line(out,"DTSTAMP:"+stamp);
            line(out,"DTSTART:"+LocalDateTime.parse(t.due,Task.FORMAT).format(fmt));
            line(out,"SUMMARY:"+escape((t.done?"[已完成] ":"")+(t.daily?"":t.course+" · ")+t.title));
            line(out,"DESCRIPTION:"+escape(t.details));
            line(out,"END:VEVENT");
        }
        return out.append("END:VCALENDAR\r\n").toString();
    }
}
