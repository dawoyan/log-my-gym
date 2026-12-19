package com.dawoyan.trainme;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.MediaStore;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import androidx.core.content.FileProvider;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.util.ArrayList;
import java.util.UUID;

/** Shared, user-named equipment photos; training entries remain in the selected person's history. */
final class EquipmentScreens {
    final MainActivity a;
    EquipmentScreens(MainActivity a) { this.a = a; }
    JSONArray items() { try { return new JSONArray(a.master.getString("equipment", "[]")); } catch (Exception e) { return new JSONArray(); } }
    void list() {
        a.page(a.t("Training by equipment", "Тренировка на оборудовании"));
        a.backTo = a::session;
        a.text(a.t("Select a saved machine, or photograph one and give it a name.", "Выберите сохранённый тренажёр или сфотографируйте и назовите новый."));
        a.button(a.t("Photograph equipment", "Сфотографировать тренажёр"), this::camera);
        JSONArray all = items();
        if (all.length() == 0) a.text(a.t("No equipment saved yet.", "Сохранённых тренажёров пока нет."));
        for (int i = 0; i < all.length(); i++) {
            JSONObject item = all.optJSONObject(i); if (item == null) continue;
            LinearLayout row = new LinearLayout(a); row.setPadding(a.dp(12),a.dp(8),a.dp(12),a.dp(8)); row.setGravity(android.view.Gravity.CENTER_VERTICAL); row.setBackground(a.shape(0xffffffff,12));
            ImageView photo = new ImageView(a); photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            File image = new File(new File(a.getFilesDir(), "equipment"), item.optString("photo"));
            if (image.isFile()) { BitmapFactory.Options opts = new BitmapFactory.Options(); opts.inSampleSize=8; photo.setImageBitmap(BitmapFactory.decodeFile(image.getPath(),opts)); }
            photo.setContentDescription(a.t("Equipment photo", "Фото оборудования")); row.addView(photo,new LinearLayout.LayoutParams(a.dp(72),a.dp(72)));
            android.widget.TextView label = new android.widget.TextView(a); label.setText(item.optString("name")+"  →"); label.setTextSize(18);label.setTypeface(null,1);label.setTextColor(0xff151515); label.setPadding(a.dp(16),0,0,0);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,a.dp(5),0,a.dp(5));a.root.addView(row,lp);row.setOnClickListener(v->detail(item));
        }
        a.back();
    }
    void camera() {
        try {
            File dir = new File(a.getFilesDir(), "equipment"); if (!dir.exists() && !dir.mkdirs()) throw new Exception("Cannot create photo folder");
            String name = UUID.randomUUID()+".jpg"; File photo = new File(dir,name);
            Uri uri = FileProvider.getUriForFile(a,a.getPackageName()+".equipment.files",photo);
            Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            a.master.edit().putString("pending_equipment_photo",name).apply(); a.startActivityForResult(intent,30);
        } catch (Exception e) { a.event("Equipment camera unavailable: "+e.getClass().getSimpleName()); a.toast(a.t("Could not open camera", "Не удалось открыть камеру")); }
    }
    void captured(boolean success) {
        String name=a.master.getString("pending_equipment_photo", ""); a.master.edit().remove("pending_equipment_photo").apply();
        File photo=new File(new File(a.getFilesDir(),"equipment"),name);
        if (!success || name.isEmpty() || !photo.isFile() || photo.length()==0) { if(!name.isEmpty())photo.delete(); list(); return; }
        namePhoto(name);
    }
    void namePhoto(String filename) {
        a.page(a.t("Name this equipment", "Название тренажёра")); a.backTo=()->{new File(new File(a.getFilesDir(),"equipment"),filename).delete();list();};
        ImageView image=new ImageView(a); image.setAdjustViewBounds(true);image.setMaxHeight(a.dp(240)); BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=4;image.setImageBitmap(BitmapFactory.decodeFile(new File(new File(a.getFilesDir(),"equipment"),filename).getPath(),options));a.root.addView(image,new LinearLayout.LayoutParams(-1,a.dp(220)));
        EditText name=a.field(a.t("Equipment name", "Название тренажёра"),"",false);
        a.button(a.t("Save equipment", "Сохранить тренажёр"),()->{String value=name.getText().toString().trim();if(value.isEmpty()){a.toast(a.t("Enter a name", "Введите название"));return;}try{JSONArray all=items();JSONObject item=new JSONObject();item.put("id",UUID.randomUUID().toString());item.put("name",value);item.put("photo",filename);all.put(item);a.master.edit().putString("equipment",all.toString()).apply();a.event("Equipment saved");detail(item);}catch(Exception e){a.toast(a.t("Could not save equipment", "Не удалось сохранить"));}});a.back();
    }
    void detail(JSONObject item) {
        a.page(item.optString("name"));a.backTo=this::list;
        ImageView photo=new ImageView(a);photo.setAdjustViewBounds(true);BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=4;photo.setImageBitmap(BitmapFactory.decodeFile(new File(new File(a.getFilesDir(),"equipment"),item.optString("photo")).getPath(),options));a.root.addView(photo,new LinearLayout.LayoutParams(-1,a.dp(220)));
        a.text(a.t("Choose the exercise you will perform with this equipment.", "Выберите упражнение для этого тренажёра."));
        a.button(a.t("Choose exercise", "Выбрать упражнение"),()->groups(item));
        if (a.master.getBoolean("ai_enabled",false)) a.secondary(a.t("Ask Gemma for suggestions", "Спросить Gemma об упражнениях"),()->a.askGemma(item.optString("name")));
        a.secondary(a.t("Enter exercise manually", "Ввести упражнение вручную"),()->{a.prefs.edit().putString("selected_equipment_id",item.optString("id")).putString("selected_equipment_name",item.optString("name")).apply();a.scanSuggestion="";a.form("strength",null);a.backTo=()->detail(item);});a.back();
    }
    void groups(JSONObject item) { String[] names=new String[ExerciseCatalog.GROUPS.length];for(int i=0;i<names.length;i++)names[i]=ExerciseCatalog.GROUPS[i].title(a.ru);new AlertDialog.Builder(a).setTitle(a.t("Muscle group", "Группа мышц")).setItems(names,(d,n)->exercises(item,ExerciseCatalog.GROUPS[n].id)).setNegativeButton(a.t("Cancel","Отмена"),null).show(); }
    void exercises(JSONObject item,String group) { java.util.List<ExerciseCatalog.Exercise> list=ExerciseCatalog.inGroup(group);java.util.Collections.sort(list,(x,y)->Integer.compare(a.screens.rating(y.en),a.screens.rating(x.en)));String[] names=new String[list.size()];for(int i=0;i<names.length;i++)names[i]=(a.screens.rating(list.get(i).en)>0?"👍 ":a.screens.rating(list.get(i).en)<0?"👎 ":"")+ExerciseCatalog.display(list.get(i).en,a.ru);android.widget.ArrayAdapter<String> adapter=new android.widget.ArrayAdapter<String>(a,android.R.layout.simple_list_item_1,names){@Override public android.view.View getView(int position,android.view.View convert,android.view.ViewGroup parent){android.widget.TextView view=(android.widget.TextView)super.getView(position,convert,parent);a.exerciseIcon(view,list.get(position).en);return view;}};new AlertDialog.Builder(a).setTitle(a.t("Select exercise", "Выберите упражнение")).setAdapter(adapter,(d,n)->{String active=a.prefs.getString("exercise_active","");String chosen=list.get(n).en;if(!active.isEmpty()&&!active.equals(chosen)){a.toast(a.t("Save your current exercise first", "Сначала сохраните текущее упражнение"));return;}a.prefs.edit().putString("selected_equipment_id",item.optString("id")).putString("selected_equipment_name",item.optString("name")).apply();a.screens.chooseExercise(chosen,group);}).setNegativeButton(a.t("Cancel","Отмена"),null).show(); }
}
