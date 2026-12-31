package cn.ddlradar.app;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

final class LearningStats {
    final int[] recent=new int[7], upcoming=new int[7];
    final Map<String,Integer> courses=new TreeMap<>();
    final LocalDate monday,today;
    int weekDone,weekDated,onTime,overdue,unknown,total,open,assignments;

    LearningStats(List<Task> tasks,LocalDateTime now,int category){
        today=now.toLocalDate();
        monday=today.minusDays(today.getDayOfWeek().getValue()-1);
        for(Task t:tasks){
            if(category!=0 && t.daily!=(category==2))continue;
            total++;
            if(!t.daily){
                assignments++;
                courses.merge(t.course,1,Integer::sum);
            }
            if(t.done){
                if(t.completedAt.isEmpty()){unknown++;continue;}
                LocalDateTime finished=LocalDateTime.parse(t.completedAt,Task.FORMAT);
                if(finished.isAfter(now))continue;
                long age=ChronoUnit.DAYS.between(finished.toLocalDate(),today);
                if(age<7)recent[6-(int)age]++;
                if(finished.toLocalDate().isBefore(monday))continue;
                weekDone++;
                if(!t.due.isEmpty()){
                    weekDated++;
                    if(t.completedAt.compareTo(t.due)<=0)onTime++;
                }
            }else{
                open++;
                if(t.due.isEmpty())continue;
                LocalDateTime due=LocalDateTime.parse(t.due,Task.FORMAT);
                if(!due.isAfter(now)){overdue++;continue;}
                long days=ChronoUnit.DAYS.between(today,due.toLocalDate());
                if(days<7)upcoming[(int)days]++;
            }
        }
    }

    static String percent(int part,int total){
        return total==0?"—":Math.round(100.0*part/total)+"%";
    }
}
