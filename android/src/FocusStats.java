package cn.ddlradar.app;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import java.time.LocalDate;
import java.util.*;

final class FocusStats {
    final int[] recent=new int[7];
    final Map<String,Integer> courses=new TreeMap<>();
    int minutes,sessions,week;

    FocusStats(SQLiteDatabase db,LocalDate today){
        LocalDate first=today.minusDays(6);
        LocalDate monday=today.minusDays(today.getDayOfWeek().getValue()-1);
        try(Cursor c=db.rawQuery("SELECT day,course,SUM(minutes),COUNT(*) FROM focus_log "+
                "JOIN tasks ON tasks.id=focus_log.task WHERE day BETWEEN ? AND ? AND daily=0 GROUP BY day,course",
                new String[]{first.toString(),today.toString()})){
            while(c.moveToNext()){
                LocalDate day=LocalDate.parse(c.getString(0));
                int n=c.getInt(2);
                recent[(int)(day.toEpochDay()-first.toEpochDay())]+=n;
                minutes+=n;sessions+=c.getInt(3);
                if(!day.isBefore(monday))week+=n;
                courses.merge(c.getString(1),n,Integer::sum);
            }
        }
    }
}
