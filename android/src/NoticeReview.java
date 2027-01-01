package cn.ddlradar.app;

import java.time.*;
import java.util.*;
import java.util.regex.Pattern;

final class NoticeReview {
    static final int MAX_IMAGES=8;
    static final String DIVIDER="\n——截图分隔——\n";
    enum Kind { ADD, DATE, UNKNOWN, CANCEL, DETAILS }
    static final class Entry {
        final Task task;
        final Kind kind;
        final String evidence;
        final List<Integer> sources=new ArrayList<>();
        final List<Task> matches=new ArrayList<>();
        boolean duplicate,conflict;
        Entry(Task t,String text,int source,List<Task> existing){
            task=t;evidence=text;sources.add(source);
            kind=classify(text,t);
            Map<Task,Integer> ranks=new HashMap<>();
            String incoming=normalize(t.course),candidate=normalize(t.title),normalized=normalize(text);
            String original=Deadline.originalDue(text);
            for(Task old:existing){
                if(same(old,t))duplicate=true;
                if(old.daily || old.done)continue;
                int rank=score(old,incoming,candidate,normalized,text);
                if(!original.isEmpty() && original.equals(old.due) && !incoming.isEmpty() &&
                    incoming.equals(normalize(old.course)))rank+=80;
                if(rank>0){matches.add(old);ranks.put(old,rank);}
            }
            matches.sort((x,y)->Integer.compare(ranks.get(y),ranks.get(x)));
            if(matches.size()>5)matches.subList(5,matches.size()).clear();
        }
        boolean selectable(){return !sources.contains(0) && task.complete() && kind==Kind.ADD && !conflict && !duplicate && matches.isEmpty();}
    }

    static boolean same(Task x,Task y){
        return x.course.equals(y.course) && x.title.equals(y.title) && x.due.equals(y.due);
    }
    static Kind classify(String raw,Task suggestion){
        if(Deadline.cancelled(raw))return Kind.CANCEL;
        if(Deadline.revised(raw) || Deadline.uncertain(raw))
            return suggestion.due.isEmpty()?Kind.UNKNOWN:Kind.DATE;
        if(raw.matches("(?s).*(格式|平台|命名|要求|方式|提交至|文件).{0,15}(改为|改成|更改|变更|调整|修改).*"))
            return Kind.DETAILS;
        return Kind.ADD;
    }
    private static final Pattern SPACE=Pattern.compile("[\\s\\p{P}\\p{Z}]");
    private static final Pattern VERB=Pattern.compile("^(请)?(提交|上交|完成|上传)");
    private static String normalize(String s){
        return VERB.matcher(SPACE.matcher(s.toLowerCase(Locale.ROOT)).replaceAll("")).replaceFirst("");
    }
    static int score(Task old,Task draft,String raw){
        return score(old,normalize(draft.course),normalize(draft.title),normalize(raw),raw);
    }
    private static int score(Task old,String incoming,String candidate,String text,String raw){
        String course=normalize(old.course);
        boolean subject=!incoming.isEmpty() && course.equals(incoming);
        if(!incoming.isEmpty() && !subject)return 0;
        String title=normalize(old.title);
        if(title.length()<2)return !title.isEmpty() && subject && title.equals(candidate)?60:0;
        if(title.equals(candidate) || text.contains(title))return (subject?100:70)+(old.due.length()>=10 && raw.contains(old.due.substring(0,10))?10:0);
        if(!subject)return 0;
        if(candidate.length()>=3 && title.contains(candidate))return 50;
        int hits=0;
        for(int i=1;i<title.length();i++)if(text.contains(title.substring(i-1,i+1)))hits++;
        if(hits>=2 && hits*2>=title.length()-1)return 40;
        return 0;
    }

