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
  {"O Jogo · Google News", "https://news.google.com/rss/search?q=site%3Aojogo.pt+futebol+when%3A2d&hl=pt-PT&gl=PT&ceid=PT%3Apt-150"},
  {"BBC Sport", "https://feeds.bbci.co.uk/sport/football/rss.xml"}, {"Sky Sports", "https://www.skysports.com/rss/11095"}, {"The Guardian", "https://www.theguardian.com/football/rss"},
  {"RTP Desporto", "https://www.rtp.pt/noticias/rss/desporto"}, {"Le Monde Football", "https://www.lemonde.fr/en/football/rss_full.xml"}, {"Football Italia", "https://football-italia.net/feed/"}, {"PortuGOAL", "https://portugoal.net/portuguese-abroad?format=feed&type=rss"}
 };
 static final ExecutorService IO = Executors.newSingleThreadExecutor();
 static final ExecutorService DISK = Executors.newSingleThreadExecutor();
 static final java.util.concurrent.CopyOnWriteArrayList<Runnable> OBSERVERS = new java.util.concurrent.CopyOnWriteArrayList<>();
 private static volatile List<Item> snapshot;
 static void notifyReaders(){new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{for(Runnable r:OBSERVERS){try{r.run();}catch(RuntimeException ex){android.util.Log.e("FutebolDudu","News observer failed",ex);}}});}
 static boolean hasSnapshot(){return snapshot!=null;}
 static List<Item> cached(){List<Item> s=snapshot;return s==null?new ArrayList<>():new ArrayList<>(s);}
 static final class BitmapStore {static final android.util.LruCache<String,Bitmap> IMAGES=new android.util.LruCache<String,Bitmap>(8*1024*1024){@Override protected int sizeOf(String key,Bitmap value){return value.getAllocationByteCount();}};}
 static final ThreadPoolExecutor DECODE=new ThreadPoolExecutor(2,2,15,TimeUnit.SECONDS,new ArrayBlockingQueue<>(48),new ThreadPoolExecutor.DiscardOldestPolicy());
 static final int LIMIT = 180;
 static final class Item {
  String title, url, source, summary, image, category; long date; final String searchText, filterText, photoKey;
  Item(String t,String u,String s,String d,String i,String c,long time){title=t;url=u;source=s;summary=d;image=i;category=c;date=time;searchText=norm(t+" "+d+" "+c);filterText=norm(t+" "+c);photoKey=UUID.nameUUIDFromBytes((u+"\n"+i).getBytes(StandardCharsets.UTF_8)).toString();}
  JSONObject json() throws JSONException {return new JSONObject().put("title",title).put("url",url).put("source",source).put("summary",summary).put("image",image).put("category",category).put("date",date);}
  static Item from(JSONObject j){return new Item(j.optString("title"),j.optString("url"),j.optString("source"),j.optString("summary"),j.optString("image"),j.optString("category"),j.optLong("date"));}
 }
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("news",0);}
 static boolean images(Context c){return prefs(c).getBoolean("images",true);}
 static String sourceHealth(Context c,String source){SharedPreferences p=prefs(c);long last=p.getLong("lastOK:"+source,0),retry=p.getLong("retry:"+source,0);if(retry>System.currentTimeMillis())return "pausa até "+when(retry);if(p.getInt("failcount:"+source,0)>0)return "sem resposta";if(last>0)return "OK "+when(last)+" · "+(p.getInt("payload:"+source,0)/1024)+" KiB";return "por verificar";}
 static boolean sourceEnabled(Context c,String s){return !"ESPN FC".equals(s)&&!"Portugueses no estrangeiro · Google News".equals(s)&&prefs(c).getBoolean("source:"+s,!s.contains("Google News")&&!"Maisfutebol".equals(s));}
 static final String[] REGIONS={"Portugal","UK","Internacional"};
 static String region(Context c){return prefs(c).getString("region","Portugal");}
 static String regionOf(String source){switch(source){case "BBC Sport":case "Sky Sports":case "The Guardian":return "UK";case "ESPN FC":case "PortuGOAL":case "Le Monde Football":case "Football Italia":case "Portugueses no estrangeiro · Google News":return "Internacional";default:return "Portugal";}}
 static String filter(Context c){return prefs(c).getString("filter:"+region(c),"Portugal".equals(region(c))?prefs(c).getString("filter","Todos"):"Todos");}
 static long lastSuccess(Context c){return prefs(c).getLong("lastSuccess:"+region(c),0);}
 static String failures(Context c){return prefs(c).getString("failures:"+region(c),"");}
 static boolean https(String s){try {URL u=new URL(s);return "https".equalsIgnoreCase(u.getProtocol()) && u.getHost()!=null && !u.getHost().isEmpty() && u.getUserInfo()==null;} catch(Exception e){return false;}}
 static final int MAX_FEED=4*1024*1024;
 static final long PHOTO_CACHE_LIMIT=20L*1024*1024;
 static final class Response {
  final int status; final byte[] body; final String etag,modified,charset,mime;
  Response(int status,byte[] body,String etag,String modified,String charset,String mime){this.status=status;this.body=body;this.etag=etag;this.modified=modified;this.charset=charset;this.mime=mime;}
 }
 static boolean publicAddress(InetAddress a){
  byte[] b=a.getAddress();
  if(a.isAnyLocalAddress()||a.isLoopbackAddress()||a.isLinkLocalAddress()||a.isSiteLocalAddress()||a.isMulticastAddress())return false;
  if(b.length==4){int x=b[0]&255,y=b[1]&255;return x!=0&&x!=127&&x<224&&!(x==100&&y>=64&&y<=127)&&!(x==169&&y==254)&&!(x==198&&(y==18||y==19));}
  return (b[0]&0xfe)!=0xfc;
 }
 static void checkHost(URL url)throws IOException{
  String host=url.getHost();if(host.endsWith(".local")||host.equalsIgnoreCase("localhost"))throw new IOException("Endereço local");
  for(InetAddress a:InetAddress.getAllByName(host))if(!publicAddress(a))throw new IOException("Endereço não público");
 }
 static String charset(String type){
  if(type==null)return null;java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)charset\\s*=\\s*[\"']?([a-z0-9._-]+)").matcher(type);if(!m.find())return null;String value=m.group(1);try{return java.nio.charset.Charset.isSupported(value)?value:null;}catch(Exception e){return null;}
 }
 static byte[] get(String address,int max)throws IOException{return request(address,max,"","",System.nanoTime()+TimeUnit.SECONDS.toNanos(15)).body;}
 static Response request(String address,int max,String etag,String modified,long deadline)throws IOException {return request(address,max,etag,modified,deadline,null);}
 static Response request(String address,int max,String etag,String modified,long deadline,java.util.function.Predicate<String> allowed)throws IOException {
  for(int redirects=0;redirects<5;redirects++){
   if(Thread.currentThread().isInterrupted()||System.nanoTime()>=deadline)throw new InterruptedIOException("Prazo excedido");
   if(!https(address))throw new IOException("HTTPS necessário");URL url=new URL(address);if(allowed!=null&&!allowed.test(url.getHost()))throw new IOException("Fonte não suportada");checkHost(url);
   HttpURLConnection c=(HttpURLConnection)url.openConnection();
   int timeout=(int)Math.max(1,Math.min(6500,TimeUnit.NANOSECONDS.toMillis(deadline-System.nanoTime())));
   c.setInstanceFollowRedirects(false);c.setConnectTimeout(timeout);c.setReadTimeout(timeout);c.setRequestProperty("User-Agent","FutebolDudu/0.1 (personal RSS reader)");
   if(redirects==0){if(!etag.isEmpty())c.setRequestProperty("If-None-Match",etag);if(!modified.isEmpty())c.setRequestProperty("If-Modified-Since",modified);}
   try {
    int status=c.getResponseCode();
    if(status==304&&(!etag.isEmpty()||!modified.isEmpty()))return new Response(304,new byte[0],etag,modified,null,null);
    if(status>=300&&status<400){String loc=c.getHeaderField("Location");if(loc==null)throw new IOException("Redirecionamento inválido");address=new URL(url,loc).toString();continue;}
    if(status!=200)throw new IOException("HTTP "+status);
    try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
     byte[] b=new byte[8192];int count;
     while((count=in.read(b))!=-1){if(Thread.currentThread().isInterrupted()||System.nanoTime()>=deadline)throw new InterruptedIOException("Prazo excedido");if(out.size()+count>max)throw new IOException("Limite de dados");out.write(b,0,count);}
     return new Response(200,out.toByteArray(),header(c,"ETag"),header(c,"Last-Modified"),charset(c.getContentType()),c.getContentType());
    }
   }finally{c.disconnect();}
  }throw new IOException("Demasiados redirecionamentos");
 }
 static String header(HttpURLConnection c,String name){String value=c.getHeaderField(name);return value==null?"":value;}
 static String clean(String html){return Jsoup.parse(html==null?"":html).text().trim();}
 static String cap(String s,int max){return s.length()>max?s.substring(0,max).trim()+"…":s;}
 static String child(Element e,String... keys){for(String k:keys)for(Element x:e.children())if(x.tagName().equalsIgnoreCase(k)&&!x.text().isEmpty())return x.text();return "";}
 static String htmlChild(Element e,String... keys){for(String k:keys)for(Element x:e.children())if(x.tagName().equalsIgnoreCase(k)){String h=x.childrenSize()>0?x.html():x.text();if(!h.isEmpty())return h;}return "";}
 static String resolve(String base,String link){if(link==null||link.trim().isEmpty())return "";try {String u=new URL(new URL(base),link).toString();return https(u)?u:"";}catch(Exception ex){return "";}}
 static long parseDate(String s){if(s==null)return 0;s=s.trim().replaceFirst("(?i)\\s+(Z|UT|UTC)$"," +0000");if(s.isEmpty())return 0;String[][] pt={{"dom","Sun"},{"seg","Mon"},{"ter","Tue"},{"qua","Wed"},{"qui","Thu"},{"sex","Fri"},{"sab","Sat"},{"sáb","Sat"},{"fev","Feb"},{"abr","Apr"},{"mai","May"},{"ago","Aug"},{"set","Sep"},{"out","Oct"},{"dez","Dec"}};for(String[] pair:pt)s=s.replaceAll("(?iu)\\b"+pair[0]+"\\b\\.? ",pair[1]+" ").replaceAll("(?iu)\\b"+pair[0]+"\\b\\.?,",pair[1]+",");try{return java.time.Instant.parse(s).toEpochMilli();}catch(Exception ignored){}try{return java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli();}catch(Exception ignored){}for(Locale l:new Locale[]{Locale.US,new Locale("pt","PT")})for(String p:new String[]{"EEE, dd MMM yyyy HH:mm:ss Z","EEE, d MMM yyyy HH:mm:ss z","EEE, dd MMM yyyy HH:mm Z","EEE, d MMM yyyy HH:mm z","dd MMM yyyy HH:mm:ss Z","yyyy-MM-dd'T'HH:mm:ssXXX","yyyy-MM-dd'T'HH:mm:ss.SSSXXX","yyyy-MM-dd'T'HH:mm:ss.SSSZ","yyyy-MM-dd HH:mm:ss","yyyy-MM-dd'T'HH:mm:ss","dd/MM/yyyy HH:mm:ss","dd/MM/yyyy HH:mm","dd-MM-yyyy HH:mm:ss","dd MMM yyyy HH:mm:ss","yyyy-MM-dd"}){SimpleDateFormat f=new SimpleDateFormat(p,l);f.setLenient(false);f.setTimeZone(TimeZone.getTimeZone("Europe/Lisbon"));ParsePosition pos=new ParsePosition(0);Date d=f.parse(s,pos);if(d!=null&&pos.getIndex()==s.length())return d.getTime();}return 0;}
 static String norm(String s){return java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT),java.text.Normalizer.Form.NFD).replaceAll("\\p{M}","").replaceAll("[^a-z0-9]+"," ").trim();}
 static final Map<String,java.util.regex.Pattern> FILTERS=new HashMap<>();
 static {String[][] definitions={{"FC Porto","fc porto|porto|portistas?|dragoes"},{"Benfica","benfica|benfiquistas?|aguias"},{"Sporting","sporting|sportinguistas?|leoes"},{"Braga","braga|bracarenses"},{"Mercado","mercado|transferencias?|reforcos?|contratacao|emprestimo|renovacao"},{"Seleção","selecao|selecoes|selecionador|selecionadora"},{"Portugal / Portugueses","portugal|portuguese|portugues|portuguesa|portugueses|portuguesas|selecao|selecionador"}};for(String[] d:definitions)FILTERS.put(d[0],java.util.regex.Pattern.compile("\\b("+d[1]+")\\b"));}
 static boolean match(Item a,String f){String t=a.filterText;java.util.regex.Pattern p=FILTERS.get(f);if(p==null)return true;if("Sporting".equals(f))t=t.replace("sporting de braga","").replace("sporting clube de braga","");if("FC Porto".equals(f))t=t.replace("camara do porto","").replace("cidade do porto","").replace("porto de leixoes","").replace("no porto","").replace("do porto de leixoes","");if("Benfica".equals(f))t=t.replace("aguias de moscavide","").replace("benfica de macau","");return p.matcher(t).find();}
 static String imageUrl(String base,String raw){if(raw==null)return "";try{String u=new URL(new URL(base),raw).toString();if(u.regionMatches(true,0,"http://",0,7))u="https://"+u.substring(7);return https(u)?u:"";}catch(Exception e){return "";}}
 static int imageWidth(Element e){try{return Integer.parseInt(e.attr("width"));}catch(Exception ex){return 0;}}
 static String imageFrom(Element e,String base,String desc){
  String best="";int bestScore=-1;
  for(Element x:e.getAllElements()){
   String tag=x.tagName().toLowerCase(Locale.ROOT),u="";
   if(tag.equals("media:thumbnail")||tag.equals("media:content")||tag.equals("enclosure")){
    String type=x.attr("type");if(tag.equals("media:thumbnail")||type.startsWith("image/")||x.attr("medium").equals("image")||x.attr("url").matches("(?i).*\\.(jpg|jpeg|png|webp)(\\?.*)?$"))u=x.attr("url");
   }else if(tag.equals("img"))u=x.attr("src");
   if(u.isEmpty())continue;u=imageUrl(base,u);if(u.isEmpty())continue;
   int width=imageWidth(x),score=width>0?Math.min(width,1200):(tag.startsWith("media:")||tag.equals("enclosure")?300:50);
   if(width>0&&width<80)score=1;
   if(score>bestScore){best=u;bestScore=score;}
  }
  Element img=Jsoup.parse(desc).selectFirst("img[src]");if(img!=null&&(best.isEmpty()||bestScore<80)){String alternative=imageUrl(base,img.attr("src"));if(!alternative.isEmpty())return alternative;}return best;
 }
 static List<Item> parse(byte[] data,String source,String base)throws IOException{return parse(data,source,base,null);}
 static List<Item> parse(byte[] data,String source,String base,String charset)throws IOException {
  String prefix=new String(data,0,Math.min(data.length,256),StandardCharsets.US_ASCII);
  boolean bom=data.length>=2&&((data[0]==(byte)0xfe&&data[1]==(byte)0xff)||(data[0]==(byte)0xff&&data[1]==(byte)0xfe)||(data.length>=3&&data[0]==(byte)0xef&&data[1]==(byte)0xbb&&data[2]==(byte)0xbf));
  String encoding=bom||prefix.matches("(?is).*<\\?xml[^?]*encoding\\s*=.*")?null:charset;
  Document doc=Jsoup.parse(new ByteArrayInputStream(data),encoding,base,Parser.xmlParser());List<Item> out=new ArrayList<>();
  if(doc.select("rss, feed").isEmpty()&&doc.getAllElements().stream().noneMatch(x->x.tagName().equalsIgnoreCase("rdf:RDF")))throw new IOException("Resposta não é RSS/Atom");
  for(Element e:doc.select("item, entry")){
   String title=cap(clean(child(e,"title")),350),url=child(e,"link");if(url.isEmpty())for(Element link:e.children())if(link.tagName().equals("link")&&(link.attr("rel").isEmpty()||link.attr("rel").equals("alternate"))){url=link.attr("href");break;}
   url=resolve(base,url);if(title.isEmpty()||url.isEmpty())continue;
   String desc=htmlChild(e,"description","summary","content:encoded","content"), cat=child(e,"category");String summary=cap(clean(desc),650);
   if(source.contains("Google News"))summary="";
   String all=norm(title+" "+cat+" "+url);if(all.matches(".*\\b(modalidades|andebol|basquetebol|voleibol|hoquei|tenis|ciclismo|formula 1|rugby|motogp|natacao|atletismo|padel|automobilismo|golfe|surf|judo|boxe|ufc|nba|triatlo|remo|canoagem)\\b.*")&&!all.matches(".*\\b(futebol|futsal)\\b.*"))continue;
   long date=parseDate(child(e,"pubDate","published","updated","dc:date","date","dcterms:created","dcterms:issued","datePublished"));if(date>System.currentTimeMillis()+600000L)date=System.currentTimeMillis();if(date>0&&date<System.currentTimeMillis()-7L*86400000)continue;
   out.add(new Item(title,url,source,summary,imageFrom(e,url,desc+" "+htmlChild(e,"content:encoded","content")),cat,date));if(out.size()>=60)break;
  }return out;
 }
 static File cache(Context c){return new File(c.getFilesDir(),"news.json");}
 static synchronized List<Item> load(Context c){if(snapshot!=null)return cached();List<Item> list=new ArrayList<>();try(InputStream in=new AtomicFile(cache(c)).openRead();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);JSONArray a=new JSONArray(new String(out.toByteArray(),StandardCharsets.UTF_8));for(int i=0;i<a.length();i++)list.add(Item.from(a.getJSONObject(i)));}catch(Exception ignored){}long fallback=cache(c).lastModified();if(fallback<=0)fallback=System.currentTimeMillis();for(Item item:list)if(item.date==0)item.date=fallback;indexPhotos(c);snapshot=Collections.unmodifiableList(new ArrayList<>(list));return cached();}
 static synchronized void save(Context c,List<Item> list)throws Exception{JSONArray a=new JSONArray();for(Item i:list)a.put(i.json());AtomicFile f=new AtomicFile(cache(c));FileOutputStream out=f.startWrite();try{out.write(a.toString().getBytes(StandardCharsets.UTF_8));f.finishWrite(out);snapshot=Collections.unmodifiableList(new ArrayList<>(list));}catch(Exception ex){f.failWrite(out);throw ex;}}
 static volatile List<Item> bookmarks;
 static volatile boolean bookmarksDamaged;
 static volatile Set<String> availablePhotos=Collections.emptySet();
 static void indexPhotos(Context c){File[] files=c.getCacheDir().listFiles((dir,name)->name.startsWith("photo_")&&name.endsWith(".jpg"));Set<String> ids=new HashSet<>();if(files!=null)for(File file:files)if(file.isFile()&&file.length()>0)ids.add(file.getName().substring(6,file.getName().length()-4));availablePhotos=Collections.unmodifiableSet(ids);}
 static boolean hasPhoto(Item item){return availablePhotos.contains(item.photoKey);}
 static List<Item> savedCached(){List<Item> data=bookmarks;return data==null?new ArrayList<>():new ArrayList<>(data);}
 static List<Item> parseBookmarks(String json)throws JSONException{List<Item> out=new ArrayList<>();JSONArray a=new JSONArray(json);if(a.length()>500)throw new JSONException("Too many bookmarks");for(int i=0;i<a.length();i++){JSONObject row=a.getJSONObject(i);Item item=Item.from(row);if(item.title.isEmpty()||!https(item.url))throw new JSONException("Invalid bookmark");out.add(item);}return out;}
 static synchronized List<Item> saved(Context c){if(bookmarks!=null)return new ArrayList<>(bookmarks);try{File file=new File(c.getFilesDir(),"bookmarks.json");String json=file.exists()||new File(file.getPath()+".bak").exists()?new String(new AtomicFile(file).readFully(),StandardCharsets.UTF_8):prefs(c).getString("bookmarks_json","[]");List<Item> out=parseBookmarks(json);bookmarksDamaged=false;bookmarks=Collections.unmodifiableList(out);return new ArrayList<>(out);}catch(Exception ex){bookmarksDamaged=true;return Collections.emptyList();}}
 static synchronized boolean toggleBookmark(Context c,Item item){List<Item> list=saved(c);if(bookmarksDamaged)return false;boolean removed=list.removeIf(a->a.url.equals(item.url));if(!removed){if(list.size()>=500)return false;list.add(0,item);}return writeBookmarks(c,list);}
 static String serializeBookmarks(List<Item> list)throws JSONException{JSONArray array=new JSONArray();for(Item i:list)array.put(i.json());return array.toString();}
 static synchronized String exportBookmarks(Context c)throws Exception{List<Item> list=saved(c);if(bookmarksDamaged)throw new IOException("Guardados danificados");return serializeBookmarks(list);}
 static synchronized boolean importBookmarks(Context c,String json)throws JSONException{List<Item> imported=parseBookmarks(json);List<Item> existing=saved(c);if(bookmarksDamaged)return false;LinkedHashMap<String,Item> combined=new LinkedHashMap<>();for(Item i:existing)combined.put(i.url,i);for(Item i:imported)combined.putIfAbsent(i.url,i);if(combined.size()>500)return false;return writeBookmarks(c,new ArrayList<>(combined.values()));}
 static synchronized boolean writeBookmarks(Context c,List<Item> list){AtomicFile file=new AtomicFile(new File(c.getFilesDir(),"bookmarks.json"));FileOutputStream stream=null;try{stream=file.startWrite();stream.write(serializeBookmarks(list).getBytes(StandardCharsets.UTF_8));file.finishWrite(stream);bookmarks=Collections.unmodifiableList(new ArrayList<>(list));prefs(c).edit().remove("bookmarks_json").apply();return true;}catch(Exception ex){if(stream!=null)file.failWrite(stream);return false;}}
 static Item find(Context c,String url){for(Item a:load(c))if(a.url.equals(url))return a;for(Item a:saved(c))if(a.url.equals(url))return a;return null;}
 static List<Item> visible(Context c,String filter){load(c);return visibleCached(c,filter);}
 static List<Item> visibleCached(Context c,String filter){List<Item> list=cached();list.removeIf(i->!region(c).equals(regionOf(i.source))||!sourceEnabled(c,i.source)||!match(i,filter));Set<String> titles=new HashSet<>();list.removeIf(i->!titles.add(norm(i.title)));return list;}
 static String photoId(Item a){return a.photoKey;}
 static File photo(Context c,Item a){return new File(c.getCacheDir(),"photo_"+photoId(a)+".jpg");}
 static File thumb(Context c,Item a){return new File(c.getCacheDir(),"thumb_"+photoId(a)+".jpg");}
 static Bitmap widgetBitmap(Context c,Item a){if(!images(c))return null;BitmapFactory.Options o=new BitmapFactory.Options();o.inPreferredConfig=Bitmap.Config.RGB_565;return BitmapFactory.decodeFile(thumb(c,a).getPath(),o);}
 static Bitmap bitmap(Context c,Item a){return images(c)?BitmapFactory.decodeFile(photo(c,a).getPath()):null;}
 static Bitmap listBitmap(Context c,Item a){String key=photoId(a);Bitmap b=BitmapStore.IMAGES.get(key);if(b!=null)return b;File file=photo(c,a);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(file.getPath(),o);if(o.outWidth<=0||o.outHeight<=0)return null;o.inSampleSize=1;o.inJustDecodeBounds=false;o.inPreferredConfig=Bitmap.Config.RGB_565;b=BitmapFactory.decodeFile(file.getPath(),o);if(b!=null){b.prepareToDraw();BitmapStore.IMAGES.put(key,b);}return b;}
 static void bindPhoto(Context c,android.widget.ImageView v,Item a){String key=photoId(a);v.setTag(key);v.setImageDrawable(null);v.setVisibility(android.view.View.GONE);if(!images(c)||!hasPhoto(a))return;v.setVisibility(android.view.View.VISIBLE);Bitmap cached=BitmapStore.IMAGES.get(key);if(cached!=null){v.setImageBitmap(cached);v.setVisibility(android.view.View.VISIBLE);return;}Context app=c.getApplicationContext();DECODE.execute(()->{Bitmap b=listBitmap(app,a);v.post(()->{if(key.equals(v.getTag())&&images(app)){if(b!=null){v.setImageBitmap(b);v.setVisibility(android.view.View.VISIBLE);}else v.setVisibility(android.view.View.GONE);}});});}
 static boolean writeJpeg(File dest,Bitmap bitmap,int quality)throws IOException{
  File tmp=new File(dest.getPath()+".tmp");try{try(FileOutputStream out=new FileOutputStream(tmp)){if(!bitmap.compress(Bitmap.CompressFormat.JPEG,quality,out))throw new IOException("JPEG");out.getFD().sync();}return tmp.renameTo(dest);}finally{if(tmp.exists())tmp.delete();}
 }
 static boolean createThumb(Context c,Item a,Bitmap b)throws IOException{
  int width=Math.min(256,Math.max(120,Math.round(76*c.getResources().getDisplayMetrics().density)));
  int height=Math.max(1,Math.round(width*66f/76f));float ratio=width/(float)height;int sw=b.getWidth(),sh=b.getHeight();
  int cw=Math.min(sw,Math.round(sh*ratio)),ch=Math.min(sh,Math.round(sw/ratio));cw=Math.max(1,cw);ch=Math.max(1,ch);
  Bitmap target=Bitmap.createBitmap(width,height,Bitmap.Config.RGB_565);try{Canvas canvas=new Canvas(target);canvas.drawBitmap(b,new Rect((sw-cw)/2,(sh-ch)/2,(sw-cw)/2+cw,(sh-ch)/2+ch),new Rect(0,0,width,height),new Paint(Paint.FILTER_BITMAP_FLAG));return writeJpeg(thumb(c,a),target,80);}finally{target.recycle();}
 }
 static boolean fetchPhoto(Context c,Item a,long deadline){
  if(!images(c)||a.image.isEmpty())return false;File full=photo(c,a),small=thumb(c,a);Bitmap b=null;
  try{
   if(full.isFile()){if(small.isFile())return false;b=BitmapFactory.decodeFile(full.getPath());if(b==null){full.delete();small.delete();}}
   if(b==null){byte[] data=request(a.image,3*1024*1024,"","",Math.min(deadline,System.nanoTime()+TimeUnit.SECONDS.toNanos(15))).body;BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,o);if(o.outWidth<80||o.outHeight<60||o.outWidth>16000||o.outHeight>16000)return false;int sample=1;while(Math.max(o.outWidth,o.outHeight)/sample>1280)sample*=2;o.inSampleSize=sample;o.inJustDecodeBounds=false;o.inPreferredConfig=Bitmap.Config.RGB_565;b=BitmapFactory.decodeByteArray(data,0,data.length,o);if(b==null)return false;int longest=Math.max(b.getWidth(),b.getHeight());if(longest>640){Bitmap resized=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*640f/longest)),Math.max(1,Math.round(b.getHeight()*640f/longest)),true);if(resized!=b){b.recycle();b=resized;}}if(!writeJpeg(full,b,75))return false;}
   createThumb(c,a,b);return true;
  }catch(Exception ignored){return false;}finally{if(b!=null)b.recycle();}
 }
 static void clearPhotos(Context c){BitmapStore.IMAGES.evictAll();prunePhotos(c,Collections.emptyList());}
 static void prunePhotos(Context c,List<Item> articles){
  File[] files=c.getCacheDir().listFiles((dir,name)->name.startsWith("photo_")||name.startsWith("thumb_"));if(files==null){availablePhotos=Collections.emptySet();return;}
  Set<File> keep=new HashSet<>();for(Item a:articles){keep.add(photo(c,a));keep.add(thumb(c,a));}for(Item a:saved(c)){keep.add(photo(c,a));keep.add(thumb(c,a));}
  List<File> retained=new ArrayList<>();long bytes=0;for(File file:files){if(!images(c)||!keep.contains(file)){file.delete();continue;}bytes+=file.length();retained.add(file);}
  Set<File> activeFiles=new HashSet<>();for(Item a:articles)if(region(c).equals(regionOf(a.source))){activeFiles.add(photo(c,a));activeFiles.add(thumb(c,a));}SharedPreferences.Editor eviction=prefs(c).edit();retained.sort(Comparator.<File,Boolean>comparing(activeFiles::contains).thenComparingLong(File::lastModified));for(File file:retained){if(bytes<=PHOTO_CACHE_LIMIT)break;long len=file.length();if(file.delete()){bytes-=len;eviction.putLong("evicted:"+file.getName(),System.currentTimeMillis());}}
  eviction.apply();SharedPreferences p=prefs(c);SharedPreferences.Editor cleaner=p.edit();long now=System.currentTimeMillis();for(Map.Entry<String,?> e:p.getAll().entrySet())if(e.getKey().startsWith("evicted:")&&e.getValue() instanceof Long&&now-(Long)e.getValue()>=86400000L)cleaner.remove(e.getKey());cleaner.apply();indexPhotos(c);
 }
 static String status(Context c){return prefs(c).getString("status:"+region(c),"Ainda não atualizado");}
 static final ThreadLocal<SimpleDateFormat> DATE_LABEL=ThreadLocal.withInitial(()->new SimpleDateFormat("dd MMM · HH:mm",new Locale("pt","PT")));
 static String when(long d){return d==0?"":DATE_LABEL.get().format(new Date(d));}
 static void mergeFresh(Map<String,Item> merged,List<Item> fresh,long now){for(Item a:fresh){Item prev=merged.get(a.url);if(a.date==0)a.date=prev!=null&&prev.date>0?prev.date:now;merged.put(a.url,a);}}
 static boolean unchanged(boolean retained,int status,String hash,String previous){return status==304||(retained&&!hash.isEmpty()&&hash.equals(previous));}
 static List<Item> limitItems(Collection<Item> items){List<Item> all=new ArrayList<>(items);all.sort((a,b)->Long.compare(b.date,a.date));Set<String> titles=new HashSet<>();Map<String,Integer> counts=new HashMap<>();all.removeIf(a->{String r=regionOf(a.source);if(!titles.add(r+"|"+a.source+"|"+norm(a.title)))return true;int count=counts.getOrDefault(r,0);if(count>=LIMIT)return true;counts.put(r,count+1);return false;});return all;}
 static long backoff(int failures){return failures<3?0:Math.min(24L,6L*(1L<<Math.min(2,failures-3)))*3600000L;}
 static String digest(byte[] body){try{return java.util.Base64.getEncoder().encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(body));}catch(java.security.NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}}
 static void refresh(Context c){
  long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(90);
  String active=region(c);long now=System.currentTimeMillis();Map<String,Item> merged=new LinkedHashMap<>();for(Item a:load(c))if(a.date>now-7L*86400000&&!"ESPN FC".equals(a.source)&&!"Portugueses no estrangeiro · Google News".equals(a.source))merged.put(a.url,a);
  int enabled=0,ok=0;StringBuilder failures=new StringBuilder();SharedPreferences settings=prefs(c);Map<String,Response> validators=new HashMap<>();Map<String,String> hashes=new HashMap<>();long payload=0;
  for(String[] src:SOURCES){
   if(Thread.currentThread().isInterrupted())return;if(!active.equals(regionOf(src[0]))||!sourceEnabled(c,src[0]))continue;enabled++;
   if(settings.getLong("retry:"+src[0],0)>now){if(failures.length()>0)failures.append(", ");failures.append(src[0]).append(" (pausa)");continue;}
   try{
    if(System.nanoTime()>=deadline){if(failures.length()>0)failures.append(", ");failures.append(src[0]).append(" (adiado)");continue;}
    boolean retained=merged.values().stream().anyMatch(a->a.source.equals(src[0]));
    String etag=retained?settings.getString("etag:"+src[0],""):"",modified=retained?settings.getString("modified:"+src[0],""):"";
    Response response=request(src[1],MAX_FEED,etag,modified,Math.min(deadline,System.nanoTime()+TimeUnit.SECONDS.toNanos(15)));
    payload+=response.body.length;String hash=response.status==304?"":digest(response.body);
    if(!unchanged(retained,response.status,hash,settings.getString("body:"+src[0],""))){
     List<Item> fresh=parse(response.body,src[0],src[1],response.charset);if(fresh.isEmpty())throw new IOException("Sem artigos recentes");
     mergeFresh(merged,fresh,now);
     hashes.put(src[0],hash);
    }
    if(response.status!=304)validators.put(src[0],response);
    settings.edit().remove("retry:"+src[0]).remove("failcount:"+src[0]).putLong("lastOK:"+src[0],System.currentTimeMillis()).putInt("payload:"+src[0],response.body.length).apply();ok++;
   }catch(Exception ex){if(Thread.currentThread().isInterrupted())return;int count=settings.getInt("failcount:"+src[0],0)+1;settings.edit().putInt("failcount:"+src[0],count).putLong("retry:"+src[0],now+backoff(count)).apply();if(failures.length()>0)failures.append(", ");failures.append(src[0]);}
  }
  if(Thread.currentThread().isInterrupted())return;
  List<Item> all=limitItems(merged.values());
  try{
   if(ok>0||!hasSnapshot()||all.size()!=cached().size())save(c,all);
   SharedPreferences.Editor edit=settings.edit();for(Map.Entry<String,Response> e:validators.entrySet())edit.putString("etag:"+e.getKey(),e.getValue().etag).putString("modified:"+e.getKey(),e.getValue().modified);
   for(Map.Entry<String,String> h:hashes.entrySet())edit.putString("body:"+h.getKey(),h.getValue());long previous=settings.getLong("lastSuccess:"+active,0);if(ok>0)edit.putLong("lastSuccess:"+active,System.currentTimeMillis());
   edit.putLong("payload:"+active,payload).putString("status:"+active,(ok==0?(previous>0?"Sem atualização — notícias de "+when(previous):"Sem atualização"):"Atualizado "+when(System.currentTimeMillis()))+" · "+ok+"/"+enabled+" fontes").putString("failures:"+active,failures.toString()).apply();
  }catch(Exception ex){settings.edit().putString("status:"+active,"Erro ao guardar notícias").apply();all=cached();}
  NewsWidget.updateAll(c);notifyReaders();
  boolean photosChanged=false;long photoDeadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(45);
  if(images(c)){int count=0;List<Item> candidates=new ArrayList<>(all);String selected=settings.getString("filter:"+active,"Todos");candidates.removeIf(a->!active.equals(regionOf(a.source))||!sourceEnabled(c,a.source));candidates.sort((a,b)->Boolean.compare(match(b,selected),match(a,selected)));if(candidates.size()>50)candidates=new ArrayList<>(candidates.subList(0,50));for(Item a:candidates){if(Thread.currentThread().isInterrupted()||System.nanoTime()>=photoDeadline)break;if(!active.equals(regionOf(a.source))||!sourceEnabled(c,a.source)||a.image.isEmpty()||(photo(c,a).isFile()&&thumb(c,a).isFile()))continue;if(now-settings.getLong("evicted:"+photo(c,a).getName(),0)<86400000L||now-settings.getLong("evicted:"+thumb(c,a).getName(),0)<86400000L)continue;if(count++>=12)break;photosChanged|=fetchPhoto(c,a,photoDeadline);}}
  Set<String> before=availablePhotos;prunePhotos(c,all);if(photosChanged||!before.equals(availablePhotos)){NewsWidget.updateAll(c);notifyReaders();}
 }
}
