package com.sidney.browser;
import android.graphics.drawable.GradientDrawable;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.view.*;
import android.view.inputmethod.*;
import android.webkit.*;
import android.widget.*;
import android.text.*;
import java.util.*;

public class MainActivity extends Activity {
    private final int BG = Color.rgb(10,11,14), PANEL = Color.rgb(21,23,28), RED = Color.rgb(235,55,67), MUTED = Color.rgb(145,150,162), WHITE = Color.WHITE;
    private LinearLayout root, top, tabStrip, bottom, pageHolder;
    private EditText address;
    private TextView title, tabCount;
    private final ArrayList<BrowserTab> tabs = new ArrayList<>();
    private final ArrayList<String> history = new ArrayList<>();
    private final ArrayList<String> bookmarks = new ArrayList<>();
    private int current = 0;
    private boolean incognito = false;

    class BrowserTab {
        WebView web;
        String label = "Новая вкладка";
        boolean privateTab;
        BrowserTab(boolean priv) { privateTab = priv; }
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        buildShell();
        addTab(false);
    }

    int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }
    TextView text(String s, int size, int color) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER); return t;
    }
    GradientDrawable bg(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    LinearLayout line(boolean vertical) {
        LinearLayout l = new LinearLayout(this); l.setOrientation(vertical ? 1 : 0); return l;
    }
    void buildShell() {
        root = line(true); root.setBackgroundColor(BG); setContentView(root);
        top = line(true); top.setPadding(dp(14),dp(10),dp(14),dp(8)); root.addView(top);
        LinearLayout brand = line(false); brand.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = text("S", 22, WHITE); logo.setTypeface(null,Typeface.BOLD); logo.setBackground(bg(RED,13));
        brand.addView(logo, new LinearLayout.LayoutParams(dp(38),dp(38)));
        TextView name = text("  SIDNEY",18,WHITE); name.setTypeface(null,Typeface.BOLD); name.setGravity(Gravity.CENTER_VERTICAL);
        brand.addView(name); View spacer = new View(this); brand.addView(spacer,new LinearLayout.LayoutParams(0,1,1));
        TextView privacy = text("◉",22,MUTED); privacy.setOnClickListener(v -> togglePrivate()); brand.addView(privacy,new LinearLayout.LayoutParams(dp(42),dp(40)));
        tabCount = text("1",15,WHITE); tabCount.setBackground(bg(PANEL,14)); brand.addView(tabCount,new LinearLayout.LayoutParams(dp(40),dp(36)));
        tabCount.setOnClickListener(v -> showTabs()); top.addView(brand);
        LinearLayout addrRow = line(false); addrRow.setGravity(Gravity.CENTER_VERTICAL); addrRow.setPadding(dp(12),0,dp(5),0);
        addrRow.setBackground(bg(PANEL,16));
        TextView lock = text("⌕",21,MUTED); addrRow.addView(lock,new LinearLayout.LayoutParams(dp(28),dp(44)));
        address = new EditText(this); address.setSingleLine(true); address.setTextColor(WHITE); address.setHintTextColor(MUTED);
        address.setHint("Поиск или адрес сайта"); address.setTextSize(15); address.setBackgroundColor(Color.TRANSPARENT);
        address.setSelectAllOnFocus(true); addrRow.addView(address,new LinearLayout.LayoutParams(0,dp(46),1));
        TextView go = text("↵",22,RED); addrRow.addView(go,new LinearLayout.LayoutParams(dp(38),dp(44)));
        go.setOnClickListener(v -> navigateFromBar());
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setOnEditorActionListener((v,a,e)->{navigateFromBar();return true;});
        top.addView(addrRow,new LinearLayout.LayoutParams(-1,dp(48)));
        tabStrip = line(false); tabStrip.setPadding(0,dp(8),0,dp(2)); top.addView(tabStrip);
        pageHolder = line(true); root.addView(pageHolder,new LinearLayout.LayoutParams(-1,0,1));
        bottom = line(false); bottom.setGravity(Gravity.CENTER); bottom.setPadding(dp(8),dp(7),dp(8),dp(9)); bottom.setBackgroundColor(PANEL);
        root.addView(bottom,new LinearLayout.LayoutParams(-1,dp(58)));
        addBottom("‹", "Назад", () -> goBack()); addBottom("›","Вперёд",()->goForward());
        addBottom("⌂","Домой",()->home()); addBottom("+","Новая",()->addTab(false));
        addBottom("⋮","Меню",()->showMenu());
    }
    void addBottom(String symbol,String label,Runnable action) {
        LinearLayout item=line(true); item.setGravity(Gravity.CENTER);
        TextView icon=text(symbol,22,WHITE); TextView caption=text(label,10,MUTED);
        item.addView(icon); item.addView(caption);
        bottom.addView(item,new LinearLayout.LayoutParams(0,-1,1)); item.setOnClickListener(v->action.run());
    }
    void configure(WebView w) {
        WebSettings s=w.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true); s.setUseWideViewPort(true); s.setBuiltInZoomControls(true); s.setDisplayZoomControls(false);
        s.setSupportMultipleWindows(false); s.setJavaScriptCanOpenWindowsAutomatically(false);
        w.setBackgroundColor(BG);
        w.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                String u=req.getUrl().toString();
                if (u.startsWith("http://") || u.startsWith("https://")) return false;
                return true;
            }
            @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap favicon) {
                if (tabs.size()>0 && tabs.get(current).web==view) address.setText(url);
            }
            @Override public void onPageFinished(WebView view,String url) {
                if (tabs.size()>0 && tabs.get(current).web==view) {
                    address.setText(url); tabs.get(current).label=view.getTitle()==null?"Сайт":view.getTitle();
                    refreshTabs();
                    if (!incognito && url.startsWith("http")) { history.remove(url); history.add(0,url); if(history.size()>100)history.remove(history.size()-1); }
                }
            }
        });
        w.setDownloadListener((url,ua,cd,mime,len)->{
            try {
                DownloadManager.Request r=new DownloadManager.Request(Uri.parse(url));
                r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                String file=URLUtil.guessFileName(url,cd,mime); r.setTitle(file);
                r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,file);
                ((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(r);
                Toast.makeText(this,"Загрузка началась",Toast.LENGTH_SHORT).show();
            } catch(Exception e){Toast.makeText(this,"Не удалось начать загрузку",Toast.LENGTH_SHORT).show();}
        });
    }
    void addTab(boolean priv) {
        BrowserTab t=new BrowserTab(priv); t.web=new WebView(this); configure(t.web); tabs.add(t);
        current=tabs.size()-1; showCurrent(); home(); refreshTabs();
    }
    void showCurrent() {
        pageHolder.removeAllViews();
        if(tabs.size()==0)return;
        pageHolder.addView(tabs.get(current).web,new LinearLayout.LayoutParams(-1,-1));
        String u=tabs.get(current).web.getUrl(); address.setText(u==null?"":u);
        tabCount.setText(""+tabs.size());
    }
    void refreshTabs() {
        tabStrip.removeAllViews();
        for(int i=0;i<tabs.size();i++){
            final int idx=i; TextView chip=text((i==current?"● ":"")+tabs.get(i).label,12,i==current?WHITE:MUTED);
            chip.setSingleLine(true); chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
            chip.setPadding(dp(12),dp(7),dp(12),dp(7)); chip.setBackground(bg(i==current?Color.rgb(48,34,39):PANEL,12));
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(126),dp(34)); p.setMargins(0,0,dp(7),0);
            tabStrip.addView(chip,p); chip.setOnClickListener(v->{current=idx;showCurrent();refreshTabs();});
            chip.setOnLongClickListener(v->{new AlertDialog.Builder(this).setItems(new String[]{"Закрыть вкладку"},(d,w)->closeTab(idx)).show();return true;});
        }
    }
    void closeTab(int i) {
        if(i<0||i>=tabs.size())return;
        BrowserTab t=tabs.remove(i); t.web.stopLoading(); t.web.destroy();
        if(tabs.size()==0){addTab(false);return;}
        current=Math.max(0,Math.min(current,tabs.size()-1)); showCurrent();refreshTabs();
    }
    void navigateFromBar() {
        String q=address.getText().toString().trim(); if(q.isEmpty())return;
        String url;
        if(q.matches("(?i)^[a-z][a-z0-9+.-]*://.*")) url=q;
        else if(q.contains(".")&&!q.contains(" ")) url="https://"+q;
        else url="https://www.google.com/search?q="+Uri.encode(q);
        tabs.get(current).web.loadUrl(url);
        ((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(address.getWindowToken(),0);
        tabs.get(current).web.requestFocus();
    }
    void home() {
        String html="<html><meta name='viewport' content='width=device-width,initial-scale=1'><body style='margin:0;background:#0a0b0e;color:white;font-family:Arial;padding:28px 20px'><div style='color:#eb3743;font-size:13px;font-weight:bold;letter-spacing:4px'>SIDNEY BROWSER</div><h1 style='font-size:34px;margin:26px 0 8px'>Добро пожаловать.</h1><p style='color:#9298a5'>Всё нужное — под рукой.</p><div style='display:grid;grid-template-columns:1fr 1fr;gap:12px;margin-top:30px'>"+tile("Google","https://google.com")+tile("YouTube","https://youtube.com")+tile("Wikipedia","https://wikipedia.org")+tile("GitHub","https://github.com")+"</div><p style='margin-top:35px;color:#777;font-size:12px'>Быстрый доступ · Закладки · Вкладки</p></body></html>";
        tabs.get(current).web.loadDataWithBaseURL("https://sidney.local/",html,"text/html","UTF-8",null);
        address.setText("");
    }
    String tile(String n,String u){return "<a href='"+u+"' style='padding:22px 12px;border-radius:16px;background:#17191e;color:white;text-decoration:none;font-weight:bold;border:1px solid #292c34'>"+n+"</a>";}
    void goBack(){WebView w=tabs.get(current).web;if(w.canGoBack())w.goBack();else Toast.makeText(this,"Нет предыдущей страницы",0).show();}
    void goForward(){WebView w=tabs.get(current).web;if(w.canGoForward())w.goForward();}
    void togglePrivate(){incognito=!incognito;Toast.makeText(this,incognito?"Приватный режим включён для новых вкладок":"Приватный режим выключен",0).show();}
    void showTabs(){
        String[] names=new String[tabs.size()+1];for(int i=0;i<tabs.size();i++)names[i]=(i==current?"✓ ":"")+tabs.get(i).label;names[tabs.size()]="+ Новая вкладка";
        new AlertDialog.Builder(this).setTitle("Вкладки").setItems(names,(d,n)->{if(n==tabs.size())addTab(incognito);else{current=n;showCurrent();refreshTabs();}}).setNegativeButton("Закрыть текущую",(d,n)->closeTab(current)).show();
    }
    void showMenu(){
        String[] opts={"Добавить в закладки","Закладки","История","Новая приватная вкладка","Обновить страницу","Настройки / О приложении"};
        new AlertDialog.Builder(this).setTitle("SIDNEY BROWSER").setItems(opts,(d,n)->{
            switch(n){
                case 0: String u=tabs.get(current).web.getUrl();if(u!=null){if(!bookmarks.contains(u))bookmarks.add(u);Toast.makeText(this,"Добавлено в закладки",0).show();}break;
                case 1: showList("Закладки",bookmarks);break;
                case 2: showList("История",history);break;
                case 3: addTab(true);break;
                case 4: tabs.get(current).web.reload();break;
                case 5: new AlertDialog.Builder(this).setTitle("SIDNEY BROWSER").setMessage("Версия 1.0\\nБраузер на Android WebView.\\n\\nРазработчик: SIDNEY").setPositiveButton("ОК",null).show();break;
            }
        }).show();
    }
    void showList(String title,ArrayList<String> list){
        if(list.isEmpty()){Toast.makeText(this,"Пока пусто",0).show();return;}
        String[] a=list.toArray(new String[0]);new AlertDialog.Builder(this).setTitle(title).setItems(a,(d,n)->{addTab(false);tabs.get(current).web.loadUrl(a[n]);}).setNegativeButton("Закрыть",null).show();
    }
    @Override public void onBackPressed(){if(tabs.size()>0&&tabs.get(current).web.canGoBack())goBack();else if(tabs.size()>1)closeTab(current);else super.onBackPressed();}
}
