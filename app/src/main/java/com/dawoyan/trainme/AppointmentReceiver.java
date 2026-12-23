package com.dawoyan.trainme;

import android.app.*;
import android.content.*;
import android.net.Uri;
import org.json.JSONObject;

public class AppointmentReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent){
        String action=intent.getAction();
        if(Intent.ACTION_BOOT_COMPLETED.equals(action)||Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)){TrainerCalendar.restore(c);SessionWorkflow.restore(c);return;}
        if("com.dawoyan.trainme.MORNING".equals(action)){morning(c,false);GymPlace.scheduleMorning(c);return;}
        Uri data=intent.getData();if(data==null)return;String id=data.getLastPathSegment();int before=0,away=0;try{String b=data.getQueryParameter("before");if(b!=null)before=Integer.parseInt(b);String w=data.getQueryParameter("away");if(w!=null)away=Integer.parseInt(w);}catch(Exception ignored){}
        if(away>0){JSONObject check=TrainerCalendar.find(c,id);if(check==null||check.optBoolean("completed")||check.optBoolean("cancelled"))return;final int awayMin=away;final PendingResult pending=goAsync();GymPlace.current(c,8000,l->{try{float d=GymPlace.distance(c,l);if(d<0||d>GymPlace.radius(c))notifyTraining(c,id,awayMin,true,d);}finally{pending.finish();}});return;}
        notifyTraining(c,id,before,false,-1);
    }
    static String clientName(Context c,JSONObject appointment,boolean ru){String name=ru?"Клиент":"Client";try{org.json.JSONArray people=new org.json.JSONArray(c.getSharedPreferences("train",0).getString("trainees","[]"));for(int j=0;j<people.length();j++){JSONObject p=people.optJSONObject(j);if(p!=null&&p.optString("id").equals(appointment.optString("client"))){name=p.optString("name");break;}}}catch(Exception ignored){}return name;}
    static String clientPhone(Context c,JSONObject appointment){try{org.json.JSONArray people=new org.json.JSONArray(c.getSharedPreferences("train",0).getString("trainees","[]"));for(int j=0;j<people.length();j++){JSONObject p=people.optJSONObject(j);if(p!=null&&p.optString("id").equals(appointment.optString("client")))return p.optString("phone","").trim();}}catch(Exception ignored){}return "";}
    /** [away]: the trainer is not at the gym — loud, with Call. [metres] distance from the gym, -1 unknown. */
    static void notifyTraining(Context c,String id,int before,boolean away,float metres){
        final int beforeMin=before;JSONObject appointment=TrainerCalendar.find(c,id);if(appointment==null||appointment.optBoolean("completed")||appointment.optBoolean("cancelled")||appointment.optLong("start")+appointment.optLong("duration",60)*60000L<System.currentTimeMillis())return;
        boolean ru=c.getSharedPreferences("train",0).getBoolean("ru",false);String name=clientName(c,appointment,ru);
        NotificationManager manager=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);manager.createNotificationChannel(new NotificationChannel("appointments","Trainings",NotificationManager.IMPORTANCE_DEFAULT));
        Intent open=new Intent(c,MainActivity.class).putExtra("calendar_date",appointment.optLong("start")).setData(Uri.parse("gym-appointment://open/"+id));PendingIntent content=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        String time=new java.text.SimpleDateFormat("HH:mm",java.util.Locale.getDefault()).format(new java.util.Date(appointment.optLong("start")));
        String inText=before>0?(ru?" · через ":" · in ")+(before>=60?before/60+(ru?" ч":" h"):before+(ru?" мин":" min")):"";
        boolean outside=!away&&before==120;
        String text=name+" · "+time+inText+(outside?(ru?" · вне рабочего времени":" · outside working hours"):"");
        Notification.Builder b=new Notification.Builder(c,away?GymPlace.urgentChannel(c):"appointments").setSmallIcon(android.R.drawable.ic_menu_my_calendar).setContentIntent(content).setAutoCancel(true);
        if(away){String where=metres<0?(ru?"Местоположение неизвестно":"Location unknown"):(ru?"Вы не в зале — ":"You are not at the gym — ")+(metres>=1000?String.format(java.util.Locale.US,"%.1f km",metres/1000):Math.round(metres)+" m")+(ru?" от него":" away");
            b.setContentTitle((ru?"Тренировка через ":"Training in ")+(before>=60?before/60+(ru?" ч":" h"):before+(ru?" мин":" min"))+" · "+name).setContentText(time+" · "+where).setStyle(new Notification.BigTextStyle().bigText(time+" · "+name+"\n"+where+"\n"+(ru?"Успейте приехать или позвоните клиенту, чтобы отменить.":"Leave in time, or call the client to cancel."))).setCategory(Notification.CATEGORY_REMINDER).setPriority(Notification.PRIORITY_HIGH);
            String phone=clientPhone(c,appointment);if(!phone.isEmpty()){PendingIntent call=PendingIntent.getActivity(c,(id+"call").hashCode(),new Intent(Intent.ACTION_DIAL,Uri.parse("tel:"+Uri.encode(phone))),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);b.addAction(new Notification.Action.Builder(null,ru?"📞 Позвонить":"📞 Call",call).build());}
        }else b.setContentTitle(ru?"Тренировка с клиентом":"Client training").setContentText(text);
        try{manager.notify((id+(away?"away":"")+before).hashCode(),b.build());}catch(SecurityException ignored){}
    }
    /** The day's plan: count, first and last training, each by time. [force]: also on a day off. */
    static void morning(Context c,boolean force){
        java.util.Calendar day=java.util.Calendar.getInstance();if(!force&&!GymPlace.workingDay(c,day))return;
        boolean ru=c.getSharedPreferences("train",0).getBoolean("ru",false);
        java.util.ArrayList<JSONObject> today=new java.util.ArrayList<>();org.json.JSONArray all=TrainerCalendar.appointments(c);for(int i=0;i<all.length();i++){JSONObject o=all.optJSONObject(i);if(o==null||o.optBoolean("cancelled"))continue;java.util.Calendar s=java.util.Calendar.getInstance();s.setTimeInMillis(o.optLong("start"));if(s.get(java.util.Calendar.YEAR)==day.get(java.util.Calendar.YEAR)&&s.get(java.util.Calendar.DAY_OF_YEAR)==day.get(java.util.Calendar.DAY_OF_YEAR))today.add(o);}
        today.sort((x,y)->Long.compare(x.optLong("start"),y.optLong("start")));
        java.text.SimpleDateFormat hm=new java.text.SimpleDateFormat("HH:mm",java.util.Locale.getDefault());
        String title,summary;Notification.InboxStyle inbox=new Notification.InboxStyle();
        if(today.isEmpty()){title=ru?"Сегодня тренировок нет":"No trainings today";summary=ru?"День свободен":"Your day is free";}
        else{JSONObject first=today.get(0),last=today.get(today.size()-1);long end=last.optLong("start")+last.optLong("duration",60)*60000L;int n=today.size();
            title=ru?"Сегодня "+n+" "+(n%10==1&&n%100!=11?"тренировка":n%10>=2&&n%10<=4&&(n%100<10||n%100>=20)?"тренировки":"тренировок"):"Today: "+n+(n==1?" training":" trainings");
            summary=(ru?"Первый ":"First ")+hm.format(new java.util.Date(first.optLong("start")))+(ru?" · последний до ":" · last ends ")+hm.format(new java.util.Date(end));
            inbox.setBigContentTitle(title+" · "+hm.format(new java.util.Date(first.optLong("start")))+"–"+hm.format(new java.util.Date(end)));
            for(JSONObject o:today)inbox.addLine(hm.format(new java.util.Date(o.optLong("start")))+"  "+clientName(c,o,ru)+(o.optBoolean("completed")?" ✓":""));inbox.setSummaryText(summary);}
        NotificationManager manager=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);manager.createNotificationChannel(new NotificationChannel("morning_plan",ru?"План на день":"Plan of the day",NotificationManager.IMPORTANCE_DEFAULT));
        Intent open=new Intent(c,MainActivity.class).putExtra("calendar_date",System.currentTimeMillis()).setData(Uri.parse("gym-appointment://morning-open"));PendingIntent content=PendingIntent.getActivity(c,1,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=new Notification.Builder(c,"morning_plan").setSmallIcon(android.R.drawable.ic_menu_my_calendar).setContentTitle(title).setContentText(summary).setContentIntent(content).setAutoCancel(true);if(!today.isEmpty())b.setStyle(inbox);
        try{manager.notify(4242,b.build());}catch(SecurityException ignored){}
    }
}
