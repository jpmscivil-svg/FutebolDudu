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
            java.io.File bookmarks=new java.io.File(context.getFilesDir(),"bookmarks.json");
            byte[] broken="{broken".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            try(java.io.FileOutputStream out=new java.io.FileOutputStream(bookmarks)){out.write(broken);}
            News.bookmarks=null;
            require(!News.toggleBookmark(context,fixture.get(0)),"reject writes after corruption");
            require(java.util.Arrays.equals(broken,java.nio.file.Files.readAllBytes(bookmarks.toPath())),"corrupt file preserved");
            require(bookmarks.delete(),"remove synthetic corruption fixture");
            News.bookmarks=null;News.saved(context);
            News.prefs(context).edit().putLong("lastSuccess:Portugal", System.currentTimeMillis()).putString("region", "Portugal")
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
            WidgetRows.Rows rows = new WidgetRows.Rows(context);
            rows.onCreate();
            rows.onDataSetChanged();
            require(rows.getCount() == 50, "widget row limit");
            require(rows.hasStableIds(), "widget stable IDs");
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
            for(int i=0;i<6;i++){runOnMainSync(()->activity.list.smoothScrollBy(1500,350));Thread.sleep(450);}
            waitForIdleSync();runOnMainSync(activity::finish);
            result.putString("stream", "\nDUDU_SMOKE_PASS\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("stream", "\nDUDU_SMOKE_FAIL\n" + android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
