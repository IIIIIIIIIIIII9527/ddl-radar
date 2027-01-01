package cn.ddlradar.app;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

final class StudyPlan {
    static final class Block {
        final Task task;
        final LocalDateTime start;
        final int minutes;
        Block(Task t,LocalDateTime start,int minutes){task=t;this.start=start;this.minutes=minutes;}
    }
    final List<Block> blocks=new ArrayList<>();
    final Map<Task,Integer> uncovered=new LinkedHashMap<>();
    final List<Task> unestimated=new ArrayList<>(),review=new ArrayList<>();
    int total,scheduled;

    StudyPlan(List<Task> tasks,LocalDateTime now,int first,int budget){
        if(first<0 || budget<1 || first+budget>1440)throw new IllegalArgumentException("可用时段需在同一天内");
        LocalDateTime[] available=new LocalDateTime[7],end=new LocalDateTime[7];
        LocalDateTime minute=now.truncatedTo(ChronoUnit.MINUTES);
        if(minute.isBefore(now))minute=minute.plusMinutes(1);
        for(int i=0;i<7;i++){
            available[i]=now.toLocalDate().plusDays(i).atStartOfDay().plusMinutes(first);
            end[i]=available[i].plusMinutes(budget);
            if(available[i].isBefore(minute))available[i]=minute;
        }
        List<Task> queue=new ArrayList<>();
        for(Task t:tasks){
            if(t.daily || t.done)continue;
            if(t.estimate==0)unestimated.add(t);
            else if(t.estimate==t.studied)review.add(t);
            else queue.add(t);
        }
        // Earliest deadline first. Within the same window prioritize urgent assignments.
        queue.sort(Comparator.comparing((Task t)->t.due).thenComparingInt(t->-t.priority).thenComparingLong(t->t.id));
        for(Task t:queue){
            LocalDateTime due=LocalDateTime.parse(t.due,Task.FORMAT);
            int left=t.estimate-t.studied;
            total+=left;
            int[] room=new int[7];
            int capacity=0,days=0;
            for(int i=0;i<7;i++){
                LocalDateTime limit=due.isBefore(end[i])?due:end[i];
                room[i]=(int)Math.max(0,ChronoUnit.MINUTES.between(available[i],limit));
                capacity+=room[i];
                if(room[i]>0)days++;
            }
            // Spread long assignments without reserving time after the deadline.
            for(int i=0;i<7 && left>0;i++){
                if(room[i]==0)continue;
                capacity-=room[i];
                int share=Math.max(30,(left+days-1)/days);
                int take=Math.min(room[i],Math.min(left,Math.max(share,left-capacity)));
                days--;
                blocks.add(new Block(t,available[i],take));
                available[i]=available[i].plusMinutes(take);
                left-=take;scheduled+=take;
            }
            if(left>0)uncovered.put(t,left);
        }
        blocks.sort(Comparator.comparing(b->b.start));
    }
}
