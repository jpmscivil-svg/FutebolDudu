package pt.dudu.futebol;

import android.app.*;import android.appwidget.AppWidgetManager;import android.content.*;import android.graphics.*;import android.graphics.drawable.GradientDrawable;import android.os.*;import android.view.*;import android.widget.*;import android.text.*;import java.util.*;

public class MainActivity extends Activity {
 static final int BG=0xff101820,PANEL=0xff1a2730,WHITE=0xfff2f4f6,MUTED=0xffa4b4c2,LIME=0xffb8f36b;
 static final String[] FILTERS={"Todos","FC Porto","Benfica","Sporting","Braga","Mercado","Seleção"};
 LinearLayout root, chips; TextView status, count; ListView list; EditText search; String query=""; boolean saved=false; boolean registered=false; List<News.Item> items=new ArrayList<>(); NewsAdapter adapter; final Handler ui=new Handler(Looper.getMainLooper()); final Runnable searchUpdate=()->renderList();
 final Runnable updates=()->{if(registered)render();};
 int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
 TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);return t;}
 GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 TextView button(String s,Runnable run){TextView t=text(s,14,LIME,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(12),dp(12),dp(12),dp(12));t.setBackground(bg(PANEL,12));t.setOnClickListener(v->run.run());return t;}
 static boolean bookmarked(Context c,String url){for(News.Item a:News.saved(c))if(a.url.equals(url))return true;return false;}
 static void toggleSaved(Context c,String url){News.Item a=News.find(c,url);if(a!=null)News.toggleBookmark(c,a);}
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);root.setPadding(dp(16),dp(10),dp(16),dp(8));setContentView(root);
  if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,in)->{android.graphics.Insets bars=in.getInsets(WindowInsets.Type.systemBars());v.setPadding(dp(16)+bars.left,dp(10)+bars.top,dp(16)+bars.right,dp(8)+bars.bottom);return in;});
  LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);LinearLayout brand=new LinearLayout(this);brand.setOrientation(LinearLayout.VERTICAL);brand.addView(text("FUTEBOL DUDU",25,LIME,true));brand.addView(text("O FUTEBOL, SEM RUÍDO.",10,MUTED,true));header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));header.addView(button("↻",()->{RefreshJob.now(this);status.setText("Atualização pedida…");}));header.addView(button("⚙",this::settings));root.addView(header);
  status=text("",12,MUTED,false);status.setPadding(0,dp(12),0,dp(8));root.addView(status);
  HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);chips=new LinearLayout(this);hs.addView(chips);root.addView(hs);
  search=new EditText(this);search.setSingleLine(true);search.setTextColor(WHITE);search.setHintTextColor(MUTED);search.setHint("Pesquisar notícias…");search.setTextSize(15);search.setPadding(dp(12),dp(10),dp(12),dp(10));search.setBackground(bg(PANEL,12));LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.topMargin=dp(10);root.addView(search,sp);search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();ui.removeCallbacks(searchUpdate);ui.postDelayed(searchUpdate,150);}public void afterTextChanged(Editable e){}});
  count=text("",12,MUTED,true);count.setPadding(0,dp(12),0,dp(7));root.addView(count);
  list=new ListView(this);list.setDivider(null);list.setCacheColorHint(BG);list.setSelector(android.R.color.transparent);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));adapter=new NewsAdapter();list.setAdapter(adapter);list.setOnItemClickListener((parent,view,p,id)->{if(p<items.size())startActivity(new Intent(this,ArticleActivity.class).putExtra("url",items.get(p).url));});
  LinearLayout footer=new LinearLayout(this);footer.setGravity(Gravity.CENTER);footer.addView(button("Notícias",()->{saved=false;render();}),new LinearLayout.LayoutParams(0,-2,1));footer.addView(button("Guardados",()->{saved=true;render();}),new LinearLayout.LayoutParams(0,-2,1));footer.addView(button("Widget",this::pinWidget),new LinearLayout.LayoutParams(0,-2,1));root.addView(footer);render();
 }
 @Override protected void onStart(){super.onStart();registered=true;News.OBSERVERS.addIfAbsent(updates);if(!News.hasSnapshot())News.DISK.execute(()->{News.load(getApplicationContext());runOnUiThread(()->{if(registered)render();});});if(System.currentTimeMillis()-News.prefs(this).getLong("lastSuccess",0)>15*60000L)RefreshJob.now(this);render();}
 @Override protected void onStop(){registered=false;News.OBSERVERS.remove(updates);ui.removeCallbacks(searchUpdate);super.onStop();}
 void render(){if(status==null)return;String failures=News.prefs(this).getString("failures","");status.setText(News.status(this)+(failures.isEmpty()?"":"\nSem resposta: "+failures));chips.removeAllViews();for(String f:FILTERS){TextView chip=button(f,()->{saved=false;News.prefs(this).edit().putString("filter",f).apply();NewsWidget.updateAll(this);render();});if(f.equals(News.filter(this))&&!saved){chip.setBackground(bg(LIME,12));chip.setTextColor(BG);}LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.rightMargin=dp(6);chips.addView(chip,p);}renderList();}
 void renderList(){
  if(list==null||adapter==null)return;
  int first=list.getFirstVisiblePosition();View top=list.getChildAt(0);int offset=top==null?0:top.getTop();String anchor=first>=0&&first<items.size()?items.get(first).url:null;
  List<News.Item> next=saved?News.saved(this):News.visibleCached(this,News.filter(this));String q=News.norm(query);next.removeIf(a->!q.isEmpty()&&!a.searchText.contains(q));items=next;
  count.setText((saved?"GUARDADOS":"ÚLTIMAS NOTÍCIAS")+"  /  "+items.size());if(items.isEmpty())count.setText(saved?"Ainda não tem notícias guardadas.":!News.hasSnapshot()?"A carregar notícias…":"Sem notícias. Toque em ↻ para atualizar.");
  adapter.notifyDataSetChanged();if(anchor!=null){for(int i=0;i<items.size();i++)if(anchor.equals(items.get(i).url)){list.setSelectionFromTop(i,offset);break;}}
 }
 final class NewsAdapter extends BaseAdapter {
  public int getCount(){return items.size();} public Object getItem(int p){return items.get(p);}public long getItemId(int p){return items.get(p).url.hashCode();}
  public View getView(int p,View old,ViewGroup parent){Holder h;if(old==null){h=new Holder();old=h.outer;old.setTag(h);}else h=(Holder)old.getTag();News.Item a=items.get(p);h.meta.setText(a.source+"  •  "+News.when(a.date));h.title.setText(a.title);h.title.setTextSize(p==0?22:18);h.desc.setText(a.summary);h.desc.setVisibility(a.summary.isEmpty()?View.GONE:View.VISIBLE);h.photo.getLayoutParams().height=dp(p==0?190:130);News.bindPhoto(MainActivity.this,h.photo,a);return old;}
 }
 final class Holder {
  final LinearLayout outer=new LinearLayout(MainActivity.this);
  final ImageView photo=new ImageView(MainActivity.this);
  final TextView meta=text("",11,LIME,true),title=text("",18,WHITE,true),desc=text("",14,MUTED,false);
  Holder(){outer.setOrientation(LinearLayout.VERTICAL);outer.setPadding(0,0,0,dp(10));LinearLayout card=new LinearLayout(MainActivity.this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(13),dp(13),dp(13),dp(13));card.setBackground(bg(PANEL,16));outer.addView(card,new LinearLayout.LayoutParams(-1,-2));photo.setScaleType(ImageView.ScaleType.CENTER_CROP);photo.setBackground(bg(BG,10));photo.setClipToOutline(true);photo.setVisibility(View.GONE);card.addView(photo,new LinearLayout.LayoutParams(-1,dp(130)));meta.setPadding(0,dp(7),0,dp(6));card.addView(meta);card.addView(title);desc.setMaxLines(2);desc.setEllipsize(TextUtils.TruncateAt.END);desc.setPadding(0,dp(7),0,0);card.addView(desc);}
 }
 void pinWidget(){AppWidgetManager m=AppWidgetManager.getInstance(this);if(m.isRequestPinAppWidgetSupported()){if(!m.requestPinAppWidget(new ComponentName(this,NewsWidget.class),null,null))Toast.makeText(this,"Adicione o widget no ecrã principal.",Toast.LENGTH_LONG).show();}else new AlertDialog.Builder(this).setTitle("Widget de notícias").setMessage("No ecrã principal, mantenha o dedo numa área vazia, escolha Widgets > Futebol Dudu e redimensione até preencher a página.").setPositiveButton("OK",null).show();}
 void settings(){String[] names=new String[News.SOURCES.length+1];boolean[] checked=new boolean[names.length];names[0]="Mostrar fotografias";checked[0]=News.images(this);for(int i=1;i<names.length;i++){names[i]=News.SOURCES[i-1][0];checked[i]=News.sourceEnabled(this,names[i]);}new AlertDialog.Builder(this).setTitle("Personalizar notícias").setMultiChoiceItems(names,checked,(d,i,on)->checked[i]=on).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",(d,w)->{SharedPreferences.Editor e=News.prefs(this).edit().putBoolean("images",checked[0]);for(int i=1;i<names.length;i++)e.putBoolean("source:"+names[i],checked[i]);e.apply();render();NewsWidget.updateAll(this);RefreshJob.now(this);}).show();}
}
