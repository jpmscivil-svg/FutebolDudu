package pt.dudu.futebol;
import android.content.*;import android.graphics.Bitmap;import android.view.View;import android.widget.*;import java.util.*;
public class WidgetRows extends RemoteViewsService {
 @Override public RemoteViewsFactory onGetViewFactory(Intent intent){return new Rows(getApplicationContext());}
 static final class Rows implements RemoteViewsFactory {
  final Context c;volatile List<News.Item> rows=Collections.emptyList();Rows(Context c){this.c=c;}
  public void onCreate(){} public void onDestroy(){rows=Collections.emptyList();}public void onDataSetChanged(){List<News.Item> next=News.visible(c,News.filter(c));if(next.size()>50)next=new ArrayList<>(next.subList(0,50));rows=Collections.unmodifiableList(next);}
  public int getCount(){return rows.size();}public long getItemId(int p){List<News.Item> current=rows;return p<0||p>=current.size()?AdapterView.INVALID_ROW_ID:java.util.UUID.nameUUIDFromBytes(current.get(p).url.getBytes(java.nio.charset.StandardCharsets.UTF_8)).getMostSignificantBits();}public boolean hasStableIds(){return true;}public int getViewTypeCount(){return 1;}public RemoteViews getLoadingView(){RemoteViews r=new RemoteViews(c.getPackageName(),R.layout.widget_row);r.setTextViewText(R.id.row_title,"");r.setTextViewText(R.id.row_meta,"");r.setViewVisibility(R.id.row_photo,View.GONE);return r;}
  public RemoteViews getViewAt(int p){List<News.Item> current=rows;if(p<0||p>=current.size())return null;News.Item a=current.get(p);RemoteViews r=new RemoteViews(c.getPackageName(),R.layout.widget_row);r.setTextViewText(R.id.row_title,a.title);r.setTextViewText(R.id.row_meta,a.source+" · "+News.when(a.date));Bitmap b=News.widgetBitmap(c,a);if(b!=null){r.setImageViewBitmap(R.id.row_photo,b);r.setViewVisibility(R.id.row_photo,View.VISIBLE);}else r.setViewVisibility(R.id.row_photo,View.GONE);r.setOnClickFillInIntent(R.id.row_root,new Intent().putExtra("url",a.url));return r;}
 }
}
