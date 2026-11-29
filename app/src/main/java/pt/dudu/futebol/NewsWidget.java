package pt.dudu.futebol;
import android.app.*;import android.appwidget.*;import android.content.*;import android.net.Uri;import android.widget.RemoteViews;
public class NewsWidget extends AppWidgetProvider {
 static final String REFRESH="pt.dudu.futebol.REFRESH";
 static void updateAll(Context c){AppWidgetManager m=AppWidgetManager.getInstance(c);for(int id:m.getAppWidgetIds(new ComponentName(c,NewsWidget.class)))update(c,m,id);}
 static void update(Context c,AppWidgetManager m,int id){RemoteViews r=new RemoteViews(c.getPackageName(),R.layout.widget);Intent svc=new Intent(c,WidgetRows.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).setData(Uri.parse("dudu://widget/"+id));r.setRemoteAdapter(R.id.widget_list,svc);r.setEmptyView(R.id.widget_list,R.id.widget_empty);r.setTextViewText(R.id.widget_status,News.region(c)+" · "+News.filter(c)+" · "+News.status(c));r.setOnClickPendingIntent(R.id.widget_open,PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));r.setOnClickPendingIntent(R.id.widget_refresh,PendingIntent.getBroadcast(c,id,new Intent(c,NewsWidget.class).setAction(REFRESH),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));int flags=PendingIntent.FLAG_UPDATE_CURRENT|(android.os.Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0);r.setPendingIntentTemplate(R.id.widget_list,PendingIntent.getActivity(c,id,new Intent(c,ArticleActivity.class),flags));m.updateAppWidget(id,r);m.notifyAppWidgetViewDataChanged(id,R.id.widget_list);}
 @Override public void onUpdate(Context c,AppWidgetManager m,int[] ids){for(int id:ids)update(c,m,id);RefreshJob.schedule(c);if(!News.cache(c).exists()||System.currentTimeMillis()-News.lastSuccess(c)>15*60000L)RefreshJob.now(c);}
 @Override public void onEnabled(Context c){RefreshJob.schedule(c);}
 @Override public void onDisabled(Context c){RefreshJob.cancelPeriodic(c);}
 @Override public void onReceive(Context c,Intent i){super.onReceive(c,i);if(REFRESH.equals(i.getAction()))RefreshJob.now(c);}
}
