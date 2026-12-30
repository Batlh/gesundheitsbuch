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
            require(dialogLabelMatches("SAVE","Save","Speichern")&&dialogLabelMatches("SPEICHERN","Save","Speichern"),"Android transformed dialog labels recognized");
            require(!dialogLabelMatches("Save schedule","Save","Speichern")&&!dialogLabelMatches("CANCEL","Save","Speichern"),"nearby unrelated controls rejected");
            String phase=args==null?"":args.getString("phase","");
            if ("write".equals(phase)) writePhase();
            else if ("read".equals(phase)) readPhase();
            else if ("saf-cancel-export".equals(phase)) safCancelExport();
            else if ("saf-export".equals(phase)) safExport();
            else if ("saf-import".equals(phase)) safImport();
            else if ("saf-reopen".equals(phase)) safReopen();
            else if ("saf-reject".equals(phase)) safReject();
            else throw new AssertionError("Explicit approved QA phase required");
            result.putString("stream","\nGHJ_QA_PASS phase="+phase+" checks="+checks+"\n");
            finish(Activity.RESULT_OK,result);
        } catch(Throwable failure) {
            String diagnostic="";
            if(!String.valueOf(failure.getMessage()).contains("UI_DIAG")){
                try{diagnostic=dialogDiagnostics(getUiAutomation(),new String[0],new String[0]);}
                catch(Throwable unavailable){diagnostic="UI_DIAG unavailable: "+unavailable.getClass().getSimpleName();}
            }
            result.putString("stream","\nGHJ_QA_FAIL "+failure+"\n"+android.util.Log.getStackTraceString(failure)+"\n"+diagnostic+"\n");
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
    // Android 13 reports TextView.mTransformed to accessibility. Material dialog
    // buttons use textAllCaps; SAVE and Save are the same exact semantic label.
    static boolean dialogLabelMatches(CharSequence actual,String... options) {
        if(actual==null)return false;
        for(String expected:options)if(expected.equalsIgnoreCase(actual.toString()))return true;
        return false;
    }
    private AccessibilityNodeInfo findDialogLabel(AccessibilityNodeInfo node,String... options) {
        if(node==null)return null;
        if(node.isVisibleToUser()&&dialogLabelMatches(node.getText(),options))return node;
        for(int i=0;i<node.getChildCount();i++){
            AccessibilityNodeInfo match=findDialogLabel(node.getChild(i),options);
            if(match!=null)return match;
        }
        return null;
    }
    private boolean ownNode(AccessibilityNodeInfo node) {
        return node!=null && PKG.contentEquals(node.getPackageName()==null?"":node.getPackageName());
    }
    // Diagnostic text is allowlisted to fixed UI labels supplied by the test.
    // No user-entered text, timestamps, journal bytes, keys or screenshots logged.
    private String safeLabel(CharSequence text,String[] markers,String[] labels) {
        if(text==null)return "none";
        if(dialogLabelMatches(text,markers)||dialogLabelMatches(text,labels))return text.toString();
        return "<redacted length="+text.length()+">";
    }
    private void describe(AccessibilityNodeInfo n,StringBuilder out,int[] remaining,String[] markers,String[] labels) {
        if(n==null||remaining[0]--<=0)return;
        out.append("UI_NODE own=").append(ownNode(n))
            .append(" class=").append(n.getClassName())
            .append(" id=").append(n.getViewIdResourceName())
            .append(" visible=").append(n.isVisibleToUser())
            .append(" clickable=").append(n.isClickable())
            .append(" enabled=").append(n.isEnabled())
            .append(" text=").append(safeLabel(n.getText(),markers,labels)).append('\n');
        for(int i=0;i<n.getChildCount()&&remaining[0]>0;i++)describe(n.getChild(i),out,remaining,markers,labels);
    }
    private String dialogDiagnostics(UiAutomation automation,String[] markers,String[] labels) {
        try {
            AccessibilityNodeInfo root=automation.getRootInActiveWindow();
            if(root==null)return "UI_DIAG no active root";
            StringBuilder out=new StringBuilder("UI_DIAG activeRootOwn="+ownNode(root)+" markerVisible="+(findDialogLabel(root,markers)!=null)+"\n");
            describe(root,out,new int[]{70},markers,labels);
            return out.toString();
        } catch(Throwable ex) {
            return "UI_DIAG unavailable: "+ex.getClass().getSimpleName();
        }
    }
    private void dialogAction(boolean positive,String[] markers,String... options) {
        UiAutomation automation=getUiAutomation();
        android.accessibilityservice.AccessibilityServiceInfo info=automation.getServiceInfo();
        if(info==null)throw new AssertionError("Android accessibility service info unavailable");
        info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        automation.setServiceInfo(info);
        long deadline=SystemClock.uptimeMillis()+15000L;
        while(SystemClock.uptimeMillis()<deadline) {
            AccessibilityNodeInfo root=automation.getRootInActiveWindow();
            if(ownNode(root)&&findDialogLabel(root,markers)!=null) {
                AccessibilityNodeInfo label=null;
                if(positive) {
                    // Only the framework positive button, never a generic OK/coordinate fallback.
                    for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByViewId("android:id/button1")){
                        if(ownNode(n)&&n.isVisibleToUser()&&"android.widget.Button".contentEquals(n.getClassName()==null?"":n.getClassName())
                                &&dialogLabelMatches(n.getText(),options)){
                            label=n;break;
                        }
                    }
                } else {
                    label=findDialogLabel(root,options);
                }
                if(ownNode(label)&&label.isEnabled()) {
                    AccessibilityNodeInfo target=label;
                    // List items may place their click listener on the parent row.
                    if(!positive)while(ownNode(target)&&!target.isClickable())target=target.getParent();
                    if(ownNode(target)&&target.isVisibleToUser()&&target.isClickable()&&target.isEnabled()){
                        final String displayed=label.getText().toString();
                        final String resourceId=target.getViewIdResourceName();
                        if(target.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                            sendStatus(0,status("DIALOG_ACTION label="+displayed+" id="+resourceId+" positive="+positive));
                            waitForIdleSync();return;
                        }
                    }
                }
            }
            SystemClock.sleep(200L);
        }
        throw new AssertionError("Dialog accessibility action unavailable: "+String.join(" / ",options)
                +" in "+String.join(" / ",markers)+"\n"+dialogDiagnostics(automation,markers,options));
    }
    private void dialogPositive(String[] markers,String... options) {
        dialogAction(true,markers,options);
    }
    private void dialogChoice(String[] markers,String... options) {
        dialogAction(false,markers,options);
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
        dialogChoice(new String[]{"Correction, not a new dose","Korrektur, keine neue Einnahme"},"Taken","Genommen");
        dialogPositive(new String[]{"Correct your record?","Protokoll korrigieren?"},"Save","Speichern");
    }
    private void writePhase() throws Exception {
        launch();
        counts(0,0,0);
        addPlan();
        counts(1,0,0);
        require(hasTextContaining(PLAN),"synthetic generated occurrence shown");
        // Repeat exact same plan through UI. It must not create another occurrence.
        click("Overview","Zur Übersicht");addPlan();
        dialogPositive(new String[]{"A schedule with this name and time already exists.","Ein gleichnamiger Plan zur gleichen Zeit besteht bereits."},"OK");
        click("Back","Zurück");
        counts(1,0,0);
        click("📅 Medication calendar","📅 Einnahmekalender");
        require(hasText("Unconfirmed","Nicht bestätigt"),"unconfirmed distinct from NOT_TAKEN");
        // An explicit uncertain state is not a recorded dose.
        click("? Unsure","? Unsicher");
        dialogPositive(new String[]{"Confirm record?","Eintrag bestätigen?"},"Save","Speichern");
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
        click("Save measurement","Messwert speichern");dialogPositive(new String[]{"Value recorded.","Wert aufgezeichnet."},"OK");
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
        Activity priorActivity=current;
        ActivityMonitor recreation=addMonitor("io.github.batlh.gesundheitsbuch.MainActivity",null,false);
        dialogChoice(new String[]{"Appearance","Darstellung"},"Dark","Dunkel");
        // Match a newly created Activity, not a stale accessibility root or prior Activity.
        Activity replacement=waitForMonitorWithTimeout(recreation,15000L);
        require(replacement!=null && replacement!=priorActivity,"theme choice creates a new Activity instance");
        current=replacement;
        waitForIdleSync();
        long until=SystemClock.uptimeMillis()+15000L;
        boolean homeAgain=false;
        while(SystemClock.uptimeMillis()<until){
            if(find(getUiAutomation().getRootInActiveWindow(),"Gesundheitsbuch · QA")!=null){homeAgain=true;break;}
            SystemClock.sleep(200L);
        }
        require(homeAgain,"home visible again after dark-theme recreation");
        checkDarkTheme("after-recreate");
    }

    // Inspect only the synthetic QA application's known preference keys.
    // SharedPreferencesImpl restores .bak before XML if an atomic write was interrupted.
    private String[] persistedDisplayPreferences() {
        java.io.File prefs=new java.io.File(new java.io.File(current.getDataDir(),"shared_prefs"),
                current.getLocalClassName()+".xml");
        java.io.File backup=new java.io.File(prefs.getPath()+".bak");
        String theme="missing",child="missing";
        boolean recovering=backup.isFile();
        if(recovering)prefs=backup;
        if(!prefs.isFile())return new String[]{theme,child,"missing",Boolean.toString(recovering)};
        try(java.io.FileInputStream in=new java.io.FileInputStream(prefs)) {
            org.xmlpull.v1.XmlPullParser parser=android.util.Xml.newPullParser();
            parser.setInput(in,"UTF-8");
            for(int event=parser.getEventType();event!=org.xmlpull.v1.XmlPullParser.END_DOCUMENT;event=parser.next()){
                if(event!=org.xmlpull.v1.XmlPullParser.START_TAG)continue;
                String name=parser.getAttributeValue(null,"name");
                if("string".equals(parser.getName())&&"theme".equals(name))theme=safeTheme(parser.nextText());
                else if("boolean".equals(parser.getName())&&"child".equals(name)){
                    String value=parser.getAttributeValue(null,"value");
                    child="true".equals(value)?"true":"false".equals(value)?"false":"invalid";
                }
            }
            return new String[]{theme,child,"read",Boolean.toString(recovering)};
        }catch(Exception e){return new String[]{"unreadable","unreadable",e.getClass().getSimpleName(),Boolean.toString(recovering)};}
    }
    private static String safeTheme(String value){
        return "system".equals(value)||"light".equals(value)||"dark".equals(value)?value:"missing".equals(value)?"missing":"invalid";
    }
    private static int meanRgb(int color){
        return (android.graphics.Color.red(color)+android.graphics.Color.green(color)+android.graphics.Color.blue(color))/3;
    }
    private static double channel(double x){return x<=0.04045?x/12.92:Math.pow((x+0.055)/1.055,2.4);}
    private static double luminance(int color){
        return .2126*channel(android.graphics.Color.red(color)/255.0)
                +.7152*channel(android.graphics.Color.green(color)/255.0)
                +.0722*channel(android.graphics.Color.blue(color)/255.0);
    }
    private static int composite(int foreground,int background){
        int a=android.graphics.Color.alpha(foreground);
        return android.graphics.Color.rgb(
                (android.graphics.Color.red(foreground)*a+android.graphics.Color.red(background)*(255-a)+127)/255,
                (android.graphics.Color.green(foreground)*a+android.graphics.Color.green(background)*(255-a)+127)/255,
                (android.graphics.Color.blue(foreground)*a+android.graphics.Color.blue(background)*(255-a)+127)/255);
    }
    private static double contrast(int foreground,int background){
        double one=luminance(composite(foreground,background)),two=luminance(background);
        return (Math.max(one,two)+.05)/(Math.min(one,two)+.05);
    }
    private static String hexColor(int color){return String.format(java.util.Locale.ROOT,"#%08x",color);}
    private void checkDarkTheme(String checkpoint){
        // No screenshot, file export, journal values, identifiers or secret material.
        // Capture visible UI colors in memory, at the title row's blank left padding.
        String[] disk=persistedDisplayPreferences();
        AtomicReference<String> memory=new AtomicReference<>("missing");
        AtomicReference<Boolean> child=new AtomicReference<>(false);
        int[] values={0xffffffff,0,0,0,0,0,0,0};
        String[] windowType={"unresolved"};
        boolean[] valid={false,false};
        runOnMainSync(()->{
            android.content.SharedPreferences pref=current.getPreferences(Context.MODE_PRIVATE);
            memory.set(safeTheme(pref.getString("theme","missing")));
            child.set(pref.getBoolean("child",false));
            values[3]=current.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            android.util.TypedValue window=new android.util.TypedValue();
            if(current.getTheme().resolveAttribute(android.R.attr.windowBackground,window,true)){
                values[4]=window.resourceId;values[5]=window.type;values[6]=window.data;
                windowType[0]=Integer.toString(window.type);
            }
            android.content.res.TypedArray attributes=current.obtainStyledAttributes(new int[]{android.R.attr.colorBackground});
            try{valid[0]=attributes.hasValue(0);values[0]=attributes.getColor(0,0xffffffff);}finally{attributes.recycle();}
            TextView title=null;
            for(View view:views())if(view instanceof TextView && view.isShown()
                    && matches(((TextView)view).getText().toString(),"Gesundheitsbuch · QA")){
                title=(TextView)view;break;
            }
            if(title==null)return;
            values[1]=title.getCurrentTextColor();
            View decor=current.getWindow().getDecorView();
            int[] titlePos=new int[2],decorPos=new int[2];
            title.getLocationInWindow(titlePos);decor.getLocationInWindow(decorPos);
            // The MainActivity's body has 18dp horizontal padding: x=title left - 2
            // lies on the underlying displayed background, not the glyphs/button.
            int x=titlePos[0]-decorPos[0]-2, y=titlePos[1]-decorPos[1]+title.getHeight()/2;
            if(decor.getWidth()<=0||decor.getHeight()<=0||x<0||y<0
                    ||x>=decor.getWidth()||y>=decor.getHeight())return;
            android.graphics.Bitmap pixel=android.graphics.Bitmap.createBitmap(1,1,android.graphics.Bitmap.Config.ARGB_8888);
            try{
                android.graphics.Canvas canvas=new android.graphics.Canvas(pixel);
                canvas.translate(-x,-y);
                decor.draw(canvas);
                values[2]=pixel.getPixel(0,0);
                valid[1]=android.graphics.Color.alpha(values[2])==255;
            }finally{pixel.recycle();}
        });
        double ratio=contrast(values[1],values[2]);
        sendStatus(0,status("THEME_DIAG checkpoint="+checkpoint+" memory.theme="+memory.get()
                +" disk.theme="+disk[0]+" memory.child="+child.get()+" disk.child="+disk[1]
                +" disk.status="+disk[2]+" backupPresent="+disk[3]+" systemUiModeNight="+values[3]
                +" attr.colorBackground="+hexColor(values[0])+" attr.present="+valid[0]
                +" attr.windowBackground.resource="+values[4]+" attr.windowBackground.type="+windowType[0]
                +" attr.windowBackground.data="+hexColor(values[6])
                +" rendered.background="+hexColor(values[2])+" pixel.opaque="+valid[1]
                +" title.textColor="+hexColor(values[1])+" title.contrast="+String.format(java.util.Locale.ROOT,"%.3f",ratio)));
        require("dark".equals(memory.get()),"explicit dark preference in Activity memory "+checkpoint);
        require("dark".equals(disk[0]),"explicit dark preference persisted on disk "+checkpoint);
        require(child.get()&&"true".equals(disk[1]),"child preference persisted in memory and disk "+checkpoint);
        require(valid[0]&&meanRgb(values[0])<128,checkpoint.equals("after-force-stop")
                ?"dark platform theme restored after force-stop":"dark platform theme applied after recreation");
        require(valid[1]&&meanRgb(values[2])<128,"rendered opaque title-row background is dark "+checkpoint);
        require(ratio>=4.5,"actual title color has readable contrast on rendered dark background "+checkpoint);
    }

    private void readPhase() throws Exception {
        launch();
        counts(1,2,1);
        JSONObject o=readJournal();
        JSONArray events=o.getJSONArray("events");
        JSONObject first=events.getJSONObject(0),last=events.getJSONObject(1);
        require("UNSURE".equals(first.getString("status"))&&"TAKEN".equals(last.getString("status")),"both states survive force-stop");
        checkDarkTheme("after-force-stop");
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

    // Native SAF UI regression. All file operations are limited to one synthetic
    // file on a fresh CI emulator, never a user's phone or a real health record.
    private static final String SAF_NAME="ghj-r01-qa-boundary.json";
    private static final int CAP=16*1024*1024;
    private boolean pickerNode(AccessibilityNodeInfo n){
        if(n==null||n.getPackageName()==null)return false;
        String p=n.getPackageName().toString();
        return p.equals("com.android.documentsui")||p.equals("com.google.android.documentsui");
    }
    private AccessibilityNodeInfo awaitPicker(){
        long end=SystemClock.uptimeMillis()+20000L;
        while(SystemClock.uptimeMillis()<end){
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(pickerNode(root))return root;
            SystemClock.sleep(150L);
        }
        throw new AssertionError("Native DocumentsUI never opened");
    }
    private AccessibilityNodeInfo pickerFind(AccessibilityNodeInfo n,String id,String label,String desc,boolean edit){
        if(n==null)return null;
        if(pickerNode(n)&&n.isVisibleToUser()
                &&(id==null||id.equals(n.getViewIdResourceName()))
                &&(label==null||dialogLabelMatches(n.getText(),label))
                &&(desc==null||dialogLabelMatches(n.getContentDescription(),desc))
                &&(!edit||n.isEditable()))return n;
        for(int i=0;i<n.getChildCount();i++){
            AccessibilityNodeInfo found=pickerFind(n.getChild(i),id,label,desc,edit);
            if(found!=null)return found;
        }
        return null;
    }
    private AccessibilityNodeInfo awaitPickerControl(String id,String label,String desc,boolean edit){
        long end=SystemClock.uptimeMillis()+20000L;
        while(SystemClock.uptimeMillis()<end){
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(pickerNode(root)){
                AccessibilityNodeInfo hit=pickerFind(root,id,label,desc,edit);
                if(hit!=null&&hit.isEnabled())return hit;
            }
            SystemClock.sleep(150L);
        }
        throw new AssertionError("Native picker control unavailable: "+id+" / "+label+" / "+desc+"\n"
                +dialogDiagnostics(getUiAutomation(),new String[]{"Downloads","Show roots"},new String[]{"Save",SAF_NAME}));
    }
    private void pickerClick(String id,String label,String desc){
        AccessibilityNodeInfo hit=awaitPickerControl(id,label,desc,false);
        AccessibilityNodeInfo target=hit;
        while(pickerNode(target)&&!target.isClickable())target=target.getParent();
        require(pickerNode(target)&&target.isEnabled()&&target.isVisibleToUser()
                &&target.performAction(AccessibilityNodeInfo.ACTION_CLICK),
                "native picker action "+(label!=null?label:desc!=null?desc:id));
        waitForIdleSync();
    }
    private void enablePickerIds(){
        UiAutomation auto=getUiAutomation();
        android.accessibilityservice.AccessibilityServiceInfo info=auto.getServiceInfo();
        if(info==null)throw new AssertionError("No accessibility service info");
        info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        auto.setServiceInfo(info);
    }
    private void awaitOwn(String... labels){
        long end=SystemClock.uptimeMillis()+60000L;
        while(SystemClock.uptimeMillis()<end){
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(ownNode(root)&&findDialogLabel(root,labels)!=null){waitForIdleSync();return;}
            SystemClock.sleep(200L);
        }
        throw new AssertionError("Expected app window did not return: "+String.join(" / ",labels)
                +"\n"+dialogDiagnostics(getUiAutomation(),labels,new String[0]));
    }
    private void negativeDialog(String[] markers){
        long end=SystemClock.uptimeMillis()+15000L;
        while(SystemClock.uptimeMillis()<end){
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(ownNode(root)&&findDialogLabel(root,markers)!=null)
                for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByViewId("android:id/button2")){
                    if(ownNode(n)&&n.isVisibleToUser()&&n.isEnabled()&&n.isClickable()
                            &&dialogLabelMatches(n.getText(),"Cancel","Abbrechen")
                            &&n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                        waitForIdleSync();require(true,"explicit cancel confirmation");return;
                    }
                }
            SystemClock.sleep(150L);
        }
        throw new AssertionError("Expected cancellation control unavailable");
    }
    private void nativeBack(){
        require(pickerNode(awaitPicker()),"native picker active before cancel");
        // Back can first hide the DocumentsUI filename keyboard.
        for(int attempt=0;attempt<3;attempt++){
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(ownNode(root)){require(true,"native Back cancels picker");return;}
            if(!pickerNode(root))throw new AssertionError("Unexpected window during native cancellation");
            long now=SystemClock.uptimeMillis();
            boolean sent=getUiAutomation().injectInputEvent(new android.view.KeyEvent(now,now,android.view.KeyEvent.ACTION_DOWN,android.view.KeyEvent.KEYCODE_BACK,0),true)
                &&getUiAutomation().injectInputEvent(new android.view.KeyEvent(now,SystemClock.uptimeMillis(),android.view.KeyEvent.ACTION_UP,android.view.KeyEvent.KEYCODE_BACK,0),true);
            if(!sent)throw new AssertionError("Native Back injection failed");
            long until=SystemClock.uptimeMillis()+1500;
            while(SystemClock.uptimeMillis()<until){
                if(ownNode(getUiAutomation().getRootInActiveWindow())){require(true,"native Back cancels picker");return;}
                SystemClock.sleep(150);
            }
        }
        throw new AssertionError("Native picker did not cancel");
    }
    private String pickerId(AccessibilityNodeInfo root,String suffix){
        return root.getPackageName()+":id/"+suffix;
    }
    private boolean samePicker(AccessibilityNodeInfo root,String packageName){
        return pickerNode(root)&&packageName.contentEquals(root.getPackageName());
    }
    private AccessibilityNodeInfo visibleDrawer(AccessibilityNodeInfo root){
        return pickerFind(root,pickerId(root,"roots_list"),null,null,false);
    }
    private boolean drawerClosed(AccessibilityNodeInfo root){
        // AOSP may retain underlying directory nodes while the drawer is open.
        return visibleDrawer(root)==null&&pickerFind(root,null,null,"Hide roots",false)==null
                &&pickerFind(root,null,null,"Show roots",false)!=null;
    }
    private boolean downloadsBreadcrumb(AccessibilityNodeInfo root){
        AccessibilityNodeInfo crumbs=pickerFind(root,pickerId(root,"horizontal_breadcrumb"),null,null,false);
        if(crumbs==null)return false;
        // Exact top-level Downloads, not a parent breadcrumb of another folder.
        return countPickerId(crumbs,pickerId(root,"breadcrumb_text"))==1
                &&pickerFind(crumbs,pickerId(root,"breadcrumb_text"),"Downloads",null,false)!=null;
    }
    private int countPickerId(AccessibilityNodeInfo node,String id){
        if(node==null)return 0;
        int count=pickerNode(node)&&node.isVisibleToUser()&&id.equals(node.getViewIdResourceName())?1:0;
        for(int i=0;i<node.getChildCount();i++)count+=countPickerId(node.getChild(i),id);
        return count;
    }
    private boolean downloadsLocation(AccessibilityNodeInfo root){
        if(!drawerClosed(root))return false;
        if(downloadsBreadcrumb(root))return true;
        // The create picker may omit the breadcrumb strip; verify exact toolbar
        // title only if no visible breadcrumb contradicts it.
        AccessibilityNodeInfo crumbs=pickerFind(root,pickerId(root,"horizontal_breadcrumb"),null,null,false);
        if(countPickerId(crumbs,pickerId(root,"breadcrumb_text"))!=0)return false;
        AccessibilityNodeInfo toolbar=pickerFind(root,pickerId(root,"toolbar"),null,null,false);
        return pickerFind(toolbar,null,"Downloads",null,false)!=null;
    }
    private boolean clickablePickerRow(AccessibilityNodeInfo n){
        return pickerNode(n)&&n.isVisibleToUser()&&n.isEnabled()&&n.isClickable();
    }
    private AccessibilityNodeInfo downloadsDrawerRow(AccessibilityNodeInfo root){
        AccessibilityNodeInfo roots=visibleDrawer(root);
        if(roots==null)return null;
        AccessibilityNodeInfo matched=null;
        // Root rows are direct children of the observed native roots_list.
        for(int i=0;i<roots.getChildCount();i++){
            AccessibilityNodeInfo row=roots.getChild(i);
            if(clickablePickerRow(row)&&pickerFind(row,"android:id/title","Downloads",null,false)!=null){
                if(matched!=null)throw new AssertionError("Ambiguous Downloads root rows");
                matched=row;
            }
        }
        return matched;
    }
    private void collectFileRows(AccessibilityNodeInfo node,String itemId,List<AccessibilityNodeInfo> result){
        if(node==null)return;
        if(clickablePickerRow(node)&&itemId.equals(node.getViewIdResourceName())
                &&pickerFind(node,null,SAF_NAME,null,false)!=null){
            result.add(node);return;
        }
        for(int i=0;i<node.getChildCount();i++)collectFileRows(node.getChild(i),itemId,result);
    }
    private AccessibilityNodeInfo exactNativeFileRow(AccessibilityNodeInfo root){
        AccessibilityNodeInfo list=pickerFind(root,pickerId(root,"dir_list"),null,null,false);
        List<AccessibilityNodeInfo> rows=new ArrayList<>();
        collectFileRows(list,pickerId(root,"item_root"),rows);
        if(rows.size()>1)throw new AssertionError("Ambiguous exact QA filename in native directory");
        return rows.isEmpty()?null:rows.get(0);
    }
    private AssertionError pickerStateFailure(String reason){
        return new AssertionError(reason+"\n"+dialogDiagnostics(getUiAutomation(),
                new String[]{"Downloads","Show roots","Hide roots"},new String[]{"Save",SAF_NAME}));
    }
    private void selectDownloads(boolean opening){
        AccessibilityNodeInfo root=awaitPicker();
        String packageName=root.getPackageName().toString();
        // An OPEN_DOCUMENT picker can retain the Downloads directory. Do not
        // reopen the drawer if both exact current breadcrumb and file row prove it.
        if(opening&&drawerClosed(root)&&downloadsBreadcrumb(root)&&exactNativeFileRow(root)!=null){
            require(true,"native Downloads already open with exact QA file row");
            return;
        }
        // CREATE_DOCUMENT retains the existing proven drawer-navigation flow.
        if(visibleDrawer(root)==null&&pickerFind(root,null,null,"Hide roots",false)==null)
            pickerClick(null,null,"Show roots");
        long deadline=SystemClock.uptimeMillis()+20000L;
        boolean selected=false;
        while(SystemClock.uptimeMillis()<deadline){
            root=getUiAutomation().getRootInActiveWindow();
            if(!samePicker(root,packageName))throw pickerStateFailure("Native picker window changed during Downloads navigation");
            if(selected){
                if(downloadsLocation(root)){
                    require(true,"native Downloads drawer row selected; drawer closed and location verified");
                    return;
                }
            }else{
                // Fresh tree on each attempt. Never match the duplicate toolbar
                // or breadcrumb Downloads text, and never retry a successful click.
                AccessibilityNodeInfo row=downloadsDrawerRow(root);
                if(row!=null&&row.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                    selected=true;
                    waitForIdleSync();
                }
            }
            SystemClock.sleep(150L);
        }
        throw pickerStateFailure("Native scoped Downloads drawer action/location unavailable");
    }
    private void beginExport(){
        click("Export JSON backup","JSON-Sicherung exportieren");
        dialogPositive(new String[]{"Export sensitive data?","Sensible Daten exportieren?"},"Choose file","Datei auswählen");
        require(pickerNode(awaitPicker()),"real native CREATE_DOCUMENT picker");
    }
    private void beginImport(){
        click("Import JSON (replace journal)","JSON importieren (Journal ersetzen)");
        dialogPositive(new String[]{"Replace current journal?","Vorhandenes Journal ersetzen?"},"Choose file","Datei auswählen");
        require(pickerNode(awaitPicker()),"real native OPEN_DOCUMENT picker");
    }
    private void saveNativeFile(){
        selectDownloads(false);
        AccessibilityNodeInfo name=awaitPickerControl("android:id/title",null,null,true);
        Bundle value=new Bundle();
        value.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,SAF_NAME);
        require(name.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,value),"native filename input");
        require(awaitPickerControl("android:id/title",SAF_NAME,null,true)!=null,"native exact filename");
        pickerClick("android:id/button1","Save",null);
        awaitOwn("Settings and data","Einstellungen und Daten");
    }
    private void openNativeFile(){
        selectDownloads(true);
        String packageName=awaitPicker().getPackageName().toString();
        long deadline=SystemClock.uptimeMillis()+20000L;
        while(SystemClock.uptimeMillis()<deadline){
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(!samePicker(root,packageName)||!downloadsLocation(root))
                throw pickerStateFailure("Native picker left verified Downloads before file selection");
            AccessibilityNodeInfo row=exactNativeFileRow(root);
            if(row!=null&&row.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
                require(true,"native exact QA filename selected from Downloads item row");
                waitForIdleSync();return;
            }
            SystemClock.sleep(150L);
        }
        throw pickerStateFailure("Native Downloads exact QA file row unavailable");
    }
    private java.io.File journalFile(){return new java.io.File(getTargetContext().getNoBackupFilesDir(),"journal.v1.aes");}
    private static String hexDigest(byte[] bytes){
        StringBuilder out=new StringBuilder();for(byte b:bytes)out.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return out.toString();
    }
    private static String shaBytes(byte[] bytes)throws Exception{return hexDigest(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));}
    private static String shaFile(java.io.File file)throws Exception{
        java.security.MessageDigest d=java.security.MessageDigest.getInstance("SHA-256");
        try(java.io.InputStream in=new java.io.FileInputStream(file)){
            byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)d.update(buf,0,n);
        }return hexDigest(d.digest());
    }
    private java.io.File expectedDigestFile(){return new java.io.File(getTargetContext().getCacheDir(),"qa-saf-expected-sha.txt");}
    private void writeExpected(String digest)throws Exception{
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(expectedDigestFile())){out.write(digest.getBytes(java.nio.charset.StandardCharsets.US_ASCII));}
    }
    private String expectedDigest()throws Exception{
        try(java.io.FileInputStream in=new java.io.FileInputStream(expectedDigestFile())){
            String value=new String(in.readNBytes(65),java.nio.charset.StandardCharsets.US_ASCII);
            if(!value.matches("[0-9a-f]{64}"))throw new AssertionError("QA digest missing");
            return value;
        }
    }
    private static JSONObject syntheticMeasurement(int seq,String context)throws Exception{
        return new JSONObject().put("id",new java.util.UUID(0x0000000000004000L,0x8000000000000000L+seq).toString())
                .put("type","glucose").put("unit","mmol/L").put("value","5.4")
                .put("recordedAt","2027-01-01T10:00:00Z").put("zone","UTC").put("context",context);
    }
    private static byte[] rawJson(JSONObject o){return o.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);}
    private static String fillBytes(int bytes){
        if(bytes<0||bytes>1500)throw new IllegalArgumentException("fixture fill");
        StringBuilder b=new StringBuilder();
        for(int i=0;i<bytes/3;i++)b.append('界');
        if(bytes%3==2)b.append('é');else if(bytes%3==1)b.append('x');
        if(b.length()>500)throw new AssertionError("fixture context length");
        return b.toString();
    }
    private JSONObject exactCapJournal()throws Exception{
        JSONObject journal=new Store(getTargetContext()).blank();
        JSONArray a=journal.getJSONArray("measurements");
        int size=rawJson(journal).length,seq=1;
        String filled=fillBytes(1500);
        while(CAP-size>3000){
            JSONObject m=syntheticMeasurement(seq++,filled);
            size+=rawJson(m).length+(a.length()==0?0:1);a.put(m);
        }
        JSONObject m1=syntheticMeasurement(seq++,""),m2=syntheticMeasurement(seq++,"");
        int payload=CAP-size-rawJson(m1).length-rawJson(m2).length-2;
        int b1=payload/2,b2=payload-b1;
        require(b1>0&&b2>0&&b1<1499&&b2<1499,"Android fixture remainder within bounds");
        m1.put("context",fillBytes(b1));m2.put("context",fillBytes(b2));a.put(m1).put(m2);
        return journal;
    }
    private void seedBoundary()throws Exception{
        JSONObject o=exactCapJournal();
        byte[] compact=Store.encodeCompact(o);
        require(Store.MAX_JOURNAL_BYTES==CAP&&compact.length==CAP,"actual Android serializer schema-valid exactly 16777216 bytes");
        String digest=shaBytes(compact);
        writeExpected(digest);compact=null;
        sendStatus(0,status("SAF_EXPECTED_SHA256="+digest));
        new Store(getTargetContext()).save(o);
        require(journalFile().length()==CAP+29L,"actual encrypted exact-cap envelope size");
    }
    private void seedSmall()throws Exception{
        Store store=new Store(getTargetContext());
        JSONObject small=store.blank();
        small.getJSONArray("measurements").put(syntheticMeasurement(1,"QA sentinel only"));
        store.save(small);
    }
    private String currentModelDigest()throws Exception{
        // Read actual Activity model, not an independently constructed fixture.
        return shaBytes(Store.encodeCompact(((MainActivity)current).data));
    }
    // Host runner verifies fixed synthetic output absence before and after this
    // phase, because reading a UiAutomation shell pipe hung on real API33 CI.
    private void safCancelExport()throws Exception{
        sendStatus(0,status("SAF_STAGE seed exact Android boundary fixture"));
        seedBoundary();launch();enablePickerIds();
        String encryptedBefore=shaFile(journalFile());
        require(expectedDigest().equals(currentModelDigest()),"actual Activity reopens exact-cap journal");
        click("Settings / data","Einstellungen / Daten");
        beginExport();nativeBack();awaitOwn("Settings and data","Einstellungen und Daten");
        require(encryptedBefore.equals(shaFile(journalFile())),"picker cancellation leaves encrypted journal byte-identical");
    }
    private void safExport()throws Exception{
        launch();enablePickerIds();
        String encryptedBefore=shaFile(journalFile());
        require(expectedDigest().equals(currentModelDigest()),"exact-cap journal remains intact after cancellation and force-stop");
        click("Settings / data","Einstellungen / Daten");
        beginExport();saveNativeFile();
        require(encryptedBefore.equals(shaFile(journalFile())),"successful export leaves encrypted journal byte-identical");
        // Host runner verifies actual native output byte length and digest.
    }
    private void safImport()throws Exception{
        // Host runner proves native file length and digest immediately before this phase.
        seedSmall();launch();enablePickerIds();
        String encryptedBefore=shaFile(journalFile()),modelBefore=currentModelDigest();
        click("Settings / data","Einstellungen / Daten");
        beginImport();openNativeFile();
        awaitOwn("Replace with validated file?","Geprüfte Datei ersetzen?");
        require(encryptedBefore.equals(shaFile(journalFile())),"validation alone does not modify encrypted journal");
        negativeDialog(new String[]{"Replace with validated file?","Geprüfte Datei ersetzen?"});
        awaitOwn("Settings and data","Einstellungen und Daten");
        require(encryptedBefore.equals(shaFile(journalFile()))&&modelBefore.equals(currentModelDigest()),"explicit replacement cancellation preserves encrypted file and model");
        beginImport();openNativeFile();
        awaitOwn("Replace with validated file?","Geprüfte Datei ersetzen?");
        dialogPositive(new String[]{"Replace with validated file?","Geprüfte Datei ersetzen?"},"Replace","Ersetzen");
        awaitOwn("Gesundheitsbuch · QA");
        require(journalFile().length()==CAP+29L&&!encryptedBefore.equals(shaFile(journalFile())),"explicit replacement commits actual encrypted exact-cap journal");
        require(expectedDigest().equals(currentModelDigest()),"native imported model matches exported UTF-8 bytes");
    }
    private void safReopen()throws Exception{
        launch();
        require(journalFile().length()==CAP+29L,"exact-cap encrypted journal survives force-stop");
        require(expectedDigest().equals(currentModelDigest()),"restored journal after fresh process matches native export");
    }
    private void safReject()throws Exception{
        // Host runner verifies exact-cap source, appends one whitespace byte, and
        // verifies the cap+1 byte length before invoking this fresh process.
        seedSmall();launch();enablePickerIds();
        String encryptedBefore=shaFile(journalFile()),modelBefore=currentModelDigest();
        click("Settings / data","Einstellungen / Daten");
        beginImport();openNativeFile();
        awaitOwn("Not saved","Nicht gespeichert");
        require(encryptedBefore.equals(shaFile(journalFile())),"oversize native import leaves actual encrypted file byte-identical");
        require(modelBefore.equals(currentModelDigest()),"oversize native import leaves actual Activity model identical");
        dialogPositive(new String[]{"Not saved","Nicht gespeichert"},"OK");
        require(modelBefore.equals(shaBytes(Store.encodeCompact(readJournal()))),"oversize rejection retains decrypted persisted sentinel");
    }

}
