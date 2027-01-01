package cn.ddlradar.app;

import java.time.*;
import java.util.regex.*;

// Local, conservative parser for a single unambiguous deadline.
final class Deadline {
    private static final String WEEK="(?:周|星期|礼拜)[一二三四五六日天]";
    private static final String DATE="(?<![0-9])(?:(?:(\\d{4})[年./-])?(\\d{1,2})[月./-](\\d{1,2})[日号]?"+
        "|(今天|明天|后天|大后天|今晚|明晚|后晚|今早|明早|后早)|((?:下下|本|这|下)?"+WEEK+"))";
    private static final String NUM="[零〇一二两三四五六七八九十]{1,3}|\\d{1,2}";
    private static final String TIME="(凌晨|清晨|早上|上午|中午|下午|傍晚|晚上|晚间|晚)?("+NUM+")"+
        "(?::(\\d{2})|[点时](半|一刻|三刻|(?:"+NUM+")分?)?)(?![0-9:])";
    private static final Pattern STAMP=Pattern.compile(DATE+"(?:[（(]?"+WEEK+"[）)]?)?(?:T|的|于)?"+TIME);
    private static final Pattern CLOCK=Pattern.compile(TIME);
    private static final Pattern DAY=Pattern.compile(DATE+"|[初一二三四五六七八九十]{1,3}月|[0-9]{1,2}[日号]|次日|当日|当天|翌日|本月底|月底|\\d+天后");
    private static final Pattern POSTED=Pattern.compile("(?:发布日期|发布时间|通知日期|发布于|发送时间):?(\\d{4})[年./-](\\d{1,2})[月./-](\\d{1,2})");
    static LocalDate reference(String text,LocalDate fallback){
        Matcher m=POSTED.matcher(normalize(text));
        if(m.find())try{
            return LocalDate.of(number(m.group(1)),number(m.group(2)),number(m.group(3)));
        }catch(DateTimeException ignored){}
        return fallback;
    }
    private static final Pattern CHANGE=Pattern.compile(
        "延期|延至|延后|推迟|顺延|改到|提前至|提前到|延长至|(?:更改为|调整为|改为)(?=[:：]?(?:"+DATE+"|"+TIME+"|待定|另行))");
    private static final Pattern CANCEL=Pattern.compile("(?<!未)(?<!不)取消(?!延期|推迟|顺延)|无需提交|不用交|不用提交|不再提交|无需上交");
    private static final Pattern PENDING=Pattern.compile("(?:截止时间|提交时间|期限|时间|日期)待定|(?:延期|推迟)至待定|另行通知|待通知");
    private static final Pattern FOLLOW_UP=Pattern.compile(
        "(?:现已|现|已|该作业|截止时间|提交时间|时间|日期|具体时间|本次作业|本次)?"+
        "(?:取消|延期|延至|延后|推迟|顺延|改到|改为|调整为|更改为|待定|另行通知|不用交|无需提交)");
    // Keep corrections with the preceding deadline, but isolate independent assignments.
    static String scope(String raw,String quote,String title){
        int pos=raw.indexOf(quote);
        if(quote.isEmpty() || pos<0 || pos!=raw.lastIndexOf(quote))return raw;
        int left=pos,right=pos+quote.length();
        String stops="。；;！";
        while(left>0 && stops.indexOf(raw.charAt(left-1))<0)left--;
        Matcher boundary=Pattern.compile("[。；;！]+[，,\\s]*|[，,](?=另交|另需|另外|还需)").matcher(raw);
        boundary.region(right,raw.length());
        right=raw.length();
        while(boundary.find()){
            String tail=raw.substring(boundary.end());
            String subject=tail.split("[。；;！]",2)[0].trim();
            boolean sameTask=!subject.isEmpty() && (subject.equals(title) ||
                (subject.length()>=2 && title.endsWith(subject)) ||
                (!title.isEmpty() && subject.startsWith(title)));
            if(!sameTask && !FOLLOW_UP.matcher(tail).lookingAt()){
                right=boundary.start();
                break;
            }
        }
        return raw.substring(left,right);
    }

    static String originalDue(String raw){
        String text=normalize(raw);
        Matcher change=CHANGE.matcher(text);
        if(!change.find())return "";
        return infer(text.substring(0,change.start()),reference(raw,LocalDate.now()));
    }

    static boolean cancelled(String text){return CANCEL.matcher(text).find();}
    static boolean revised(String text){return CHANGE.matcher(normalize(text)).find();}
    static boolean uncertain(String text){return PENDING.matcher(text).find() || cancelled(text);}
    private static final Pattern OTHER=Pattern.compile("开会|上课|发布于|发布日期|发布时间|通知日期|发送时间|讲座|答疑|开考|集合|签到|开课|开始上课|取消|无需提交|不用交");
    private static final Pattern SUBMIT=Pattern.compile("截止|截至|最迟|前交|提交|上交|交作业|上传|收齐|ddl",Pattern.CASE_INSENSITIVE);

