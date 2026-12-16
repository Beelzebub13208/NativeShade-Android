package com.minh.nativeshade;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.*;
import android.media.projection.*;
import android.opengl.GLSurfaceView;
import android.os.*;
import android.view.*;
import android.widget.Toast;

public final class ShadeService extends Service {
    public static volatile boolean running;
    private boolean stopping, enabled=true, visible=true;
    private MediaProjection projection;
    private VirtualDisplay display;
    private WindowManager wm;
    private GLSurfaceView view;
    private ShadeRenderer renderer;
    private Surface input;
    private WindowManager.LayoutParams params;
    private float alpha, scale;
    private int w,h, density;
    private final Handler main=new Handler(Looper.getMainLooper());
    @Override public IBinder onBind(Intent i){return null;}
    @Override public int onStartCommand(Intent i,int flags,int id){
        if(i==null){stopSelf();return START_NOT_STICKY;}
        if("STOP".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
        if("TOGGLE".equals(i.getAction())){enabled=!enabled;applyVisibility();return START_NOT_STICKY;}
        if(running)return START_NOT_STICKY;
        try {
            running=true;
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("shade","NativeShade",NotificationManager.IMPORTANCE_LOW));
            startForeground(8,new Notification.Builder(this,"shade").setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("NativeShade đang xử lý").setContentText("Nếu game bị lệch hình, chọn Dừng.").setOngoing(true)
                .addAction(new Notification.Action.Builder(null,"Bật/tắt",action("TOGGLE",2)).build())
                .addAction(new Notification.Action.Builder(null,"Dừng",action("STOP",3)).build()).build(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            Intent data=i.getParcelableExtra("consent",Intent.class);
            if(data==null)throw new IllegalArgumentException("Thiếu quyền capture");
            alpha=Math.max(0,Math.min(.75f,i.getFloatExtra("alpha",.65f)));
            scale=i.getFloatExtra("scale",.75f);
            wm=getSystemService(WindowManager.class);
            Rect bounds=wm.getMaximumWindowMetrics().getBounds(); density=getResources().getDisplayMetrics().densityDpi;
            w=bounds.width();h=bounds.height();
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,data);
            projection.registerCallback(new MediaProjection.Callback(){
                @Override public void onStop(){stopSelf();}
                @Override public void onCapturedContentResize(int width,int height){
                    if(width<=0||height<=0)return;w=width;h=height;resizeCapture();
                }
                @Override public void onCapturedContentVisibilityChanged(boolean now){visible=now;applyVisibility();}
            },main);
            view=new GLSurfaceView(this);view.setEGLContextClientVersion(3);view.setEGLConfigChooser(8,8,8,8,0,0);view.getHolder().setFormat(PixelFormat.TRANSLUCENT);view.setPreserveEGLContextOnPause(true);
            renderer=new ShadeRenderer(view,this::ready,this::fail,i.getFloatExtra("sharp",.2f),i.getFloatExtra("sat",1.2f),
                i.getFloatExtra("contrast",1.05f),i.getFloatExtra("exposure",0),i.getFloatExtra("dof",0),i.getFloatExtra("focus",.35f),i.getFloatExtra("range",.45f));
            view.setRenderer(renderer);view.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);
            params=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
            params.alpha=0f;params.gravity=Gravity.TOP|Gravity.LEFT;
            if(Build.VERSION.SDK_INT>=30)params.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            wm.addView(view,params);
        }catch(Exception e){fail(e.toString());}
        return START_NOT_STICKY;
    }
    private PendingIntent action(String a,int id){return PendingIntent.getService(this,id,new Intent(this,ShadeService.class).setAction(a),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);}
    private void ready(Surface s){
        main.post(()->{
            if(stopping){s.release();return;}
            if(display!=null){s.release();fail("GL context recreated: restart capture");return;}
            input=s;int cw=Math.max(2,Math.round(w*scale)),ch=Math.max(2,Math.round(h*scale));
            try{
                renderer.resize(cw,ch);
                display=projection.createVirtualDisplay("NativeShade",cw,ch,density,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,input,null,main);
                applyVisibility();
            }catch(Exception e){fail(e.toString());}
        });
    }
    private void resizeCapture(){
        if(renderer==null)return;
        int cw=Math.max(2,Math.round(w*scale)),ch=Math.max(2,Math.round(h*scale));
        renderer.resize(cw,ch);
        if(display!=null)try{display.resize(cw,ch,density);}catch(Exception e){fail(e.toString());}
    }
    private void applyVisibility(){
        if(view==null||params==null||stopping)return;
        params.alpha=enabled&&visible&&display!=null?alpha:0;
        try{wm.updateViewLayout(view,params);}catch(Exception ignored){}
        renderer.active=enabled&&visible;
    }
    private void fail(String message){main.post(()->{if(!stopping){Toast.makeText(this,"NativeShade: "+message,Toast.LENGTH_LONG).show();stopSelf();}});}
    @Override public void onDestroy(){
        stopping=true;running=false;
        if(display!=null)display.release();
        if(projection!=null)projection.stop();
        if(input!=null)input.release();
        if(view!=null){
            view.queueEvent(()->renderer.release());
            try{wm.removeViewImmediate(view);}catch(Exception ignored){}
        }
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
