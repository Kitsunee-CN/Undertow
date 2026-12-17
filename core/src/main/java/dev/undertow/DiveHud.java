package dev.undertow;

import static dev.undertow.DiveView.*;
import dev.undertow.Guideline.Point;

/** Shared positions, colors, urgency and navigation for both generations of the HUD. */
abstract class DiveHud {
    enum Button { LAMP, LINE, TOUCH }
    enum Layer { CONE, MASK, HAND }
    private static final int AQUA=0x9cfff3, PAPER=0xdef4f6, GOLD=0xffce72, CORAL=0xff765e;
    final int w,h;

    DiveHud(int width,int height) {w=width;h=height;}

    abstract String txt(String key,Object... args);
    abstract String key(Button button);
    abstract int width(String text);
    abstract void label(int x,int y,String text,int color);
    abstract void fill(int x,int y,int endX,int endY,int color);
    abstract void overlay(Layer layer,float opacity);
    abstract double yaw();
    abstract Point eye();

    private void banner(int y,String s,int color) {
        int width=width(s),x=(w-width)/2;
        fill(x-6,y-3,x+width+6,y+11,0xb0061118);
        label(x,y,s,color);
    }
    final void blackout(float elapsed,boolean hidden) {
        int alpha=Dive.darkness(elapsed);
        if(alpha>0)fill(0,0,w,h,alpha<<24);
        if(!hidden) {
            int sec=Math.max(1,Dive.secondsLeft((int)elapsed));
            int y=Math.max(48,h/4);
            String title=txt("countdown",sec);
            int width=Math.max(106,width(title)+16);
            int left=(w-width)/2;
            int tint=sec<=5?CORAL:GOLD;
            fill(left,y-5,left+width,y+16,0xd0081016);
            fill(left,y+14,left+width,y+16,0xff39282b);
            fill(left,y+14,left+(int)Math.ceil(width*Math.max(0,1-elapsed/Dive.LIMIT)),y+16,0xff000000|tint);
            label((w-width(title))/2,y,title,tint);
            if(sec>2) {
                String help=txt("breathe");
                label((w-width(help))/2,y+21,help,PAPER);
            }
        }
    }
    final void display(DiveFrame f,float dt) {
        int x=Math.max(15,w/15),y=Math.max(13,h/13);
        if(!diving) {
            if(f.result>0)banner(y,txt("win"),AQUA);
            else if(f.station)banner(y,txt(f.goal?"deck":"task"),GOLD);
            else if(f.time==0)banner(y,txt("standby"),AQUA);
            return;
        }
        float pulse=(float)(.5+.5*Math.sin((clock+dt)*.21));
        overlay(f.handBeam?Layer.HAND:Layer.CONE,(f.handBeam?.4f:.29f)+.23f*f.roof+.22f*anxiety+.09f*pulse*anxiety+.12f*(1-beam));
        int dark=(int)(Math.min(.82,.63*(1-beam)*f.roof+.13*anxiety)*255);
        fill(0,0,w,h,(dark<<24)|0x010509);
        if(mud>.08) {
            int s=(int)(mud*77);fill(0,0,w,h,(s<<24)|0x514937);
            for(int i=0;i<84*mud;i++) {
                int u=(int)((i*97.17+w+11*Math.sin(i+clock*.028)+clock*.12)%w);
                int v=(int)((i*33.07+clock*(.09+i%4*.053))%h);
                fill(u,v,u+1,v+1,0x40ded1a4);
            }
        }
        overlay(Layer.MASK,1);
        int tone=f.gas<.20f?CORAL:f.gas<.45f?GOLD:AQUA;
        fill(x-5,y-4,x+83,y+27,0x9905151c);
        fill(x-5,y-4,x-4,y+27,0xff000000|tone);
        label(x,y,txt("gas")+" "+(int)Math.ceil(f.gas*100)+"%",tone);
        label(x+55,y,Math.round(Math.min(f.depth,999))+"m",PAPER);
        for(int i=0;i<16;i++)fill(x+i*5,y+11,x+i*5+4,y+14,i<f.gas*16?0xff000000|tone:0xff274047);
        label(x,y+17,txt("reel")+" "+(int)Math.max(0,Math.ceil(Dive.REEL-f.used))+"m",f.retrieving?AQUA:f.laying?GOLD:PAPER);
        String lamp=txt(f.light==1?"main":f.light==2?"backup":f.handSeconds>0?"flashlight":"unlit");
        if(f.handSeconds>0){
            String remaining=f.handSeconds+"s";
            if(f.light==0)lamp+=" "+remaining;
            else {
                String hand=txt("flashlight")+" "+remaining;
                label(w-x-width(hand),y+24,hand,GOLD);
            }
        }
        if(f.light==2)lamp+=" "+Math.round(100*f.reserve)+"%";
        int edge=w-x-width(lamp);
        label(edge,y,lamp,f.light==1?AQUA:GOLD);
        String tag=txt(!f.near?"missing":f.retrieving?(f.used<.01?"wound":"winding"):f.laying?"running":"beside");
        label(w-x-width(tag),y+12,tag,!f.near?CORAL:f.retrieving?AQUA:GOLD);
        String alert=null;
        if(f.breathless>=0)alert=null;
        else if(f.gas<=0)alert=txt("nogas");
        else if(f.snagged)alert=txt("snag");
        else if(f.light==0 && f.handSeconds==0)alert=txt(f.mainAvailable?"lampoff":f.reserve>0?"lampout":"dark",key(Button.LAMP));
        else if(f.fail>0 && f.light==1)alert=txt(f.reserve>0?"fault":"faultHand",key(Button.LAMP));
        else if(f.gas<.20)alert=txt("low");
        else if(mud>.52f)alert=txt("cloud");
        else if(f.flow>.5)alert=txt("surge");
        else if(f.time<150 && f.laying)alert=txt("buttons",key(Button.LINE),key(Button.TOUCH),key(Button.LAMP));
        else if(f.goal && !f.held)alert=txt("return",key(Button.TOUCH));
        else if(!f.laying && !f.retrieving && f.near && !f.held)alert=txt("feel",key(Button.TOUCH),key(Button.LINE));
        int warningY=Math.max(y+41,h/4);
        if(alert!=null)banner(warningY,alert,f.snagged || f.gas<=.2 || f.light==0 ? CORAL:GOLD);
        if(f.snagged && f.breathless<0){
            fill(w/2-52,warningY+12,w/2+52,warningY+15,0xcc11191e);
            fill(w/2-52,warningY+12,w/2-52+Math.round(104*f.escape),warningY+15,0xff000000|AQUA);
        }
        if(gripping) {
            String cue=txt("lostline");
            if(f.held) {
                Point vec=f.exit;
                double yaw=(Math.toDegrees(Math.atan2(-vec.x(),vec.z()))-yaw())%360;
                if(yaw>=180)yaw-=360;
                if(yaw< -180)yaw+=360;
                String side=Math.abs(yaw)>140?"behind":Math.abs(yaw)<24?"ahead":yaw>0?"right":"left";
                cue=txt("toward")+"  "+(Math.sqrt(vec.x()*vec.x()+vec.z()*vec.z())<.35?"":txt(side))+
                    (Math.abs(vec.y())>.47?"  "+txt(vec.y()>0?"up":"down"):"");
                if(Math.sqrt(vec.x()*vec.x()+vec.y()*vec.y()+vec.z()*vec.z())<.45)cue=txt(f.index.length>0 && f.index[0]==0 && eye().distanceTo(f.path[0])<.8?"start":"beside");
            }
            banner(h/2+22,cue,f.held?AQUA:CORAL);
        }
    }
}