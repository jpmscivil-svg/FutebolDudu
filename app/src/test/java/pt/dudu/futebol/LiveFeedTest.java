package pt.dudu.futebol;

import org.junit.Test;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Stream;

/** Live diagnostics only. Publisher payloads stay in temporary runner files. */
public class LiveFeedTest {
    @Test public void configuredLiveFeeds() throws Exception {
        String directory = System.getenv("DUDU_FEED_FIXTURES");
        if (directory == null || !Files.isDirectory(Paths.get(directory))) {
            System.out.println("LIVE_PARSER: no fixtures available");
            return;
        }
        int tested=0, accepted=0;
        List<News.Item> articleSamples=new ArrayList<>();
        try (Stream<Path> paths=Files.list(Paths.get(directory))) {
            for(Path meta:(Iterable<Path>)paths.filter(p->p.toString().endsWith(".meta")).sorted()::iterator) {
                List<String> fields=Files.readAllLines(meta,StandardCharsets.UTF_8);
                String source=fields.get(0), url=fields.get(1), charset=fields.size()>2?fields.get(2):"";
                Path xml=meta.resolveSibling(meta.getFileName().toString().replace(".meta",".xml"));
                tested++;
                try {
                    List<News.Item> items=News.parse(Files.readAllBytes(xml),source,url,charset.isEmpty()?null:charset);
                    long dates=items.stream().filter(x->x.date>0).count();
                    long photos=items.stream().filter(x->!x.image.isEmpty()).count();
                    if(!items.isEmpty())accepted++;
                    if(!source.contains("Google News"))for(News.Item item:items){try{if(ArticleReader.allowed(new java.net.URL(item.url).getHost())){articleSamples.add(item);break;}}catch(Exception ignored){}}
                    System.out.println("LIVE_PARSER: "+source+" accepted="+items.size()+" dates="+dates+" photos="+photos);
                    if(dates==0){org.jsoup.nodes.Document feed=org.jsoup.Jsoup.parse(new java.io.ByteArrayInputStream(Files.readAllBytes(xml)),charset.isEmpty()?null:charset,url,org.jsoup.parser.Parser.xmlParser());org.jsoup.nodes.Element entry=feed.selectFirst("item,entry");if(entry!=null)for(org.jsoup.nodes.Element field:entry.children())if(field.tagName().toLowerCase(Locale.ROOT).matches(".*(date|time|published|updated|created).*"))System.out.println("DATE_FIELD: "+source+" "+field.tagName()+"="+News.cap(field.text(),120));}
                } catch(Exception ex) {
                    System.out.println("LIVE_PARSER: "+source+" rejected="+ex.getClass().getSimpleName());
                }
            }
        }
        System.out.println("LIVE_PARSER: "+accepted+"/"+tested+" downloaded feeds ingested");
        java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(3);
        try {
            List<java.util.concurrent.Callable<String>> tasks=new ArrayList<>();
            for(News.Item item:articleSamples)tasks.add(()->{ArticleReader.Result result=ArticleReader.read(item.url,item.summary);return "LIVE_READER: "+item.source+" "+(result.text==null?result.message:"extracted "+result.text.length()+" characters (not proof of completeness)");});
            for(java.util.concurrent.Future<String> result:pool.invokeAll(tasks,75,java.util.concurrent.TimeUnit.SECONDS)){
                try{System.out.println(result.get());}catch(Exception e){System.out.println("LIVE_READER: timed out");}
            }
        }finally{pool.shutdownNow();}
    }
}
