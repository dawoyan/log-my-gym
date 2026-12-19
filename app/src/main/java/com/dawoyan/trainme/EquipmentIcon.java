package com.dawoyan.trainme;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.view.View;
import java.util.Locale;

/** Simple original equipment pictograms, selected from a small, editable set. */
final class EquipmentIcon extends View {
    static final String[] TYPES={"machine","barbell","dumbbell","cable","bench","bodyweight","kettlebell","smith","legpress","legcurl","legextension","chestpress","latpulldown","rowmachine","shoulderpress","pecdeck","pullup","dip","band","ball","mat","abwheel","step","treadmill"};
    static final String[] NAMES={"Machine","Barbell","Dumbbell","Cable machine","Bench","Bodyweight","Kettlebell","Smith machine","Leg press","Leg curl","Leg extension","Chest press","Lat pulldown","Row machine","Shoulder press","Pec deck","Pull-up bar","Dip station","Resistance band","Exercise ball","Mat","Ab wheel","Step platform","Treadmill"};
    static final String[] NAMES_RU={"Тренажёр","Штанга","Гантель","Блочный тренажёр","Скамья","Свой вес","Гиря","Тренажёр Смита","Жим ногами","Сгибание ног","Разгибание ног","Жим от груди","Верхний блок","Гребной тренажёр","Жим плечами","Бабочка","Турник","Брусья","Резинка","Гимнастический мяч","Коврик","Ролик для пресса","Степ-платформа","Беговая дорожка"};
    private final String type;
    EquipmentIcon(Context context,String type){super(context);this.type=type;}
    static String infer(String s){s=s.toLowerCase(Locale.ROOT);if(s.contains("kettlebell")||s.contains("гир"))return "kettlebell";if(s.contains("smith")||s.contains("смит"))return "smith";if(s.contains("leg press")||s.contains("жим ногами"))return "legpress";if(s.contains("leg curl")||s.contains("сгибание ног"))return "legcurl";if(s.contains("leg extension")||s.contains("разгибание ног"))return "legextension";if(s.contains("pec deck")||s.contains("бабочка"))return "pecdeck";if(s.contains("lat pulldown")||s.contains("верхнего блока"))return "latpulldown";if(s.contains("chest press")||s.contains("жим от груди"))return "chestpress";if(s.contains("pull-up")||s.contains("подтягив"))return "pullup";if(s.contains("ab wheel")||s.contains("ролик для пресса"))return "abwheel";if(s.contains("dumbbell")||s.contains("гантел"))return "dumbbell";if(s.contains("barbell")||s.contains("штанг"))return "barbell";if(s.contains("cable")||s.contains("pulley")||s.contains("блок")||s.contains("кроссовер"))return "cable";if(s.contains("bench")||s.contains("скам"))return "bench";if(s.contains("bodyweight")||s.contains("без оборудования"))return "bodyweight";return "machine";}
    protected void onDraw(Canvas c){super.onDraw(c);float sx=getWidth()/100f,sy=getHeight()/100f;c.save();c.scale(sx,sy);Paint p=new Paint(3);p.setStyle(Paint.Style.FILL);p.setColor(0x18000000);c.drawRoundRect(7,9,96,97,19,19,p);p.setShader(new LinearGradient(0,0,100,100,0xfffff9e9,0xfff1e5c6,Shader.TileMode.CLAMP));c.drawRoundRect(4,4,94,94,18,18,p);p.setShader(null);p.setColor(0x6675694d);c.drawOval(18,80,82,89,p);p.setColor(0xff323e49);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4.5f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
      if(type.equals("barbell")){c.drawLine(8,50,92,50,p);for(int x:new int[]{20,28,72,80})c.drawLine(x,30,x,70,p);}
      else if(type.equals("dumbbell")){c.drawLine(25,75,75,25,p);c.drawLine(15,54,45,84,p);c.drawLine(9,60,39,90,p);c.drawLine(55,16,85,46,p);c.drawLine(61,10,91,40,p);}
      else if(type.equals("bench")){c.drawLine(17,57,77,57,p);c.drawLine(25,57,25,82,p);c.drawLine(68,57,74,82,p);c.drawLine(10,82,90,82,p);c.drawLine(17,49,77,49,p);}
      else if(type.equals("cable")){c.drawLine(20,87,20,14,p);c.drawLine(20,14,74,14,p);c.drawCircle(70,20,6,p);c.drawLine(70,26,70,54,p);c.drawLine(55,54,85,54,p);c.drawRect(9,62,30,86,p);c.drawLine(10,72,30,72,p);}
      else if(type.equals("bodyweight")){c.drawCircle(50,23,8,p);c.drawLine(50,32,50,59,p);c.drawLine(50,40,26,53,p);c.drawLine(50,40,74,53,p);c.drawLine(50,59,32,85,p);c.drawLine(50,59,68,85,p);}
      else if(type.equals("kettlebell")){c.drawCircle(50,61,24,p);c.drawArc(33,12,67,55,190,160,false,p);}
      else if(type.equals("band")){c.drawOval(18,24,82,76,p);c.drawLine(20,37,80,63,p);}
      else if(type.equals("ball")){c.drawCircle(50,50,32,p);c.drawArc(20,32,80,68,10,160,false,p);}
      else if(type.equals("abwheel")){c.drawCircle(50,52,24,p);c.drawCircle(50,52,8,p);c.drawLine(5,52,25,52,p);c.drawLine(75,52,95,52,p);}
      else if(type.equals("mat")){c.drawRoundRect(10,30,90,70,5,5,p);c.drawLine(20,38,80,38,p);}
      else if(type.equals("step")){c.drawRect(12,43,88,60,p);c.drawLine(20,60,20,75,p);c.drawLine(80,60,80,75,p);}
      else if(type.equals("treadmill")){c.drawLine(12,76,85,76,p);c.drawLine(20,69,80,69,p);c.drawLine(65,69,72,22,p);c.drawLine(72,22,87,22,p);c.drawCircle(20,80,4,p);c.drawCircle(80,80,4,p);}
      else if(type.equals("pullup")||type.equals("dip")){c.drawLine(18,85,18,20,p);c.drawLine(82,85,82,20,p);c.drawLine(18,type.equals("pullup")?20:45,82,type.equals("pullup")?20:45,p);}
      else if(type.equals("smith")){c.drawLine(20,85,20,15,p);c.drawLine(80,85,80,15,p);c.drawLine(10,45,90,45,p);c.drawLine(30,34,30,56,p);c.drawLine(70,34,70,56,p);}
      else if(type.equals("legpress")){c.drawLine(15,78,84,78,p);c.drawLine(22,72,54,32,p);c.drawLine(37,78,70,37,p);c.drawLine(54,32,70,37,p);c.drawLine(62,18,82,32,p);c.drawLine(24,68,39,79,p);c.drawLine(18,55,26,68,p);}
      else if(type.equals("legcurl")){c.drawLine(12,79,86,79,p);c.drawLine(28,79,28,52,p);c.drawLine(24,49,62,49,p);c.drawLine(56,49,70,66,p);c.drawCircle(76,68,8,p);c.drawLine(20,35,25,49,p);}
      else if(type.equals("legextension")){c.drawLine(15,80,85,80,p);c.drawLine(29,80,29,48,p);c.drawLine(29,48,57,48,p);c.drawLine(25,45,25,22,p);c.drawLine(57,48,70,64,p);c.drawCircle(76,66,8,p);}
      else if(type.equals("chestpress")){c.drawLine(16,80,84,80,p);c.drawLine(35,80,35,52,p);c.drawLine(35,52,59,52,p);c.drawLine(27,48,27,24,p);c.drawLine(66,19,66,52,p);c.drawLine(66,32,83,38,p);c.drawCircle(47,31,7,p);}
      else if(type.equals("shoulderpress")){c.drawLine(14,80,86,80,p);c.drawLine(48,80,48,50,p);c.drawLine(36,50,60,50,p);c.drawLine(36,50,36,24,p);c.drawLine(18,17,82,17,p);c.drawLine(23,17,23,34,p);c.drawLine(77,17,77,34,p);c.drawCircle(50,30,7,p);}
      else if(type.equals("pecdeck")){c.drawLine(16,80,84,80,p);c.drawLine(49,80,49,55,p);c.drawLine(37,55,62,55,p);c.drawLine(26,17,26,53,p);c.drawLine(74,17,74,53,p);c.drawLine(26,53,39,53,p);c.drawLine(74,53,61,53,p);c.drawCircle(49,32,7,p);}
      else if(type.equals("latpulldown")||type.equals("rowmachine")){c.drawLine(20,82,20,18,p);c.drawLine(20,18,76,18,p);c.drawCircle(70,24,5,p);c.drawLine(70,29,70,48,p);c.drawLine(52,48,85,48,p);c.drawLine(35,65,60,65,p);c.drawLine(45,65,45,82,p);}
      else {c.drawLine(17,85,85,85,p);c.drawLine(28,85,28,19,p);c.drawLine(28,19,72,19,p);c.drawLine(72,19,72,55,p);c.drawRect(63,55,81,81,p);c.drawLine(42,62,62,62,p);c.drawLine(50,62,50,85,p);c.drawLine(16,40,28,40,p);}
      p.setStyle(Paint.Style.FILL);p.setColor(0xffffc928);c.drawRoundRect(19,82,81,86,2,2,p);p.setColor(0xff71808b);c.drawCircle(24,84,2,p);c.drawCircle(76,84,2,p);c.restore();}
}
