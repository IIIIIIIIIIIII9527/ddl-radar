package cn.ddlradar.app;

import android.app.*;
import android.widget.*;
import java.time.LocalDateTime;
import java.util.*;

final class ReviewCards {
    private final MainActivity a;
    private final LinearLayout box;
    private final Map<NoticeReview.Entry,CheckBox> checks=new LinkedHashMap<>();

    ReviewCards(MainActivity a,LinearLayout box,List<NoticeReview.Entry> rows,boolean batch){
        this.a=a;this.box=box;
        for(NoticeReview.Entry row:rows)card(row,batch);
        if(!checks.isEmpty()){
            a.gap(box,10);
            box.addView(a.button("核对勾选项并添加",a.BLUE,a.PAPER,v->confirm()));
        }
    }

    private void confirm(){
        List<Task> tasks=new ArrayList<>();
        StringBuilder summary=new StringBuilder();
        for(NoticeReview.Entry row:checks.keySet()){
            CheckBox cb=checks.get(row);
            if(!cb.isEnabled() || !cb.isChecked())continue;
            Task t=NoticeReview.addition(row,LocalDateTime.now());
            tasks.add(t);
            summary.append(t.course).append(" · ").append(t.title).append("\n").append(t.due.replace('T',' ')).append("\n\n");
        }
        if(tasks.isEmpty()){a.toast("请先勾选待添加的作业");return;}
        new AlertDialog.Builder(a).setTitle("确认添加 "+tasks.size()+" 项作业？")
            .setMessage(summary+"每项默认提前 2 小时提醒。已存在的任务将跳过。")
            .setNegativeButton("返回核对",null).setPositiveButton("确认添加",(d,w)->{
                try{
                    int added=a.store.merge(tasks);
                    for(CheckBox cb:checks.values())if(cb.isChecked()){
                        cb.setChecked(false);cb.setEnabled(false);cb.setText("已在清单");
                    }
                    a.changed(0);a.toast("新增 "+added+" 项，跳过 "+(tasks.size()-added)+" 项重复");
                }catch(android.database.SQLException failure){a.toast("保存失败，本批已回滚");}
            }).show();
    }
    private void card(NoticeReview.Entry row,boolean batch){
        Task t=row.task;
        LinearLayout card=a.box(false);card.setBackground(a.shape(a.PAPER,16));a.pad(card,14,12,14,12);
        a.gap(box,10);box.addView(card);
        String state;
        switch(row.kind){
            case CANCEL:state="可能已取消";break;
            case DATE:state="截止时间变更";break;
            case UNKNOWN:state="期限待核对";break;
            case DETAILS:state="提交要求变更";break;
            default:state=row.duplicate?"清单已有":row.matches.isEmpty()?"新增草稿":"可能为同一作业";
        }
        card.addView(a.text((row.sources.contains(0)?"来源待核对 · ":batch?"来源 "+row.sources+" · ":"")+state,14,
            row.kind==NoticeReview.Kind.ADD?a.BLUE:a.TONE[1],true));
        card.addView(a.text((t.course.isEmpty()?"课程待核对":t.course)+(t.title.isEmpty()?"":" · "+t.title),16,a.INK,true));
        if(t.due.isEmpty() && row.kind!=NoticeReview.Kind.CANCEL && row.kind!=NoticeReview.Kind.DETAILS)card.addView(a.text("期限不明确，请手动选择",13,a.TONE[1],true));
        if(!t.due.isEmpty())card.addView(a.text(t.due.replace('T',' ')+" 截止",15,a.BLUE,true));
        if(!t.details.isEmpty())card.addView(a.text(t.details,13,a.GREY,false));
        TextView evidence=a.text("依据 · "+row.evidence,13,a.GREY,false);
        evidence.setMaxLines(4);evidence.setOnClickListener(v->evidence.setMaxLines(Integer.MAX_VALUE));
        card.addView(evidence);
        if(row.conflict)card.addView(a.text("本批还有相似通知，请单独核对。",14,a.TONE[0],true));
        if(batch && row.selectable()){
            CheckBox cb=new CheckBox(a);cb.setText("加入本批");cb.setTextColor(a.INK);
            cb.setMinHeight(a.dp(48));checks.put(row,cb);card.addView(cb);
        }
        if(row.kind!=NoticeReview.Kind.ADD && row.matches.isEmpty())
            card.addView(a.text("未匹配到未完成作业，请补充课程或作业名。",14,a.TONE[1],false));
        if(row.matches.size()>1)card.addView(a.text("有多个候选，请核对原期限。最多显示 5 项。",13,a.TONE[1],false));
        for(Task old:row.matches){
            if(row.kind==NoticeReview.Kind.ADD && NoticeReview.same(t,old))continue;
            a.gap(card,8);
            String prior=old.course+" · "+old.title+"\n原期限 "+old.due.replace('T',' ');
            TextView update=a.button("核对已有任务\n"+prior,a.LIGHT,a.BLUE,null);
            update.setOnClickListener(v->compare(row,old,prior,card));
            card.addView(update);
        }
        a.gap(card,5);
        card.addView(a.button(row.kind==NoticeReview.Kind.ADD && row.matches.isEmpty()?"核对并添加":"另建作业",
            a.PAPER,a.BLUE,v->a.editor(null,new DeepSeek.Draft(t,row.evidence),()->finish(row,card))));
    }
    private void finish(NoticeReview.Entry row,LinearLayout card){
        checks.remove(row);card.removeAllViews();
        card.addView(a.text("✓ 已处理 · "+row.task.course+" "+row.task.title,14,a.TEAL,true));
    }
    private void compare(NoticeReview.Entry row,Task prior,String label,LinearLayout card){
        Task old=a.store.find(prior.id);
        if(old==null || old.done || !NoticeReview.same(old,prior)){
            a.toast("任务已变化，请重新核对通知");return;
        }
        boolean cancel=row.kind==NoticeReview.Kind.CANCEL;
        String change=cancel?"确认删除会移除本项及专注记录、停止重复并撤回提醒。":
            row.kind==NoticeReview.Kind.DETAILS?"核对提交要求，保留原期限。":
            row.task.due.isEmpty()?"新期限不明确，请手动选择。":"新期限 "+row.task.due.replace('T',' ');
        if(NoticeReview.contradictory(old,row))change+="\n原期限或改期方向与通知不符，请手动选择。";
        new AlertDialog.Builder(a).setTitle(cancel?"核对取消通知":"核对通知变更")
            .setMessage(label+"\n"+change+"\n\n通知依据\n"+row.evidence)
            .setNegativeButton("忽略",null).setPositiveButton(cancel?"确认删除":"检查并修改",(d,w)->{
                if(cancel){
                    a.store.delete(old);a.changed(old.id);finish(row,card);
                }else{
                    Task proposed=NoticeReview.proposal(old,row);
                    a.editor(old,new DeepSeek.Draft(proposed,row.evidence),()->finish(row,card));
                }
            }).show();
    }
}
