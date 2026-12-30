package io.github.batlh.gesundheitsbuch;
import android.content.*;
public class RescheduleReceiver extends BroadcastReceiver { public void onReceive(Context c,Intent i){ReminderReceiver.schedule(c);} }
