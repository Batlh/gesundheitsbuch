package io.github.batlh.gesundheitsbuch;
import android.app.*;
import android.content.*;
import android.os.Build;
import java.time.*;
import org.json.*;

public class ReminderReceiver extends BroadcastReceiver {
 static final String CHANNEL="journal_reminders";
 static PendingIntent pi(Context c){return PendingIntent.getBroadcast(c,42,new Intent(c,ReminderReceiver.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
 static void schedule(Context c){
  AlarmManager am=c.getSystemService(AlarmManager.class);am.cancel(pi(c));
  try{
   JSONObject data=new Store(c).load();JSONArray plans=data.getJSONArray("plans");Instant now=Instant.now(),best=null;
   for(int i=0;i<plans.length();i++){JSONObject p=plans.getJSONObject(i);ZoneId zone=ZoneId.of(p.getString("zone"));LocalDate date=LocalDate.now(zone);LocalDate start=LocalDate.parse(p.getString("start"));if(date.isBefore(start))date=start;
    LocalTime time=LocalTime.parse(p.getString("time"));for(int d=0;d<2;d++){LocalDate day=date.plusDays(d);if(!p.isNull("end")&&day.isAfter(LocalDate.parse(p.getString("end"))))break;
     Core.Occurrence occ=new Core.Occurrence(p.getString("id"),day,time,zone);if(occ.scheduled().isAfter(now)&&Store.latest(data,occ.id())==null&&(best==null||occ.scheduled().isBefore(best)))best=occ.scheduled();}
   }
   if(best!=null)am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,best.toEpochMilli(),pi(c));
  }catch(Exception e){/* Fail closed: no speculative reminder */ }
 }
 public void onReceive(Context c,Intent i){
  try{
   JSONObject data=new Store(c).load();JSONArray plans=data.getJSONArray("plans");boolean pending=false;
   for(int x=0;x<plans.length();x++){JSONObject p=plans.getJSONObject(x);ZoneId z=ZoneId.of(p.getString("zone"));LocalDate day=LocalDate.now(z);if(day.isBefore(LocalDate.parse(p.getString("start")))||(!p.isNull("end")&&day.isAfter(LocalDate.parse(p.getString("end")))))continue;
    Core.Occurrence occ=new Core.Occurrence(p.getString("id"),day,LocalTime.parse(p.getString("time")),z);
    if(!occ.scheduled().isAfter(Instant.now())&&Store.latest(data,occ.id())==null)pending=true;
   }
   if(pending){NotificationManager nm=c.getSystemService(NotificationManager.class);boolean de=java.util.Locale.getDefault().getLanguage().equals("de");
    nm.createNotificationChannel(new NotificationChannel(CHANNEL,de?"Journal-Erinnerungen":"Journal reminders",NotificationManager.IMPORTANCE_DEFAULT));
    PendingIntent open=PendingIntent.getActivity(c,43,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    nm.notify(44,new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_today).setContentTitle(de?"Journal prüfen":"Check journal").setContentText(de?"Dein Journal hat einen geplanten Eintrag.":"Your journal has a scheduled entry.").setVisibility(Notification.VISIBILITY_SECRET).setContentIntent(open).setAutoCancel(true).build());}
  }catch(Exception ignored){}finally{schedule(c);}
 }
}
