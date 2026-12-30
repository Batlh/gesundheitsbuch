package io.github.batlh.gesundheitsbuch;
import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
import java.time.*;
import java.util.*;

final class Store {
 static final String SCHEMA="health-journal/1";
 static final int MAX_JOURNAL_BYTES=16*1024*1024;
 final AtomicFile f;
 Store(Context c){f=new AtomicFile(new File(c.getNoBackupFilesDir(),"journal.v1.aes"));}
 SecretKey key(boolean create)throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
  Key k=ks.getKey("healthjournal_data_v1",null);
  if(k!=null)return (SecretKey)k;
  if(!create)throw new GeneralSecurityException("Key unavailable");
  KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
  kg.init(new KeyGenParameterSpec.Builder("healthjournal_data_v1",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());return kg.generateKey();
 }
 JSONObject blank()throws JSONException{return new JSONObject().put("schema",SCHEMA).put("plans",new JSONArray()).put("events",new JSONArray()).put("measurements",new JSONArray());}
 synchronized JSONObject load()throws Exception{
  if(!f.getBaseFile().exists()&&!new File(f.getBaseFile()+".bak").exists())return blank();
  byte[] b=f.readFully();
  if(b.length<29||b[0]!=1)throw new IOException("Invalid encrypted file");
  Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
  c.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Arrays.copyOfRange(b,1,13)));
  byte[] plain=c.doFinal(b,13,b.length-13);
  JSONObject o=new JSONObject(new String(plain,StandardCharsets.UTF_8)); validate(o);return o;
 }
 synchronized void save(JSONObject o)throws Exception{
  byte[] plain=encodeCompact(o);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(true));byte[] iv=c.getIV();if(iv.length!=12)throw new IOException("Unexpected IV");
  byte[] enc=c.doFinal(plain);
  FileOutputStream s=f.startWrite();try{s.write(1);s.write(iv);s.write(enc);f.finishWrite(s);}catch(Exception e){f.failWrite(s);throw e;}
 }
 /** The exact same compact, validated UTF-8 bytes are used for storage and JSON export. */
 static byte[] encodeCompact(JSONObject o)throws Exception{
  validate(o);byte[] bytes=o.toString().getBytes(StandardCharsets.UTF_8);
  if(bytes.length>MAX_JOURNAL_BYTES)throw new IOException("Journal size limit");return bytes;
 }
 /** Bound raw input before parsing, strictly decode UTF-8, and reject anything not storable. */
 static JSONObject decodeImport(InputStream in)throws Exception{
  if(in==null)throw new IOException("Input unavailable");
  ByteArrayOutputStream o=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
  while((n=in.read(buf))!=-1){if(n>MAX_JOURNAL_BYTES-o.size())throw new IOException("Size");o.write(buf,0,n);}
  JSONObject imported=new JSONObject(StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(o.toByteArray())).toString());
  encodeCompact(imported);return imported;
 }
 static void decimal(String s){if(s.contains(","))throw new IllegalArgumentException("Canonical decimal required");Core.positive(s);}
 static void uuid(String s){UUID.fromString(s);}
 static void validate(JSONObject o)throws Exception{
  if(!SCHEMA.equals(o.getString("schema")))throw new JSONException("Unsupported schema");
  JSONArray ps=o.getJSONArray("plans"),es=o.getJSONArray("events"),ms=o.getJSONArray("measurements");
  if(ps.length()>1000||es.length()>200000||ms.length()>200000)throw new JSONException("Record limit");
  Set<String> ids=new HashSet<>();Map<String,JSONObject> plans=new HashMap<>();
  for(int i=0;i<ps.length();i++){JSONObject p=ps.getJSONObject(i);String id=p.getString("id");p.get("end");uuid(id);if(!ids.add(id))throw new JSONException("Duplicate id");
   String n=p.getString("name"),u=p.getString("doseUnit");if(n.trim().isEmpty()||n.length()>200||u.trim().isEmpty()||u.length()>40)throw new JSONException("Invalid plan text");
   decimal(p.getString("dose"));decimal(p.getString("quantity"));LocalTime lt=LocalTime.parse(p.getString("time"));if(lt.getSecond()!=0||lt.getNano()!=0||!lt.toString().equals(p.getString("time")))throw new JSONException("Invalid time");ZoneId.of(p.getString("zone"));LocalDate.parse(p.getString("start"));if(p.has("end")&&!p.isNull("end")){if(LocalDate.parse(p.getString("end")).isBefore(LocalDate.parse(p.getString("start"))))throw new JSONException("Invalid end");} plans.put(id,p);
  }
  for(JSONObject p:plans.values())for(JSONObject q:plans.values())if(p!=q&&p.getString("name").equalsIgnoreCase(q.getString("name"))&&p.getString("time").equals(q.getString("time"))&&p.getString("zone").equals(q.getString("zone"))){
   LocalDate sp=LocalDate.parse(p.getString("start")),sq=LocalDate.parse(q.getString("start"));
   LocalDate ep=p.isNull("end")?LocalDate.MAX:LocalDate.parse(p.getString("end")),eq=q.isNull("end")?LocalDate.MAX:LocalDate.parse(q.getString("end"));
   if(!ep.isBefore(sq)&&!eq.isBefore(sp))throw new JSONException("Overlapping duplicate plans");
  }
  Map<String,String> latest=new HashMap<>();
  for(int i=0;i<es.length();i++){JSONObject e=es.getJSONObject(i);String id=e.getString("id"),pid=e.getString("planId");e.get("supersedes");uuid(id);if(!ids.add(id)||!plans.containsKey(pid))throw new JSONException("Invalid event");
   JSONObject p=plans.get(pid);LocalDate date=LocalDate.parse(e.getString("date"));String occurrence=new Core.Occurrence(pid,date,LocalTime.parse(p.getString("time")),ZoneId.of(p.getString("zone"))).id();
   if(date.isBefore(LocalDate.parse(p.getString("start")))||(!p.isNull("end")&&date.isAfter(LocalDate.parse(p.getString("end"))))||!occurrence.equals(e.getString("occurrence")))throw new JSONException("Invalid occurrence");
   if(Instant.parse(e.getString("recordedAt")).isBefore(date.atStartOfDay(ZoneId.of(p.getString("zone"))).toInstant()))throw new JSONException("Future occurrence confirmation");Core.Status.valueOf(e.getString("status"));String prev=e.isNull("supersedes")?null:e.getString("supersedes");if(!Objects.equals(latest.get(occurrence),prev))throw new JSONException("Correction chain");latest.put(occurrence,id);
  }
  for(int i=0;i<ms.length();i++){JSONObject m=ms.getJSONObject(i);String id=m.getString("id");uuid(id);if(!ids.add(id))throw new JSONException("Duplicate id");String t=m.getString("type"),u=m.getString("unit");if(!Core.validUnit(t,u))throw new JSONException("Invalid units");decimal(m.getString("value"));if(t.equals("blood_pressure"))decimal(m.getString("value2"));Instant.parse(m.getString("recordedAt"));ZoneId.of(m.getString("zone"));if(m.getString("context").length()>500)throw new JSONException("Context length");}
 }
 static JSONObject latest(JSONObject o,String id)throws Exception{JSONArray a=o.getJSONArray("events");for(int i=a.length()-1;i>=0;i--){JSONObject j=a.getJSONObject(i);if(id.equals(j.getString("occurrence")))return j;}return null;}
}
