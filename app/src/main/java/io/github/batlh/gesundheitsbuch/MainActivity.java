package io.github.batlh.gesundheitsbuch;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.text.InputType;
import java.time.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

public class MainActivity extends Activity {
 Store store;JSONObject data;LinearLayout body;boolean atHome;
 LocalDate day=LocalDate.now();boolean de,child;String pendingExport;
 static final int EXPORT=501,IMPORT=502;
 String tr(String d,String e){return de?d:e;}
 int dp(int d){return (int)(d*getResources().getDisplayMetrics().density+.5f);}
 @Override public void onCreate(Bundle b){
  String theme=getPreferences(0).getString("theme","system");
  if(theme.equals("light"))setTheme(android.R.style.Theme_Material_Light_NoActionBar);else if(theme.equals("dark"))setTheme(android.R.style.Theme_Material_NoActionBar);
  super.onCreate(b);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  String lang=getPreferences(0).getString("language","system");de=lang.equals("de")||(lang.equals("system")&&Locale.getDefault().getLanguage().equals("de"));child=getPreferences(0).getBoolean("child",false);
  store=new Store(this);
  try{data=store.load();home();ReminderReceiver.schedule(this);}
  catch(Exception e){screen(tr("Journal kann nicht geöffnet werden","Journal cannot be opened"));label(tr("Daten wurden nicht verändert. Schlüssel oder Datei möglicherweise nicht verfügbar.","Data unchanged. Key or file may be unavailable."),20);}
 }
 void screen(String title){atHome=false;
  ScrollView sc=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(1);body.setPadding(dp(18),dp(20),dp(18),dp(24));sc.addView(body);setContentView(sc);label(title,28);
 }
 void label(String t,int size){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setPadding(0,dp(9),0,dp(5));body.addView(v);}
 Button button(String t,Runnable r){Button b=new Button(this);b.setText(t);b.setMinHeight(dp(child?64:48));b.setAllCaps(false);b.setOnClickListener(v->r.run());body.addView(b);return b;}
 EditText input(String hint,boolean decimal){EditText e=new EditText(this);e.setHint(hint);e.setContentDescription(hint);e.setSingleLine(true);if(decimal)e.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);body.addView(e);return e;}
 String read(EditText e){return e.getText().toString().trim();}
 void problem(){new AlertDialog.Builder(this).setTitle(tr("Nicht gespeichert","Not saved")).setMessage(tr("Bitte Eingaben prüfen. Bestehende Daten bleiben unverändert.","Check the inputs. Existing data remains unchanged.")).setPositiveButton("OK",null).show();}
 void save(JSONObject next)throws Exception{if(!store.load().toString().equals(data.toString()))throw new IOException("Journal changed; reload");store.save(next);data=next;ReminderReceiver.schedule(this);}
 JSONObject copy()throws Exception{return new JSONObject(data.toString());}
 void home(){
  screen(tr("Gesundheitsbuch · QA","Gesundheitsbuch · QA"));atHome=true;
  label(tr("Persönliches Protokoll, keine Dosierungs- oder Behandlungsempfehlung.","Personal record, not dosing or treatment advice."),15);
  button(tr("📅 Einnahmekalender","📅 Medication calendar"),this::calendar);
  button(tr("＋ Medikament planen","＋ Add medication schedule"),this::plan);
  button(tr("Messwerte erfassen","Record measurements"),this::measureHome);
  button(tr("Messwerte ansehen","View measurements"),this::history);
  button(tr("Einstellungen / Daten","Settings / data"),this::settings);
 }
 void calendar(){
  screen(tr("Einnahmekalender","Medication calendar"));
  button(tr("Zur Übersicht","Overview"),this::home);
  label(day.toString(),25);
  button(tr("Vorheriger Tag","Previous day"),()->{day=day.minusDays(1);calendar();});button(tr("Nächster Tag","Next day"),()->{day=day.plusDays(1);calendar();});
  button(tr("Datum wählen","Select date"),()->new DatePickerDialog(this,(v,y,m,d)->{day=LocalDate.of(y,m+1,d);calendar();},day.getYear(),day.getMonthValue()-1,day.getDayOfMonth()).show());
  try{JSONArray plans=data.getJSONArray("plans");int count=0;
   for(int i=0;i<plans.length();i++){JSONObject p=plans.getJSONObject(i);
    if(day.isBefore(LocalDate.parse(p.getString("start")))||(!p.isNull("end")&&day.isAfter(LocalDate.parse(p.getString("end")))))continue;
    count++;Core.Occurrence occ=new Core.Occurrence(p.getString("id"),day,LocalTime.parse(p.getString("time")),ZoneId.of(p.getString("zone")));
    JSONObject prior=Store.latest(data,occ.id());String status=prior==null?tr("Nicht bestätigt","Unconfirmed"):status(prior.getString("status"));
    label(p.getString("time")+" · "+p.getString("name"),22);label(p.getString("dose")+" "+p.getString("doseUnit")+" · "+tr("Menge ","Quantity ")+p.getString("quantity")+" · "+p.getString("zone"),16);
    label(status+(prior==null?"":" · "+Instant.parse(prior.getString("recordedAt")).atZone(ZoneId.systemDefault()).toLocalDateTime()),19);
    if(prior==null){button(tr("✓ Genommen","✓ Taken"),()->record(occ,Core.Status.TAKEN,false));button(tr("Nicht genommen","Not taken"),()->record(occ,Core.Status.NOT_TAKEN,false));button(tr("? Unsicher","? Unsure"),()->record(occ,Core.Status.UNSURE,false));}
    else{button(tr("Verlauf ansehen","View history"),()->eventHistory(occ));button(tr("Eintrag korrigieren","Correct entry"),()->new AlertDialog.Builder(this).setTitle(tr("Korrektur, keine neue Einnahme","Correction, not a new dose")).setItems(new String[]{tr("Genommen","Taken"),tr("Nicht genommen","Not taken"),tr("Unsicher","Unsure")},(dlg,w)->record(occ,Core.Status.values()[w],true)).show());}
    button(tr("Plan bis gewählten Tag beenden","End schedule on selected day"),()->endPlan(p.optString("id")));
   }
   if(count==0)label(tr("Keine geplanten Einträge.","No scheduled entries."),18);
   label(tr("Ohne Bestätigung ist die Einnahme unbekannt. Bei Unsicherheit Aufzeichnungen prüfen und Apotheke/Arzt fragen.","Without confirmation, intake is unknown. If unsure, check records and ask a pharmacist or doctor."),16);
  }catch(Exception e){problem();}
 }
 void eventHistory(Core.Occurrence occ){screen(tr("Eintragsverlauf","Record history"));button(tr("Zurück","Back"),this::calendar);try{JSONArray a=data.getJSONArray("events");for(int i=0;i<a.length();i++){JSONObject e=a.getJSONObject(i);if(e.getString("occurrence").equals(occ.id())){label(status(e.getString("status"))+" · "+Instant.parse(e.getString("recordedAt")).atZone(ZoneId.systemDefault()),18);label(e.isNull("supersedes")?tr("Erster Eintrag","Initial record"):tr("Korrektur eines früheren Eintrags","Correction of a prior record"),14);}}}catch(Exception e){problem();}}
 String status(String s){return switch(s){case "TAKEN"->tr("✓ Genommen","✓ Taken");case "NOT_TAKEN"->tr("Nicht genommen","Not taken");default->tr("? Unsicher","? Unsure");};}
 void record(Core.Occurrence occ,Core.Status status,boolean correction){
  if(occ.date().isAfter(LocalDate.now(occ.zone()))) {new AlertDialog.Builder(this).setMessage(tr("Zukünftige Einnahmen können noch nicht bestätigt werden.","Future doses cannot be confirmed yet.")).setPositiveButton("OK",null).show();return;}
  new AlertDialog.Builder(this).setTitle(correction?tr("Protokoll korrigieren?","Correct your record?"):tr("Eintrag bestätigen?","Confirm record?"))
   .setMessage(status(status.name())+" · "+occ.date()+" "+occ.time()+"\n"+tr("Nur eine Aufzeichnung, keine Aufforderung zur Einnahme.","Only a record, not an instruction to take medicine."))
   .setNegativeButton(tr("Abbrechen","Cancel"),null).setPositiveButton(tr("Speichern","Save"),(d,w)->{
    try{JSONObject n=copy();JSONObject existing=Store.latest(n,occ.id());Core.Event old=existing==null?null:new Core.Event(existing.getString("id"),occ.id(),Core.Status.valueOf(existing.getString("status")),Instant.parse(existing.getString("recordedAt")),existing.isNull("supersedes")?null:existing.getString("supersedes"));
     Core.Event e=Core.next(occ,old,status,Instant.now(),correction);if(e!=old){n.getJSONArray("events").put(new JSONObject().put("id",e.id()).put("planId",occ.planId()).put("date",occ.date().toString()).put("occurrence",occ.id()).put("status",e.status().name()).put("recordedAt",e.recorded().toString()).put("supersedes",e.supersedes()==null?JSONObject.NULL:e.supersedes()));save(n);}calendar();
    }catch(Exception ex){problem();}
   }).show();
 }
 void endPlan(String id){new AlertDialog.Builder(this).setTitle(tr("Plan beenden?","End schedule?")).setMessage(tr("Der Plan endet am ausgewählten Tag einschließlich. Frühere Protokolle bleiben erhalten.","Schedule ends on the selected day inclusive. Prior records remain.")).setNegativeButton(tr("Abbrechen","Cancel"),null).setPositiveButton(tr("Bestätigen","Confirm"),(d,w)->{try{JSONObject n=copy();JSONArray a=n.getJSONArray("plans");for(int i=0;i<a.length();i++)if(a.getJSONObject(i).getString("id").equals(id))a.getJSONObject(i).put("end",day.toString());save(n);calendar();}catch(Exception e){problem();}}).show();}
 void plan(){
  screen(tr("Medikament planen","Medication schedule"));button(tr("Zurück","Back"),this::home);
  EditText name=input(tr("Medikament (eigener Name)","Medication (your name)"),false),dose=input(tr("Verordnete Stärke / Dosis als Zahl","Prescribed strength / dose, number"),true),unit=input(tr("Einheit z. B. mg","Unit e.g. mg"),false),quantity=input(tr("Verordnete Anzahl pro Termin","Prescribed quantity per occurrence"),true),time=input(tr("Uhrzeit HH:mm (täglich)","Time HH:mm (daily)"),false),start=input(tr("Startdatum JJJJ-MM-TT","Start date YYYY-MM-DD"),false);
  start.setText(LocalDate.now().toString());time.setText("");label(tr("Ein Plan = eine tägliche Uhrzeit. Für weitere Termine einen eigenen Plan anlegen. Zeitzone bleibt am Plan gespeichert.","One schedule = one daily time. Add a separate plan for more times. Schedule keeps its time zone."),16);
  button(tr("Plan speichern","Save schedule"),()->{try{
   JSONObject n=copy();LocalTime t=LocalTime.parse(read(time));if(t.getSecond()!=0||t.getNano()!=0)throw new IllegalArgumentException();
   LocalDate s=LocalDate.parse(read(start));JSONArray a=n.getJSONArray("plans");for(int i=0;i<a.length();i++){JSONObject p=a.getJSONObject(i);if(p.getString("name").equalsIgnoreCase(read(name))&&p.getString("time").equals(t.toString())&&p.getString("zone").equals(ZoneId.systemDefault().toString())&&(p.isNull("end")||!LocalDate.parse(p.getString("end")).isBefore(s))){new AlertDialog.Builder(this).setMessage(tr("Ein gleichnamiger Plan zur gleichen Zeit besteht bereits.","A schedule with this name and time already exists.")).setPositiveButton("OK",null).show();return;}}
   a.put(new JSONObject().put("id",UUID.randomUUID().toString()).put("name",read(name)).put("dose",Core.positive(read(dose)).toPlainString()).put("doseUnit",read(unit)).put("quantity",Core.positive(read(quantity)).toPlainString()).put("time",t.toString()).put("zone",ZoneId.systemDefault().toString()).put("start",s.toString()).put("end",JSONObject.NULL));save(n);day=s;calendar();
  }catch(Exception e){problem();}});
 }
 void measureHome(){
  screen(child?tr("Mein Messbuch","My measurement book"):tr("Messwerte","Measurements"));button(tr("Zurück","Back"),this::home);
  label(child?tr("Trage ein, was dein Messgerät zeigt. Du kannst einen Erwachsenen um Hilfe bitten.","Write down what your meter shows. You can ask a grown-up for help."):tr("Nur Messwerte dokumentieren. Keine Bewertung oder Berechnung.","Record measurements only. No evaluation or calculation."),18);
  button("🩸 "+tr("Blutzucker (mg/dL)","Blood glucose (mg/dL)"),()->measurement("glucose","mg/dL"));
  button("🩸 "+tr("Blutzucker (mmol/L)","Blood glucose (mmol/L)"),()->measurement("glucose","mmol/L"));
  button(tr("Blutdruck (mmHg)","Blood pressure (mmHg)"),()->measurement("blood_pressure","mmHg"));
  button(tr("Puls (bpm)","Pulse (bpm)"),()->measurement("pulse","bpm"));button(tr("Sauerstoffsättigung (%)","Oxygen saturation (%)"),()->measurement("spo2","%"));button(tr("Temperatur (°C)","Temperature (°C)"),()->measurement("temperature","°C"));button(tr("Gewicht (kg)","Weight (kg)"),()->measurement("weight","kg"));
 }
 void measurement(String type,String unit){
  screen(tr("Wert eintragen","Record measurement")+" · "+unit);button(tr("Zurück","Back"),this::measureHome);
  EditText val=input(type.equals("blood_pressure")?tr("Oberer Wert","Systolic value"):tr("Messwert","Measured value"),true);
  EditText val2=type.equals("blood_pressure")?input(tr("Unterer Wert","Diastolic value"),true):null;
  EditText ctx=input(tr("Kontext optional (z. B. vor dem Essen)","Optional context (e.g. before food)"),false);EditText timestamp=input(tr("Messzeit JJJJ-MM-TTTHH:mm","Measured at YYYY-MM-DDTHH:mm"),false);timestamp.setText(LocalDateTime.now().withSecond(0).withNano(0).toString());
  button(tr("Messwert speichern","Save measurement"),()->{try{JSONObject n=copy();ZoneId zone=ZoneId.systemDefault();LocalDateTime ldt=LocalDateTime.parse(read(timestamp));if(zone.getRules().getValidOffsets(ldt).size()!=1)throw new IllegalArgumentException("Ambiguous/gap");JSONObject m=new JSONObject().put("id",UUID.randomUUID().toString()).put("type",type).put("unit",unit).put("value",Core.positive(read(val)).toPlainString()).put("context",read(ctx)).put("recordedAt",ldt.atZone(zone).toInstant().toString()).put("zone",zone.toString());if(val2!=null)m.put("value2",Core.positive(read(val2)).toPlainString());n.getJSONArray("measurements").put(m);save(n);new AlertDialog.Builder(this).setMessage(tr("Wert aufgezeichnet.","Value recorded.")).setPositiveButton("OK",(d,w)->measureHome()).show();}catch(Exception e){problem();}});
 }
 void history(){
  screen(tr("Messbuch","Measurement history"));button(tr("Zurück","Back"),this::home);try{JSONArray a=data.getJSONArray("measurements");if(a.length()==0)label(tr("Keine Messwerte.","No measurements."),17);for(int i=a.length()-1;i>=Math.max(0,a.length()-500);i--){JSONObject m=a.getJSONObject(i);label(m.getString("type")+" · "+m.getString("value")+(m.has("value2")?"/"+m.getString("value2"):"")+" "+m.getString("unit"),19);label(Instant.parse(m.getString("recordedAt")).atZone(ZoneId.of(m.getString("zone"))).toString()+" "+m.optString("context"),15);}}catch(Exception e){problem();}
 }
 void settings(){
  screen(tr("Einstellungen und Daten","Settings and data"));button(tr("Zurück","Back"),this::home);
  button(child?tr("Kindermodus ausschalten","Disable child mode"):tr("Kindermodus einschalten","Enable child mode"),()->{child=!child;getPreferences(0).edit().putBoolean("child",child).apply();settings();});
  button(tr("System / Hell / Dunkel","System / light / dark"),()->new AlertDialog.Builder(this).setTitle(tr("Darstellung","Appearance")).setItems(new String[]{tr("System","System"),tr("Hell","Light"),tr("Dunkel","Dark")},(d,w)->{getPreferences(0).edit().putString("theme",new String[]{"system","light","dark"}[w]).apply();recreate();}).show());
  button(tr("Sprache","Language"),()->new AlertDialog.Builder(this).setItems(new String[]{"System","Deutsch","English"},(d,w)->{getPreferences(0).edit().putString("language",new String[]{"system","de","en"}[w]).apply();recreate();}).show());
  button(tr("Benachrichtigungsfreigabe","Notification permission"),()->{if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},20);else startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));});
  label(tr("Erinnerungen sind ungefähr und können durch Android verzögert werden. Zusätzliche Einnahmen werden nie empfohlen.","Reminders are approximate and Android may delay them. Extra doses are never recommended."),16);
  button(tr("JSON-Sicherung exportieren","Export JSON backup"),()->export("json"));
  button(tr("CSV-Protokoll exportieren","Export CSV record"),()->export("csv"));
  button(tr("JSON importieren (Journal ersetzen)","Import JSON (replace journal)"),()->new AlertDialog.Builder(this).setTitle(tr("Vorhandenes Journal ersetzen?","Replace current journal?")).setMessage(tr("Erst eine Sicherung exportieren. Nur gültiges Schema wird vollständig übernommen.","Export a backup first. Only valid schema is accepted atomically.")).setNegativeButton(tr("Abbrechen","Cancel"),null).setPositiveButton(tr("Datei auswählen","Choose file"),(d,w)->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("application/json").addCategory(Intent.CATEGORY_OPENABLE),IMPORT)).show());
  label(tr("Exportdateien enthalten sensible Gesundheitsdaten und sind unverschlüsselt. Wähle einen privaten Speicherort.","Export files contain sensitive health data and are unencrypted. Choose a private location."),16);
 }
 void export(String fmt){new AlertDialog.Builder(this).setTitle(tr("Sensible Daten exportieren?","Export sensitive data?")).setMessage(tr("Die Datei ist unverschlüsselt. Nur bewusst an einem privaten Ort speichern.","The file is unencrypted. Save intentionally in a private location.")).setNegativeButton(tr("Abbrechen","Cancel"),null).setPositiveButton(tr("Datei auswählen","Choose file"),(d,w)->{pendingExport=fmt;startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(fmt.equals("json")?"application/json":"text/csv").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"health-journal-"+LocalDate.now()+"."+fmt),EXPORT);}).show();}
 static String csv(String s){int pos=0;while(pos<s.length()&&(Character.isWhitespace(s.charAt(pos))||Character.isSpaceChar(s.charAt(pos))))pos++;String trimmed=s.substring(pos);if(!trimmed.isEmpty()&&"=+-@".indexOf(trimmed.charAt(0))>=0||s.startsWith("\t")||s.startsWith("\r")||s.startsWith("\n"))s="'"+s;return "\""+s.replace("\"","\"\"")+"\"";}
 String csvData()throws Exception{StringBuilder out=new StringBuilder("record_type,id,plan_id,occurrence,date,recorded_at,status,zone,name,dose,dose_unit,quantity,measurement_type,value,value2,unit,context,supersedes\r\n");
  JSONArray p=data.getJSONArray("plans");for(int i=0;i<p.length();i++){JSONObject j=p.getJSONObject(i);row(out,"plan",j.getString("id"),"","",j.getString("start"),"","",j.getString("zone"),j.getString("name"),j.getString("dose"),j.getString("doseUnit"),j.getString("quantity"),"","","","","time="+j.getString("time")+";end="+j.optString("end"),"");}
  JSONArray e=data.getJSONArray("events");for(int i=0;i<e.length();i++){JSONObject j=e.getJSONObject(i);row(out,"event",j.getString("id"),j.getString("planId"),j.getString("occurrence"),j.getString("date"),j.getString("recordedAt"),j.getString("status"),"","","","","","","","","","",j.isNull("supersedes")?"":j.getString("supersedes"));}
  JSONArray m=data.getJSONArray("measurements");for(int i=0;i<m.length();i++){JSONObject j=m.getJSONObject(i);row(out,"measurement",j.getString("id"),"","","",j.getString("recordedAt"),"",j.getString("zone"),"","","","",j.getString("type"),j.getString("value"),j.optString("value2"),j.getString("unit"),j.optString("context"),"");}return out.toString();}
 void row(StringBuilder b,String... vs){for(int i=0;i<vs.length;i++){if(i>0)b.append(",");b.append(csv(vs[i]));}b.append("\r\n");}
 @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putString("pendingExport",pendingExport);}
 @Override protected void onRestoreInstanceState(Bundle b){super.onRestoreInstanceState(b);pendingExport=b.getString("pendingExport");}
 @Override protected void onActivityResult(int request,int result,Intent i){super.onActivityResult(request,result,i);if(result!=RESULT_OK||i==null||i.getData()==null)return;
  try{if(request==EXPORT){if(pendingExport==null)throw new IOException();String contents=pendingExport.equals("json")?data.toString(2):csvData();try(OutputStream o=getContentResolver().openOutputStream(i.getData(),"wt")){if(o==null)throw new IOException();o.write(contents.getBytes(StandardCharsets.UTF_8));}Toast.makeText(this,tr("Export geschrieben","Export written"),Toast.LENGTH_LONG).show();}
   else if(request==IMPORT){byte[] b;try(InputStream in=getContentResolver().openInputStream(i.getData());ByteArrayOutputStream o=new ByteArrayOutputStream()){if(in==null)throw new IOException();byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(o.size()+n>16*1024*1024)throw new IOException("Size");o.write(buf,0,n);}b=o.toByteArray();}
    JSONObject imported=new JSONObject(StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b)).toString());Store.validate(imported);new AlertDialog.Builder(this).setTitle(tr("Geprüfte Datei ersetzen?","Replace with validated file?")).setMessage(imported.getJSONArray("plans").length()+" "+tr("Pläne","plans")+", "+imported.getJSONArray("events").length()+" "+tr("Einträge","records")+", "+imported.getJSONArray("measurements").length()+" "+tr("Messwerte","measurements")).setNegativeButton(tr("Abbrechen","Cancel"),null).setPositiveButton(tr("Ersetzen","Replace"),(d,w)->{try{save(imported);home();}catch(Exception ex){problem();}}).show();}
  }catch(Exception e){problem();}
 }
 @Override public void onBackPressed(){if(atHome)finish();else if(data!=null)home();else finish();}
}
