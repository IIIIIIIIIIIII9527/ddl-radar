package cn.ddlradar.app;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteStatement;
import java.time.LocalDateTime;
import java.util.UUID;

// At most one timer. Every transition replaces its token so stale callbacks cannot
// modify another session. Elapsed time includes sleep but ignores wall-clock edits.
final class FocusSession {
    final String token;
    final long taskId,banked,started;
    final int minutes,boot;

    private FocusSession(String token,long taskId,int minutes,long banked,long started,int boot){
        this.token=token;this.taskId=taskId;this.minutes=minutes;
        this.banked=banked;this.started=started;this.boot=boot;
    }

    static void migrate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE focus(slot INTEGER PRIMARY KEY CHECK(slot=1),token TEXT NOT NULL,"+
            "task INTEGER NOT NULL,minutes INTEGER NOT NULL CHECK(minutes BETWEEN 1 AND 120),"+
            "banked INTEGER NOT NULL,started INTEGER NOT NULL,boot INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE focus_log(day TEXT NOT NULL,task INTEGER NOT NULL,minutes INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX focus_day ON focus_log(day)");
        db.execSQL("CREATE INDEX focus_task ON focus_log(task)");
        db.execSQL("CREATE TRIGGER focus_cleanup AFTER DELETE ON tasks BEGIN "+
            "DELETE FROM focus WHERE task=OLD.id; DELETE FROM focus_log WHERE task=OLD.id; END");
    }

    static FocusSession load(SQLiteDatabase db){
        try(Cursor c=db.rawQuery("SELECT token,task,minutes,banked,started,boot FROM focus",null)){
            return c.moveToFirst()?new FocusSession(c.getString(0),c.getLong(1),c.getInt(2),
                c.getLong(3),c.getLong(4),c.getInt(5)):null;
        }
    }

    static void start(SQLiteDatabase db,long taskId,int minutes,long now,int boot){
        db.beginTransaction();
        try{
            if(load(db)!=null)throw new IllegalArgumentException("请先结束当前专注");
            if(minutes<1 || minutes>120)throw new IllegalArgumentException("每次专注可选 1 至 120 分钟");
            try(Cursor c=db.rawQuery("SELECT estimate-studied FROM tasks WHERE id=? AND daily=0 AND done=0",
                    new String[]{Long.toString(taskId)})){
                if(!c.moveToFirst() || c.getInt(0)<minutes)throw new IllegalArgumentException("请检查作业状态和剩余分钟");
            }
            db.execSQL("INSERT INTO focus VALUES(1,?,?,?,0,?,?)",
                new Object[]{UUID.randomUUID().toString(),taskId,minutes,now,boot});
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }

    long limit(){return minutes*60000L;}
    boolean interrupted(long now,int currentBoot){
        return started>=0 && (boot!=currentBoot || now<started);
    }
    long elapsed(long now,int currentBoot){
        if(started<0 || interrupted(now,currentBoot))return banked;
        return banked+Math.min(limit()-banked,now-started);
    }

    private static void requireOne(SQLiteStatement statement){
        if(statement.executeUpdateDelete()!=1)throw new IllegalArgumentException("记录已变更，请重新打开计划");
    }
    void setRunning(SQLiteDatabase db,boolean run,long now,int currentBoot){
        long used=elapsed(now,currentBoot);
        if(run && used>=limit())throw new IllegalArgumentException("已到目标时间");
        try(SQLiteStatement s=db.compileStatement("UPDATE focus SET token=?,banked=?,started=?,boot=? WHERE token=?")){
            s.bindString(1,UUID.randomUUID().toString());s.bindLong(2,used);
            s.bindLong(3,run?now:-1);s.bindLong(4,currentBoot);s.bindString(5,token);
            requireOne(s);
        }
    }
    void discard(SQLiteDatabase db){
        try(SQLiteStatement s=db.compileStatement("DELETE FROM focus WHERE token=?")){
            s.bindString(1,token);requireOne(s);
        }
    }

    int save(SQLiteDatabase db,long now,int currentBoot,LocalDateTime stamp){
        int amount=(int)(elapsed(now,currentBoot)/60000);
        if(amount<1)throw new IllegalArgumentException("请至少专注 1 分钟");
        db.beginTransaction();
        try{
            discard(db);
            try(SQLiteStatement s=db.compileStatement("UPDATE tasks SET studied=studied+?,updated_at=? "+
                    "WHERE id=? AND done=0 AND daily=0 AND estimate-studied>=?")){
                s.bindLong(1,amount);s.bindString(2,stamp.format(Task.FORMAT));
                s.bindLong(3,taskId);s.bindLong(4,amount);requireOne(s);
            }
            db.execSQL("INSERT INTO focus_log(day,task,minutes) VALUES(?,?,?)",
                new Object[]{stamp.toLocalDate().toString(),taskId,amount});
            db.setTransactionSuccessful();
            return amount;
        }finally{db.endTransaction();}
    }
}
