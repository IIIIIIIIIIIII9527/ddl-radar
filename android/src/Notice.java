package cn.ddlradar.app;

import java.time.LocalDate;
import java.util.*;
import java.util.regex.*;

final class Notice {
    private static final Pattern NOISE=Pattern.compile(
        "(?i)^(?:微信|QQ|群聊|群公告|群通知|聊天记录|返回|按住说话|发送|已读|未读|点击查看原文|以下为新消息|"+
        "收到[！!。~]*|好的[！!。]*|OK|@所有人|@全体成员|\\d+%|[45]G|[·.…]+)$");
    private static final Pattern COURSE=Pattern.compile(
        "(?:【|\\[|《|课程[：:])([^【】\\[\\]《》\\n，。,：:]{2,24})(?:】|\\]|》|\\n|$)");
    private static final Pattern ACTION=Pattern.compile(
        "(?:提交|上交|完成|上传|交|作业[：:])(?!到|至)(?:一份|本次|以下)?([^。；;，,！!？?\\n]{2,65})");
    private static final Pattern SUBJECT=Pattern.compile(
        "(软件工程|数据结构|高等数学|高数|线性代数|大学物理|大学英语|计算机网络|操作系统|概率论|离散数学|人工智能|数据库原理|编译原理|机器学习|计算机组成原理|数字电路|算法设计|程序设计)");

    static String clean(String raw){
        StringBuilder result=new StringBuilder();
        String last="";
        for(String row:raw.split("\\r?\\n")){
            String line=row.replace('\u3000',' ').trim().replaceAll("[ \\p{Cntrl}]+"," ")
                .replaceAll("(?<=[\\u4e00-\\u9fff]) (?=[\\u4e00-\\u9fff])","")
                .replaceAll("(?<=\\d)[ ]*[：:][ ]*(?=\\d)",":");
            if(line.isEmpty() || NOISE.matcher(line).matches() || line.equals(last))continue;
            if(result.length()>0)result.append('\n');
            result.append(line);
            last=line;
        }
        return result.toString();
    }

    static String fromImage(String raw){
        StringBuilder out=new StringBuilder();
        for(String line:clean(raw).split("\n")){
            if(line.matches("^(任课教师|群主|管理员|群管理员|班主任|老师|@所有人)$"))continue;
            if(line.matches("^.{2,26}群[（(]\\d+[）)]$") && COURSE.matcher(raw).find())continue;
            if(line.matches("^(昨天|今天)?\\s*\\d{1,2}:\\d{2}(?:\\s+[45]G.*)?$") &&
               !out.toString().matches("(?s).*(截止|截至|时间|晚|午|天|号|日|周[一二三四五六日天])[:：]?$"))continue;
            if(out.length()>0)out.append('\n');
            out.append(line);
        }
        return out.toString().replaceAll("(?<=[年月日号午晚天周点时:])\\n(?=[0-9一二三四五六七八九十上下晚早])","")
            .replaceAll("(?<=\\d)\\n(?=[:年月日点时])","");
    }

    static Task suggest(String raw){
        if(raw.length()>6000)return new Task(0,"","","",false);
        String s=clean(raw);
        String due=Deadline.infer(s,LocalDate.now());
        String course="",title="",details="";
        Matcher label=COURSE.matcher(s);
        if(label.find() && !label.group(1).matches(".*(通知|公告|作业|提醒|重要|全体).*"))
            course=label.group(1).trim();
        Matcher subject=SUBJECT.matcher(s);
        if(course.isEmpty() && subject.find())course=subject.group();
        Matcher action=ACTION.matcher(s);
        if(action.find()){
            String part=action.group(1).split("(?:到|至|截止|截至|请于|最迟|上传到|，|[（(])",2)[0].trim();
            if(part.matches("^(?:方式|格式|平台|要求|时间|期限|日期|地点|地址|截止|至|到).*"))part="";
            if(!part.matches(".*(?:取消|无需|别交|\\d+:\\d+).*") && part.length()>=2 && !action.find())title=part;
        }
        if(title.isEmpty()){
            Matcher noun=Pattern.compile("([第实验章节一二三四五六七八九十0-9]{0,8}(?:实验报告|项目报告|读书报告|实验作业|习题[一二三四五六七八九十0-9]*|课程论文|设计报告|源代码|论文初稿))").matcher(s);
            if(noun.find()){
                String candidate=noun.group(1);
                if(!noun.find())title=candidate;
            }
        }
        if(Deadline.cancelled(s)){title="";due="";}
        if(!title.isEmpty()){
            for(String part:s.split("[，,。；;\\n]")){
                if(part.matches("(?i).*(pdf|zip|word|命名|学习通|雨课堂|格式|平台|邮箱|上传到|提交至).*") &&
                   details.length()+part.length()<500)details+=(details.isEmpty()?"":"，")+part;
            }
        }
        return new Task(0,course,title,due,false,details,Task.DEFAULT_LEAD,false);
    }

    static boolean conflict(String raw,List<DeepSeek.Draft> drafts){
        if(drafts.isEmpty())return false;
        List<DeepSeek.Draft> local=split(raw);
        if(local.isEmpty() && drafts.size()==1)
            return !suggest(raw).due.equals(drafts.get(0).task.due);
        for(DeepSeek.Draft a:local)for(DeepSeek.Draft b:drafts)
            if(a.task.title.equals(b.task.title) && !a.task.due.equals(b.task.due))return true;
        return false;
    }

    static String warning(String raw,Task suggestion){
        if(Deadline.cancelled(raw))return "可能已取消，请核对原文，未自动填入作业和期限";
        if(Deadline.revised(raw) || Deadline.uncertain(raw))
            return suggestion.due.isEmpty()?"期限有变或待定，请核对后手动选择":"检测到改期，请核对新期限";
        return "";
    }

    // Split only when each dated section also carries its own actionable title.
    static List<DeepSeek.Draft> split(String raw){
        List<DeepSeek.Draft> list=new ArrayList<>();
        if(raw.length()>6000 || Deadline.uncertain(raw) || Deadline.revised(raw) || raw.contains("更正"))return list;
        String[] parts=raw.split("[。；;\\n]");
        if(parts.length>100)return list;
        List<String> sections=new ArrayList<>();
        StringBuilder current=new StringBuilder();
        boolean dated=false;
        for(String part:parts){
            boolean stamp=Deadline.hasDateAndClock(part);
            if(stamp && dated){
                sections.add(current.toString());current.setLength(0);
            }
            if(current.length()>0)current.append('\n');
            current.append(part);
            dated|=stamp;
        }
        sections.add(current.toString());
        if(sections.size()<2 || sections.size()>8)return list;
        String course="";
        LocalDate base=Deadline.reference(raw,LocalDate.now());
        for(String section:sections){
            Task t=suggest(section);
            if(!t.course.isEmpty())course=t.course;
            String due=Deadline.infer(section,base);
            if(t.title.isEmpty() || due.isEmpty())return Collections.emptyList();
            Task draft=new Task(0,course,t.title,due,false,t.details,Task.DEFAULT_LEAD,false);
            list.add(new DeepSeek.Draft(draft,section.length()<=160?section:""));
        }
        return list;
    }
}
