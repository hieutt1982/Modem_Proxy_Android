package com.vnpt.compatproxy;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.Color;
import android.view.*;
import android.webkit.*;
import android.widget.*;

public class MainActivity extends Activity {
    private WebView web;
    @Override public void onCreate(Bundle b){super.onCreate(b);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Color.WHITE);
        LinearLayout bar=new LinearLayout(this); bar.setPadding(8,8,8,8); bar.setOrientation(LinearLayout.HORIZONTAL);
        Button start=new Button(this); start.setText("▶ KHỞI ĐỘNG PROXY"); start.setOnClickListener(v->startProxy());
        Button stop=new Button(this); stop.setText("■ DỪNG"); stop.setOnClickListener(v->stopProxy());
        Button open=new Button(this); open.setText("MỞ TRANG MODEM"); open.setOnClickListener(v->{if(web!=null)web.loadUrl("http://127.0.0.1:3000/_modem/");});
        bar.addView(start,new LinearLayout.LayoutParams(0,-2,1)); bar.addView(stop,new LinearLayout.LayoutParams(0,-2,1)); bar.addView(open,new LinearLayout.LayoutParams(0,-2,1)); root.addView(bar);
        web=new WebView(this); web.getSettings().setJavaScriptEnabled(true); web.getSettings().setDomStorageEnabled(true); web.setWebViewClient(new WebViewClient());
        root.addView(web,new LinearLayout.LayoutParams(-1,0,1)); setContentView(root);
        startProxy(); web.postDelayed(()->web.loadUrl("http://127.0.0.1:3000/"),700);
    }
    private void startProxy(){Intent i=new Intent(this,ProxyService.class); if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i); Toast.makeText(this,"Đã yêu cầu khởi động proxy",Toast.LENGTH_SHORT).show();}
    private void stopProxy(){stopService(new Intent(this,ProxyService.class));Toast.makeText(this,"Đã dừng proxy",Toast.LENGTH_SHORT).show();}
    @Override public void onBackPressed(){if(web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}
}
