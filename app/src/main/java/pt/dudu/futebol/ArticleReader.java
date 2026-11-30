package pt.dudu.futebol;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import java.io.ByteArrayInputStream;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;

final class ArticleReader {
    static final ExecutorService EXEC = Executors.newFixedThreadPool(2);
    static final int MAX = 2*1024*1024;
    private static final String[] DOMAINS={"abola.pt","record.pt","iol.pt","zerozero.pt","diadejogo.pt","ojogo.pt","bbc.co.uk","bbc.com","skysports.com","theguardian.com","football-italia.net","rtp.pt","lemonde.fr"};
    static boolean allowed(String host){
        if(host==null)return false;
        host=host.toLowerCase(Locale.ROOT);
        for(String domain:DOMAINS)if(host.equals(domain)||host.endsWith("."+domain))return true;
        return false;
    }
    static final class Result {
        final String text,message;
        Result(String text,String message){this.text=text;this.message=message;}
    }
    static Result fallback(String message){return new Result(null,message+" · Resumo da fonte");}
    static Result read(android.content.Context c,String address,String summary){
        String cached=ArticleCache.read(c,address);if(cached!=null)return new Result(cached,"cache");
        if(News.prefs(c).getBoolean("reader_wifi_only",false)){android.net.ConnectivityManager cm=(android.net.ConnectivityManager)c.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);if(cm==null||cm.isActiveNetworkMetered())return fallback("Texto disponível apenas em ligação não tarifada");}
        Result result=read(address,summary);if(result.text!=null&&!Thread.currentThread().isInterrupted())ArticleCache.write(c,address,result.text);return result;
    }
    static Result read(String address,String summary){
        try{
            if(!News.https(address)||!allowed(new URL(address).getHost()))return fallback("Abra a fonte original para ler a notícia");
            News.Response response=News.request(address,MAX,"","",System.nanoTime()+TimeUnit.SECONDS.toNanos(15),ArticleReader::allowed);
            if(Thread.currentThread().isInterrupted())return fallback("Pedido cancelado");
            if(response.mime==null||!(response.mime.toLowerCase(Locale.ROOT).startsWith("text/html")||response.mime.toLowerCase(Locale.ROOT).startsWith("application/xhtml+xml")))return fallback("Formato não suportado");
            Document doc=Jsoup.parse(new ByteArrayInputStream(response.body),response.charset,address);
            return extract(doc,summary);
        }catch(Exception e){return fallback("Texto indisponível — sem ligação ou acesso limitado");}
    }
    private static final java.util.regex.Pattern RESTRICTED=java.util.regex.Pattern.compile("(?i)\"isAccessibleForFree\"\\s*:\\s*(?:false\\b|\"false\"|0\\b|\"0\")");
    static Result extract(Document doc,String summary){
        for(Element meta:doc.select("meta[itemprop=isAccessibleForFree],meta[property=isAccessibleForFree]")){
            if("false".equalsIgnoreCase(meta.attr("content").trim())||"0".equals(meta.attr("content").trim()))return fallback("Acesso limitado pelo editor");
        }
        for(Element script:doc.select("script[type=application/ld+json]")){
            if(RESTRICTED.matcher(script.data()).find())return fallback("Acesso limitado pelo editor");
        }
        if(!doc.select("[data-paywall=true],[data-premium=true],.paywall,.premium,.premium-content,.subscription-wall,.subscriber-only,[data-testid=paywall],[class*=paywall]").isEmpty())return fallback("Acesso limitado pelo editor");
        doc.select("script,style,noscript,iframe,nav,body > header,body > footer,aside,form,button,figure,[hidden],[aria-hidden=true],[style*=display:none],[style*=display: none],.advertisement,.ad,.related,.recommended,.newsletter,.social-share,.article-footer,[class*=related],[class*=recommend]").remove();
        String[] selectors={"[itemprop=articleBody]","[data-testid=article-body]","[data-component=text-block]",".article-body, .article__body, .article-content, .story-body, .story__body, .news-content, .noticia-texto","article"};
        for(String selector:selectors){
            for(Element section:doc.select(selector)){
                List<String> paragraphs=new ArrayList<>();Set<String> seen=new HashSet<>();
                for(Element p:section.select("p,h2,h3")){
                    String value=p.text().trim();
                    if(value.length()<20||p.select("a").text().length()>value.length()*0.65)continue;
                    if(seen.add(value))paragraphs.add(value);
                }
                String value=String.join("\n\n",paragraphs);
                if(paragraphs.size()<2||value.length()<200||value.length()<=summary.length()+30||value.length()>45000)continue;
                return new Result(value,null);
            }
        }
        return fallback("Sem texto adicional identificado além do resumo");
    }
}