    static List<Entry> parse(String input,List<Task> existing){
        if(input.length()>6000)throw new IllegalArgumentException("通知超过 6000 字，请分批提取");
        String[] pages=input.split(Pattern.quote(DIVIDER),-1);
        if(pages.length>MAX_IMAGES)throw new IllegalArgumentException("每批最多 8 张截图");
        List<Entry> entries=new ArrayList<>();
        for(int i=0;i<pages.length;i++){
            String raw=Notice.clean(pages[i]);
            if(raw.isEmpty())continue;
            List<DeepSeek.Draft> parts=Notice.split(raw);
            if(parts.isEmpty())add(entries,Notice.suggest(raw),raw,i+1,existing);
            else for(DeepSeek.Draft part:parts)
                add(entries,part.task,part.evidence.isEmpty()?raw:part.evidence,i+1,existing);
        }
        return entries;
    }
    static int sourceOf(String[] pages,String evidence){
        if(evidence.isEmpty())return 0;
        int found=0;
        for(int i=0;i<pages.length;i++)if(pages[i].contains(evidence)){
            if(found!=0)return 0;
            found=i+1;
        }
        return found;
    }

    static List<Entry> fromAI(String raw,List<DeepSeek.Draft> drafts,List<Task> existing){
        List<Entry> result=new ArrayList<>();
        String[] pages=raw.split(Pattern.quote(DIVIDER),-1);
        for(DeepSeek.Draft draft:drafts){
            String evidence=draft.evidence;
            int source=sourceOf(pages,evidence);
            String scope=source==0?raw:Deadline.scope(pages[source-1],evidence,draft.task.title);
            add(result,draft.task,scope,source,existing);
        }
        return result;
    }

    private static void add(List<Entry> entries,Task t,String text,int source,List<Task> existing){
        Entry entry=new Entry(t,text,source,existing);
        for(Entry other:entries){
            if(other.kind==entry.kind && same(t,other.task) && t.details.equals(other.task.details) &&
                (other.evidence.equals(text) || (entry.kind==Kind.ADD && t.complete()))){
                if(!other.sources.contains(source))other.sources.add(source);
                return;
            }
            if((!t.title.isEmpty() && t.title.equals(other.task.title) && t.course.equals(other.task.course))
                || (entry.kind!=Kind.ADD && score(other.task,t,text)>0)
                || (other.kind!=Kind.ADD && score(t,other.task,other.evidence)>0)){
                entry.conflict=true;other.conflict=true;
            }
        }
        entries.add(entry);
    }

    static Task addition(Entry entry,LocalDateTime now){
        if(!entry.selectable())throw new IllegalArgumentException("请单独核对该项");
        Task t=entry.task;
        String stamp=now.format(Task.FORMAT);
        return new Task(0,t.course,t.title,t.due,false,t.details,t.schedule,false,t.priority,
            Recurrence.NONE,stamp,stamp,"");
    }

    static boolean contradictory(Task old,Entry e){
        if(e.kind!=Kind.DATE)return false;
        String original=Deadline.originalDue(e.evidence);
        if(!original.isEmpty() && !old.due.equals(original))return true;
        int direction=e.task.due.compareTo(old.due);
        if(e.evidence.matches("(?s).*(延期|延长|延至|延后|推迟|顺延).*"))return direction<=0;
        return e.evidence.contains("提前") && direction>=0;
    }

    static Task proposal(Task old,Entry e){
        if(old.done || old.daily || e.kind==Kind.CANCEL)throw new IllegalArgumentException("无法修改");
        String end=e.kind==Kind.DETAILS?old.due:contradictory(old,e)?"":e.task.due;
        String details=old.details;
        if(e.kind==Kind.DETAILS){
            String change=e.task.details.isEmpty()?e.evidence:e.task.details;
            if(!details.contains(change)){
                String combined=details.isEmpty()?change:details+"\n变更："+change;
                if(combined.length()<=500)details=combined;
            }
        }
        return new Task(old.id,old.course,old.title,end,false,details,old.schedule,false,old.priority);
    }
}
