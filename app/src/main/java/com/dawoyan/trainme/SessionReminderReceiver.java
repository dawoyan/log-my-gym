package com.dawoyan.trainme;
import android.content.*;
/** Two hours after a client training started: finishes it and notifies the trainer. */
public class SessionReminderReceiver extends BroadcastReceiver {
 public void onReceive(Context c,Intent intent){if(intent.getData()!=null)SessionWorkflow.autoFinish(c,intent.getData().getHost());}
}
