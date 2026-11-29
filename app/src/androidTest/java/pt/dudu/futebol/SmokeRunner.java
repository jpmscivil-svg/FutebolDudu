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
                        "https://example.org/" + i, "Teste", "Notícia de teste", "", "Futebol",
                        System.currentTimeMillis() - i * 60000L));
            }
            News.save(context, fixture);
            News.prefs(context).edit().putLong("lastSuccess:Portugal", System.currentTimeMillis()).putString("region", "Portugal")
                    .putString("filter", "Todos").putBoolean("images", false).commit();
            Intent intent = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            MainActivity activity = (MainActivity) startActivitySync(intent);
            waitForIdleSync();
            runOnMainSync(() -> {
                require(activity.list.getAdapter().getCount() == 80, "cache list count");
                activity.list.setSelection(25);
                activity.query = "fixture 42";
                activity.renderList();
                require(activity.list.getAdapter().getCount() == 1, "search result");
                activity.query = "";
                activity.renderList();
                require(activity.list.getAdapter().getCount() == 80, "clear search");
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
                activity.finish();
            });
            rows.onDestroy();
            result.putString("stream", "\nDUDU_SMOKE_PASS\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("stream", "\nDUDU_SMOKE_FAIL\n" + android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
