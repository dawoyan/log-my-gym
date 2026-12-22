package com.dawoyan.trainme;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.*;
import java.text.DateFormatSymbols;
import java.util.*;

/** Optional weekly schedule. A day has one same-day working interval. */
final class WorkingHours {
 final MainActivity a;
 WorkingHours(MainActivity a){this.a=a;}
 static String format(int minutes){return String.format(Locale.getDefault(),"%02d:%02d",minutes/60,minutes%60);}
 void show(){a.page(a.t("My calendar","Мой календарь"));a.backTo=a::settingsHub;a.text(a.t("Set working days and hours. Times outside this schedule require confirmation.","Укажите рабочие дни и часы. Записи вне графика требуют подтверждения."));Switch enabled=new Switch(a);enabled.setText(a.t("Use working hours","Учитывать рабочее время"));enabled.setChecked(a.master.getBoolean("working_enabled",false));a.root.addView(enabled);boolean[] days=new boolean[8];int[] from=new int[8],to=new int[8];String[] weekdays=new DateFormatSymbols(a.ru?new Locale("ru"):Locale.getDefault()).getWeekdays();for(int day=1;day<=7;day++){final int d=day;days[d]=a.master.getBoolean("working_day_"+d,d>=2&&d<=6);from[d]=a.master.getInt("working_start_"+d,540);to[d]=a.master.getInt("working_end_"+d,1080);LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);Switch on=new Switch(a);on.setText(weekdays[d]);on.setChecked(days[d]);row.addView(on,new LinearLayout.LayoutParams(0,-2,1));TextView start=new TextView(a),end=new TextView(a);for(TextView t:new TextView[]{start,end}){t.setTextSize(16);t.setPadding(a.dp(8),a.dp(12),a.dp(8),a.dp(12));t.setTextColor(0xff171717);}start.setText(format(from[d]));end.setText(format(to[d]));start.setContentDescription(a.t("From ","С ")+format(from[d]));end.setContentDescription(a.t("To ","До ")+format(to[d]));row.addView(start);row.addView(end);a.root.addView(row);on.setOnCheckedChangeListener((v,value)->{days[d]=value;enabled.setChecked(true);});start.setOnClickListener(v->new TimePickerDialog(a,(p,h,m)->{int candidate=h*60+m;if(candidate>=to[d]){a.toast(a.t("From must be earlier than To","Начало должно быть раньше окончания"));return;}from[d]=candidate;start.setText(format(from[d]));enabled.setChecked(true);},from[d]/60,from[d]%60,true).show());end.setOnClickListener(v->new TimePickerDialog(a,(p,h,m)->{int candidate=h*60+m;if(candidate<=from[d]){a.toast(a.t("To must be later than From","Окончание должно быть позже начала"));return;}to[d]=candidate;end.setText(format(to[d]));enabled.setChecked(true);},to[d]/60,to[d]%60,true).show());}a.button(a.t("Save working hours","Сохранить рабочее время"),()->{for(int d=1;d<=7;d++)if(days[d]&&to[d]<=from[d]){a.toast(a.t("End time must be later than start time.","Время окончания должно быть позже начала."));return;}android.content.SharedPreferences.Editor edit=a.master.edit().putBoolean("working_enabled",enabled.isChecked());for(int d=1;d<=7;d++)edit.putBoolean("working_day_"+d,days[d]).putInt("working_start_"+d,from[d]).putInt("working_end_"+d,to[d]);edit.apply();a.settingsHub();});a.back();}
 boolean outside(Calendar start,int duration){return outside(a,start,duration);}
 /** True when working hours are on and the training is on a day off or not wholly inside that day's hours. */
 static boolean outside(Context c,Calendar start,int duration){SharedPreferences m=c.getSharedPreferences("train",0);if(!m.getBoolean("working_enabled",false))return false;int day=start.get(Calendar.DAY_OF_WEEK),minutes=start.get(Calendar.HOUR_OF_DAY)*60+start.get(Calendar.MINUTE);if(!m.getBoolean("working_day_"+day,day>=2&&day<=6))return true;return minutes<m.getInt("working_start_"+day,540)||minutes+duration>m.getInt("working_end_"+day,1080);}
 /** "Saturday is a day off" or "Monday: working hours 09:00–18:00". */
 String reason(Calendar start){int day=start.get(Calendar.DAY_OF_WEEK);String name=new DateFormatSymbols(a.ru?new Locale("ru"):Locale.getDefault()).getWeekdays()[day];if(!a.master.getBoolean("working_day_"+day,day>=2&&day<=6))return name+a.t(" is your day off."," — ваш выходной.");return name+a.t(": your working hours are ",": ваше рабочее время ")+format(a.master.getInt("working_start_"+day,540))+"–"+format(a.master.getInt("working_end_"+day,1080))+".";}
 /** Asks twice before saving a training outside working days or hours; such trainings get reminders 2 h and 15 min before. */
 void confirmIfOutside(Calendar start,int duration,Runnable save){if(!outside(start,duration)){save.run();return;}
  String when=new java.text.SimpleDateFormat("EEEE d MMMM, HH:mm",a.ru?new Locale("ru"):Locale.getDefault()).format(start.getTime());
  LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(a.dp(20),a.dp(16),a.dp(20),a.dp(8));TextView warning=new TextView(a);warning.setText(a.t("This training is outside your working days or hours.","Эта тренировка вне рабочих дней или часов."));warning.setTextColor(Color.RED);warning.setTextSize(20);warning.setTypeface(null,1);box.addView(warning);TextView detail=new TextView(a);detail.setText(when+"\n"+reason(start));detail.setTextSize(16);detail.setTextColor(0xff171717);detail.setPadding(0,a.dp(8),0,0);box.addView(detail);warning.animate().alpha(.35f).setDuration(300).withEndAction(()->warning.animate().alpha(1f).setDuration(300).start()).start();
  new AlertDialog.Builder(a).setTitle(a.t("1/2 · Outside working hours","1/2 · Вне рабочего времени")).setView(box).setNegativeButton(a.t("Change time","Изменить время"),null)
   .setPositiveButton(a.t("Continue","Продолжить"),(d,w)->new AlertDialog.Builder(a).setTitle(a.t("2/2 · Are you sure?","2/2 · Вы уверены?"))
    .setMessage(a.t("Save the training on ","Сохранить тренировку на ")+when+a.t(" — outside your working time?\n\nYou will get reminders 2 hours and 15 minutes before it."," — вне рабочего времени?\n\nНапоминания придут за 2 часа и за 15 минут."))
    .setNegativeButton(a.t("No, change time","Нет, изменить"),null).setPositiveButton(a.t("Yes, save","Да, сохранить"),(dd,ww)->save.run()).show()).show();}

}
