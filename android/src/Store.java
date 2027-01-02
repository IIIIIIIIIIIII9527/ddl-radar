package cn.ddlradar.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.*;
import java.util.*;

final class Store extends SQLiteOpenHelper {
    private static final int VERSION=8;
    Store(Context c) { super(c, "radar.db", null, VERSION); }
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE tasks(id INTEGER PRIMARY KEY AUTOINCREMENT, course TEXT NOT NULL,"+
            "title TEXT NOT NULL,due TEXT NOT NULL,done INTEGER DEFAULT 0, UNIQUE(course,title,due))");
        onUpgrade(db,1,VERSION);
    }
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
        if(from<2 && to>=2) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN details TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE tasks ADD COLUMN lead INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE tasks ADD COLUMN sent INTEGER NOT NULL DEFAULT 0");
        }
        if(from<3 && to>=3)db.execSQL("ALTER TABLE tasks ADD COLUMN daily INTEGER NOT NULL DEFAULT 0");
        if(from<4 && to>=4)db.execSQL("ALTER TABLE tasks ADD COLUMN priority INTEGER NOT NULL DEFAULT 1 CHECK(priority BETWEEN 0 AND 3)");
        if(from<5 && to>=5)migrateStages(db);
        if(from<6 && to>=6)migrateHistory(db);
        if(from<7 && to>=7)migrateStudy(db);
        if(from<8 && to>=8)FocusSession.migrate(db);
    }
    static void migrateStudy(SQLiteDatabase db){
        db.execSQL("ALTER TABLE tasks ADD COLUMN estimate INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE tasks ADD COLUMN studied INTEGER NOT NULL DEFAULT 0");
    }
    static void migrateHistory(SQLiteDatabase db){
        for(String column:new String[]{"repeat_rule","created_at","updated_at","completed_at"})
            db.execSQL("ALTER TABLE tasks ADD COLUMN "+column+" TEXT NOT NULL DEFAULT ''");
    }
    static void migrateStages(SQLiteDatabase db){
        // v5 repurposes the two integer columns as selected/delivered stage masks.
        StringBuilder mapping=new StringBuilder("CASE lead");
        for(int m:Schedule.MINUTES)mapping.append(" WHEN ").append(m).append(" THEN ").append(Schedule.bit(m));
        mapping.append(" ELSE 0 END");
        db.execSQL("UPDATE tasks SET lead="+mapping);
        db.execSQL("UPDATE tasks SET sent=CASE WHEN sent=1 THEN lead ELSE 0 END");
    }
    void markSent(long id,int stages) {
        getWritableDatabase().execSQL("UPDATE tasks SET sent=sent | ? WHERE id=?",new Object[]{stages,id});
    }
    static List<Task> pendingReminders(SQLiteDatabase db){
        return query(db,"done=0 AND due<>'' AND lead<>sent",null);
    }
    List<Task> all(){return query(getReadableDatabase(),null,null);}
    static List<Task> query(SQLiteDatabase db,String where,String[] args){
        List<Task> tasks = new ArrayList<>();
        try (Cursor c = db.query("tasks",
                new String[]{"id","course","title","due","done","details","lead","sent","daily","priority","repeat_rule","created_at","updated_at","completed_at","estimate","studied"},
                where,args,null,null,"done,(due=''),due,id")) {
            while(c.moveToNext()) tasks.add(new Task(c.getLong(0),c.getString(1),c.getString(2),c.getString(3),c.getInt(4)==1,
                c.getString(5),new Schedule(c.getInt(6),c.getInt(7)),c.getInt(8)==1,c.getInt(9),
                Recurrence.decode(c.getString(10),c.getString(3)),c.getString(11),c.getString(12),c.getString(13),c.getInt(14),c.getInt(15)));
        }
        return tasks;
    }
    FocusSession focus(){return FocusSession.load(getReadableDatabase());}
    private void requireIdle(long id){
        FocusSession session=focus();
        if(session!=null && session.taskId==id)
            throw new IllegalArgumentException("请先保存或放弃这项作业的专注计时");
    }
    void save(Task t) {
        if(t.id!=0)requireIdle(t.id);
        save(getWritableDatabase(),t);
    }
    private static void save(SQLiteDatabase db,Task t) {
        if (!t.complete()) throw new IllegalArgumentException(t.daily?"请填写日常任务名称":"请补全课程、作业和截止时间");
        // Daily tasks always have an empty course, so the old unique key still separates categories.
        ContentValues v = new ContentValues();
        v.put("course", t.course);
        v.put("title", t.title);
        v.put("due", t.due);
        v.put("done", t.done ? 1 : 0);
        v.put("details",t.details);
        v.put("lead",t.schedule.selected);
        v.put("sent",t.schedule.delivered);
        v.put("priority",t.priority);
        v.put("daily",t.daily?1:0);
        v.put("repeat_rule",t.repeat.encode());
        v.put("created_at",t.createdAt);
        v.put("updated_at",t.updatedAt);
        v.put("completed_at",t.completedAt);
        v.put("estimate",t.estimate);
        v.put("studied",t.studied);
        if(t.id==0) db.insertOrThrow("tasks",null,v);
        else db.update("tasks",v,"id=?",new String[]{String.valueOf(t.id)});
    }
    Task find(long id){
        List<Task> result=query(getReadableDatabase(),"id=?",new String[]{Long.toString(id)});
        return result.isEmpty()?null:result.get(0);
    }

    Task toggle(long id){
        requireIdle(id);
        return toggle(getWritableDatabase(),id,java.time.LocalDateTime.now());
    }
    // Finishing an occurrence and transferring its rule must commit together.
    static Task toggle(SQLiteDatabase db,long id,java.time.LocalDateTime now){
        db.beginTransaction();
        try{
            List<Task> result=query(db,"id=?",new String[]{Long.toString(id)});
            if(result.isEmpty())throw new IllegalArgumentException("任务已删除");
            Task current=result.get(0);
            Task next=current.successor(now);
            save(db,current.toggled(now));
            if(next!=null)save(db,next);
            db.setTransactionSuccessful();
            return next;
        }finally{db.endTransaction();}
    }

    int merge(List<Task> incoming){
        return merge(getWritableDatabase(),incoming);
    }
    static int merge(SQLiteDatabase db,List<Task> incoming){
        db.beginTransaction();
        try{
            int added=0;
            for(Task t:incoming){
                if(t.id!=0)throw new IllegalArgumentException();
                try {save(db,t);added++;}
                catch(SQLiteConstraintException duplicate){
                    try(Cursor c=db.rawQuery("SELECT 1 FROM tasks WHERE course=? AND title=? AND due=?",
                        new String[]{t.course,t.title,t.due})){
                        if(!c.moveToFirst())throw duplicate;
                    }
                }
            }
            db.setTransactionSuccessful();
            return added;
        }finally{db.endTransaction();}
    }

    void delete(Task t) {
        getWritableDatabase().delete("tasks","id=?",new String[]{String.valueOf(t.id)});
    }
}
