package local.track.speed;

import android.view.View;
import android.graphics.*;
import java.util.*;

class Chart extends View{
    final Main app;
    final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    static final int MINT=0xff69e6bd, GOLD=0xffffba79, SLATE=0xff9fb1c3;
    Chart(Main app){super(app);this.app=app;}
    float d(int n){return app.dp(n);}
    void text(Canvas c,String s,float x,float y){pen.setColor(SLATE);pen.setTextSize(d(11));c.drawText(s,x,y,pen);}
    protected void onDraw(Canvas c){
        Session s=app.session; int channel=app.channel;
        float left=d(36),right=getWidth()-d(9),top=d(17),bottom=getHeight()-d(23);
        if(bottom<=top)return;
        if(channel==2){route(c,s,left,right,top,bottom);return;}
        boolean g=channel==1;
        if(g && getHeight()>d(140)){
            float radius=Math.min(d(44),(bottom-top)*0.22f),cx=(right+left)/2,cy=top+radius;
            pen.setColor(0xff405567);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(d(1));
            c.drawCircle(cx,cy,radius,pen);c.drawCircle(cx,cy,radius/2,pen);
            c.drawLine(cx-radius,cy,cx+radius,cy,pen);c.drawLine(cx,cy-radius,cx,cy+radius,pen);
            pen.setStyle(Paint.Style.FILL);
            double f=app.liveForward,r=app.liveRight;
            if(!app.active || app.reviewing){f=0;r=0;double max=-1;for(double[] p:s.imu){double mag=Math.hypot(p[1],p[2]);if(mag>max){max=mag;f=p[1];r=p[2];}}}
            double scale=Math.max(1,Math.hypot(f,r));pen.setColor(MINT);
            if(app.active && !app.reviewing?app.motion!=null && app.motion.ready:!s.imu.isEmpty())c.drawCircle(cx+(float)(radius*r/scale),cy-(float)(radius*f/scale),d(4),pen);
            text(c,app.getString(app.active && !app.reviewing ? R.string.chart_live : R.string.chart_peak),left,cy);text(c,"1 g",cx+radius+d(4),cy);
            top=cy+radius+d(17);
        }
        List<double[]> pts=g?s.imu:s.gps;
        List<double[]> other=(!g && app.reference!=null)?app.reference.gps:Collections.emptyList();
        double xmax=1,ymax=g?0.25:50;
        for(List<double[]> list:Arrays.asList(pts,other)){
            if(!list.isEmpty())xmax=Math.max(xmax,list.get(list.size()-1)[0]);
            for(double[] p:list)ymax=Math.max(ymax,g?Math.max(Math.abs(p[1]),Math.abs(p[2])):p[1]);
        }
        ymax=g?Math.ceil(ymax*4)/4:Math.ceil(ymax/25)*25;double ymin=g?-ymax:0;
        for(int i=0;i<=4;i++){
            float y=bottom-(bottom-top)*i/4;pen.setColor(0xff354353);c.drawLine(left,y,right,y,pen);
            double v=ymin+(ymax-ymin)*i/4;text(c,g?Main.num(v,2):Main.num(v,0),0,y);
        }
        text(c,"0 s",left,bottom+d(17));String end=Main.num(xmax,1)+" s";text(c,end,right-pen.measureText(end),bottom+d(17));
        if(!other.isEmpty())line(c,other,1,GOLD,left,right,top,bottom,xmax,ymin,ymax);
        line(c,pts,1,MINT,left,right,top,bottom,xmax,ymin,ymax);
        if(g)line(c,pts,2,GOLD,left,right,top,bottom,xmax,ymin,ymax);
        if(pts.isEmpty())text(c,app.getString(g ? R.string.chart_no_g : R.string.chart_wait),left+d(6),top+d(18));
    }
    void line(Canvas c,List<double[]> list,int k,int color,float l,float r,float t,float b,double duration,double min,double max){
        Path path=new Path();boolean first=true;double prev=-1;
        for(double[] p:list){float x=l+(float)(p[0]/duration)*(r-l),y=b-(float)((p[k]-min)/(max-min))*(b-t);
            if(first||p[0]-prev>2.5)path.moveTo(x,y);else path.lineTo(x,y);first=false;prev=p[0];}
        stroke(c,path,color);
    }
    void stroke(Canvas c,Path p,int color){pen.setColor(color);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(d(2));c.drawPath(p,pen);pen.setStyle(Paint.Style.FILL);}
    void route(Canvas c,Session s,float l,float r,float t,float b){
        double xmin=0,xmax=0,ymin=0,ymax=0;boolean any=false;
        for(double[] p:s.gps)if(p.length>=4 && Double.isFinite(p[2])){
            any=true;xmin=Math.min(xmin,p[2]);xmax=Math.max(xmax,p[2]);ymin=Math.min(ymin,p[3]);ymax=Math.max(ymax,p[3]);}
        if(!any){text(c,app.getString(R.string.chart_no_route),l,t+d(20));return;}
        double scale=Math.min((r-l)/Math.max(1,xmax-xmin),(b-t)/Math.max(1,ymax-ymin));
        Path path=new Path();boolean first=true;double prev=-1;
        for(double[] p:s.gps)if(p.length>=4 && Double.isFinite(p[2])){
            float x=(r+l)/2+(float)((p[2]-(xmax+xmin)/2)*scale),y=(t+b)/2-(float)((p[3]-(ymax+ymin)/2)*scale);
            if(first){path.moveTo(x,y);pen.setColor(GOLD);c.drawCircle(x,y,d(3),pen);}else if(p[0]-prev>2.5)path.moveTo(x,y);else path.lineTo(x,y);first=false;prev=p[0];}
        stroke(c,path,MINT);text(c,app.getString(R.string.chart_north),l,b+d(18));
    }
}
