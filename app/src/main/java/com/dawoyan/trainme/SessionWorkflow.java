package com.dawoyan.trainme;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.view.Gravity;
import android.widget.*;
import org.json.*;
import java.text.SimpleDateFormat;
import java.util.*;

final class SessionWorkflow {
    final MainActivity a;
    SessionWorkflow(MainActivity activity){a=activity;}
    JSONArray plan(){try{return new JSONArray(a.prefs.getString("session_plan","[]"));}catch(Exception e){return new JSONArray();}}
    void savePlan(JSONArray p){a.prefs.edit().putString("session_plan",p.toString()).apply();}
    void initialize(JSONObject appointment){if(appointment!=null&&appointment.optJSONArray("plan")!=null)a.prefs.edit().putString("session_plan",appointment.optJSONArray("plan").toString()).apply();}
    void addExercise(){a.page(a.t("Add exercise to this training","Добавить упражнение в тренировку"));a.backTo=a::session;a.secondary(a.t("🏋 Full body","🏋 Всё тело"),a.screens::fullBody);for(ExerciseCatalog.Group g:ExerciseCatalog.GROUPS)a.secondary(g.title(a.ru),()->chooseGroup(g.id));a.back();}
    void addToPlan(String name,String group){try{JSONArray p=plan();JSONObject x=new JSONObject();x.put("name",name);x.put("group",group);x.put("done",false);p.put(x);savePlan(p);a.session();}catch(Exception ignored){}}
    void chooseGroup(String group){a.page(ExerciseCatalog.group(group).title(a.ru));a.backTo=this::addExercise;a.secondary(a.t("Add new exercise","Добавить новое упражнение"),()->a.customEditor.quickAdd(group,x->addToPlan(x.optString("name"),group)));for(ExerciseCatalog.Exercise e:ExerciseCatalog.inGroup(group))a.exerciseSecondary(e.en,ExerciseCatalog.display(e.en,a.ru),()->addToPlan(e.en,group));JSONArray custom=a.customEditor.all();for(int i=0;i<custom.length();i++){JSONObject x=custom.optJSONObject(i);if(x==null||!group.equals(x.optString("group"))||ExerciseCatalog.find(x.optString("name"))!=null)continue;String name=x.optString("name");a.exerciseSecondary(name,name,()->addToPlan(name,group));}a.back();}
    void markDone(String name){JSONArray p=plan();for(int i=0;i<p.length();i++){JSONObject o=p.optJSONObject(i);if(o!=null&&!o.optBoolean("done")&&name.equals(o.optString("name"))){try{o.put("done",true);savePlan(p);}catch(Exception ignored){}return;}}}
    void show(){
        boolean started=a.prefs.getLong("session_start",0)>0;
        if(a.free.on()){a.free.show();return;}
        a.page("");a.own();a.backTo=a::mainMenu;
        if(!started){a.text(a.t("Review today’s plan, then start the training and warm-up.","Проверьте план на сегодня, затем начните тренировку и разминку."));a.button(a.t("Start training & warm-up","Начать тренировку и разминку"),a::startTraining);}
        boolean paused=a.prefs.getBoolean("session_paused",false);
        if(started)a.secondary(paused?a.t("Resume training","Продолжить тренировку"):a.t("Pause training","Приостановить тренировку"),()->{a.prefs.edit().putBoolean("session_paused",!paused).apply();if(!paused)a.pauseExercise();a.session();});
        if(started)a.secondary(a.t("Warm-up · ","Разминка · ")+(a.prefs.getString("warmup_minutes","").isEmpty()?a.t("add minutes","указать минуты"):a.prefs.getString("warmup_minutes","")+a.t(" min"," мин")),a::warmup);
        if(paused)a.text(a.t("Training paused. It still finishes automatically two hours after the start.","Тренировка на паузе. Она всё равно завершится автоматически через два часа после начала."));
        JSONArray p=plan();a.text(a.t("Training plan","План тренировки"));
        LinearLayout list=new LinearLayout(a);list.setOrientation(LinearLayout.VERTICAL);a.root.addView(list);
        for(int i=0;i<p.length();i++){JSONObject x=p.optJSONObject(i);if(x==null)continue;String name=x.optString("name");boolean done=x.optBoolean("done");LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);row.setBackground(a.shape(0xfff4ebcf,12));row.setTag(x);TextView label=new TextView(a);a.exerciseIcon(label,name);String detail="";java.util.List<TrainingStats.Day> history=TrainingStats.days(a.entries,name,a.prefs.getBoolean("lb",false));if(!history.isEmpty()){TrainingStats.Day last=history.get(history.size()-1),best=TrainingStats.best(history);detail="\n"+a.t("Last ","Последний ")+a.screens.weight(last.working)+" · "+a.t("Best ","Лучший ")+(best==null?"—":a.screens.weight(best.top));}label.setText((done?"☑ ":"☐ ")+ExerciseCatalog.display(name,a.ru)+detail);label.setTextSize(16);label.setTextColor(0xff171717);label.setPadding(a.dp(12),a.dp(10),a.dp(8),a.dp(10));row.addView(label,new LinearLayout.LayoutParams(0,-2,1));TextView handle=new TextView(a);handle.setText("☰");handle.setTextSize(24);handle.setGravity(Gravity.CENTER);handle.setContentDescription(a.t("Hold to rearrange","Удерживайте для изменения порядка"));row.addView(handle,new LinearLayout.LayoutParams(a.dp(48),a.dp(52)));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,a.dp(4),0,a.dp(4));list.addView(row,lp);row.setOnLongClickListener(v->{v.setBackground(a.shape(0xffffd21c,12));v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);boolean ok=v.startDragAndDrop(ClipData.newPlainText("plan",name),new android.view.View.DragShadowBuilder(v),v,0);if(!ok)v.setBackground(a.shape(0xfff4ebcf,12));return ok;});row.setOnClickListener(v->{if(!started){a.toast(a.t("Start training first","Сначала начните тренировку"));return;}if(paused){a.toast(a.t("Resume training first","Сначала продолжите тренировку"));return;}if(done){a.toast(a.t("Exercise already saved","Упражнение уже сохранено"));return;}String active=a.prefs.getString("exercise_active","");if(!active.isEmpty()&&!active.equals(name)){a.toast(a.t("Save the current exercise first","Сначала сохраните текущее упражнение"));return;}if(active.isEmpty())a.startExercise(name);a.screens.exercise(name,a::session);});}
        list.setOnDragListener((view,event)->{switch(event.getAction()){case android.view.DragEvent.ACTION_DRAG_STARTED:return event.getLocalState() instanceof android.view.View&&list.indexOfChild((android.view.View)event.getLocalState())>=0;case android.view.DragEvent.ACTION_DRAG_LOCATION:android.view.View moving=(android.view.View)event.getLocalState();int from=list.indexOfChild(moving),target=list.getChildCount()-1;for(int i=0;i<list.getChildCount();i++){android.view.View child=list.getChildAt(i);if(event.getY()<child.getTop()+child.getHeight()/2){target=i;break;}}if(from>=0&&target!=from){list.removeView(moving);list.addView(moving,target);}return true;case android.view.DragEvent.ACTION_DROP:JSONArray ordered=new JSONArray();for(int i=0;i<list.getChildCount();i++)ordered.put(list.getChildAt(i).getTag());savePlan(ordered);return true;case android.view.DragEvent.ACTION_DRAG_ENDED:if(event.getLocalState() instanceof android.view.View)((android.view.View)event.getLocalState()).setBackground(a.shape(0xfff4ebcf,12));if(!event.getResult())show();return true;default:return true;}});
        String active=a.prefs.getString("exercise_active","");if(!active.isEmpty())a.exerciseSecondary(active,a.t("Continue ","Продолжить: ")+ExerciseCatalog.display(active,a.ru),()->a.screens.exercise(active,a::session));
        a.secondary(a.t("Add exercise / extra workout","Добавить упражнение / дополнительное"),this::addExercise);
        if(started)a.secondary(a.t("Choose muscle group now","Выбрать группу мышц"),a.screens::body);
        LinkedHashSet<String> groups=new LinkedHashSet<>();for(int i=0;i<p.length();i++){JSONObject x=p.optJSONObject(i);if(x!=null&&!x.optString("group").isEmpty())groups.add(x.optString("group"));}
        for(String group:groups){a.text(ExerciseCatalog.group(group).title(a.ru)+" · "+a.t("Previous results","Прошлые результаты"));for(String name:TrainingStats.logged(a.entries,group)){java.util.List<TrainingStats.Day> days=TrainingStats.days(a.entries,name,a.prefs.getBoolean("lb",false));if(days.isEmpty())continue;TrainingStats.Day last=days.get(days.size()-1),best=TrainingStats.best(days);a.exerciseText(name,ExerciseCatalog.display(name,a.ru)+" · "+a.t("working ","рабочий ")+a.screens.weight(last.working)+" · "+a.t("best ","лучший ")+(best==null?"—":a.screens.weight(best.top)));}}
        a.secondary(a.t("Client statistics","Статистика клиента"),a.screens::statistics);
        if(!a.traineeId.isEmpty())a.secondary(a.t("Share client schedule as JPEG","Поделиться расписанием клиента"),()->a.calendar.shareSchedule(a.traineeId));
        if(!a.traineeId.isEmpty())a.secondary(a.t("Add trainings","Добавить тренировки"),()->a.calendar.addForClient(a.traineeId));
        if(started)a.button(a.t("Finish training","Завершить тренировку"),this::evaluate);
    }
    void evaluate(){
        a.page(a.t("Evaluate training","Оценка тренировки"));a.backTo=a::session;
        a.text(a.t("Rate this training (optional)","Оцените тренировку (необязательно)"));
        LinearLayout stars=new LinearLayout(a);stars.setGravity(Gravity.CENTER_VERTICAL);a.root.addView(stars);final int[] rating={0};
        TextView[] icons=new TextView[5];for(int i=0;i<5;i++){final int score=i+1;TextView star=new TextView(a);icons[i]=star;star.setText("☆");star.setTextSize(36);star.setTextColor(0xff8a6900);star.setGravity(Gravity.CENTER);star.setContentDescription(a.t("Rate ","Оценка ")+score+a.t(" out of 5"," из 5"));stars.addView(star,new LinearLayout.LayoutParams(0,a.dp(56),1));star.setOnClickListener(v->{rating[0]=rating[0]==score?0:score;for(int j=0;j<5;j++)icons[j].setText(j<rating[0]?"★":"☆");});}
        a.button(a.t("Save and see today’s results","Сохранить и посмотреть итоги"),()->{if(!a.prefs.getString("exercise_active","").isEmpty()){a.toast(a.t("Save the current exercise first","Сначала сохраните текущее упражнение"));return;}a.prefs.edit().putInt("rating_training",rating[0]).remove("rating_readiness").remove("rating_mood").remove("rating_strength").apply();a.finishSession();});a.back();
    }
    void report(long start,JSONObject session){a.page(a.t("Today’s training results","Итоги тренировки"));a.own();Runnable close=a.traineeId.isEmpty()?a::home:a::traineeChooser;a.backTo=close;a.text((a.traineeId.isEmpty()?"":a.traineeName(a.traineeId)+" · ")+new SimpleDateFormat("d MMM yyyy HH:mm",a.ru?new Locale("ru"):Locale.getDefault()).format(new Date(start)));a.text(a.t("Duration: ","Длительность: ")+session.optLong("duration_seconds")/60+a.t(" min"," мин"));if(session.optBoolean("auto_end"))a.text(a.t("Finished automatically after two hours.","Завершена автоматически через два часа."));String unsaved=session.optString("unsaved_exercise");if(!unsaved.isEmpty())a.text(a.t("⚠ Exercise not saved: ","⚠ Не сохранено упражнение: ")+ExerciseCatalog.display(unsaved,a.ru)).setTextColor(0xffc62828);String[] keys={"training","readiness","mood","strength"};String[] labels=a.ru?new String[]{"Тренировка","Готовность","Настроение","Сила"}:new String[]{"Training","Readiness","Mood","Strength"};for(int i=0;i<keys.length;i++)if(session.optInt("rating_"+keys[i])>0)a.text(labels[i]+": "+session.optInt("rating_"+keys[i])+" / 5 ★");for(int i=0;i<a.entries.length();i++){JSONObject x=a.entries.optJSONObject(i);if(x==null||!"strength".equals(x.optString("type")))continue;long when=x.optLong("start_millis",0);if(when>=start&&when<=session.optLong("end_millis"))a.exerciseText(x.optString("name"),ExerciseCatalog.display(x.optString("name"),a.ru)+" · "+(x.has("set_list")?a.screens.sets(x):x.optString("sets")+" × "+x.optString("reps")+" · "+x.optString("weight")+" "+x.optString("unit"))+" · "+new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date(x.optLong("start_millis")))+"–"+new SimpleDateFormat("HH:mm",Locale.getDefault()).format(new Date(x.optLong("end_millis"))));}JSONObject client=a.person(a.traineeId);if(client!=null&&client.has("remaining")){int left=client.optInt("remaining");android.widget.TextView r=a.text(a.t("Remaining trainings: ","Осталось тренировок: ")+(session.has("remaining_before")?session.optInt("remaining_before")+" → ":"")+left);r.setTextSize(18);r.setTypeface(null,1);if(left==0){a.text(a.t("⚠ The package is used up — time to renew.","⚠ Пакет закончился — пора продлить.")).setTextColor(0xffc62828);}else if(left==1)a.text(a.t("⚠ One training left in the package.","⚠ В пакете осталась одна тренировка.")).setTextColor(0xffc62828);}else if(client!=null){a.text(a.t("Remaining trainings are not set for this client, so nothing was counted.","Для клиента не указан остаток тренировок, поэтому ничего не списано."));String cid=a.traineeId;a.secondary(a.t("Set the training package…","Указать пакет тренировок…"),()->a.renameTrainee(cid));}a.button(a.t("Close","Закрыть"),close);a.back();}
    static PendingIntent alarm(Context c,String id){return PendingIntent.getBroadcast(c,0,new Intent(c,SessionReminderReceiver.class).setData(Uri.parse("gym-session://"+id)),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    /** A training never runs longer than this: it is saved and closed automatically. */
    static final long LIMIT=2*60*60*1000L;
    static void schedule(Context c,String id,long start){PendingIntent pi=alarm(c,id);((AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).cancel(pi);TrainerCalendar.setAlarm(c,Math.max(start+LIMIT,System.currentTimeMillis()+1000),pi);}
    static void cancel(Context c,String id){((AlarmManager)c.getSystemService(Context.ALARM_SERVICE)).cancel(alarm(c,id));}
    static SharedPreferences store(Context c,String id){return c.getSharedPreferences(id.isEmpty()?"train":"trainee_"+id,0);}
    static boolean russian(Context c){return c.getSharedPreferences("train",0).getBoolean("ru",Locale.getDefault().getLanguage().equals("ru"));}
    /** Every running client training: ends the overdue ones, sets the alarm for the others. Also run when the app opens, in case the phone dropped an alarm. */
    static void restore(Context c){try{JSONArray clients=new JSONArray(c.getSharedPreferences("train",0).getString("trainees","[]"));for(int i=0;i<clients.length();i++){JSONObject client=clients.optJSONObject(i);if(client!=null)autoFinish(c,client.optString("id"));}}catch(Exception ignored){}}
    /** Two hours passed: saves the training as ending at the limit and notifies the trainer. Earlier than that: only sets the alarm. */
    static void autoFinish(Context c,String id){
        if(id==null||id.isEmpty())return;
        long start=store(c,id).getLong("session_start",0);if(start<=0)return;
        if(start+LIMIT>System.currentTimeMillis()){schedule(c,id,start);return;}
        try{
            JSONObject session=finish(c,id,new JSONArray(store(c,id).getString("entries","[]")),start+LIMIT,true);
            notifyFinished(c,id,session);
            MainActivity open=MainActivity.live.get();
            if(open!=null&&!open.isFinishing()&&!open.isDestroyed()&&id.equals(open.traineeId)){open.loadTrainee(id);open.workflow.report(start,session);}
        }catch(Exception e){store(c,id).edit().putString("debug_event","Automatic finish failed: "+e.getClass().getSimpleName()).apply();}
    }
    /** Saves the running training of [id] into [entries], counts it in the package and clears the running state. */
    static JSONObject finish(Context c,String id,JSONArray entries,long endAt,boolean auto)throws JSONException{
        SharedPreferences prefs=store(c,id),master=c.getSharedPreferences("train",0);long start=prefs.getLong("session_start",0);
        JSONObject o=new JSONObject();o.put("type","session");o.put("start_millis",start);o.put("end_millis",endAt);o.put("name",russian(c)?"Тренировка":"Workout");
        o.put("date",new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US).format(new Date(start)));o.put("duration_seconds",Math.max(0,(endAt-start)/1000));
        o.put("intensity",prefs.getString("session_intensity","Moderate"));o.put("goal",prefs.getString("today_goal",""));
        for(String k:new String[]{"training","readiness","mood","strength"})o.put("rating_"+k,prefs.getInt("rating_"+k,0));
        if(id.isEmpty()&&prefs.getBoolean("free_training",false)){o.put("free",true);o.put("name",russian(c)?"Свободная тренировка":"Free training");}
        if(auto){o.put("auto_end",true);String active=prefs.getString("exercise_active","");if(!active.isEmpty())o.put("unsaved_exercise",active);}
        String event=auto?"Workout finished automatically after 2 h":"Workout finished and saved";
        if(!id.isEmpty()){JSONArray people;try{people=new JSONArray(master.getString("trainees","[]"));}catch(JSONException e){people=new JSONArray();}
            for(int i=0;i<people.length();i++){JSONObject client=people.optJSONObject(i);if(client==null||!id.equals(client.optString("id")))continue;
                int before=client.has("remaining")?client.optInt("remaining"):client.has("purchased")?client.optInt("purchased"):-1;
                if(before>=0){client.put("remaining",Math.max(0,before-1));o.put("remaining_before",before);if(before<=1)client.put("last_training_date",new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date()));event+="; remaining "+before+" -> "+Math.max(0,before-1);}
                client.put("done_count",client.optInt("done_count")+1);}
            master.edit().putString("trainees",people.toString()).apply();}
        entries.put(o);TrainerCalendar.complete(c,prefs.getString("appointment_id",""));cancel(c,id);
        SharedPreferences.Editor edit=prefs.edit().putString("entries",entries.toString()).putString("debug_event",event);
        for(String k:new String[]{"plan_initialized","session_plan","session_paused","rating_training","rating_readiness","rating_mood","rating_strength","appointment_id","session_start","today_goal","session_intensity","warmup_minutes","warmup_date","rest_start","rest_elapsed","exercise_active","exercise_elapsed","exercise_running_since","exercise_started_at","free_training","free_exercise"})edit.remove(k);
        edit.apply();return o;
    }
    static void notifyFinished(Context c,String id,JSONObject session){
        boolean ru=russian(c);String name="";try{JSONArray people=new JSONArray(c.getSharedPreferences("train",0).getString("trainees","[]"));for(int i=0;i<people.length();i++){JSONObject p=people.optJSONObject(i);if(p!=null&&id.equals(p.optString("id")))name=p.optString("name");}}catch(Exception ignored){}
        SimpleDateFormat hm=new SimpleDateFormat("HH:mm",Locale.getDefault());long start=session.optLong("start_millis");
        String text=hm.format(new Date(start))+"–"+hm.format(new Date(session.optLong("end_millis")))+" · "+(ru?"сохранена":"saved"),unsaved=session.optString("unsaved_exercise");
        if(!unsaved.isEmpty())text+="\n"+(ru?"Не сохранено упражнение: ":"Exercise not saved: ")+ExerciseCatalog.display(unsaved,ru);
        NotificationManager n=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);NotificationChannel channel=new NotificationChannel("session_limit",ru?"Автозавершение тренировки":"Training finished automatically",NotificationManager.IMPORTANCE_HIGH);channel.enableVibration(true);n.createNotificationChannel(channel);
        Intent open=new Intent(c,MainActivity.class).putExtra("session_client",id).putExtra("session_report",start).setData(Uri.parse("gym-session-open://"+id));
        Notification msg=new Notification.Builder(c,"session_limit").setSmallIcon(android.R.drawable.ic_menu_recent_history).setContentTitle(name+" · "+(ru?"тренировка завершена (2 ч)":"training finished (2 h)")).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE)).setAutoCancel(true).build();
        try{n.notify(id.hashCode()^0x42ab,msg);}catch(SecurityException ignored){}
    }
    /** Opens the results of the training that began at [start], from the notification. False if it is not found. */
    boolean openReport(String id,long start){
        if(start<=0||a.person(id)==null)return false;a.trainerUi=false;a.loadTrainee(id);
        for(int i=a.entries.length()-1;i>=0;i--){JSONObject o=a.entries.optJSONObject(i);if(o!=null&&"session".equals(o.optString("type"))&&o.optLong("start_millis")==start){report(start,o);return true;}}
        return false;
    }
}
