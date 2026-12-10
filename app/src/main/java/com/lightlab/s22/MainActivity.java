package com.lightlab.s22;
import android.app.Activity;
import android.os.Bundle;
import android.os.Build;
import android.graphics.Color;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;
public class MainActivity extends Activity {
 static {System.loadLibrary("lightlab");}
 private static native String nativeStage(int stage);
 TextView report,header,test;
 Button next;
 int stage=0; boolean white=true;
 final String[] names={"Open DRM devices","Read display resources","Enumerate connectors","Read connector properties","Panel sysfs access"};
 @Override public void onCreate(Bundle b){
  super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  root.setPadding(14,14,14,14);root.setBackgroundColor(0xff17171b);
  header=new TextView(this);header.setTextColor(Color.WHITE);header.setTextSize(20);
  header.setText("LightLab v9 • Shell diagnostics");root.addView(header);
  TextView info=new TextView(this);info.setTextColor(Color.LTGRAY);
  info.setText("Green ticks mean DRM access works, NOT that OLED pixels detect light. All queries are read-only. No ambient light, camera or touch sensing.");
  root.addView(info);
  Button all=new Button(this);all.setText("RUN ALL SAFE TESTS");root.addView(all);
  Button shell=new Button(this);shell.setText("SHIZUKU SHELL TEST");root.addView(shell);shell.setOnClickListener(v->shellTest());
  next=new Button(this);root.addView(next);
  Button toggle=new Button(this);toggle.setText("WHITE / BLACK TEST PATTERN");root.addView(toggle);
  test=new TextView(this);test.setGravity(Gravity.CENTER);test.setText("WHITE");test.setTextColor(Color.BLACK);test.setBackgroundColor(Color.WHITE);
  root.addView(test,new LinearLayout.LayoutParams(-1,0,1));
  ScrollView scroll=new ScrollView(this);report=new TextView(this);report.setTextColor(Color.WHITE);report.setTextSize(13);scroll.addView(report);
  root.addView(scroll,new LinearLayout.LayoutParams(-1,0,3));
  all.setOnClickListener(v->{stage=0;StringBuilder s=new StringBuilder();
   for(int i=0;i<5;i++){String result=runStage(i);s.append(label(i,result)).append(result).append("\n");}
   stage=5;report.setText(s.toString());updateNext();});
  next.setOnClickListener(v->{if(stage<5){String result=runStage(stage);report.append(label(stage,result)+result+"\n");stage++;updateNext();}});
  toggle.setOnClickListener(v->{white=!white;test.setBackgroundColor(white?Color.WHITE:Color.BLACK);test.setTextColor(white?Color.BLACK:Color.WHITE);test.setText(white?"WHITE":"BLACK");});
  report.setText("MODEL: "+Build.MODEL+"\nANDROID: "+Build.VERSION.RELEASE+"\n\nRun tests to identify accessible driver interfaces.\n");
  updateNext();setContentView(root);
 }
 String label(int i,String result){
  boolean ok=i==4?result.contains("READ OK"):i==0?result.contains("DRM_VERSION OK"):i==1?result.contains("GETRESOURCES OK"):i==2?result.contains("connector ")&&!result.contains("GETCONNECTOR FAIL"):result.contains("  ")&&result.contains("(flags=");
  return (ok?"✓ PASS: ":"? NOT CONFIRMED: ")+names[i]+"\n";
 }
 String runStage(int i){return i==4?panelScan():nativeStage(i);}
 final String[] roots={"/sys/class/lcd/panel/","/sys/class/lcd/panel0/","/sys/class/lcd/panel1/","/sys/class/backlight/panel/","/sys/class/backlight/panel0-backlight/"};
 final String[] attrs={"lcd_type","window_type","manufacture_code","cell_id","brightness","actual_brightness","copr","read_copr","copr_roi","read_mtp","mcd","mafpc","gamma_flash","brt_avg","temperature"};
 final java.util.LinkedHashMap<String,String> baseline=new java.util.LinkedHashMap<>();
 String panelScan(){
  StringBuilder s=new StringBuilder("Panel interface discovery (no writes; potentially stateful factory diagnostics not executed)\n");
  for(String root:roots)for(String attr:attrs){
   String p=root+attr;
   try{
    android.system.StructStat st=android.system.Os.stat(p);
    s.append(p).append(" EXISTS\n");
    if(attr.equals("read_mtp")||attr.equals("mcd")||attr.equals("mafpc")||attr.equals("gamma_flash")||attr.equals("brt_avg")||attr.equals("copr_roi")||attr.equals("read_copr"))continue;
    String value=readValue(p);
    s.append(" READ OK ").append(value).append("\n");
   }catch(Exception e){if(e instanceof android.system.ErrnoException){int n=((android.system.ErrnoException)e).errno;if(n==android.system.OsConstants.ENOENT)continue;}s.append(p).append(" : ").append(e.getMessage()).append("\n");}
  }
  s.append("No pixel voltage or discharge timing endpoint verified.\n");
  return s.toString();
 }
 String readValue(String p)throws Exception{
  try(java.io.FileInputStream in=new java.io.FileInputStream(p)){
   byte[] b=new byte[2048];int n=in.read(b);return n<0?"":new String(b,0,n,java.nio.charset.StandardCharsets.UTF_8).trim();
  }
 }
 void shellTest(){
  try{
   if(!rikka.shizuku.Shizuku.pingBinder()){report.setText("Shizuku is not running. Start it via wireless debugging, then retry.");return;}
   if(rikka.shizuku.Shizuku.checkSelfPermission()!=android.content.pm.PackageManager.PERMISSION_GRANTED){rikka.shizuku.Shizuku.requestPermission(91);report.setText("Grant Shizuku permission, then press SHIZUKU SHELL TEST again.");return;}
   report.setText("Running fixed read-only shell diagnostics...");
   new Thread(()->{
    StringBuilder result=new StringBuilder();
    try{
     String cmd="id; for d in /sys/class/lcd /sys/class/backlight; do ls -l \"$d\"; done; ";
     for(String root:roots)for(String attr:attrs){
      String p=root+attr;
      cmd+="ls -ld "+p+" 2>&1; ";
      if(attr.equals("lcd_type")||attr.equals("window_type")||attr.equals("brightness")||attr.equals("actual_brightness")||attr.equals("copr"))cmd+="if [ -r "+p+" ]; then cat "+p+"; fi; ";
     }
     java.lang.reflect.Method method=rikka.shizuku.Shizuku.class.getDeclaredMethod("newProcess",String[].class,String[].class,String.class);
     method.setAccessible(true);
     Process process=(Process)method.invoke(null,new String[]{"sh","-c",cmd},null,null);
     try(java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(process.getInputStream()))){String line;while((line=reader.readLine())!=null&&result.length()<40000)result.append(line).append('\n');}
     process.waitFor();
    }catch(Exception e){result.append("Shell test failed: ").append(e.toString());}
    result.append("\nNo OLED photocurrent or discharge timing measured.");
    runOnUiThread(()->report.setText(result.toString()));
   }).start();
  }catch(Exception e){report.setText("Shizuku unavailable: "+e);}
 }
 void updateNext(){next.setEnabled(stage<5);next.setText(stage<4?"NEXT TEST: "+names[stage]:"ALL STAGES COMPLETED");}
}
