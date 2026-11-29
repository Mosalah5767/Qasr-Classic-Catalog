package com.qasrclassic.catalog;

import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.webkit.*;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import java.io.*;
import java.util.*;
import android.util.Base64;

public class MainActivity extends Activity {
    WebView web;
    static final int PICK=10, CAMERA=11, SPEECH=12;
    File privateDir, cameraFile;
    Uri cameraUri;
    String voiceLocale="ar-SA";

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        privateDir=new File(getFilesDir(),"Qasr Classic");
        privateDir.mkdirs();
        web=new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.addJavascriptInterface(new Bridge(),"AndroidBridge");
        web.setWebChromeClient(new WebChromeClient());
        web.loadUrl("file:///android_asset/index.html");
        setContentView(web);
    }

    class Bridge {
        @JavascriptInterface public void pickPhotos() {
            runOnUiThread(()->{
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.setType("image/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                startActivityForResult(i,PICK);
            });
        }
        @JavascriptInterface public void capturePhoto() {
            runOnUiThread(()->{
                if(checkSelfPermission(android.Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{android.Manifest.permission.CAMERA},21);
                    return;
                }
                launchCamera();
            });
        }
        @JavascriptInterface public void startVoiceSearch() {
            runOnUiThread(()->new AlertDialog.Builder(MainActivity.this)
                .setTitle("لغة البحث الصوتي")
                .setItems(new String[]{"العربية","English"},(d,w)->{
                    voiceLocale=w==0?"ar-SA":"en-US";
                    if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},22);
                        return;
                    }
                    launchSpeech();
                }).show());
        }
    }

    void launchCamera() {
        try {
            Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            if(i.resolveActivity(getPackageManager())==null) {
                Toast.makeText(this,"لا توجد كاميرا متاحة",Toast.LENGTH_SHORT).show();
                return;
            }
            cameraFile=File.createTempFile("qasr_product_",".jpg",getCacheDir());
            cameraUri=FileProvider.getUriForFile(this,"com.qasrclassic.catalog.fileprovider",cameraFile);
            i.putExtra(MediaStore.EXTRA_OUTPUT,cameraUri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            startActivityForResult(i,CAMERA);
        } catch(Exception e) {
            Toast.makeText(this,"تعذر فتح الكاميرا",Toast.LENGTH_SHORT).show();
        }
    }

    void launchSpeech() {
        Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,voiceLocale);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,voiceLocale);
        i.putExtra(RecognizerIntent.EXTRA_PROMPT,"تحدث بالعربية أو الإنجليزية");
        try { startActivityForResult(i,SPEECH); }
        catch(Exception e) { Toast.makeText(this,"خدمة التعرف على الصوت غير متاحة",Toast.LENGTH_SHORT).show(); }
    }

    @Override protected void onActivityResult(int req,int res,Intent data) {
        super.onActivityResult(req,res,data);
        if(res!=RESULT_OK) return;
        try {
            ArrayList<String> encoded=new ArrayList<>();
            if(req==PICK && data!=null) {
                if(data.getClipData()!=null) {
                    for(int n=0;n<Math.min(3,data.getClipData().getItemCount());n++)
                        encoded.add(readImage(data.getClipData().getItemAt(n).getUri()));
                } else if(data.getData()!=null) encoded.add(readImage(data.getData()));
                sendPhotos(encoded);
            } else if(req==CAMERA && cameraUri!=null) {
                String photo=readImage(cameraUri);
                encoded.add(photo);
                sendPhotos(encoded);
                if(cameraFile!=null) cameraFile.delete();
                cameraFile=null; cameraUri=null;
            } else if(req==SPEECH && data!=null) {
                ArrayList<String> r=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                if(r!=null&&!r.isEmpty()) {
                    String v=r.get(0).replace("\\","\\\\").replace("'","\\'");
                    web.evaluateJavascript("window.onNativeVoiceResult&&window.onNativeVoiceResult('"+v+"')",null);
                }
            }
        } catch(Exception e) {
            Toast.makeText(this,"تعذر تحميل الملف",Toast.LENGTH_SHORT).show();
        }
    }

    String readImage(Uri u)throws Exception {
        String mime=getContentResolver().getType(u);
        if(mime==null)mime="image/jpeg";
        InputStream in=getContentResolver().openInputStream(u);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] b=new byte[8192]; int n;
        while((n=in.read(b))>0)out.write(b,0,n);
        in.close();
        String s=Base64.encodeToString(out.toByteArray(),Base64.NO_WRAP);
        savePrivate(s);
        return "data:"+mime+";base64,"+s;
    }

    void savePrivate(String s)throws Exception {
        byte[] b=Base64.decode(s,Base64.DEFAULT);
        File f=new File(privateDir,"image_"+System.currentTimeMillis()+".jpg");
        try(FileOutputStream o=new FileOutputStream(f)){o.write(b);}
    }

    void sendPhotos(ArrayList<String> a) {
        StringBuilder j=new StringBuilder("[");
        for(int n=0;n<a.size();n++) {
            if(n>0)j.append(",");
            j.append("'").append(a.get(n)).append("'");
        }
        j.append("]");
        web.evaluateJavascript("window.onNativePhotos&&window.onNativePhotos("+j+")",null);
    }

    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g) {
        super.onRequestPermissionsResult(r,p,g);
        if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED) {
            if(r==21)launchCamera();
            if(r==22)launchSpeech();
        } else Toast.makeText(this,"لم يتم منح الإذن",Toast.LENGTH_SHORT).show();
    }

    @Override public void onBackPressed() {
        if(web.canGoBack())web.goBack(); else super.onBackPressed();
    }
}