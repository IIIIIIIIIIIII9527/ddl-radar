package cn.ddlradar.app;

import android.app.*;
import android.content.*;
import java.time.ZoneId;

public final class Reminders extends BroadcastReceiver {
    static final String CHANNEL="deadlines";
    static final String PERMISSION="android.permission.POST_NOTIFICATIONS";

    static void setup(Context c) {
        NotificationChannel channel=new NotificationChannel(CHANNEL,"待办截止提醒",NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("提醒即将到期的作业和日常任务");
        c.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }
    static boolean enabled(Context c) {
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        NotificationChannel channel=manager.getNotificationChannel(CHANNEL);
        return manager.areNotificationsEnabled() && channel!=null && channel.getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static void dismiss(Context c,long id) {
        c.getSystemService(NotificationManager.class).cancel("task-"+id,1);
    }
    static SharedPreferences preferences(Context c){
        return c.getSharedPreferences("alerts",Context.MODE_PRIVATE);
    }
    static void test(Context c){
        c.getSystemService(NotificationManager.class).notify("preview",1,new Notification.Builder(c,CHANNEL)
            .setSmallIcon(R.drawable.bell).setContentTitle("DDL 雷达 · 测试提醒")
            .setContentText("通知已开启，实际到达时间受系统省电策略影响。").setTimeoutAfter(30000).build());
    }
    // Two delivery paths for the nearest event. The first to fire cancels both
    // and marks the row sent. A second queued broadcast reads that same row.
    static void sync(Context c,Store store) {
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        PendingIntent wake=PendingIntent.getBroadcast(c,0,new Intent(c,Reminders.class),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent window=PendingIntent.getBroadcast(c,1,new Intent(c,Reminders.class),PendingIntent.FLAG_IMMUTABLE);
        alarms.cancel(wake);
        alarms.cancel(window);
        if(!enabled(c))return;
        long now=System.currentTimeMillis(), next=Long.MAX_VALUE;
        ZoneId zone=ZoneId.systemDefault();
        SharedPreferences prefs=preferences(c);
        int from=prefs.getInt("from",0),until=prefs.getInt("until",0);
        for(Task t:Store.pendingReminders(store.getReadableDatabase())){
            long trigger=t.trigger(now,zone,from,until);
            if(trigger==now){
                try {
                    notifyDue(c,t,zone,now);
                    int reached=t.schedule.reached(now,t.endMillis(zone));
                    store.markSent(t.id,reached);
                    Schedule remaining=new Schedule(t.schedule.selected,t.schedule.delivered|reached);
                    next=Math.min(next,remaining.next(now,t.endMillis(zone),zone,from,until));
                } catch(SecurityException denied) { return; }
            } else next=Math.min(next,trigger);
        }
        if(next!=Long.MAX_VALUE){
            alarms.setWindow(AlarmManager.RTC_WAKEUP,next,10*60000L,window);
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,wake);
        }
    }

    private static void notifyDue(Context c,Task t,ZoneId zone,long now){
        Intent home=new Intent(c,MainActivity.class).setAction("cn.ddlradar.OPEN."+t.id).putExtra("task",t.id).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent open=PendingIntent.getActivity(c,0,home,PendingIntent.FLAG_IMMUTABLE);
        long end=t.endMillis(zone);
        String msg=t.title+" · "+t.due.replace('T',' ')+" 截止";
        Notification n=new Notification.Builder(c,CHANNEL)
            .setSmallIcon(R.drawable.bell).setContentTitle(t.daily?"日常任务即将到期":t.course+" · 作业即将截止")
            .setColor(t.daily?0xff007565:0xff2958ce)
            .setContentText(msg).setStyle(new Notification.BigTextStyle().bigText(msg))
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open)
            .setTimeoutAfter(end-now).setAutoCancel(true).build();
        c.getSystemService(NotificationManager.class).notify("task-"+t.id,1,n);
    }

    public void onReceive(Context c,Intent intent) {
        setup(c);
        try(Store store=new Store(c)){ sync(c,store); }
    }
}
