package com.vnpt.compatproxy;

import android.content.Context;
import android.util.Log;
import org.json.JSONObject;
import fi.iki.elonen.NanoHTTPD;
import okhttp3.*;
import okhttp3.internal.tls.OkHostnameVerifier;
import okio.BufferedSink;
import okio.Okio;
import javax.net.ssl.*;
import java.io.*;
import java.net.*;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class ProxyServer extends NanoHTTPD {
    private static final String TAG = "CompatProxy";
    private final Context context;
    private volatile ProxyConfig config;
    private volatile OkHttpClient client;
    private static final Set<String> HOP = new HashSet<>(Arrays.asList("connection","keep-alive","proxy-authenticate","proxy-authorization","te","trailer","transfer-encoding","upgrade","host"));

    public ProxyServer(Context c) throws IOException { super("127.0.0.1", 3000); context=c.getApplicationContext(); config=ProxyConfig.load(context); rebuildClient(); }
    public synchronized void update(ProxyConfig c) { config=c; rebuildClient(); }

    private void rebuildClient() {
        ProxyConfig c=config;
        OkHttpClient.Builder b=new OkHttpClient.Builder().connectTimeout(c.timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(c.timeoutMs, TimeUnit.MILLISECONDS).writeTimeout(c.timeoutMs, TimeUnit.MILLISECONDS)
            .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false);
        b.dns(host -> {
            InetAddress[] all=InetAddress.getAllByName(host);
            if (c.ipVersion.equals("auto")) return Arrays.asList(all);
            List<InetAddress> out=new ArrayList<>();
            for(InetAddress a:all) if(c.ipVersion.equals("ipv4") ? a instanceof Inet4Address : a instanceof Inet6Address) out.add(a);
            if(out.isEmpty()) throw new UnknownHostException("Không tìm thấy địa chỉ "+c.ipVersion+" cho "+host);
            return out;
        });
        if(c.targetProtocol.equals("https")) {
            try {
                X509TrustManager tm = c.rejectUnauthorized ? systemTrustManager() : trustAllManager();
                SSLContext sc=SSLContext.getInstance("TLS"); sc.init(null,new TrustManager[]{tm},new SecureRandom());
                SSLSocketFactory sf=sc.getSocketFactory();
                b.sslSocketFactory(new CompatSocketFactory(sf,c),tm);
                if(!c.rejectUnauthorized) b.hostnameVerifier((hostname,session)->true);
                b.connectionSpecs(Collections.singletonList(new ConnectionSpec.Builder(true).allEnabledTlsVersions().allEnabledCipherSuites().build()));
            } catch(Exception e){ Log.e(TAG,"TLS init",e); }
        }
        client=b.build();
    }

    private X509TrustManager systemTrustManager() throws Exception {
        TrustManagerFactory f=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()); f.init((java.security.KeyStore)null);
        for(TrustManager t:f.getTrustManagers()) if(t instanceof X509TrustManager) return (X509TrustManager)t;
        throw new IllegalStateException("Không tìm thấy X509TrustManager");
    }
    private X509TrustManager trustAllManager(){ return new X509TrustManager(){ public void checkClientTrusted(X509Certificate[] c,String a){} public void checkServerTrusted(X509Certificate[] c,String a){} public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}}; }

    private static class CompatSocketFactory extends SSLSocketFactory {
        private final SSLSocketFactory base; private final ProxyConfig cfg;
        CompatSocketFactory(SSLSocketFactory b,ProxyConfig c){base=b;cfg=c;}
        private Socket tune(Socket s){ if(s instanceof SSLSocket){ SSLSocket x=(SSLSocket)s; Set<String> supported=new HashSet<>(Arrays.asList(x.getSupportedProtocols())); List<String> p=new ArrayList<>();
            if(cfg.tlsMode.equals("auto")){String[] v={"TLSv1","TLSv1.1","TLSv1.2","TLSv1.3"}; boolean active=false; for(String z:v){if(z.equals(cfg.tlsMinVersion))active=true;if(active&&supported.contains(z))p.add(z);if(z.equals(cfg.tlsMaxVersion))break;}}
            else if(supported.contains(cfg.tlsMode))p.add(cfg.tlsMode);
            if(!p.isEmpty()) x.setEnabledProtocols(p.toArray(new String[0]));
            String[] enabled=x.getEnabledCipherSuites(); List<String> chosen=new ArrayList<>();
            for(String suite:enabled){ boolean tls13=suite.startsWith("TLS_AES_")||suite.startsWith("TLS_CHACHA20_");
                if(cfg.cipherProfile.equals("modern")){if(!suite.contains("_NULL_")&&!suite.contains("_ANON_")&&!suite.contains("_EXPORT_")&&!suite.contains("_RC4_")&&!suite.contains("_DES_")&&!suite.contains("_3DES_"))chosen.add(suite);}
                else if(cfg.cipherProfile.equals("custom")){String raw=cfg.customCiphers==null?"":cfg.customCiphers.toUpperCase(Locale.ROOT); if(raw.contains(suite.toUpperCase(Locale.ROOT))||raw.equals("ALL")||raw.contains("ALL:"))chosen.add(suite);}
                else chosen.add(suite);
            }
            if(!chosen.isEmpty())x.setEnabledCipherSuites(chosen.toArray(new String[0]));
        } return s; }
        public String[] getDefaultCipherSuites(){return base.getDefaultCipherSuites();} public String[] getSupportedCipherSuites(){return base.getSupportedCipherSuites();}
        public Socket createSocket(Socket s,String h,int p,boolean a)throws IOException{return tune(base.createSocket(s,h,p,a));}
        public Socket createSocket(String h,int p)throws IOException{return tune(base.createSocket(h,p));}
        public Socket createSocket(String h,int p,InetAddress l,int lp)throws IOException{return tune(base.createSocket(h,p,l,lp));}
        public Socket createSocket(InetAddress h,int p)throws IOException{return tune(base.createSocket(h,p));}
        public Socket createSocket(InetAddress h,int p,InetAddress l,int lp)throws IOException{return tune(base.createSocket(h,p,l,lp));}
    }

    @Override public Response serve(IHTTPSession s) {
        String path=s.getUri()==null?"/":s.getUri();
        try {
            if(path.equals("/") && s.getMethod()==Method.GET) return newFixedLengthResponse(Response.Status.OK,"text/html; charset=utf-8",readAsset("settings.html"));
            if(path.equals("/_proxy/config") && s.getMethod()==Method.GET) return json(Response.Status.OK,config.toJson().toString());
            if(path.equals("/_proxy/config") && s.getMethod()==Method.POST){ Map<String,String> files=new HashMap<>(); s.parseBody(files); String body=files.get("postData"); if(body==null)body="{}"; ProxyConfig next=ProxyConfig.fromJson(new JSONObject(body)); next.save(context); update(next); return json(Response.Status.OK,new JSONObject().put("ok",true).put("message","Đã lưu cấu hình trên Android.").toString()); }
            if(path.equals("/_proxy/status")) return json(Response.Status.OK,new JSONObject().put("running",true).put("target",config.targetProtocol+"://"+config.targetHost+":"+config.targetPort).put("ipVersion",config.ipVersion).put("tlsMode",config.targetProtocol.equals("https")?config.tlsMode:"HTTP - không dùng TLS").put("runtime","Android / OkHttp").toString());
            return forward(s);
        } catch(Exception e){ Log.e(TAG,"Request failed",e); return newFixedLengthResponse(Response.Status.INTERNAL_ERROR,"text/plain; charset=utf-8","Lỗi proxy: "+e.getMessage()); }
    }
    private String readAsset(String name)throws IOException{ InputStream in=context.getAssets().open(name); ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] b=new byte[4096]; int n; while((n=in.read(b))>0)out.write(b,0,n); return out.toString("UTF-8"); }
    private Response json(Response.Status st,String body){ return newFixedLengthResponse(st,"application/json; charset=utf-8",body); }

    private Response forward(IHTTPSession s)throws Exception{
        ProxyConfig c=config;
        String host=c.targetHost; if(host.contains(":" ) && !host.startsWith("[")) host="["+host+"]";
        String raw=s.getUri()==null?"/":s.getUri();
        if(raw.equals("/device")||raw.equals("/_modem")||raw.equals("/_modem/"))raw="/";
        else if(raw.startsWith("/device/"))raw=raw.substring(7);
        else if(raw.startsWith("/_modem/"))raw=raw.substring(7);
        String query=s.getQueryParameterString(); if(query!=null&&!query.isEmpty())raw+="?"+query;
        HttpUrl url=HttpUrl.parse(c.targetProtocol+"://"+host+":"+c.targetPort+raw);
        if(url==null) return newFixedLengthResponse(Response.Status.BAD_REQUEST,"text/plain","URL modem không hợp lệ");
        RequestBody body=null;
        String method=s.getMethod().name();
        if(!method.equals("GET")&&!method.equals("HEAD")){
            final InputStream input=s.getInputStream(); final long len=parseLength(s.getHeaders().get("content-length")); final String type=s.getHeaders().get("content-type");
            body=new RequestBody(){ @Override public MediaType contentType(){return type==null?null:MediaType.parse(type);} @Override public long contentLength(){return len;}
                @Override public void writeTo(BufferedSink sink)throws IOException{ sink.writeAll(Okio.source(input)); }};
        }
        Request.Builder rb=new Request.Builder().url(url).method(method,body);
        for(Map.Entry<String,String> h:s.getHeaders().entrySet()){
            String k=h.getKey(),v=h.getValue(); if(k==null||v==null||HOP.contains(k.toLowerCase(Locale.ROOT)))continue;
            if(k.equalsIgnoreCase("origin"))v=c.targetProtocol+"://"+host+":"+c.targetPort;
            if(k.equalsIgnoreCase("referer") && v.startsWith("http://127.0.0.1:3000"))v=v.replace("http://127.0.0.1:3000",c.targetProtocol+"://"+host+":"+c.targetPort);
            if(k.equalsIgnoreCase("accept-encoding"))v="identity";
            rb.header(k,v);
        }
        String hostHeader=url.host().contains(":")?"["+url.host()+"]":url.host();
        rb.header("Host",hostHeader+":"+url.port()).header("Accept-Encoding","identity");
        okhttp3.Response upstream=client.newCall(rb.build()).execute();
        Response.Status status=Response.Status.lookup(upstream.code()); if(status==null)status=Response.Status.OK;
        InputStream stream=upstream.body()!=null?upstream.body().byteStream():new ByteArrayInputStream(new byte[0]);
        Response out=newChunkedResponse(status,upstream.header("Content-Type","application/octet-stream"),stream);
        for(String name:upstream.headers().names()){
            if(HOP.contains(name.toLowerCase(Locale.ROOT))||name.equalsIgnoreCase("content-length")||name.equalsIgnoreCase("strict-transport-security"))continue;
            if(name.equalsIgnoreCase("location")){String loc=upstream.header(name); if(loc!=null){HttpUrl lu=url.resolve(loc); if(lu!=null&&lu.host().equals(url.host())&&lu.port()==url.port())loc=lu.encodedPath()+(lu.encodedQuery()!=null?"?"+lu.encodedQuery():"")+(lu.encodedFragment()!=null?"#"+lu.encodedFragment():""); out.addHeader(name,loc);} }
            else for(String v:upstream.headers(name)) out.addHeader(name,v.replaceAll("(?i);\\s*Domain=[^;]*","").replaceAll("(?i);\\s*Secure\\b",""));
        }
        out.addHeader("Cache-Control","no-store"); return out;
    }
    private long parseLength(String x){try{return x==null?-1:Long.parseLong(x);}catch(Exception e){return -1;}}
}
