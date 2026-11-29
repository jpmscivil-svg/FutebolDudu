package pt.dudu.futebol;

import android.content.*;
import android.graphics.*;
import android.util.AtomicFile;
import org.json.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.*;
import org.jsoup.parser.Parser;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.text.*;
import java.util.*;
import java.util.concurrent.*;

final class News {
 static final String[][] SOURCES = {
  {"A Bola", "https://www.abola.pt/rss-articles.xml"}, {"Record", "https://www.record.pt/rss/"},
  {"Maisfutebol", "https://maisfutebol.iol.pt/rss.xml"}, {"zerozero", "https://www.zerozero.pt/rss/noticias.php"},
  {"Dia de Jogo", "https://diadejogo.pt/rss.xml"},
  {"O Jogo · Google News", "https://news.google.com/rss/search?q=site%3Aojogo.pt+futebol+when%3A2d&hl=pt-PT&gl=PT&ceid=PT%3Apt-150"}
 };
 static final ExecutorService IO = Executors.newSingleThreadExecutor();
 static final int LIMIT = 180;
 static final class Item {
  String title, url, source, summary, image, category; long date;
  Item(String t,String u,String s,String d,String i,String c,long time){title=t;url=u;source=s;summary=d;image=i;category=c;date=time;}
  JSONObject json() throws JSONException {return new JSONObject().put("title",title).put("url",url).put("source",source).put("summary",summary).put("image",image).put("category",category).put("date",date);}
  static Item from(JSONObject j){return new Item(j.optString("title"),j.optString("url"),j.optString("source"),j.optString("summary"),j.optString("image"),j.optString("category"),j.optLong("date"));}
 }
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("news",0);}
 static boolean images(Context c){return prefs(c).getBoolean("images",true);}
 static boolean sourceEnabled(Context c,String s){return prefs(c).getBoolean("source:"+s,true);}
 static String filter(Context c){return prefs(c).getString("filter","Todos");}
 static boolean https(String s){try {URL u=new URL(s);return "https".equalsIgnoreCase(u.getProtocol()) && u.getHost()!=null && !u.getHost().isEmpty() && u.getUserInfo()==null;} catch(Exception e){return false;}}
 static byte[] get(String address,int max) throws IOException {
  for(int redirects=0;redirects<5;redirects++){
   if(!https(address))throw new IOException("HTTPS necessário");
   HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();
   c.setInstanceFollowRedirects(false);c.setConnectTimeout(6500);c.setReadTimeout(6500);c.setRequestProperty("User-Agent","FutebolDudu/0.1 (personal RSS reader)");
   try {int status=c.getResponseCode();if(status>=300&&status<400){String loc=c.getHeaderField("Location");if(loc==null)throw new IOException("Redirecionamento inválido");address=new URL(new URL(address),loc).toString();continue;}if(status!=200)throw new IOException("HTTP "+status);
    try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>max)throw new IOException("Limite de dados");out.write(b,0,n);}return out.toByteArray();}
   } finally {c.disconnect();}
  }throw new IOException("Demasiados redirecionamentos");
 }
 static String clean(String html){return Jsoup.parse(html==null?"":html).text().trim();}
 static String cap(String s,int max){return s.length()>max?s.substring(0,max).trim()+"…":s;}
 static String child(Element e,String... keys){for(String k:keys)for(Element x:e.children())if(x.tagName().equalsIgnoreCase(k)&&!x.text().isEmpty())return x.text();return "";}
 static String htmlChild(Element e,String... keys){for(String k:keys)for(Element x:e.children())if(x.tagName().equalsIgnoreCase(k)){String h=x.childrenSize()>0?x.html():x.text();if(!h.isEmpty())return h;}return "";}
 static String resolve(String base,String link){if(link==null||link.trim().isEmpty())return "";try {String u=new URL(new URL(base),link).toString();return https(u)?u:"";}catch(Exception ex){return "";}}
 static long parseDate(String s){for(String p:new String[]{"EEE, dd MMM yyyy HH:mm:ss Z","EEE, d MMM yyyy HH:mm:ss z","yyyy-MM-dd'T'HH:mm:ssXXX","yyyy-MM-dd'T'HH:mm:ss.SSSXXX","yyyy-MM-dd HH:mm:ss"})try{SimpleDateFormat f=new SimpleDateFormat(p,Locale.US);f.setLenient(false);return f.parse(s).getTime();}catch(Exception ignored){}return 0;}
 static String norm(String s){return java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT),java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","").replaceAll("[^a-z0-9]+"," ").trim();}
 static boolean match(Item a,String f){String t=norm(a.title+" "+a.category+" "+a.summary);switch(f){case "FC Porto":return t.matches(".*\\b(fc porto|porto|portista|dragoes)\\b.*");case "Benfica":return t.matches(".*\\b(benfica|benfiquista|aguias)\\b.*");case "Sporting":return t.matches(".*\\b(sporting|sportinguista|leoes)\\b.*");case "Braga":return t.matches(".*\\b(braga|bracarenses)\\b.*");case "Mercado":return t.matches(".*\\b(mercado|transferencias?|reforcos?|contratacao|emprestimo|renovacao)\\b.*");case "Seleção":return t.matches(".*\\b(selecao|selecoes|portugal)\\b.*");default:return true;}}
 static String imageFrom(Element e,String base,String desc){for(Element x:e.getAllElements()){String tag=x.tagName().toLowerCase(Locale.ROOT);String u="";if(tag.equals("media:thumbnail")||tag.equals("media:content")||tag.equals("enclosure")){String type=x.attr("type");if(tag.equals("media:thumbnail")||type.startsWith("image/")||x.attr("medium").equals("image")||x.attr("url").matches("(?i).*\\.(jpg|jpeg|png|webp)(\\?.*)?$"))u=x.attr("url");}else if(tag.equals("img"))u=x.attr("src");if(!u.isEmpty()){u=resolve(base,u);if(!u.isEmpty())return u;}}
  Element img=Jsoup.parse(desc).selectFirst("img[src]");return img==null?"":resolve(base,img.attr("src"));}
 static List<Item> parse(byte[] data,String source,String base) throws IOException {
  Document doc=Jsoup.parse(new ByteArrayInputStream(data),null,base,Parser.xmlParser());List<Item> out=new ArrayList<>();
  if(doc.select("rss, feed").isEmpty() && doc.getElementsByTag("rdf:RDF").isEmpty())throw new IOException("Resposta não é RSS/Atom");
  for(Element e:doc.select("item, entry")){
   String title=cap(clean(child(e,"title")),350),url=child(e,"link");if(url.isEmpty())for(Element link:e.children())if(link.tagName().equals("link")&&(link.attr("rel").isEmpty()||link.attr("rel").equals("alternate"))){url=link.attr("href");break;}
   url=resolve(base,url);if(title.isEmpty()||url.isEmpty())continue;
   String desc=htmlChild(e,"description","summary","content:encoded","content"), cat=child(e,"category");String summary=cap(clean(desc),650);
   if(source.contains("Google News"))summary="";
   String all=norm(title+" "+cat+" "+url);if(all.matches(".*\\b(andebol|basquetebol|voleibol|hoquei|tenis|ciclismo|formula 1|rugby|motogp|natacao|atletismo|padel|automobilismo)\\b.*")&&!all.matches(".*\\b(futebol|futsal)\\b.*"))continue;
   long date=parseDate(child(e,"pubDate","published","updated","dc:date"));if(date>0&&date<System.currentTimeMillis()-7L*86400000)continue;
   out.add(new Item(title,url,source,summary,imageFrom(e,url,desc),cat,date));if(out.size()>=60)break;
  }return out;
 }
 static File cache(Context c){return new File(c.getFilesDir(),"news.json");}
 static synchronized List<Item> load(Context c){List<Item> list=new ArrayList<>();try(InputStream in=new AtomicFile(cache(c)).openRead();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);JSONArray a=new JSONArray(new String(out.toByteArray(),StandardCharsets.UTF_8));for(int i=0;i<a.length();i++)list.add(Item.from(a.getJSONObject(i)));}catch(Exception ignored){}return list;}
 static synchronized void save(Context c,List<Item> list)throws Exception{JSONArray a=new JSONArray();for(Item i:list)a.put(i.json());AtomicFile f=new AtomicFile(cache(c));FileOutputStream out=f.startWrite();try{out.write(a.toString().getBytes(StandardCharsets.UTF_8));f.finishWrite(out);}catch(Exception ex){f.failWrite(out);throw ex;}}
 static synchronized List<Item> saved(Context c){List<Item> out=new ArrayList<>();try{JSONArray a=new JSONArray(prefs(c).getString("bookmarks_json","[]"));for(int i=0;i<a.length();i++)out.add(Item.from(a.getJSONObject(i)));}catch(Exception ignored){}return out;}
 static synchronized void toggleBookmark(Context c,Item item){List<Item> list=saved(c);boolean removed=list.removeIf(a->a.url.equals(item.url));if(!removed)list.add(0,item);try{JSONArray a=new JSONArray();for(Item i:list)a.put(i.json());prefs(c).edit().putString("bookmarks_json",a.toString()).apply();}catch(Exception ignored){}}
 static Item find(Context c,String url){for(Item a:load(c))if(a.url.equals(url))return a;for(Item a:saved(c))if(a.url.equals(url))return a;return null;}
 static List<Item> visible(Context c,String filter){List<Item> list=load(c);list.removeIf(i->!sourceEnabled(c,i.source)||!match(i,filter));return list;}
 static File photo(Context c,Item a){return new File(c.getCacheDir(),"photo_"+UUID.nameUUIDFromBytes(a.url.getBytes(StandardCharsets.UTF_8))+".jpg");}
 static Bitmap bitmap(Context c,Item a){return images(c)?BitmapFactory.decodeFile(photo(c,a).getPath()):null;}
 static void fetchPhoto(Context c,Item a){if(!images(c)||photo(c,a).isFile()||a.image.isEmpty())return;try{byte[] data=get(a.image,3*1024*1024);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,o);if(o.outWidth<80||o.outHeight<60||o.outWidth>20000||o.outHeight>20000)return;int sample=1;while(Math.max(o.outWidth,o.outHeight)/sample>800)sample*=2;o.inSampleSize=sample;o.inJustDecodeBounds=false;Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length,o);if(b==null)return;AtomicFile f=new AtomicFile(photo(c,a));FileOutputStream out=f.startWrite();try{if(!b.compress(Bitmap.CompressFormat.JPEG,85,out))throw new IOException();f.finishWrite(out);}catch(Exception ex){f.failWrite(out);}finally{b.recycle();}}catch(Exception ignored){}}
 static String status(Context c){return prefs(c).getString("status","Ainda não atualizado");}
 static String when(long d){if(d==0)return "";return new SimpleDateFormat("dd MMM · HH:mm",new Locale("pt","PT")).format(new Date(d));}
 static void refresh(Context c){
  Map<String,Item> merged=new LinkedHashMap<>();for(Item a:load(c))if(a.date==0||a.date>System.currentTimeMillis()-7L*86400000)merged.put(a.url,a);
  int enabled=0,ok=0;StringBuilder failures=new StringBuilder();
  for(String[] src:SOURCES){if(Thread.currentThread().isInterrupted())return;if(!sourceEnabled(c,src[0]))continue;enabled++;try{List<Item> fresh=parse(get(src[1],4*1024*1024),src[0],src[1]);if(fresh.isEmpty())throw new IOException("Sem artigos recentes");for(Item a:fresh)merged.put(a.url,a);ok++;}catch(Exception ex){if(failures.length()>0)failures.append(", ");failures.append(src[0]);}}
  List<Item> all=new ArrayList<>(merged.values());all.sort((a,b)->Long.compare(b.date,a.date));Set<String> titles=new HashSet<>();all.removeIf(a->!titles.add(norm(a.title)));if(all.size()>LIMIT)all=new ArrayList<>(all.subList(0,LIMIT));
  try{save(c,all);prefs(c).edit().putString("status",(ok==0?"Sem atualização": "Atualizado "+when(System.currentTimeMillis()))+" · "+ok+"/"+enabled+" fontes").putString("failures",failures.toString()).apply();}catch(Exception ex){prefs(c).edit().putString("status","Erro ao guardar notícias").apply();}
  NewsWidget.updateAll(c);c.sendBroadcast(new Intent("pt.dudu.futebol.UPDATED").setPackage(c.getPackageName()));
  if(images(c)){int n=0;for(Item a:all){if(Thread.currentThread().isInterrupted())break;if(!sourceEnabled(c,a.source)||a.image.isEmpty())continue;if(photo(c,a).isFile())continue;if(n++>=12)break;fetchPhoto(c,a);}}
  File[] files=c.getCacheDir().listFiles((dir,name)->name.startsWith("photo_")&&name.endsWith(".jpg"));if(files!=null){Set<File> keep=new HashSet<>();for(Item a:all)keep.add(photo(c,a));for(Item a:saved(c))keep.add(photo(c,a));for(File f:files)if(!keep.contains(f))f.delete();}NewsWidget.updateAll(c);
 }
}
