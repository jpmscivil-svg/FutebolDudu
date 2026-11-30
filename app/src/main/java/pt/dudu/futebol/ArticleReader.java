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
    private static final String[] READER_HOSTS={"bbc.co.uk","bbc.com","skysports.com","diadejogo.pt","rtp.pt","football-italia.net","portugoal.net"};
    static boolean readerAllowed(String host){if(host==null)return false;host=host.toLowerCase(Locale.ROOT);for(String domain:READER_HOSTS)if(host.equals(domain)||host.endsWith("."+domain))return true;return false;}
    private static final String[] DOMAINS={"abola.pt","record.pt","iol.pt","zerozero.pt","diadejogo.pt","ojogo.pt","bbc.co.uk","bbc.com","skysports.com","theguardian.com","football-italia.net","rtp.pt","lemonde.fr","portugoal.net"};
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
        try{if(!News.https(address)||!readerAllowed(new URL(address).getHost()))return fallback("Abra a fonte original para ler a notícia");}catch(Exception e){return fallback("Ligação inválida");}
        String cached=ArticleCache.read(c,address);if(cached!=null)return new Result(cached,"cache");
        if(News.prefs(c).getBoolean("reader_wifi_only",false)){android.net.ConnectivityManager cm=(android.net.ConnectivityManager)c.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);if(cm==null||cm.isActiveNetworkMetered())return fallback("Texto disponível apenas em ligação não tarifada");}
        Result result=read(address,summary);if(result.text!=null&&!Thread.currentThread().isInterrupted())ArticleCache.write(c,address,result.text);return result;
    }
    static Result read(String address,String summary){
        try{
            if(!News.https(address)||!readerAllowed(new URL(address).getHost()))return fallback("Abra a fonte original para ler a notícia");
            News.Response response=News.request(address,MAX,"","",System.nanoTime()+TimeUnit.SECONDS.toNanos(15),ArticleReader::readerAllowed);
            if(Thread.currentThread().isInterrupted())return fallback("Pedido cancelado");
            if(response.mime==null||!(response.mime.toLowerCase(Locale.ROOT).startsWith("text/html")||response.mime.toLowerCase(Locale.ROOT).startsWith("application/xhtml+xml")))return fallback("Formato não suportado");
            Document doc=Jsoup.parse(new ByteArrayInputStream(response.body),response.charset,address);
            return extract(doc,summary);
        }catch(Exception e){String msg=e.getMessage();return fallback(msg!=null&&msg.matches("HTTP [0-9]{3}")?"Texto indisponível — "+msg:"Texto indisponível — sem ligação ou acesso limitado");}
    }
    private static final java.util.regex.Pattern RESTRICTED=java.util.regex.Pattern.compile("(?i)\"isAccessibleForFree\"\\s*:\\s*(?:false\\b|\"false\"|0\\b|\"0\")");
    static boolean restricted(Object node){
        if(node instanceof org.json.JSONObject){
            org.json.JSONObject obj=(org.json.JSONObject)node;
            Iterator<String> keys=obj.keys();
            while(keys.hasNext()){String key=keys.next();Object value=obj.opt(key);if("isAccessibleForFree".equalsIgnoreCase(key)){String flag=String.valueOf(value).trim();if("false".equalsIgnoreCase(flag)||"0".equals(flag))return true;}if(restricted(value))return true;}
        }else if(node instanceof org.json.JSONArray){org.json.JSONArray array=(org.json.JSONArray)node;for(int i=0;i<array.length();i++)if(restricted(array.opt(i)))return true;}
        return false;
    }
    static Result extract(Document doc,String summary){
        for(Element meta:doc.select("meta[itemprop=isAccessibleForFree],meta[property=isAccessibleForFree]")){
            if("false".equalsIgnoreCase(meta.attr("content").trim())||"0".equals(meta.attr("content").trim()))return fallback("Acesso limitado pelo editor");
        }
        for(Element script:doc.select("script[type=application/ld+json]")){
            String json=script.data();
            if(RESTRICTED.matcher(json).find())return fallback("Acesso limitado pelo editor");
            try{Object value=new org.json.JSONTokener(json).nextValue();if(restricted(value))return fallback("Acesso limitado pelo editor");}catch(org.json.JSONException ignored){}
        }
        if(!doc.select("[data-paywall=true],[data-premium=true],[data-subscriber-only=true],[data-access=paid],[itemprop=isAccessibleForFree][content=false],.paywall,.premium,.premium-content,.subscription-wall,.subscriber-only,[data-testid=paywall],[class*=paywall],[class*=locked],[class*=premium],[class*=subscriber],[class*=subscription],[class*=assinante],[class*=is-locked],.hidden").isEmpty())return fallback("Acesso limitado pelo editor");
        doc.select("script,style,noscript,iframe,nav,body > header,body > footer,aside,form,button,figure,[hidden],[aria-hidden=true],[style*=display:none],[style*=display: none],[style*=visibility:hidden],[style*=visibility: hidden],.advertisement,.ad,.related,.recommended,.newsletter,.social-share,.article-footer,[class*=related],[class*=recommend]").remove();
        String[] selectors={"[itemprop=articleBody]","[data-testid=article-body]",".entry-content",".article__content",".article-body",".article__body",".article-content",".story-body",".story__body",".news-content",".noticia-texto",".itemFullText","article"};
        // Candidate selectors are intentionally conservative; do not fall back to a whole page or main element.
        for(String selector:selectors){
            org.jsoup.select.Elements sections=doc.select(selector);
            if(sections.isEmpty())continue;
            List<Element> candidates=new ArrayList<>(sections);candidates.removeIf(x->sections.stream().anyMatch(y->x!=y&&y.parents().contains(x)));
            List<String> matches=new ArrayList<>();
            for(Element section:candidates){
                List<String> paragraphs=new ArrayList<>();Set<String> seen=new HashSet<>();
                for(Element p:section.select("p,h2,h3")){
                    String value=p.text().trim();String heading=News.norm(value);if(heading.matches("^(leia tambem|read more|related articles|related news|veja tambem|mais noticias)( .*)?$"))break;
                    if(value.length()<20||p.select("a").text().length()>value.length()*0.65)continue;
                    if(seen.add(value))paragraphs.add(value);
                }
                String value=String.join("\n\n",paragraphs);
                if(paragraphs.size()<2||value.length()<200||value.length()<=summary.length()+30||value.length()>45000)continue;
                matches.add(value);
            }
            if(matches.size()==1)return new Result(matches.get(0),null);
            if(matches.size()>1)return fallback("Vários blocos de texto — abra a fonte");
        }
        return fallback("Sem texto adicional identificado além do resumo");
    }
}
