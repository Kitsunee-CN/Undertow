package dev.undertow;

import java.nio.ByteBuffer;
import java.util.Arrays;
import dev.undertow.Guideline.Point;

/** Exact big-endian dive_v3 body. Each loader supplies its own transport envelope. */
final class DiveFrame {
    static final String[] SOUNDS={"breath","pulse","clip","crackle","rumble","scrape"};
    static final int HEADER=97, NODE=26;
    static final int MAX_BYTES=HEADER+NODE*Guideline.MAX_NODES;
    boolean wet,station,laying,near,held,goal,retrieving;
    int result,time,light,fail,sfx,breathless,handSeconds;
    boolean snagged,handBeam,mainAvailable;
    float snagX,snagZ,escape;
    float gas,depth,panic,dust,power,sight,roof,flow,used,reserve;
    Point exit;
    Point[] path;
    int[] index;

    static byte[] reset() { return new byte[]{0}; }

    static byte[] encode(DiveSession session, Point eye) {
        Dive d=session.d;
        Guideline line=session.line;
        ByteBuffer b=ByteBuffer.allocate(HEADER+NODE*(session.wet?line.size():0));
        b.put((byte)1).put(flag(session.wet)).put(flag(session.station));
        b.putInt(session.result).putShort((short)d.breathless);
        b.putFloat(d.gas/Dive.CAPACITY).putFloat(d.depth).putFloat(d.stress).putFloat(d.silt);
        b.putFloat(d.light).putFloat(d.visibility).putFloat(d.roof).putFloat(d.flow).putFloat(d.lineUsed);
        b.putFloat(d.hasBackup()?d.reserve/Dive.BACKUP:0).putInt(d.ticks).put((byte)d.lamp).put((byte)d.warning);
        b.put(flag(d.laying)).put(flag(session.contact)).put(flag(session.holding)).put(flag(d.goal));
        b.put((byte)(session.sound|(d.retrieving?8:0)));
        Snag snag=session.snag;
        b.put((byte)d.handSeconds).put((byte)((snag.active()?1:0)|(d.handBeam?2:0)|(d.hasMain()?4:0)));
        b.putFloat((float)snag.dx()).putFloat((float)snag.dz()).put((byte)Math.round(100*snag.progress()));
        put(b,session.bearing);
        int countAt=b.position(), count=0;
        b.putShort((short)0);
        if(session.wet) for(int i=0;i<line.size();i++) {
            Point p=line.get(i);
            if(eye.squaredDistanceTo(p)>18*18)continue;
            b.putShort((short)i);
            put(b,p);
            count++;
        }
        b.putShort(countAt,(short)count);
        return b.hasRemaining()?Arrays.copyOf(b.array(),b.position()):b.array();
    }

    static DiveFrame read(byte[] bytes) {
        if(bytes.length<HEADER || bytes.length>MAX_BYTES || bytes[0]!=1)return null;
        ByteBuffer b=ByteBuffer.wrap(bytes);
        b.get();
        DiveFrame frame=new DiveFrame(b);
        int n=Short.toUnsignedInt(b.getShort());
        if(n>Guideline.MAX_NODES || b.remaining()!=NODE*n)return null;
        frame.path=new Point[n];
        frame.index=new int[n];
        for(int i=0;i<n;i++) {
            frame.index[i]=Short.toUnsignedInt(b.getShort());
            frame.path[i]=point(b);
        }
        return frame;
    }

    private DiveFrame(ByteBuffer b) {
        wet=b.get()!=0;station=b.get()!=0;result=b.getInt();breathless=b.getShort();
        gas=b.getFloat();depth=b.getFloat();panic=b.getFloat();dust=b.getFloat();power=b.getFloat();
        sight=b.getFloat();roof=b.getFloat();flow=b.getFloat();used=b.getFloat();reserve=b.getFloat();
        time=b.getInt();light=Byte.toUnsignedInt(b.get());fail=Byte.toUnsignedInt(b.get());
        laying=b.get()!=0;near=b.get()!=0;held=b.get()!=0;goal=b.get()!=0;
        int flags=Byte.toUnsignedInt(b.get());
        retrieving=(flags&8)!=0;sfx=flags&23;
        handSeconds=Byte.toUnsignedInt(b.get());
        int equipment=Byte.toUnsignedInt(b.get());
        snagged=(equipment&1)!=0;handBeam=(equipment&2)!=0;mainAvailable=(equipment&4)!=0;
        snagX=b.getFloat();snagZ=b.getFloat();escape=Byte.toUnsignedInt(b.get())*.01f;
        exit=point(b);
    }
    private static byte flag(boolean x) {return (byte)(x?1:0);}
    private static void put(ByteBuffer b,Point p) { b.putDouble(p.x()).putDouble(p.y()).putDouble(p.z()); }
    private static Point point(ByteBuffer b) {return new Point(b.getDouble(),b.getDouble(),b.getDouble());}
}
