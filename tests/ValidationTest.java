package io.github.batlh.gesundheitsbuch;
import org.json.*;
import java.nio.file.*;
public class ValidationTest {
 static int n=0;
 static JSONObject fixture() throws Exception{return new JSONObject(Files.readString(Path.of("docs/example.json")));}
 static void good(JSONObject o)throws Exception{Store.validate(o);n++;}
 interface Mutation{void apply(JSONObject o)throws Exception;}
 static void bad(Mutation m)throws Exception{JSONObject o=fixture();m.apply(o);try{Store.validate(o);throw new AssertionError("Invalid fixture accepted, case "+n);}catch(IllegalArgumentException|JSONException|java.time.DateTimeException e){n++;}}
 public static void main(String[] args)throws Exception{
  good(fixture());good(new JSONObject(fixture().toString(2)));
  bad(o->o.put("schema","future"));
  bad(o->o.getJSONArray("events").getJSONObject(0).put("status","MAYBE"));
  bad(o->o.getJSONArray("events").getJSONObject(0).put("occurrence","wrong"));
  bad(o->o.getJSONArray("events").getJSONObject(0).put("supersedes","not-prior"));
  bad(o->o.getJSONArray("events").getJSONObject(0).put("planId","00000000-0000-4000-8000-000000000004"));
  bad(o->o.getJSONArray("events").put(o.getJSONArray("events").getJSONObject(0)));
  bad(o->o.getJSONArray("measurements").getJSONObject(0).put("unit","mmHg"));
  bad(o->o.getJSONArray("measurements").getJSONObject(0).put("value","NaN"));
  bad(o->o.getJSONArray("plans").getJSONObject(0).put("time","08:00:12"));
  bad(o->o.getJSONArray("plans").getJSONObject(0).put("dose","-1"));
  bad(o->o.getJSONArray("plans").getJSONObject(0).put("zone","Unknown/Zone"));
  bad(o->o.getJSONArray("plans").getJSONObject(0).put("start","2028-01-01"));
  bad(o->o.getJSONArray("events").getJSONObject(0).put("recordedAt","2026-01-01T00:00:00Z"));
  bad(o->{JSONObject p=new JSONObject(o.getJSONArray("plans").getJSONObject(0).toString());p.put("id","00000000-0000-4000-8000-000000000005");o.getJSONArray("plans").put(p);});
  JSONObject o=fixture();JSONObject e=new JSONObject(o.getJSONArray("events").getJSONObject(0).toString());e.put("id","00000000-0000-4000-8000-000000000005").put("supersedes","00000000-0000-4000-8000-000000000002").put("status","TAKEN");o.getJSONArray("events").put(e);good(o);
  System.out.println("Validation assertions passed: "+n);
 }
}
