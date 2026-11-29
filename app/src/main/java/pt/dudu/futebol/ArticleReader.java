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
    private static final String[] DOMAINS={"abola.pt","record.pt","iol.pt","zerozero.pt","diadejogo.pt","ojogo.pt","bbc.co.uk","bbc.com","skysports.com","theguardian.com","espn.com","football-italia.net"};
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
    static Result read(String address,String summary){
        try{
            if(!News.https(address)||!allowed(new URL(address).getHost()))return fallback("Abra a fonte original para ler a notícia");
            News.Response response=News.request(address,MAX,"","",System.nanoTime()+TimeUnit.SECONDS.toNanos(15),ArticleReader::allowed);
            if(Thread.currentThread().isInterrupted())return fallback("Pedido cancelado");
            Document doc=Jsoup.parse(new ByteArrayInputStream(response.body),response.charset,address);
            return extract(doc,summary);
        }catch(Exception e){return fallback("Texto indisponível — sem ligação ou acesso limitado");}
    }
    static Result extract(Document doc,String summary){
        for(Element meta:doc.select("meta[itemprop=isAccessibleForFree],meta[property=isAccessibleForFree]")){
            if("false".equalsIgnoreCase(meta.attr("content"))||"0".equals(meta.attr("content")))return fallback("Acesso limitado pelo editor");
        }
        // Do not read scripts, structured-data article bodies, hidden content or subscription containers.
        if(!doc.select("[data-paywall=true],[data-premium=true],.paywall,.premium-content,.subscription-wall,[data-testid=paywall]").isEmpty())return fallback("Acesso limitado pelo editor");
        doc.select("script,style,noscript,iframe,nav,header,footer,aside,form,button,figure,[hidden],[aria-hidden=true],[style*=display:none],[style*=display: none],.advertisement,.ad,.related,.recommended,.newsletter,.social-share,.article-footer").remove();
        String best="";
        for(Element section:doc.select("[itemprop=articleBody], [data-testid=article-body], .article-body, .article__body, .article-content, .story-body, .story__body, .news-content, .noticia-texto, article, main")){
            List<String> paragraphs=new ArrayList<>();Set<String> seen=new HashSet<>();
            for(Element p:section.select("p,h2,h3")){
                String text=p.text().trim();
                if(text.length()<20||p.parents().stream().anyMatch(x->x.hasClass("related")||x.hasClass("paywall")))continue;
                if(p.select("a").text().length()>text.length()*0.65)continue;
                if(seen.add(text))paragraphs.add(text);
            }
            String text=String.join("\n\n",paragraphs);
            if(paragraphs.size()>=2&&text.length()>best.length())best=text;
        }
        if(best.length()<200||best.length()<=summary.length()+30)return fallback("Texto completo não identificado");
        if(best.length()>45000)return fallback("Notícia demasiado extensa");
        return new Result(best,null);
    }
}
