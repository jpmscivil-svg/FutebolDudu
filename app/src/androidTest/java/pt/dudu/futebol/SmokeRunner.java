package pt.dudu.futebol;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.FrameLayout;
import android.view.View;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

public final class SmokeRunner extends Instrumentation {
    private String measureScroll(MainActivity activity,android.widget.ListView list,String name)throws Exception{
        android.os.HandlerThread metricsThread=new android.os.HandlerThread("frame-metrics");metricsThread.start();
        java.util.List<Long> totals=java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        java.util.List<Long> draws=java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        java.util.List<Long> layouts=java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        java.util.concurrent.atomic.AtomicInteger dropped=new java.util.concurrent.atomic.AtomicInteger();
        android.view.Window.OnFrameMetricsAvailableListener listener=(window,metric,lost)->{
            long total=metric.getMetric(android.view.FrameMetrics.TOTAL_DURATION);if(total>0){totals.add(total);draws.add(metric.getMetric(android.view.FrameMetrics.DRAW_DURATION));layouts.add(metric.getMetric(android.view.FrameMetrics.LAYOUT_MEASURE_DURATION));}dropped.addAndGet(lost);
        };
        try{
            runOnMainSync(()->{list.setSelection(0);activity.getWindow().addOnFrameMetricsAvailableListener(listener,new android.os.Handler(metricsThread.getLooper()));});
            Thread.sleep(300);
            for(int i=0;i<6;i++){runOnMainSync(()->list.smoothScrollBy(1200,350));Thread.sleep(450);}
            waitForIdleSync();Thread.sleep(200);
        }finally{runOnMainSync(()->activity.getWindow().removeOnFrameMetricsAvailableListener(listener));metricsThread.quitSafely();metricsThread.join(2000);}
        java.util.List<Long> sorted=new java.util.ArrayList<>(totals);java.util.Collections.sort(sorted);
        long slow=sorted.stream().filter(v->v>16666667L).count();double p90=sorted.isEmpty()?0:sorted.get(Math.min(sorted.size()-1,(int)Math.ceil(sorted.size()*0.9)-1))/1000000.0;
        double percent=sorted.isEmpty()?0:100.0*slow/sorted.size();
        return String.format(java.util.Locale.ROOT,"%s frames=%d dropped=%d over16.67ms=%.1f%% p90=%.1fms avgDraw=%.2fms avgLayout=%.2fms",name,sorted.size(),dropped.get(),percent,p90,draws.stream().mapToLong(Long::longValue).average().orElse(0)/1000000.0,layouts.stream().mapToLong(Long::longValue).average().orElse(0)/1000000.0);
    }
    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context context = getTargetContext();
            List<News.Item> fixture = new ArrayList<>();
            for (int i = 0; i < 80; i++) {
                fixture.add(new News.Item("FC Porto fixture " + i,
                        "https://example.org/" + i, "Teste", "Notícia de teste", "https://example.org/photo/"+i+".jpg", "Futebol",
                        System.currentTimeMillis() - i * 60000L));
            }
            News.Item uk=new News.Item("Portugal boss names squad","https://example.org/uk","BBC Sport","Fixture","","Futebol",System.currentTimeMillis());
            fixture.add(uk);
            News.save(context, fixture);
            android.graphics.Bitmap image=android.graphics.Bitmap.createBitmap(640,400,android.graphics.Bitmap.Config.RGB_565);
            image.eraseColor(0xffbc202a);
            int photoCount=0;for(News.Item item:fixture){if(!item.image.isEmpty()&&photoCount++<10){require(News.writeJpeg(News.photo(context,item),image,75),"photo fixture write");require(News.createThumb(context,item,image),"thumbnail fixture write");}}
            image.recycle();News.indexPhotos(context);
            String publicText="Fictional public test article. No network request is required.";
            ArticleCache.write(context,"https://www.bbc.co.uk/sport/football/fixture",publicText);
            require(publicText.equals(ArticleReader.read(context,"https://www.bbc.co.uk/sport/football/fixture","").text),"cache-first reader");
            require(News.toggleBookmark(context,fixture.get(0)),"bookmark write");
            News.bookmarks=null;
            require(News.saved(context).size()==1,"bookmark reload");
            require(News.toggleBookmark(context,fixture.get(0)),"bookmark remove");
            News.bookmarks=null;
            require(News.saved(context).isEmpty(),"bookmark reload after remove");
            require(News.importBookmarks(context,News.serializeBookmarks(java.util.Collections.singletonList(fixture.get(0)))),"import bookmark");require(News.importBookmarks(context,News.exportBookmarks(context)),"reimport bookmarks");require(News.saved(context).size()==1,"import deduplicates");require(News.toggleBookmark(context,fixture.get(0)),"clean imported bookmark");
            java.io.File bookmarks=new java.io.File(context.getFilesDir(),"bookmarks.json");
            byte[] broken="{broken".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            try(java.io.FileOutputStream out=new java.io.FileOutputStream(bookmarks)){out.write(broken);}
            News.bookmarks=null;
            require(!News.toggleBookmark(context,fixture.get(0)),"reject writes after corruption");
            require(java.util.Arrays.equals(broken,java.nio.file.Files.readAllBytes(bookmarks.toPath())),"corrupt file preserved");
            require(bookmarks.delete(),"remove synthetic corruption fixture");
            News.bookmarks=null;News.saved(context);
            News.prefs(context).edit().putLong("lastSuccess:Portugal", System.currentTimeMillis()).putLong("lastSuccess:UK",System.currentTimeMillis()).putLong("lastSuccess:Internacional",System.currentTimeMillis()).putString("region", "Portugal")
                    .putString("filter", "Todos").putBoolean("images", true).commit();
            Intent intent = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            MainActivity activity = (MainActivity) startActivitySync(intent);
            waitForIdleSync();
            runOnMainSync(() -> {
                require(activity.list.getAdapter().getCount() == 80, "cache list count");
                View row=activity.adapter.getView(20,null,activity.list);MainActivity.Holder holder=(MainActivity.Holder)row.getTag();require(holder.photo.getVisibility()==View.GONE,"missing photo slot hidden");
                activity.list.setSelection(25);
                activity.query = "fixture 42";
                activity.renderList();
                require(activity.list.getAdapter().getCount() == 1, "search result");
                activity.query = "";
                activity.renderList();
                require(activity.list.getAdapter().getCount() == 80, "clear search");
                News.prefs(context).edit().putString("region","UK").apply();activity.render();require(activity.list.getAdapter().getCount()==1,"UK region isolation");
                News.prefs(context).edit().putString("region","Portugal").apply();activity.render();require(activity.list.getAdapter().getCount()==80,"Portugal region isolation");
            });
            // Real tab clicks after the ListView has laid out and scrolled.
            runOnMainSync(()->activity.list.setSelection(45));
            waitForIdleSync();
            runOnMainSync(()->activity.regions.getChildAt(1).performClick());
            waitForIdleSync();
            runOnMainSync(()->{require(activity.adapter.getCount()==1,"UK actual click");require(activity.adapter.getItemId(45)==android.widget.AdapterView.INVALID_ROW_ID,"stale adapter position");});
            runOnMainSync(()->activity.regions.getChildAt(2).performClick());
            waitForIdleSync();
            runOnMainSync(()->{require(activity.adapter.getCount()==0,"empty international actual click");require(activity.adapter.getItemId(0)==android.widget.AdapterView.INVALID_ROW_ID,"empty adapter ID");});
            runOnMainSync(()->activity.regions.getChildAt(0).performClick());
            waitForIdleSync();
            runOnMainSync(()->require(activity.adapter.getCount()==80,"return to Portugal"));
            // Empty UK, as on a new installation before the first regional fetch.
            List<News.Item> portugalOnly=new ArrayList<>(fixture);portugalOnly.remove(uk);News.save(context,portugalOnly);
            runOnMainSync(()->{activity.render();activity.list.setSelection(35);});
            waitForIdleSync();
            runOnMainSync(()->activity.regions.getChildAt(1).performClick());
            waitForIdleSync();
            runOnMainSync(()->require(activity.adapter.getCount()==0,"first UK visit empty"));
            runOnMainSync(()->activity.regions.getChildAt(2).performClick());
            waitForIdleSync();
            runOnMainSync(()->require(activity.adapter.getCount()==0,"first international visit empty"));
            News.save(context,fixture);
            runOnMainSync(()->activity.regions.getChildAt(0).performClick());
            waitForIdleSync();
            WidgetRows.Rows rows = new WidgetRows.Rows(context);
            rows.onCreate();
            rows.onDataSetChanged();
            require(rows.getCount() == 50, "widget row limit");
            require(rows.hasStableIds(), "widget stable IDs");require(rows.getItemId(80)==android.widget.AdapterView.INVALID_ROW_ID,"widget stale position");
            long id = rows.getItemId(0);
            rows.onDataSetChanged();
            require(id == rows.getItemId(0), "widget identity");
            runOnMainSync(() -> {
                View view = rows.getViewAt(0).apply(context, new FrameLayout(context));
                TextView title = view.findViewById(R.id.row_title);
                require(title.getText().toString().equals("FC Porto fixture 0"), "widget headline");
                require(view.findViewById(R.id.row_photo).getVisibility()==View.VISIBLE,"widget photo");
                activity.list.setSelection(0);
            });
            rows.onDestroy();
            String appMetrics=measureScroll(activity,activity.list,"APP");
            final android.widget.ListView[] control=new android.widget.ListView[1];runOnMainSync(()->{control[0]=new android.widget.ListView(activity);java.util.List<String> labels=new ArrayList<>();for(int i=0;i<80;i++)labels.add("Control fixture "+i);control[0].setAdapter(new android.widget.ArrayAdapter<String>(activity,android.R.layout.simple_list_item_1,labels){@Override public View getView(int position,View convertView,android.view.ViewGroup parent){View row=super.getView(position,convertView,parent);row.setMinimumHeight(activity.dp(130));return row;}});activity.setContentView(control[0]);});waitForIdleSync();String controlMetrics=measureScroll(activity,control[0],"CONTROL");
            runOnMainSync(activity::finish);
            result.putString("stream", "\n"+appMetrics+"\n"+controlMetrics+"\nDUDU_SMOKE_PASS\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("stream", "\nDUDU_SMOKE_FAIL\n" + android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
