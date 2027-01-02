package cn.ddlradar.app;

import android.database.sqlite.*;
import java.time.*;
import java.util.*;
import static cn.ddlradar.app.RadarTest.*;

final class PhaseSixTest {
    private static final LocalDateTime NOW=LocalDateTime.of(2027,1,1,12,0);
    private static Task task(String title,int estimate,int studied){
        return new Task(0,"软件工程",title,"2027-01-04T20:00",false,"PDF",Schedule.single(120,true),
            false,2,Recurrence.NONE,"","","",estimate,studied);
    }
    private static void reject(Runnable action){
        try{action.run();throw new AssertionError("Unexpected success");}
        catch(IllegalArgumentException expected){passed++;}
    }
    static void run(){
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            db.execSQL("CREATE TABLE tasks(id INTEGER PRIMARY KEY,course TEXT,title TEXT,due TEXT,details TEXT,"+
                "priority INTEGER,daily INTEGER,done INTEGER,lead INTEGER,sent INTEGER,repeat_rule TEXT,"+
                "created_at TEXT,updated_at TEXT,completed_at TEXT,estimate INTEGER,studied INTEGER,UNIQUE(course,title,due))");
            Store.merge(db,Arrays.asList(task("报告",90,20),task("调研",0,0),task("完成",100,0).toggled(NOW),
                new Task(0,"","散步","",false,"",0,false,true),task("阅读",150,0)));
            FocusSession.migrate(db);
            check(FocusSession.load(db)==null);
            check(Store.query(db,null,null).size()==5);
            check(Store.pendingReminders(db).isEmpty());
            db.execSQL("UPDATE tasks SET lead=9,sent=8 WHERE id IN (1,3)");
            List<Task> pending=Store.pendingReminders(db);
            check(pending.size()==1 && pending.get(0).id==1 && pending.get(0).schedule.pending()==1);
            db.execSQL("UPDATE tasks SET lead=8,sent=8 WHERE id IN (1,3)");
            check(new FocusStats(db,NOW.toLocalDate()).minutes==0);
            for(int id:new int[]{2,3,4,6})reject(()->FocusSession.start(db,id,1,1000,7));
            for(int n:new int[]{-1,0,71,121})reject(()->FocusSession.start(db,1,n,1000,7));
            reject(()->FocusSession.start(db,5,121,1000,7));
            FocusSession.start(db,5,120,1000,7);
            FocusSession old=FocusSession.load(db);
            check(old.elapsed(Long.MAX_VALUE,7)==7200000);
            old.discard(db);
            FocusSession.start(db,1,25,1000,7);
            reject(()->old.discard(db));
            reject(()->FocusSession.start(db,5,5,1000,7));
            FocusSession running=FocusSession.load(db);
            check(running.taskId==1 && running.minutes==25 && running.banked==0);
            check(running.interrupted(999,7) && running.elapsed(999,7)==0);
            check(running.interrupted(61000,8) && running.elapsed(61000,8)==0);
            reject(()->running.save(db,60999,7,NOW));
            check(running.elapsed(61000,7)==60000);
            running.setRunning(db,false,91000,7);
            FocusSession paused=FocusSession.load(db);
            check(paused.started==-1 && paused.elapsed(500000,7)==90000);
            check(paused.elapsed(1,8)==90000 && !paused.interrupted(1,8));
            reject(()->running.setRunning(db,false,121000,7));
            reject(()->running.save(db,121000,7,NOW));
            paused.setRunning(db,true,500000,7);
            FocusSession resumed=FocusSession.load(db);
            check(resumed.elapsed(529999,7)==119999);
            check(resumed.elapsed(550000,8)==90000);
            check(resumed.elapsed(3000000,7)==1500000);
            reject(()->resumed.setRunning(db,true,3000000,7));
            db.execSQL("CREATE TRIGGER fail_log BEFORE INSERT ON focus_log BEGIN SELECT RAISE(ABORT,'test'); END");
            try{resumed.save(db,530000,7,NOW);throw new AssertionError();}
            catch(SQLiteConstraintException expected){passed++;}
            check(FocusSession.load(db).token.equals(resumed.token));
            check(Store.query(db,"id=1",null).get(0).studied==20);
            check(new FocusStats(db,NOW.toLocalDate()).minutes==0);
            db.execSQL("DROP TRIGGER fail_log");
            check(resumed.save(db,589999,7,NOW)==2);
            check(FocusSession.load(db)==null);
            reject(()->resumed.save(db,589999,7,NOW));
            Task updated=Store.query(db,"id=1",null).get(0);
            check(updated.studied==22 && updated.estimate==90 && !updated.done);
            check(updated.sent && updated.lead==120 && updated.details.equals("PDF") && updated.priority==2);
            check(updated.updatedAt.equals("2027-01-01T12:00"));
            check(new StudyPlan(Collections.singletonList(updated),NOW,1140,90).total==68);
            FocusSession.start(db,1,68,0,8);
            FocusSession last=FocusSession.load(db);
            db.execSQL("UPDATE tasks SET studied=23 WHERE id=1");
            reject(()->last.save(db,4200000,8,NOW));
            check(FocusSession.load(db)!=null);
            db.execSQL("UPDATE tasks SET studied=22 WHERE id=1");
            check(last.save(db,4200000,8,NOW)==68);
            check(!Store.query(db,"id=1",null).get(0).done);
            reject(()->FocusSession.start(db,1,1,0,8));
            FocusStats f=new FocusStats(db,NOW.toLocalDate());
            check(f.minutes==70 && f.recent[6]==70 && f.sessions==2 && f.week==70);
            db.execSQL("UPDATE tasks SET course='英语' WHERE id=5");
            for(int days:new int[]{-7,-6,-4,-1,1}){
                FocusSession.start(db,5,1,0,8);
                FocusSession.load(db).save(db,62000,8,NOW.plusDays(days));
            }
            f=new FocusStats(db,NOW.toLocalDate());
            check(f.minutes==73 && f.week==72 && f.sessions==5);
            check(Arrays.equals(f.recent,new int[]{1,0,1,0,0,1,70}));
            check(f.courses.get("英语")==3 && f.courses.get("软件工程")==70);
            Store.toggle(db,1,NOW);
            check(new FocusStats(db,NOW.toLocalDate()).minutes==73);
            FocusSession.start(db,5,1,0,8);
            db.execSQL("DELETE FROM tasks WHERE id=5");
            check(FocusSession.load(db)==null);
            check(new FocusStats(db,NOW.toLocalDate()).minutes==70);
        }
        paging();
    }

    static void paging(){
        List<Task> tasks=new ArrayList<>();
        Dashboard empty=new Dashboard(tasks,NOW,"",0,-1,false,false);
        check(new PageSlice<>(empty.visible,-1).items.isEmpty());
        for(int i=0;i<5000;i++)tasks.add(task("报告 "+i,10,0));
        PageSlice<Task> exact=new PageSlice<>(tasks.subList(0,30),1);
        check(exact.index==0 && exact.items.size()==30 && exact.pages==1);
        PageSlice<Task> spill=new PageSlice<>(tasks.subList(0,31),1);
        check(spill.index==1 && spill.items.size()==1 && spill.pages==2);
        Dashboard full=new Dashboard(tasks,NOW,"",0,-1,false,false);
        int pages=new PageSlice<>(full.visible,0).pages;
        check(pages==167 && full.totals[0]==5000 && full.counts[2]==5000);
        List<Task> read=new ArrayList<>();
        for(int i=0;i<pages;i++)read.addAll(new PageSlice<>(full.visible,i).items);
        check(read.equals(tasks));
        check(new PageSlice<>(full.visible,999).items.size()==20 && new PageSlice<>(full.visible,-1).items.get(0)==tasks.get(0));
        Dashboard filtered=new Dashboard(tasks,NOW,"报告 4999",1,2,true,true);
        PageSlice<Task> result=new PageSlice<>(filtered.visible,166);
        check(result.pages==1 && result.index==0 && result.items.get(0)==tasks.get(4999));
    }
}
