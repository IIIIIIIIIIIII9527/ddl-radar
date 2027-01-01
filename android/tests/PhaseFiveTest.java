package cn.ddlradar.app;

import android.database.sqlite.SQLiteDatabase;
import java.time.*;
import java.util.*;
import org.json.*;
import static cn.ddlradar.app.RadarTest.*;

final class PhaseFiveTest {
    static final LocalDateTime NOW=LocalDateTime.of(2026,12,31,18,0);
    static final Task OLD=task(7,"实验报告","2027-01-02T18:00",180,30,3);

    private static Task task(long id,String title,String due,int estimate,int studied,int priority){
        return new Task(id,"软件工程",title,due,false,"PDF",Schedule.single(120,true),false,priority,
            Recurrence.NONE,"","","",estimate,studied);
    }
    static NoticeReview.Entry parse(String s){
        return NoticeReview.parse(s,Arrays.asList(OLD,new Task(8,"软件工程","实验报告",OLD.due,true),
            new Task(9,"数学","实验报告",OLD.due,false))).get(0);
    }
    static void changes(){
        String original="【软件工程】\n实验报告延期至\n2027年1月4日20:00。\n提交方式不变。";
        NoticeReview.Entry revised=parse(original);
        check(revised.matches.size()==1 && revised.matches.get(0).id==7);
        check(revised.task.title.equals("实验报告"));
        check(revised.kind==NoticeReview.Kind.DATE && !revised.selectable());
        check(revised.task.due.equals("2027-01-04T20:00"));
        check(!NoticeReview.contradictory(OLD,revised));
        Task proposal=NoticeReview.proposal(OLD,revised);
        check(proposal.title.equals(OLD.title) && proposal.due.equals(revised.task.due));
        check(proposal.details.equals("PDF") && proposal.id==OLD.id);
        NoticeReview.Entry earlier=parse("【软件工程】实验报告延期至2027年1月1日20:00");
        check(NoticeReview.contradictory(OLD,earlier));
        check(NoticeReview.proposal(OLD,earlier).due.isEmpty());
        NoticeReview.Entry advance=parse("【软件工程】实验报告提前至2027年1月1日20:00");
        check(advance.kind==NoticeReview.Kind.DATE && !NoticeReview.contradictory(OLD,advance));
        NoticeReview.Entry byTime=parse("软件工程原定2027年1月2日18:00截止，延期至2027年1月5日20:00");
        check(byTime.matches.size()==1 && byTime.matches.get(0).id==OLD.id);
        check(!NoticeReview.contradictory(OLD,byTime));
        NoticeReview.Entry wrongDate=parse("软件工程实验报告原定2027年1月1日18:00，延期至2027年1月5日20:00");
        check(NoticeReview.contradictory(OLD,wrongDate));
        check(NoticeReview.proposal(OLD,wrongDate).due.isEmpty());
        NoticeReview.Entry pending=parse("软件工程实验报告延期两天，时间待定");
        check(pending.kind==NoticeReview.Kind.UNKNOWN && pending.matches.size()==1);
        check(NoticeReview.proposal(OLD,pending).due.isEmpty());
        NoticeReview.Entry cancel=parse("【软件工程】本周实验报告取消");
        check(cancel.kind==NoticeReview.Kind.CANCEL && cancel.matches.size()==1 && !cancel.selectable());
        try{NoticeReview.proposal(OLD,cancel);throw new AssertionError();}catch(IllegalArgumentException expected){passed++;}
        check(parse("【软件工程】本周实验报告不取消").kind!=NoticeReview.Kind.CANCEL);
        check(parse("【其他课程】本周实验报告取消").matches.isEmpty());
        check(parse("【软件工程】本周上课取消").matches.isEmpty());
        check(parse("实验报告延期至2027年1月4日20:00").matches.size()==2);
        NoticeReview.Entry format=parse("【软件工程】实验报告提交格式改为ZIP");
        check(format.kind==NoticeReview.Kind.DETAILS);
        Task modified=NoticeReview.proposal(OLD,format);
        check(modified.due.equals(OLD.due) && modified.details.contains("ZIP") && modified.details.contains("PDF"));
        check(parse("发布日期：2026-12-31\n软件工程实验报告延期至明晚八点").task.due.equals("2027-01-01T20:00"));
    }
    static void batch()throws Exception{
        String sep=NoticeReview.DIVIDER;
        String first="【软件工程】2027年1月2日18:00前提交实验报告。";
        String second="发布日期：2026-12-31\n【数据结构】明晚八点前提交项目报告，上传到学习通。\n后天20:30前另交源码。";
        List<NoticeReview.Entry> list=NoticeReview.parse(first+sep+second+sep+first,Collections.singletonList(OLD));
        check(list.size()==3);
        String quotes="发布日期：2026-12-30，明晚九点交论文。"+sep+second;
        JSONObject answer=new JSONObject().put("t",new JSONArray().put(new JSONArray()
            .put("数据结构").put("项目报告").put("明晚八点").put("")));
        List<DeepSeek.Draft> model=DeepSeek.parseMany(response(answer,"stop"),quotes);
        check(model.get(0).task.due.equals("2027-01-01T20:00"));
        check(NoticeReview.fromAI(quotes,model,Collections.emptyList()).get(0).sources.get(0)==2);
        check(DeepSeek.parseMany(response(answer,"stop"),second+sep+second).get(0).task.due.isEmpty());
        check(!NoticeReview.fromAI(second+sep+second,model,Collections.emptyList()).get(0).selectable());
        check(list.get(0).duplicate && !list.get(0).selectable());
        check(list.get(0).sources.equals(Arrays.asList(1,3)));
        check(list.get(1).selectable() && list.get(2).selectable());
        check(list.get(1).task.due.equals("2027-01-01T20:00"));
        check(list.get(2).task.course.equals("数据结构") && list.get(2).task.due.equals("2027-01-02T20:30"));
        check(NoticeReview.addition(list.get(1),NOW).createdAt.equals("2026-12-31T18:00"));
        try{NoticeReview.addition(list.get(0),NOW);throw new AssertionError();}catch(IllegalArgumentException expected){passed++;}
        List<NoticeReview.Entry> inconsistent=NoticeReview.parse(first+sep+"【软件工程】实验报告取消",Collections.emptyList());
        check(inconsistent.get(0).conflict && inconsistent.get(1).conflict);
        check(!inconsistent.get(0).selectable() && !inconsistent.get(1).selectable());
        check(!parse("明天交报告").selectable());
        check(NoticeReview.parse(sep+second,Collections.emptyList()).get(0).sources.get(0)==2);
        try{NoticeReview.parse(String.join(sep,Collections.nCopies(9,first)),Collections.emptyList());throw new AssertionError();}
        catch(IllegalArgumentException expected){passed++;}
        try{NoticeReview.parse(new String(new char[6001]),Collections.emptyList());throw new AssertionError();}
        catch(IllegalArgumentException expected){passed++;}
        check(NoticeReview.parse(String.join(sep,Collections.nCopies(8,first)),Collections.emptyList()).get(0).sources.size()==8);
    }
    static void plan()throws Exception{
        Task first=task(1,"论文","2026-12-31T20:00",100,0,1);
        Task urgent=task(2,"源码","2026-12-31T20:00",35,0,3);
        Task overdue=task(3,"测验","2026-12-31T17:59",60,20,0);
        Task review=task(4,"复习",OLD.due,10,10,2);
        Task none=task(5,"待估",OLD.due,0,0,1);
        Task daily=new Task(6,"","取书","",false,"",0,false,true);
        StudyPlan p=new StudyPlan(Arrays.asList(first,urgent,overdue,OLD,review,none,daily,OLD.toggled()),NOW,1140,120);
        check(p.total==325 && p.scheduled==210);
        check(p.blocks.get(0).task==urgent && p.blocks.get(0).minutes==35);
        check(p.blocks.get(1).task==first && p.blocks.get(1).minutes==25);
        check(p.uncovered.get(first)==75 && p.uncovered.get(overdue)==40);
        check(p.unestimated.size()==1 && p.review.size()==1);
        LocalDateTime cursor=NOW;
        int total=0;
        for(StudyPlan.Block b:p.blocks){
            check(!b.start.isBefore(cursor));
            cursor=b.start.plusMinutes(b.minutes);
            check(!cursor.isAfter(LocalDateTime.parse(b.task.due)));
            check(b.start.getHour()>=19 && !cursor.toLocalTime().isAfter(LocalTime.of(21,0)));
            total+=b.minutes;
        }
        check(total==p.scheduled && total+p.uncovered.get(first)+p.uncovered.get(overdue)==p.total);
        StudyPlan late=new StudyPlan(Collections.singletonList(first),NOW.plusMinutes(100).plusSeconds(1),1140,120);
        check(late.blocks.get(0).minutes==19 && late.uncovered.get(first)==81);
        StudyPlan spread=new StudyPlan(Collections.singletonList(task(1,"报告","2027-01-03T21:00",360,0,2)),NOW,1140,120);
        check(spread.blocks.size()==4 && spread.scheduled==360 && spread.blocks.get(0).minutes==90);
        check(new StudyPlan(Collections.singletonList(first),NOW.plusHours(3),1140,120).blocks.isEmpty());
        try{new StudyPlan(Collections.emptyList(),NOW,1400,60);throw new AssertionError();}catch(IllegalArgumentException expected){passed++;}
        Task repeating=new Task(0,"软件工程","课程论文",OLD.due,false,"",Schedule.OFF,false,2,Recurrence.of(1,1,OLD.due),"","","",100,50);
        check(repeating.successor(NOW).estimate==100 && repeating.successor(NOW).studied==0);
        check(repeating.toggled().toggled().studied==50);
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            db.execSQL("CREATE TABLE tasks(id INTEGER PRIMARY KEY,course TEXT,title TEXT,due TEXT,details TEXT,priority INTEGER,daily INTEGER,done INTEGER,lead INTEGER,sent INTEGER,repeat_rule TEXT,created_at TEXT,updated_at TEXT,completed_at TEXT,UNIQUE(course,title,due))");
            Store.migrateStudy(db);
            check(Store.merge(db,Collections.singletonList(repeating))==1);
            Task saved=Store.query(db,null,null).get(0);
            check(saved.estimate==100 && saved.studied==50);
            Task next=Store.toggle(db,saved.id,NOW);
            check(next.estimate==100 && next.studied==0);
            check(Store.query(db,"done=1",null).get(0).studied==50);
        }
        String json=Transfer.json(Collections.singletonList(repeating));
        check(restore(json).get(0).studied==50 && restore(json).get(0).estimate==100);
        invalidBackup(json.replace("\"studied\":50","\"studied\":200"));
        invalidBackup(json.replace("\"estimate\":100","\"estimate\":-1"));
        JSONObject old=new JSONObject(json).put("version",2);
        JSONObject row=old.getJSONArray("tasks").getJSONObject(0);
        row.remove("estimate");row.remove("studied");
        check(restore(old.toString()).get(0).estimate==0);
        String answer=response(new JSONObject("{\"steps\":[[\"整理\",20],[\"写作\",40]]}"),"stop");
        check(DeepSeek.steps(answer,60).contains("写作"));
        try{DeepSeek.steps(answer,90);throw new AssertionError();}catch(JSONException expected){passed++;}
        try{DeepSeek.steps(response(new JSONObject("{\"steps\":[[true,60]]}"),"stop"),60);throw new AssertionError();}
        catch(JSONException expected){passed++;}
    }
    static void run()throws Exception{changes();batch();plan();}
}
