package pt.dudu.futebol;
import org.junit.Test;
import static org.junit.Assert.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public class NewsTest {
 @Test public void rssExtractsPlainTextAndOneImage() throws Exception {
 String xml="<rss xmlns:media='http://search.yahoo.com/mrss/' version='2.0'><channel><item><title>FC Porto &amp; Benfica</title><link>https://example.org/1</link><description><![CDATA[<p>Texto de teste</p><img src='https://example.org/other.jpg'>]]></description><media:thumbnail url='https://example.org/main.jpg'/></item></channel></rss>";
 List<News.Item> a=News.parse(xml.getBytes(StandardCharsets.UTF_8),"Teste","https://example.org/rss");assertEquals(1,a.size());assertEquals("FC Porto & Benfica",a.get(0).title);assertEquals("Texto de teste",a.get(0).summary);assertEquals("https://example.org/main.jpg",a.get(0).image);assertTrue(News.match(a.get(0),"FC Porto"));assertFalse(News.match(a.get(0),"Braga"));
 }
 @Test public void rejectsMissingLinkAndUnsafeScheme() throws Exception {String xml="<rss><channel><item><title>Sem link</title></item><item><title>Inseguro</title><link>javascript:alert(1)</link></item></channel></rss>";assertTrue(News.parse(xml.getBytes(StandardCharsets.UTF_8),"Teste","https://example.org/rss").isEmpty());}
 @Test public void atomLinks() throws Exception {String xml="<feed xmlns='http://www.w3.org/2005/Atom'><entry><title>Mercado</title><link rel='alternate' href='https://example.org/article'/><summary>Notícia</summary></entry></feed>";assertEquals("https://example.org/article",News.parse(xml.getBytes(StandardCharsets.UTF_8),"Teste","https://example.org/rss").get(0).url);}
 @Test public void normalizesPortuguese() {assertEquals("selecao portuguesa",News.norm("Seleção Portuguesa!"));}
 @Test(expected=java.io.IOException.class) public void htmlIsNotFeed() throws Exception {News.parse("<html><body>Blocked</body></html>".getBytes(StandardCharsets.UTF_8),"Teste","https://example.org/rss");}
 @Test public void clubFilterAvoidsCommonFalsePositives(){assertFalse(News.match(new News.Item("Liga Portugal: Benfica vence","https://example.org/1","Teste","","","",1),"Seleção"));assertFalse(News.match(new News.Item("Sporting de Braga vence","https://example.org/2","Teste","","","",1),"Sporting"));assertTrue(News.match(new News.Item("Seleção nacional convocada","https://example.org/3","Teste","","","",1),"Seleção"));}
 @Test public void datesAndMissingDates(){assertTrue(News.parseDate("2026-11-29T10:00:00.123456Z")>0);assertTrue(News.parseDate("Sun, 29 Nov 2026 10:00 +0000")>0);assertEquals(0,News.parseDate("invalid"));}
 @Test public void excludesModalidades()throws Exception{String xml="<rss><channel><item><title>Sporting vence Benfica</title><link>https://example.org/modalidades/1</link></item></channel></rss>";assertTrue(News.parse(xml.getBytes(StandardCharsets.UTF_8),"Teste","https://example.org/rss").isEmpty());}
}
