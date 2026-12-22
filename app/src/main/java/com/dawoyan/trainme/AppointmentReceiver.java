package com.dawoyan.trainme;

import android.app.*;
import android.content.*;
import android.net.Uri;
import org.json.JSONObject;

public class AppointmentReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent){
        String action=intent.getAction();
        if(Intent.ACTION_BOOT_COMPLETED.equals(action)||Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)){TrainerCalendar.restore(c);SessionWorkflow.restore(c);return;}
        Uri data=intent.getData();if(data==null)return;String id=data.getLastPathSegment();int before=0;try{String b=data.getQueryParameter("before");if(b!=null)before=Integer.parseInt(b);}catch(Exception ignored){}final int beforeMin=before;JSONObject appointment=TrainerCalendar.find(c,id);if(appointment==null||appointment.optBoolean("completed")||appointment.optBoolean("cancelled")||appointment.optLong("start")+appointment.optLong("duration",60)*60000L<System.currentTimeMillis())return;
        boolean ru=c.getSharedPreferences("train",0).getBoolean("ru",false);String name=ru?"Клиент":"Client";try{org.json.JSONArray people=new org.json.JSONArray(c.getSharedPreferences("train",0).getString("trainees","[]"));for(int j=0;j<people.length();j++){JSONObject p=people.optJSONObject(j);if(p!=null&&p.optString("id").equals(appointment.optString("client"))){name=p.optString("name");break;}}}catch(Exception ignored){}
        NotificationManager manager=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);manager.createNotificationChannel(new NotificationChannel("appointments","Trainings",NotificationManager.IMPORTANCE_DEFAULT));
        Intent open=new Intent(c,MainActivity.class).putExtra("calendar_date",appointment.optLong("start")).setData(Uri.parse("gym-appointment://open/"+id));PendingIntent content=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        String time=new java.text.SimpleDateFormat("HH:mm",java.util.Locale.getDefault()).format(new java.util.Date(appointment.optLong("start")));
        Notification notification=new Notification.Builder(c,"appointments").setSmallIcon(android.R.drawable.ic_menu_my_calendar).setContentTitle(ru?"Тренировка с клиентом":"Client training").setContentText(name+" · "+time+(before>0?(ru?" · через ":" · in ")+(before>=60?before/60+(ru?" ч":" h"):before+(ru?" мин":" min"))+(ru?" · вне рабочего времени":" · outside working hours"):"")).setContentIntent(content).setAutoCancel(true).build();try{manager.notify((id+before).hashCode(),notification);}catch(SecurityException ignored){}
    }
}
