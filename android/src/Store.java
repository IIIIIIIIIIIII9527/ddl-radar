package cn.ddlradar.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.*;
import java.util.*;

final class Store extends SQLiteOpenHelper {
    Store(Context c) { super(c, "radar.db", null, 3); }
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE tasks(id INTEGER PRIMARY KEY AUTOINCREMENT, course TEXT NOT NULL,"+
            "title TEXT NOT NULL,due TEXT NOT NULL,done INTEGER DEFAULT 0, UNIQUE(course,title,due))");
        onUpgrade(db,1,3);
    }
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
        if(from<2 && to>=2) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN details TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE tasks ADD COLUMN lead INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE tasks ADD COLUMN sent INTEGER NOT NULL DEFAULT 0");
        }
        if(from<3 && to>=3)db.execSQL("ALTER TABLE tasks ADD COLUMN daily INTEGER NOT NULL DEFAULT 0");
    }
    void markSent(long id) {
        getWritableDatabase().execSQL("UPDATE tasks SET sent=1 WHERE id=?",new Object[]{id});
    }
    List<Task> all() {
        List<Task> tasks = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id,course,title,due,done,details,lead,sent,daily FROM tasks ORDER BY done,(due=''),due,id",null)) {
            while(c.moveToNext()) tasks.add(new Task(c.getLong(0),c.getString(1),c.getString(2),c.getString(3),c.getInt(4)==1,
                c.getString(5),c.getInt(6),c.getInt(7)==1,c.getInt(8)==1));
        }
        return tasks;
    }
    void save(Task t) {
        if (!t.complete()) throw new IllegalArgumentException(t.daily?"请填写日常任务名称":"请补全课程、作业和截止时间");
        // Daily tasks always have an empty course, so the old unique key still separates categories.
        ContentValues v = new ContentValues();
        v.put("course", t.course);
        v.put("title", t.title);
        v.put("due", t.due);
        v.put("done", t.done ? 1 : 0);
        v.put("details",t.details);
        v.put("lead",t.lead);
        v.put("sent",t.sent?1:0);
        v.put("daily",t.daily?1:0);
        if(t.id==0) getWritableDatabase().insertOrThrow("tasks",null,v);
        else getWritableDatabase().update("tasks",v,"id=?",new String[]{String.valueOf(t.id)});
    }
    void delete(Task t) {
        getWritableDatabase().delete("tasks","id=?",new String[]{String.valueOf(t.id)});
    }
}
