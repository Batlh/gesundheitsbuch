package io.github.batlh.gesundheitsbuch;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

/** Host regression for actual shared Store format boundary, exclusively synthetic records. */
public final class BackupBoundaryTest {
    private static int assertions;
    private static final int CAP=16*1024*1024;
    private static void require(boolean good,String label) {
        if(!good)throw new AssertionError(label);
        assertions++;
        System.out.println("Backup boundary PASS: "+label);
    }
    private static byte[] raw(JSONObject o){return o.toString().getBytes(StandardCharsets.UTF_8);}
    private static JSONObject blank() throws Exception {
        return new JSONObject().put("schema","health-journal/1").put("plans",new JSONArray())
                .put("events",new JSONArray()).put("measurements",new JSONArray());
    }
    private static String fill(int bytes) {
        // BMP code points with exact UTF-8 byte lengths; max 500 Java chars.
        if(bytes<0||bytes>1500)throw new IllegalArgumentException("fixture fill");
        StringBuilder s=new StringBuilder();
        for(int i=0;i<bytes/3;i++)s.append('界');
        if(bytes%3==2)s.append('é');else if(bytes%3==1)s.append('x');
        if(s.length()>500)throw new AssertionError("fixture exceeds context length");
        return s.toString();
    }
    private static JSONObject measurement(int seq,String context) throws Exception {
        return new JSONObject().put("id",new UUID(0x0000000000004000L,0x8000000000000000L+seq).toString())
                .put("type","glucose").put("unit","mmol/L").put("value","5.4")
                .put("recordedAt","2027-01-01T10:00:00Z").put("zone","UTC").put("context",context);
    }
    private static final class Fixture {
        JSONObject journal,last;
        int lastBytes;
    }
    private static Fixture exactBoundary() throws Exception {
        Fixture f=new Fixture();f.journal=blank();
        JSONArray a=f.journal.getJSONArray("measurements");
        int size=raw(f.journal).length,seq=1;
        String filled=fill(1500);
        // Incremental compact length calculation avoids repeated multi-megabyte serialization.
        while(CAP-size>3000){
            JSONObject m=measurement(seq++,filled);
            size+=raw(m).length+(a.length()==0?0:1);
            a.put(m);
        }
        JSONObject m1=measurement(seq++,""),m2=measurement(seq++,"");
        int payload=CAP-size-raw(m1).length-raw(m2).length-2;
        int b1=payload/2,b2=payload-b1;
        if(b1<=0||b2<=0||b1>=1499||b2>=1499)throw new AssertionError("fixture remainder "+payload);
        m1.put("context",fill(b1));m2.put("context",fill(b2));a.put(m1).put(m2);
        f.last=m2;f.lastBytes=b2;
        require(raw(f.journal).length==CAP,"schema-valid exact byte-limit fixture constructed");
        Store.validate(f.journal);
        return f;
    }
    private static JSONObject imported(byte[] bytes)throws Exception{
        return Store.decodeImport(new ByteArrayInputStream(bytes));
    }
    interface Checked {void run()throws Exception;}
    private static void rejects(Checked task,String label)throws Exception{
        try{task.run();throw new AssertionError("accepted "+label);}
        catch(IOException expected){require(true,label);}
    }
    public static void main(String[] args)throws Exception{
        require(Store.MAX_JOURNAL_BYTES==CAP,"16 MiB limit unchanged");
        Fixture fixture=exactBoundary();
        int oldPretty=fixture.journal.toString(2).getBytes(StandardCharsets.UTF_8).length;
        require(oldPretty>CAP,"old pretty export exceeded import limit: "+oldPretty+" bytes");
        byte[] exact=Store.encodeCompact(fixture.journal);
        require(exact.length==CAP&&Arrays.equals(exact,raw(fixture.journal)),"compact export equals actual storage serializer at cap");
        JSONObject restored=imported(exact);
        require(Arrays.equals(exact,Store.encodeCompact(restored)),"exact cap import round-trip with all records and UTF-8");
        restored=null;
        fixture.last.put("context",fill(fixture.lastBytes-1));
        byte[] below=Store.encodeCompact(fixture.journal);
        require(below.length==CAP-1,"cap minus one accepted");
        require(Arrays.equals(below,Store.encodeCompact(imported(below))),"cap minus one exact round-trip");
        below=null;
        fixture.last.put("context",fill(fixture.lastBytes+1));Store.validate(fixture.journal);
        byte[] over=raw(fixture.journal);
        require(over.length==CAP+1,"schema-valid cap plus one fixture");
        rejects(()->Store.encodeCompact(fixture.journal),"oversize compact export/storage rejected");
        // Like the Activity, decode/validate before replacing its existing model.
        JSONObject existing=blank();existing.getJSONArray("measurements").put(measurement(1,"Prior synthetic record"));
        byte[] prior=Store.encodeCompact(existing);
        JSONObject[] current={existing};
        rejects(()->current[0]=imported(over),"cap plus one raw import rejected before replacement");
        require(current[0]==existing&&Arrays.equals(prior,Store.encodeCompact(current[0])),"prior model remains identical after oversize rejection");
        rejects(()->current[0]=imported(new byte[]{(byte)0xc3,0x28}),"invalid UTF-8 rejected before replacement");
        require(current[0]==existing&&Arrays.equals(prior,Store.encodeCompact(current[0])),"prior model remains identical after UTF-8 rejection");
        System.out.println("Backup boundary assertions passed: "+assertions);
    }
}