    static int number(String raw) {
        String s=raw.replace("分","").replace('两','二').replace('〇','零');
        if(Character.isDigit(s.charAt(0)))return Integer.parseInt(s);
        int ten=s.indexOf('十');
        if(ten>=0){
            if(ten>1 || s.length()>ten+2 || s.lastIndexOf('十')!=ten)throw new IllegalArgumentException();
            return (ten==0?1:number(s.substring(0,ten)))*10+(ten==s.length()-1?0:number(s.substring(ten+1)));
        }
        if(s.length()==2 && s.startsWith("零"))s=s.substring(1);
        if(s.length()!=1)throw new IllegalArgumentException();
        return "零一二三四五六七八九".indexOf(s);
    }

    private static LocalDate date(Matcher m,LocalDate today){
        if(m.group(2)!=null){
            int year=m.group(1)==null?today.getYear():Integer.parseInt(m.group(1));
            int month=number(m.group(2));
            if(m.group(1)==null && today.getMonthValue()==12 && month==1)year++;
            if(year==0)throw new IllegalArgumentException();
            return LocalDate.of(year,month,number(m.group(3)));
        }
        if(m.group(4)!=null){
            String day=m.group(4);
            return today.plusDays(day.startsWith("大")?3:day.startsWith("后")?2:day.startsWith("明")?1:0);
        }
        String day=m.group(5).replace('天','日');
        int offset=day.startsWith("下下")?14:day.startsWith("下")?7:0;
        int diff="一二三四五六日".indexOf(day.charAt(day.length()-1))+1-today.getDayOfWeek().getValue();
        if(offset==0 && diff<0 && !day.startsWith("本") && !day.startsWith("这"))offset=7;
        return today.plusDays(offset+diff);
    }

    private static LocalTime time(Matcher m){
        String part=m.group(6);
        if(part==null && m.group(4)!=null && m.group(4).endsWith("晚"))part="晚上";
        int h=number(m.group(7));
        String min=m.group(9);
        int minute=m.group(8)!=null?number(m.group(8)):min==null?0:
            min.equals("半")?30:min.equals("一刻")?15:min.equals("三刻")?45:number(min);
        if(part!=null){
            if(part.matches("下午|晚上|傍晚|晚间|晚")){
                if(h==12 || h==0)throw new IllegalArgumentException();
                if(h<12)h+=12;
            }else if(part.equals("中午")){
                if(h==1 || h==2)h+=12;
                if(h<11 || h>14)throw new IllegalArgumentException();
            }else if(part.equals("凌晨") && h==12)h=0;
            else if(h>12)throw new IllegalArgumentException();
        }
        return LocalTime.of(h,minute);
    }

    static String normalize(String raw){
        return raw.replace('：',':')
            .replaceAll("(\\d{1,2}[./月-]\\d{1,2})[\\p{Z}\\t]+(?=\\d{1,2}[:点时])","$1T")
            .replaceAll("[\\p{Z}\\t]","");
    }
    static boolean hasDateAndClock(String raw){
        String s=normalize(raw);
        return DAY.matcher(s).find() && CLOCK.matcher(s).find();
    }

    static String infer(String raw,LocalDate today){
        if(raw.length()>6000 || uncertain(normalize(raw)))return "";
        today=reference(raw,today);
        String s=normalize(raw);
        Matcher changed=CHANGE.matcher(s);
        int start=0;
        while(changed.find())start=changed.end();
        s=s.substring(start);
        Matcher stamps=STAMP.matcher(s);
        String result="";
        while(stamps.find()){
            int left=stamps.start(),right=stamps.end();
            while(left>0 && "，,。；;！\n".indexOf(s.charAt(left-1))<0)left--;
            while(right<s.length() && "，,。；;！\n".indexOf(s.charAt(right))<0)right++;
            String clause=s.substring(left,right);
            if(OTHER.matcher(clause).find() && !SUBMIT.matcher(clause).find())continue;
            if(clause.contains("取消")||clause.contains("不用交")||clause.contains("无需提交"))continue;
            if(CLOCK.matcher(s.substring(stamps.end(),right)).find())return "";
            try {
                String candidate=date(stamps,today).atTime(time(stamps)).format(Task.FORMAT);
                if(!result.isEmpty() && !result.equals(candidate))return "";
                result=candidate;
            } catch(DateTimeException | IllegalArgumentException bad){return "";}
        }
        return result;
    }
}
