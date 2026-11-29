package pt.dudu.futebol;
import android.content.*;import android.graphics.Bitmap;import android.view.View;import android.widget.*;import java.util.*;
public class WidgetRows extends RemoteViewsService {
 @Override public RemoteViewsFactory onGetViewFactory(Intent intent){return new Rows(getApplicationContext());}
 static final class Rows implements RemoteViewsFactory {
  final Context c;List<News.Item> rows=new ArrayList<>();Rows(Context c){this.c=c;}
  public void onCreate(){} public void onDestroy(){rows.clear();}public void onDataSetChanged(){rows=News.visible(c,News.filter(c));if(rows.size()>50)rows=new ArrayList<>(rows.subList(0,50));}
  public int getCount(){return rows.size();}public long getItemId(int p){return java.util.UUID.nameUUIDFromBytes(rows.get(p).url.getBytes(java.nio.charset.StandardCharsets.UTF_8)).getMostSignificantBits();}public boolean hasStableIds(){return true;}public int getViewTypeCount(){return 1;}public RemoteViews getLoadingView(){RemoteViews r=new RemoteViews(c.getPackageName(),R.layout.widget_row);r.setTextViewText(R.id.row_title,"");r.setTextViewText(R.id.row_meta,"");r.setViewVisibility(R.id.row_photo,View.GONE);return r;}
  public RemoteViews getViewAt(int p){if(p<0||p>=rows.size())return null;News.Item a=rows.get(p);RemoteViews r=new RemoteViews(c.getPackageName(),R.layout.widget_row);r.setTextViewText(R.id.row_title,a.title);r.setTextViewText(R.id.row_meta,a.source+" · "+News.when(a.date));Bitmap b=News.widgetBitmap(c,a);if(b!=null){r.setImageViewBitmap(R.id.row_photo,b);r.setViewVisibility(R.id.row_photo,View.VISIBLE);}else r.setViewVisibility(R.id.row_photo,View.GONE);r.setOnClickFillInIntent(R.id.row_root,new Intent().putExtra("url",a.url));return r;}
 }
}
