package com.dawoyan.trainme;
import android.app.*; import android.content.*; import android.os.Build;
public class ReminderReceiver extends BroadcastReceiver {
 public void onReceive(Context c, Intent i) {
  NotificationManager m=(NotificationManager)c.getSystemService(Context.NOTIFICATION_SERVICE);
  m.createNotificationChannel(new NotificationChannel("reminders","Workout reminders",NotificationManager.IMPORTANCE_DEFAULT));
  boolean ru=c.getSharedPreferences("train",0).getBoolean("ru",false);
  Intent open=new Intent(c,MainActivity.class); open.putExtra("daily",true);
  PendingIntent p=PendingIntent.getActivity(c,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification n=new Notification.Builder(c,"reminders").setSmallIcon(android.R.drawable.ic_menu_my_calendar).setContentTitle("Log My Gym").setContentText(ru?"Введите калории, сожжённые сегодня":"Enter today's calories burned").setContentIntent(p).setAutoCancel(true).build();
  try { m.notify(1,n); } catch (SecurityException ignored) {}
 }
}
