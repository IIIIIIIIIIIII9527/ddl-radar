package cn.ddlradar.app;

import java.time.*;
import java.util.*;

final class Agenda {
    private final Map<LocalDate,List<Task>> days=new HashMap<>();
    int undated;

    Agenda(List<Task> tasks){
        for(Task t:tasks){
            if(t.due.isEmpty()){undated++;continue;}
            LocalDate date=LocalDateTime.parse(t.due,Task.FORMAT).toLocalDate();
            days.computeIfAbsent(date,k->new ArrayList<>()).add(t);
        }
        for(List<Task> day:days.values())day.sort(Comparator.comparing(t->t.due));
    }
    List<Task> day(LocalDate date){return days.getOrDefault(date,Collections.emptyList());}
    int pending(LocalDate date){
        int n=0;
        for(Task t:day(date))if(!t.done)n++;
        return n;
    }
    static LocalDate start(LocalDate selection,boolean week){
        LocalDate first=week?selection:selection.withDayOfMonth(1);
        return first.minusDays(first.getDayOfWeek().getValue()-1);
    }
    static int weeks(LocalDate selection){
        int cells=selection.withDayOfMonth(1).getDayOfWeek().getValue()-1+selection.lengthOfMonth();
        return (cells+6)/7;
    }
}
