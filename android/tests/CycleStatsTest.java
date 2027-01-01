package cn.ddlradar.app;

import java.time.*;
import java.util.*;
import android.database.sqlite.*;
import static cn.ddlradar.app.RadarTest.*;

final class CycleStatsTest {
    static final String JAN="2028-01-31T09:30";
    static final LocalDateTime NOW=LocalDateTime.of(2027,1,1,12,0);

    private static Task item(String due,String finished,boolean daily){
        return new Task(0,daily?"":"数学","练习",due,!finished.isEmpty(),"",
            Schedule.OFF,daily,1,Recurrence.NONE,"","",finished);
    }
    private static void invalidRule(String encoded){
        try{Recurrence.decode(encoded,JAN);throw new AssertionError("Bad rule "+encoded);}
        catch(IllegalArgumentException expected){passed++;}
    }
    private static void dates()throws Exception{
        Recurrence daily=Recurrence.of(1,1,JAN);
        Recurrence fortnight=Recurrence.of(2,2,JAN);
        Recurrence month=Recurrence.of(3,1,JAN);
        LocalDateTime jan=LocalDateTime.parse(JAN);
        check(daily.next(jan,jan).equals(jan.plusDays(1)));
        check(daily.next(jan,jan.plusDays(2).minusMinutes(1)).equals(jan.plusDays(2)));
        check(daily.next(jan,jan.plusDays(2)).equals(jan.plusDays(3)));
        check(fortnight.next(jan,NOW).equals(jan.plusDays(14)));
        check(fortnight.next(jan,jan.plusDays(80)).equals(jan.plusDays(84)));
        LocalDateTime feb=month.next(jan,NOW);
        check(feb.equals(LocalDateTime.of(2028,2,29,9,30)));
        check(month.next(feb,NOW).equals(jan.plusMonths(2)));
        check(month.next(jan,jan.plusMonths(12)).equals(LocalDateTime.of(2029,2,28,9,30)));
        check(month.next(jan,feb.minusMinutes(1)).equals(feb));
        check(month.next(jan,feb).equals(jan.plusMonths(2)));
        check(Recurrence.of(3,3,JAN).next(jan,jan.plusMonths(3)).equals(jan.plusMonths(6)));
        check(month.forDate(JAN,"").unit==0);
        check(month.forDate(JAN,"2028-02-11T01:02").anchor==11);
        check(month.forDate(feb.toString(),"2028-02-29T11:00").anchor==31);
        check(Recurrence.decode(month.encode(),feb.toString()).anchor==31);
        for(String s:new String[]{"1:0:0","1:366:0","4:1:0","2:1:31","3:1:2","3:1:32","abc"})invalidRule(s);
        try{daily.next(LocalDateTime.of(9999,12,31,17,0),NOW);throw new AssertionError();}
        catch(IllegalArgumentException expected){passed++;}
    }
    private static void metrics(){
        List<Task> items=Arrays.asList(
            item("2026-12-28T10:00","2026-12-28T10:00",false),
            item("2026-12-30T21:00","2026-12-30T21:01",false),
            item("2026-12-27T09:00","2026-12-27T08:00",false),
            item("2026-12-25T10:00","2026-12-25T10:00",false),
            item("2026-12-24T10:00","2026-12-24T10:00",false),
            item("","2027-01-01T11:59",true),
            item("2027-01-01T12:00","",false),
            item("2027-01-01T12:01","",false),
            item("2027-01-07T23:59","",true),
            item("2027-01-08T00:00","",false),
            item("","",true),
            new Task(0,"英语","阅读",JAN,true));
        LearningStats all=new LearningStats(items,NOW,0);
        check(all.weekDone==3 && all.overdue==1 && all.unknown==1);
        check(all.monday.equals(LocalDate.of(2026,12,28)));
        check(all.weekDated==2 && all.onTime==1);
        // Jan 1 inclusive gives Dec 26 through Jan 1. Dec 25 is outside.
        check(Arrays.equals(all.recent,new int[]{0,1,1,0,1,0,1}));
        LearningStats boundary=new LearningStats(Collections.singletonList(
            item("2026-12-26T00:00","2026-12-26T00:00",false)),NOW,0);
        check(Arrays.equals(boundary.recent,new int[]{1,0,0,0,0,0,0}));
        check(Arrays.equals(all.upcoming,new int[]{1,0,0,0,0,0,1}));
        check(all.assignments==9 && all.courses.get("数学")==8 && all.courses.get("英语")==1);
        check(all.total==12 && all.open==5);
        LearningStats study=new LearningStats(items,NOW,1);
        check(study.total==9 && study.weekDone==2 && study.upcoming[6]==0);
        LearningStats daily=new LearningStats(items,NOW,2);
        check(daily.courses.isEmpty() && daily.total==3 && daily.weekDone==1);
        check(daily.weekDated==0 && LearningStats.percent(0,0).equals("—"));
        check(LearningStats.percent(2,3).equals("67%"));
        check(new LearningStats(Collections.emptyList(),NOW,0).total==0);
    }
    private static void database()throws Exception{
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            db.execSQL("CREATE TABLE tasks(id INTEGER PRIMARY KEY,course TEXT,title TEXT,due TEXT,details TEXT,priority INTEGER,daily INTEGER,done INTEGER,lead INTEGER,sent INTEGER,UNIQUE(course,title,due))");
            db.execSQL("INSERT INTO tasks VALUES(1,'数学','复习','2026-12-01T20:00','备注',2,0,1,9,8)");
            Store.migrateHistory(db);
            Store.migrateStudy(db);
            Task old=Store.query(db,null,null).get(0);
            check(old.completedAt.isEmpty() && old.repeat.unit==0 && old.createdAt.isEmpty());
            check(old.schedule.delivered==8 && old.priority==2);
            Task original=new Task(0,"数学","练习",JAN,false,"PDF",new Schedule(9,8),false,3,
                Recurrence.of(3,1,JAN),"2026-12-01T10:00","2026-12-10T20:00","");
            check(Store.merge(db,Collections.singletonList(original))==1);
            Task next=Store.toggle(db,2,NOW);
            check(next.due.equals("2028-02-29T09:30") && next.repeat.anchor==31);
            check(next.schedule.delivered==0 && next.schedule.selected==9 && next.priority==3);
            check(next.createdAt.equals("2027-01-01T12:00") && next.details.equals("PDF"));
            List<Task> saved=Store.query(db,null,null);
            check(saved.size()==3 && saved.get(0).repeat.anchor==31);
            Task prior=Store.query(db,"id=2",null).get(0);
            check(prior.done && prior.completedAt.equals("2027-01-01T12:00") && prior.repeat.unit==0);
            check(prior.createdAt.equals(original.createdAt) && prior.updatedAt.equals(prior.completedAt));
            check(Store.toggle(db,2,NOW)==null);
            check(Store.query(db,"id=2",null).get(0).completedAt.isEmpty());
            check(Store.toggle(db,2,NOW.plusMinutes(1))==null && Store.query(db,null,null).size()==3);
            String json=Transfer.json(saved);
            List<Task> backup=restore(json);
            check(backup.get(0).repeat.anchor==31 && backup.get(0).schedule.selected==9);
            check(backup.get(0).successor(NOW).due.equals("2028-03-31T09:30"));
            check(backup.get(2).completedAt.equals(prior.completedAt));
            check(Transfer.csv(backup).contains("每月"));
            invalidBackup(json.replace("3:1:31","3:1:45"));
            invalidBackup(json.replace("2027-01-01T12:00","2027-02-29T12:00"));
            invalidBackup(json.replace("\"done\":true","\"done\":false"));
            List<Task> legacy=restore("{\"tasks\":[{\"course\":\"数学\",\"title\":\"测试\",\"due\":\"2027-01-01T12:00\",\"daily\":false,\"done\":true,\"priority\":1,\"details\":\"\",\"minutes\":[120],\"delivered\":[120]}],\"version\":1,\"format\":\"ddl-radar\"}");
            check(legacy.get(0).completedAt.isEmpty() && legacy.get(0).repeat.unit==0 && legacy.get(0).sent);
            check(Store.merge(db,Collections.singletonList(item("2028-03-31T09:30","",false)))==1);
            try{Store.toggle(db,3,NOW);throw new AssertionError("Expected conflict");}
            catch(SQLiteConstraintException expected){passed++;}
            Task active=Store.query(db,"id=3",null).get(0);
            check(!active.done && active.repeat.unit==3 && active.completedAt.isEmpty());
        }
    }
    static void run()throws Exception{
        dates();metrics();database();
    }
}
