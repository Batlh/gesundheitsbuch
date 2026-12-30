package io.github.batlh.gesundheitsbuch;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** Runner deliberately needs no AndroidX/runtime dependencies. All inputs are synthetic. */
public final class JournalQaInstrumentation extends Instrumentation {
    private static final String PKG="io.github.batlh.gesundheitsbuch.qa";
    private static final String PLAN="QA Synthetic Schedule";
    private Bundle args;
    private Activity current;
    private int checks=0;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        args=arguments;
        start();
    }
    @Override public void onStart() {
        super.onStart();
        final Bundle result=new Bundle();
        try {
            require(PKG.equals(getTargetContext().getPackageName()),"isolated QA package");
            String phase=args==null?"":args.getString("phase","");
            if ("write".equals(phase)) writePhase();
            else if ("read".equals(phase)) readPhase();
            else throw new AssertionError("Explicit phase=write/read required");
            result.putString("stream","\nGHJ_QA_PASS phase="+phase+" checks="+checks+"\n");
            finish(Activity.RESULT_OK,result);
        } catch(Throwable failure) {
            result.putString("stream","\nGHJ_QA_FAIL "+failure+"\n"+android.util.Log.getStackTraceString(failure)+"\n");
            finish(Activity.RESULT_CANCELED,result);
        }
    }

    private void require(boolean condition,String name) {
        if(!condition) throw new AssertionError(name);
        checks++;
        sendStatus(0,status("PASS: "+name));
    }
    private Bundle status(String text) {
        Bundle b=new Bundle();b.putString("stream","\n"+text+"\n");return b;
    }
    private void launch() {
        Intent i=new Intent().setClassName(PKG,"io.github.batlh.gesundheitsbuch.MainActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        current=startActivitySync(i);
        waitForIdleSync();
        require(current!=null && current.getPackageName().equals(PKG),"actual Activity launch");
        require(hasText("Gesundheitsbuch · QA"),"home screen rendered");
    }
    private void visit(View v,List<View> out) {
        out.add(v);
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++)visit(group.getChildAt(i),out);
        }
    }
    private List<View> views() {
        List<View> out=new ArrayList<>();
        visit(current.getWindow().getDecorView(),out);
        return out;
    }
    private boolean matches(String actual,String... options) {
        for(String expected:options)if(expected.equals(actual))return true;
        return false;
    }
    private boolean hasText(String... options) {
        AtomicReference<Boolean> found=new AtomicReference<>(false);
        runOnMainSync(()->{
            for(View view:views())if(view instanceof TextView
                && view.isShown() && matches(((TextView)view).getText().toString(),options)) found.set(true);
        });
        return found.get();
    }
    private boolean hasTextContaining(String substring) {
        AtomicReference<Boolean> found=new AtomicReference<>(false);
        runOnMainSync(()->{
            for(View view:views())if(view instanceof TextView && view.isShown()
                && ((TextView)view).getText().toString().contains(substring)) found.set(true);
        });
        return found.get();
    }
    private void click(String... options) {
        AtomicReference<Boolean> hit=new AtomicReference<>(false);
        runOnMainSync(()->{
            for(View view:views())if(view instanceof Button && view.isEnabled()
                    && matches(((Button)view).getText().toString(),options)){
                view.requestRectangleOnScreen(new android.graphics.Rect(0,0,view.getWidth(),view.getHeight()),true);
                hit.set(view.performClick());break;
            }
        });
        if(!hit.get())throw new AssertionError("Actual UI button missing/disabled: "+String.join(" / ",options));
        waitForIdleSync();
    }
    private void input(String value,String... options) {
        AtomicReference<Boolean> hit=new AtomicReference<>(false);
        runOnMainSync(()->{
            for(View view:views())if(view instanceof EditText && view.isEnabled()) {
                CharSequence desc=view.getContentDescription();
                if(desc!=null&&matches(desc.toString(),options)){
                    EditText field=(EditText)view;field.setText(value);
                    hit.set(field.getText().toString().equals(value));break;
                }
            }
        });
        if(!hit.get())throw new AssertionError("Actual UI field missing or rejected: "+String.join(" / ",options));
    }
    /** Dialog actions route through Android's real accessibility window, never private callback injection. */
    private AccessibilityNodeInfo find(AccessibilityNodeInfo node,String... options) {
        if(node==null)return null;
        CharSequence t=node.getText();
        if(t!=null && matches(t.toString(),options))return node;
        for(int i=0;i<node.getChildCount();i++){
            AccessibilityNodeInfo match=find(node.getChild(i),options);if(match!=null)return match;
        }
        return null;
    }
    private void dialogClick(String... options) {
        UiAutomation automation=getUiAutomation();
        long deadline=SystemClock.uptimeMillis()+15000L;
        while(SystemClock.uptimeMillis()<deadline) {
            AccessibilityNodeInfo node=find(automation.getRootInActiveWindow(),options);
            if(node!=null){
                AccessibilityNodeInfo target=node;
                while(target!=null&&!target.isClickable())target=target.getParent();
                if(target!=null && target.isEnabled() && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                    waitForIdleSync();return;
                }
            }
            SystemClock.sleep(200L);
        }
        throw new AssertionError("Dialog accessibility action unavailable: "+String.join(" / ",options));
    }

    /** Reads actual device encrypted journal using the same Store used by the app. */
    private JSONObject readJournal() throws Exception {
        return new Store(getTargetContext()).load();
    }
    private void counts(int plans,int events,int measures) throws Exception {
        JSONObject o=readJournal();
        require(o.getJSONArray("plans").length()==plans,"plan count "+plans);
        require(o.getJSONArray("events").length()==events,"event count "+events);
        require(o.getJSONArray("measurements").length()==measures,"measurement count "+measures);
    }
    private void addPlan() {
        click("＋ Add medication schedule","＋ Medikament planen");
        input(PLAN,"Medication (your name)","Medikament (eigener Name)");
        input("1","Prescribed strength / dose, number","Verordnete Stärke / Dosis als Zahl");
        input("test-unit","Unit e.g. mg","Einheit z. B. mg");
        input("1","Prescribed quantity per occurrence","Verordnete Anzahl pro Termin");
        input("08:00","Time HH:mm (daily)","Uhrzeit HH:mm (täglich)");
        // Use the date already initialized by the application on this emulator.
        click("Save schedule","Plan speichern");
    }
    private void correctionTaken() {
        click("Correct entry","Eintrag korrigieren");
        dialogClick("Taken","Genommen");
        dialogClick("Save","Speichern");
    }
    private void writePhase() throws Exception {
        launch();
        counts(0,0,0);
        addPlan();
        counts(1,0,0);
        require(hasTextContaining(PLAN),"synthetic generated occurrence shown");
        // Repeat exact same plan through UI. It must not create another occurrence.
        click("Overview","Zur Übersicht");addPlan();
        dialogClick("OK");
        click("Back","Zurück");
        counts(1,0,0);
        click("📅 Medication calendar","📅 Einnahmekalender");
        require(hasText("Unconfirmed","Nicht bestätigt"),"unconfirmed distinct from NOT_TAKEN");
        // An explicit uncertain state is not a recorded dose.
        click("? Unsure","? Unsicher");
        dialogClick("Save","Speichern");
        counts(1,1,0);
        JSONObject uncertain=readJournal().getJSONArray("events").getJSONObject(0);
        require("UNSURE".equals(uncertain.getString("status")),"uncertain event stored exactly");
        require(uncertain.isNull("supersedes"),"first event has no predecessor");
        require(!hasText("✓ Taken","✓ Genommen"),"duplicate normal confirmation button no longer offered");
        correctionTaken();
        counts(1,2,0);
        JSONObject corrected=readJournal().getJSONArray("events").getJSONObject(1);
        require("TAKEN".equals(corrected.getString("status")),"explicit correction saved");
        require(uncertain.getString("occurrence").equals(corrected.getString("occurrence")),"same stable occurrence ID after correction");
        require(uncertain.getString("id").equals(corrected.getString("supersedes")),"correction links predecessor");
        // Reconfirming an unchanged status via correction must be idempotent.
        correctionTaken();
        counts(1,2,0);
        click("View history","Verlauf ansehen");
        require(hasText("Initial record","Erster Eintrag"),"history displays initial record");
        require(hasText("Correction of a prior record","Korrektur eines früheren Eintrags"),"history displays correction");
        click("Back","Zurück");click("Overview","Zur Übersicht");
        // Child view and glucose entry, with exact separately selected unit.
        click("Settings / data","Einstellungen / Daten");click("Enable child mode","Kindermodus einschalten");
        click("Back","Zurück");click("Record measurements","Messwerte erfassen");
        require(hasText("My measurement book","Mein Messbuch"),"child-mode heading");
        click("🩸 Blood glucose (mmol/L)","🩸 Blutzucker (mmol/L)");
        input("5.4","Measured value","Messwert");
        input("Synthetic QA only","Optional context (e.g. before food)","Kontext optional (z. B. vor dem Essen)");
        click("Save measurement","Messwert speichern");dialogClick("OK");
        counts(1,2,1);
        JSONObject m=readJournal().getJSONArray("measurements").getJSONObject(0);
        require("glucose".equals(m.getString("type")),"glucose type stored");
        require("mmol/L".equals(m.getString("unit")) && "5.4".equals(m.getString("value")),"exact unit and decimal retained");
        click("Back","Zurück");click("View measurements","Messwerte ansehen");
        require(hasTextContaining("5.4 mmol/L"),"actual history displays value and unit");
        // Exercise real Android storage, not merely in-memory assertions.
        java.io.File encrypted=new java.io.File(getTargetContext().getNoBackupFilesDir(),"journal.v1.aes");
        require(encrypted.isFile() && encrypted.length()>29,"actual encrypted journal file exists");
        byte[] bytes;
        try(java.io.FileInputStream in=new java.io.FileInputStream(encrypted)){
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);bytes=out.toByteArray();
        }
        require(bytes[0]==1,"encrypted file envelope version");
        require(!new String(bytes,java.nio.charset.StandardCharsets.ISO_8859_1).contains(PLAN),"plan text not plaintext in stored file");
        click("Back","Zurück");click("Settings / data","Einstellungen / Daten");
        click("System / light / dark","System / Hell / Dunkel");
        dialogClick("Dark","Dunkel");
        // Activity recreates after theme selection. Do not retain or manipulate that stale Activity.
        long until=SystemClock.uptimeMillis()+15000L;
        boolean homeAgain=false;
        while(SystemClock.uptimeMillis()<until){
            if(find(getUiAutomation().getRootInActiveWindow(),"Gesundheitsbuch · QA")!=null){homeAgain=true;break;}
            SystemClock.sleep(200L);
        }
        require(homeAgain,"home visible again after dark-theme recreation");
    }
    private void readPhase() throws Exception {
        launch();
        counts(1,2,1);
        JSONObject o=readJournal();
        JSONArray events=o.getJSONArray("events");
        JSONObject first=events.getJSONObject(0),last=events.getJSONObject(1);
        require("UNSURE".equals(first.getString("status"))&&"TAKEN".equals(last.getString("status")),"both states survive force-stop");
        AtomicReference<Integer> bg=new AtomicReference<>(0xffffffff);
        runOnMainSync(()->{
            android.content.res.TypedArray attributes=current.obtainStyledAttributes(new int[]{android.R.attr.colorBackground});
            try{bg.set(attributes.getColor(0,0xffffffff));}finally{attributes.recycle();}
        });
        int color=bg.get();
        require((android.graphics.Color.red(color)+android.graphics.Color.green(color)+android.graphics.Color.blue(color))/3<128,"dark platform theme restored after force-stop");
        require(first.getString("id").equals(last.getString("supersedes")),"audit chain survives force-stop");
        click("📅 Medication calendar","📅 Einnahmekalender");
        java.time.LocalDate scheduledDate=java.time.LocalDate.parse(o.getJSONArray("plans").getJSONObject(0).getString("start"));
        long days=java.time.temporal.ChronoUnit.DAYS.between(scheduledDate,java.time.LocalDate.now());
        if(days==1)click("Previous day","Vorheriger Tag");
        else require(days==0,"test stayed within one local calendar boundary");
        require(hasText(scheduledDate.toString()),"reopened selected occurrence date");
        require(hasTextContaining(PLAN)&&(hasTextContaining("✓ Taken ·")||hasTextContaining("✓ Genommen ·")),"reopened calendar shows taken occurrence");
        require(!hasText("✓ Taken","✓ Genommen"),"reopened calendar does not offer normal confirmation again");
        click("View history","Verlauf ansehen");
        require(hasText("Correction of a prior record","Korrektur eines früheren Eintrags"),"reopened history shows correction");
        click("Back","Zurück");click("Overview","Zur Übersicht");
        click("View measurements","Messwerte ansehen");
        require(hasTextContaining("5.4 mmol/L"),"reopened measurement journal displays value and unit");
        click("Back","Zurück");click("Record measurements","Messwerte erfassen");
        require(hasText("My measurement book","Mein Messbuch"),"child mode preference survives force-stop");
    }
}
