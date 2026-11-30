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
                    System.out.println("LIVE_PARSER: "+source+" accepted="+items.size()+" dates="+dates+" photos="+photos);
                } catch(Exception ex) {
                    System.out.println("LIVE_PARSER: "+source+" rejected="+ex.getClass().getSimpleName());
                }
            }
        }
        System.out.println("LIVE_PARSER: "+accepted+"/"+tested+" downloaded feeds ingested");
    }
}
