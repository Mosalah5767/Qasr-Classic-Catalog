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
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

public class MainActivity extends Activity {
    WebView web;
    static final int PICK=10, CAMERA=11, SPEECH=12, EXPORT=13, IMPORT=14;
    File privateDir, cameraFile;
    Uri cameraUri;
    String voiceLocale="ar-SA";
    String pendingExport;
    ValueCallback<Uri[]> pendingFileChooser;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        privateDir=new File(getFilesDir(),"Qasr Classic");
        privateDir.mkdirs();
        web=new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.addJavascriptInterface(new Bridge(),"AndroidBridge");
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if(pendingFileChooser!=null) pendingFileChooser.onReceiveValue(null);
                pendingFileChooser=callback;
                Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/json");
                try { startActivityForResult(i,IMPORT); return true; }
                catch(Exception e) { pendingFileChooser=null; callback.onReceiveValue(null); Toast.makeText(MainActivity.this,"تعذر فتح ملف النسخة الاحتياطية",Toast.LENGTH_LONG).show(); return false; }
            }
        });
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
        @JavascriptInterface public void exportCatalog(String json) {
            runOnUiThread(()->{
                pendingExport=json;
                Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/json");
                i.putExtra(Intent.EXTRA_TITLE,"qasr-classic-catalog.json");
                try { startActivityForResult(i,EXPORT); }
                catch(Exception e) { pendingExport=null; Toast.makeText(MainActivity.this,"تعذر فتح نافذة حفظ النسخة الاحتياطية",Toast.LENGTH_LONG).show(); }
            });
        }
        @JavascriptInterface public void shareProduct(String message,String imageData) {
            runOnUiThread(()->{
                try {
                    Intent share=new Intent(Intent.ACTION_SEND);
                    share.putExtra(Intent.EXTRA_TEXT,message);
                    if(imageData!=null && imageData.startsWith("data:image/") && imageData.contains(",")) {
                        String encoded=imageData.substring(imageData.indexOf(",")+1);
                        byte[] bytes=Base64.decode(encoded,Base64.DEFAULT);
                        File image=new File(getCacheDir(),"qasr_share_product.jpg");
                        try(FileOutputStream out=new FileOutputStream(image)){out.write(bytes);out.flush();}
                        Uri uri=FileProvider.getUriForFile(MainActivity.this,"com.qasrclassic.catalog.fileprovider",image);
                        share.setType("image/jpeg");
                        share.putExtra(Intent.EXTRA_STREAM,uri);
                        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } else share.setType("text/plain");
                    startActivity(Intent.createChooser(share,"مشاركة المنتج"));
                } catch(Exception e) {
                    Toast.makeText(MainActivity.this,"تعذرت مشاركة المنتج",Toast.LENGTH_SHORT).show();
                }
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
        if(req==IMPORT) {
            if(pendingFileChooser!=null) {
                Uri[] result=(res==RESULT_OK && data!=null && data.getData()!=null)?new Uri[]{data.getData()}:null;
                pendingFileChooser.onReceiveValue(result);
                pendingFileChooser=null;
            }
            return;
        }
        if(req==EXPORT) {
            if(res==RESULT_OK && data!=null && data.getData()!=null && pendingExport!=null) {
                try(OutputStream out=getContentResolver().openOutputStream(data.getData())) {
                    if(out==null) throw new IOException("تعذر فتح الملف");
                    out.write(pendingExport.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    Toast.makeText(this,"تم تصدير الكتالوج بنجاح",Toast.LENGTH_LONG).show();
                } catch(Exception e) { Toast.makeText(this,"فشل حفظ النسخة الاحتياطية",Toast.LENGTH_LONG).show(); }
            }
            pendingExport=null;
            return;
        }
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
                    String v=org.json.JSONObject.quote(r.get(0));
                    web.evaluateJavascript("window.onNativeVoiceResult&&window.onNativeVoiceResult("+v+")",null);
                }
            }
        } catch(Exception e) {
            Toast.makeText(this,"تعذر تحميل الملف",Toast.LENGTH_SHORT).show();
        }
    }

    String readImage(Uri u)throws Exception {
        byte[] original;
        try(InputStream in=getContentResolver().openInputStream(u);
            ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            if(in==null)throw new IOException("تعذر فتح الصورة");
            byte[] buffer=new byte[8192]; int count;
            while((count=in.read(buffer))>0)out.write(buffer,0,count);
            original=out.toByteArray();
        }
        BitmapFactory.Options bounds=new BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(original,0,original.length,bounds);
        int sample=1;
        while(Math.max(bounds.outWidth/sample,bounds.outHeight/sample)>1600)sample*=2;
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inSampleSize=sample;
        Bitmap bitmap=BitmapFactory.decodeByteArray(original,0,original.length,opts);
        if(bitmap==null)throw new IOException("صيغة الصورة غير مدعومة");
        int max=Math.max(bitmap.getWidth(),bitmap.getHeight());
        if(max>1600) {
            float scale=1600f/max;
            Bitmap scaled=Bitmap.createScaledBitmap(bitmap,Math.round(bitmap.getWidth()*scale),Math.round(bitmap.getHeight()*scale),true);
            if(scaled!=bitmap)bitmap.recycle();
            bitmap=scaled;
        }
        ByteArrayOutputStream compressed=new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG,82,compressed);
        bitmap.recycle();
        String encoded=Base64.encodeToString(compressed.toByteArray(),Base64.NO_WRAP);
        return "data:image/jpeg;base64,"+encoded;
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
        if(web != null && web.canGoBack()) {
            web.goBack();
            return;
        }
        new AlertDialog.Builder(this)
            .setTitle("تأكيد الخروج")
            .setMessage("هل تريد الخروج من تطبيق قصر الكلاسيك؟")
            .setPositiveButton("نعم، خروج", (dialog, which) -> finish())
            .setNegativeButton("إلغاء", (dialog, which) -> dialog.dismiss())
            .setCancelable(true)
            .show();
    }
}