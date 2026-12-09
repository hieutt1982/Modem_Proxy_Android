package com.vnpt.compatproxy;

import android.app.*;
import android.content.*;
import android.os.*;
import fi.iki.elonen.NanoHTTPD;

public class ProxyService extends Service {
    private ProxyServer server;
    private static final String CHANNEL="compat_proxy";
    @Override public void onCreate(){super.onCreate(); createChannel();}
    private void createChannel(){ if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"Compatibility Proxy",NotificationManager.IMPORTANCE_LOW); getSystemService(NotificationManager.class).createNotificationChannel(c);} }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        Notification n=b.setContentTitle("Compatibility Proxy đang chạy").setContentText("http://127.0.0.1:3000/").setSmallIcon(android.R.drawable.stat_sys_upload_done).setOngoing(true).build();
        startForeground(1001,n);
        try{ if(server==null){server=new ProxyServer(this);server.start(NanoHTTPD.SOCKET_READ_TIMEOUT,false);} }
        catch(Exception e){ stopSelf(); }
        return START_STICKY;
    }
    @Override public void onDestroy(){if(server!=null){server.stop();server=null;} super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
