package com.minh.nativeshade;

import android.graphics.SurfaceTexture;
import android.opengl.GLES11Ext;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.view.Surface;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;
import static android.opengl.GLES30.*;

final class ShadeRenderer implements GLSurfaceView.Renderer {
    interface Ready {void accept(Surface surface);}
    interface Failure {void accept(String message);}
    private final GLSurfaceView view;
    private final Ready ready;
    private final Failure failure;
    private final float sharp,sat,contrast,exposure,dof,focus,range;
    private final AtomicBoolean pending=new AtomicBoolean();
    private final float[] matrix=new float[16];
    private int program, texture, vao, ow,oh;
    private volatile int cw=1280,ch=720;
    private volatile SurfaceTexture capture;
    private boolean frame;
    volatile boolean active=true;
    ShadeRenderer(GLSurfaceView v,Ready r,Failure f,float ss,float s,float c,float e,float d,float fz,float rge){
        view=v;ready=r;failure=f;sharp=ss;sat=s;contrast=c;exposure=e;dof=d;focus=fz;range=rge;
    }
    private static final String VS="""
        #version 300 es
        out vec2 uv;
        void main(){
            vec2 p=vec2(float((gl_VertexID<<1)&2),float(gl_VertexID&2));
            uv=p;gl_Position=vec4(p*2.0-1.0,0,1);
        }
        """;
    private static final String FS="""
        #version 300 es
        #extension GL_OES_EGL_image_external_essl3 : require
        precision mediump float;
        in vec2 uv;
        out vec4 color;
        uniform samplerExternalOES image;
        uniform highp mat4 transform;
        uniform highp vec2 pixel;
        uniform float sharpness,saturation,contrast,exposure,dof,focus,fade;
        vec3 tap(highp vec2 p){
            return texture(image,(transform*vec4(clamp(p,vec2(0),vec2(1)),0,1)).xy).rgb;
        }
        void main(){
            vec3 c=tap(uv);
            if(sharpness>0.001){
                vec3 n=tap(uv+vec2(pixel.x,0))+tap(uv-vec2(pixel.x,0))+
                       tap(uv+vec2(0,pixel.y))+tap(uv-vec2(0,pixel.y));
                c=clamp(c+sharpness*(c-n*0.25),0.0,1.0);
            }
            // Spatial approximation: sharp central ellipse; no scene depth available.
            float edge=length((uv-0.5)*vec2(1.0,1.0))*1.41421356;
            float amount=smoothstep(focus,focus+max(fade,0.05),edge)*dof;
            if(amount>0.005){
                highp vec2 r=pixel*(1.0+18.0*amount);
                vec3 blur=tap(uv)*2.0;
                blur+=tap(uv+vec2(r.x,0.0))+tap(uv-vec2(r.x,0.0));
                blur+=tap(uv+vec2(0.0,r.y))+tap(uv-vec2(0.0,r.y));
                blur+=tap(uv+r*0.7071)+tap(uv-r*0.7071);
                blur+=tap(uv+vec2(r.x,-r.y)*0.7071)+tap(uv+vec2(-r.x,r.y)*0.7071);
                c=mix(c,blur*0.1,amount);
            }
            c*=exp2(exposure);
            float l=dot(c,vec3(0.2126,0.7152,0.0722));
            c=mix(vec3(l),c,saturation);
            c=(c-0.5)*contrast+0.5;
            color=vec4(clamp(c,0.0,1.0),1.0);
        }
        """;
    @Override public void onSurfaceCreated(GL10 ignored,EGLConfig cfg){
        try{
            if(capture!=null){failure.accept("GL context lost");return;}
            int vs=compile(GL_VERTEX_SHADER,VS),fs=compile(GL_FRAGMENT_SHADER,FS);
            program=glCreateProgram();glAttachShader(program,vs);glAttachShader(program,fs);glLinkProgram(program);
            int[] ok=new int[1];glGetProgramiv(program,GL_LINK_STATUS,ok,0);
            glDeleteShader(vs);glDeleteShader(fs);
            if(ok[0]==0)throw new IllegalStateException(glGetProgramInfoLog(program));
            int[] names=new int[1];glGenTextures(1,names,0);texture=names[0];
            glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,texture);
            glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
            glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
            glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
            glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
            glGenVertexArrays(1,names,0);vao=names[0];
            capture=new SurfaceTexture(texture);capture.setDefaultBufferSize(cw,ch);
            capture.setOnFrameAvailableListener(st->{pending.set(true);view.requestRender();});
            frame=false;ready.accept(new Surface(capture));
        }catch(RuntimeException e){failure.accept("Shader init: "+e.getMessage());}
    }
    private int compile(int type,String text){
        int shader=glCreateShader(type);glShaderSource(shader,text);glCompileShader(shader);
        int[] ok=new int[1];glGetShaderiv(shader,GL_COMPILE_STATUS,ok,0);
        if(ok[0]==0){String error=glGetShaderInfoLog(shader);glDeleteShader(shader);throw new IllegalStateException(error);}
        return shader;
    }
    void resize(int w,int h){
        cw=w;ch=h;SurfaceTexture st=capture;if(st!=null)st.setDefaultBufferSize(w,h);
    }
    @Override public void onSurfaceChanged(GL10 ignored,int w,int h){ow=w;oh=h;}
    @Override public void onDrawFrame(GL10 ignored){
        glClearColor(0,0,0,0);glClear(GL_COLOR_BUFFER_BIT);
        if(capture==null||program==0||ow<=0||oh<=0)return;
        try{
            if(pending.getAndSet(false)){capture.updateTexImage();capture.getTransformMatrix(matrix);frame=true;}
            if(!active||!frame)return;
            float aspect=(float)cw/ch;
            int fitW=Math.min(ow,Math.round(oh*aspect));
            int fitH=Math.min(oh,Math.round(ow/aspect));
            glViewport((ow-fitW)/2,(oh-fitH)/2,fitW,fitH);
            glUseProgram(program);glBindVertexArray(vao);
            glActiveTexture(GL_TEXTURE0);glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,texture);
            glUniform1i(glGetUniformLocation(program,"image"),0);
            glUniformMatrix4fv(glGetUniformLocation(program,"transform"),1,false,matrix,0);
            glUniform2f(glGetUniformLocation(program,"pixel"),1f/cw,1f/ch);
            glUniform1f(glGetUniformLocation(program,"sharpness"),sharp);
            glUniform1f(glGetUniformLocation(program,"saturation"),sat);
            glUniform1f(glGetUniformLocation(program,"contrast"),contrast);
            glUniform1f(glGetUniformLocation(program,"exposure"),exposure);
            glUniform1f(glGetUniformLocation(program,"dof"),dof);
            glUniform1f(glGetUniformLocation(program,"focus"),focus);
            glUniform1f(glGetUniformLocation(program,"fade"),range);
            glDrawArrays(GL_TRIANGLES,0,3);
        }catch(RuntimeException e){failure.accept("Renderer: "+e.getMessage());}
    }
    void release(){
        if(capture!=null){capture.setOnFrameAvailableListener(null);capture.release();capture=null;}
        if(program!=0)glDeleteProgram(program);
        if(texture!=0)glDeleteTextures(1,new int[]{texture},0);
        if(vao!=0)glDeleteVertexArrays(1,new int[]{vao},0);
    }
}
