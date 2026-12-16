package com.minh.nativeshade;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;
import android.view.ViewGroup;

public final class MainActivity extends Activity {
    private SeekBar strength, sharp, sat, contrast, exposure, dof, focus, range;
    private Spinner scale;
    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL); p.setPadding(32,32,32,32);
        p.setBackgroundColor(Color.rgb(18,22,28));
        ScrollView scroll = new ScrollView(this); scroll.addView(p); setContentView(scroll);
        TextView heading = new TextView(this); heading.setText("NativeShade / Alpha 0.2"); heading.setTextSize(26); heading.setTextColor(Color.WHITE); p.addView(heading);
        label(p,"Chọn CHỈ MỘT ỨNG DỤNG trong hộp thoại chia sẻ (không chọn toàn màn hình). Nếu thấy hình lặp hoặc lệch, dừng ngay. Không sửa game.");
        strength = slider(p,"Độ phủ (overlay)",65,75);
        sharp = slider(p,"Sharpening",20,100);
        sat = slider(p,"Saturation",60,100);
        contrast = slider(p,"Contrast",55,100);
        exposure = slider(p,"Exposure",50,100);
        label(p,"DOF giả lập 2D: vùng nét ở giữa, làm mờ vùng xa tâm. Không dùng depth buffer.");
        dof = slider(p,"DOF blur",0,100);
        focus = slider(p,"Bán kính vùng nét",35,100);
        range = slider(p,"Độ chuyển mờ",45,100);
        label(p,"Độ phân giải capture");
        scale=new Spinner(this);
        scale.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"50% (nhẹ)","75% (cân bằng)","100% (nặng)"}));
        scale.setSelection(1); p.addView(scale);
        Button permission = button(p,"Cấp quyền hiển thị trên ứng dụng khác");
        permission.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))));
        Button start=button(p,"Chọn game và bắt đầu");
        start.setOnClickListener(v -> {
            if(!Settings.canDrawOverlays(this)){Toast.makeText(this,"Cần cấp quyền overlay trước.",Toast.LENGTH_LONG).show();return;}
            if(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},42);return;
            }
            if(ShadeService.running){Toast.makeText(this,"Dừng phiên trước rồi thử lại.",Toast.LENGTH_SHORT).show();return;}
            startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),12);
        });
        button(p,"Dừng xử lý").setOnClickListener(v -> stopService(new Intent(this,ShadeService.class)));
        label(p,"Dừng/tắt hiệu ứng bằng thông báo NativeShade. Không hỗ trợ hình ảnh được bảo vệ, depth buffer, FX hoặc preset PC ở bản này.");
    }
    private void label(LinearLayout p,String text){TextView t=new TextView(this);t.setText(text);t.setTextColor(0xffdbe2ea);t.setTextSize(15);t.setPadding(0,12,0,8);p.addView(t);}
    private SeekBar slider(LinearLayout p,String name,int value,int max){
        TextView t=new TextView(this);t.setTextColor(Color.WHITE);t.setText(name+": "+value);p.addView(t);
        SeekBar s=new SeekBar(this);s.setMax(max);s.setProgress(value);p.addView(s);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int x,boolean user){t.setText(name+": "+x);}
            public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}
        });return s;
    }
    private Button button(LinearLayout p,String name){Button b=new Button(this);b.setText(name);p.addView(b,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));return b;}
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req!=12 || result!=RESULT_OK || data==null)return;
        Intent i=new Intent(this,ShadeService.class).putExtra("consent",data)
            .putExtra("alpha",strength.getProgress()/100f).putExtra("sharp",sharp.getProgress()/100f)
            .putExtra("sat",sat.getProgress()/50f).putExtra("contrast",0.5f+contrast.getProgress()/100f)
            .putExtra("dof",dof.getProgress()/100f).putExtra("focus",focus.getProgress()/100f).putExtra("range",range.getProgress()/100f).putExtra("exposure",(exposure.getProgress()-50)/50f).putExtra("scale",new float[]{.5f,.75f,1f}[scale.getSelectedItemPosition()]);
        startForegroundService(i);finish();
    }
}
