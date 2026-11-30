package pt.dudu.futebol;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Bounded local cache of text already extracted from public pages. No HTML or credentials. */
final class ArticleCache {
    static final long LIMIT = 5L * 1024 * 1024;
    static final long MAX_AGE = TimeUnit.DAYS.toMillis(7);
    private static File dir(Context c) { return new File(c.getCacheDir(), "article-text-v2"); }
    private static File file(Context c,String url) {
        return new File(dir(c), UUID.nameUUIDFromBytes(url.getBytes(StandardCharsets.UTF_8))+".txt");
    }
    static void removeLegacy(Context c){File folder=new File(c.getCacheDir(),"article-text-v1");File[] files=folder.listFiles();if(files!=null)for(File x:files)if(x.isFile())x.delete();folder.delete();}
    static synchronized String read(Context c,String url) {
        removeLegacy(c);
        File f=file(c,url);
        if(!f.isFile())return null;
        if(System.currentTimeMillis()-f.lastModified()>MAX_AGE||f.length()>180000){f.delete();return null;}
        try {return new String(new AtomicFile(f).readFully(),StandardCharsets.UTF_8);}
        catch(IOException e){return null;}
    }
    static synchronized void write(Context c,String url,String text) {
        File folder=dir(c);
        if(!folder.isDirectory()&&!folder.mkdirs())return;
        AtomicFile f=new AtomicFile(file(c,url));FileOutputStream out=null;
        try {byte[] bytes=text.getBytes(StandardCharsets.UTF_8);if(bytes.length>180000)return;out=f.startWrite();out.write(bytes);f.finishWrite(out);}
        catch(IOException e){if(out!=null)f.failWrite(out);return;}
        File[] files=folder.listFiles((d,name)->name.endsWith(".txt"));if(files==null)return;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified));long total=0;long now=System.currentTimeMillis();
        for(File x:files){if(now-x.lastModified()>MAX_AGE)x.delete();if(x.isFile())total+=x.length();}
        for(File x:files){if(total<=LIMIT)break;long len=x.length();if(x.delete())total-=len;}
    }
}
